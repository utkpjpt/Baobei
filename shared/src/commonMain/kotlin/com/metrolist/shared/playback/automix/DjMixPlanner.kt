package com.metrolist.shared.playback.automix

import kotlin.math.abs
import kotlin.math.pow

enum class DjMixTier {
    FULL_DJ,
    SMART_CROSSFADE,
    PLAIN_CROSSFADE,
}

data class AutoMixAnalysis(
    val grid: BeatGrid,
    val key: MusicalKey? = null,
    val energyProfile: ByteArray = ByteArray(0),
    val lowEnergyProfile: ByteArray = ByteArray(0),
)

data class DjMixPlan(
    val tier: DjMixTier,
    val incomingSpeedAdjustment: Float = 1f,
    val incomingPitchShiftSemitones: Int = 0,
    val outgoingBpm: Float = 0f,
    val incomingBpm: Float = 0f,
) {
    val incomingPitchAdjustment: Float
        get() =
            if (incomingPitchShiftSemitones == 0) {
                1f
            } else {
                2.0.pow(incomingPitchShiftSemitones / 12.0).toFloat()
            }
}

object DjMixPlanner {
    private const val MIN_CONFIDENCE_FOR_SMART = 0.15f
    private const val MIN_CONFIDENCE_FOR_FULL = 0.40f
    private const val MAX_FULL_STRETCH_PERCENT = 0.08f
    private const val MAX_SMART_STRETCH_PERCENT = 0.10f
    private val OCTAVE_FACTORS = floatArrayOf(0.5f, 1f, 2f)

    fun plan(
        outgoing: BeatGrid?,
        incoming: BeatGrid?,
        outgoingKey: MusicalKey? = null,
        incomingKey: MusicalKey? = null,
    ): DjMixPlan {
        if (outgoing == null || incoming == null || outgoing.bpm <= 0f || incoming.bpm <= 0f) {
            return DjMixPlan(
                tier = DjMixTier.PLAIN_CROSSFADE,
                outgoingBpm = outgoing?.bpm ?: 0f,
                incomingBpm = incoming?.bpm ?: 0f,
            )
        }

        val minConfidence = minOf(outgoing.confidence, incoming.confidence).coerceAtLeast(0f)
        if (minConfidence < MIN_CONFIDENCE_FOR_SMART) {
            return DjMixPlan(
                tier = DjMixTier.PLAIN_CROSSFADE,
                outgoingBpm = outgoing.bpm,
                incomingBpm = incoming.bpm,
            )
        }

        var bestSpeed = 1f
        var bestStretch = Float.MAX_VALUE
        var foldedIncomingBpm = incoming.bpm
        for (factor in OCTAVE_FACTORS) {
            val candidateIn = incoming.bpm * factor
            val speed = outgoing.bpm / candidateIn
            val stretch = abs(speed - 1f)
            if (stretch < bestStretch) {
                bestStretch = stretch
                bestSpeed = speed
                foldedIncomingBpm = candidateIn
            }
        }

        val pitchShift = MusicalKey.matchingShift(outgoingKey, incomingKey)
        val harmonic = pitchShift != 0 || MusicalKey.compatible(outgoingKey, incomingKey)

        return when {
            minConfidence >= MIN_CONFIDENCE_FOR_FULL &&
                bestStretch <= MAX_FULL_STRETCH_PERCENT &&
                harmonic ->
                DjMixPlan(
                    tier = DjMixTier.FULL_DJ,
                    incomingSpeedAdjustment = bestSpeed,
                    incomingPitchShiftSemitones = pitchShift,
                    outgoingBpm = outgoing.bpm,
                    incomingBpm = foldedIncomingBpm,
                )

            bestStretch <= MAX_SMART_STRETCH_PERCENT ->
                DjMixPlan(
                    tier = DjMixTier.SMART_CROSSFADE,
                    incomingSpeedAdjustment = bestSpeed,
                    incomingPitchShiftSemitones = pitchShift,
                    outgoingBpm = outgoing.bpm,
                    incomingBpm = foldedIncomingBpm,
                )

            else ->
                DjMixPlan(
                    tier = DjMixTier.PLAIN_CROSSFADE,
                    outgoingBpm = outgoing.bpm,
                    incomingBpm = foldedIncomingBpm,
                )
        }
    }
}
