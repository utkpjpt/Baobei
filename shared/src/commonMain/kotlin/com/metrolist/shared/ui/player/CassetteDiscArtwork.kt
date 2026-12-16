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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.metrolist.shared.ui.components.NothingRedAccent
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
