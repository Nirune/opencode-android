package ai.opencode.feature.session

/** A sticky modifier on the key bar: one tap holds it for the next key, a second locks it. */
enum class TerminalModifier {
    Off, Once, Locked;

    val isOn: Boolean get() = this != Off
    fun tapped(): TerminalModifier = entries[(ordinal + 1) % entries.size]
    fun used(): TerminalModifier = if (this == Once) Off else this
}

data class TerminalModifiers(
    val ctrl: TerminalModifier = TerminalModifier.Off,
    val alt: TerminalModifier = TerminalModifier.Off,
    val shift: TerminalModifier = TerminalModifier.Off,
) {
    val any: Boolean get() = ctrl.isOn || alt.isOn || shift.isOn
    fun used(): TerminalModifiers = TerminalModifiers(ctrl.used(), alt.used(), shift.used())
}

/** The keys a phone keyboard lacks. */
enum class TerminalKey(val final: Char?) {
    Escape(null), Tab(null), Up('A'), Down('B'), Right('C'), Left('D')
}

/** The bytes a terminal expects (xterm's encoding). */
object TerminalInput {
    private const val ESC = "\u001b"
    /** Alt-Return, which shells and agents' prompts read as a line break: Return alone has no shifted code. */
    const val NEW_LINE = "$ESC\r"

    /** What typing [text] sends. Modifiers act on a single character; anything longer passes as is. */
    fun typed(text: String, modifiers: TerminalModifiers): String {
        if (!modifiers.any || text.length != 1) return text
        if (text == "\r" && (modifiers.shift.isOn || modifiers.alt.isOn)) return NEW_LINE
        var char = text[0]
        if (modifiers.shift.isOn) char = char.uppercaseChar()
        if (modifiers.ctrl.isOn) char = control(char)
        return if (modifiers.alt.isOn) "$ESC$char" else char.toString()
    }

    private fun control(char: Char): Char = when (char) {
        in 'a'..'z' -> (char.code - 'a'.code + 1).toChar()
        in '@'..'_' -> (char.code - '@'.code).toChar()
        ' ' -> '\u0000'
        '?' -> '\u007f'
        else -> char
    }

    /** [applicationCursor] is the mode full-screen programs set for the arrows. */
    fun key(key: TerminalKey, modifiers: TerminalModifiers, applicationCursor: Boolean = false): String {
        val alt = if (modifiers.alt.isOn) ESC else ""
        return when (key) {
            TerminalKey.Escape -> "$alt$ESC"
            TerminalKey.Tab -> if (modifiers.shift.isOn) "$ESC[Z" else "$alt\t"
            else -> {
                val code = 1 + (if (modifiers.shift.isOn) 1 else 0) + (if (modifiers.alt.isOn) 2 else 0) +
                    (if (modifiers.ctrl.isOn) 4 else 0)
                when {
                    code > 1 -> "$ESC[1;$code${key.final}"
                    applicationCursor -> "${ESC}O${key.final}"
                    else -> "$ESC[${key.final}"
                }
            }
        }
    }
}
