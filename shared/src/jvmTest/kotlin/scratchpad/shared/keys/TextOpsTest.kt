package scratchpad.shared.keys

import kotlin.test.Test
import kotlin.test.assertEquals

class TextOpsTest {
    private val t = "abc def\n\nlonger line\nx"

    @Test
    fun lineBounds() {
        assertEquals(0, TextOps.lineStart(t, 0))
        assertEquals(0, TextOps.lineStart(t, 5))
        assertEquals(7, TextOps.lineEnd(t, 2))
        assertEquals(8, TextOps.lineStart(t, 8))
        assertEquals(8, TextOps.lineEnd(t, 8))
        assertEquals(9, TextOps.lineStart(t, 12))
        assertEquals(t.length, TextOps.lineEnd(t, t.length))
        assertEquals(t.length - 1, TextOps.lineStart(t, t.length))
    }

    @Test
    fun lineDownKeepsColumnAndClamps() {
        assertEquals(8, TextOps.lineDown(t, 5)) // empty line
        assertEquals(9 + 3, TextOps.lineDown(t, 8, 3))
        assertEquals(t.length, TextOps.lineDown(t, 9 + 10)) // to "x", clamped
        assertEquals(t.length, TextOps.lineDown(t, t.length)) // last line stays
    }

    @Test
    fun lineUpKeepsColumnAndClamps() {
        assertEquals(3, TextOps.lineUp(t, 3)) // first line stays
        assertEquals(8, TextOps.lineUp(t, 9 + 4)) // to empty line
        assertEquals(7, TextOps.lineUp("abc def\nxyzzzzzz", 15)) // clamp to end of line 1
    }

    @Test
    fun viWords() {
        val s = "foo.bar  baz"
        assertEquals(3, TextOps.nextWordStart(s, 0))
        assertEquals(4, TextOps.nextWordStart(s, 3))
        assertEquals(9, TextOps.nextWordStart(s, 4))
        assertEquals(9, TextOps.nextWordStart(s, 0, big = true))
        assertEquals(s.length, TextOps.nextWordStart(s, 9))
        assertEquals(9, TextOps.prevWordStart(s, 11))
        assertEquals(4, TextOps.prevWordStart(s, 9))
        assertEquals(0, TextOps.prevWordStart(s, 9, big = true))
        assertEquals(0, TextOps.prevWordStart(s, 0))
        assertEquals(2, TextOps.wordEnd(s, 0))
        assertEquals(3, TextOps.wordEnd(s, 2))
        assertEquals(6, TextOps.wordEnd(s, 3))
        assertEquals(6, TextOps.wordEnd(s, 0, big = true))
        assertEquals(11, TextOps.wordEnd(s, 8, big = true))
    }

    @Test
    fun emacsWords() {
        val s = "  foo, bar-baz "
        assertEquals(5, TextOps.emacsWordForward(s, 0))
        assertEquals(10, TextOps.emacsWordForward(s, 5))
        assertEquals(s.length - 1, TextOps.emacsWordForward(s, 11))
        assertEquals(s.length, TextOps.emacsWordForward(s, s.length - 1))
        assertEquals(7, TextOps.emacsWordBackward(s, 10))
        assertEquals(2, TextOps.emacsWordBackward(s, 7))
        assertEquals(0, TextOps.emacsWordBackward(s, 2))
    }

    @Test
    fun spaceWords() {
        val s = "  foo-bar,\n\t(baz)  "
        assertEquals(10, TextOps.spaceWordForward(s, 0))
        assertEquals(17, TextOps.spaceWordForward(s, 10))
        assertEquals(s.length, TextOps.spaceWordForward(s, 17))
        assertEquals(12, TextOps.spaceWordBackward(s, s.length))
        assertEquals(2, TextOps.spaceWordBackward(s, 12))
        assertEquals(0, TextOps.spaceWordBackward(s, 2))
    }

    @Test
    fun emacsWordsApostrophe() {
        assertEquals(5, TextOps.emacsWordForward("don't go", 0))
        assertEquals(0, TextOps.emacsWordBackward("don't go", 5))
        assertEquals(4, TextOps.emacsWordForward("it’s x", 0))
        assertEquals(11, TextOps.emacsWordForward("rock'n'roll x", 0))
        assertEquals(0, TextOps.emacsWordBackward("rock'n'roll x", 11))
        val q = "'quoted'"
        assertEquals(7, TextOps.emacsWordForward(q, 0))
        assertEquals(1, TextOps.emacsWordBackward(q, 7))
        assertEquals(1, TextOps.emacsWordForward("'", 0))
        assertEquals(0, TextOps.emacsWordBackward("'", 1))
    }
}
