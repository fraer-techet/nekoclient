package io.nekoclient.app.ui.winter

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.nekoclient.app.model.SnowIntensity
import io.nekoclient.app.model.VpnState
import io.nekoclient.app.ui.theme.LocalVisualConfig
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class Snowflake(
    val xFraction: Float,
    val yOffset: Float,
    val radiusPx: Float,
    val speedFactor: Float,
    val swayAmp: Float,
    val swayPhase: Float,
    val alpha: Float
)

/**
 * Decoupled, touch-passthrough winter atmosphere layer.
 * Can be disabled completely or swapped out after the holiday season without altering app architecture.
 */
@Composable
fun SeasonalWinterOverlay(modifier: Modifier = Modifier) {
    val visual = LocalVisualConfig.current
    if (!visual.seasonalWinterEnabled || visual.snowIntensity == SnowIntensity.OFF) return

    val count = when (visual.snowIntensity) {
        SnowIntensity.OFF -> 0
        SnowIntensity.MINIMAL -> 18
        SnowIntensity.NORMAL -> 42
        SnowIntensity.HEAVY -> 84
    }
    if (count == 0) return

    val flakes = remember(count) {
        val rng = Random(2026)
        List(count) {
            Snowflake(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                radiusPx = 1.6f + rng.nextFloat() * 3.6f,
                speedFactor = 0.25f + rng.nextFloat() * 0.75f,
                swayAmp = 10f + rng.nextFloat() * 24f,
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.14f + rng.nextFloat() * 0.36f
            )
        }
    }

    val infinite = rememberInfiniteTransition(label = "winter_snow")
    val progress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_tick"
    )

    val flakeColor = if (visual.isDark) Color.White else Color(0xFF3F3F46)

    Canvas(modifier = modifier.fillMaxSize()) {
        // Subtle top winter frost aura
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    flakeColor.copy(alpha = if (visual.isDark) 0.07f else 0.04f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = size.height * 0.22f
            )
        )

        flakes.forEach { f ->
            val y = ((f.yOffset + progress * f.speedFactor) % 1.0f) * (size.height + 24f) - 12f
            val sway = sin((progress * 2f * PI.toFloat() * f.speedFactor) + f.swayPhase) * f.swayAmp
            val x = (f.xFraction * size.width + sway).coerceIn(-10f, size.width + 10f)
            drawCircle(
                color = flakeColor.copy(alpha = f.alpha),
                radius = f.radiusPx,
                center = Offset(x, y)
            )
        }
    }
}

/**
 * Minimalist geometric monochrome Neko Mascot.
 * Reacts subtly to VPN connection state and wears a sleek monochrome holiday cap
 * when the seasonal winter layer is enabled.
 */
@Composable
fun NekoMascot(
    vpnState: VpnState,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val visual = LocalVisualConfig.current
    val fg = if (visual.isDark) Color(0xFFFAFAFA) else Color(0xFF09090B)
    val bg = if (visual.isDark) Color(0xFF09090B) else Color(0xFFFAFAFA)

    val infinite = rememberInfiniteTransition(label = "neko_mascot")
    val pulse by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mascot_pulse"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Subtle connected aura
        if (vpnState == VpnState.CONNECTED) {
            drawCircle(
                color = fg.copy(alpha = 0.14f * pulse),
                radius = w * 0.48f,
                center = Offset(w * 0.5f, h * 0.56f)
            )
        }

        // Geometric cat head silhouette
        val head = Path().apply {
            moveTo(w * 0.22f, h * 0.28f) // Left ear tip
            lineTo(w * 0.38f, h * 0.42f)
            quadraticTo(w * 0.50f, h * 0.39f, w * 0.62f, h * 0.42f)
            lineTo(w * 0.78f, h * 0.28f) // Right ear tip
            lineTo(w * 0.82f, h * 0.58f)
            quadraticTo(w * 0.82f, h * 0.86f, w * 0.50f, h * 0.86f)
            quadraticTo(w * 0.18f, h * 0.86f, w * 0.18f, h * 0.58f)
            close()
        }
        drawPath(head, color = fg)

        // Eyes react to connection state
        when (vpnState) {
            VpnState.DISCONNECTED -> {
                // Sleeping curved lines
                drawLine(bg, Offset(w * 0.33f, h * 0.60f), Offset(w * 0.43f, h * 0.60f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
                drawLine(bg, Offset(w * 0.57f, h * 0.60f), Offset(w * 0.67f, h * 0.60f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
            }
            VpnState.ERROR -> {
                // X eyes
                val sw = w * 0.05f
                drawLine(bg, Offset(w * 0.33f, h * 0.55f), Offset(w * 0.43f, h * 0.65f), sw, StrokeCap.Round)
                drawLine(bg, Offset(w * 0.43f, h * 0.55f), Offset(w * 0.33f, h * 0.65f), sw, StrokeCap.Round)
                drawLine(bg, Offset(w * 0.57f, h * 0.55f), Offset(w * 0.67f, h * 0.65f), sw, StrokeCap.Round)
                drawLine(bg, Offset(w * 0.67f, h * 0.55f), Offset(w * 0.57f, h * 0.65f), sw, StrokeCap.Round)
            }
            else -> {
                val eyeR = w * if (vpnState == VpnState.CONNECTED) 0.068f else 0.055f
                drawCircle(bg, radius = eyeR, center = Offset(w * 0.38f, h * 0.60f))
                drawCircle(bg, radius = eyeR, center = Offset(w * 0.62f, h * 0.60f))
            }
        }

        // Minimalist monochrome winter cap perched on right ear when seasonal theme is enabled
        if (visual.seasonalWinterEnabled) {
            val hat = Path().apply {
                moveTo(w * 0.46f, h * 0.35f)
                quadraticTo(w * 0.68f, h * 0.08f, w * 0.86f, h * 0.24f)
                lineTo(w * 0.74f, h * 0.38f)
                close()
            }
            drawPath(hat, color = fg.copy(alpha = 0.88f))
            drawPath(hat, color = bg, style = Stroke(width = w * 0.03f, join = StrokeJoin.Round))
            // Brim
            drawLine(
                color = fg,
                start = Offset(w * 0.44f, h * 0.35f),
                end = Offset(w * 0.76f, h * 0.39f),
                strokeWidth = w * 0.075f,
                cap = StrokeCap.Round
            )
            // Pom-pom
            drawCircle(
                color = fg,
                radius = w * 0.065f,
                center = Offset(w * 0.88f, h * 0.24f)
            )
        }
    }
}
