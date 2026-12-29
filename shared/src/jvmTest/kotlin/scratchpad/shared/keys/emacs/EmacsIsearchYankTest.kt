package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** C-w and C-y pull text into the incremental-search query. */
class EmacsIsearchYankTest {
    private val cs = ctrl("s")
    private val cr = ctrl("r")
    private val cw = ctrl("w")
    private val cy = ctrl("y")
    private val bs = KeyInput(Keys.BACKSPACE)

    private fun Session.q() = (state as EmacsState).search!!.string

    @Test fun cwEmptyQueryTakesWordFromCursor() {
        val s = Session("|foo bar")
        s.key(cs); s.key(cw)
        assertEquals("foo", s.q())
        assertEquals("foo| bar", s.shown)
    }

    @Test fun cwAfterTypedCharsInMiddleOfWord() {
        val s = Session("|foobar baz")
        s.key(cs); s.type("foo"); s.key(cw)
        assertEquals("foobar", s.q())
        assertEquals("foobar| baz", s.shown)
    }

    @Test fun cwTwiceInARow() {
        val s = Session("|foo bar baz")
        s.key(cs); s.key(cw); s.key(cw)
        assertEquals("foo bar", s.q())
        assertEquals("foo bar| baz", s.shown)
    }

    @Test fun cwInBackwardSearchGrowsMatchToTheRight() {
        val s = Session("foo bar foo bar|")
        s.key(cr); s.type("foo")
        assertEquals("foo bar |foo bar", s.shown)
        s.key(cw)
        assertEquals("foo bar", s.q())
        assertEquals("foo bar |foo bar", s.shown)
    }

    @Test fun cwAtEndOfTextDoesNothing() {
        val s = Session("ab|")
        s.key(cs); s.type("a"); s.key(cw)
        assertEquals("a", s.q())
        val t = Session("ab|")
        t.key(cs); t.key(cw)
        assertEquals("", t.q())
        assertNotNull((t.state as EmacsState).search)
    }

    @Test fun cyAddsClipboardText() {
        val s = Session("|one two")
        s.clip.content = "two"
        s.key(cs); s.key(cy)
        assertEquals("two", s.q())
        assertEquals("one two|", s.shown)
    }

    @Test fun cyWithSeveralLines() {
        val s = Session("|a\nb\nc")
        s.clip.content = "a\nb"
        s.key(cs); s.key(cy)
        assertEquals("a\nb", s.q())
        assertEquals("a\nb|\nc", s.shown)
    }

    @Test fun cyEmptyOrMissingClipboardDoesNothing() {
        val s = Session("|abc")
        s.key(cs); s.type("a")
        s.clip.content = ""; s.key(cy)
        s.clip.content = null; s.key(cy)
        assertEquals("a", s.q())
        assertEquals(1, (s.state as EmacsState).search!!.history.size)
    }

    @Test fun lowerCasesWhenQueryHasNoCapitals() {
        val w = Session("|Foo foo")
        w.key(cs); w.key(cw)
        assertEquals("foo", w.q())
        val y = Session("|x Foo foo")
        y.clip.content = "FOO"
        y.key(cs); y.key(cy)
        assertEquals("foo", y.q())
    }

    @Test fun keepsCaseWhenQueryHasCapital() {
        val w = Session("|Foo BAR")
        w.key(cs); w.type("F"); w.key(cw); w.key(cw)
        assertEquals("Foo BAR", w.q())
        val y = Session("|Ab CD")
        y.clip.content = " CD"
        y.key(cs); y.type("A"); y.key(cy)
        assertEquals("A CD", y.q())
    }

    @Test fun oneBackspaceRestoresQueryAndMatch() {
        for (key in listOf(cw, cy)) {
            val s = Session("|foo bar baz")
            s.clip.content = "o bar"
            s.key(cs); s.type("f")
            val before = (s.state as EmacsState).search
            val shown = s.shown
            s.key(key)
            assertEquals(true, s.q().length > 1)
            s.key(bs)
            assertEquals(before, (s.state as EmacsState).search)
            assertEquals(shown, s.shown)
        }
    }

    @Test fun textUndoAndKillRingUnchanged() {
        val s = Session("|foo bar")
        s.clip.content = "bar"
        s.key(ctrl("k")); s.key(ctrl("/"))
        s.key(ctrl("y"))
        s.clip.content = "clip"
        val before = s.state as EmacsState
        val text = s.text.text
        s.key(cs); s.key(cw); s.key(cy)
        val after = s.state as EmacsState
        assertEquals(text, s.text.text)
        assertEquals(before.undo, after.undo)
        assertEquals(before.killRing, after.killRing)
        assertEquals("clip", s.clip.content)
    }

    @Test fun outsideSearchKeysAreUnchanged() {
        val s = Session("foo |bar")
        s.key(ctrl("w")) // no mark, no region: nothing killed, no search
        assertNull((s.state as EmacsState).search)
        val k = Session("|abc def")
        k.key(ctrl("k"))
        assertEquals("", k.text.text)
        k.key(ctrl("y"))
        assertEquals("abc def", k.text.text)
        val r = Session("|abc def")
        r.key(ctrl(Keys.SPACE)); r.key(meta("f")); r.key(ctrl("w"))
        assertEquals(" def", r.text.text)
    }
}
