package ai.opencode.feature.session

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalKeysTests {
    private val ctrl = TerminalModifiers(ctrl = TerminalModifier.Once)

    @Test
    fun modifiersChangeWhatATypedCharacterSends() {
        assertEquals("c", TerminalInput.typed("c", TerminalModifiers()))
        assertEquals("\u0003", TerminalInput.typed("c", ctrl))
        assertEquals("\u001bb", TerminalInput.typed("b", TerminalModifiers(alt = TerminalModifier.Once)))
        assertEquals("pasted text", TerminalInput.typed("pasted text", ctrl))
        assertEquals("\u001b\r", TerminalInput.typed("\r", TerminalModifiers(shift = TerminalModifier.Once)))
        assertEquals("\r", TerminalInput.typed("\r", TerminalModifiers()))
    }

    @Test
    fun keysUseXtermsSequences() {
        assertEquals("\u001b[A", TerminalInput.key(TerminalKey.Up, TerminalModifiers()))
        assertEquals("\u001bOA", TerminalInput.key(TerminalKey.Up, TerminalModifiers(), applicationCursor = true))
        assertEquals("\u001b[1;5D", TerminalInput.key(TerminalKey.Left, ctrl))
        assertEquals("\u001b[Z", TerminalInput.key(TerminalKey.Tab, TerminalModifiers(shift = TerminalModifier.Once)))
    }

    @Test
    fun aModifierHoldsForOneKeyUntilLocked() {
        val once = TerminalModifier.Off.tapped()
        assertEquals(TerminalModifier.Off, once.used())
        assertEquals(TerminalModifier.Locked, once.tapped().used())
        assertEquals(TerminalModifier.Off, once.tapped().tapped())
    }
}
