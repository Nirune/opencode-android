package ai.opencode.feature.session

import ai.opencode.core.dependencies.PasteboardClient
import ai.opencode.core.dependencies.dependency
import ai.opencode.core.haptics.Haptic
import ai.opencode.core.haptics.HapticsClient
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

/**
 * A shell on the computer, in the session's directory. Leaving the page keeps it running; opening
 * the page again joins it.
 */
class TerminalFeature : Reducer<TerminalFeature.State, TerminalFeature.Action> {
    companion object {
        /** Marks the shells this app opened. */
        const val TITLE = "Android"
        val resizeDelay = 150.milliseconds
    }

    enum class Phase { Idle, Connecting, Connected, Disconnected, Ended, Failed }

    data class Size(val cols: Int, val rows: Int)

    data class State(
        val server: OpenCodeServer,
        val directory: String,
        val io: TerminalIO = TerminalIO(),
        val terminalID: String? = null,
        val phase: Phase = Phase.Idle,
        val size: Size? = null,
        val isConfirmingEnd: Boolean = false,
    )

    sealed interface Action {
        data object Task : Action
        data class Joined(val terminalID: String) : Action
        data object Connected : Action
        data class Closed(val shellEnded: Boolean) : Action
        data object Failed : Action
        data object RetryTapped : Action
        data class SizeChanged(val size: Size) : Action
        data object PasteTapped : Action
        data object EndTapped : Action
        data class IsConfirmingEndChanged(val isConfirming: Boolean) : Action
        data object EndConfirmed : Action
        /** The shell is gone because the reader ended it; the session closes the page. */
        data object Removed : Action
    }

    private enum class CancelID { Connection, Resize }

    override fun reduce(state: State, action: Action): Reduced<State, Action> = when (action) {
        Action.Task -> if (state.phase == Phase.Idle) connect(state) else Reduced(state)

        is Action.Joined -> Reduced(state.copy(terminalID = action.terminalID))

        Action.Connected -> Reduced(state.copy(phase = Phase.Connected), resize(state))

        is Action.Closed ->
            if (!action.shellEnded) {
                Reduced(state.copy(phase = Phase.Disconnected))
            } else {
                val id = state.terminalID
                val client = dependency(TerminalClient)
                Reduced(
                    state.copy(phase = Phase.Ended, terminalID = null, isConfirmingEnd = false),
                    if (id == null) Effect.none() else Effect.run<Action> {
                        // The server keeps an exited shell until it is removed.
                        try { client.remove(state.server, state.directory, id) } catch (_: OpenCodeClientError) {}
                    },
                )
            }

        Action.Failed -> Reduced(state.copy(phase = Phase.Failed))

        Action.RetryTapped -> connect(state)

        is Action.SizeChanged ->
            if (action.size == state.size) Reduced(state) else state.copy(size = action.size).let { Reduced(it, resize(it)) }

        Action.PasteTapped -> {
            val text = dependency(PasteboardClient).string()
            if (text == null) Reduced(state) else Reduced(state, Effect.run<Action> { state.io.paste(text) })
        }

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
                        Effect.run<Action> { send ->
                            try {
                                client.remove(state.server, state.directory, id)
                                send(Action.Removed)
                            } catch (error: OpenCodeClientError) {
                                send(if (error.statusCode == 404) Action.Removed else Action.Failed)
                            }
                        },
                    ),
                )
            }
        }

        Action.Removed -> Reduced(state)
    }

    private fun connect(state: State): Reduced<State, Action> {
        val client = dependency(TerminalClient)
        val effect = Effect.run<Action> { send ->
            try {
                val id = state.terminalID
                    ?: client.list(state.server, state.directory).firstOrNull { it.title == TITLE && it.isRunning }?.id
                    ?: client.create(state.server, state.directory, TITLE).id
                send(Action.Joined(id))
                client.connect(state.server, state.directory, id).collect { event ->
                    when (event) {
                        is TerminalEvent.Opened -> {
                            // The server replays what it kept.
                            state.io.reset()
                            state.io.send = event.send
                            send(Action.Connected)
                        }
                        is TerminalEvent.Output -> state.io.receive(event.text)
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
        return Reduced(state.copy(phase = Phase.Connecting), effect.cancellable(CancelID.Connection, cancelInFlight = true))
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
