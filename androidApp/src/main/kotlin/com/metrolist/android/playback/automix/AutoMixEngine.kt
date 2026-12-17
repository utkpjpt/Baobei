package com.metrolist.android.playback.automix

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.metrolist.shared.playback.automix.AutoMixAnalysis
import com.metrolist.shared.playback.automix.AutoMixState
import com.metrolist.shared.playback.automix.AutoMixStateHolder
import com.metrolist.shared.playback.automix.DjMixPlan
import com.metrolist.shared.playback.automix.DjMixPlanner
import com.metrolist.shared.playback.automix.DjMixTier
import com.metrolist.shared.playback.automix.EnergyProfile
import com.metrolist.shared.playback.automix.MusicalKey
import com.metrolist.shared.playback.automix.TransitionSelector
import com.metrolist.shared.playback.automix.TransitionStyle
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

data class PlayerAutoMixChain(
    val analyzer: TrackAnalyzerAudioProcessor,
    val filter: DjFilterAudioProcessor,
    val stemMix: StemMixAudioProcessor,
    val delay: DelayAudioProcessor,
    val ambience: DjAmbienceAudioProcessor,
    val tail: DjTailAudioProcessor,
)

/**
 * Convx/Melora-grade offline & streaming Auto-Mix DJ engine adapted cleanly to Metrolist's dual-ExoPlayer.
 * Runs beat tracking, Camelot harmonic matching, bass-swap EQ filtering, beat-locked delay/echo,
 * decorrelated reverb blooms, and tape-stop brakes with zero main-thread blocking.
 */
@UnstableApi
class AutoMixEngine(context: Context) {
    private val appContext = context.applicationContext
    private val store = AutoMixAnalysisStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        BitChordAutomixModelEngine.install(appContext)
    }

    private val analyses = ConcurrentHashMap<String, AutoMixAnalysis>()
    private val chains = ConcurrentHashMap<ExoPlayer, PlayerAutoMixChain>()
    private val analyzingSongIds = ConcurrentHashMap<ExoPlayer, String>()
    private val recentStyles = ArrayDeque<TransitionStyle>()

    private var transitionIndex = 0L
    private var activePlan: DjMixPlan? = null
    private var activeStyle: TransitionStyle = TransitionStyle.TRANSPARENT
    private var effectsActive = false
    private var echoFrozen = false
    private var transitionBeatMs = 500L
    private var transitionDurationMs = 0L
    private var bassSwapFraction = 0.65f
    private var incomingSpeedAdjustment = 1.0
    private var lastTempoRecoverAt = 0L

    private var currentTrackId: String? = null
    private var nextTrackId: String? = null

    val isEnabled: Boolean
        get() = Settings.shared.autoDjMixingEnabled && !BitChordAutomixModelEngine.shouldBypassAutomixForSpeaker(appContext)

    val isCreativeEnabled: Boolean = false

    fun createProcessorChainFor(playerProvider: () -> ExoPlayer?): PlayerAutoMixChain {
        lateinit var analyzer: TrackAnalyzerAudioProcessor
        analyzer =
            TrackAnalyzerAudioProcessor(
                onAnalysisReady = { onAnalyzerCompleted(analyzer) },
                analysisEnabled = { Settings.shared.autoDjMixingEnabled },
            )
        return PlayerAutoMixChain(
            analyzer = analyzer,
            filter = DjFilterAudioProcessor(),
            stemMix = StemMixAudioProcessor(),
            delay = DelayAudioProcessor(),
            ambience = DjAmbienceAudioProcessor(),
            tail = DjTailAudioProcessor(),
        )
    }

    fun registerPlayer(
        player: ExoPlayer,
        chain: PlayerAutoMixChain,
    ) {
        chains[player] = chain
    }

    fun unregisterPlayer(player: ExoPlayer) {
        chains.remove(player)?.let { chain ->
            chain.tail.stop()
            chain.filter.open()
            chain.stemMix.resetToClean()
            chain.ambience.stop(immediate = true)
            chain.delay.wetMix = 0f
            chain.delay.frozen = false
            chain.delay.clearTail()
        }
        analyzingSongIds.remove(player)
    }

    fun onTrackBound(
        player: ExoPlayer,
        songId: String?,
        isPrimary: Boolean,
        startPositionMs: Long = 0L,
        localUri: Uri? = null,
    ) {
        analyzingSongIds[player]?.let { prevId ->
            captureEnergyProfile(player, prevId)
        }
        chains[player]?.analyzer?.resetForTrack(startPositionMs = startPositionMs, mediaId = songId)
        if (!songId.isNullOrBlank()) {
            analyzingSongIds[player] = songId
            hydrateSongAsync(songId)
            if (localUri != null && OfflineAudioAnalyzer.isLocalUri(localUri.toString()) && !analyses.containsKey(songId)) {
                scope.launch {
                    OfflineAudioAnalyzer.analyzeLocalUri(appContext, localUri)?.let { analyzed ->
                        analyses.putIfAbsent(songId, analyzed)
                        withContext(Dispatchers.IO) { store.save(songId, analyzed) }
                        publishState()
                    }
                }
            }
        } else {
            analyzingSongIds.remove(player)
        }
        if (isPrimary) {
            currentTrackId = songId
        } else {
            nextTrackId = songId
        }
        publishState()
    }

    fun hydrateSongs(songIds: List<String>) {
        val missing = songIds.filter { it.isNotBlank() && !analyses.containsKey(it) }
        if (missing.isEmpty()) return
        scope.launch {
            withContext(Dispatchers.IO) {
                for (id in missing) {
                    store.load(id)?.let { analyses.putIfAbsent(id, it) }
                }
            }
            publishState()
        }
    }

    private fun hydrateSongAsync(songId: String) {
        if (analyses.containsKey(songId)) return
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { store.load(songId) }
            if (loaded != null) {
                analyses.putIfAbsent(songId, loaded)
                publishState()
            }
        }
    }

    private fun onAnalyzerCompleted(analyzer: TrackAnalyzerAudioProcessor) {
        val input = analyzer.captureAnalysisInput() ?: return
        scope.launch {
            val owner = chains.entries.find { it.value.analyzer === analyzer }?.key ?: return@launch
            val snapshot = withContext(Dispatchers.Default) { analyzer.computeAnalysis(input) }
            if (!analyzer.isCurrentAnalysis(snapshot.generation)) return@launch
            val songId = snapshot.mediaId ?: analyzingSongIds[owner] ?: return@launch
            if (analyzingSongIds[owner] != songId) return@launch
            val grid = snapshot.grid
            val key = snapshot.key.takeIf { it.pitchClass >= 0 }
            if (grid.bpm <= 0f && key == null) return@launch

            val analysis =
                AutoMixAnalysis(
                    grid = grid,
                    key = key,
                    energyProfile = snapshot.energyProfile,
                    lowEnergyProfile = snapshot.lowEnergyProfile,
                )
            analyses[songId] = analysis
            launch(Dispatchers.IO) { store.save(songId, analysis) }
            publishState()
            Timber.tag(TAG).d(
                "Analyzed %s | %.1f BPM (conf=%.2f) | key=%s | profile=%ds",
                songId,
                grid.bpm,
                grid.confidence,
                key?.camelot ?: "?",
                analysis.energyProfile.size,
            )
        }
    }

    fun captureEnergyProfile(
        player: ExoPlayer,
        songId: String,
    ) {
        val chain = chains[player] ?: return
        val snapshot = chain.analyzer.energySnapshot() ?: return
        if (snapshot.mediaId != null && snapshot.mediaId != songId) return
        val existing = analyses[songId] ?: return
        if (snapshot.energyProfile.size <= existing.energyProfile.size) return
        val updated =
            existing.copy(
                energyProfile = snapshot.energyProfile,
                lowEnergyProfile = snapshot.lowEnergyProfile,
            )
        analyses[songId] = updated
        scope.launch(Dispatchers.IO) { store.save(songId, updated) }
    }

    /**
     * Computes beat- and outro-drop-aligned crossfade start point on [outgoingId], keeping
     * high-beat / high-energy mixes tight and snapping onto a musical phrase boundary.
     */
    fun computeTransitionStartPositionMs(
        outgoingId: String?,
        incomingId: String?,
        durationMs: Long,
        configuredFadeMs: Long,
    ): Pair<Long, Long> {
        if (durationMs <= 0L || configuredFadeMs <= 0L) return (durationMs - configuredFadeMs).coerceAtLeast(0L) to configuredFadeMs
        if (!isEnabled || outgoingId.isNullOrBlank()) {
            val capped = minOf(configuredFadeMs, durationMs / 3L)
            return (durationMs - capped).coerceAtLeast(0L) to capped
        }
        val outgoing = analyses[outgoingId]
        val incoming = incomingId?.let { analyses[it] }
        val grid = outgoing?.grid
        if (grid == null || grid.bpm <= 0f || grid.confidence <= 0.08f) {
            val capped = minOf(configuredFadeMs, durationMs / 3L)
            return (durationMs - capped).coerceAtLeast(0L) to capped
        }

        val effectiveBpm = maxOf(grid.bpm, incoming?.grid?.bpm ?: 0f)
        val outEnergy = outgoing.energyProfile.takeIf { EnergyProfile.isUsable(it) }?.let { EnergyProfile.outroEnergy(it) } ?: 0.5f
        val highBeats = effectiveBpm >= 118f || outEnergy >= 0.54f
        val targetBeats = if (highBeats) 8 else 16
        val beatFadeMs =
            (targetBeats * grid.beatMs.toLong())
                .coerceIn(if (highBeats) 3_200L else 4_500L, minOf(configuredFadeMs.coerceAtLeast(8_000L), durationMs / 3L))

        var endTargetMs = durationMs
        if (EnergyProfile.coversOutro(outgoing.energyProfile, durationMs)) {
            val dropSecond = EnergyProfile.outroDropSecond(outgoing.energyProfile)
            if (dropSecond > 0) {
                val dropMs = dropSecond * 1000L
                val earliestOutro = (durationMs - beatFadeMs - MAX_OUTRO_PULL_MS).coerceAtLeast(durationMs / 2L)
                if (dropMs in earliestOutro until durationMs) {
                    endTargetMs = dropMs + minOf(beatFadeMs, 4_000L)
                }
            }
        }
        val rawStartMs = (endTargetMs - beatFadeMs).coerceAtLeast(0L)
        val snappedStart = grid.phraseAtOrBeforeMs(rawStartMs).toLong().coerceIn((durationMs - MAX_OUTRO_PULL_MS - beatFadeMs).coerceAtLeast(0L), (durationMs - MIN_TAIL_MS).coerceAtLeast(0L))
        return snappedStart to beatFadeMs
    }

    /** Chooses a beat-synced entry cue point on [incomingId] so incoming tracks enter on groove/beat. */
    fun computeIncomingCueMs(incomingId: String?): Long {
        if (!isEnabled || incomingId.isNullOrBlank()) return 0L
        val analysis = analyses[incomingId] ?: return 0L
        val grid = analysis.grid
        if (grid.bpm <= 0f || grid.confidence <= 0.1f) return 0L
        val riseSecond = EnergyProfile.introRiseSecond(analysis.energyProfile)
        if (riseSecond in 2..18) {
            return grid.beatAtOrAfter(riseSecond * 1000L).toLong().coerceAtLeast(0L)
        }
        return grid.beatAtOrAfter(0L).toLong().coerceIn(0L, 4_000L)
    }

    fun startTransition(
        outgoingPlayer: ExoPlayer,
        incomingPlayer: ExoPlayer,
        outgoingId: String?,
        incomingId: String?,
        outgoingPositionMs: Long,
        incomingCueMs: Long,
        crossfadeMs: Long,
        baseSpeed: Float,
        basePitch: Float = 1f,
    ) {
        stopTransitionEffects(outgoingPlayer, incomingPlayer)
        if (!isEnabled) return

        currentTrackId = outgoingId
        nextTrackId = incomingId
        val outAnalysis = outgoingId?.let { analyses[it] }
        val inAnalysis = incomingId?.let { analyses[it] }
        val plan = DjMixPlanner.plan(outAnalysis?.grid, inAnalysis?.grid, outAnalysis?.key, inAnalysis?.key)
        activePlan = plan

        val fallbackBpm = maxOf(plan.outgoingBpm, plan.incomingBpm)
        activeStyle =
            TransitionSelector.selectBeatAdaptive(
                tier = plan.tier,
                outgoing = outAnalysis,
                incoming = inAnalysis,
                creativeEnabled = isCreativeEnabled,
                pitchShiftSemitones = plan.incomingPitchShiftSemitones,
                fallbackBpm = fallbackBpm,
                recentStyles = recentStyles.toList(),
                transitionIndex = transitionIndex,
            )

        incomingSpeedAdjustment =
            if (plan.tier != DjMixTier.PLAIN_CROSSFADE && plan.incomingSpeedAdjustment in 0.90f..1.10f) {
                plan.incomingSpeedAdjustment.toDouble()
            } else {
                1.0
            }
        lastTempoRecoverAt = 0L

        // Strictly preserve pitch (basePitch) to avoid audio distortion during AutoMix.
        if (incomingSpeedAdjustment != 1.0) {
            incomingPlayer.playbackParameters =
                PlaybackParameters(
                    (baseSpeed * incomingSpeedAdjustment).toFloat().coerceIn(0.5f, 2f),
                    basePitch.coerceIn(0.5f, 2f),
                )
        }

        bassSwapFraction =
            if (outAnalysis != null && inAnalysis != null) {
                EnergyProfile.suggestBassSwapFraction(
                    outgoingLow = outAnalysis.lowEnergyProfile,
                    outgoingPosMs = outgoingPositionMs,
                    incomingLow = inAnalysis.lowEnergyProfile,
                    incomingCueMs = incomingCueMs,
                    fadeDurationMs = crossfadeMs,
                )
            } else {
                0.65f
            }

        effectsActive = isCreativeEnabled
        echoFrozen = false
        transitionDurationMs = crossfadeMs
        transitionBeatMs =
            outAnalysis?.grid?.takeIf { it.bpm > 0f }?.beatMs?.toLong()?.coerceIn(250L, 1_500L)
                ?: inAnalysis?.grid?.takeIf { it.bpm > 0f }?.beatMs?.toLong()?.coerceIn(250L, 1_500L)
                ?: FALLBACK_BEAT_MS

        val mixBpm =
            outAnalysis?.grid?.bpm?.takeIf { it > 0f }
                ?: inAnalysis?.grid?.bpm?.takeIf { it > 0f }
                ?: (60_000f / transitionBeatMs.coerceAtLeast(250L))
        val stemSubHz = StemMixAudioProcessor.subBassRootHz(outAnalysis?.key ?: inAnalysis?.key)
        val stemBridgeStyle =
            when (activeStyle) {
                TransitionStyle.STEM_BEAT_BRIDGE -> StemMixAudioProcessor.StemMixStyle.BEAT_BRIDGE
                TransitionStyle.STEM_DRUM_GROOVE -> StemMixAudioProcessor.StemMixStyle.DRUM_GROOVE
                TransitionStyle.STEM_BASS_SURGE -> StemMixAudioProcessor.StemMixStyle.BASS_SURGE
                else -> StemMixAudioProcessor.StemMixStyle.CLEAN_STEM_SWAP
            }

        val outChain = chains[outgoingPlayer]
        val inChain = chains[incomingPlayer]
        outChain?.stemMix?.apply {
            resetToClean(incomingDeck = false)
            bpm = mixBpm
            musicalKeyRootHz = stemSubHz
            stemStyle = if (effectsActive) stemBridgeStyle else StemMixAudioProcessor.StemMixStyle.CLEAN_STEM_SWAP
            stemMixLevel = 0f
        }
        inChain?.stemMix?.apply {
            resetToClean(incomingDeck = true)
            outChain?.stemMix?.let(::syncPhaseFrom)
            bpm = mixBpm
            musicalKeyRootHz = stemSubHz
            // Drive elemental bridge beats from outgoing deck cleanly; keep incoming clean stem swap.
            stemStyle = StemMixAudioProcessor.StemMixStyle.CLEAN_STEM_SWAP
            lowStemGain = 0.08f
            midStemGain = 0.65f
            highStemGain = 0.90f
            stemMixLevel = 0f
        }

        armIncomingFilter(incomingPlayer, plan.tier)
        if (effectsActive) {
            val resolvedReverb = resolveReverbType()
            val resolvedDelay = resolveDelayType()
            outChain?.ambience?.reverbType = resolvedReverb
            outChain?.delay?.let { echo ->
                val effectiveDelay =
                    if (activeStyle == TransitionStyle.ECHO_FREEZE && resolvedDelay == DelayType.SLAPBACK) {
                        DelayType.FILTERED
                    } else {
                        resolvedDelay
                    }
                echo.delayType = effectiveDelay
                echo.frozen = false
                echo.clearTail()
                echo.setDelayMs(musicalDelayMs(effectiveDelay, activeStyle, transitionBeatMs))
                if (activeStyle == TransitionStyle.ECHO_FREEZE) {
                    echo.freezeFeedback = 0.72f
                    echo.wetMix = 0.28f
                }
            }
        }
        publishState(isMixing = true)
        Timber.tag(TAG).d(
            "START %s -> %s | %s | %s | speed=%.3f (no pitch shift) | bpm=%.1f | swap@%.2f",
            outgoingId ?: "?",
            incomingId ?: "?",
            plan.tier,
            activeStyle,
            incomingSpeedAdjustment,
            mixBpm,
            bassSwapFraction,
        )
    }

    fun driveTransition(
        outgoingPlayer: ExoPlayer,
        incomingPlayer: ExoPlayer?,
        progress: Float,
        baseSpeed: Float,
        basePitch: Float,
    ): Pair<Float, Float> {
        val clamped = progress.coerceIn(0f, 1f)
        if (!isEnabled) {
            val outGain = cos(clamped * PI.toFloat() / 2f).coerceIn(0f, 1f)
            val inGain = sin(clamped * PI.toFloat() / 2f).coerceIn(0f, 1f)
            return outGain to inGain
        }

        rideFilterSweep(outgoingPlayer, incomingPlayer, clamped)
        driveStemBlend(outgoingPlayer, incomingPlayer, clamped)
        driveCreativeEffects(outgoingPlayer, incomingPlayer, clamped)
        incomingPlayer?.let { recoverTempoKeepingPitch(it, clamped, baseSpeed, basePitch) }

        val highEnergy = activeStyle == TransitionStyle.BASS_DROP
        val inExponent = if (highEnergy) 0.55 else 0.64
        val outExponent = if (highEnergy) 1.55 else 1.35
        val incomingGain = sin(clamped.toDouble().pow(inExponent) * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
        val rawOutgoing = cos(clamped.toDouble().pow(outExponent) * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
        val tailHoldActive = effectsActive && activeStyle in TailStyles
        val outgoingGain = if (tailHoldActive) maxOf(0.85f * (1f - clamped * 0.4f), rawOutgoing) else rawOutgoing
        return outgoingGain to incomingGain
    }

    fun finishTransition(
        outgoingPlayer: ExoPlayer,
        incomingPlayer: ExoPlayer?,
        baseSpeed: Float,
        basePitch: Float,
    ) {
        stopTransitionEffects(outgoingPlayer, incomingPlayer)
        incomingPlayer?.let { player ->
            val current = player.playbackParameters
            if (abs(current.speed - baseSpeed) > 0.001f || abs(current.pitch - basePitch) > 0.001f) {
                player.playbackParameters = PlaybackParameters(baseSpeed, basePitch)
            }
        }
        if (activePlan != null) {
            recentStyles.addFirst(activeStyle)
            while (recentStyles.size > STYLE_HISTORY) recentStyles.removeLast()
            transitionIndex++
        }
        activePlan = null
        activeStyle = TransitionStyle.TRANSPARENT
        incomingSpeedAdjustment = 1.0
        publishState(isMixing = false)
    }

    fun stopTransitionEffects(
        vararg players: ExoPlayer?,
    ) {
        effectsActive = false
        for (player in players) {
            val chain = player?.let { chains[it] } ?: continue
            chain.tail.stop()
            chain.filter.open()
            chain.stemMix.resetToClean()
            chain.ambience.stop()
            chain.delay.let { delay ->
                delay.frozen = false
                delay.wetMix = 0f
                delay.dryLevel = 1f
                delay.clearTail()
            }
        }
    }

    private fun driveStemBlend(
        outgoingPlayer: ExoPlayer,
        incomingPlayer: ExoPlayer?,
        progress: Float,
    ) {
        val outStem = chains[outgoingPlayer]?.stemMix
        val inStem = incomingPlayer?.let { chains[it]?.stemMix }
        val swap = bassSwapFraction.coerceIn(0.25f, 0.80f)
        val lowHandover = ((progress - (swap - 0.14f)) / 0.28f).coerceIn(0f, 1f)
        val smoothLow = lowHandover * lowHandover * (3f - 2f * lowHandover)

        outStem?.let { stem ->
            stem.lowStemGain = 1f - smoothLow * 0.92f
            stem.midStemGain = 1f - progress * 0.55f
            stem.highStemGain = 1f - (progress * 0.45f)
            // Swell elemental beats/drums/bass in the middle of the blend, then dissolve smoothly.
            val bell = sin(progress * PI).toFloat().coerceIn(0f, 1f)
            stem.stemMixLevel =
                if (effectsActive &&
                    (
                        activeStyle == TransitionStyle.STEM_BEAT_BRIDGE ||
                            activeStyle == TransitionStyle.STEM_DRUM_GROOVE ||
                            activeStyle == TransitionStyle.STEM_BASS_SURGE
                        )
                ) {
                    bell * 0.92f
                } else {
                    0f
                }
        }

        inStem?.let { stem ->
            stem.lowStemGain = 0.08f + smoothLow * 0.92f
            stem.midStemGain = 0.55f + (progress / 0.85f).coerceIn(0f, 1f) * 0.45f
            stem.highStemGain = 0.85f + progress * 0.15f
        }
    }

    private fun armIncomingFilter(
        incomingPlayer: ExoPlayer,
        tier: DjMixTier,
    ) {
        val filter = chains[incomingPlayer]?.filter ?: return
        if (tier == DjMixTier.FULL_DJ || activeStyle == TransitionStyle.BASS_DROP) {
            filter.highPassHz = 760f
            filter.lowPassHz = DjFilterAudioProcessor.OPEN_LOW_PASS_HZ
            filter.snapToTargets()
        } else {
            filter.open()
        }
    }

    private fun rideFilterSweep(
        outgoingPlayer: ExoPlayer,
        incomingPlayer: ExoPlayer?,
        progress: Float,
    ) {
        val tier = activePlan?.tier ?: DjMixTier.PLAIN_CROSSFADE
        val outFilter = chains[outgoingPlayer]?.filter
        val inFilter = incomingPlayer?.let { chains[it]?.filter }
        if (tier == DjMixTier.FULL_DJ || activeStyle == TransitionStyle.BASS_DROP) {
            val swap = bassSwapFraction.coerceIn(0.25f, 0.80f)
            val handover = ((progress - swap) / 0.14f * 0.5f + 0.5f).coerceIn(0f, 1f)
            val outHighPassAmount = (handover / 0.85f).coerceIn(0f, 1f)
            val inOpenAmount = (1f - ((handover - 0.12f) / 0.88f).coerceIn(0f, 1f))
            outFilter?.let {
                it.lowPassHz = logLerp(DjFilterAudioProcessor.OPEN_LOW_PASS_HZ, 2400f, ((progress - 0.3f) / 0.7f).coerceIn(0f, 1f))
                it.highPassHz = logLerp(DjFilterAudioProcessor.OPEN_HIGH_PASS_HZ, 520f, outHighPassAmount)
            }
            inFilter?.let {
                it.lowPassHz = DjFilterAudioProcessor.OPEN_LOW_PASS_HZ
                it.highPassHz = logLerp(DjFilterAudioProcessor.OPEN_HIGH_PASS_HZ, 760f, inOpenAmount)
            }
        } else if (tier == DjMixTier.SMART_CROSSFADE) {
            outFilter?.let {
                it.lowPassHz = logLerp(DjFilterAudioProcessor.OPEN_LOW_PASS_HZ, 3600f, progress.pow(0.8f))
                it.highPassHz = DjFilterAudioProcessor.OPEN_HIGH_PASS_HZ
            }
            inFilter?.let {
                it.lowPassHz = DjFilterAudioProcessor.OPEN_LOW_PASS_HZ
                it.highPassHz = logLerp(520f, DjFilterAudioProcessor.OPEN_HIGH_PASS_HZ, (progress / 0.5f).coerceIn(0f, 1f))
            }
        }
    }

    private fun driveCreativeEffects(
        outgoingPlayer: ExoPlayer,
        incomingPlayer: ExoPlayer?,
        progress: Float,
    ) {
        if (!effectsActive || incomingPlayer == null) return
        val outChain = chains[outgoingPlayer] ?: return
        val inChain = chains[incomingPlayer]
        val wash = (progress / WASH_PEAK_AT).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

        when (activeStyle) {
            TransitionStyle.BASS_DROP -> {
                outChain.filter.stereoWidth = 1f - 0.55f * progress
                inChain?.filter?.let {
                    it.stereoWidth = 0.72f + 0.28f * progress
                    it.pan = orbitPan(progress) * 0.45f
                }
                outChain.ambience.wetMix = 0f
                outChain.delay.wetMix = 0f
            }
            TransitionStyle.STEM_BEAT_BRIDGE,
            TransitionStyle.STEM_DRUM_GROOVE,
            TransitionStyle.STEM_BASS_SURGE, -> {
                outChain.filter.stereoWidth = 1f - 0.35f * progress
                inChain?.filter?.let {
                    it.stereoWidth = 0.85f + 0.15f * progress
                    it.pan = orbitPan(progress) * 0.30f
                }
                outChain.ambience.wetMix = wash * 0.18f
                outChain.delay.wetMix = if (activeStyle == TransitionStyle.STEM_BEAT_BRIDGE) wash * 0.14f else 0f
            }
            else -> {
                if (activeStyle !in TailStyles) outChain.filter.stereoWidth = 1f - 0.65f * progress
                if (activeStyle in TailStyles) outChain.delay.dryLevel = cos(progress * (PI / 2)).toFloat()
                inChain?.filter?.pan = orbitPan(progress)
                outChain.ambience.wetMix = if (activeStyle == TransitionStyle.REVERB_BLOOM) wash * 0.5f else 0f
                if (activeStyle == TransitionStyle.DELAY_BLEND) {
                    outChain.delay.wetMix = wash * 0.46f
                }
                if (activeStyle == TransitionStyle.ECHO_FREEZE) {
                    outChain.delay.wetMix = (progress / ECHO_FREEZE_AT).coerceIn(0f, 1f) * 0.36f
                    if (!echoFrozen && progress >= ECHO_FREEZE_AT) {
                        outChain.delay.frozen = true
                        echoFrozen = true
                    }
                }
            }
        }
    }

    private fun recoverTempoKeepingPitch(
        incomingPlayer: ExoPlayer,
        progress: Float,
        baseSpeed: Float,
        basePitch: Float,
    ) {
        if (incomingSpeedAdjustment == 1.0 || progress < TEMPO_RECOVERY_FROM) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastTempoRecoverAt < TEMPO_UPDATE_MS && progress < 1f) return
        val linearRecovery = ((progress - TEMPO_RECOVERY_FROM) / (1f - TEMPO_RECOVERY_FROM)).coerceIn(0f, 1f)
        val recovery = ((1.0 - cos(linearRecovery * PI)) * 0.5).toFloat()
        val speedFactor = incomingSpeedAdjustment + (1.0 - incomingSpeedAdjustment) * recovery
        val targetSpeed = (baseSpeed * speedFactor).toFloat().coerceIn(0.5f, 2f)
        val safePitch = basePitch.coerceIn(0.5f, 2f)
        val current = incomingPlayer.playbackParameters
        if (abs(current.speed - targetSpeed) >= 0.002f || abs(current.pitch - safePitch) >= 0.001f) {
            incomingPlayer.playbackParameters = PlaybackParameters(targetSpeed, safePitch)
        }
        lastTempoRecoverAt = now
    }

    private fun orbitPan(progress: Float): Float {
        val side = if (transitionIndex % 2 == 0L) -1f else 1f
        val remaining = 1f - progress
        val turns = ORBIT_TURNS * (1f - remaining * remaining)
        return side * cos(2.0 * PI * turns).toFloat() * remaining
    }

    private fun resolveReverbType(): ReverbType =
        when (runCatching { ReverbType.valueOf(Settings.shared.djReverbType) }.getOrNull()) {
            ReverbType.ROOM -> ReverbType.ROOM
            ReverbType.PLATE -> ReverbType.PLATE
            ReverbType.HALL -> ReverbType.HALL
            else -> ReverbPrograms[(transitionIndex % ReverbPrograms.size).toInt()]
        }

    private fun resolveDelayType(): DelayType =
        when (runCatching { DelayType.valueOf(Settings.shared.djDelayType) }.getOrNull()) {
            DelayType.STEREO -> DelayType.STEREO
            DelayType.PING_PONG -> DelayType.PING_PONG
            DelayType.TAPE -> DelayType.TAPE
            DelayType.FILTERED -> DelayType.FILTERED
            DelayType.SLAPBACK -> DelayType.SLAPBACK
            else -> DelayPrograms[(transitionIndex % DelayPrograms.size).toInt()]
        }

    private fun musicalDelayMs(
        program: DelayType,
        style: TransitionStyle,
        beatMs: Long,
    ): Long {
        if (style == TransitionStyle.ECHO_FREEZE) return (beatMs / 2L).coerceIn(120L, 750L)
        return when (program) {
            DelayType.PING_PONG, DelayType.STEREO, DelayType.AUTO -> (beatMs * 3L / 4L).coerceIn(140L, 900L)
            DelayType.TAPE, DelayType.FILTERED -> (beatMs / 2L).coerceIn(120L, 750L)
            DelayType.SLAPBACK -> (beatMs / 4L).coerceIn(75L, 160L)
        }
    }

    private fun logLerp(
        from: Float,
        to: Float,
        t: Float,
    ): Float = exp(ln(from.toDouble()) + (ln(to.toDouble()) - ln(from.toDouble())) * t.coerceIn(0f, 1f)).toFloat()

    private fun publishState(isMixing: Boolean = effectsActive) {
        val current = currentTrackId?.let { analyses[it] }
        val next = nextTrackId?.let { analyses[it] }
        AutoMixStateHolder.update(
            AutoMixState(
                enabled = isEnabled,
                currentBpm = current?.grid?.bpm ?: 0f,
                currentKey = current?.key?.takeIf { it.confidence >= MusicalKey.MIN_USABLE_CONFIDENCE }?.camelot,
                nextBpm = next?.grid?.bpm ?: 0f,
                nextKey = next?.key?.takeIf { it.confidence >= MusicalKey.MIN_USABLE_CONFIDENCE }?.camelot,
                tier = activePlan?.tier,
                style = activePlan?.let { activeStyle },
                isMixing = isMixing,
            ),
        )
    }

    private companion object {
        const val TAG = "BaobeiAutoMix"
        const val FALLBACK_BEAT_MS = 500L
        const val MAX_OUTRO_PULL_MS = 18_000L
        const val MIN_TAIL_MS = 1_000L
        const val TAPE_STOP_BEATS = 1.5f
        const val ECHO_FREEZE_AT = 0.66f
        const val WASH_PEAK_AT = 0.72f
        const val ORBIT_TURNS = 1.5f
        const val TAPE_START_AT = 0.82f
        const val TEMPO_RECOVERY_FROM = 0.72f
        const val TEMPO_UPDATE_MS = 50L
        const val STYLE_HISTORY = 6
        val ReverbPrograms = arrayOf(ReverbType.ROOM, ReverbType.PLATE, ReverbType.HALL)
        val DelayPrograms = arrayOf(DelayType.STEREO, DelayType.PING_PONG, DelayType.TAPE, DelayType.FILTERED, DelayType.SLAPBACK)
        val TailStyles = setOf(TransitionStyle.REVERB_BLOOM, TransitionStyle.DELAY_BLEND, TransitionStyle.ECHO_FREEZE)
    }
}
