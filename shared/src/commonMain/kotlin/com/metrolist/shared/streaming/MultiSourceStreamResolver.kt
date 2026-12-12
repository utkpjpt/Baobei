/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.streaming

import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.isPodcast
import com.metrolist.shared.playback.PlaybackFailureCategory
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.youtube.playback.DefaultStreamResolver
import com.metrolist.shared.youtube.playback.PlaybackNetworkState
import com.metrolist.shared.youtube.playback.PlaybackResource
import com.metrolist.shared.youtube.playback.StreamResolver
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/**
 * Multi-source [StreamResolver] implementing Stash's Auto quality priority chain:
 *   1. Tidal / FLAC lossless (and lossless Stash add-ons) when enabled
 *   2. JioSaavn high-bitrate AAC (320/160 kbps) when enabled
 *   3. YouTube Music via [delegate]
 *
 * Strictly defers directly to [delegate] for video mode, live streams, podcasts, uploaded tracks,
 * local tracks, explicit client overrides, or LOW quality / failed source retries.
 */
class MultiSourceStreamResolver(
    private val delegate: DefaultStreamResolver,
) : StreamResolver {
    private val failureMutex = Mutex()
    private val failedProfilesByVideo = mutableMapOf<String, MutableSet<String>>()

    override suspend fun resolve(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
    ): PlaybackResource =
        resolveWithPriority(
            videoId = videoId,
            hints = hints,
            audioQuality = audioQuality,
            sourceSong = sourceSong,
            refresh = false,
            excludedProfiles = emptySet(),
        )

    override suspend fun refresh(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
    ): PlaybackResource =
        resolveWithPriority(
            videoId = videoId,
            hints = hints,
            audioQuality = audioQuality,
            sourceSong = sourceSong,
            refresh = true,
            excludedProfiles = emptySet(),
        )

    override suspend fun resolveRemote(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
        refresh: Boolean,
        excludedProfiles: Set<String>,
    ): PlaybackResource =
        resolveWithPriority(
            videoId = videoId,
            hints = hints,
            audioQuality = audioQuality,
            sourceSong = sourceSong,
            refresh = refresh,
            excludedProfiles = excludedProfiles,
        )

    private suspend fun resolveWithPriority(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
        refresh: Boolean,
        excludedProfiles: Set<String>,
    ): PlaybackResource {
        val eligibleForExternal =
            sourceSong != null &&
                !sourceSong.isPodcast &&
                !sourceSong.isLocal &&
                !hints.wantVideo &&
                hints.isLive != true &&
                hints.isUploaded != true &&
                hints.isLocal != true &&
                hints.playbackClientOverrideId == null &&
                audioQuality.name != "LOW"

        if (eligibleForExternal) {
            val failed =
                failureMutex.withLock {
                    failedProfilesByVideo[videoId]?.toSet().orEmpty()
                } + excludedProfiles

            val preferLossless = Settings.shared.flacLosslessStreaming
            val preferHighBitrate = audioQuality.name == "AUTO" || audioQuality.name == "HIGH" || audioQuality.name == "VERY_HIGH"

            // Custom or default Play Order:
            // Auto default = 1. Tidal/FLAC (and lossless add-ons) -> 2. JioSaavn -> 3. YouTube Music
            val playOrder = AddonRegistry.loadPlayOrder()
            for (source in playOrder) {
                when (source) {
                    AddonRegistry.SOURCE_TIDAL -> {
                        if (Settings.shared.tidalStreamingEnabled && preferLossless) {
                            val resolved =
                                TidalStreamClient.resolve(
                                    song = sourceSong,
                                    preferLossless = true,
                                )
                            if (resolved != null && resolved.profileId !in failed) {
                                return resolved.toPlaybackResource(videoId)
                            }
                        }
                        // Also try any enabled non-Tidal Stash add-ons before moving down to JioSaavn
                        for (addon in AddonRegistry.loadAddons()) {
                            if (!addon.enabled) continue
                            val resolved = StashAddonClient.resolve(addon, sourceSong, preferLossless = preferLossless)
                            if (resolved != null && resolved.profileId !in failed) {
                                return resolved.toPlaybackResource(videoId)
                            }
                        }
                    }

                    AddonRegistry.SOURCE_JIOSAAVN -> {
                        if (Settings.shared.jioSaavnStreamingEnabled) {
                            val resolved =
                                JioSaavnClient.resolve(
                                    song = sourceSong,
                                    preferHighBitrate = preferHighBitrate,
                                )
                            if (resolved != null && resolved.profileId !in failed) {
                                return resolved.toPlaybackResource(videoId)
                            }
                        }
                    }

                    AddonRegistry.SOURCE_YOUTUBE -> {
                        return resolveFromDelegate(videoId, hints, audioQuality, sourceSong, refresh, excludedProfiles)
                    }
                }
            }
        }

        return resolveFromDelegate(videoId, hints, audioQuality, sourceSong, refresh, excludedProfiles)
    }

    private suspend fun resolveFromDelegate(
        videoId: String,
        hints: ContentHints,
        audioQuality: AudioQuality,
        sourceSong: SongItem?,
        refresh: Boolean,
        excludedProfiles: Set<String>,
    ): PlaybackResource =
        when {
            excludedProfiles.isNotEmpty() ->
                delegate.resolveRemote(videoId, hints, audioQuality, sourceSong, refresh, excludedProfiles)
            refresh ->
                delegate.refresh(videoId, hints, audioQuality, sourceSong)
            else ->
                delegate.resolve(videoId, hints, audioQuality, sourceSong)
        }

    override suspend fun reportPlaybackFailure(
        videoId: String,
        clientName: String?,
        responseCode: Int?,
        profileId: String?,
        hints: ContentHints,
        category: PlaybackFailureCategory,
    ) {
        if (!profileId.isNullOrBlank() &&
            (clientName == "TIDAL_FLAC" || clientName == "STASH_ADDON" || clientName == "JIOSAAVN")
        ) {
            failureMutex.withLock {
                failedProfilesByVideo.getOrPut(videoId) { mutableSetOf() }.add(profileId)
            }
            return
        }
        delegate.reportPlaybackFailure(videoId, clientName, responseCode, profileId, hints, category)
    }

    override suspend fun reportPlaybackSuccess(
        profileId: String?,
        hints: ContentHints,
    ) {
        if (profileId?.startsWith("TIDAL") == true ||
            profileId?.startsWith("ADDON") == true ||
            profileId?.startsWith("JIOSAAVN") == true
        ) {
            return
        }
        delegate.reportPlaybackSuccess(profileId, hints)
    }

    override suspend fun prewarm() = delegate.prewarm()

    override suspend fun clearPlaybackFailures(videoId: String) {
        failureMutex.withLock { failedProfilesByVideo.remove(videoId) }
        delegate.clearPlaybackFailures(videoId)
    }

    override suspend fun invalidateNetworkScope(state: PlaybackNetworkState) = delegate.invalidateNetworkScope(state)

    override suspend fun resetExtractionBackoff() = delegate.resetExtractionBackoff()

    override suspend fun invalidateAttestation() = delegate.invalidateAttestation()

    override suspend fun refreshPlayerConfigAfterStreamRejection(): Boolean =
        delegate.refreshPlayerConfigAfterStreamRejection()

    override suspend fun close() = delegate.close()

    private fun ResolvedExternalStream.toPlaybackResource(videoId: String): PlaybackResource =
        PlaybackResource(
            videoId = videoId,
            url = url,
            headers = headers,
            loudnessDb = null,
            expiresAt = Clock.System.now() + 20.minutes,
            mimeType = mimeType,
            bitrate = bitrate,
            sampleRate = sampleRate,
            durationSeconds = durationSeconds,
            clientName = clientName,
            profileId = profileId,
            isLive = false,
            requireBoundedRange = false,
        )
}
