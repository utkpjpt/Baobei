package com.metrolist.shared.playback.automix

enum class TransitionStyle {
    TRANSPARENT,
    STEM_BEAT_BRIDGE,
    STEM_DRUM_GROOVE,
    STEM_BASS_SURGE,
    REVERB_BLOOM,
    DELAY_BLEND,
    ECHO_FREEZE,
    BASS_DROP,
}

object TransitionSelector {
    /**
     * Beat- and energy-aware creative mix selection for live DJ transitions without pitch warping:
     * blends outgoing & incoming songs using beat-locked elemental stem bridges (kicks, drums,
     * percussion & key-matched bass stems) alongside bass drops, delays and reverb blooms.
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
                pitchShiftSemitones != 0 && recentStyles.firstOrNull() != TransitionStyle.STEM_BASS_SURGE -> HighBeatSequence
                highBeats -> HighBeatSequence
                else -> GroovySequence
            }

        val startOffset = transitionIndex.positiveIndex(candidates.size)
        val last = recentStyles.firstOrNull()
        val confidentForStems =
            tier != DjMixTier.PLAIN_CROSSFADE &&
                ((outgoing?.grid?.confidence ?: 0f) >= 0.22f || (incoming?.grid?.confidence ?: 0f) >= 0.22f)

        for (step in candidates.indices) {
            val pick = candidates[(startOffset + step) % candidates.size]
            if (pick == last) continue
            if ((pick == TransitionStyle.STEM_DRUM_GROOVE || pick == TransitionStyle.STEM_BASS_SURGE) && !confidentForStems) continue
            if (pick == TransitionStyle.BASS_DROP && tier == DjMixTier.PLAIN_CROSSFADE && !highBeats) continue
            return pick
        }
        return if (last == TransitionStyle.STEM_BEAT_BRIDGE) TransitionStyle.DELAY_BLEND else TransitionStyle.STEM_BEAT_BRIDGE
    }

    private val HighBeatSequence =
        arrayOf(
            TransitionStyle.STEM_DRUM_GROOVE,
            TransitionStyle.BASS_DROP,
            TransitionStyle.STEM_BEAT_BRIDGE,
            TransitionStyle.DELAY_BLEND,
            TransitionStyle.STEM_BASS_SURGE,
            TransitionStyle.ECHO_FREEZE,
            TransitionStyle.REVERB_BLOOM,
        )

    private val GroovySequence =
        arrayOf(
            TransitionStyle.STEM_BEAT_BRIDGE,
            TransitionStyle.STEM_BASS_SURGE,
            TransitionStyle.DELAY_BLEND,
            TransitionStyle.REVERB_BLOOM,
            TransitionStyle.STEM_DRUM_GROOVE,
            TransitionStyle.BASS_DROP,
            TransitionStyle.ECHO_FREEZE,
        )
}

private fun Long.positiveIndex(size: Int): Int {
    val remainder = this % size
    return if (remainder < 0L) (remainder + size).toInt() else remainder.toInt()
}
