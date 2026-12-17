package com.metrolist.android.playback

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Port of BitChord's VersionAudioAligner:
 * energy-envelope normalized cross-correlation to align alternate/MV audio with studio audio.
 */
object SmartAudioAligner {
    private const val HOP_MS = 10.0
    private const val WIN_MS = 40.0
    private const val MAX_LAG_SECONDS = 40.0
    private const val MIN_CONFIDENCE = 0.40

    data class AlignmentResult(
        val offsetMs: Long,
        val confidence: Double,
    )

    fun estimateOffset(
        referencePcm: FloatArray,
        candidatePcm: FloatArray,
        sampleRate: Int,
    ): AlignmentResult? {
        if (referencePcm.isEmpty() || candidatePcm.isEmpty() || sampleRate <= 0) return null
        val refEnv = energyEnvelope(referencePcm, sampleRate)
        val candEnv = energyEnvelope(candidatePcm, sampleRate)
        if (refEnv.size < 50 || candEnv.size < 50) return null

        val maxLagFrames = ((MAX_LAG_SECONDS * 1000.0) / HOP_MS).toInt().coerceAtMost(min(refEnv.size, candEnv.size) / 2)
        var bestLag = 0
        var bestCorr = -1.0

        for (lag in -maxLagFrames..maxLagFrames) {
            val corr = normalizedCorrelation(refEnv, candEnv, lag)
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        if (bestCorr < MIN_CONFIDENCE) return null
        val offsetMs = (bestLag * HOP_MS).toLong()
        return AlignmentResult(offsetMs = offsetMs, confidence = bestCorr)
    }

    private fun energyEnvelope(
        pcm: FloatArray,
        sampleRate: Int,
    ): DoubleArray {
        val hopSamples = ((sampleRate * HOP_MS) / 1000.0).toInt().coerceAtLeast(1)
        val winSamples = ((sampleRate * WIN_MS) / 1000.0).toInt().coerceAtLeast(hopSamples)
        val count = ((pcm.size - winSamples) / hopSamples).coerceAtLeast(0)
        if (count <= 0) return DoubleArray(0)
        val env = DoubleArray(count)
        for (i in 0 until count) {
            val start = i * hopSamples
            var sum = 0.0
            for (j in 0 until winSamples) {
                val s = pcm[start + j].toDouble()
                sum += s * s
            }
            env[i] = sqrt(sum / winSamples)
        }
        val mean = env.average()
        for (i in env.indices) env[i] = max(0.0, env[i] - mean)
        return env
    }

    private fun normalizedCorrelation(
        a: DoubleArray,
        b: DoubleArray,
        lag: Int,
    ): Double {
        val startA = max(0, lag)
        val startB = max(0, -lag)
        val len = min(a.size - startA, b.size - startB)
        if (len < 30) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in 0 until len) {
            val va = a[startA + i]
            val vb = b[startB + i]
            dot += va * vb
            normA += va * va
            normB += vb * vb
        }
        val denom = sqrt(normA * normB)
        return if (denom > 1e-9) dot / denom else 0.0
    }
}
