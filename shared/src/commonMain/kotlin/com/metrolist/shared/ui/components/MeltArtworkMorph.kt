package com.metrolist.shared.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.Image

/** Returns true if hardware AGSL melt morph shader is supported on this platform/API level. */
internal expect fun isArtworkMeltShaderSupported(): Boolean

/**
 * Renders an organic fluid Melt transition from [fromImage] to [toImage] driven by [progress] in `0f..1f`.
 * Zero per-frame heap allocations on Android API 33+; skips rendering if the shader cannot initialize.
 */
@Composable
internal expect fun MeltArtworkCanvas(
    fromImage: Image,
    toImage: Image,
    progress: () -> Float,
    timeSeconds: () -> Float = { progress().coerceIn(0f, 1f) * 3.2f },
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
)
