package com.metrolist.android.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.metrolist.shared.settings.Settings
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.exp

/**
 * Real-time Karaoke vocal attenuation processor inspired by BitChord:
 * preserves stereo bass below 180 Hz while attenuating center-panned vocals
 * according to [Settings.karaokeVocalMix] (0.0 = instrumental, 1.0 = full vocals).
 */
internal class KaraokeAudioProcessor : BaseAudioProcessor() {
    private var lpLeft = 0f
    private var lpRight = 0f
    private var lpCoeff = 0.03f
    private var smoothedWet = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.channelCount != 2 || inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        lpCoeff = (1.0 - exp(-2.0 * PI * 180.0 / sr)).toFloat().coerceIn(0.005f, 0.25f)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val enabled = Settings.shared.karaokeEnabled
        val targetWet = if (enabled) 1f else 0f
        if (!enabled && smoothedWet < 0.001f) {
            val remaining = inputBuffer.remaining()
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val vocalMix = Settings.shared.karaokeVocalMix.coerceIn(0f, 1f)
        val remaining = inputBuffer.remaining()
        val out = replaceOutputBuffer(remaining)
        val frameCount = remaining / 4

        for (i in 0 until frameCount) {
            smoothedWet += (targetWet - smoothedWet) * 0.005f
            val l = inputBuffer.short.toFloat()
            val r = inputBuffer.short.toFloat()

            lpLeft += lpCoeff * (l - lpLeft)
            lpRight += lpCoeff * (r - lpRight)

            val hiL = l - lpLeft
            val hiR = r - lpRight
            val midHi = (hiL + hiR) * 0.5f
            val sideHi = (hiL - hiR) * 0.5f

            val attenuatedMid = midHi * vocalMix
            val karaokeL = lpLeft + attenuatedMid + sideHi * 1.15f
            val karaokeR = lpRight + attenuatedMid - sideHi * 1.15f

            val outL = (l * (1f - smoothedWet) + karaokeL * smoothedWet).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            val outR = (r * (1f - smoothedWet) + karaokeR * smoothedWet).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out.putShort(outL.toShort())
            out.putShort(outR.toShort())
        }
        out.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        lpLeft = 0f
        lpRight = 0f
    }

    override fun onReset() {
        lpLeft = 0f
        lpRight = 0f
        smoothedWet = 0f
    }
}
