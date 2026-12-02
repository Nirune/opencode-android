package ai.opencode.core.ui

import ai.opencode.core.motion.rememberReduceMotion
import ai.opencode.core.sharing.ThinkingAnimation
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

/**
 * The label of a Thinking row in the chosen [animation]. It moves only while [streaming]; the
 * infinite transitions exist only then, so a finished row keeps nothing running. The lightbulb
 * stays lit once reasoning ends, and lights up with a pop when it ends while the row is on screen.
 */
@Composable
fun ThinkingLabel(title: String, streaming: Boolean, animation: ThinkingAnimation, style: TextStyle) {
    val moves = streaming && !rememberReduceMotion()
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        when (animation) {
            ThinkingAnimation.Shimmer -> {
                LabelText(title, style, shimmers = moves)
                if (moves) ThinkingDots()
            }
            ThinkingAnimation.Pixel -> {
                if (moves) PixelGrid()
                LabelText(title, style, shimmers = false, live = moves)
            }
            ThinkingAnimation.Lightbulb -> {
                Lightbulb(streaming, moves)
                LabelText(title, style, shimmers = moves)
            }
        }
    }
}

@Composable
private fun LabelText(title: String, style: TextStyle, shimmers: Boolean, live: Boolean = false) {
    val colors = OpenCodeTheme.colors
    if (!shimmers) {
        val alpha = if (live) ThinkingActiveBaseAlpha else ThinkingStaticAlpha
        Text(title, style = style, color = colors.secondaryText.copy(alpha = alpha), maxLines = 1)
        return
    }
    val base = colors.secondaryText.copy(alpha = ThinkingActiveBaseAlpha)
    val highlight = colors.text
    val shimmer by rememberCycle(ThinkingShimmerMillis, "ThinkingShimmer")
    var width by remember { mutableIntStateOf(0) }
    val brush = remember(shimmer, width, base, highlight) {
        if (width <= 0) {
            SolidColor(base)
        } else {
            val band = width * ThinkingBandFraction
            val half = band / 2f
            val center = -half + (width + band) * shimmer
            Brush.linearGradient(
                colors = listOf(base, highlight, base),
                start = Offset(center - half, 0f),
                end = Offset(center + half, 0f),
            )
        }
    }
    Text(title, Modifier.onSizeChanged { width = it.width }, style = style.copy(brush = brush), maxLines = 1)
}

/** Runs from 0 to 1 every [millis], for as long as it is composed. */
@Composable
private fun rememberCycle(millis: Int, label: String): State<Float> =
    rememberInfiniteTransition(label = label).animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart),
        label = label,
    )

/** Three dots pulsing in sequence beside the shimmering label. */
@Composable
private fun ThinkingDots() {
    val transition = rememberInfiniteTransition(label = "ThinkingDots")
    val color = OpenCodeTheme.colors.text
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { index ->
            val progress by transition.animateFloat(
                0f,
                1f,
                infiniteRepeatable(
                    tween(ThinkingDotMillis, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse,
                    initialStartOffset = StartOffset(ThinkingDotStepMillis * index),
                ),
                label = "ThinkingDot",
            )
            ThinkingDot(progress, color)
        }
    }
}

@Composable
private fun ThinkingDot(progress: Float, color: Color) {
    val alpha = ThinkingDotMinAlpha + (1f - ThinkingDotMinAlpha) * progress
    val scale = ThinkingDotMinScale + (1f - ThinkingDotMinScale) * progress
    Box(
        Modifier
            .size(3.dp)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
            .background(color, CircleShape),
    )
}

/** A 3 by 3 grid lit one cell at a time around its ring, the centre with the first. */
@Composable
private fun PixelGrid() {
    val color = OpenCodeTheme.colors.text
    val cycle = rememberCycle(PixelMillis, "ThinkingPixel")
    Canvas(Modifier.size(13.dp)) {
        val gap = 1.5.dp.toPx()
        val cell = (size.width - gap * 2) / 3
        PixelOrder.forEachIndexed { index, step ->
            val phase = (cycle.value - step / 8f + 1f) % 1f
            drawRect(
                color,
                topLeft = Offset((index % 3) * (cell + gap), (index / 3) * (cell + gap)),
                size = Size(cell, cell),
                alpha = pulse(phase, peak = 0.4f, floor = 0.15f),
            )
        }
    }
}

/**
 * A lightbulb: unlit while [streaming], its rays coming and going in turn while it [moves], and
 * lit once reasoning ends. When it ends here the light pops on.
 */
@Composable
private fun Lightbulb(streaming: Boolean, moves: Boolean) {
    val line = OpenCodeTheme.colors.secondaryText
    val light = OpenCodeTheme.colors.accent
    val glass = remember { PathParser().parsePathString(BulbGlass).toPath() }
    val body = remember { PathParser().parsePathString(BulbBody).toPath() }
    val rays = remember { BulbRays.map { PathParser().parsePathString(it).toPath() } }
    // How far the pop has come; 1 is at rest.
    val idea = remember { Animatable(if (moves) 0f else 1f) }
    val wasThinking = remember { booleanArrayOf(false) }
    LaunchedEffect(moves) {
        if (moves) {
            wasThinking[0] = true
            idea.snapTo(0f)
        } else if (wasThinking[0]) {
            wasThinking[0] = false
            idea.animateTo(1f, tween(IdeaMillis, easing = LinearEasing))
        }
    }
    val cycle = if (moves) rememberCycle(RayMillis, "ThinkingRays") else null
    Canvas(Modifier.size(18.dp)) {
        scale(size.width / BulbViewport, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val t = idea.value
            val lit = if (streaming) 0f else (t / 0.2f).coerceAtMost(1f)
            if (lit > 0f) {
                drawPath(body, light, alpha = lit)
                val grow = when {
                    t >= 0.7f -> 1f
                    t < 0.4f -> 0.6f + 0.55f * (t / 0.4f)
                    else -> 1.15f - 0.15f * ((t - 0.4f) / 0.3f)
                }
                scale(grow, pivot = Offset(12f, 9f)) {
                    rays.forEach { drawPath(it, light, alpha = lit, style = stroke) }
                }
            }
            if (cycle != null) {
                rays.forEachIndexed { index, ray ->
                    val phase = (cycle.value - BulbRayDelays[index] + 1f) % 1f
                    drawPath(ray, light, alpha = pulse(phase, peak = 0.3f, floor = 0.1f), style = stroke)
                }
            }
            drawPath(glass, line, style = stroke)
        }
    }
}

/** Rises from [floor] to 1 by [peak] of a cycle, then falls back over the rest. */
private fun pulse(phase: Float, peak: Float, floor: Float): Float {
    val level = if (phase < peak) phase / peak else 1f - (phase - peak) / (1f - peak)
    return (floor + (1f - floor) * level).coerceIn(0f, 1f)
}

private const val ThinkingShimmerMillis = 1_000
private const val ThinkingBandFraction = 0.4f
private const val ThinkingStaticAlpha = 0.7f
private const val ThinkingActiveBaseAlpha = 0.9f
private const val ThinkingDotMillis = 450
private const val ThinkingDotStepMillis = 150
private const val ThinkingDotMinAlpha = 0.35f
private const val ThinkingDotMinScale = 0.7f

private const val PixelMillis = 1_200
/** Each cell's step around the ring, row by row. */
private val PixelOrder = intArrayOf(0, 1, 2, 7, 0, 3, 6, 5, 4)

private const val RayMillis = 1_000
private const val IdeaMillis = 600
private const val BulbViewport = 24f
private const val BulbBody = "M12 3a6 6 0 0 0-3.6 10.8c.5.4.6 1 .6 1.7v.5h6v-.5c0-.7.1-1.3.6-1.7A6 6 0 0 0 12 3Z"
private const val BulbGlass = "M9 18h6M10 21h4$BulbBody"
private val BulbRays = listOf("M12 .2v1.2", "M20 3.5l-1 1", "M23 9.5h-1.6", "M4 3.5l1 1", "M1 9.5h1.6")
/** Clockwise from the left, as shares of a cycle. */
private val BulbRayDelays = floatArrayOf(0.4f, 0.6f, 0.8f, 0.2f, 0f)
