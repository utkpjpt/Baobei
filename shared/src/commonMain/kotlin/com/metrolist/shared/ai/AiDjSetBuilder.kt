package com.metrolist.shared.ai

import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.api.lyrics.AiProtocol
import com.metrolist.shared.api.lyrics.AiProviderPresets
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.PlaylistEntity
import com.metrolist.shared.db.entities.PlaylistSongMap
import com.metrolist.shared.db.entities.Song
import com.metrolist.shared.db.entities.SongEntity
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playback.automix.DjSetOrderer
import com.metrolist.shared.playback.automix.DjSetTrackFeatures
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.state.GlobalYouTubeRepository
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Clock

private val CONCERT_ROLES = listOf("opener", "rising", "peak", "closer")

private data class ChosenSong(
    val title: String,
    val artist: String,
    val role: String,
)

data class AiDjSetResult(
    val playlistName: String,
    val orderedSongs: List<SongItem>,
    val rolesById: Map<String, String>,
    val unmatchedTitles: List<String>,
    val method: String,
    val seedSong: SongItem?,
)

/**
 * MELORA-ported AI DJ Mix & Concert Setlist builder adapted for Baobei KMP (`GlobalYouTubeRepository` +
 * `MusicDatabase` + configured AI provider or keyless smart search & BPM/key ordering).
 */
object AiDjSetBuilder {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun buildSet(
        database: MusicDatabase,
        prompt: String?,
        seedSongId: String?,
        songCount: Int = 12,
        concertMode: Boolean = true,
        onLog: suspend (String) -> Unit = {},
    ): AiDjSetResult? =
        withContext(Dispatchers.IO) {
            val trimmedPrompt = prompt?.trim().orEmpty()
            val targetCount = songCount.coerceIn(4, 30)
            val librarySongs = runCatching { database.dao().allSongs().first() }.getOrDefault(emptyList())
            val seedDbSong = if (!seedSongId.isNullOrBlank()) runCatching { database.dao().song(seedSongId).first() }.getOrNull() else null
            val seedSongItem =
                seedDbSong?.toSongItem()
                    ?: seedSongId?.takeIf { it.isNotBlank() }?.let { id ->
                        runCatching { GlobalYouTubeRepository.instance.getSongMetadata(id) }.getOrNull()
                    }

            if (trimmedPrompt.isEmpty() && seedSongItem == null) {
                onLog("Enter a vibe or pick a seed song to build a mix.")
                return@withContext null
            }

            val conceptLabel =
                trimmedPrompt.ifBlank {
                    seedSongItem?.artists?.firstOrNull()?.name ?: seedSongItem?.title.orEmpty()
                }
            onLog("Gathering tracks for \"$conceptLabel\"...")

            val candidatePool = LinkedHashMap<String, SongItem>()
            if (seedSongItem != null) {
                runCatching { GlobalYouTubeRepository.instance.startRadio(seedSongItem.id) }
                    .getOrDefault(emptyList())
                    .forEach { if (it.id != seedSongItem.id) candidatePool.putIfAbsent(it.id, it) }
            }

            if (conceptLabel.isNotBlank()) {
                for (query in buildPromptSearchQueries(conceptLabel)) {
                    if (candidatePool.size >= targetCount * 2) break
                    val page =
                        runCatching {
                            GlobalYouTubeRepository.instance.searchFiltered(query, SearchFilter.SONG)
                        }.getOrNull()
                    page?.items?.filterIsInstance<SongItem>()?.forEach { item ->
                        if (item.id != seedSongItem?.id) candidatePool.putIfAbsent(item.id, item)
                    }
                }
            }

            val chosenSongs = mutableListOf<ChosenSong>()
            var usedAi = false
            val aiConfig = resolveAiConfig()
            if (aiConfig != null && (trimmedPrompt.isNotEmpty() || concertMode)) {
                onLog(
                    if (concertMode) {
                        "Asking AI (${aiConfig.providerId}) to arrange a concert arc..."
                    } else {
                        "Asking AI (${aiConfig.providerId}) to curate \"$conceptLabel\"..."
                    },
                )
                val systemPrompt = buildAiSystemPrompt(conceptLabel, candidatePool.values, librarySongs.take(80), targetCount, concertMode)
                val rawResponse = requestAiSet(aiConfig, systemPrompt, conceptLabel)
                if (!rawResponse.isNullOrBlank()) {
                    chosenSongs += parseAiResponse(rawResponse)
                    usedAi = chosenSongs.isNotEmpty()
                }
            }

            val resolved = LinkedHashMap<String, SongItem>()
            val roleById = mutableMapOf<String, String>()
            val unmatched = mutableListOf<String>()

            if (seedSongItem != null) {
                resolved[seedSongItem.id] = seedSongItem
                roleById[seedSongItem.id] = if (concertMode) "opener" else "seed"
            }

            if (usedAi && chosenSongs.isNotEmpty()) {
                onLog("Resolving ${chosenSongs.size} curated tracks...")
                val resolvedChoices = resolveChosenSongs(chosenSongs, candidatePool.values, librarySongs)
                for ((chosen, item) in resolvedChoices) {
                    if (item != null && resolved.size < targetCount) {
                        resolved.putIfAbsent(item.id, item)
                        roleById.putIfAbsent(item.id, chosen.role)
                    } else if (item == null) {
                        unmatched += chosen.title
                    }
                }
            }

            // Fill remaining slots from YouTube candidates and local library matches
            val remainingCandidates = candidatePool.values.filter { it.id !in resolved }
            for ((idx, item) in remainingCandidates.withIndex()) {
                if (resolved.size >= targetCount) break
                resolved[item.id] = item
                if (concertMode && item.id !in roleById) {
                    val frac = idx.toFloat() / (targetCount.coerceAtLeast(1))
                    roleById[item.id] =
                        when {
                            frac < 0.2f -> "opener"
                            frac < 0.55f -> "rising"
                            frac < 0.85f -> "peak"
                            else -> "closer"
                        }
                }
            }

            if (resolved.size < targetCount) {
                val localMatches = rankLibrarySongsForPrompt(librarySongs, conceptLabel, resolved.keys)
                for (song in localMatches) {
                    if (resolved.size >= targetCount) break
                    val item = song.toSongItem()
                    resolved[item.id] = item
                }
            }

            if (resolved.isEmpty()) {
                onLog("No playable tracks found for \"$conceptLabel\".")
                return@withContext null
            }

            val orderedSongs =
                if (concertMode) {
                    val byRole = CONCERT_ROLES.flatMap { role -> resolved.values.filter { roleById[it.id] == role } }
                    val leftovers = resolved.values.filter { roleById[it.id] !in CONCERT_ROLES }
                    (byRole + leftovers).distinctBy { it.id }
                } else {
                    val features =
                        resolved.values.mapIndexed { i, song ->
                            DjSetTrackFeatures(
                                id = song.id,
                                energy = 0.45f + ((i % 4) * 0.12f),
                            )
                        }
                    val orderIds = DjSetOrderer.order(features)
                    orderIds.mapNotNull { resolved[it] }
                }

            val method =
                when {
                    concertMode && usedAi -> "AI Concert Set (Opener → Rising → Peak → Closer)"
                    usedAi -> "AI Curated DJ Mix"
                    concertMode -> "Concert Arc Mix from YouTube Music & Library"
                    else -> "Smart Beat & Energy DJ Mix"
                }

            val playlistTitle =
                when {
                    concertMode -> "Concert: $conceptLabel"
                    trimmedPrompt.isNotEmpty() -> "AI DJ Mix: $trimmedPrompt"
                    seedSongItem != null -> "AI DJ Mix: ${seedSongItem.title}"
                    else -> "AI DJ Mix"
                }.take(100)

            onLog("Ready: \"$playlistTitle\" (${orderedSongs.size} tracks)")
            AiDjSetResult(
                playlistName = playlistTitle,
                orderedSongs = orderedSongs,
                rolesById = roleById,
                unmatchedTitles = unmatched,
                method = method,
                seedSong = seedSongItem,
            )
        }

    suspend fun savePlaylist(
        database: MusicDatabase,
        result: AiDjSetResult,
    ): String =
        withContext(Dispatchers.IO) {
            val playlistId = PlaylistEntity.generatePlaylistId()
            val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
            val dao = database.dao()
            dao.insert(
                PlaylistEntity(
                    id = playlistId,
                    name = result.playlistName,
                    createdAt = now,
                    lastUpdateTime = now,
                    bookmarkedAt = now,
                    thumbnailUrl = result.seedSong?.thumbnail ?: result.orderedSongs.firstOrNull()?.thumbnail,
                    isEditable = true,
                    isLocal = true,
                ),
            )
            result.orderedSongs.forEachIndexed { index, item ->
                dao.upsert(
                    SongEntity(
                        id = item.id,
                        title = item.title,
                        duration = (item.duration ?: -1L).toInt(),
                        thumbnailUrl = item.thumbnail,
                        explicit = item.isExplicit,
                    ),
                )
                dao.insert(
                    PlaylistSongMap(
                        playlistId = playlistId,
                        songId = item.id,
                        position = index,
                    ),
                )
            }
            playlistId
        }

    private data class ResolvedAiConfig(
        val providerId: String,
        val endpoint: String,
        val apiKey: String,
        val model: String,
        val protocol: AiProtocol,
    )

    private fun resolveAiConfig(): ResolvedAiConfig? {
        val settings = Settings.shared
        val openRouterKey = settings.lyricsOpenRouterOAuthKey.trim()
        val configuredKey = settings.lyricsAiApiKey.trim()
        val providerName = settings.lyricsAiProvider
        val preset = AiProviderPresets.find(providerName)
        val effectiveKey =
            when {
                providerName.equals("OpenRouter", ignoreCase = true) && openRouterKey.isNotBlank() -> openRouterKey
                configuredKey.isNotBlank() -> configuredKey
                openRouterKey.isNotBlank() -> openRouterKey
                preset?.keyless == true -> ""
                else -> return null
            }
        val effectivePreset = preset ?: AiProviderPresets.find("OpenRouter") ?: return null
        val model = settings.lyricsAiModel.ifBlank { effectivePreset.defaultModel }
        val (credentialsKey, credentialsEndpoint) = settings.lyricsAiCredentials(effectivePreset.id)
        val resolvedKey = credentialsKey.ifBlank { effectiveKey }
        val endpoint = credentialsEndpoint.ifBlank { effectivePreset.endpoint }
        if (endpoint.isBlank()) return null
        return ResolvedAiConfig(
            providerId = effectivePreset.id,
            endpoint = endpoint,
            apiKey = resolvedKey,
            model = model,
            protocol = effectivePreset.protocol,
        )
    }

    private suspend fun requestAiSet(
        config: ResolvedAiConfig,
        systemPrompt: String,
        userPrompt: String,
    ): String? =
        runCatching {
            val client = GlobalYouTube.client
            val body =
                buildJsonObject {
                    put("model", config.model)
                    put("temperature", 0.7)
                    put(
                        "messages",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("role", "system")
                                    put("content", systemPrompt)
                                },
                            )
                            add(
                                buildJsonObject {
                                    put("role", "user")
                                    put("content", userPrompt)
                                },
                            )
                        },
                    )
                }.toString()
            val response =
                client.post(config.endpoint) {
                    contentType(ContentType.Application.Json)
                    if (config.apiKey.isNotBlank()) {
                        header("Authorization", "Bearer ${config.apiKey}")
                    }
                    header("HTTP-Referer", "https://github.com/baobei-music")
                    header("X-Title", "Baobei AI DJ")
                    setBody(body)
                }
            if (!response.status.isSuccess()) return null
            val root = json.parseToJsonElement(response.bodyAsText()).jsonObject
            root["choices"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("message")
                ?.jsonObject
                ?.get("content")
                ?.jsonPrimitive
                ?.contentOrNull
        }.getOrNull()

    private fun buildAiSystemPrompt(
        concept: String,
        candidates: Collection<SongItem>,
        library: List<Song>,
        count: Int,
        concertMode: Boolean,
    ): String {
        val samplePool =
            (
                candidates.take(25).map { "${it.title} - ${it.artists.joinToString { a -> a.name }}" } +
                    library.take(25).map { "${it.song.title} - ${it.artists.joinToString { a -> a.name }}" }
                ).distinct().joinToString("\n")
        val arcInstruction =
            if (concertMode) {
                "Structure as a live concert arc using role values strictly from [opener, rising, peak, closer]."
            } else {
                "Sequence for seamless DJ tempo & energy flow. Set role to \"peak\" or \"rising\"."
            }
        return """
            You are an expert live concert DJ building a $count-track setlist for "$concept".
            $arcInstruction
            Respond ONLY with a valid JSON array of objects: [{"title":"...","artist":"...","role":"opener|rising|peak|closer"}].
            Candidate songs you can draw from or complement with real tracks:
            $samplePool
            """.trimIndent()
    }

    private fun parseAiResponse(raw: String): List<ChosenSong> {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        if (start >= 0 && end > start) {
            val array =
                runCatching {
                    json.parseToJsonElement(raw.substring(start, end + 1)).jsonArray
                }.getOrNull()
            if (array != null) {
                return array.mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val artist = obj["artist"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val role = obj["role"]?.jsonPrimitive?.contentOrNull?.lowercase()?.takeIf { it in CONCERT_ROLES } ?: "peak"
                    ChosenSong(title, artist, role)
                }
            }
        }
        return emptyList()
    }

    private suspend fun resolveChosenSongs(
        chosen: List<ChosenSong>,
        pool: Collection<SongItem>,
        library: List<Song>,
    ): List<Pair<ChosenSong, SongItem?>> =
        coroutineScope {
            val gate = Semaphore(4)
            chosen
                .map { pick ->
                    async {
                        val inPool =
                            pool.firstOrNull {
                                it.title.contains(pick.title, ignoreCase = true) &&
                                    (pick.artist.isBlank() || it.artists.any { a -> a.name.contains(pick.artist, ignoreCase = true) })
                            }
                        if (inPool != null) return@async pick to inPool
                        val inLibrary =
                            library.firstOrNull {
                                it.song.title.contains(pick.title, ignoreCase = true) &&
                                    (pick.artist.isBlank() || it.artists.any { a -> a.name.contains(pick.artist, ignoreCase = true) })
                            }
                        if (inLibrary != null) return@async pick to inLibrary.toSongItem()
                        val searched =
                            gate.withPermit {
                                runCatching {
                                    GlobalYouTubeRepository.instance
                                        .searchFiltered("${pick.title} ${pick.artist}".trim(), SearchFilter.SONG)
                                        .items
                                        .filterIsInstance<SongItem>()
                                        .firstOrNull()
                                }.getOrNull()
                            }
                        pick to searched
                    }
                }.awaitAll()
        }

    internal fun buildPromptSearchQueries(rawPrompt: String): List<String> {
        val cleaned = rawPrompt.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return emptyList()
        val stripped =
            cleaned
                .replace(
                    Regex("(?i)\\b(make me a|create a|generate a|build me|play some|give me|songs for|music for|playlist for|playlist of|mix of|songs|music|playlist|vibe|vibes|mood|set)\\b"),
                    " ",
                ).replace(Regex("[^\\p{L}\\p{N}\\s'-]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        return buildList {
            add(cleaned)
            if (stripped.length >= 2 && !stripped.equals(cleaned, ignoreCase = true)) add(stripped)
            val base = stripped.ifBlank { cleaned }
            if (!base.contains("songs", ignoreCase = true) && !base.contains("music", ignoreCase = true)) {
                add("$base songs")
            }
        }.distinct()
    }

    private fun rankLibrarySongsForPrompt(
        librarySongs: List<Song>,
        prompt: String,
        excludeIds: Set<String>,
    ): List<Song> {
        val tokens = prompt.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }.distinct()
        val eligible = librarySongs.filter { it.id !in excludeIds }
        if (tokens.isEmpty()) return eligible.sortedByDescending { it.song.isDownloaded || it.song.isLocal }
        return eligible.sortedWith(
            compareByDescending<Song> { song ->
                val haystack =
                    buildString {
                        append(song.song.title.lowercase()).append(' ')
                        append(song.artists.joinToString(" ") { it.name.lowercase() }).append(' ')
                        append(song.album?.title?.lowercase().orEmpty())
                    }
                tokens.count { token -> haystack.contains(token) }
            }.thenByDescending { it.song.isDownloaded || it.song.isLocal }
                .thenByDescending { it.song.totalPlayTime },
        )
    }
}
