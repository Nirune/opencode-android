package ai.opencode.feature.session

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Where the shell's output is drawn. */
interface TerminalScreen {
    /** [isReplay] output is drawn without answering the questions it once asked the terminal. */
    fun write(text: String, isReplay: Boolean)
    fun reset()
    fun paste(text: String)
    /** Everything on screen and scrolled back, as plain text. */
    fun read(result: (String) -> Unit)
}

/**
 * The bytes between the socket and the screen, kept off the reducer. Holds the newest output so
 * a screen that arrives late, or is recreated, draws it again.
 */
class TerminalIO {
    private val history = StringBuilder()
    /** How much of [history] a screen has drawn, or the server marked as replay. */
    private var answered = 0
    private var screen: TerminalScreen? = null

    /** Types into the shell while the socket is up. */
    @Volatile
    var send: ((String) -> Boolean)? = null

    @Synchronized
    fun receive(text: String, isReplay: Boolean = false) {
        history.append(text)
        if (screen != null || isReplay) answered = history.length
        if (history.length > RETAINED + RETAINED / 4) {
            val dropped = history.length - RETAINED
            history.delete(0, dropped)
            answered = (answered - dropped).coerceAtLeast(0)
        }
        screen?.write(text, isReplay)
    }

    @Synchronized
    fun reset() {
        history.clear()
        answered = 0
        screen?.reset()
    }

    @Synchronized
    fun attach(screen: TerminalScreen) {
        this.screen = screen
        screen.reset()
        if (answered > 0) screen.write(history.substring(0, answered), isReplay = true)
        // Output that arrived before any screen still awaits its answers.
        if (answered < history.length) screen.write(history.substring(answered), isReplay = false)
        answered = history.length
    }

    @Synchronized
    fun detach(screen: TerminalScreen) {
        if (this.screen === screen) this.screen = null
    }

    @Synchronized
    fun paste(text: String) {
        screen?.paste(text)
    }

    suspend fun read(): String {
        val screen = synchronized(this) { screen } ?: return ""
        return suspendCancellableCoroutine { continuation -> screen.read { continuation.resume(it) } }
    }

    fun input(text: String) {
        send?.invoke(text)
    }

    companion object {
        const val RETAINED = 512 * 1024
    }
}
