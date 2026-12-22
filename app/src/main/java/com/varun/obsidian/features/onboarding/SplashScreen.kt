package com.varun.obsidian.features.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.varun.obsidian.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Polished 60fps Baobei opening animation:
 * - Same-hue warm obsidian eased radial gradient (no harsh banding)
 * - Damped spring emblem settle with subtle overshoot (GPU graphicsLayer only)
 * - Soft expanding aura sweep ring
 * - Crisp staggered wordmark reveal
 * - Fast, silky dissolve into the app (~1.15s total)
 */
@Composable
fun SplashScreen(
    onSplashComplete: () -> Unit
) {
    val emblemScale = remember { Animatable(0.68f) }
    val emblemAlpha = remember { Animatable(0f) }
    val ringProgress = remember { Animatable(0f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkShift = remember { Animatable(18f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    val smoothCurve = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    LaunchedEffect(Unit) {
        // Phase 1: Emblem settles smoothly with organic spring overshoot
        launch {
            emblemAlpha.animateTo(1f, tween(340, easing = smoothCurve))
        }
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
        // Phase 2: Soft radial light ring expands cleanly
        launch {
            delay(120)
            ringProgress.animateTo(1f, tween(760, easing = smoothCurve))
        }
        // Phase 3: Staggered wordmark glide
        launch {
            delay(160)
            wordmarkAlpha.animateTo(1f, tween(360, easing = smoothCurve))
        }
        launch {
            delay(160)
            wordmarkShift.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
        // Phase 4: Silky dissolve into Home
        delay(880)
        launch {
            exitScale.animateTo(1.06f, tween(340, easing = FastOutSlowInEasing))
        }
        exitAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
        onSplashComplete()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = exitAlpha.value
                scaleX = exitScale.value
                scaleY = exitScale.value
            }
            .background(
                Brush.radialGradient(
                    0.0f to Color(0xFF261E18),
                    0.35f to Color(0xFF171310),
                    0.72f to Color(0xFF0E0C0A),
                    1.0f to Color(0xFF090807),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle GPU-cheap radial halo pulse
        Canvas(modifier = Modifier.fillMaxSize()) {
            val p = ringProgress.value
            if (p > 0f && p < 1f) {
                val radius = size.minDimension * (0.14f + 0.34f * p)
                val ringAlpha = (1f - p) * 0.22f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFB27A).copy(alpha = ringAlpha),
                            Color(0xFFFF7A45).copy(alpha = ringAlpha * 0.35f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(size.width / 2f, size.height / 2f),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.baobei_butterfly_logo),
                contentDescription = "Baobei",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(124.dp)
                    .graphicsLayer {
                        scaleX = emblemScale.value
                        scaleY = emblemScale.value
                        alpha = emblemAlpha.value
                    },
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Baobei",
                color = Color(0xFFFAF8F5),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha.value
                    translationY = wordmarkShift.value
                },
            )
        }
    }
}
