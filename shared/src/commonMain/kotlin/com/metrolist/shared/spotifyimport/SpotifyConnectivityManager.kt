/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.spotifyimport

import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.streaming.CryptoCompat
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Clock

/**
 * Stash-style RFC 6238 Spotify Web Player TOTP generator (version 61).
 */
object SpotifyTotp {
    const val TOTP_VERSION = "61"
    const val TOTP_INTERVAL = 30L

    private val SECRET_CIPHER =
        intArrayOf(
            44, 55, 47, 42, 70, 40, 34, 114, 76, 74,
            50, 111, 120, 97, 75, 76, 94, 102, 43, 69,
            49, 120, 118, 80, 64, 78,
        )

    fun deriveSecret(): ByteArray {
        val decimalString =
            SECRET_CIPHER
                .mapIndexed { index, value -> value xor ((index % 33) + 9) }
                .joinToString("") { it.toString() }
        val hexBytes = decimalString.encodeToByteArray().joinToString("") { byte ->
            val v = byte.toInt() and 0xFF
            v.toString(16).padStart(2, '0')
        }
        return ByteArray(hexBytes.length / 2) { i ->
            hexBytes.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun generate(serverTimeSeconds: Long): String {
        val secret = deriveSecret()
        val counter = serverTimeSeconds / TOTP_INTERVAL
        val counterBytes = ByteArray(8)
        var value = counter
        for (i in 7 downTo 0) {
            counterBytes[i] = (value and 0xFFL).toByte()
            value = value ushr 8
        }
        val hash = CryptoCompat.hmacSha1(secret, counterBytes)
        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary =
            ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
        val otp = binary % 1_000_000
        return otp.toString().padStart(6, '0')
    }
}

data class SpotifyConnectionState(
    val connected: Boolean = false,
    val username: String = "",
    val displayName: String = "",
    val accessToken: String = "",
    val clientToken: String = "",
    val expiresAtMs: Long = 0L,
    val isRefreshing: Boolean = false,
    val lastError: String? = null,
)

/**
 * KMP Spotify Connectivity Manager modeled after Stash's `SpotifyAuthManager`.
 * Exchanges `sp_dc` cookies via TOTP v61 -> `/api/token` + `clienttoken` + GraphQL `profileAttributes`,
 * while keeping `Settings.shared.spotifySpDcCookie`, `spotifySpTCookie`, and `spotifyUsername` synchronized.
 */
@OptIn(ExperimentalEncodingApi::class)
object SpotifyConnectivityManager {
    private const val WEB_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/145.0.0.0 Safari/537.36"
    private const val WEB_CLIENT_VERSION = "1.2.96.390.gd46a85db"
    private const val DEFAULT_CLIENT_ID = "d8a5ed958d274c2e8ee717e6a4b0971d"
    private const val PROFILE_ATTRIBUTES_HASH = "53a7a8f2880f27fb3b4e7c6f4fb7a6f357a93a6703e846a9c63f672753bb0f50"
    private const val TIMEOUT_MS = 10_000L

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _state =
        MutableStateFlow(
            SpotifyConnectionState(
                connected = Settings.shared.spotifySpDcCookie.isNotBlank(),
                username = Settings.shared.spotifyUsername,
                displayName = Settings.shared.spotifyUsername,
            ),
        )
    val state: StateFlow<SpotifyConnectionState> = _state.asStateFlow()

    fun syncFromSettings() {
        val spDc = Settings.shared.spotifySpDcCookie.trim()
        val username = Settings.shared.spotifyUsername.trim()
        _state.value =
            _state.value.copy(
                connected = spDc.isNotBlank(),
                username = username,
                displayName = _state.value.displayName.ifBlank { username },
            )
    }

    suspend fun connectWithCookie(
        rawInput: String,
        spT: String? = null,
        httpClient: HttpClient = GlobalYouTube.client,
    ): Result<SpotifyConnectionState> {
        val spDc = extractSpDcValue(rawInput)
        if (spDc.isBlank()) {
            val err = "Invalid or empty sp_dc cookie"
            _state.value = _state.value.copy(lastError = err, isRefreshing = false)
            return Result.failure(IllegalArgumentException(err))
        }

        _state.value = _state.value.copy(isRefreshing = true, lastError = null)
        return runCatching {
            val existingSpT = spT?.trim()?.takeIf { it.isNotBlank() } ?: Settings.shared.spotifySpTCookie.trim()
            val serverTime = fetchServerTimeSeconds(httpClient) ?: Clock.System.now().epochSeconds
            val totp = SpotifyTotp.generate(serverTime)

            val tokenResponse =
                withTimeoutOrNull(TIMEOUT_MS) {
                    httpClient.get("https://open.spotify.com/api/token") {
                        parameter("reason", "init")
                        parameter("productType", "web-player")
                        parameter("totp", totp)
                        parameter("totpServer", serverTime.toString())
                        parameter("totpVer", SpotifyTotp.TOTP_VERSION)
                        header(
                            HttpHeaders.Cookie,
                            buildString {
                                append("sp_dc=").append(spDc)
                                if (existingSpT.isNotBlank()) append("; sp_t=").append(existingSpT)
                            },
                        )
                        header(HttpHeaders.UserAgent, WEB_UA)
                        header(HttpHeaders.Accept, "application/json")
                        header("App-Platform", "WebPlayer")
                    }
                } ?: error("Spotify token request timed out")

            val resolvedSpT =
                tokenResponse.headers.getAll(HttpHeaders.SetCookie)
                    ?.firstNotNullOfOrNull { setCookie ->
                        Regex("""sp_t=([^;]+)""").find(setCookie)?.groupValues?.getOrNull(1)
                    } ?: existingSpT

            val tokenBody = tokenResponse.bodyAsText()
            if (!tokenResponse.status.isSuccess()) {
                error("Spotify rejected sp_dc (HTTP ${tokenResponse.status.value})")
            }

            val tokenObj = json.parseToJsonElement(tokenBody).jsonObject
            val isAnonymous = tokenObj["isAnonymous"]?.jsonPrimitive?.booleanOrNull ?: true
            val accessToken = tokenObj["accessToken"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val expiresAtMs = tokenObj["accessTokenExpirationTimestampMs"]?.jsonPrimitive?.longOrNull ?: 0L
            val clientId = tokenObj["clientId"]?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: DEFAULT_CLIENT_ID
            val directUsername = tokenObj["username"]?.jsonPrimitive?.contentOrNull.orEmpty()

            if (isAnonymous || accessToken.isBlank()) {
                error("sp_dc cookie is expired or signed out")
            }

            val clientToken = fetchClientToken(clientId, resolvedSpT, httpClient).orEmpty()
            val profile =
                if (clientToken.isNotBlank()) {
                    fetchProfileAttributes(accessToken, clientToken, httpClient)
                } else {
                    null
                }

            val jwtUsername = extractUsernameFromJwt(accessToken).orEmpty()
            val resolvedUsername =
                profile?.first?.ifBlank { null }
                    ?: directUsername.ifBlank { null }
                    ?: jwtUsername
            val resolvedDisplayName = profile?.second?.ifBlank { null } ?: resolvedUsername.ifBlank { "Spotify User" }

            Settings.shared.spotifySpDcCookie = spDc
            if (resolvedSpT.isNotBlank()) Settings.shared.spotifySpTCookie = resolvedSpT
            if (resolvedUsername.isNotBlank()) Settings.shared.spotifyUsername = resolvedUsername

            val newState =
                SpotifyConnectionState(
                    connected = true,
                    username = resolvedUsername.ifBlank { "spotify_user" },
                    displayName = resolvedDisplayName,
                    accessToken = accessToken,
                    clientToken = clientToken,
                    expiresAtMs = expiresAtMs,
                    isRefreshing = false,
                    lastError = null,
                )
            _state.value = newState
            newState
        }.onFailure { err ->
            _state.value =
                _state.value.copy(
                    isRefreshing = false,
                    lastError = err.message ?: "Spotify connection failed",
                )
        }
    }

    suspend fun refreshIfConfigured(httpClient: HttpClient = GlobalYouTube.client): Result<SpotifyConnectionState> {
        val spDc = Settings.shared.spotifySpDcCookie.trim()
        if (spDc.isBlank()) {
            disconnect()
            return Result.failure(IllegalStateException("Not connected"))
        }
        return connectWithCookie(spDc, Settings.shared.spotifySpTCookie, httpClient)
    }

    fun disconnect() {
        Settings.shared.spotifySpDcCookie = ""
        Settings.shared.spotifySpTCookie = ""
        Settings.shared.spotifyUsername = ""
        Settings.shared.spotifySession = ""
        _state.value = SpotifyConnectionState(connected = false)
    }

    internal fun extractSpDcValue(rawInput: String): String {
        val trimmed = rawInput.trim().trim('"', '\'')
        if (trimmed.isBlank()) return ""
        val match = Regex("""(?:^|[;\s])sp_dc=([^;\s]+)""").find(trimmed)
        return match?.groupValues?.getOrNull(1)?.trim() ?: trimmed
    }

    internal fun extractUsernameFromJwt(accessToken: String): String? =
        runCatching {
            val parts = accessToken.split('.')
            if (parts.size < 2) return null
            val padded =
                parts[1]
                    .replace('-', '+')
                    .replace('_', '/')
                    .let { s ->
                        val rem = s.length % 4
                        if (rem == 0) s else s + "=".repeat(4 - rem)
                    }
            val payload = Base64.decode(padded).decodeToString()
            val obj = json.parseToJsonElement(payload).jsonObject
            obj["sub"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: obj["username"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }.getOrNull()

    private suspend fun fetchServerTimeSeconds(httpClient: HttpClient): Long? =
        withTimeoutOrNull(4_000L) {
            runCatching {
                val res =
                    httpClient.head("https://open.spotify.com/") {
                        header(HttpHeaders.UserAgent, WEB_UA)
                    }
                val dateHeader = res.headers[HttpHeaders.Date] ?: return@runCatching null
                parseHttpDateSeconds(dateHeader)
            }.getOrNull()
        }

    internal fun parseHttpDateSeconds(httpDate: String): Long? =
        runCatching {
            // Format: "EEE, dd MMM yyyy HH:mm:ss z" e.g. "Sat, 12 Dec 2026 14:10:00 GMT"
            val tokens = httpDate.substringAfter(',').trim().split(Regex("\\s+"))
            if (tokens.size < 4) return null
            val day = tokens[0].toInt()
            val month =
                when (tokens[1].lowercase().take(3)) {
                    "jan" -> Month.JANUARY
                    "feb" -> Month.FEBRUARY
                    "mar" -> Month.MARCH
                    "apr" -> Month.APRIL
                    "may" -> Month.MAY
                    "jun" -> Month.JUNE
                    "jul" -> Month.JULY
                    "aug" -> Month.AUGUST
                    "sep" -> Month.SEPTEMBER
                    "oct" -> Month.OCTOBER
                    "nov" -> Month.NOVEMBER
                    "dec" -> Month.DECEMBER
                    else -> return null
                }
            val year = tokens[2].toInt()
            val hms = tokens[3].split(':')
            if (hms.size < 3) return null
            val dt = LocalDateTime(year, month, day, hms[0].toInt(), hms[1].toInt(), hms[2].toInt())
            dt.toInstant(TimeZone.UTC).epochSeconds
        }.getOrNull()

    private suspend fun fetchClientToken(
        clientId: String,
        deviceId: String,
        httpClient: HttpClient,
    ): String? =
        withTimeoutOrNull(5_000L) {
            runCatching {
                val payload =
                    buildJsonObject {
                        putJsonObject("client_data") {
                            put("client_version", WEB_CLIENT_VERSION)
                            put("client_id", clientId)
                            putJsonObject("js_sdk_data") {
                                put("device_brand", "unknown")
                                put("device_model", "unknown")
                                put("os", "windows")
                                put("os_version", "NT 10.0")
                                put("device_id", deviceId.ifBlank { "baobei-web-client" })
                                put("device_type", "computer")
                            }
                        }
                    }.toString()
                val res =
                    httpClient.post("https://clienttoken.spotify.com/v1/clienttoken") {
                        contentType(ContentType.Application.Json)
                        header(HttpHeaders.Accept, "application/json")
                        header(HttpHeaders.UserAgent, WEB_UA)
                        setBody(payload)
                    }
                if (!res.status.isSuccess()) return@runCatching null
                val obj = json.parseToJsonElement(res.bodyAsText()).jsonObject
                if (obj["response_type"]?.jsonPrimitive?.contentOrNull == "RESPONSE_GRANTED_TOKEN_RESPONSE") {
                    obj["granted_token"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
                } else {
                    null
                }
            }.getOrNull()
        }

    private suspend fun fetchProfileAttributes(
        accessToken: String,
        clientToken: String,
        httpClient: HttpClient,
    ): Pair<String, String>? =
        withTimeoutOrNull(5_000L) {
            runCatching {
                val res =
                    httpClient.get("https://api-partner.spotify.com/pathfinder/v2/query") {
                        parameter("operationName", "profileAttributes")
                        parameter("variables", "{}")
                        parameter(
                            "extensions",
                            """{"persistedQuery":{"version":1,"sha256Hash":"$PROFILE_ATTRIBUTES_HASH"}}""",
                        )
                        header(HttpHeaders.Authorization, "Bearer $accessToken")
                        header("Client-Token", clientToken)
                        header(HttpHeaders.Accept, "application/json")
                        header("App-Platform", "WebPlayer")
                        header("Spotify-App-Version", WEB_CLIENT_VERSION)
                        header(HttpHeaders.Origin, "https://open.spotify.com")
                        header(HttpHeaders.Referrer, "https://open.spotify.com/")
                        header(HttpHeaders.UserAgent, WEB_UA)
                    }
                if (!res.status.isSuccess()) return@runCatching null
                val root = json.parseToJsonElement(res.bodyAsText()) as? JsonObject ?: return@runCatching null
                val profile =
                    ((root["data"] as? JsonObject)?.get("me") as? JsonObject)?.get("profile") as? JsonObject
                        ?: return@runCatching null
                val username =
                    (profile["username"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                        ?: (profile["uri"] as? JsonPrimitive)?.contentOrNull?.removePrefix("spotify:user:")
                            ?.trim()?.takeIf { it.isNotEmpty() && ':' !in it }
                        ?: return@runCatching null
                val name = (profile["name"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: username
                username to name
            }.getOrNull()
        }
}
