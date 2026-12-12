/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.streaming

import com.metrolist.shared.settings.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class StashAddonEntry(
    val baseUrl: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val capabilities: List<String> = emptyList(),
    val enabled: Boolean = true,
) {
    val supportsLossless: Boolean
        get() =
            capabilities.any {
                it.contains("lossless", ignoreCase = true) ||
                    it.contains("flac", ignoreCase = true) ||
                    it.contains("hires", ignoreCase = true) ||
                    it.contains("tidal", ignoreCase = true)
            } ||
                name.contains("tidal", ignoreCase = true) ||
                name.contains("flac", ignoreCase = true) ||
                name.contains("lossless", ignoreCase = true) ||
                name.contains("hifi", ignoreCase = true)
}

@Serializable
data class StashAddonManifest(
    val name: String,
    val id: String? = null,
    val version: String = "1.0.0",
    val description: String = "",
    val capabilities: List<String> = emptyList(),
)

data class ResolvedExternalStream(
    val sourceId: String,
    val clientName: String,
    val profileId: String,
    val url: String,
    val mimeType: String,
    val headers: Map<String, String> = emptyMap(),
    val bitrate: Int? = null,
    val sampleRate: Int? = null,
    val durationSeconds: Long? = null,
    val isLossless: Boolean = false,
)

object AddonRegistry {
    const val SOURCE_TIDAL = "tidal"
    const val SOURCE_JIOSAAVN = "jiosaavn"
    const val SOURCE_YOUTUBE = "youtube"

    val defaultPriorityOrder: List<String> = listOf(SOURCE_TIDAL, SOURCE_JIOSAAVN, SOURCE_YOUTUBE)

    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }

    fun normalizeBaseUrl(rawUrl: String): String =
        rawUrl
            .trim()
            .let { url ->
                when {
                    url.startsWith("https://", ignoreCase = true) ||
                        url.startsWith("http://", ignoreCase = true) -> url
                    url.isBlank() -> ""
                    else -> "https://$url"
                }
            }.trimEnd('/')

    fun loadAddons(): List<StashAddonEntry> {
        val raw = Settings.shared.addonsJson.trim()
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching { json.decodeFromString<List<StashAddonEntry>>(raw) }.getOrDefault(emptyList())
    }

    fun saveAddons(addons: List<StashAddonEntry>) {
        Settings.shared.addonsJson = json.encodeToString(addons)
    }

    fun upsertAddon(entry: StashAddonEntry): List<StashAddonEntry> {
        val normalized = entry.copy(baseUrl = normalizeBaseUrl(entry.baseUrl))
        val current = loadAddons().filterNot { it.baseUrl.equals(normalized.baseUrl, ignoreCase = true) }
        val updated = current + normalized
        saveAddons(updated)
        return updated
    }

    fun setAddonEnabled(
        baseUrl: String,
        enabled: Boolean,
    ): List<StashAddonEntry> {
        val updated =
            loadAddons().map {
                if (it.baseUrl.equals(baseUrl, ignoreCase = true)) it.copy(enabled = enabled) else it
            }
        saveAddons(updated)
        return updated
    }

    fun removeAddon(baseUrl: String): List<StashAddonEntry> {
        val updated = loadAddons().filterNot { it.baseUrl.equals(baseUrl, ignoreCase = true) }
        saveAddons(updated)
        return updated
    }

    fun moveAddon(
        baseUrl: String,
        delta: Int,
    ): List<StashAddonEntry> {
        val list = loadAddons().toMutableList()
        val index = list.indexOfFirst { it.baseUrl.equals(baseUrl, ignoreCase = true) }
        if (index == -1) return list
        val target = (index + delta).coerceIn(0, list.lastIndex)
        if (target == index) return list
        val item = list.removeAt(index)
        list.add(target, item)
        saveAddons(list)
        return list
    }

    fun loadPlayOrder(): List<String> {
        val raw = Settings.shared.streamPlayOrderJson.trim()
        if (raw.isBlank()) return defaultPriorityOrder
        val parsed = runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(defaultPriorityOrder)
        return if (parsed.isEmpty()) defaultPriorityOrder else parsed
    }

    fun savePlayOrder(order: List<String>) {
        Settings.shared.streamPlayOrderJson = json.encodeToString(order)
    }
}
