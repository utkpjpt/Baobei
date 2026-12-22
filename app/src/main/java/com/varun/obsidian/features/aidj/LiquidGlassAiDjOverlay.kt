package com.varun.obsidian.features.aidj

import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.varun.obsidian.core.music.SearchResult
import com.varun.obsidian.core.ui.frostedLiquidGlass
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class BaobeiAiDjMode { SONGS, DURATION }

private enum class BaobeiAiDjStage { CONFIG, GENERATING, PREVIEW }

private val BaobeiPresetMoods = listOf(
    "Late Night Drive",
    "High Energy Concert",
    "Rooftop Sunset",
    "Deep House Club",
    "Gym Peak Set",
    "Dreamy Lo-Fi",
    "Bollywood Afterparty",
    "Afrobeats Bounce",
)

private val LabourIllusionSteps = listOf(
    "Reading your mood & vibe…",
    "Scanning tracks & tempo…",
    "Matching energy & harmonic key…",
    "Sequencing your setlist…",
)

/**
 * Pure frosted liquid glass slab matching Baobei's native Haze blur & optical sheen —
 * ZERO hard borders (`borderWidth = 0.dp`), theme-adaptive for both Dark & Light modes.
 */
@Composable
private fun Modifier.baobeiFrostSlab(
    shape: Shape,
    isLight: Boolean,
    hazeState: HazeState? = null,
    pressed: Boolean = false,
): Modifier {
    val baseFill = if (isLight) Color(0xFFFFFFFF) else Color(0xFF171513)
    val tintColor = if (isLight) Color(0xFF161412) else Color(0xFFFAF8F5)
    val opacity by animateFloatAsState(
        targetValue = when {
            pressed -> if (isLight) 0.90f else 0.30f
            else -> if (isLight) 0.72f else 0.16f
        },
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "baobeiFrostAlpha",
    )
    return if (hazeState != null) {
        this.frostedLiquidGlass(
            shape = shape,
            tint = if (isLight) Color.White else tintColor,
            baseColor = baseFill,
            hazeState = hazeState,
            borderWidth = 0.dp,
            blurRadius = 36.dp,
            frostedOpacity = if (pressed) opacity.coerceAtLeast(0.68f) else if (isLight) 0.78f else 0.56f,
            rimAlphaTop = if (isLight) 0.45f else 0.24f,
            rimAlphaBottom = 0.04f,
        )
    } else {
        this
            .clip(shape)
            .background(
                if (isLight) baseFill.copy(alpha = opacity)
                else tintColor.copy(alpha = opacity),
                shape,
            )
    }
}

@Composable
private fun rememberBaobeiPress(): Pair<MutableInteractionSource, Boolean> {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    return interaction to pressed
}

/**
 * Floating Liquid Glass `AI DJ` pill anchored cleanly ABOVE Baobei's mini-player bar.
 * Real Haze blur + optical sheen + spring press swell + click blur bloom + ZERO hard borders.
 */
@Composable
fun BaobeiAiDjFloatingButton(
    visible: Boolean,
    hazeState: HazeState?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val ink = if (isLight) Color(0xFF161412) else Color(0xFFFAF8F5)
    val (interaction, pressed) = rememberBaobeiPress()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "baobeiFabScale",
    )
    val pressBlur by animateDpAsState(
        targetValue = if (pressed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 2.5.dp else 0.dp,
        animationSpec = tween(140),
        label = "baobeiFabBlur",
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(
            initialScale = 0.80f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        ) + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.84f) + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = modifier,
    ) {
        val pillShape = CircleShape
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .baobeiFrostSlab(shape = pillShape, isLight = isLight, hazeState = hazeState, pressed = pressed)
                .clip(pillShape)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    },
                )
                .padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (pressBlur > 0.dp) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .blur(pressBlur)
                        .background(ink.copy(alpha = 0.10f), pillShape),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "AI DJ",
                    tint = ink,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "AI DJ",
                    color = ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                )
            }
        }
    }
}

/**
 * Full-screen Liquid Glass AI DJ Mix Studio for Baobei:
 * - Real Haze blur + eased same-hue gradient blur backdrop + ZERO hard borders
 * - Predictive Back gesture (`PredictiveBackHandler`) scaling, rounding & edge-shifting
 * - Sticky header shrink on scroll
 * - Floating label on vibe prompt input
 * - Rolling slot numbers on Tracks / Minutes stepper
 * - Scroll snap fling on mood chips
 * - Labour illusion multi-step generation feedback
 * - Peak-End celebratory checkmark when playlist saves
 * - Spring press exaggeration + click blur bloom + haptics everywhere
 * - Light Mode & Dark Mode adaptive with WCAG AA contrast
 */
@Composable
fun BaobeiLiquidGlassAiDjOverlay(
    hazeState: HazeState?,
    onSearchSongs: suspend (query: String) -> List<SearchResult>,
    onPlaySet: (tracks: List<SearchResult>, startIndex: Int, shuffle: Boolean) -> Unit,
    onSavePlaylist: suspend (title: String, tracks: List<SearchResult>) -> Boolean,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val ink = if (isLight) Color(0xFF161412) else Color(0xFFFAF8F5)
    val subInk = ink.copy(alpha = if (isLight) 0.68f else 0.64f)

    var prompt by remember { mutableStateOf("") }
    var promptFocused by remember { mutableStateOf(false) }
    var concertMode by remember { mutableStateOf(true) }
    var mode by remember { mutableStateOf(BaobeiAiDjMode.SONGS) }
    var targetSongs by remember { mutableIntStateOf(16) }
    var targetMinutes by remember { mutableIntStateOf(45) }

    var stage by remember { mutableStateOf(BaobeiAiDjStage.CONFIG) }
    var labourStep by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var savedPlaylist by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var setTitle by remember { mutableStateOf("") }
    val generatedSet = remember { mutableStateListOf<SearchResult>() }

    // Scroll states for sticky header shrink + snap fling
    val configListState = rememberLazyListState()
    val previewListState = rememberLazyListState()
    val moodRowState = rememberLazyListState()
    val moodSnap = rememberSnapFlingBehavior(lazyListState = moodRowState)

    val headerCollapsed by remember {
        derivedStateOf {
            when (stage) {
                BaobeiAiDjStage.CONFIG -> configListState.firstVisibleItemIndex > 0 || configListState.firstVisibleItemScrollOffset > 40
                BaobeiAiDjStage.PREVIEW -> previewListState.firstVisibleItemIndex > 0 || previewListState.firstVisibleItemScrollOffset > 40
                BaobeiAiDjStage.GENERATING -> false
            }
        }
    }
    val headerTitleSize by animateFloatAsState(
        targetValue = if (headerCollapsed) 18f else 24f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "headerTitleSize",
    )
    val headerSubAlpha by animateFloatAsState(
        targetValue = if (headerCollapsed) 0f else 1f,
        animationSpec = tween(180),
        label = "headerSubAlpha",
    )

    // Android Predictive Back gesture (0f = open, 1f = dismissed)
    var backProgress by remember { mutableFloatStateOf(0f) }
    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    PredictiveBackHandler(enabled = true) { progressFlow ->
        try {
            progressFlow.collect { event ->
                backProgress = event.progress
                backEdge = event.swipeEdge
            }
            backProgress = 0f
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onDismiss()
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }
    val animatedBackProgress by animateFloatAsState(
        targetValue = backProgress,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "baobeiPredictiveBack",
    )

    // Smooth GPU-cheap ambient breath on same-hue eased gradient
    val infinite = rememberInfiniteTransition(label = "baobeiAiDjBreath")
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )

    // Labour illusion step progression while generating
    LaunchedEffect(stage) {
        if (stage == BaobeiAiDjStage.GENERATING) {
            labourStep = 0
            for (i in 1 until LabourIllusionSteps.size) {
                delay(420)
                if (stage == BaobeiAiDjStage.GENERATING) labourStep = i
            }
        }
    }

    val overlayScale = 1f - 0.13f * animatedBackProgress
    val overlayShiftX = with(density) {
        (if (backEdge == BackEventCompat.EDGE_LEFT) 28.dp else (-28).dp).toPx() * animatedBackProgress
    }
    val overlayCorner = (36f * animatedBackProgress).dp
    val overlayAlpha = 1f - 0.35f * animatedBackProgress
    val overlayShape = RoundedCornerShape(overlayCorner)

    // Eased same-hue warm gradient backdrop (smooth transitions, zero harsh bands)
    val bgTop = if (isLight) Color(0xFFF6F2EB) else Color(0xFF1A1511)
    val bgMid = if (isLight) Color(0xFFEEE8DF) else Color(0xFF120F0C)
    val bgBot = if (isLight) Color(0xFFE7E0D6) else Color(0xFF0A0908)
    val glowHue = if (isLight) Color(0xFFD9A679) else Color(0xFFFFA56B)

    fun buildSet() {
        val cleanPrompt = prompt.trim().ifEmpty { "High Energy Concert" }
        stage = BaobeiAiDjStage.GENERATING
        errorMessage = null
        savedPlaylist = false
        generatedSet.clear()
        setTitle = AiDjAnalysisEngine.buildPlaylistName(cleanPrompt, concertMode)

        scope.launch {
            try {
                val queries = buildList {
                    add(cleanPrompt)
                    if (concertMode) {
                        add("$cleanPrompt live concert mix")
                        add("$cleanPrompt anthem festival")
                    } else {
                        add("$cleanPrompt songs playlist")
                    }
                }
                val collected = linkedMapOf<String, SearchResult>()
                for (q in queries) {
                    val found = onSearchSongs(q)
                    found.forEach { track ->
                        if (track.videoId.isNotBlank() &&
                            (track.type.equals("song", ignoreCase = true) || track.type.equals("video", ignoreCase = true))
                        ) {
                            collected.putIfAbsent(track.videoId, track)
                        }
                    }
                    if (collected.size >= 40) break
                }

                if (collected.isEmpty()) {
                    errorMessage = "No tracks found for that vibe. Try another mood."
                    stage = BaobeiAiDjStage.CONFIG
                    return@launch
                }

                val signatures = collected.values.mapIndexed { idx, track ->
                    val energyGuess = ((idx % 7) / 6f).coerceIn(0.2f, 0.95f)
                    AiDjAnalysisEngine.TrackSignature(
                        id = track.videoId,
                        title = track.title,
                        artist = track.uploader,
                        bpm = 0f,
                        camelotKey = null,
                        energy = energyGuess,
                    )
                }
                val ranked = AiDjAnalysisEngine.rankForPrompt(signatures, cleanPrompt)
                val maxTracks = if (mode == BaobeiAiDjMode.SONGS) {
                    targetSongs.coerceIn(5, 40)
                } else {
                    (targetMinutes * 60_000L / 210_000L).toInt().coerceIn(5, 40)
                }
                val picked = ranked.take(maxTracks)
                val sequenced = if (concertMode) {
                    AiDjAnalysisEngine.orderSet(picked, concertMode = true)
                } else {
                    picked
                }
                // Let the labour illusion settle gracefully for a crisp reveal
                delay(280)
                generatedSet.addAll(sequenced.mapNotNull { sig -> collected[sig.id] })
                stage = BaobeiAiDjStage.PREVIEW
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (e: Exception) {
                errorMessage = e.message ?: "Failed to build AI DJ set."
                stage = BaobeiAiDjStage.CONFIG
            }
        }
    }

    fun saveSet() {
        if (generatedSet.isEmpty() || isSaving) return
        isSaving = true
        scope.launch {
            val ok = onSavePlaylist(setTitle.ifBlank { "Baobei AI DJ Set" }, generatedSet.toList())
            isSaving = false
            if (ok) {
                savedPlaylist = true
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNotify("Saved \"$setTitle\" to Library")
            } else {
                onNotify("Could not save playlist")
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = overlayScale
                scaleY = overlayScale
                translationX = overlayShiftX
                alpha = overlayAlpha
            }
            .clip(overlayShape)
            .let { mod ->
                if (hazeState != null) {
                    mod.frostedLiquidGlass(
                        shape = overlayShape,
                        tint = if (isLight) Color.White else Color(0xFFFAF8F5),
                        baseColor = bgMid,
                        hazeState = hazeState,
                        borderWidth = 0.dp,
                        blurRadius = 64.dp,
                        frostedOpacity = if (isLight) 0.88f else 0.82f,
                        rimAlphaTop = 0f,
                        rimAlphaBottom = 0f,
                    )
                } else {
                    mod.background(bgMid.copy(alpha = 0.96f))
                }
            }
            // Multi-stop eased same-hue gradient blur wash (~80% frosted depth)
            .background(
                Brush.verticalGradient(
                    0.0f to bgTop.copy(alpha = 0.80f),
                    0.45f to bgMid.copy(alpha = 0.72f),
                    1.0f to bgBot.copy(alpha = 0.86f),
                ),
            )
            .background(
                Brush.radialGradient(
                    0.0f to glowHue.copy(alpha = (if (isLight) 0.14f else 0.10f) + 0.05f * breath),
                    0.55f to glowHue.copy(alpha = 0.03f),
                    1.0f to Color.Transparent,
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(if (headerCollapsed) 8.dp else 14.dp))

            // Sticky shrinking header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (headerCollapsed) 38.dp else 44.dp)
                            .baobeiFrostSlab(CircleShape, isLight = isLight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(if (headerCollapsed) 18.dp else 20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "AI DJ Mix",
                            color = ink,
                            fontSize = headerTitleSize.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                        )
                        if (headerSubAlpha > 0.02f) {
                            Text(
                                text = if (concertMode) "Harmonic Concert Arc" else "Smart Mood Setlist",
                                color = subInk,
                                fontSize = 14.sp,
                                modifier = Modifier.graphicsLayer { alpha = headerSubAlpha },
                            )
                        }
                    }
                }

                BaobeiGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    isLight = isLight,
                    ink = ink,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                )
            }

            Spacer(Modifier.height(if (headerCollapsed) 12.dp else 20.dp))

            AnimatedContent(
                targetState = stage,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                    (fadeIn(tween(260, easing = ease)) + slideInVertically(
                        initialOffsetY = { it / 14 },
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                    )).togetherWith(
                        fadeOut(tween(160)) + slideOutVertically(targetOffsetY = { -it / 16 }),
                    )
                },
                label = "baobeiAiDjStage",
            ) { currentStage ->
                when (currentStage) {
                    BaobeiAiDjStage.CONFIG -> {
                        LazyColumn(
                            state = configListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            // Floating-label vibe input card
                            item {
                                val labelRaised = promptFocused || prompt.isNotEmpty()
                                val labelSize by animateFloatAsState(
                                    targetValue = if (labelRaised) 12f else 16f,
                                    animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
                                    label = "floatLabelSize",
                                )
                                val labelY by animateDpAsState(
                                    targetValue = if (labelRaised) 0.dp else 18.dp,
                                    animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
                                    label = "floatLabelY",
                                )
                                val labelColor by animateColorAsState(
                                    targetValue = if (promptFocused) ink else subInk,
                                    animationSpec = tween(180),
                                    label = "floatLabelColor",
                                )

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .baobeiFrostSlab(RoundedCornerShape(24.dp), isLight = isLight)
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    val inputShape = RoundedCornerShape(16.dp)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(inputShape)
                                            .background(ink.copy(alpha = if (isLight) 0.06f else 0.08f), inputShape)
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                    ) {
                                        Text(
                                            text = "Describe your vibe…",
                                            color = labelColor,
                                            fontSize = labelSize.sp,
                                            fontWeight = if (labelRaised) FontWeight.SemiBold else FontWeight.Normal,
                                            modifier = Modifier.graphicsLayer { translationY = labelY.toPx() },
                                        )
                                        BasicTextField(
                                            value = prompt,
                                            onValueChange = { prompt = it },
                                            singleLine = false,
                                            maxLines = 3,
                                            textStyle = TextStyle(
                                                color = ink,
                                                fontSize = 16.sp,
                                                lineHeight = 22.sp,
                                            ),
                                            cursorBrush = SolidColor(ink),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 18.dp)
                                                .onFocusChanged { promptFocused = it.isFocused },
                                        )
                                    }
                                    if (errorMessage != null) {
                                        Text(
                                            text = errorMessage.orEmpty(),
                                            color = MaterialTheme.colorScheme.error,
                                            fontSize = 14.sp,
                                        )
                                    }
                                }
                            }

                            // Scroll-snap horizontal mood chips
                            item {
                                LazyRow(
                                    state = moodRowState,
                                    flingBehavior = moodSnap,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp),
                                ) {
                                    items(BaobeiPresetMoods) { mood ->
                                        val selected = prompt.equals(mood, ignoreCase = true)
                                        BaobeiGlassMoodChip(
                                            label = mood,
                                            selected = selected,
                                            isLight = isLight,
                                            ink = ink,
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                prompt = mood
                                            },
                                        )
                                    }
                                }
                            }

                            // Concert Mode + Rolling Number Stepper
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .baobeiFrostSlab(RoundedCornerShape(24.dp), isLight = isLight)
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Concert Mode",
                                                color = ink,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "Opener → Rising → Peak → Closer",
                                                color = subInk,
                                                fontSize = 14.sp,
                                            )
                                        }
                                        Switch(
                                            checked = concertMode,
                                            onCheckedChange = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                concertMode = it
                                            },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = if (isLight) Color.White else Color.Black,
                                                checkedTrackColor = ink,
                                                uncheckedThumbColor = ink.copy(alpha = 0.85f),
                                                uncheckedTrackColor = ink.copy(alpha = 0.16f),
                                                uncheckedBorderColor = Color.Transparent,
                                                checkedBorderColor = Color.Transparent,
                                            ),
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(CircleShape)
                                            .background(ink.copy(alpha = 0.08f))
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        BaobeiSegmentedTab(
                                            label = "By Songs",
                                            selected = mode == BaobeiAiDjMode.SONGS,
                                            isLight = isLight,
                                            ink = ink,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                mode = BaobeiAiDjMode.SONGS
                                            },
                                        )
                                        BaobeiSegmentedTab(
                                            label = "By Duration",
                                            selected = mode == BaobeiAiDjMode.DURATION,
                                            isLight = isLight,
                                            ink = ink,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                mode = BaobeiAiDjMode.DURATION
                                            },
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = if (mode == BaobeiAiDjMode.SONGS) "Tracks" else "Minutes",
                                            color = subInk,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            BaobeiGlassIconButton(
                                                icon = Icons.Rounded.Remove,
                                                contentDescription = "Decrease",
                                                isLight = isLight,
                                                ink = ink,
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (mode == BaobeiAiDjMode.SONGS) {
                                                        targetSongs = (targetSongs - 2).coerceAtLeast(6)
                                                    } else {
                                                        targetMinutes = (targetMinutes - 10).coerceAtLeast(15)
                                                    }
                                                },
                                            )
                                            // Rolling slot numbers animation
                                            val displayVal = if (mode == BaobeiAiDjMode.SONGS) targetSongs else targetMinutes
                                            AnimatedContent(
                                                targetState = displayVal,
                                                transitionSpec = {
                                                    val up = targetState > initialState
                                                    (slideInVertically { if (up) it else -it } + fadeIn(tween(180)))
                                                        .togetherWith(slideOutVertically { if (up) -it else it } + fadeOut(tween(140)))
                                                },
                                                label = "rollingNumber",
                                            ) { num ->
                                                Text(
                                                    text = if (mode == BaobeiAiDjMode.SONGS) "$num" else "${num}m",
                                                    color = ink,
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                            BaobeiGlassIconButton(
                                                icon = Icons.Rounded.Add,
                                                contentDescription = "Increase",
                                                isLight = isLight,
                                                ink = ink,
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (mode == BaobeiAiDjMode.SONGS) {
                                                        targetSongs = (targetSongs + 2).coerceAtMost(36)
                                                    } else {
                                                        targetMinutes = (targetMinutes + 10).coerceAtMost(120)
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            // Von Restorff Effect: single unmistakable primary CTA
                            item {
                                Spacer(Modifier.height(4.dp))
                                BaobeiGlassActionPill(
                                    label = "Generate Set",
                                    icon = Icons.Rounded.AutoAwesome,
                                    primary = true,
                                    isLight = isLight,
                                    ink = ink,
                                    modifier = Modifier.fillMaxWidth().height(54.dp),
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        buildSet()
                                    },
                                )
                            }
                        }
                    }

                    BaobeiAiDjStage.GENERATING -> {
                        BaobeiGeneratingSkeleton(
                            isLight = isLight,
                            ink = ink,
                            subInk = subInk,
                            statusLabel = LabourIllusionSteps[labourStep.coerceIn(LabourIllusionSteps.indices)],
                        )
                    }

                    BaobeiAiDjStage.PREVIEW -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .baobeiFrostSlab(RoundedCornerShape(24.dp), isLight = isLight)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column {
                                    Text(
                                        text = setTitle,
                                        color = ink,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${generatedSet.size} tracks • ${if (concertMode) "Harmonic energy arc" else "Smart mood order"}",
                                        color = subInk,
                                        fontSize = 14.sp,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BaobeiGlassActionPill(
                                        label = "Play Set",
                                        icon = Icons.Rounded.PlayArrow,
                                        primary = true,
                                        isLight = isLight,
                                        ink = ink,
                                        modifier = Modifier.weight(1.2f).height(48.dp),
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onPlaySet(generatedSet.toList(), 0, false)
                                            onDismiss()
                                        },
                                    )
                                    BaobeiGlassActionPill(
                                        label = "Shuffle",
                                        icon = Icons.Rounded.Shuffle,
                                        primary = false,
                                        isLight = isLight,
                                        ink = ink,
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onPlaySet(generatedSet.toList(), 0, true)
                                            onDismiss()
                                        },
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BaobeiGlassActionPill(
                                        label = when {
                                            savedPlaylist -> "Saved!"
                                            isSaving -> "Saving…"
                                            else -> "Save"
                                        },
                                        icon = if (savedPlaylist) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd,
                                        primary = false,
                                        celebrate = savedPlaylist,
                                        isLight = isLight,
                                        ink = ink,
                                        modifier = Modifier.weight(1f).height(46.dp),
                                        onClick = { saveSet() },
                                    )
                                    BaobeiGlassActionPill(
                                        label = "Start Over",
                                        icon = Icons.Rounded.Refresh,
                                        primary = false,
                                        isLight = isLight,
                                        ink = ink,
                                        modifier = Modifier.weight(1f).height(46.dp),
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            stage = BaobeiAiDjStage.CONFIG
                                        },
                                    )
                                }
                            }

                            LazyColumn(
                                state = previewListState,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(bottom = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(generatedSet, key = { idx, t -> "${t.videoId}_$idx" }) { index, track ->
                                    BaobeiStaggeredTrackRow(
                                        index = index,
                                        total = generatedSet.size,
                                        track = track,
                                        concertMode = concertMode,
                                        isLight = isLight,
                                        ink = ink,
                                        subInk = subInk,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onPlaySet(generatedSet.toList(), index, false)
                                            onDismiss()
                                        },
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

@Composable
private fun BaobeiGeneratingSkeleton(
    isLight: Boolean,
    ink: Color,
    subInk: Color,
    statusLabel: String,
) {
    val infinite = rememberInfiniteTransition(label = "baobeiGenPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .baobeiFrostSlab(CircleShape, isLight = isLight),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                color = ink,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(30.dp),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(
                targetState = statusLabel,
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInVertically { it / 2 })
                        .togetherWith(fadeOut(tween(180)) + slideOutVertically { -it / 2 })
                },
                label = "labourLabel",
            ) { label ->
                Text(
                    text = label,
                    color = ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = "Building harmonic flow",
                color = subInk,
                fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        repeat(4) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .graphicsLayer { alpha = pulse }
                    .baobeiFrostSlab(RoundedCornerShape(18.dp), isLight = isLight),
            )
        }
    }
}

@Composable
private fun BaobeiStaggeredTrackRow(
    index: Int,
    total: Int,
    track: SearchResult,
    concertMode: Boolean,
    isLight: Boolean,
    ink: Color,
    subInk: Color,
    onClick: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index.coerceAtMost(10) * 32L)
        shown = true
    }
    val (interaction, pressed) = rememberBaobeiPress()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
        label = "baobeiRowScale",
    )
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(240)) + slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow),
        ),
    ) {
        val role = if (concertMode) AiDjAnalysisEngine.roleForIndex(index, total) else null
        val shape = RoundedCornerShape(18.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .baobeiFrostSlab(shape = shape, isLight = isLight, pressed = pressed)
                .clip(shape)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                )
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ink.copy(alpha = 0.08f)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.uploader,
                    color = subInk,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (role != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ink.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = role.label,
                        color = ink.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun BaobeiGlassMoodChip(
    label: String,
    selected: Boolean,
    isLight: Boolean,
    ink: Color,
    onClick: () -> Unit,
) {
    val (interaction, pressed) = rememberBaobeiPress()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "baobeiChipScale",
    )
    val fill by animateFloatAsState(
        targetValue = when {
            selected -> 0.94f
            pressed -> 0.24f
            else -> 0.12f
        },
        animationSpec = tween(160),
        label = "baobeiChipFill",
    )
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(ink.copy(alpha = fill), CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) (if (isLight) Color.White else Color.Black) else ink,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun BaobeiSegmentedTab(
    label: String,
    selected: Boolean,
    isLight: Boolean,
    ink: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val (interaction, pressed) = rememberBaobeiPress()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
        label = "baobeiSegScale",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 42.dp)
            .clip(CircleShape)
            .background(if (selected) ink else Color.Transparent, CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) (if (isLight) Color.White else Color.Black) else ink.copy(alpha = 0.8f),
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun BaobeiGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    isLight: Boolean,
    ink: Color,
    onClick: () -> Unit,
) {
    val (interaction, pressed) = rememberBaobeiPress()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.09f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "baobeiIconScale",
    )
    Box(
        modifier = Modifier
            .size(42.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .baobeiFrostSlab(CircleShape, isLight = isLight, pressed = pressed)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = ink,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun BaobeiGlassActionPill(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    isLight: Boolean,
    ink: Color,
    celebrate: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val (interaction, pressed) = rememberBaobeiPress()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 1.045f
            celebrate -> 1.03f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "baobeiPillScale",
    )
    val pressBlur by animateDpAsState(
        targetValue = if (pressed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 2.dp else 0.dp,
        animationSpec = tween(120),
        label = "baobeiPillBlur",
    )
    val contentColor = when {
        celebrate -> Color(0xFF2ECC71)
        primary -> if (isLight) Color.White else Color.Black
        else -> ink
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .let { mod ->
                if (primary) {
                    mod
                        .clip(CircleShape)
                        .background(ink.copy(alpha = if (pressed) 0.86f else 0.96f), CircleShape)
                } else {
                    mod.baobeiFrostSlab(CircleShape, isLight = isLight, pressed = pressed)
                }
            }
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (pressBlur > 0.dp) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .blur(pressBlur)
                    .background(contentColor.copy(alpha = 0.08f), CircleShape),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                color = contentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
