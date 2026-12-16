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
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import kotlin.random.Random
import kotlin.time.Clock

/**
 * Resolves Tidal / FLAC lossless (and Hi-Res / AAC fallback) streams from:
 * 1) User-configured Tidal / HiFi server URL (`Settings.shared.tidalServerUrl`),
 * 2) Installed Stash v1 lossless add-ons in `AddonRegistry`,
 * 3) Stash's signed `lossless.json` BitChord Tidal relay (`https://stash-tipjar.rawnaldclark.workers.dev/lossless.json`),
 * 4) Public HiFi API relays (`/search/?s=` + `/track/?id=&quality=LOSSLESS`).
 */
@OptIn(ExperimentalEncodingApi::class)
object TidalStreamClient {
    private const val TIMEOUT_MS = 8_000L
    private const val STASH_LOSSLESS_CONFIG_URL = "https://stash-tipjar.rawnaldclark.workers.dev/lossless.json"
    private const val CONFIG_TTL_MS = 6L * 60L * 60L * 1000L

    private val DEFAULT_HIFI_MIRRORS =
        listOf(
            "https://tidal.kinoplus.online",
            "https://hifi-one.spotisaver.net",
            "https://hifi-two.spotisaver.net",
        )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val baseUrlTagRegex = Regex("<BaseURL>([^<]+)</BaseURL>", RegexOption.IGNORE_CASE)
    private val configMutex = Mutex()
    private val installId: String by lazy {
        val bytes = Random.nextBytes(16)
        bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }

    private data class StashRelayConfig(
        val url: String,
        val token: String?,
        val relayKey: String?,
        val fetchedAtMs: Long,
    )

    private var cachedStashConfig: StashRelayConfig? = null

    suspend fun resolve(
        song: SongItem,
        preferLossless: Boolean,
        httpClient: HttpClient = GlobalYouTube.client,
    ): ResolvedExternalStream? {
        val forceFlac = Settings.shared.forceFlacOnly
        if (!forceFlac && (!Settings.shared.tidalStreamingEnabled || !Settings.shared.flacLosslessStreaming)) {
            return null
        }

        // 1. User-configured Tidal / HiFi server URL takes top priority.
        val configuredServer = AddonRegistry.normalizeBaseUrl(Settings.shared.tidalServerUrl)
        if (configuredServer.isNotBlank()) {
            resolveFromHifiRelay(configuredServer, song, preferLossless = true, requireFlac = forceFlac, httpClient = httpClient)?.let {
                return it
            }
            resolveFromBitChordRelay(
                baseUrl = configuredServer,
                token = null,
                relayKey = null,
                song = song,
                preferLossless = true,
                requireFlac = forceFlac,
                httpClient = httpClient,
            )?.let { return it }
            val syntheticAddon = StashAddonEntry(baseUrl = configuredServer, name = "Tidal", capabilities = listOf("lossless", "flac"))
            StashAddonClient.resolve(syntheticAddon, song, preferLossless = true, httpClient = httpClient)
                ?.takeIf { !forceFlac || it.isLossless }
                ?.let { return it.copy(sourceId = AddonRegistry.SOURCE_TIDAL, clientName = "TIDAL_FLAC") }
        }

        // 2. Any enabled lossless/Tidal add-on registered in Stash add-ons.
        val tidalAddons = AddonRegistry.loadAddons().filter { it.enabled && it.supportsLossless }
        for (addon in tidalAddons) {
            StashAddonClient.resolve(addon, song, preferLossless = true, httpClient = httpClient)
                ?.takeIf { !forceFlac || it.isLossless }
                ?.let { return it.copy(sourceId = AddonRegistry.SOURCE_TIDAL, clientName = "TIDAL_FLAC") }
        }

        // 3. Stash's official lossless.json BitChord Tidal relay (identical to Stash app).
        val stashConfig = fetchStashRelayConfig(httpClient)
        if (stashConfig != null) {
            resolveFromBitChordRelay(
                baseUrl = stashConfig.url,
                token = stashConfig.token,
                relayKey = stashConfig.relayKey,
                song = song,
                preferLossless = preferLossless || forceFlac,
                requireFlac = forceFlac,
                httpClient = httpClient,
            )?.let { return it }
        }

        // 4. Public HiFi mirrors as zero-config fallback when BitChord relay is busy/blocked.
        for (mirror in DEFAULT_HIFI_MIRRORS) {
            resolveFromHifiRelay(mirror, song, preferLossless = true, requireFlac = forceFlac, httpClient = httpClient)?.let {
                return it
            }
        }
        return null
    }

    private suspend fun fetchStashRelayConfig(httpClient: HttpClient): StashRelayConfig? =
        configMutex.withLock {
            val nowMs = Clock.System.now().toEpochMilliseconds()
            val cached = cachedStashConfig
            if (cached != null && nowMs - cached.fetchedAtMs < CONFIG_TTL_MS) {
                return@withLock cached
            }
            val fetched =
                withTimeoutOrNull(4_000L) {
                    runCatching {
                        val res = httpClient.get(STASH_LOSSLESS_CONFIG_URL)
                        if (!res.status.isSuccess()) return@runCatching null
                        val obj = json.parseToJsonElement(res.bodyAsText()).jsonObject
                        val url = AddonRegistry.normalizeBaseUrl(obj["tidal_relay_url"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        if (url.isBlank()) return@runCatching null
                        val token = obj["tidal_relay_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        val key = obj["relay_key"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        StashRelayConfig(url = url, token = token, relayKey = key, fetchedAtMs = nowMs)
                    }.getOrNull()
                }
            if (fetched != null) {
                cachedStashConfig = fetched
            }
            cachedStashConfig
        }

    private suspend fun resolveFromBitChordRelay(
        baseUrl: String,
        token: String?,
        relayKey: String?,
        song: SongItem,
        preferLossless: Boolean,
        requireFlac: Boolean,
        httpClient: HttpClient,
    ): ResolvedExternalStream? =
        withTimeoutOrNull(TIMEOUT_MS) {
            val artistName = song.artists.firstOrNull()?.name.orEmpty()
            val query = "$artistName ${song.title}".trim()
            if (query.isBlank()) return@withTimeoutOrNull null

            val searchBody =
                runCatching {
                    val res =
                        httpClient.get("$baseUrl/search") {
                            parameter("q", query)
                            header(HttpHeaders.Accept, "application/json")
                            if (!token.isNullOrBlank()) header("X-Access-Token", token)
                        }
                    if (!res.status.isSuccess()) return@runCatching null
                    res.bodyAsText()
                }.getOrNull() ?: return@withTimeoutOrNull null

            val rootObj = runCatching { json.parseToJsonElement(searchBody).jsonObject }.getOrNull() ?: return@withTimeoutOrNull null
            val tracks = rootObj["tracks"] as? JsonArray ?: return@withTimeoutOrNull null

            val targetTitle = JioSaavnClient.normalizeText(song.title)
            val targetArtists = song.artists.map { JioSaavnClient.normalizeText(it.name) }.filter { it.isNotBlank() }
            val targetDuration = song.duration?.takeIf { it > 0L }

            val best =
                tracks
                    .mapNotNull { el ->
                        val obj = el as? JsonObject ?: return@mapNotNull null
                        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val artist = obj["artist"]?.jsonPrimitive?.contentOrNull.orEmpty()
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

            val trackId = best.first
            val ts = Clock.System.now().epochSeconds
            val authSig =
                relayKey?.let { key ->
                    val payload = "$installId:$trackId:$ts"
                    CryptoCompat
                        .hmacSha256(key.encodeToByteArray(), payload.encodeToByteArray())
                        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
                }

            val streamBody =
                runCatching {
                    val res =
                        httpClient.get("$baseUrl/stream/${trackId.encodeURLPathPart()}") {
                            if (!preferLossless) {
                                parameter("aac", "only")
                                parameter("hires", "0")
                            } else if (!requireFlac) {
                                parameter("aac", "1")
                            }
                            header(HttpHeaders.Accept, "application/json")
                            if (!token.isNullOrBlank()) header("X-Access-Token", token)
                            if (authSig != null) {
                                header("X-Stash-Install", installId)
                                header("X-Stash-Ts", ts.toString())
                                header("X-Stash-Auth", authSig)
                            }
                        }
                    if (!res.status.isSuccess()) return@runCatching null
                    res.bodyAsText()
                }.getOrNull() ?: return@withTimeoutOrNull null

            val streamObj = runCatching { json.parseToJsonElement(streamBody).jsonObject }.getOrNull() ?: return@withTimeoutOrNull null
            val rawUrl = streamObj["url"]?.jsonPrimitive?.contentOrNull?.takeIf {
                it.startsWith("http://") || it.startsWith("https://")
            } ?: return@withTimeoutOrNull null
            val codec = streamObj["codec"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
            val container = streamObj["container"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
            val bitDepth = streamObj["bitDepth"]?.jsonPrimitive?.intOrNull ?: 16
            val sampleRate = streamObj["sampleRate"]?.jsonPrimitive?.intOrNull ?: 44_100
            val bitrateKbps = streamObj["bitrate"]?.jsonPrimitive?.intOrNull ?: 0
            val isFlac = codec == "flac" || container == "flac"
            if (requireFlac && !isFlac) return@withTimeoutOrNull null

            ResolvedExternalStream(
                sourceId = AddonRegistry.SOURCE_TIDAL,
                clientName = if (isFlac) "TIDAL_FLAC" else "TIDAL_AAC",
                profileId = if (isFlac) "TIDAL_LOSSLESS" else "TIDAL_AAC",
                url = rawUrl,
                mimeType = if (isFlac) "audio/flac" else "audio/mp4",
                bitrate = if (bitrateKbps > 0) bitrateKbps * 1000 else if (isFlac) 1_411_000 else 320_000,
                sampleRate = sampleRate,
                durationSeconds = best.second ?: song.duration?.takeIf { it > 0L },
                isLossless = isFlac,
            )
        }

    private suspend fun resolveFromHifiRelay(
        baseUrl: String,
        song: SongItem,
        preferLossless: Boolean,
        requireFlac: Boolean,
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
            if (requireFlac && !isFlac) return@withTimeoutOrNull null

            ResolvedExternalStream(
                sourceId = AddonRegistry.SOURCE_TIDAL,
                clientName = if (isFlac) "TIDAL_FLAC" else "TIDAL_AAC",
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
