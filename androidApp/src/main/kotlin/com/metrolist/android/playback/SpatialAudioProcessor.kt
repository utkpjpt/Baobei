package com.metrolist.android.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.metrolist.shared.settings.Settings
import java.nio.ByteBuffer
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Port of BitChord's SpatialAudioProcessor:
 * stereo mid/side widening + delayed one-pole low-passed opposite-channel crossfeed + soft limiter.
 */
internal class SpatialAudioProcessor : BaseAudioProcessor() {
    private companion object {
        const val WIDTH_GAIN = 2.5f
        const val OUTPUT_GAIN = 0.82f
        const val CROSSFEED_GAIN = 0.2f
        const val LOWPASS_COEFF = 0.3f
        const val DELAY_MS = 12.0f
    }

    private var delayLeft = FloatArray(512)
    private var delayRight = FloatArray(512)
    private var delayLen = 512
    private var delayIdx = 0
    private var lpLeft = 0f
    private var lpRight = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.channelCount != 2 || inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        delayLen = ((sr * DELAY_MS) / 1000f).roundToInt().coerceIn(32, 4096)
        delayLeft = FloatArray(delayLen)
        delayRight = FloatArray(delayLen)
        delayIdx = 0
        lpLeft = 0f
        lpRight = 0f
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        if (!Settings.shared.spatialAudioEnabled) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(remaining)
        val frameCount = remaining / 4

        for (i in 0 until frameCount) {
            val inL = inputBuffer.short.toFloat() / 32768f
            val inR = inputBuffer.short.toFloat() / 32768f

            val mid = (inL + inR) * 0.5f
            val side = (inL - inR) * 0.5f * WIDTH_GAIN

            val wideL = (mid + side) * OUTPUT_GAIN
            val wideR = (mid - side) * OUTPUT_GAIN

            val delayedL = delayLeft[delayIdx]
            val delayedR = delayRight[delayIdx]
            delayLeft[delayIdx] = inL
            delayRight[delayIdx] = inR
            delayIdx = (delayIdx + 1) % delayLen

            lpLeft += LOWPASS_COEFF * (delayedR - lpLeft)
            lpRight += LOWPASS_COEFF * (delayedL - lpRight)

            val outL = tanh((wideL + lpLeft * CROSSFEED_GAIN).toDouble()).toFloat()
            val outR = tanh((wideR + lpRight * CROSSFEED_GAIN).toDouble()).toFloat()

            out.putShort((outL * 32767f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            out.putShort((outR * 32767f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
        out.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        delayLeft.fill(0f)
        delayRight.fill(0f)
        delayIdx = 0
        lpLeft = 0f
        lpRight = 0f
    }

    override fun onReset() {
        delayLeft = FloatArray(delayLen)
        delayRight = FloatArray(delayLen)
        delayIdx = 0
        lpLeft = 0f
        lpRight = 0f
    }
}
