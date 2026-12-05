package ai.opencode.feature.session

import ai.opencode.core.dependencies.Clock
import ai.opencode.core.dependencies.PasteboardClient
import ai.opencode.core.dependencies.dependency
import ai.opencode.core.haptics.Haptic
import ai.opencode.core.haptics.HapticsClient
import ai.opencode.core.sharing.SharedKeys
import ai.opencode.core.sharing.shared
import ai.opencode.core.store.Effect
import ai.opencode.core.store.Reduced
import ai.opencode.core.store.Reducer
import ai.opencode.core.store.cancellable
import ai.opencode.core.store.debounce
import ai.opencode.server.OpenCodeClientError
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.terminal.TerminalClient
import ai.opencode.server.terminal.TerminalEvent
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Shells on the computer, in the session's directory, one on screen at a time. Leaving the page
 * keeps them running; opening it again joins them.
 */
class TerminalFeature : Reducer<TerminalFeature.State, TerminalFeature.Action> {
    companion object {
        /** Marks the shells this app opened. */
        const val TITLE = "Android"
        val resizeDelay = 150.milliseconds
        /** The waits before each automatic reconnect; after the last, the reader decides. */
        val retryDelays = listOf(1.seconds, 2.seconds, 4.seconds, 8.seconds, 15.seconds, 30.seconds)
        val fontSizes = 8..24
    }

    enum class Phase { Idle, Connecting, Connected, Disconnected, Ended, Failed }

    data class Size(val cols: Int, val rows: Int)

    data class State(
        val server: OpenCodeServer,
        val directory: String,
        val io: TerminalIO = TerminalIO(),
        /** The running shells, oldest first. */
        val shells: List<String> = emptyList(),
        /** The shell on screen. */
        val terminalID: String? = null,
        val phase: Phase = Phase.Idle,
        /** Automatic reconnects tried since the connection was last up. */
        val retries: Int = 0,
        val size: Size? = null,
        val fontSize: Int = 12,
        /** The screen's text while the reader selects from it. */
        val selection: String? = null,
        val isConfirmingEnd: Boolean = false,
    )

    sealed interface Action {
        data object Task : Action
        /** The app came back to the foreground. */
        data object Resumed : Action
        data class Joined(val terminalID: String, val shells: List<String>) : Action
        data object Connected : Action
        data class Closed(val shellEnded: Boolean) : Action
        data object Failed : Action
        data object RetryDue : Action
        data object RetryTapped : Action
        data object NewShellTapped : Action
        data class ShellTapped(val terminalID: String) : Action
        data class SizeChanged(val size: Size) : Action
        data class FontSizeChanged(val fontSize: Int) : Action
        data object PasteTapped : Action
        data object SelectTapped : Action
        data class SelectionRead(val text: String) : Action
        data object SelectionDismissed : Action
        data object CopyAllTapped : Action
        /** The session adds [text] to the message being written and closes the page. */
        data class AttachTapped(val text: String) : Action
        data object EndTapped : Action
        data class IsConfirmingEndChanged(val isConfirming: Boolean) : Action
        data object EndConfirmed : Action
        data class EndFinished(val terminalID: String) : Action
        /** The reader ended the last shell; the session closes the page. */
        data object Removed : Action
    }

    private enum class CancelID { Connection, Retry, Resize }

    override fun reduce(state: State, action: Action): Reduced<State, Action> = when (action) {
        Action.Task -> if (state.phase == Phase.Idle) connect(state) else Reduced(state)

        Action.Resumed ->
            if (state.phase == Phase.Disconnected || state.phase == Phase.Failed) connect(state.copy(retries = 0)) else Reduced(state)

        is Action.Joined -> Reduced(state.copy(terminalID = action.terminalID, shells = action.shells))

        Action.Connected -> Reduced(state.copy(phase = Phase.Connected, retries = 0), resize(state))

        is Action.Closed -> if (action.shellEnded) ended(state) else retryLater(state.copy(phase = Phase.Disconnected))

        Action.Failed ->
            // A reconnect that can't reach the computer keeps trying.
            if (state.retries > 0) retryLater(state.copy(phase = Phase.Disconnected)) else Reduced(state.copy(phase = Phase.Failed))

        Action.RetryDue -> if (state.phase == Phase.Disconnected) connect(state) else Reduced(state)

        Action.RetryTapped -> connect(state.copy(retries = 0))

        Action.NewShellTapped -> {
            dependency(HapticsClient).play(Haptic.tap)
            connect(state.copy(terminalID = null, retries = 0, selection = null), isNew = true)
        }

        is Action.ShellTapped ->
            if (action.terminalID == state.terminalID) {
                Reduced(state)
            } else {
                dependency(HapticsClient).play(Haptic.selection)
                connect(state.copy(terminalID = action.terminalID, retries = 0, selection = null))
            }

        is Action.SizeChanged ->
            if (action.size == state.size) Reduced(state) else state.copy(size = action.size).let { Reduced(it, resize(it)) }

        is Action.FontSizeChanged -> {
            val fontSize = action.fontSize.coerceIn(fontSizes)
            if (fontSize == state.fontSize) {
                Reduced(state)
            } else {
                shared(SharedKeys.terminalFontSize).set(fontSize)
                Reduced(state.copy(fontSize = fontSize))
            }
        }

        Action.PasteTapped -> {
            val text = dependency(PasteboardClient).string()
            if (text == null) Reduced(state) else Reduced(state, Effect.run<Action> { state.io.paste(text) })
        }

        Action.SelectTapped -> Reduced(state, Effect.run<Action> { send -> send(Action.SelectionRead(state.io.read())) })

        is Action.SelectionRead -> Reduced(state.copy(selection = action.text))

        Action.SelectionDismissed -> Reduced(state.copy(selection = null))

        Action.CopyAllTapped -> {
            val text = state.selection
            if (text == null) {
                Reduced(state)
            } else {
                dependency(HapticsClient).play(Haptic.success)
                val pasteboard = dependency(PasteboardClient)
                Reduced(state.copy(selection = null), Effect.run<Action> { pasteboard.setString(text) })
            }
        }

        is Action.AttachTapped -> Reduced(state)

        Action.EndTapped -> if (state.terminalID == null) Reduced(state) else Reduced(state.copy(isConfirmingEnd = true))

        is Action.IsConfirmingEndChanged -> Reduced(state.copy(isConfirmingEnd = action.isConfirming))

        Action.EndConfirmed -> {
            val id = state.terminalID
            if (id == null) {
                Reduced(state.copy(isConfirmingEnd = false))
            } else {
                dependency(HapticsClient).play(Haptic.confirm)
                val client = dependency(TerminalClient)
                Reduced(
                    state.copy(isConfirmingEnd = false),
                    Effect.merge(
                        Effect.cancel(CancelID.Connection),
                        Effect.cancel(CancelID.Retry),
                        Effect.run<Action> { send ->
                            try {
                                client.remove(state.server, state.directory, id)
                                send(Action.EndFinished(id))
                            } catch (error: OpenCodeClientError) {
                                send(if (error.statusCode == 404) Action.EndFinished(id) else Action.Failed)
                            }
                        },
                    ),
                )
            }
        }

        is Action.EndFinished -> {
            val next = neighbour(state.shells, action.terminalID)
            val remaining = state.shells - action.terminalID
            if (next == null) {
                Reduced(state.copy(shells = remaining, terminalID = null), Effect.send(Action.Removed))
            } else {
                connect(state.copy(shells = remaining, terminalID = next, selection = null))
            }
        }

        Action.Removed -> Reduced(state)
    }

    /** The shell that takes [id]'s place: the one after it, else the one before. */
    private fun neighbour(shells: List<String>, id: String): String? {
        val index = shells.indexOf(id)
        val remaining = shells - id
        return remaining.getOrNull(index.coerceAtLeast(0)) ?: remaining.lastOrNull()
    }

    private fun ended(state: State): Reduced<State, Action> {
        val id = state.terminalID ?: return Reduced(state.copy(phase = Phase.Ended))
        val next = neighbour(state.shells, id)
        val client = dependency(TerminalClient)
        // The server keeps an exited shell until it is removed.
        val remove = Effect.run<Action> {
            try { client.remove(state.server, state.directory, id) } catch (_: OpenCodeClientError) {}
        }
        val without = state.copy(shells = state.shells - id, terminalID = next, selection = null, isConfirmingEnd = false)
        if (next == null) return Reduced(without.copy(phase = Phase.Ended), remove)
        val joined = connect(without)
        return Reduced(joined.state, Effect.merge(remove, joined.effect))
    }

    private fun retryLater(state: State): Reduced<State, Action> {
        val delay = retryDelays.getOrNull(state.retries) ?: return Reduced(state)
        val clock = dependency(Clock)
        return Reduced(
            state.copy(retries = state.retries + 1),
            Effect.run<Action> { send ->
                clock.sleep(delay)
                send(Action.RetryDue)
            }.cancellable(CancelID.Retry, cancelInFlight = true),
        )
    }

    /** Joins [State.terminalID], else the oldest shell, else a new one; [isNew] always makes one. */
    private fun connect(state: State, isNew: Boolean = false): Reduced<State, Action> {
        val client = dependency(TerminalClient)
        val effect = Effect.run<Action> { send ->
            try {
                val running = client.list(state.server, state.directory)
                    .filter { it.title == TITLE && it.isRunning }
                    .map { it.id }
                    .sorted()
                val found = if (isNew) null else state.terminalID?.takeIf { it in running } ?: running.firstOrNull()
                val id = found ?: client.create(state.server, state.directory, TITLE).id
                send(Action.Joined(id, if (found == null) running + id else running))
                state.io.reset()
                client.connect(state.server, state.directory, id).collect { event ->
                    when (event) {
                        is TerminalEvent.Opened -> {
                            // The server replays what it kept.
                            state.io.reset()
                            state.io.send = event.send
                            send(Action.Connected)
                        }
                        // A new shell's first questions still await their answers.
                        is TerminalEvent.Output -> state.io.receive(event.text, event.isReplay && found != null)
                        is TerminalEvent.Closed -> {
                            state.io.send = null
                            send(Action.Closed(event.shellEnded))
                        }
                    }
                }
            } catch (_: OpenCodeClientError) {
                send(Action.Failed)
            } finally {
                state.io.send = null
            }
        }
        return Reduced(
            state.copy(phase = Phase.Connecting),
            Effect.merge(Effect.cancel(CancelID.Retry), effect.cancellable(CancelID.Connection, cancelInFlight = true)),
        )
    }

    private fun resize(state: State): Effect<Action> {
        val id = state.terminalID ?: return Effect.none()
        val size = state.size ?: return Effect.none()
        val client = dependency(TerminalClient)
        return Effect.run<Action> {
            try { client.resize(state.server, state.directory, id, size.cols, size.rows) } catch (_: OpenCodeClientError) {}
        }.debounce(CancelID.Resize, resizeDelay)
    }
}
