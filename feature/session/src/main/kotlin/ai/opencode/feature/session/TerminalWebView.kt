package ai.opencode.feature.session

import kotlin.concurrent.thread
import android.util.Base64
import ai.opencode.core.fonts.CustomFonts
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import org.json.JSONTokener

/** xterm.js, bundled under `assets/terminal`, drawing one shell. It never touches the network. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
internal class TerminalWebView(
    context: Context,
    private val io: TerminalIO,
    private val keyboard: TerminalKeyboard,
    private val onSize: (TerminalFeature.Size) -> Unit,
    private val onFontSize: (Int) -> Unit,
    private val onLongPress: () -> Unit,
) : WebView(context), TerminalScreen {
    private class Segment(val isReplay: Boolean) {
        val text = StringBuilder()
    }

    private val pending = mutableListOf<Segment>()
    private var isReady = false
    private var isScheduled = false
    private var theme: String? = null
    private var fontSize: Int? = null

    init {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.blockNetworkLoads = true
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        // The page reads long presses itself.
        setOnLongClickListener { true }
        isHapticFeedbackEnabled = false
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
                applyFontSize()
                applyFont()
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
        fun fontSize(size: Int) {
            post {
                fontSize = size
                onFontSize(size)
            }
        }

        @JavascriptInterface
        fun longPress() {
            post { onLongPress() }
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

    fun theme(json: String) {
        if (json == theme) return
        theme = json
        applyTheme()
    }

    fun textSize(size: Int) {
        if (size == fontSize) return
        fontSize = size
        applyFontSize()
    }

    private fun applyTheme() {
        theme?.let { run("setTheme($it)") }
    }

    /** The imported code font reaches the page as bytes: it reads no files of its own. */
    private fun applyFont() {
        val file = CustomFonts.appliedCodeFile ?: return
        thread {
            val data = runCatching { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }.getOrNull() ?: return@thread
            post { run("setFont('$data')") }
        }
    }

    private fun applyFontSize() {
        fontSize?.let { run("setFontSize($it)") }
    }

    override fun write(text: String, isReplay: Boolean) = enqueue(text, isReplay)

    // RIS travels in the output stream, so it can't overtake or trail the text around it.
    override fun reset() = enqueue("\u001bc", isReplay = true, replacing = true)

    private fun enqueue(text: String, isReplay: Boolean, replacing: Boolean = false) {
        val first = synchronized(pending) {
            if (replacing) pending.clear()
            val last = pending.lastOrNull()?.takeIf { it.isReplay == isReplay } ?: Segment(isReplay).also(pending::add)
            last.text.append(text)
            !isScheduled.also { isScheduled = true }
        }
        // One call for everything that arrived since the last one ran.
        if (first) post(::flush)
    }

    private fun flush() {
        val segments = synchronized(pending) {
            isScheduled = false
            pending.toList().also { pending.clear() }
        }
        for (segment in segments) run("writeOutput(${JSONObject.quote(segment.text.toString())}, ${segment.isReplay})")
    }

    override fun read(result: (String) -> Unit) {
        post {
            if (!isReady) {
                result("")
            } else {
                evaluateJavascript("screenText()") { result(JSONTokener(it).nextValue() as? String ?: "") }
            }
        }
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
