package scratchpad.shared.keys.vi

import scratchpad.shared.keys.ClipboardPort
import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyEffect
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.KeyResult
import scratchpad.shared.keys.Keys
import scratchpad.shared.keys.ModeState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ViKeyHandlerTest {
    private val clip = object : ClipboardPort {
        override fun read(): String? = null
        override fun write(text: String) = error("unused")
    }

    private class Session(var text: EditorText, var state: ModeState, val field: FieldKind) {
        var effects = listOf<KeyEffect>()
        var consumed = true
        val pos: Int get() = if (text.hasSelection) text.selectionStart else text.cursor
        val mode: ViMode get() = (state as ViState).mode
    }

    private fun key(c: Char) = KeyInput(c.lowercaseChar().toString(), c, shift = c.isUpperCase())

    /** Types [keys]; `<Esc>` and `<C-[>` are the escape keys. */
    private fun run(
        text: String, at: Int, keys: String, field: FieldKind = FieldKind.BODY, insert: Boolean = false,
    ): Session {
        val start = if (insert) EditorText(text, at) else EditorText(text, at, minOf(at + 1, text.length))
        val s = Session(start, ViState(if (insert) ViMode.INSERT else ViMode.NORMAL), field)
        var i = 0
        while (i < keys.length) {
            val input = when {
                keys.startsWith("<Esc>", i) -> { i += 5; KeyInput(Keys.ESCAPE) }
                keys.startsWith("<C-[>", i) -> { i += 5; KeyInput("[", null, ctrl = true) }
                else -> key(keys[i++])
            }
            val r: KeyResult = ViKeyHandler.handle(s.state, input, s.text, field, clip)
            s.text = r.text; s.state = r.modeState; s.effects = r.effects; s.consumed = r.consumed
        }
        return s
    }

    private fun at(text: String, from: Int, keys: String, field: FieldKind = FieldKind.BODY) =
        run(text, from, keys, field).pos

    @Test
    fun initialModeDependsOnNewItem() {
        assertEquals(ViMode.NORMAL, (ViKeyHandler.initialState(FieldKind.BODY, false) as ViState).mode)
        assertEquals(ViMode.INSERT, (ViKeyHandler.initialState(FieldKind.BODY, true) as ViState).mode)
    }

    @Test
    fun normalCursorIsAOneCharBlock() {
        val s = run("abc", 0, "l")
        assertEquals(EditorText("abc", 1, 2), s.text)
        assertEquals(EditorText("", 0, 0), run("", 0, "l").text)
    }

    @Test
    fun hAndL() {
        assertEquals(1, at("abcdef", 2, "h"))
        assertEquals(0, at("abcdef", 2, "5h"))
        assertEquals(3, at("abcdef", 2, "l"))
        assertEquals(5, at("abcdef", 2, "9l"))
        assertEquals(1, at("ab\ncd", 1, "l"))
        assertEquals(3, at("ab\ncd", 3, "h"))
    }

    @Test
    fun jAndKKeepColumn() {
        val t = "abcd\nx\nabcd"
        assertEquals(5, at(t, 3, "j"))
        assertEquals(10, at(t, 3, "jj"))
        assertEquals(10, at(t, 3, "2j"))
        assertEquals(3, at(t, 3, "jk"))
        assertEquals(5, at(t, 0, "j"))
        assertEquals(3, at(t, 10, "2k"))
        assertEquals(5, at(t, 10, "k"))
        assertEquals(10, at(t, 10, "9j"))
    }

    @Test
    fun wordMotions() {
        val t = "foo bar.baz  qux"
        assertEquals(4, at(t, 0, "w"))
        assertEquals(7, at(t, 0, "2w"))
        assertEquals(8, at(t, 0, "3w"))
        assertEquals(13, at(t, 0, "4w"))
        assertEquals(15, at(t, 0, "9w"))
        assertEquals(4, at(t, 0, "W"))
        assertEquals(13, at(t, 0, "2W"))
        assertEquals(4, at(t, 7, "b"))
        assertEquals(0, at(t, 7, "2b"))
        assertEquals(4, at(t, 13, "B"))
        assertEquals(0, at(t, 13, "2B"))
        assertEquals(2, at(t, 0, "e"))
        assertEquals(6, at(t, 0, "2e"))
        assertEquals(7, at(t, 0, "3e"))
        assertEquals(15, at(t, 0, "9e"))
        assertEquals(2, at(t, 0, "E"))
        assertEquals(10, at(t, 0, "2E"))
    }

    @Test
    fun lineMotions() {
        val t = "  abc def\nxyz"
        assertEquals(0, at(t, 5, "0"))
        assertEquals(2, at(t, 5, "^"))
        assertEquals(8, at(t, 3, "$"))
        assertEquals(12, at(t, 3, "2$"))
        assertEquals(12, at(t, 3, "9$"))
    }

    @Test
    fun zeroInsideCountIsADigit() {
        assertEquals(20, at("a".repeat(30), 0, "20l"))
    }

    @Test
    fun ggAndG() {
        val t = "one\n  two\nthree"
        assertEquals(0, at(t, 12, "gg"))
        assertEquals(6, at(t, 0, "2gg"))
        assertEquals(10, at(t, 0, "G"))
        assertEquals(6, at(t, 0, "2G"))
        assertEquals(10, at(t, 0, "9G"))
        assertEquals(13, at(t, 12, "g<Esc>l"))
    }

    @Test
    fun findMotions() {
        val t = "a,b,c,d"
        assertEquals(1, at(t, 0, "f,"))
        assertEquals(3, at(t, 0, "2f,"))
        assertEquals(0, at(t, 0, "9f,"))
        assertEquals(0, at(t, 0, "fz"))
        assertEquals(0, at(t, 0, "t,"))
        assertEquals(2, at(t, 0, "2t,"))
        assertEquals(3, at(t, 5, "F,"))
        assertEquals(1, at(t, 5, "2F,"))
        assertEquals(5, at(t, 6, "F,"))
        assertEquals(3, at(t, 6, "2F,"))
        assertEquals(6, at(t, 6, "T,"))
        assertEquals(4, at(t, 5, "T,"))
        assertEquals(4, at(t, 6, "2T,"))
    }

    @Test
    fun findStaysOnTheLine() {
        assertEquals(0, at("ab\ncd,", 0, "f,"))
    }

    @Test
    fun semicolonAndCommaRepeatFind() {
        val t = "a,b,c,d"
        assertEquals(3, at(t, 0, "f,;"))
        assertEquals(5, at(t, 0, "f,2;"))
        assertEquals(1, at(t, 0, "f,;,"))
        assertEquals(2, at(t, 0, "t,;"))
        assertEquals(4, at(t, 0, "t,;;"))
        assertEquals(3, at(t, 6, "F,;"))
        assertEquals(5, at(t, 6, "F,;,"))
        assertEquals(0, at(t, 0, ";"))
        assertEquals(0, at(t, 0, ","))
    }

    @Test
    fun insertCommands() {
        val t = "  ab cd\nxy"
        run(t, 4, "i").also {
            assertEquals(ViMode.INSERT, it.mode); assertEquals(EditorText(t, 4), it.text)
        }
        run(t, 4, "a").also { assertEquals(EditorText(t, 5), it.text); assertEquals(ViMode.INSERT, it.mode) }
        run(t, 4, "I").also { assertEquals(EditorText(t, 2), it.text); assertEquals(ViMode.INSERT, it.mode) }
        run(t, 4, "A").also { assertEquals(EditorText(t, 7), it.text); assertEquals(ViMode.INSERT, it.mode) }
        run(t, 4, "o").also {
            assertEquals(EditorText("  ab cd\n\nxy", 8), it.text); assertEquals(ViMode.INSERT, it.mode)
        }
        run(t, 4, "O").also {
            assertEquals(EditorText("\n  ab cd\nxy", 0), it.text); assertEquals(ViMode.INSERT, it.mode)
        }
        run("a\nb", 2, "o").also { assertEquals(EditorText("a\nb\n", 4), it.text) }
        run("a\nb", 2, "O").also { assertEquals(EditorText("a\n\nb", 2), it.text) }
        run("", 0, "a").also { assertEquals(EditorText("", 0), it.text) }
    }

    @Test
    fun insertCommandsInTitleNeverAddNewlines() {
        run("hello", 1, "o", FieldKind.TITLE).also { assertEquals(EditorText("hello", 5), it.text) }
        run("hello", 1, "O", FieldKind.TITLE).also { assertEquals(EditorText("hello", 0), it.text) }
    }

    @Test
    fun escapeAndCtrlBracketReturnToNormalMovingLeft() {
        for (esc in listOf("<Esc>", "<C-[>")) {
            val s = run("abcd", 3, esc, insert = true)
            assertTrue(s.consumed)
            assertEquals(ViMode.NORMAL, s.mode)
            assertEquals(EditorText("abcd", 2, 3), s.text)
            val z = run("ab\ncd", 3, esc, insert = true)
            assertEquals(EditorText("ab\ncd", 3, 4), z.text)
            val e = run("ab\n", 3, esc, insert = true)
            assertEquals(EditorText("ab\n", 3), e.text)
        }
        assertEquals(ViMode.NORMAL, run("abc", 1, "i<Esc>").mode)
    }

    @Test
    fun escapeInNormalClearsPendingCommand() {
        val s = run("abcdef", 0, "3<Esc>l")
        assertEquals(1, s.pos)
        assertEquals(1, run("abcdef", 0, "f<Esc>l").pos)
        assertEquals(1, run("abcdef", 0, "g<Esc>l").pos)
    }

    @Test
    fun insertModeDoesNotConsumePrintableKeys() {
        val s = run("abc", 1, "x", insert = true)
        assertFalse(s.consumed)
        assertEquals(EditorText("abc", 1), s.text)
        assertEquals(ViMode.INSERT, s.mode)
    }

    @Test
    fun normalModeConsumesPrintableKeysButNotAppKeys() {
        val s = run("abc", 0, "z")
        assertTrue(s.consumed)
        assertEquals("abc", s.text.text)
        val r = ViKeyHandler.handle(ViState(), KeyInput("[", null, cmd = true), EditorText("abc", 0), FieldKind.BODY, clip)
        assertFalse(r.consumed)
    }

    @Test
    fun titleJMovesFocusToBodyAndKStays() {
        val j = run("title", 1, "j", FieldKind.TITLE)
        assertEquals(listOf<KeyEffect>(KeyEffect.FocusBody), j.effects)
        val k = run("title", 1, "k", FieldKind.TITLE)
        assertTrue(k.effects.isEmpty())
        assertTrue(k.consumed)
        assertEquals(1, k.pos)
    }

    @Test
    fun bodyKOnFirstLineMovesFocusToTitle() {
        val k = run("one\ntwo", 1, "k")
        assertEquals(listOf<KeyEffect>(KeyEffect.FocusTitle), k.effects)
        assertEquals(1, k.pos)
        val k2 = run("one\ntwo", 5, "k")
        assertTrue(k2.effects.isEmpty())
        assertEquals(1, k2.pos)
        val j = run("one\ntwo", 5, "j")
        assertTrue(j.effects.isEmpty())
        assertEquals(5, j.pos)
    }

    @Test
    fun arrowKeysMoveLikeHjkl() {
        val r = ViKeyHandler.handle(ViState(), KeyInput(Keys.RIGHT), EditorText("abc", 0, 1), FieldKind.BODY, clip)
        assertEquals(EditorText("abc", 1, 2), r.text)
    }
}
