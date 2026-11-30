package ai.opencode.feature.transcript.rows

import ai.opencode.core.motion.rememberReduceMotion
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.feature.media.TranscriptMetrics
import ai.opencode.feature.transcript.InlineRowMetrics
import ai.opencode.feature.transcript.LocalTranscriptRowContext
import ai.opencode.feature.transcript.R
import ai.opencode.feature.transcript.TranscriptDisclosureState
import ai.opencode.feature.transcript.TranscriptEntry
import ai.opencode.feature.transcript.markdown.ui.DisclosedContent
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A folded Thinking row, drawn like a tool call's disclosure: one muted line and its first thought
 * when closed, the whole reasoning when opened. [id] is the semantic part ID, so the fold survives
 * a refresh and a row leaving the screen.
 */
@Composable
internal fun ReasoningRow(entry: TranscriptEntry, item: OpenCodeTranscriptItem.Reasoning, id: String) {
    val text = item.text.trim()
    if (text.isEmpty()) return
    val context = LocalTranscriptRowContext.current
    val disclosure = context.disclosure
    val colors = OpenCodeTheme.colors
    val expanded = disclosure.isOpen(TranscriptDisclosureState.Kind.Reasoning, id)
    val toggle = { disclosure.toggle(TranscriptDisclosureState.Kind.Reasoning, id, entry.id, crossFades = true) }
    val title = stringResource(R.string.transcript_thinking)
    val expandedLabel = stringResource(R.string.transcript_expanded)
    val collapsedLabel = stringResource(R.string.transcript_collapsed)
    val showLabel = stringResource(R.string.transcript_thinking_show_click_label)
    val hideLabel = stringResource(R.string.transcript_thinking_hide_click_label)
    val preview = if (expanded) null else text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(72)
    val spoken = listOfNotNull(title, preview).joinToString(", ")
    val style = TranscriptFonts.metaFont()
    val reducedMotion = rememberReduceMotion()
    val rotation by animateFloatAsState(
        if (!reducedMotion && expanded) 90f else 0f,
        if (reducedMotion) snap() else DisclosureMotion.animation(expanded),
        label = "ThinkingChevron",
    )
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .rowHitTarget(
                    top = 0.dp,
                    bottom = 0.dp,
                    target = Modifier
                        .rowClickable(
                            role = Role.Button,
                            onClickLabel = if (expanded) hideLabel else showLabel,
                            onClick = toggle,
                        )
                        .clearAndSetSemantics {
                            contentDescription = spoken
                            stateDescription = if (expanded) expandedLabel else collapsedLabel
                            role = Role.Button
                            onClick(if (expanded) hideLabel else showLabel) { toggle(); true }
                        },
                )
                .padding(vertical = InlineRowMetrics.rowPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThinkingLabel(title, item.inProgress, reducedMotion, style)
            if (preview != null) {
                Text(
                    "· $preview",
                    Modifier.weight(1f, fill = false),
                    style = style,
                    color = colors.tertiaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OpenCodeIcon(
                if (reducedMotion && expanded) "chevron.down" else "chevron.right",
                contentDescription = null,
                Modifier.graphicsLayer { rotationZ = rotation },
                size = 16.dp,
                tint = colors.tertiaryText,
            )
        }
        DisclosedContent(expanded) {
            Text(
                text,
                Modifier.fillMaxWidth().padding(bottom = TranscriptMetrics.compact),
                style = TranscriptFonts.toolFont,
                color = colors.secondaryText,
            )
        }
    }
}

/**
 * The Thinking label: a strong horizontal shimmer and three pulsing dots while the reasoning
 * streams, a static muted label once it ends. The infinite transition exists only while this
 * branch is composed, so a finished row keeps nothing running.
 */
@Composable
private fun ThinkingLabel(title: String, streaming: Boolean, reducedMotion: Boolean, style: TextStyle) {
    val colors = OpenCodeTheme.colors
    if (!streaming || reducedMotion) {
        Text(title, style = style, color = colors.secondaryText.copy(alpha = ThinkingStaticAlpha), maxLines = 1)
        return
    }
    val base = colors.secondaryText.copy(alpha = ThinkingActiveBaseAlpha)
    val highlight = colors.text
    val transition = rememberInfiniteTransition(label = "ThinkingMotion")
    val shimmer by transition.animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(ThinkingShimmerMillis, easing = LinearEasing), RepeatMode.Restart),
        label = "ThinkingShimmer",
    )
    val dot0 by transition.animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(ThinkingDotMillis, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ThinkingDot0",
    )
    val dot1 by transition.animateFloat(
        0f,
        1f,
        infiniteRepeatable(
            tween(ThinkingDotMillis, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
            initialStartOffset = StartOffset(ThinkingDotStepMillis),
        ),
        label = "ThinkingDot1",
    )
    val dot2 by transition.animateFloat(
        0f,
        1f,
        infiniteRepeatable(
            tween(ThinkingDotMillis, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
            initialStartOffset = StartOffset(ThinkingDotStepMillis * 2),
        ),
        label = "ThinkingDot2",
    )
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
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            Modifier.onSizeChanged { width = it.width },
            style = style.copy(brush = brush),
            maxLines = 1,
        )
        ThinkingDots(dot0, dot1, dot2, colors.text)
    }
}

/** Three dots pulsing in sequence beside the live label. */
@Composable
private fun ThinkingDots(first: Float, second: Float, third: Float, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        ThinkingDot(first, color)
        ThinkingDot(second, color)
        ThinkingDot(third, color)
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
    ) {}
}

/** Animation values, kept together so they're easy to tune. */
private const val ThinkingShimmerMillis = 1_000
private const val ThinkingBandFraction = 0.4f
private const val ThinkingStaticAlpha = 0.7f
private const val ThinkingActiveBaseAlpha = 0.9f
private const val ThinkingDotMillis = 450
private const val ThinkingDotStepMillis = 150
private const val ThinkingDotMinAlpha = 0.35f
private const val ThinkingDotMinScale = 0.7f
