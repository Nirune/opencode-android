package ai.opencode.core.ui

import ai.opencode.core.R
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * The label of a Thinking row in the chosen [animation]. It moves only while [streaming]; the
 * infinite transitions exist only then, so a finished row keeps nothing running. The lightbulb,
 * brain, star and spark stay lit once reasoning ends, and pop when it ends while the row is on
 * screen. The spark also trades [title] for a changing word while it moves.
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
            ThinkingAnimation.Brain -> {
                Brain(streaming, moves)
                LabelText(title, style, shimmers = moves)
            }
            ThinkingAnimation.Star -> {
                Star(streaming, moves)
                LabelText(title, style, shimmers = moves)
            }
            ThinkingAnimation.Spark -> {
                Spark(streaming, moves)
                if (moves) SparkWords(style) else LabelText(title, style, shimmers = false)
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
    val idea = rememberFinishPop(moves)
    val cycle = if (moves) rememberCycle(RayMillis, "ThinkingRays") else null
    Canvas(Modifier.size(18.dp)) {
        scale(size.width / IconViewport, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val t = idea.value
            val lit = if (streaming) 0f else (t / 0.2f).coerceAtMost(1f)
            if (lit > 0f) {
                drawPath(body, light, alpha = lit)
                scale(popScale(t), pivot = Offset(12f, 9f)) {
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

/** A brain whose halves light in turn while it [moves], filled in once reasoning ends. */
@Composable
private fun Brain(streaming: Boolean, moves: Boolean) {
    val line = OpenCodeTheme.colors.secondaryText
    val light = OpenCodeTheme.colors.accent
    val halves = remember { BrainHalves.map { PathParser().parsePathString(it).toPath() } }
    val folds = remember { PathParser().parsePathString(BrainFolds).toPath() }
    val seam = remember { PathParser().parsePathString(BrainSeam).toPath() }
    val idea = rememberFinishPop(moves)
    val cycle = if (moves) rememberCycle(BrainMillis, "ThinkingBrain") else null
    // Offscreen, so the lit brain's folds can be cleared out of its fill.
    Canvas(Modifier.size(18.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        scale(size.width / IconViewport, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val t = idea.value
            val lit = if (streaming) 0f else (t / 0.2f).coerceAtMost(1f)
            if (lit > 0f) {
                scale(popScale(t), pivot = Offset(12f, 12f)) {
                    halves.forEach {
                        drawPath(it, light, alpha = lit)
                        drawPath(it, light, alpha = lit, style = stroke)
                    }
                    drawPath(folds, Color.Black, alpha = lit, style = stroke, blendMode = BlendMode.DstOut)
                    drawPath(seam, Color.Black, alpha = lit, style = stroke, blendMode = BlendMode.DstOut)
                }
            }
            if (cycle != null) {
                halves.forEachIndexed { index, half ->
                    val phase = (cycle.value + index * 0.5f) % 1f
                    if (phase < 0.5f) drawPath(half, light, alpha = BrainGlow * sin(phase * 2 * PI).toFloat())
                }
            }
            if (lit < 1f) {
                halves.forEach { drawPath(it, line, alpha = 1f - lit, style = stroke) }
                drawPath(folds, line, alpha = 1f - lit, style = stroke)
            }
        }
    }
}

/** A star that turns and swells while it [moves], lighting up and dimming with it, lit once reasoning ends. */
@Composable
private fun Star(streaming: Boolean, moves: Boolean) {
    val dim = OpenCodeTheme.colors.secondaryText.copy(alpha = StarDimAlpha)
    val light = OpenCodeTheme.colors.accent
    val star = remember { PathParser().parsePathString(StarShape).toPath() }
    val idea = rememberFinishPop(moves)
    val cycle = if (moves) rememberCycle(StarMillis, "ThinkingStar") else null
    Canvas(Modifier.size(18.dp)) {
        scale(size.width / IconViewport, pivot = Offset.Zero) {
            val centre = Offset(12f, 12f)
            if (cycle != null) {
                val glow = sin(cycle.value * PI).toFloat()
                rotate(180f * cycle.value, pivot = centre) {
                    scale(StarMinScale + (1f - StarMinScale) * glow, pivot = centre) {
                        drawPath(star, lerp(dim, light, glow))
                    }
                }
            } else {
                scale(if (streaming) 1f else popScale(idea.value), pivot = centre) {
                    drawPath(star, if (streaming) dim else light)
                }
            }
        }
    }
}

/** A dot that opens into a star and closes again while it [moves], left open and lit once reasoning ends. */
@Composable
private fun Spark(streaming: Boolean, moves: Boolean) {
    val dim = OpenCodeTheme.colors.secondaryText.copy(alpha = StarDimAlpha)
    val light = OpenCodeTheme.colors.accent
    val idea = rememberFinishPop(moves)
    val cycle = if (moves) rememberCycle(SparkMillis, "ThinkingSpark") else null
    Canvas(Modifier.size(18.dp)) {
        scale(size.width / IconViewport, pivot = Offset.Zero) {
            val centre = Offset(12f, 12f)
            val frame = if (cycle != null) {
                SparkSequence[(cycle.value * SparkSequence.size).toInt().coerceAtMost(SparkSequence.lastIndex)]
            } else {
                SparkFrames.lastIndex
            }
            val color = if (streaming && cycle == null) dim else light
            val shape = SparkFrames[frame]
            scale(if (streaming) 1f else popScale(idea.value), pivot = centre) {
                if (shape.rays == 0) {
                    drawCircle(color, radius = shape.length, center = centre)
                } else {
                    repeat(shape.rays) { index ->
                        rotate(360f * index / shape.rays, pivot = centre) {
                            drawLine(color, centre, Offset(12f, 12f - shape.length), strokeWidth = shape.width, cap = StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}

/** A shimmering word that changes every few seconds, in a box as wide as the longest of them. */
@Composable
private fun SparkWords(style: TextStyle) {
    val words = SparkWordIds.map { stringResource(it) }
    var index by remember { mutableIntStateOf(Random.nextInt(SparkWordIds.size)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(SparkWordMillis)
            index = (index + 1) % SparkWordIds.size
        }
    }
    Box {
        words.forEach { Text(it, Modifier.alpha(0f).clearAndSetSemantics {}, style = style, maxLines = 1) }
        LabelText(words[index], style, shimmers = true)
    }
}

/** [rays] arms of [length] and [width]; with none, a dot of radius [length]. */
private class SparkFrame(val rays: Int, val length: Float, val width: Float = 0f)

/** How far the pop at the end of reasoning has come; 1 is at rest. */
@Composable
private fun rememberFinishPop(moves: Boolean): State<Float> {
    val pop = remember { Animatable(if (moves) 0f else 1f) }
    val wasThinking = remember { booleanArrayOf(false) }
    LaunchedEffect(moves) {
        if (moves) {
            wasThinking[0] = true
            pop.snapTo(0f)
        } else if (wasThinking[0]) {
            wasThinking[0] = false
            pop.animateTo(1f, tween(IdeaMillis, easing = LinearEasing))
        }
    }
    return pop.asState()
}

/** Grows past full size and settles, over a pop from 0 to 1. */
private fun popScale(t: Float): Float = when {
    t >= 0.7f -> 1f
    t < 0.4f -> 0.6f + 0.55f * (t / 0.4f)
    else -> 1.15f - 0.15f * ((t - 0.4f) / 0.3f)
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
private const val IconViewport = 24f
private const val BulbBody = "M12 3a6 6 0 0 0-3.6 10.8c.5.4.6 1 .6 1.7v.5h6v-.5c0-.7.1-1.3.6-1.7A6 6 0 0 0 12 3Z"
private const val BulbGlass = "M9 18h6M10 21h4$BulbBody"
private val BulbRays = listOf("M12 .2v1.2", "M20 3.5l-1 1", "M23 9.5h-1.6", "M4 3.5l1 1", "M1 9.5h1.6")
/** Clockwise from the left, as shares of a cycle. */
private val BulbRayDelays = floatArrayOf(0.4f, 0.6f, 0.8f, 0.2f, 0f)

private const val BrainMillis = 1_200
private const val BrainGlow = 0.8f
/** Lucide's `brain` icon (ISC, `assets/licenses/Lucide-ISC.txt`). */
private val BrainHalves = listOf(
    "M12 5a3 3 0 1 0-5.997.125 4 4 0 0 0-2.526 5.77 4 4 0 0 0 .556 6.588A4 4 0 1 0 12 18Z",
    "M12 5a3 3 0 1 1 5.997.125 4 4 0 0 1 2.526 5.77 4 4 0 0 1-.556 6.588A4 4 0 1 1 12 18Z",
)
private const val BrainFolds = "M15 13a4.5 4.5 0 0 1-3-4 4.5 4.5 0 0 1-3 4"
private const val BrainSeam = "M12 5v13"

private const val StarMillis = 1_600
private const val StarMinScale = 0.55f
private const val StarDimAlpha = 0.45f
private const val StarShape = "M12 2Q13.5 10.5 22 12Q13.5 13.5 12 22Q10.5 13.5 2 12Q10.5 10.5 12 2Z"

private const val SparkMillis = 1_400
private const val SparkWordMillis = 2_500L
private val SparkFrames = listOf(
    SparkFrame(0, 2f),
    SparkFrame(4, 6f, 2.2f),
    SparkFrame(6, 7.5f, 1.8f),
    SparkFrame(6, 9f, 2.8f),
    SparkFrame(8, 9.5f, 2.2f),
    SparkFrame(8, 10.5f, 3f),
)
/** Out to the widest frame and back. */
private val SparkSequence = intArrayOf(0, 1, 2, 3, 4, 5, 4, 3, 2, 1)
private val SparkWordIds = listOf(
    R.string.core_thinking_word_pondering,
    R.string.core_thinking_word_cooking,
    R.string.core_thinking_word_noodling,
    R.string.core_thinking_word_brewing,
    R.string.core_thinking_word_puzzling,
)

