package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.*
import kotlin.test.*

class EmacsRegionTest {
    private val space = KeyInput(Keys.SPACE, null, ctrl = true)
    private val undoSlash = ctrl("/")
    private val undoUnderscore = KeyInput("-", null, ctrl = true, shift = true)

    @Test fun markAndMotionSelects() {
        val s = Session("|hello world")
        s.key(space); s.key(ctrl("f")); s.key(ctrl("f")); s.key(ctrl("f"))
        assertEquals("hel", s.selected)
        s.key(meta("f"))
        assertEquals("hello", s.selected)
    }

    @Test fun ctrlGCancels() {
        val s = Session("|hello")
        s.key(space); s.key(ctrl("e"))
        assertEquals("hello", s.selected)
        s.key(ctrl("g"))
        assertFalse(s.text.hasSelection)
        assertEquals(5, s.text.cursor)
        s.key(ctrl("b"))
        assertFalse(s.text.hasSelection)
    }

    @Test fun ctrlWKillsRegion() {
        val s = Session("|hello world")
        s.key(space); s.key(meta("f")); s.key(ctrl("w"))
        assertEquals("| world", s.shown)
        assertEquals("hello", s.clip.content)
    }

    @Test fun metaWCopiesAndDeactivates() {
        val s = Session("|hello world")
        s.key(space); s.key(meta("f")); s.key(meta("w"))
        assertEquals("hello|", s.shown.substring(0, 6))
        assertEquals("hello world", s.text.text)
        assertEquals("hello", s.clip.content)
        assertFalse(s.text.hasSelection)
        s.key(ctrl("f"))
        assertFalse(s.text.hasSelection)
    }

    @Test fun yankRoundTrip() {
        val s = Session("|abc def")
        s.key(space); s.key(meta("f")); s.key(ctrl("w"))
        s.key(ctrl("e")); s.key(ctrl("y"))
        assertEquals(" defabc|", s.shown)
    }

    @Test fun yankEmptyClipboardNoop() {
        val s = Session("a|b")
        s.key(ctrl("y"))
        assertEquals("a|b", s.shown)
    }

    @Test fun undoAfterKill() {
        val s = Session("a|bc def")
        s.key(ctrl("k"))
        assertEquals("a|", s.shown)
        s.key(undoSlash)
        assertEquals("a|bc def", s.shown)
    }

    @Test fun undoAfterTypingWord() {
        val s = Session("|")
        s.type("hello")
        s.key(undoSlash)
        assertEquals("|", s.shown)
    }

    @Test fun undoUnderscoreSameAsSlash() {
        val s = Session("|")
        s.type("hi")
        s.key(undoUnderscore)
        assertEquals("|", s.shown)
    }

    @Test fun typingGroupsBreakOnOtherKey() {
        val s = Session("|")
        s.type("ab"); s.key(ctrl("b")); s.type("c")
        assertEquals("ac|b", s.shown)
        s.key(undoSlash)
        assertEquals("ab", s.text.text)
        s.key(undoSlash)
        assertEquals("", s.text.text)
    }

    @Test fun undoEmptyIsNoop() {
        val s = Session("a|b")
        s.key(undoSlash)
        assertEquals("a|b", s.shown)
    }

    @Test fun killThenYankRestores() {
        val s = Session("hello|")
        s.key(ctrl("a")); s.key(ctrl("k")); s.key(ctrl("y"))
        assertEquals("hello|", s.shown)
    }
}
