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
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs

/**
 * Port of Stash's JioSaavn resolver for high-bitrate (up to 320 kbps AAC) streaming fallback.
 */
object JioSaavnClient {
    private const val API_URL = "https://www.jiosaavn.com/api.php"
    private const val DES_KEY = "38346591"
    private const val SEARCH_TIMEOUT_MS = 6_500L
    private const val PROBE_TIMEOUT_MS = 4_000L

    private val bitrateSuffixRegex = Regex("_\\d+(?=\\.mp4|$)", RegexOption.IGNORE_CASE)
    private val whitespaceRegex = Regex("\\s+")
    private val parensRegex = Regex("\\s*[\\(\\[].*?[\\)\\]]")
    private val nonWordRegex = Regex("[^\\p{L}\\p{N}\\s]")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class SearchMatch(
        val id: String,
        val title: String,
        val artist: String,
        val durationSeconds: Long?,
        val encryptedMediaUrl: String,
        val is320kbps: Boolean,
        val score: Double,
    )

    suspend fun resolve(
        song: SongItem,
        preferHighBitrate: Boolean,
        httpClient: HttpClient = GlobalYouTube.client,
    ): ResolvedExternalStream? {
        val artistName = song.artists.firstOrNull()?.name.orEmpty()
        val query = "${song.title} $artistName".trim()
        if (query.isBlank()) return null

        val match = findBestMatch(query, song, httpClient) ?: return null
        val urls = buildCandidateUrls(match.encryptedMediaUrl, preferHighBitrate && match.is320kbps)
        for ((url, bitrate) in urls) {
            if (probePlayable(url, httpClient)) {
                return ResolvedExternalStream(
                    sourceId = "jiosaavn",
                    clientName = "JIOSAAVN",
                    profileId = "JIOSAAVN_${bitrate / 1000}",
                    url = url,
                    mimeType = "audio/mp4",
                    headers = mapOf("User-Agent" to "Mozilla/5.0"),
                    bitrate = bitrate,
                    sampleRate = 44_100,
                    durationSeconds = match.durationSeconds ?: song.duration?.takeIf { it > 0L },
                    isLossless = false,
                )
            }
        }
        return null
    }

    internal suspend fun findBestMatch(
        query: String,
        song: SongItem,
        httpClient: HttpClient = GlobalYouTube.client,
    ): SearchMatch? =
        withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
            val body =
                runCatching {
                    httpClient
                        .get(API_URL) {
                            parameter("__call", "search.getResults")
                            parameter("_format", "json")
                            parameter("_marker", "0")
                            parameter("api_version", "4")
                            parameter("ctx", "web6dot0")
                            parameter("n", "10")
                            parameter("p", "1")
                            parameter("q", query)
                            header(HttpHeaders.UserAgent, "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                        }.bodyAsText()
                }.getOrNull() ?: return@withTimeoutOrNull null

            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withTimeoutOrNull null
            val results = root["results"]?.jsonArray ?: return@withTimeoutOrNull null

            val targetTitle = normalizeText(song.title)
            val targetArtists = song.artists.map { normalizeText(it.name) }.filter { it.isNotBlank() }
            val targetDuration = song.duration?.takeIf { it > 0L }

            results
                .mapNotNull { element ->
                    val obj = element.jsonObject
                    val moreInfo = obj["more_info"] as? JsonObject
                    val encrypted =
                        moreInfo?.get("encrypted_media_url")?.jsonPrimitive?.contentOrNull
                            ?: obj["encrypted_media_url"]?.jsonPrimitive?.contentOrNull
                            ?: return@mapNotNull null
                    val rawTitle =
                        decodeHtmlEntities(
                            obj["title"]?.jsonPrimitive?.contentOrNull
                                ?: obj["song"]?.jsonPrimitive?.contentOrNull
                                ?: "",
                        )
                    val primaryArtist =
                        decodeHtmlEntities(
                            moreInfo?.get("artistMap")?.jsonObject?.get("primary_artists")?.jsonArray
                                ?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                                ?: obj["subtitle"]?.jsonPrimitive?.contentOrNull
                                ?: obj["primary_artists"]?.jsonPrimitive?.contentOrNull
                                ?: "",
                        )
                    val duration =
                        (moreInfo?.get("duration") ?: obj["duration"])
                            ?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    val is320 =
                        (moreInfo?.get("320kbps") ?: obj["320kbps"])
                            ?.jsonPrimitive?.contentOrNull?.equals("true", ignoreCase = true) != false

                    val score =
                        scoreCandidate(
                            targetTitle = targetTitle,
                            targetArtists = targetArtists,
                            targetDuration = targetDuration,
                            candTitle = normalizeText(rawTitle),
                            candArtist = normalizeText(primaryArtist),
                            candDuration = duration,
                        )
                    if (score < 0.45) return@mapNotNull null
                    SearchMatch(
                        id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        title = rawTitle,
                        artist = primaryArtist,
                        durationSeconds = duration,
                        encryptedMediaUrl = encrypted,
                        is320kbps = is320,
                        score = score,
                    )
                }.maxByOrNull { it.score }
        }

    fun decrypt320Url(encryptedMediaUrl: String): String? {
        val decrypted = CryptoCompat.decryptDesEcbBase64(encryptedMediaUrl, DES_KEY) ?: return null
        val httpsUrl =
            if (decrypted.startsWith("http://", ignoreCase = true)) {
                "https://${decrypted.substring(7)}"
            } else {
                decrypted
            }
        return if (bitrateSuffixRegex.containsMatchIn(httpsUrl)) {
            bitrateSuffixRegex.replace(httpsUrl, "_320")
        } else {
            httpsUrl
        }
    }

    internal fun buildCandidateUrls(
        encryptedMediaUrl: String,
        prefer320: Boolean,
    ): List<Pair<String, Int>> {
        val base = decrypt320Url(encryptedMediaUrl) ?: return emptyList()
        val u320 = base
        val u160 = bitrateSuffixRegex.replace(base, "_160")
        val u96 = bitrateSuffixRegex.replace(base, "_96")
        return buildList {
            if (prefer320) add(u320 to 320_000)
            if (u160 != u320 || !prefer320) add(u160 to 160_000)
            if (u96 != u160) add(u96 to 96_000)
        }.distinctBy { it.first }
    }

    private suspend fun probePlayable(
        url: String,
        httpClient: HttpClient,
    ): Boolean =
        withTimeoutOrNull(PROBE_TIMEOUT_MS) {
            runCatching {
                val response =
                    httpClient.get(url) {
                        header(HttpHeaders.Range, "bytes=0-4095")
                        header(HttpHeaders.UserAgent, "Mozilla/5.0")
                    }
                val ok = response.status == HttpStatusCode.PartialContent || response.status == HttpStatusCode.OK
                val contentType = response.contentType()?.toString().orEmpty()
                ok && !contentType.contains("text/html", ignoreCase = true)
            }.getOrDefault(false)
        } ?: false

    internal fun scoreCandidate(
        targetTitle: String,
        targetArtists: List<String>,
        targetDuration: Long?,
        candTitle: String,
        candArtist: String,
        candDuration: Long?,
    ): Double {
        if (candTitle.isBlank() || targetTitle.isBlank()) return 0.0
        val titleScore =
            when {
                candTitle == targetTitle -> 0.55
                candTitle.contains(targetTitle) || targetTitle.contains(candTitle) -> 0.42
                else -> tokenOverlap(targetTitle, candTitle) * 0.5
            }
        if (titleScore < 0.25) return 0.0
        val artistScore =
            when {
                targetArtists.isEmpty() -> 0.20
                targetArtists.any { candArtist.contains(it) || it.contains(candArtist) } -> 0.30
                else -> targetArtists.maxOfOrNull { tokenOverlap(it, candArtist) }?.times(0.28) ?: 0.0
            }
        val durationScore =
            when {
                targetDuration == null || candDuration == null || candDuration <= 0L -> 0.12
                abs(targetDuration - candDuration) <= 4L -> 0.18
                abs(targetDuration - candDuration) <= 12L -> 0.10
                else -> -0.35
            }
        return titleScore + artistScore + durationScore
    }

    private fun tokenOverlap(
        a: String,
        b: String,
    ): Double {
        val ta = a.split(' ').filter { it.length > 1 }.toSet()
        val tb = b.split(' ').filter { it.length > 1 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        val inter = ta.count { it in tb }
        return inter.toDouble() / maxOf(ta.size, tb.size).toDouble()
    }

    internal fun normalizeText(raw: String): String =
        parensRegex
            .replace(decodeHtmlEntities(raw).lowercase(), "")
            .let { nonWordRegex.replace(it, " ") }
            .let { whitespaceRegex.replace(it, " ") }
            .trim()

    fun decodeHtmlEntities(input: String): String =
        input
            .replace("&amp;", "&")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
}
