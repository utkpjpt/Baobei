package com.metrolist.shared.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.Image

internal actual fun isArtworkMeltShaderSupported(): Boolean = false

@Composable
internal actual fun MeltArtworkCanvas(
    fromImage: Image,
    toImage: Image,
    progress: () -> Float,
    timeSeconds: () -> Float,
    contentScale: ContentScale,
    modifier: Modifier,
) = Unit
