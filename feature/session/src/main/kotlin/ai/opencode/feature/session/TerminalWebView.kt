package ai.opencode.feature.session

import android.annotation.SuppressLint
import android.content.Context
import android.text.InputType
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject

/** xterm.js, bundled under `assets/terminal`, drawing one shell. It never touches the network. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
internal class TerminalWebView(
    context: Context,
    private val io: TerminalIO,
    private val keyboard: TerminalKeyboard,
    private val onSize: (TerminalFeature.Size) -> Unit,
) : WebView(context), TerminalScreen {
    private val pending = StringBuilder()
    private var isReady = false
    private var isScheduled = false
    private var colors: Pair<Int, Int>? = null

    init {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.blockNetworkLoads = true
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        addJavascriptInterface(Bridge(), "AndroidTerminal")
        keyboard.toggle = ::toggleKeyboard
        loadUrl("file:///android_asset/terminal/terminal.html")
    }

    private inner class Bridge {
        @JavascriptInterface
        fun ready() {
            post {
                isReady = true
                applyTheme()
                io.attach(this@TerminalWebView)
                requestFocus()
                run("focusTerminal()")
            }
        }

        @JavascriptInterface
        fun input(data: String) {
            post { io.input(keyboard.typed(data)) }
        }

        @JavascriptInterface
        fun size(cols: Int, rows: Int) {
            if (cols > 0 && rows > 0) post { onSize(TerminalFeature.Size(cols, rows)) }
        }

        @JavascriptInterface
        fun cursorMode(application: Boolean) {
            post { keyboard.applicationCursor = application }
        }
    }

    // Keys reach the shell as typed: no suggestions, autocorrect or composing.
    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val connection = super.onCreateInputConnection(outAttrs)
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = outAttrs.imeOptions or EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        return connection
    }

    // A drag scrolls the terminal rather than opening the drawer.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        return super.onTouchEvent(event)
    }

    private fun toggleKeyboard() {
        val manager = context.getSystemService(InputMethodManager::class.java)
        if (ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) == true) {
            manager.hideSoftInputFromWindow(windowToken, 0)
        } else {
            requestFocus()
            run("focusTerminal()")
            manager.showSoftInput(this, 0)
        }
    }

    fun theme(background: Color, foreground: Color) {
        val next = background.toArgb() to foreground.toArgb()
        if (next == colors) return
        colors = next
        if (isReady) applyTheme()
    }

    private fun applyTheme() {
        val (background, foreground) = colors ?: return
        run("setColors('${css(background)}','${css(foreground)}')")
    }

    private fun css(argb: Int) = "#%06X".format(argb and 0xFFFFFF)

    override fun write(text: String) = enqueue(text)

    // RIS travels in the output stream, so it can't overtake or trail the text around it.
    override fun reset() = enqueue("\u001bc", replacing = true)

    private fun enqueue(text: String, replacing: Boolean = false) {
        val first = synchronized(pending) {
            if (replacing) pending.setLength(0)
            pending.append(text)
            !isScheduled.also { isScheduled = true }
        }
        // One call for everything that arrived since the last one ran.
        if (first) post(::flush)
    }

    private fun flush() {
        val text = synchronized(pending) {
            isScheduled = false
            pending.toString().also { pending.setLength(0) }
        }
        if (text.isNotEmpty()) run("writeOutput(${JSONObject.quote(text)})")
    }

    override fun paste(text: String) {
        post { run("pasteText(${JSONObject.quote(text)})") }
    }

    private fun run(script: String) {
        if (isReady) evaluateJavascript(script, null)
    }

    fun release() {
        io.detach(this)
        isReady = false
        keyboard.toggle = {}
        destroy()
    }
}
