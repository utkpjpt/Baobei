package com.metrolist.shared.playback.automix

import kotlin.math.abs

data class DjSetTrackFeatures(
    val id: String,
    val grid: BeatGrid? = null,
    val key: MusicalKey? = null,
    val energy: Float = 0.5f,
)

/**
 * Harmonic Camelot + BPM greedy tour orderer ported from MELORA for seamless AI DJ mixes.
 */
object DjSetOrderer {
    fun order(tracks: List<DjSetTrackFeatures>): List<String> {
        if (tracks.size <= 2) return tracks.map { it.id }

        val remaining = tracks.toMutableList()
        val ordered = ArrayList<DjSetTrackFeatures>(tracks.size)
        // Start on a medium-energy, confident BPM opener.
        val opener =
            remaining.minByOrNull { abs(it.energy - 0.45f) - (it.grid?.confidence ?: 0f) * 0.25f }
                ?: remaining.first()
        remaining.remove(opener)
        ordered += opener

        while (remaining.isNotEmpty()) {
            val prev = ordered.last()
            val progress = ordered.size.toFloat() / tracks.size.coerceAtLeast(1)
            val targetEnergy =
                when {
                    progress < 0.35f -> 0.50f + progress * 0.6f
                    progress < 0.80f -> 0.78f
                    else -> 0.55f
                }
            val next =
                remaining.minByOrNull { candidate ->
                    transitionCost(prev, candidate) + abs(candidate.energy - targetEnergy) * 0.6f
                } ?: remaining.first()
            remaining.remove(next)
            ordered += next
        }
        return ordered.map { it.id }
    }

    private fun transitionCost(
        a: DjSetTrackFeatures,
        b: DjSetTrackFeatures,
    ): Float {
        var cost = 0f
        val bpmA = a.grid?.bpm ?: 0f
        val bpmB = b.grid?.bpm ?: 0f
        if (bpmA > 0f && bpmB > 0f) {
            val directRatio = abs(bpmA - bpmB) / bpmA
            val halfRatio = abs(bpmA - bpmB * 2f) / bpmA
            val doubleRatio = abs(bpmA - bpmB * 0.5f) / bpmA
            cost += minOf(directRatio, halfRatio, doubleRatio) * 4f
        } else {
            cost += 0.35f
        }
        if (a.key != null && b.key != null) {
            if (!MusicalKey.compatible(a.key, b.key)) {
                val shift = MusicalKey.matchingShift(a.key, b.key)
                cost += if (shift != 0) 0.4f else 1.1f
            }
        }
        return cost
    }
}
