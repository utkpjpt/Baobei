/*
 * Monochrome Vinyl/CD Disc and Vintage Cassette Player artwork composables.
 */

package com.metrolist.shared.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.metrolist.shared.ui.components.NothingRedAccent
import com.metrolist.shared.ui.components.dotMatrixMeshOverlay
import com.metrolist.shared.ui.components.ndot57FontFamily
import com.metrolist.shared.ui.components.nothingSolidTileReflection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Spinning monochrome Vinyl/CD platter with concentric grooves and centered label slot.
 */
@Composable
fun VinylDiscArtworkFrame(
    isPlaying: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
    centerArt: @Composable BoxScope.() -> Unit,
) {
    val spin by
        if (isPlaying) {
            rememberInfiniteTransition(label = "discSpin").animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
                label = "discAngle",
            )
        } else {
            androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        }

    Box(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = min(size.width, size.height) * 0.46f
            val center = Offset(size.width / 2f, size.height / 2f)

            rotate(degrees = spin, pivot = center) {
                // Dark vinyl / CD body
                drawCircle(color = Color(0xFF0A0A0C), radius = radius, center = center)
                drawCircle(
                    color = Color(0xFF2A2A2E),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                // Concentric grooves
                for (step in 1..6) {
                    val gr = radius * (0.45f + step * 0.08f)
                    drawCircle(
                        color = Color(0xFF222226),
                        radius = gr,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                // Specular diagonal sheen marks
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(center.x - radius * 0.7f, center.y - radius * 0.25f),
                    end = Offset(center.x + radius * 0.7f, center.y + radius * 0.25f),
                    strokeWidth = 10.dp.toPx(),
                )
            }

            // Pivot & minimalist tonearm on top-right
            val pivot = Offset(size.width * 0.88f, size.height * 0.14f)
            drawCircle(color = Color(0xFF1E1E22), radius = 8.dp.toPx(), center = pivot)
            drawCircle(color = Color(0xFFF2F2F2), radius = 8.dp.toPx(), center = pivot, style = Stroke(1.5.dp.toPx()))
            val reach = radius * (0.90f - 0.42f * progress.coerceIn(0f, 1f))
            val angle = (-28.0) * PI / 180.0
            val stylus = Offset(center.x + (reach * cos(angle)).toFloat(), center.y - (reach * sin(angle)).toFloat())
            drawLine(color = Color(0xFFF2F2F2), start = pivot, end = stylus, strokeWidth = 2.dp.toPx())
            drawCircle(color = NothingRedAccent, radius = 3.5.dp.toPx(), center = stylus)
        }

        // Center circular album label spinning with disc
        Box(
            modifier =
                Modifier
                    .fillMaxSize(0.38f)
                    .graphicsLayer { rotationZ = spin }
                    .clip(CircleShape)
                    .border(1.5.dp, Color(0xFF2E2E35), CircleShape),
            contentAlignment = Alignment.Center,
            content = centerArt,
        )
        // Center spindle dot
        Box(
            modifier =
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0A0A0C))
                    .border(1.dp, Color(0xFFF2F2F2), CircleShape),
        )
    }
}

/**
 * Vintage monochrome cassette shell with dual rotating tape reels and centered album window.
 */
@Composable
fun CassetteTapeArtworkFrame(
    isPlaying: Boolean,
    trackTitle: String,
    modifier: Modifier = Modifier,
    windowArt: @Composable BoxScope.() -> Unit,
) {
    val reelSpin by
        if (isPlaying) {
            rememberInfiniteTransition(label = "cassetteReels").animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
                label = "reelAngle",
            )
        } else {
            androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        }

    Box(
        modifier =
            modifier
                .aspectRatio(1.38f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF141417))
                .border(1.5.dp, Color(0xFF2D2D34), RoundedCornerShape(10.dp))
                .padding(14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top label bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SIDE A // 90",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8A8A8A),
                )
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) NothingRedAccent else Color(0xFF3A3A40)),
                )
            }

            // Label & dual reel window
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF0B0B0D))
                        .border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(6.dp))
                        .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CassetteReel(angle = reelSpin)
                Box(
                    modifier =
                        Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, Color(0xFF2C2C32), RoundedCornerShape(4.dp)),
                    content = windowArt,
                )
                CassetteReel(angle = reelSpin)
            }

            // Bottom trapezoid bridge strip
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.74f)
                        .height(18.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF1D1D22))
                        .border(1.dp, Color(0xFF2E2E35), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = trackTitle.uppercase().take(22),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFD0D0D6),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CassetteReel(angle: Float) {
    Canvas(modifier = Modifier.size(34.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f
        drawCircle(color = Color(0xFF1D1D22), radius = r, center = center)
        drawCircle(color = Color(0xFF42424A), radius = r, center = center, style = Stroke(1.5.dp.toPx()))
        rotate(angle, center) {
            for (i in 0 until 3) {
                val a = (i * 120.0) * PI / 180.0
                drawLine(
                    color = Color(0xFFF2F2F2),
                    start = Offset(center.x + (r * 0.25f * cos(a)).toFloat(), center.y + (r * 0.25f * sin(a)).toFloat()),
                    end = Offset(center.x + (r * 0.72f * cos(a)).toFloat(), center.y + (r * 0.72f * sin(a)).toFloat()),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
        drawCircle(color = Color(0xFF0B0B0D), radius = r * 0.26f, center = center)
    }
}

/**
 * Analog rotary dial turntable / receiver bezel with 60 precision ticks, sweeping red needle,
 * 3D depth, dot-matrix mesh, and centered circular album artwork.
 */
@Composable
fun AnalogDialArtworkFrame(
    isPlaying: Boolean,
    progress: Float,
    trackTitle: String,
    modifier: Modifier = Modifier,
    centerArt: @Composable BoxScope.() -> Unit,
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val pulse by
        if (isPlaying) {
            rememberInfiniteTransition(label = "analogDialPulse").animateFloat(
                initialValue = 0.65f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                label = "analogPulseAlpha",
            )
        } else {
            androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
        }

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val frameBg = if (isDark) Color(0xFF131317) else Color(0xFFD6D6DF)
    val dialBg = if (isDark) Color(0xFF0B0B0E) else Color(0xFFC8C8D2)
    val bezelStroke = if (isDark) Color(0xFF2F3038) else Color(0xFF9C9CA8)
    val activeMinorTick = if (isDark) Color(0xFFF2F2F5) else Color(0xFF16161B)
    val inactiveMajorTick = if (isDark) Color(0xFF5A5A64) else Color(0xFF6B6B76)
    val inactiveMinorTick = if (isDark) Color(0xFF32323A) else Color(0xFF9A9AA6)
    val screwColor = if (isDark) Color(0xFF2D2D34) else Color(0xFF9696A2)
    val artBorderColor = if (isDark) Color(0xFF34343D) else Color(0xFFA0A0AC)
    val pillBg = if (isDark) Color(0xFF0A0A0C).copy(alpha = 0.92f) else Color(0xFFE2E2EA).copy(alpha = 0.94f)
    val pillBorder = if (isDark) Color(0xFF2C2C34) else Color(0xFFACACC0)
    val pillText = if (isDark) Color(0xFFEAEAEF) else Color(0xFF121216)

    val frameShape = RoundedCornerShape(14.dp)
    Box(
        modifier =
            modifier
                .aspectRatio(1f)
                .graphicsLayer {
                    cameraDistance = 14f * density
                }
                .clip(frameShape)
                .background(frameBg)
                .dotMatrixMeshOverlay(shape = frameShape, isDark = isDark, spacing = 8.dp, dotRadius = 0.85.dp)
                .nothingSolidTileReflection(shape = frameShape, isDark = isDark, includeDotMesh = false)
                .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = min(size.width, size.height) * 0.47f
            val tickInnerR = outerR * 0.86f
            val tickMajorInnerR = outerR * 0.80f

            // Outer recessed analog bezel
            drawCircle(color = dialBg, radius = outerR, center = center)
            drawCircle(
                color = bezelStroke,
                radius = outerR,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )

            // 60 precision radial tick marks across 270-degree analog sweep (-225 to +45 deg)
            val sweepTotal = 270f
            val startDeg = 135f
            for (i in 0..60) {
                val frac = i / 60f
                val deg = startDeg + frac * sweepTotal
                val rad = deg * PI / 180.0
                val isMajor = i % 5 == 0
                val innerR = if (isMajor) tickMajorInnerR else tickInnerR
                val active = frac <= clampedProgress
                val tickColor =
                    when {
                        active && isMajor -> NothingRedAccent
                        active -> activeMinorTick
                        isMajor -> inactiveMajorTick
                        else -> inactiveMinorTick
                    }
                drawLine(
                    color = tickColor,
                    start = Offset(center.x + (innerR * cos(rad)).toFloat(), center.y + (innerR * sin(rad)).toFloat()),
                    end = Offset(center.x + (outerR * 0.94f * cos(rad)).toFloat(), center.y + (outerR * 0.94f * sin(rad)).toFloat()),
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Sweeping analog progress arc
            drawArc(
                color = NothingRedAccent.copy(alpha = 0.85f * pulse),
                startAngle = startDeg,
                sweepAngle = sweepTotal * clampedProgress,
                useCenter = false,
                topLeft = Offset(center.x - outerR * 0.72f, center.y - outerR * 0.72f),
                size = Size(outerR * 1.44f, outerR * 1.44f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )

            // Analog indicator needle
            val needleRad = (startDeg + sweepTotal * clampedProgress) * PI / 180.0
            drawLine(
                color = NothingRedAccent,
                start = Offset(center.x + (outerR * 0.50f * cos(needleRad)).toFloat(), center.y + (outerR * 0.50f * sin(needleRad)).toFloat()),
                end = Offset(center.x + (outerR * 0.90f * cos(needleRad)).toFloat(), center.y + (outerR * 0.90f * sin(needleRad)).toFloat()),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Four corner precision screw dots
            val inset = 8.dp.toPx()
            listOf(
                Offset(inset, inset),
                Offset(size.width - inset, inset),
                Offset(inset, size.height - inset),
                Offset(size.width - inset, size.height - inset),
            ).forEach { pt ->
                drawCircle(color = screwColor, radius = 3.dp.toPx(), center = pt)
            }
        }

        // Centered circular album artwork inside analog dial
        Box(
            modifier =
                Modifier
                    .fillMaxSize(0.48f)
                    .clip(CircleShape)
                    .border(2.dp, artBorderColor, CircleShape),
            contentAlignment = Alignment.Center,
            content = centerArt,
        )

        // Bottom analog readout pill
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(pillBg)
                    .border(1.dp, pillBorder, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) NothingRedAccent.copy(alpha = pulse) else inactiveMajorTick),
            )
            Text(
                text = "DIAL // ${(clampedProgress * 100).toInt().toString().padStart(2, '0')}% // ${trackTitle.uppercase().take(10)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = ndot57FontFamily()),
                color = pillText,
                maxLines = 1,
            )
        }
    }
}

/**
 * Art-style album cover with dual-layer Photoshop blend modes (Overlay + Softlight/Screen)
 * and vertical/diagonal gradient stretch streaks + 3D depth + dot-matrix mesh.
 */
@Composable
fun ArtBlendStretchArtworkFrame(
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    secondaryAccentColor: Color = accentColor,
    artworkContent: @Composable BoxScope.() -> Unit,
) {
    val sway by
        if (isPlaying) {
            rememberInfiniteTransition(label = "artBlendSway").animateFloat(
                initialValue = -1.8f,
                targetValue = 1.8f,
                animationSpec = infiniteRepeatable(tween(3600), RepeatMode.Reverse),
                label = "artBlendTiltY",
            )
        } else {
            androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        }

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier =
            modifier
                .aspectRatio(1f)
                .graphicsLayer {
                    cameraDistance = 16f * density
                    rotationY = sway
                }
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        0f to accentColor.copy(alpha = 0.58f),
                        0.45f to (if (isDark) Color(0xFF141418) else Color(0xFFD6D6DE)),
                        1f to secondaryAccentColor.copy(alpha = 0.50f),
                    ),
                )
                .nothingSolidTileReflection(shape = shape, isDark = isDark, includeDotMesh = false),
        contentAlignment = Alignment.Center,
    ) {
        // Isolated offscreen compositing group so BlendMode.Overlay / Softlight blend strictly against the artwork stack
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            // Base stretched cover layer
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.18f
                            scaleY = 1.38f
                            alpha = 0.45f
                        },
                content = artworkContent,
            )

            // Primary crisp art cover
            Box(
                modifier = Modifier.fillMaxSize(),
                content = artworkContent,
            )

            // Photoshop-style Overlay blend pass (dual cover + stretched tonal layer)
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            blendMode = BlendMode.Overlay
                            scaleX = 1.06f
                            scaleY = 1.14f
                            alpha = 0.62f
                        },
                content = artworkContent,
            )

            // Gradient stretch + Softlight Photoshop blend streaks
            Canvas(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            blendMode = BlendMode.Softlight
                        },
            ) {
                drawRect(
                    brush =
                        Brush.verticalGradient(
                            0.0f to accentColor.copy(alpha = 0.88f),
                            0.25f to Color.White.copy(alpha = 0.30f),
                            0.55f to Color.Transparent,
                            0.80f to secondaryAccentColor.copy(alpha = 0.70f),
                            1.0f to Color.Black.copy(alpha = 0.68f),
                        ),
                )
                drawRect(
                    brush =
                        Brush.horizontalGradient(
                            0.0f to Color.White.copy(alpha = 0.24f),
                            0.32f to Color.Transparent,
                            0.68f to secondaryAccentColor.copy(alpha = 0.42f),
                            1.0f to Color.Black.copy(alpha = 0.45f),
                        ),
                )
            }
        }

        // Top dot-matrix mesh layer on layer
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .dotMatrixMeshOverlay(shape = shape, isDark = isDark, spacing = 7.dp, dotRadius = 0.85.dp, tintAlpha = 0.85f),
        )
    }
}
