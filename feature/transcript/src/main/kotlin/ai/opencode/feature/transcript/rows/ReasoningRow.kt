package ai.opencode.feature.transcript.rows

import ai.opencode.core.motion.rememberReduceMotion
import ai.opencode.core.sharing.SharedKeys
import ai.opencode.core.sharing.ThinkingAnimation
import ai.opencode.core.sharing.TranscriptVerbosity
import ai.opencode.core.sharing.shared
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.ThinkingLabel
import ai.opencode.feature.media.TranscriptMetrics
import ai.opencode.feature.transcript.InlineRowMetrics
import ai.opencode.feature.transcript.LocalTranscriptRowContext
import ai.opencode.feature.transcript.R
import ai.opencode.feature.transcript.TranscriptDisclosureState
import ai.opencode.feature.transcript.TranscriptEntry
import ai.opencode.feature.transcript.markdown.ui.DisclosedContent
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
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
    val startsOpen = disclosure.verbosity == TranscriptVerbosity.High
    val expanded = disclosure.isOpen(TranscriptDisclosureState.Kind.Reasoning, id, startsOpen)
    val toggle = { disclosure.toggle(TranscriptDisclosureState.Kind.Reasoning, id, entry.id, crossFades = true, startsOpen = startsOpen) }
    val title = stringResource(R.string.transcript_thinking)
    val expandedLabel = stringResource(R.string.transcript_expanded)
    val collapsedLabel = stringResource(R.string.transcript_collapsed)
    val showLabel = stringResource(R.string.transcript_thinking_show_click_label)
    val hideLabel = stringResource(R.string.transcript_thinking_hide_click_label)
    val preview = if (expanded) null else text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(72)
    val spoken = listOfNotNull(title, preview).joinToString(", ")
    val style = TranscriptFonts.metaFont()
    val animation by remember { shared(SharedKeys.thinkingAnimation).flow }.collectAsState()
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
            ThinkingLabel(title, item.inProgress, ThinkingAnimation.of(animation), style)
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
