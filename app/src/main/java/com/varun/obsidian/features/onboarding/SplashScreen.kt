package com.varun.obsidian.features.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.varun.obsidian.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class SparkleParticle(
    val angle: Float,
    val distance: Float,
    val radius: Float,
    val delayFraction: Float,
    val isAmber: Boolean
)

@Composable
fun SplashScreen(
    onSplashComplete: () -> Unit
) {
    var startAnimation by remember { mutableStateOf(false) }
    val flyProgress = remember { Animatable(0f) }

    val particles = remember {
        List(18) { i ->
            val seed = (i * 1.618f)
            SparkleParticle(
                angle = ((i * 23) % 360) * (PI.toFloat() / 180f),
                distance = 45f + (i % 6) * 28f,
                radius = 2.5f + (i % 4) * 1.6f,
                delayFraction = (seed % 0.45f),
                isAmber = i % 2 == 0
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "butterfly_polish")
    val wingFlap by infiniteTransition.animateFloat(
        initialValue = 0.62f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 190, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wing_flap"
    )
    val hoverBob by infiniteTransition.animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hover_bob"
    )
    val auraPulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_pulse"
    )
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_rot"
    )

    val iconScale by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0.55f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "icon_scale"
    )
    val iconAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "icon_alpha"
    )
    val textAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 550, delayMillis = 180, easing = FastOutSlowInEasing),
        label = "text_alpha"
    )
    val textOffset by animateDpAsState(
        targetValue = if (startAnimation) 0.dp else 18.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "text_offset"
    )

    LaunchedEffect(Unit) {
        startAnimation = true
        delay(1050)
        // Smooth S-curve crystal butterfly takeoff
        launch {
            flyProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 980, easing = FastOutSlowInEasing)
            )
        }
        delay(980)
        onSplashComplete()
    }

    val fly = flyProgress.value
    val easedFly = fly * fly * (3f - 2f * fly)
    val butterflyX = (easedFly * 240f) + sin(easedFly * PI.toFloat() * 2f) * 52f * easedFly
    val butterflyY = hoverBob * (1f - easedFly) - (easedFly * 580f)
    val butterflyRotZ = -22f * easedFly + sin(easedFly * PI.toFloat() * 3f) * 9f * easedFly
    val butterflyRotY = sin(easedFly * PI.toFloat() * 2f) * 18f
    val butterflyScale = (1f + 0.18f * sin(easedFly * PI.toFloat()) - 0.58f * easedFly).coerceIn(0.35f, 1.3f)
    val butterflyAlpha = (1f - easedFly * easedFly * 0.95f).coerceIn(0f, 1f)
    val overallFade = (1f - ((fly - 0.55f) / 0.45f).coerceIn(0f, 1f))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(overallFade)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF281209),
                        Color(0xFF120806),
                        Color(0xFF000000)
                    ),
                    radius = 1200f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Multi-layer glowing amber aura + rotating sparkle dust
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .alpha(iconAlpha)
        ) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val bOffX = butterflyX * density
            val bOffY = butterflyY * density
            val bCenter = Offset(cx + bOffX, cy + bOffY)

            // Outer soft amber halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFF8824).copy(alpha = 0.42f * butterflyAlpha),
                        Color(0xFFD63222).copy(alpha = 0.18f * butterflyAlpha),
                        Color.Transparent
                    ),
                    center = bCenter,
                    radius = 230f * auraPulse * density / 2f
                ),
                center = bCenter,
                radius = 230f * auraPulse * density / 2f
            )

            // Subtle crystal dust particles trailing the butterfly during takeoff
            particles.forEach { p ->
                val localT = ((fly - p.delayFraction) / (1f - p.delayFraction)).coerceIn(0f, 1f)
                val drift = localT * p.distance * density
                val rot = p.angle + (ringRotation * PI.toFloat() / 180f) * 0.25f
                val px = bCenter.x + cos(rot) * drift - bOffX * localT * 0.45f
                val py = bCenter.y + sin(rot) * drift + localT * 80f * density
                val pAlpha = if (fly <= 0.02f) {
                    (0.28f + 0.18f * sin(ringRotation * PI.toFloat() / 90f + p.angle))
                } else {
                    (1f - localT) * 0.85f
                }
                drawCircle(
                    color = if (p.isAmber) Color(0xFFFFB25E).copy(alpha = pAlpha) else Color(0xFFFF6E4A).copy(alpha = pAlpha),
                    radius = p.radius * density * (1f - localT * 0.5f),
                    center = Offset(px, py)
                )
            }
        }

        // Polished 3D fluttering crystal butterfly
        Box(
            modifier = Modifier
                .size(148.dp)
                .graphicsLayer {
                    cameraDistance = 12f * density
                    translationX = butterflyX * density
                    translationY = butterflyY * density
                    rotationZ = butterflyRotZ
                    rotationY = butterflyRotY
                    val s = iconScale * butterflyScale
                    scaleX = s * (0.76f + 0.24f * wingFlap)
                    scaleY = s
                    alpha = iconAlpha * butterflyAlpha
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.baobei_butterfly_logo),
                contentDescription = "Baobei Butterfly",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }

        // Wordmark "Baobei"
        Text(
            text = "Baobei",
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 36.sp,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.5.sp
            ),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 205.dp)
                .offset(y = textOffset)
                .alpha(textAlpha * (1f - easedFly * 0.8f))
        )

        // Tagline
        Text(
            text = "Music Without Limits",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 16.sp,
                letterSpacing = 1.6.sp
            ),
            color = Color(0xFFD6C8BE),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 258.dp)
                .offset(y = textOffset)
                .alpha(textAlpha * (1f - easedFly * 0.9f))
        )
    }
}
