package scratchpad.shared.keys.vi

import scratchpad.shared.keys.ClipboardPort
import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import scratchpad.shared.keys.ModeState
import kotlin.test.Test
import kotlin.test.assertEquals

class ViUndoRepeatTest {
    private val clip = object : ClipboardPort {
        override fun read(): String? = null
        override fun write(text: String) {}
    }

    /** Types [keys]; `<Esc>` and `<C-r>` are special; keys the handler does not consume are typed into the text. */
    private fun run(text: String, at: Int, keys: String): Pair<EditorText, ViState> {
        var et = EditorText(text, at, minOf(at + 1, text.length))
        var st: ModeState = ViState()
        var i = 0
        while (i < keys.length) {
            val input = when {
                keys.startsWith("<Esc>", i) -> { i += 5; KeyInput(Keys.ESCAPE) }
                keys.startsWith("<C-r>", i) -> { i += 5; KeyInput("r", null, ctrl = true) }
                else -> { val c = keys[i++]; KeyInput(c.lowercaseChar().toString(), c, shift = c.isUpperCase()) }
            }
            val r = ViKeyHandler.handle(st, input, et, FieldKind.BODY, clip)
            et = if (!r.consumed && input.char != null) {
                val c = et.cursor
                EditorText(et.text.substring(0, c) + input.char + et.text.substring(c), c + 1)
            } else r.text
            st = r.modeState
        }
        return et to (st as ViState)
    }

    private fun text(t: String, at: Int, keys: String) = run(t, at, keys).first.text

    @Test fun undoRestores() {
        assertEquals("foo bar", text("foo bar", 0, "dwu"))
        assertEquals("foo bar", text("foo bar", 0, "xxxuuu"))
        assertEquals("oo bar", text("foo bar", 0, "xxxuu"))
    }

    @Test fun undoThenRedo() {
        assertEquals("bar", text("foo bar", 0, "dwu<C-r>"))
        assertEquals("foo bar", text("foo bar", 0, "dwu<C-r>u"))
    }

    @Test fun undoWithCount() {
        assertEquals("foo bar", text("foo bar", 0, "xxx3u"))
        assertEquals("o bar", text("foo bar", 0, "xxx3u2<C-r>"))
    }

    @Test fun newChangeClearsRedo() {
        assertEquals("oo bar", text("foo bar", 0, "dwux<C-r>"))
    }

    @Test fun insertSessionIsOneUndoStep() {
        assertEquals("foo", text("foo", 0, "Abar<Esc>u"))
        assertEquals("foo", text("foo", 0, "cwxyz<Esc>u"))
        assertEquals("a", text("a", 0, "ofoo<Esc>u"))
        assertEquals("foo bar", text("foo", 0, "A bar<Esc>Az<Esc>u"))
    }

    @Test fun dotRepeatsChangeWord() {
        assertEquals("foo foo baz", text("one two baz", 0, "cwfoo<Esc>w."))
    }

    @Test fun dotWithCountAfterX() {
        assertEquals("ef", text("abcdef", 0, "x3."))
        assertEquals("cdef", text("abcdef", 0, "x."))
    }

    @Test fun dotRepeatsOpenLine() {
        assertEquals("a\nx\nx", text("a", 0, "ox<Esc>."))
    }

    @Test fun dotIsOneUndoStep() {
        assertEquals("foo two baz", text("one two baz", 0, "cwfoo<Esc>w.u"))
    }

    @Test fun dotWithoutChangeDoesNothing() {
        assertEquals("abc", text("abc", 0, "."))
        assertEquals("abc", text("abc", 0, "u"))
    }
}
