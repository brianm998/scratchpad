package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.KeyInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EmacsCountTest {
    private fun digit(d: Char) = KeyInput(d.toString(), d)
    private fun metaDigit(d: Char) = KeyInput(d.toString(), d, alt = true)
    private val cu = ctrl("u")
    private val minus = KeyInput("-", '-')

    private fun keys(start: String, vararg ks: KeyInput): Session {
        val s = Session(start)
        ks.forEach { s.key(it) }
        return s
    }

    @Test fun cuDefaultsToFour() = assertEquals("abcd|efgh", keys("|abcdefgh", cu, ctrl("f")).shown)
    @Test fun cuTwo() = assertEquals("ab|cdef", keys("|abcdef", cu, digit('2'), ctrl("f")).shown)
    @Test fun cuOneTwo() = assertEquals("abcdefghijkl|mn", keys("|abcdefghijklmn", cu, digit('1'), digit('2'), ctrl("f")).shown)
    @Test fun metaDigitNext() = assertEquals("a\nb\nc\n|d", keys("|a\nb\nc\nd", metaDigit('3'), ctrl("n")).shown)
    @Test fun cuCu() = assertEquals("0123456789abcdef|g", keys("|0123456789abcdefg", cu, cu, ctrl("f")).shown)
    @Test fun negative() = assertEquals("ab|cdef", keys("abcd|ef", cu, minus, digit('2'), ctrl("f")).shown)
    @Test fun metaMinusWord() = assertEquals("one |two three", keys("one two |three", KeyInput("-", null, alt = true), meta("f")).shown)
    @Test fun metaDigitWord() = assertEquals("a b c|", keys("|a b c", metaDigit('5'), meta("f")).shown)
    @Test fun cancel() {
        val s = keys("|abcdef", cu, ctrl("g"))
        assertNull((s.state as EmacsState).count)
        s.key(ctrl("f"))
        assertEquals("a|bcdef", s.shown)
    }
    @Test fun otherKeyClears() {
        val s = keys("|abcdef", cu, ctrl("a"), ctrl("f"))
        assertEquals("a|bcdef", s.shown)
    }
    @Test fun typedCharClears() {
        val s = Session("|abc")
        s.key(cu)
        s.type("x")
        assertEquals("x|abc", s.shown)
        assertNull((s.state as EmacsState).count)
    }
    @Test fun clampsEnd() = assertEquals("abc|", keys("a|bc", cu, digit('9'), ctrl("f")).shown)
    @Test fun clampsStart() = assertEquals("|abc", keys("a|bc", cu, digit('9'), ctrl("b")).shown)
    @Test fun goalColumnSurvives() {
        val s = keys("abc|d\nx\nabcdef")
        s.key(cu); s.key(digit('1')); s.key(ctrl("n"))
        assertEquals("abcd\nx|\nabcdef", s.shown)
        s.key(cu); s.key(digit('1')); s.key(ctrl("n"))
        assertEquals("abcd\nx\nabc|def", s.shown)
    }
}
