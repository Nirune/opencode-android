package ai.opencode.feature.transcript.list

import ai.opencode.core.sharing.SharedKeys
import ai.opencode.core.sharing.ThinkingAnimation
import ai.opencode.core.sharing.TranscriptVerbosity
import ai.opencode.core.sharing.shared
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.ThinkingLabel
import ai.opencode.feature.media.TranscriptMetrics
import ai.opencode.feature.transcript.R
import ai.opencode.feature.transcript.TranscriptDisclosureState
import ai.opencode.feature.transcript.TranscriptEntry
import ai.opencode.feature.transcript.rows.TranscriptFonts
import ai.opencode.feature.transcript.rows.rowClickable
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val headerHeight = 44.dp

private data class PinnedThought(val rowID: String, val entry: TranscriptEntry, val item: OpenCodeTranscriptItem.Reasoning)

/** How far the row's top has scrolled past the top of what the list shows, in pixels. */
private fun LazyListState.pastTop(offset: Int, size: Int): Int =
    offset + size - (layoutInfo.viewportSize.height - layoutInfo.beforeContentPadding - layoutInfo.afterContentPadding)

/**
 * An open thought's header, held under the top edge while its text runs past it, so it closes
 * from anywhere inside. Closing lands the reader on the folded row.
 */
@Composable
internal fun PinnedThinkingHeader(
    listState: LazyListState,
    snapshot: TranscriptListSnapshot,
    disclosure: TranscriptDisclosureState,
    top: Dp,
    gutter: Dp,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(snapshot)
    val height = with(LocalDensity.current) { headerHeight.roundToPx() }
    val pinned by remember(listState, disclosure, height) {
        derivedStateOf {
            val startsOpen = disclosure.verbosity == TranscriptVerbosity.High
            listState.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { row ->
                val past = listState.pastTop(row.offset, row.size)
                // Only while enough of the row is left under the header.
                if (past <= 0 || row.size - past <= height) return@firstNotNullOfOrNull null
                val rowID = (row.key as? String)?.removePrefix("m:") ?: return@firstNotNullOfOrNull null
                val entry = (current.rows[rowID] as? MessageRow.Entry)?.entry as? TranscriptEntry.Single ?: return@firstNotNullOfOrNull null
                val item = entry.item as? OpenCodeTranscriptItem.Reasoning ?: return@firstNotNullOfOrNull null
                if (!disclosure.isOpen(TranscriptDisclosureState.Kind.Reasoning, rowID, startsOpen)) null else PinnedThought(rowID, entry, item)
            }
        }
    }
    val thought = pinned ?: return
    val colors = OpenCodeTheme.colors
    val title = stringResource(if (thought.item.inProgress) R.string.transcript_thinking else R.string.transcript_thought)
    val hideLabel = stringResource(R.string.transcript_thinking_hide_click_label)
    val animation by remember { shared(SharedKeys.thinkingAnimation).flow }.collectAsState()
    val close = {
        val key = TranscriptItemID.Message(thought.rowID).key
        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.let { row ->
            // The row's own top comes to the edge first, so the fold closes under the reader.
            listState.dispatchRawDelta(listState.pastTop(row.offset, row.size).toFloat())
        }
        disclosure.toggle(
            TranscriptDisclosureState.Kind.Reasoning, thought.rowID, thought.entry.id,
            crossFades = true, startsOpen = disclosure.verbosity == TranscriptVerbosity.High,
        )
    }
    Box(
        modifier
            .padding(top = top)
            .fillMaxWidth()
            .background(colors.canvas)
            // A drag that starts on the header still scrolls the list.
            .scrollable(listState, Orientation.Vertical)
            .testTag("pinned-thinking"),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .wrapContentWidth()
                .widthIn(max = TranscriptMetrics.readableColumnWidth)
                .fillMaxWidth()
                .height(headerHeight)
                .rowClickable(role = Role.Button, onClickLabel = hideLabel, onClick = close)
                .clearAndSetSemantics {
                    contentDescription = title
                    role = Role.Button
                    onClick(hideLabel) { close(); true }
                }
                .padding(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThinkingLabel(title, thought.item.inProgress, ThinkingAnimation.of(animation), TranscriptFonts.metaFont())
            OpenCodeIcon("chevron.down", contentDescription = null, size = 16.dp, tint = colors.tertiaryText)
        }
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = colors.rowDivider)
    }
}
