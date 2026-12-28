package com.starxi.meowledger.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

object CategoryVisuals {
    private val emojiMap = mapOf(
        "餐饮" to "🍜",
        "奶茶零食" to "🧋",
        "交通" to "🚇",
        "购物" to "🛍️",
        "日用" to "🧴",
        "娱乐" to "🎮",
        "学习" to "📚",
        "医疗" to "💊",
        "住房" to "🏠",
        "通讯" to "📱",
        "宠物" to "🐾",
        "转账" to "💸",
        "其他" to "✦",
        "工资" to "💰",
        "兼职" to "✨",
        "红包" to "🧧",
        "退款" to "↩️",
        "理财" to "📈",
        "收款" to "🪙"
    )

    fun emojiFor(category: String): String = emojiMap[category] ?: "✦"
}

private data class StarSeed(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val speed: Float,
    val phase: Float,
    val gold: Boolean
)

@Composable
fun FloatingStardustLayer(
    primaryColor: Color,
    accentColor: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    val seeds = remember {
        val rng = Random(20261228)
        List(18) { idx ->
            StarSeed(
                xFrac = rng.nextFloat(),
                yFrac = rng.nextFloat(),
                radiusDp = 3.2f + rng.nextFloat() * 4.5f,
                speed = 0.015f + rng.nextFloat() * 0.025f,
                phase = rng.nextFloat() * (PI.toFloat() * 2f),
                gold = idx % 3 == 0
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "stardust_drift")
    val clock by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "stardust_clock"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        seeds.forEach { s ->
            val yNorm = (s.yFrac - clock * s.speed * 10f).mod(1f)
            val x = s.xFrac * w
            val y = yNorm * h
            val r = s.radiusDp.dp.toPx()
            val twinkle = 0.16f + 0.34f * (0.5f + 0.5f * sin(clock * 2f * PI.toFloat() * 4f + s.phase))
            val color = (if (s.gold) accentColor else primaryColor).copy(alpha = twinkle)
            drawFourPointStar(cx = x, cy = y, radius = r, color = color)
        }
    }
}

private data class ConfettiStar(
    val vx: Float,
    val vy: Float,
    val radiusDp: Float,
    val colorIndex: Int
)

@Composable
fun StarConfettiOverlay(
    triggerKey: Int,
    palette: List<Color>,
    modifier: Modifier = Modifier
) {
    if (triggerKey <= 0 || palette.isEmpty()) return

    val particles = remember(triggerKey) {
        val rng = Random(triggerKey * 997)
        List(22) { idx ->
            val angle = rng.nextFloat() * 2f * PI.toFloat()
            val speed = 160f + rng.nextFloat() * 340f
            ConfettiStar(
                vx = cos(angle) * speed,
                vy = sin(angle) * speed - 180f,
                radiusDp = 4.5f + rng.nextFloat() * 5.0f,
                colorIndex = idx % palette.size
            )
        }
    }

    var elapsedMs by remember(triggerKey) { mutableLongStateOf(0L) }
    LaunchedEffect(triggerKey) {
        val start = withFrameNanos { it }
        while (elapsedMs < 1100L) {
            val now = withFrameNanos { it }
            elapsedMs = (now - start) / 1_000_000L
        }
    }

    val progress = (elapsedMs / 1100f).coerceIn(0f, 1f)
    if (progress >= 1f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = elapsedMs / 1000f
        val originX = size.width * 0.5f
        val originY = size.height * 0.34f
        val alpha = (1f - progress).coerceIn(0f, 1f)
        particles.forEach { p ->
            val x = originX + p.vx * t
            val y = originY + p.vy * t + 460f * t * t
            drawFourPointStar(
                cx = x,
                cy = y,
                radius = p.radiusDp.dp.toPx() * (0.7f + 0.3f * alpha),
                color = palette[p.colorIndex].copy(alpha = alpha)
            )
        }
    }
}

fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFourPointStar(
    cx: Float,
    cy: Float,
    radius: Float,
    color: Color
) {
    val ir = radius * 0.24f
    val path = Path().apply {
        moveTo(cx, cy - radius)
        lineTo(cx + ir, cy - ir)
        lineTo(cx + radius, cy)
        lineTo(cx + ir, cy + ir)
        lineTo(cx, cy + radius)
        lineTo(cx - ir, cy + ir)
        lineTo(cx - radius, cy)
        lineTo(cx - ir, cy - ir)
        close()
    }
    drawPath(path, color = color)
}
