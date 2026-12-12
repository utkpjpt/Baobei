@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.android.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.android.LocalMiniPlayerBottomInset
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.shared.ai.AiDjSetBuilder
import com.metrolist.shared.ai.AiDjSetResult
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.ai_dj_mix_concert_mode
import com.metrolist.shared.generated.resources.ai_dj_mix_concert_mode_desc
import com.metrolist.shared.generated.resources.ai_dj_mix_empty_hint
import com.metrolist.shared.generated.resources.ai_dj_mix_generate
import com.metrolist.shared.generated.resources.ai_dj_mix_generating
import com.metrolist.shared.generated.resources.ai_dj_mix_play_now
import com.metrolist.shared.generated.resources.ai_dj_mix_prompt_label
import com.metrolist.shared.generated.resources.ai_dj_mix_prompt_placeholder
import com.metrolist.shared.generated.resources.ai_dj_mix_save_playlist
import com.metrolist.shared.generated.resources.ai_dj_mix_saved
import com.metrolist.shared.generated.resources.ai_dj_mix_subtitle
import com.metrolist.shared.generated.resources.ai_dj_mix_title
import com.metrolist.shared.generated.resources.ai_dj_mix_track_count
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.model.previewThumbnailUrl
import com.metrolist.shared.playback.automix.AutoMixStateHolder
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.settings.displayName
import com.metrolist.shared.ui.components.ExpressiveSwitch
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.math.roundToInt

private val CONCERT_PRESET_PROMPTS =
    listOf(
        "Festival Mainstage",
        "Late Night Synthwave",
        "Melodic House Sunset",
        "Afrobeats Live",
        "Hip-Hop Arena",
        "Bollywood Club Mix",
    )

@Composable
fun AiDjSetScreen(
    onNavigateBack: () -> Unit,
    seedSongId: String? = null,
    startInConcertMode: Boolean = true,
    onPlaylistSaved: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val database: MusicDatabase = koinInject()
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val miniPlayerInset = LocalMiniPlayerBottomInset.current

    var prompt by rememberSaveable { mutableStateOf("") }
    var songCount by rememberSaveable { mutableIntStateOf(12) }
    var concertMode by rememberSaveable { mutableStateOf(startInConcertMode) }
    var isBuilding by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<AiDjSetResult?>(null) }
    val logs = remember { mutableStateListOf<String>() }
    val savedTemplate = stringResource(Res.string.ai_dj_mix_saved, result?.playlistName.orEmpty())

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(Res.string.ai_dj_mix_title), fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(Res.string.ai_dj_mix_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(MetrolistIcons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back))
                    }
                },
            )
        },
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + miniPlayerInset + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            label = { Text(stringResource(Res.string.ai_dj_mix_prompt_label)) },
                            placeholder = { Text(stringResource(Res.string.ai_dj_mix_prompt_placeholder)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CONCERT_PRESET_PROMPTS.forEach { preset ->
                                FilterChip(
                                    selected = prompt.equals(preset, ignoreCase = true),
                                    onClick = { prompt = preset },
                                    label = { Text(preset) },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    stringResource(Res.string.ai_dj_mix_concert_mode),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    stringResource(Res.string.ai_dj_mix_concert_mode_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ExpressiveSwitch(
                                checked = concertMode,
                                onCheckedChange = { concertMode = it },
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                stringResource(Res.string.ai_dj_mix_track_count, songCount),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Slider(
                                value = songCount.toFloat(),
                                onValueChange = { songCount = it.roundToInt().coerceIn(6, 24) },
                                valueRange = 6f..24f,
                                steps = 17,
                            )
                        }

                        Button(
                            onClick = {
                                if (isBuilding) return@Button
                                isBuilding = true
                                logs.clear()
                                result = null
                                scope.launch {
                                    val built =
                                        AiDjSetBuilder.buildSet(
                                            database = database,
                                            prompt = prompt,
                                            seedSongId = seedSongId,
                                            songCount = songCount,
                                            concertMode = concertMode,
                                            onLog = { msg -> logs += msg },
                                        )
                                    result = built
                                    isBuilding = false
                                }
                            },
                            enabled = !isBuilding && (prompt.isNotBlank() || !seedSongId.isNullOrBlank()),
                            modifier = Modifier.fillMaxWidth(),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            if (isBuilding) {
                                LoadingIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.ai_dj_mix_generating))
                            } else {
                                Icon(MetrolistIcons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.ai_dj_mix_generate))
                            }
                        }
                    }
                }
            }

            if (logs.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            logs.takeLast(5).forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            val currentResult = result
            if (currentResult == null && !isBuilding) {
                item {
                    Text(
                        text = stringResource(Res.string.ai_dj_mix_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            } else if (currentResult != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                if (!Settings.shared.crossfadeEnabled) Settings.shared.crossfadeEnabled = true
                                if (!Settings.shared.autoDjMixingEnabled) Settings.shared.autoDjMixingEnabled = true
                                AutoMixStateHolder.setEnabled(true)
                                playerConnection?.playQueue(
                                    songs = currentResult.orderedSongs,
                                    startIndex = 0,
                                    queueTitle = currentResult.playlistName,
                                    finite = true,
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(MetrolistIcons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.ai_dj_mix_play_now))
                        }

                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val playlistId = AiDjSetBuilder.savePlaylist(database, currentResult)
                                    Toast.makeText(context, savedTemplate, Toast.LENGTH_SHORT).show()
                                    onPlaylistSaved(playlistId)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(MetrolistIcons.AutoMirrored.Outlined.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.ai_dj_mix_save_playlist))
                        }
                    }
                }

                item {
                    Text(
                        text = "${currentResult.playlistName} • ${currentResult.method}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                itemsIndexed(currentResult.orderedSongs, key = { index, song -> "${index}_${song.id}" }) { index, song ->
                    val role = currentResult.rolesById[song.id]?.uppercase()
                    Card(
                        onClick = {
                            if (!Settings.shared.crossfadeEnabled) Settings.shared.crossfadeEnabled = true
                            if (!Settings.shared.autoDjMixingEnabled) Settings.shared.autoDjMixingEnabled = true
                            AutoMixStateHolder.setEnabled(true)
                            playerConnection?.playQueue(
                                songs = currentResult.orderedSongs,
                                startIndex = index,
                                queueTitle = currentResult.playlistName,
                                finite = true,
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                url = song.previewThumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = song.artists.joinToString { it.displayName },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!role.isNullOrBlank()) {
                                Box(
                                    modifier =
                                        Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = role,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
