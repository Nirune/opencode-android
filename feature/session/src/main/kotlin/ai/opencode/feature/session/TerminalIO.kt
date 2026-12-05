package ai.opencode.feature.session

/** Where the shell's output is drawn. */
interface TerminalScreen {
    fun write(text: String)
    fun reset()
    fun paste(text: String)
}

/**
 * The bytes between the socket and the screen, kept off the reducer. Holds the newest output so
 * a screen that arrives late, or is recreated, draws it again.
 */
class TerminalIO {
    private val history = StringBuilder()
    private var screen: TerminalScreen? = null

    /** Types into the shell while the socket is up. */
    @Volatile
    var send: ((String) -> Boolean)? = null

    @Synchronized
    fun receive(text: String) {
        history.append(text)
        if (history.length > RETAINED + RETAINED / 4) history.delete(0, history.length - RETAINED)
        screen?.write(text)
    }

    @Synchronized
    fun reset() {
        history.clear()
        screen?.reset()
    }

    @Synchronized
    fun attach(screen: TerminalScreen) {
        this.screen = screen
        screen.reset()
        if (history.isNotEmpty()) screen.write(history.toString())
    }

    @Synchronized
    fun detach(screen: TerminalScreen) {
        if (this.screen === screen) this.screen = null
    }

    @Synchronized
    fun paste(text: String) {
        screen?.paste(text)
    }

    fun input(text: String) {
        send?.invoke(text)
    }

    companion object {
        const val RETAINED = 512 * 1024
    }
}
