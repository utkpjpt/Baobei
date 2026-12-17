package com.metrolist.android.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import com.metrolist.shared.settings.OutputPrecisionMode
import com.metrolist.shared.settings.Settings

/**
 * Port of BitChord's Android 14+ Bit-Perfect Mixer & Output Precision policy.
 */
object BitPerfectAudioController {
    fun shouldEnableFloatOutput(context: Context): Boolean =
        when (Settings.shared.outputPrecision) {
            OutputPrecisionMode.FLOAT_32 -> true
            OutputPrecisionMode.PCM_16 -> false
            OutputPrecisionMode.AUTO -> hasHighPrecisionOutputDevice(context)
        }

    fun hasHighPrecisionOutputDevice(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
            device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                device.type == AudioDeviceInfo.TYPE_HDMI
        }
    }

    fun syncPreferredMixerAttributes(
        context: Context,
        sampleRate: Int = 48_000,
        encoding: Int = AudioFormat.ENCODING_PCM_16BIT,
    ) {
        if (Build.VERSION.SDK_INT < 34) return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val attributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        val usbDevice =
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            } ?: return

        if (!Settings.shared.bitPerfectOutput) {
            runCatching { audioManager.clearPreferredMixerAttributes(attributes, usbDevice) }
            return
        }

        runCatching {
            val supported = audioManager.getSupportedMixerAttributes(usbDevice)
            val preferred =
                supported.firstOrNull {
                    it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                        it.format.sampleRate == sampleRate &&
                        it.format.encoding == encoding
                } ?: supported.firstOrNull { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            if (preferred != null) {
                audioManager.setPreferredMixerAttributes(attributes, usbDevice, preferred)
            }
        }
    }
}
