package ai.opencode.feature.session

import ai.opencode.core.dependencies.dependency
import ai.opencode.core.haptics.Haptic
import ai.opencode.core.haptics.HapticsClient
import ai.opencode.core.motion.Motion
import ai.opencode.core.motion.PageTransitions
import ai.opencode.core.motion.rememberReduceMotion
import ai.opencode.core.store.PresentationAction
import ai.opencode.core.store.StoreOf
import ai.opencode.core.store.observe
import ai.opencode.core.ui.OpenCodeAlertDialog
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeIconButton
import ai.opencode.core.ui.OpenCodeIconButtonStyle
import ai.opencode.core.ui.OpenCodeIconSize
import ai.opencode.core.ui.OpenCodeSecondaryButton
import ai.opencode.core.ui.OpenCodeShape
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.OpenCodeTopBar
import ai.opencode.core.ui.OpenCodeTopBarBackButton
import ai.opencode.core.ui.SFSymbol
import ai.opencode.core.ui.openCodeHairline
import ai.opencode.feature.session.SessionFeature.Action
import ai.opencode.feature.session.SessionFeature.State
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ai.opencode.core.R as CoreR

/** The terminal pushed over the session. System Back leaves it with the shell still running. */
@Composable
internal fun SessionTerminalPage(store: StoreOf<State, Action>, modifier: Modifier = Modifier) {
    val terminal by store.observe { it.terminal }
    val isOpen = terminal != null
    val host = LocalSessionComposerHost.current
    LaunchedEffect(isOpen) { if (isOpen) host?.dismissComposerKeyboard() }
    val dismiss = { store.send(Action.Terminal(PresentationAction.Dismiss)) }
    BackHandler(enabled = isOpen) { dismiss() }
    // The closing page keeps drawing what it last showed.
    val last = remember { arrayOfNulls<TerminalFeature.State>(1) }
    terminal?.let { last[0] = it }
    val reducedMotion = rememberReduceMotion()
    val slide = tween<IntOffset>(Motion.millis(PageTransitions.DURATION_SECONDS), easing = FastOutSlowInEasing)
    val fade = tween<Float>(Motion.millis(PageTransitions.REDUCED_FADE_SECONDS))
    AnimatedVisibility(
        visible = isOpen,
        modifier = modifier,
        enter = if (reducedMotion) fadeIn(fade) else slideInHorizontally(slide) { it },
        exit = if (reducedMotion) {
            fadeOut(fade)
        } else {
            slideOutHorizontally(slide) { it } + fadeOut(tween(Motion.millis(PageTransitions.FADE_OUT_SECONDS), easing = FastOutLinearInEasing))
        },
    ) {
        last[0]?.let { state ->
            TerminalContent(state, send = { store.send(Action.Terminal(PresentationAction.Presented(it))) }, close = dismiss)
        }
    }
}

@Composable
private fun TerminalContent(state: TerminalFeature.State, send: (TerminalFeature.Action) -> Unit, close: () -> Unit) {
    val colors = OpenCodeTheme.colors
    val title = stringResource(R.string.session_terminal_title)
    val keyboard = remember(state.io) { TerminalKeyboard() }
    LaunchedEffect(state.io) { send(TerminalFeature.Action.Task) }
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.canvas)
            // Nothing under the page takes a touch.
            .clickable(interactionSource = null, indication = null) {}
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom))
            .semantics { paneTitle = title }
            .testTag("session-terminal"),
    ) {
        OpenCodeTopBar(
            title = {
                Column {
                    Text(title, style = OpenCodeTextStyles.headline)
                    Text(
                        state.directory.trimEnd('/').substringAfterLast('/'),
                        style = OpenCodeTextStyles.footnote,
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            navigation = { OpenCodeTopBarBackButton(onClick = close) },
            actions = {
                OpenCodeIconButton(
                    SFSymbol.Trash,
                    contentDescription = stringResource(R.string.session_terminal_end_shell),
                    onClick = { send(TerminalFeature.Action.EndTapped) },
                    style = OpenCodeIconButtonStyle.Standard,
                    enabled = state.terminalID != null,
                )
            },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val background = colors.canvas
            val foreground = colors.text
            AndroidView(
                factory = { context -> TerminalWebView(context, state.io, keyboard) { send(TerminalFeature.Action.SizeChanged(it)) } },
                update = { it.theme(background, foreground) },
                onRelease = { it.release() },
                modifier = Modifier.fillMaxSize(),
            )
            TerminalStatus(state.phase, { send(TerminalFeature.Action.RetryTapped) }, Modifier.align(Alignment.TopCenter))
        }
        TerminalKeyBar(keyboard, state.io, paste = { send(TerminalFeature.Action.PasteTapped) })
    }
    if (state.isConfirmingEnd) {
        OpenCodeAlertDialog(
            onDismissRequest = { send(TerminalFeature.Action.IsConfirmingEndChanged(false)) },
            confirmButton = {
                TextButton(onClick = { send(TerminalFeature.Action.EndConfirmed) }, shape = OpenCodeShape.control) {
                    Text(stringResource(R.string.session_terminal_end_shell), color = colors.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = { send(TerminalFeature.Action.IsConfirmingEndChanged(false)) }, shape = OpenCodeShape.control) {
                    Text(stringResource(CoreR.string.common_cancel))
                }
            },
            title = { Text(stringResource(R.string.session_terminal_end_title)) },
            text = { Text(stringResource(R.string.session_terminal_end_message)) },
        )
    }
}

/** What stands between the reader and the shell, if anything. */
@Composable
private fun TerminalStatus(phase: TerminalFeature.Phase, retry: () -> Unit, modifier: Modifier = Modifier) {
    val (message, action) = when (phase) {
        TerminalFeature.Phase.Connected -> return
        TerminalFeature.Phase.Idle, TerminalFeature.Phase.Connecting -> R.string.session_terminal_connecting to null
        TerminalFeature.Phase.Disconnected -> R.string.session_terminal_disconnected to R.string.session_terminal_reconnect
        TerminalFeature.Phase.Ended -> R.string.session_terminal_ended to R.string.session_terminal_new_shell
        TerminalFeature.Phase.Failed -> R.string.session_terminal_failed to CoreR.string.common_try_again
    }
    val colors = OpenCodeTheme.colors
    Column(
        modifier
            .padding(16.dp)
            .clip(OpenCodeShape.control)
            .background(colors.canvas)
            .openCodeHairline(OpenCodeShape.control)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(message), style = OpenCodeTextStyles.footnote, color = colors.secondaryText)
        if (action != null) OpenCodeSecondaryButton(onClick = retry) { Text(stringResource(action)) }
    }
}

@Composable
private fun TerminalKeyBar(keyboard: TerminalKeyboard, io: TerminalIO, paste: () -> Unit) {
    val haptics = remember { dependency(HapticsClient) }
    fun key(key: TerminalKey) {
        haptics.play(Haptic.tap)
        io.input(TerminalInput.key(key, keyboard.modifiers, keyboard.applicationCursor))
        keyboard.modifiers = keyboard.modifiers.used()
    }
    fun type(text: String) {
        haptics.play(Haptic.tap)
        io.input(keyboard.typed(text))
    }
    fun toggle(change: (TerminalModifiers) -> TerminalModifiers) {
        haptics.play(Haptic.selection)
        keyboard.modifiers = change(keyboard.modifiers)
    }
    val modifiers = keyboard.modifiers
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TerminalKeyCap("Esc") { key(TerminalKey.Escape) }
        TerminalKeyCap("Ctrl", modifier = modifiers.ctrl) { toggle { it.copy(ctrl = it.ctrl.tapped()) } }
        TerminalKeyCap("Alt", modifier = modifiers.alt) { toggle { it.copy(alt = it.alt.tapped()) } }
        TerminalKeyCap("Shift", modifier = modifiers.shift) { toggle { it.copy(shift = it.shift.tapped()) } }
        TerminalKeyCap("Tab") { key(TerminalKey.Tab) }
        TerminalKeyCap("←", stringResource(R.string.session_terminal_key_left)) { key(TerminalKey.Left) }
        TerminalKeyCap("↓", stringResource(R.string.session_terminal_key_down)) { key(TerminalKey.Down) }
        TerminalKeyCap("↑", stringResource(R.string.session_terminal_key_up)) { key(TerminalKey.Up) }
        TerminalKeyCap("→", stringResource(R.string.session_terminal_key_right)) { key(TerminalKey.Right) }
        for (symbol in listOf("/", "-", "|", "~")) TerminalKeyCap(symbol) { type(symbol) }
        TerminalKeyCap(null, stringResource(R.string.session_terminal_paste), symbol = SFSymbol.SquareOnSquare) {
            haptics.play(Haptic.tap)
            paste()
        }
        TerminalKeyCap(null, stringResource(R.string.session_terminal_keyboard), symbol = SFSymbol.Keyboard) {
            haptics.play(Haptic.tap)
            keyboard.toggle()
        }
    }
}

@Composable
private fun TerminalKeyCap(
    label: String?,
    description: String? = null,
    modifier: TerminalModifier? = null,
    symbol: SFSymbol? = null,
    onClick: () -> Unit,
) {
    val colors = OpenCodeTheme.colors
    val on = modifier?.isOn == true
    val state = when (modifier) {
        null -> null
        TerminalModifier.Off -> stringResource(R.string.session_terminal_modifier_off)
        TerminalModifier.Once -> stringResource(R.string.session_terminal_modifier_once)
        TerminalModifier.Locked -> stringResource(R.string.session_terminal_modifier_locked)
    }
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(OpenCodeShape.control)
            .background(if (on) colors.text else colors.canvas)
            .openCodeHairline(OpenCodeShape.control)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                if (description != null) contentDescription = description
                if (state != null) stateDescription = state
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (on) colors.canvas else colors.text
        if (symbol != null) {
            OpenCodeIcon(symbol, contentDescription = null, size = OpenCodeIconSize.small, tint = tint)
        } else if (label != null) {
            Text(
                // The dot marks a locked modifier.
                if (modifier == TerminalModifier.Locked) "$label •" else label,
                style = OpenCodeTextStyles.subheadline,
                color = tint,
            )
        }
    }
}

/** The key bar's modifiers, shared with what the system keyboard types. */
internal class TerminalKeyboard {
    var modifiers by mutableStateOf(TerminalModifiers())
    var applicationCursor = false
    var toggle: () -> Unit = {}

    fun typed(text: String): String {
        val sent = TerminalInput.typed(text, modifiers)
        if (text.length == 1) modifiers = modifiers.used()
        return sent
    }
}
