package com.metrolist.shared.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.rememberConstraintsSizeResolver
import coil3.decode.DataSource
import coil3.request.ImageRequest
import coil3.size.Scale
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.player.LocalPlayerTrackArtwork
import com.metrolist.shared.ui.player.ShareMiniPlayerArtwork

@Composable
fun CrossfadeArtwork(
    currentUrl: String?,
    nextUrl: String?,
    progress: () -> Float,
    contentDescription: String?,
    contentScale: ContentScale,
    modifier: Modifier,
    animate: Boolean = true,
) {
    val crossfadeProgress = { if (nextUrl == null) 0f else progress().coerceIn(0f, 1f) }
    val shaderSupported = animate && isArtworkMeltShaderSupported()
    val currentCoilImage = rememberDecodedArtworkImage(currentUrl, shaderSupported)
    val nextCoilImage = rememberDecodedArtworkImage(nextUrl, shaderSupported)

    var settledUrl by remember { mutableStateOf(currentUrl) }
    var settledImage by remember { mutableStateOf<coil3.Image?>(null) }
    var lastAutoMixTargetUrl by remember { mutableStateOf<String?>(null) }
    val manualMeltProgress = remember { Animatable(1f) }

    if (nextUrl != null && crossfadeProgress() > 0.05f) {
        lastAutoMixTargetUrl = nextUrl
    }
    if (currentUrl == settledUrl && currentCoilImage != null && nextUrl == null) {
        settledImage = currentCoilImage
    }

    LaunchedEffect(currentUrl, nextUrl, currentCoilImage, shaderSupported) {
        if (nextUrl != null) {
            settledUrl = currentUrl
            if (currentCoilImage != null) settledImage = currentCoilImage
            manualMeltProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (currentUrl != settledUrl) {
            if (!shaderSupported || settledImage == null || currentUrl == null || currentUrl == lastAutoMixTargetUrl) {
                if (currentUrl == lastAutoMixTargetUrl) lastAutoMixTargetUrl = null
                if (currentCoilImage != null || currentUrl == null) {
                    settledUrl = currentUrl
                    settledImage = currentCoilImage
                }
                manualMeltProgress.snapTo(1f)
            } else if (currentCoilImage != null && settledImage !== currentCoilImage) {
                manualMeltProgress.snapTo(0f)
                manualMeltProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
                )
                settledUrl = currentUrl
                settledImage = currentCoilImage
            }
        }
    }

    val manualMeltFrom = settledImage
    val meltPair =
        when {
            nextUrl != null && shaderSupported && currentCoilImage != null && nextCoilImage != null ->
                Triple(currentCoilImage, nextCoilImage, crossfadeProgress)
            nextUrl == null && shaderSupported && currentUrl != settledUrl &&
                manualMeltFrom != null && currentCoilImage != null &&
                manualMeltFrom !== currentCoilImage && manualMeltProgress.value < 1f ->
                Triple(manualMeltFrom, currentCoilImage, { manualMeltProgress.value })
            else -> null
        }
    val autoMixMeltReady = nextUrl != null && meltPair != null

    Box(modifier, contentAlignment = Alignment.Center) {
        LoadingArtwork(
            url = currentUrl,
            shareMiniPlayerArtwork = true,
            animate = animate,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier =
                Modifier.matchParentSize().graphicsLayer {
                    alpha =
                        when {
                            meltPair != null -> 0f
                            nextUrl != null -> 1f - crossfadeProgress()
                            else -> 1f
                        }
                },
        )
        if (nextUrl != null && !autoMixMeltReady) {
            LoadingArtwork(
                url = nextUrl,
                animate = animate,
                contentDescription = null,
                contentScale = contentScale,
                modifier =
                    Modifier.matchParentSize().graphicsLayer {
                        val p = crossfadeProgress()
                        alpha = p
                        val subtleScale = 1f + (1f - p) * 0.03f
                        scaleX = subtleScale
                        scaleY = subtleScale
                    },
            )
        }
        if (meltPair != null) {
            MeltArtworkCanvas(
                fromImage = meltPair.first,
                toImage = meltPair.second,
                progress = meltPair.third,
                contentScale = contentScale,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

@Composable
private fun rememberDecodedArtworkImage(
    url: String?,
    enabled: Boolean,
): coil3.Image? {
    if (!enabled || url.isNullOrBlank()) return null
    val platformContext = LocalPlatformContext.current
    val painter =
        rememberAsyncImagePainter(
            model =
                remember(platformContext, url) {
                    ImageRequest.Builder(platformContext).data(url).size(512).build()
                },
        )
    val state by painter.state.collectAsState()
    return (state as? AsyncImagePainter.State.Success)?.result?.image
}

@Composable
private fun LoadingArtwork(
    url: String?,
    contentDescription: String?,
    contentScale: ContentScale,
    modifier: Modifier,
    animate: Boolean = true,
    shareMiniPlayerArtwork: Boolean = false,
) {
    val prepared = LocalPlayerTrackArtwork.current?.takeIf { it.url == url }
    if (prepared != null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            val bitmap = prepared.bitmap
            if (bitmap != null) {
                Image(
                    painter = remember(bitmap) { BitmapPainter(bitmap) },
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = MetrolistIcons.Outlined.MusicNote,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        return
    }
    val context = LocalPlatformContext.current
    val sizeResolver = rememberConstraintsSizeResolver()
    val decodeScale = if (contentScale == ContentScale.Fit || contentScale == ContentScale.Inside) Scale.FIT else Scale.FILL
    val request =
        remember(url, context, sizeResolver, decodeScale) {
            ImageRequest
                .Builder(context)
                .data(url)
                .size(sizeResolver)
                .scale(decodeScale)
                .build()
        }
    var artworkSize by remember { mutableStateOf(IntSize.Zero) }
    PrefetchPlayerArtwork(request, artworkSize)
    var preview by remember { mutableStateOf<Painter?>(null) }
    val painter =
        rememberAsyncImagePainter(
            model = request,
            onState = { state ->
                when (state) {
                    is AsyncImagePainter.State.Success -> preview = state.painter
                    is AsyncImagePainter.State.Error -> preview = null
                    else -> Unit
                }
            },
        )
    val state by painter.state.collectAsState()
    if (shareMiniPlayerArtwork) ShareMiniPlayerArtwork(url, (state as? AsyncImagePainter.State.Success)?.result)
    val loading = state is AsyncImagePainter.State.Empty || state is AsyncImagePainter.State.Loading
    val previewPainter = preview.takeUnless { url.isNullOrBlank() }
    val loaded = !loading || previewPainter != null || url.isNullOrBlank()
    val imageAlpha by animateFloatAsState(
        targetValue = if (loaded) 1f else 0f,
        animationSpec =
            if (!animate || (state as? AsyncImagePainter.State.Success)?.result?.dataSource ==
                DataSource.MEMORY_CACHE
            ) {
                snap()
            } else {
                tween(220)
            },
        label = "miniPlayerArtworkFade",
    )
    Box(modifier.then(sizeResolver).onSizeChanged { artworkSize = it }, contentAlignment = Alignment.Center) {
        Image(
            painter = previewPainter ?: painter,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = imageAlpha },
        )
        if (state is AsyncImagePainter.State.Error) {
            Icon(
                imageVector = MetrolistIcons.Outlined.MusicNote,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }
        if (!loaded && animate) ContainedLoadingIndicator(Modifier.size(32.dp).alpha(1f - imageAlpha))
    }
}
