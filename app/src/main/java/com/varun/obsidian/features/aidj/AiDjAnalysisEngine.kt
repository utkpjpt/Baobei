package com.varun.obsidian.features.aidj

import kotlin.math.abs

/**
 * AI DJ Analysis Engine ported from Melora/STAX:
 * Harmonic Camelot wheel compatibility, BPM half/double-time matching, MixTier planning,
 * mood/vibe prompt ranking, and Concert Arc sequencing (opener -> rising -> peak -> closer).
 */
object AiDjAnalysisEngine {

    enum class MixTier {
        FULL_DJ,
        BEAT_MATCH,
        SMART_FADE,
    }

    enum class ConcertRole(val label: String) {
        OPENER("OPENER"),
        RISING("RISING"),
        PEAK("PEAK"),
        CLOSER("CLOSER"),
    }

    data class TrackSignature(
        val id: String,
        val title: String,
        val artist: String,
        val bpm: Float = 0f,
        val camelotKey: String? = null,
        val energy: Float = 0.5f,
    )

    data class TransitionPlan(
        val tier: MixTier,
        val bpmRatio: Float,
        val harmonicMatch: Boolean,
        val score: Float,
    )

    private val CAMELOT_REGEX = Regex("""^(\d{1,2})([AB])$""", RegexOption.IGNORE_CASE)

    fun parseCamelot(raw: String?): Pair<Int, Char>? {
        val clean = raw?.trim()?.uppercase() ?: return null
        val match = CAMELOT_REGEX.matchEntire(clean) ?: return null
        val num = match.groupValues[1].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
        val mode = match.groupValues[2].firstOrNull() ?: return null
        return num to mode
    }

    fun isHarmonicMatch(keyA: String?, keyB: String?): Boolean {
        val a = parseCamelot(keyA) ?: return false
        val b = parseCamelot(keyB) ?: return false
        if (a.first == b.first) return true
        if (a.second != b.second) return false
        val diff = abs(a.first - b.first)
        return diff == 1 || diff == 11
    }

    fun effectiveBpmRatio(bpmA: Float, bpmB: Float): Float {
        if (bpmA <= 1f || bpmB <= 1f) return 1f
        val candidates = listOf(bpmB / bpmA, (bpmB * 2f) / bpmA, (bpmB * 0.5f) / bpmA)
        return candidates.minByOrNull { abs(1f - it) } ?: 1f
    }

    fun planTransition(from: TrackSignature, to: TrackSignature): TransitionPlan {
        val hasBpm = from.bpm > 1f && to.bpm > 1f
        val ratio = if (hasBpm) effectiveBpmRatio(from.bpm, to.bpm) else 1f
        val bpmDelta = abs(1f - ratio)
        val harmonic = isHarmonicMatch(from.camelotKey, to.camelotKey)

        val bpmScore = if (hasBpm) (1f - (bpmDelta / 0.14f)).coerceIn(0f, 1f) else 0.45f
        val keyScore = if (harmonic) 1f else if (from.camelotKey == null || to.camelotKey == null) 0.45f else 0.1f
        val energySmooth = (1f - abs(to.energy - from.energy)).coerceIn(0f, 1f)
        val score = bpmScore * 0.45f + keyScore * 0.35f + energySmooth * 0.20f

        val tier = when {
            hasBpm && bpmDelta <= 0.06f && harmonic -> MixTier.FULL_DJ
            hasBpm && bpmDelta <= 0.08f -> MixTier.BEAT_MATCH
            else -> MixTier.SMART_FADE
        }
        return TransitionPlan(tier = tier, bpmRatio = ratio, harmonicMatch = harmonic, score = score)
    }

    fun orderSet(
        tracks: List<TrackSignature>,
        seedTrackId: String? = null,
        concertMode: Boolean = false,
    ): List<TrackSignature> {
        if (tracks.size <= 2) return tracks
        if (concertMode) {
            val byEnergy = tracks.sortedBy { it.energy }
            val n = byEnergy.size
            val openerCount = (n / 5).coerceAtLeast(1)
            val closerCount = (n / 5).coerceAtLeast(1)
            val opener = byEnergy.take(openerCount)
            val closer = byEnergy.drop(openerCount).take(closerCount).reversed()
            val middle = byEnergy.drop(openerCount + closerCount)
            val midSplit = middle.size / 2
            val rising = middle.take(midSplit)
            val peak = middle.drop(midSplit).reversed()
            return buildList {
                addAll(opener)
                addAll(rising)
                addAll(peak)
                addAll(closer)
            }
        }
        val remaining = tracks.toMutableList()
        val ordered = mutableListOf<TrackSignature>()
        val startIdx = seedTrackId?.let { id -> remaining.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
        ordered += remaining.removeAt(startIdx)
        while (remaining.isNotEmpty()) {
            val current = ordered.last()
            val bestIdx = remaining.indices.maxByOrNull { idx -> planTransition(current, remaining[idx]).score } ?: 0
            ordered += remaining.removeAt(bestIdx)
        }
        return ordered
    }

    fun rankForPrompt(tracks: List<TrackSignature>, prompt: String): List<TrackSignature> {
        val tokens = prompt.lowercase()
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 2 }
            .toSet()
        if (tokens.isEmpty()) return tracks
        val wantsHighEnergy = tokens.any { it in setOf("gym", "hype", "party", "workout", "rave", "club", "fast", "bass", "peak", "drop", "concert") }
        val wantsChill = tokens.any { it in setOf("chill", "lofi", "night", "sleep", "rain", "soft", "slow", "calm", "ambient", "study") }

        return tracks.sortedByDescending { t ->
            val hay = "${t.title} ${t.artist}".lowercase()
            val textHits = tokens.count { hay.contains(it) } * 2.0f
            val energyBonus = when {
                wantsHighEnergy -> t.energy * 1.5f + if (t.bpm >= 118f) 0.8f else 0f
                wantsChill -> (1f - t.energy) * 1.5f + if (t.bpm in 1f..102f) 0.8f else 0f
                else -> 0f
            }
            textHits + energyBonus
        }
    }

    fun roleForIndex(index: Int, total: Int): ConcertRole {
        if (total <= 1) return ConcertRole.PEAK
        val pct = index.toFloat() / (total - 1).coerceAtLeast(1)
        return when {
            pct < 0.2f -> ConcertRole.OPENER
            pct < 0.5f -> ConcertRole.RISING
            pct < 0.8f -> ConcertRole.PEAK
            else -> ConcertRole.CLOSER
        }
    }

    fun buildPlaylistName(prompt: String, concertMode: Boolean): String {
        val clean = prompt.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        return when {
            concertMode && clean.isNotBlank() -> "$clean · Live Concert Set"
            concertMode -> "AI DJ · Live Concert Set"
            clean.isNotBlank() -> "AI DJ · $clean"
            else -> "AI DJ Mix"
        }
    }
}
