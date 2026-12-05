package ai.opencode.feature.session

import ai.opencode.core.ui.OpenCodeColors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb

/** The app theme as an xterm.js theme, in JSON. */
internal fun terminalTheme(colors: OpenCodeColors): String {
    val canvas = colors.canvas
    val text = colors.text
    fun bright(color: Color) = lerp(color, text, 0.3f)
    val black = if (colors.isDark) lerp(canvas, text, 0.2f) else text
    val white = if (colors.isDark) lerp(canvas, text, 0.82f) else lerp(canvas, text, 0.6f)
    val hues = listOf(
        "red" to colors.danger,
        "green" to colors.diffAddedText,
        "yellow" to colors.warning,
        "blue" to colors.accent,
        "magenta" to colors.syntaxKeyword,
        "cyan" to colors.syntaxType,
    )
    val entries = buildList {
        add("background" to canvas)
        add("foreground" to text)
        add("cursor" to text)
        add("cursorAccent" to canvas)
        add("black" to black)
        add("white" to white)
        add("brightBlack" to colors.secondaryText)
        add("brightWhite" to if (colors.isDark) text else white)
        for ((name, color) in hues) {
            add(name to color)
            add("bright" + name.replaceFirstChar { it.uppercase() } to bright(color))
        }
    }
    val selection = "\"selectionBackground\":\"${css(text)}40\""
    return entries.joinToString(",", "{", ",$selection}") { (name, color) -> "\"$name\":\"${css(color)}\"" }
}

private fun css(color: Color) = "#%06X".format(color.toArgb() and 0xFFFFFF)
