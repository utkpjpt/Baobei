package com.metrolist.shared.playback.automix

enum class TransitionStyle {
    TRANSPARENT,
    REVERB_BLOOM,
    DELAY_BLEND,
    ECHO_FREEZE,
    TAPE_STOP,
    BASS_DROP,
    PITCH_BLEND,
}

object TransitionSelector {
    /**
     * Beat- and energy-aware creative mix selection for live DJ transitions:
     * high-BPM / high-beat pairs get punchy bass drops, pitch blends, synced delays, echo freezes
     * and tight brakes; melodic or softer transitions rotate through reverb bloom, pitch & warm echo.
     */
    fun selectBeatAdaptive(
        tier: DjMixTier,
        outgoing: AutoMixAnalysis?,
        incoming: AutoMixAnalysis?,
        creativeEnabled: Boolean,
        pitchShiftSemitones: Int = 0,
        fallbackBpm: Float = 0f,
        recentStyles: List<TransitionStyle> = emptyList(),
        transitionIndex: Long = recentStyles.size.toLong(),
    ): TransitionStyle {
        if (!creativeEnabled) return TransitionStyle.TRANSPARENT

        val outBpm = outgoing?.grid?.bpm?.takeIf { it > 0f } ?: fallbackBpm
        val inBpm = incoming?.grid?.bpm?.takeIf { it > 0f } ?: outBpm
        val effectiveBpm = maxOf(outBpm, inBpm)
        val outEnergy =
            outgoing?.energyProfile?.takeIf { EnergyProfile.isUsable(it) }
                ?.let { EnergyProfile.outroEnergy(it) } ?: 0.5f
        val inEnergy =
            incoming?.energyProfile?.takeIf { EnergyProfile.isUsable(it) }
                ?.let { EnergyProfile.introEnergy(it) } ?: 0.55f
        val highBeats = effectiveBpm >= 118f || (outEnergy >= 0.52f && inEnergy >= 0.50f)

        val candidates =
            when {
                pitchShiftSemitones != 0 && recentStyles.firstOrNull() != TransitionStyle.PITCH_BLEND -> HighBeatSequence
                highBeats -> HighBeatSequence
                else -> GroovySequence
            }

        val startOffset = transitionIndex.positiveIndex(candidates.size)
        val last = recentStyles.firstOrNull()
        val confidentForTape =
            tier != DjMixTier.PLAIN_CROSSFADE &&
                (outgoing?.grid?.confidence ?: 0f) >= 0.30f &&
                inEnergy >= 0.38f

        for (step in candidates.indices) {
            val pick = candidates[(startOffset + step) % candidates.size]
            if (pick == last) continue
            if (pick == TransitionStyle.TAPE_STOP && !confidentForTape) continue
            if (pick == TransitionStyle.BASS_DROP && tier == DjMixTier.PLAIN_CROSSFADE && !highBeats) continue
            return pick
        }
        return if (last == TransitionStyle.DELAY_BLEND) TransitionStyle.REVERB_BLOOM else TransitionStyle.DELAY_BLEND
    }

    private val HighBeatSequence =
        arrayOf(
            TransitionStyle.BASS_DROP,
            TransitionStyle.DELAY_BLEND,
            TransitionStyle.PITCH_BLEND,
            TransitionStyle.ECHO_FREEZE,
            TransitionStyle.TAPE_STOP,
            TransitionStyle.REVERB_BLOOM,
        )

    private val GroovySequence =
        arrayOf(
            TransitionStyle.DELAY_BLEND,
            TransitionStyle.PITCH_BLEND,
            TransitionStyle.REVERB_BLOOM,
            TransitionStyle.BASS_DROP,
            TransitionStyle.ECHO_FREEZE,
            TransitionStyle.TAPE_STOP,
        )
}

private fun Long.positiveIndex(size: Int): Int {
    val remainder = this % size
    return if (remainder < 0L) (remainder + size).toInt() else remainder.toInt()
}
