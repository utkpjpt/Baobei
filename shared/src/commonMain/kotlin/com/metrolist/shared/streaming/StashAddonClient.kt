/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.streaming

import com.metrolist.shared.model.SongItem
import com.metrolist.shared.state.GlobalYouTube
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Stash Add-ons v1 KMP HTTP client: manifest discovery, search matching, and stream resolution.
 */
object StashAddonClient {
    private const val MANIFEST_TIMEOUT_MS = 6_000L
    private const val STREAM_TIMEOUT_MS = 7_500L
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchManifest(
        rawBaseUrl: String,
        httpClient: HttpClient = GlobalYouTube.client,
    ): Result<StashAddonEntry> =
        runCatching {
            val baseUrl = AddonRegistry.normalizeBaseUrl(rawBaseUrl)
            require(baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
                "Invalid add-on URL"
            }
            val manifestUrl = "$baseUrl/manifest.json"
            val response =
                withTimeoutOrNull(MANIFEST_TIMEOUT_MS) {
                    httpClient.get(manifestUrl) {
                        header(HttpHeaders.Accept, "application/json")
                    }
                } ?: error("Add-on manifest request timed out")
            check(response.status.isSuccess()) { "Manifest HTTP ${response.status.value}" }
            val body = response.bodyAsText()
            val manifest = json.decodeFromString<StashAddonManifest>(body)
            StashAddonEntry(
                baseUrl = baseUrl,
                name = manifest.name.ifBlank { baseUrl },
                version = manifest.version.ifBlank { "1.0.0" },
                description = manifest.description,
                capabilities = manifest.capabilities,
                enabled = true,
            )
        }

    suspend fun resolve(
        entry: StashAddonEntry,
        song: SongItem,
        preferLossless: Boolean,
        httpClient: HttpClient = GlobalYouTube.client,
    ): ResolvedExternalStream? {
        if (!entry.enabled) return null
        val baseUrl = AddonRegistry.normalizeBaseUrl(entry.baseUrl)
        if (baseUrl.isBlank()) return null

        val artistName = song.artists.firstOrNull()?.name.orEmpty()
        val query = "${song.title} $artistName".trim()
        if (query.isBlank()) return null

        return withTimeoutOrNull(STREAM_TIMEOUT_MS) {
            val searchBody =
                runCatching {
                    val res =
                        httpClient.get("$baseUrl/search") {
                            parameter("q", query)
                            parameter("title", song.title)
                            if (artistName.isNotBlank()) parameter("artist", artistName)
                            header(HttpHeaders.Accept, "application/json")
                        }
                    if (!res.status.isSuccess()) return@runCatching null
                    res.bodyAsText()
                }.getOrNull() ?: return@withTimeoutOrNull null

            val rootElement = runCatching { json.parseToJsonElement(searchBody) }.getOrNull() ?: return@withTimeoutOrNull null
            val items = extractItemsArray(rootElement) ?: return@withTimeoutOrNull null

            val targetTitle = JioSaavnClient.normalizeText(song.title)
            val targetArtists = song.artists.map { JioSaavnClient.normalizeText(it.name) }.filter { it.isNotBlank() }
            val targetDuration = song.duration?.takeIf { it > 0L }

            val best =
                items
                    .mapNotNull { itemEl ->
                        val obj = itemEl as? JsonObject ?: return@mapNotNull null
                        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val title =
                            obj["title"]?.jsonPrimitive?.contentOrNull
                                ?: obj["name"]?.jsonPrimitive?.contentOrNull
                                ?: ""
                        val artist =
                            obj["artist"]?.jsonPrimitive?.contentOrNull
                                ?: obj["artists"]?.jsonPrimitive?.contentOrNull
                                ?: ""
                        val duration = obj["duration"]?.jsonPrimitive?.longOrNull
                        val score =
                            JioSaavnClient.scoreCandidate(
                                targetTitle = targetTitle,
                                targetArtists = targetArtists,
                                targetDuration = targetDuration,
                                candTitle = JioSaavnClient.normalizeText(title),
                                candArtist = JioSaavnClient.normalizeText(artist),
                                candDuration = duration,
                            )
                        if (score < 0.45) return@mapNotNull null
                        Triple(id, duration, score)
                    }.maxByOrNull { it.third } ?: return@withTimeoutOrNull null

            val streamBody =
                runCatching {
                    val res =
                        httpClient.get("$baseUrl/stream/${best.first}") {
                            parameter("quality", if (preferLossless) "LOSSLESS" else "HIGH")
                            header(HttpHeaders.Accept, "application/json")
                        }
                    if (!res.status.isSuccess()) return@runCatching null
                    res.bodyAsText()
                }.getOrNull() ?: return@withTimeoutOrNull null

            val streamObj = runCatching { json.parseToJsonElement(streamBody).jsonObject }.getOrNull() ?: return@withTimeoutOrNull null
            val streamUrl =
                streamObj["url"]?.jsonPrimitive?.contentOrNull
                    ?: streamObj["streamUrl"]?.jsonPrimitive?.contentOrNull
                    ?: return@withTimeoutOrNull null
            if (!streamUrl.startsWith("http://") && !streamUrl.startsWith("https://")) {
                return@withTimeoutOrNull null
            }

            val mime =
                streamObj["mimeType"]?.jsonPrimitive?.contentOrNull
                    ?: streamObj["mime"]?.jsonPrimitive?.contentOrNull
                    ?: if (entry.supportsLossless && preferLossless) "audio/flac" else "audio/mp4"
            val qualityTag = streamObj["quality"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val isLossless =
                streamObj["isLossless"]?.jsonPrimitive?.booleanOrNull
                    ?: (
                        mime.contains("flac", ignoreCase = true) ||
                            qualityTag.contains("lossless", ignoreCase = true) ||
                            qualityTag.contains("hires", ignoreCase = true) ||
                            qualityTag.contains("flac", ignoreCase = true)
                    )
            val headers =
                (streamObj["headers"] as? JsonObject)
                    ?.mapValues { (_, v) -> v.jsonPrimitive.contentOrNull.orEmpty() }
                    ?.filterValues { it.isNotBlank() }
                    .orEmpty()

            ResolvedExternalStream(
                sourceId = "addon:${entry.baseUrl}",
                clientName = "STASH_ADDON",
                profileId = "ADDON_${entry.name.uppercase().replace(Regex("[^A-Z0-9]+"), "_").take(16)}",
                url = streamUrl,
                mimeType = mime,
                headers = headers,
                bitrate = streamObj["bitrate"]?.jsonPrimitive?.intOrNull,
                sampleRate = streamObj["sampleRate"]?.jsonPrimitive?.intOrNull,
                durationSeconds = best.second ?: song.duration?.takeIf { it > 0L },
                isLossless = isLossless,
            )
        }
    }

    private fun extractItemsArray(element: JsonElement): JsonArray? =
        when (element) {
            is JsonArray -> element
            is JsonObject ->
                element["items"] as? JsonArray
                    ?: element["results"] as? JsonArray
                    ?: element["tracks"] as? JsonArray
                    ?: element["data"] as? JsonArray
            else -> null
        }
}
