/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.ui.screens.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.metrolist.android.LocalMiniPlayerBottomInset
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.android.spotifyimport.SpotifyLoginScreen
import com.metrolist.android.spotifyimport.androidSpotifyImportManager
import com.metrolist.android.ui.screens.rememberDeviceConnectSettingsHost
import com.metrolist.android.utils.copyToClipboard
import com.metrolist.shared.discord.DiscordRpcManager
import com.metrolist.shared.discord.openDiscordUrl
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.copied
import com.metrolist.shared.spotifyimport.SpotifyConnectivityManager
import com.metrolist.shared.ui.settings.IntegrationPlaybackState
import com.metrolist.shared.ui.settings.SettingsPageId
import com.metrolist.shared.ui.settings.SettingsPlatform
import com.metrolist.shared.ui.settings.SharedIntegrationsHost
import com.metrolist.shared.ui.settings.SharedIntegrationsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun IntegrationsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToListenTogether: () -> Unit,
    initialPage: SettingsPageId? = null,
) {
    val copiedMessage = stringResource(Res.string.copied)
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val currentSong by playerConnection?.currentSong?.collectAsState(initial = null) ?: remember { mutableStateOf(null) }
    val duration by playerConnection?.duration?.collectAsState(initial = 0L) ?: remember { mutableLongStateOf(0L) }
    val playbackSpeed by playerConnection?.playbackSpeedFlow?.collectAsState() ?: remember { mutableFloatStateOf(1f) }
    val isPlaying by playerConnection?.isPlaying?.collectAsState(initial = false) ?: remember { mutableStateOf(false) }
    val discordLoginInProgress = DiscordLoginFlow.isActive
    val coroutineScope = rememberCoroutineScope()
    var showSpotifyWebView by remember { mutableStateOf(false) }
    var spotifyAuthenticating by remember { mutableStateOf(false) }
    var spotifyAuthError by remember { mutableStateOf<String?>(null) }
    var onSpotifyWebViewDone by remember { mutableStateOf<((String) -> Unit)?>(null) }

    LaunchedEffect(discordLoginInProgress) {
        if (discordLoginInProgress) {
            delay(120_000L)
            if (DiscordLoginFlow.isActive && !DiscordLoginFlow.exchanging) {
                DiscordLoginFlow.clear()
                DiscordRpcManager.setError("discord_error_timeout")
            }
        }
    }

    SharedIntegrationsScreen(
        host =
            SharedIntegrationsHost(
                platform = SettingsPlatform.ANDROID,
                onClose = onNavigateBack,
                bottomContentPadding = LocalMiniPlayerBottomInset.current,
                initialPage = initialPage,
                discordLoginInProgress = discordLoginInProgress,
                playbackPosition = playerConnection?.currentPosition,
                currentPositionMs = { playerConnection?.currentPositionMs() ?: 0L },
                playback =
                    currentSong?.let { song ->
                        IntegrationPlaybackState(
                            song = song,
                            artworkUrl = song.thumbnail,
                            artistArtworkUrl = song.artists.firstOrNull()?.thumbnail,
                            durationMs = duration,
                            isPlaying = isPlaying,
                            playbackSpeed = playbackSpeed,
                        )
                    },
                onStartDiscordLogin = { session ->
                    DiscordLoginFlow.start(session)
                    runCatching { context.openDiscordUrl(session.authorizeUrl) }
                        .onFailure {
                            DiscordLoginFlow.clear()
                            DiscordRpcManager.setError("discord_error_no_browser")
                        }
                },
                deviceConnect = rememberDeviceConnectSettingsHost(),
                onOpenListenTogether = onNavigateToListenTogether,
                onOpenUrl = { url -> runCatching { context.openDiscordUrl(url) } },
                onCopyText = { label, text -> context.copyToClipboard(label, text, copiedMessage) },
                onMessage = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
                carLightsSettings = carLightsSettings(),
                onOpenSpotifyWebView = { callback ->
                    spotifyAuthError = null
                    spotifyAuthenticating = false
                    onSpotifyWebViewDone = callback
                    showSpotifyWebView = true
                },
            ),
    )

    if (showSpotifyWebView) {
        SpotifyLoginScreen(
            isAuthenticating = spotifyAuthenticating,
            authenticationError = spotifyAuthError,
            onClearAuthenticationError = { spotifyAuthError = null },
            onSessionCookie = { cookie ->
                spotifyAuthenticating = true
                spotifyAuthError = null
                coroutineScope.launch {
                    SpotifyConnectivityManager
                        .connectWithCookie(cookie)
                        .onSuccess {
                            runCatching { androidSpotifyImportManager.authenticate(cookie) }
                            spotifyAuthenticating = false
                            showSpotifyWebView = false
                            onSpotifyWebViewDone?.invoke(cookie)
                            onSpotifyWebViewDone = null
                        }.onFailure { err ->
                            spotifyAuthenticating = false
                            spotifyAuthError = err.message ?: "Spotify login failed"
                        }
                }
            },
            onNavigateBack = {
                showSpotifyWebView = false
                onSpotifyWebViewDone = null
            },
        )
    }
}
