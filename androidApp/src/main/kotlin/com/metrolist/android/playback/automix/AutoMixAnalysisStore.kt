package com.metrolist.android.playback.automix

import android.content.Context
import android.util.Base64
import com.metrolist.shared.playback.automix.AutoMixAnalysis
import com.metrolist.shared.playback.automix.BeatGrid
import com.metrolist.shared.playback.automix.MusicalKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Private file-based cache for offline/streamed track beat, key, and energy analysis
 * stored strictly inside app-private `filesDir/automix_analysis` (never exposed to MediaStore).
 */
class AutoMixAnalysisStore(private val context: Context) {
    private val directory by lazy { File(context.filesDir, DIRECTORY) }
    private val missingIds = ConcurrentHashMap<String, Boolean>()

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun load(trackId: String): AutoMixAnalysis? {
        if (trackId.isBlank() || missingIds[trackId] == false) return null
        val file = File(directory, fileNameFor(trackId))
        if (!file.exists()) {
            missingIds[trackId] = false
            return null
        }
        return runCatching {
            val stored = json.decodeFromString(StoredAnalysis.serializer(), file.readText())
            require(stored.version == SCHEMA_VERSION)
            stored.toAnalysis()
        }.onFailure { error ->
            Timber.tag(TAG).w(error, "Discarding invalid automix analysis for %s", trackId)
            file.delete()
            missingIds[trackId] = false
        }.getOrNull()
    }

    fun save(
        trackId: String,
        analysis: AutoMixAnalysis,
    ) {
        if (trackId.isBlank() || (analysis.grid.bpm <= 0f && analysis.key == null)) return
        runCatching {
            directory.mkdirs()
            val file = File(directory, fileNameFor(trackId))
            val tmp = File(directory, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(StoredAnalysis.serializer(), StoredAnalysis.from(analysis)))
            if (!tmp.renameTo(file)) tmp.delete()
            missingIds[trackId] = true
        }.onFailure { error ->
            Timber.tag(TAG).w(error, "Failed persisting automix analysis for %s", trackId)
        }
        pruneIfNeeded()
    }

    private fun pruneIfNeeded() {
        val files = directory.listFiles { file -> file.extension == "json" } ?: return
        if (files.size <= MAX_ENTRIES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_ENTRIES).forEach { it.delete() }
    }

    private fun fileNameFor(trackId: String): String {
        val safeHash = trackId.hashCode().toUInt()
        return "${safeHash}_${trackId.length}.json"
    }

    @Serializable
    private data class StoredAnalysis(
        val version: Int = SCHEMA_VERSION,
        val bpm: Float = 0f,
        val anchorBeatMs: Float = 0f,
        val beatConfidence: Float = 0f,
        val keyPitchClass: Int = -1,
        val keyIsMinor: Boolean = false,
        val keyConfidence: Float = 0f,
        val energyB64: String = "",
        val lowEnergyB64: String = "",
    ) {
        fun toAnalysis(): AutoMixAnalysis =
            AutoMixAnalysis(
                grid = BeatGrid(bpm, anchorBeatMs, beatConfidence),
                key =
                    if (keyPitchClass >= 0) {
                        MusicalKey(keyPitchClass, keyIsMinor, keyConfidence)
                    } else {
                        null
                    },
                energyProfile = if (energyB64.isEmpty()) ByteArray(0) else Base64.decode(energyB64, Base64.NO_WRAP),
                lowEnergyProfile = if (lowEnergyB64.isEmpty()) ByteArray(0) else Base64.decode(lowEnergyB64, Base64.NO_WRAP),
            )

        companion object {
            fun from(analysis: AutoMixAnalysis): StoredAnalysis =
                StoredAnalysis(
                    bpm = analysis.grid.bpm,
                    anchorBeatMs = analysis.grid.anchorBeatMs,
                    beatConfidence = analysis.grid.confidence,
                    keyPitchClass = analysis.key?.pitchClass ?: -1,
                    keyIsMinor = analysis.key?.isMinor == true,
                    keyConfidence = analysis.key?.confidence ?: 0f,
                    energyB64 =
                        if (analysis.energyProfile.isEmpty()) {
                            ""
                        } else {
                            Base64.encodeToString(analysis.energyProfile, Base64.NO_WRAP)
                        },
                    lowEnergyB64 =
                        if (analysis.lowEnergyProfile.isEmpty()) {
                            ""
                        } else {
                            Base64.encodeToString(analysis.lowEnergyProfile, Base64.NO_WRAP)
                        },
                )
        }
    }

    private companion object {
        const val TAG = "BaobeiAutoMixStore"
        const val DIRECTORY = "automix_analysis"
        const val SCHEMA_VERSION = 1
        const val MAX_ENTRIES = 6_000
    }
}
