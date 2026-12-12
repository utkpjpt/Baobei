/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.streaming

import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Resolves Tidal / FLAC lossless (and Hi-Res / AAC fallback) streams from either:
 * 1) A user-configured Tidal/HiFi server relay URL (`Settings.shared.tidalServerUrl`), or
 * 2) Any enabled Tidal/Lossless Stash add-on installed in `AddonRegistry`.
 */
@OptIn(ExperimentalEncodingApi::class)
object TidalStreamClient {
    private const val TIMEOUT_MS = 8_000L
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val baseUrlTagRegex = Regex("<BaseURL>([^<]+)</BaseURL>", RegexOption.IGNORE_CASE)

    suspend fun resolve(
        song: SongItem,
        preferLossless: Boolean,
        httpClient: HttpClient = GlobalYouTube.client,
    ): ResolvedExternalStream? {
        if (!Settings.shared.tidalStreamingEnabled || !Settings.shared.flacLosslessStreaming) {
            return null
        }

        // First try any dedicated Tidal relay server URL configured by the user.
        val configuredServer = AddonRegistry.normalizeBaseUrl(Settings.shared.tidalServerUrl)
        if (configuredServer.isNotBlank()) {
            resolveFromHifiRelay(configuredServer, song, preferLossless, httpClient)?.let { return it }
            // Also allow Stash-addon protocol at the same base URL.
            val syntheticAddon = StashAddonEntry(baseUrl = configuredServer, name = "Tidal", capabilities = listOf("lossless", "flac"))
            StashAddonClient.resolve(syntheticAddon, song, preferLossless = true, httpClient = httpClient)?.let {
                return it.copy(sourceId = AddonRegistry.SOURCE_TIDAL, clientName = "TIDAL_FLAC")
            }
        }

        // Otherwise try any enabled lossless/Tidal add-on registered in Stash add-ons.
        val tidalAddons =
            AddonRegistry
                .loadAddons()
                .filter { it.enabled && it.supportsLossless }
        for (addon in tidalAddons) {
            StashAddonClient.resolve(addon, song, preferLossless = true, httpClient = httpClient)?.let {
                return it.copy(sourceId = AddonRegistry.SOURCE_TIDAL, clientName = "TIDAL_FLAC")
            }
        }
        return null
    }

    private suspend fun resolveFromHifiRelay(
        baseUrl: String,
        song: SongItem,
        preferLossless: Boolean,
        httpClient: HttpClient,
    ): ResolvedExternalStream? =
        withTimeoutOrNull(TIMEOUT_MS) {
            val artistName = song.artists.firstOrNull()?.name.orEmpty()
            val query = "${song.title} $artistName".trim()
            if (query.isBlank()) return@withTimeoutOrNull null

            val searchBody =
                runCatching {
                    val res =
                        httpClient.get("$baseUrl/search/") {
                            parameter("s", query)
                            header(HttpHeaders.Accept, "application/json")
                        }
                    if (!res.status.isSuccess()) return@runCatching null
                    res.bodyAsText()
                }.getOrNull() ?: return@withTimeoutOrNull null

            val rootObj = runCatching { json.parseToJsonElement(searchBody).jsonObject }.getOrNull() ?: return@withTimeoutOrNull null
            val items =
                (rootObj["data"] as? JsonObject)?.get("items") as? JsonArray
                    ?: rootObj["items"] as? JsonArray
                    ?: return@withTimeoutOrNull null

            val targetTitle = JioSaavnClient.normalizeText(song.title)
            val targetArtists = song.artists.map { JioSaavnClient.normalizeText(it.name) }.filter { it.isNotBlank() }
            val targetDuration = song.duration?.takeIf { it > 0L }

            val best =
                items
                    .mapNotNull { el ->
                        val obj = el as? JsonObject ?: return@mapNotNull null
                        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val artist =
                            obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                                ?: obj["artists"]?.jsonArray?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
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
                        if (score < 0.48) return@mapNotNull null
                        Triple(id, duration, score)
                    }.maxByOrNull { it.third } ?: return@withTimeoutOrNull null

            val qualityParam = if (preferLossless) "LOSSLESS" else "HIGH"
            val trackBody =
                runCatching {
                    val res =
                        httpClient.get("$baseUrl/track/") {
                            parameter("id", best.first)
                            parameter("quality", qualityParam)
                            header(HttpHeaders.Accept, "application/json")
                        }
                    if (!res.status.isSuccess()) return@runCatching null
                    res.bodyAsText()
                }.getOrNull() ?: return@withTimeoutOrNull null

            val trackRoot = runCatching { json.parseToJsonElement(trackBody).jsonObject }.getOrNull() ?: return@withTimeoutOrNull null
            val dataObj = (trackRoot["data"] as? JsonObject) ?: trackRoot
            val manifestB64 = dataObj["manifest"]?.jsonPrimitive?.contentOrNull
            val manifestMime = dataObj["manifestMimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val directUrl = dataObj["OriginalTrackUrl"]?.jsonPrimitive?.contentOrNull
                ?: dataObj["url"]?.jsonPrimitive?.contentOrNull

            var resolvedUrl = directUrl
            var resolvedMime = if (preferLossless) "audio/flac" else "audio/mp4"

            if (resolvedUrl.isNullOrBlank() && !manifestB64.isNullOrBlank()) {
                val decoded = runCatching { Base64.decode(manifestB64).decodeToString() }.getOrNull()
                if (!decoded.isNullOrBlank()) {
                    if (manifestMime.contains("bts", ignoreCase = true) || decoded.trimStart().startsWith("{")) {
                        val bts = runCatching { json.parseToJsonElement(decoded).jsonObject }.getOrNull()
                        resolvedUrl = bts?.get("urls")?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull
                        resolvedMime = bts?.get("mimeType")?.jsonPrimitive?.contentOrNull ?: resolvedMime
                    } else if (decoded.contains("<BaseURL>", ignoreCase = true)) {
                        // Extract progressive <BaseURL> if a single-segment DASH MPD was returned.
                        resolvedUrl = baseUrlTagRegex.find(decoded)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")
                        if (decoded.contains("flac", ignoreCase = true)) resolvedMime = "audio/flac"
                    }
                }
            }

            val finalUrl = resolvedUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: return@withTimeoutOrNull null
            val bitDepth = dataObj["bitDepth"]?.jsonPrimitive?.intOrNull
            val sampleRate = dataObj["sampleRate"]?.jsonPrimitive?.intOrNull ?: 44_100
            val isFlac = resolvedMime.contains("flac", ignoreCase = true) || (bitDepth != null && bitDepth >= 16)

            ResolvedExternalStream(
                sourceId = AddonRegistry.SOURCE_TIDAL,
                clientName = "TIDAL_FLAC",
                profileId = if (isFlac) "TIDAL_LOSSLESS" else "TIDAL_AAC",
                url = finalUrl,
                mimeType = resolvedMime,
                bitrate = if (isFlac) 1_411_000 else 320_000,
                sampleRate = sampleRate,
                durationSeconds = best.second ?: song.duration?.takeIf { it > 0L },
                isLossless = isFlac,
            )
        }
}
