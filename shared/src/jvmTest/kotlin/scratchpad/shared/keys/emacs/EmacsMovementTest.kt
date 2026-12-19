package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.*
import kotlin.test.*

class EmacsMovementTest {
    private fun check(before: String, input: KeyInput, after: String, field: FieldKind = FieldKind.BODY) {
        val (out, r) = run(before, input, field)
        assertEquals(after, out)
        assertTrue(r.consumed)
    }

    @Test fun ctrlF() = check("a|bc", ctrl("f"), "ab|c")
    @Test fun ctrlFAtEnd() = check("abc|", ctrl("f"), "abc|")
    @Test fun ctrlB() = check("ab|c", ctrl("b"), "a|bc")
    @Test fun ctrlBAtStart() = check("|abc", ctrl("b"), "|abc")
    @Test fun ctrlN() = check("ab|c\ndef", ctrl("n"), "abc\nde|f")
    @Test fun ctrlP() = check("abc\nde|f", ctrl("p"), "ab|c\ndef")
    @Test fun ctrlNKeepsGoalColumn() {
        val (o1, r1) = run("abcd|\nx\nabcdef", ctrl("n"))
        assertEquals("abcd\nx|\nabcdef", o1)
        val (o2, _) = run(o1, ctrl("n"), state = r1.modeState)
        assertEquals("abcd\nx\nabcd|ef", o2)
    }
    @Test fun titleCtrlNStays() = check("ab|c", ctrl("n"), "ab|c", FieldKind.TITLE)
    @Test fun titleCtrlPStays() = check("ab|c", ctrl("p"), "ab|c", FieldKind.TITLE)
    @Test fun metaF() = check("|foo bar", meta("f"), "foo| bar")
    @Test fun metaB() = check("foo bar|", meta("b"), "foo |bar")
    @Test fun ctrlA() = check("ab\ncd|e", ctrl("a"), "ab\n|cde")
    @Test fun ctrlE() = check("ab\nc|de\nf", ctrl("e"), "ab\ncde|\nf")
    @Test fun metaLess() = check("ab|c", KeyInput(",", '<', alt = true, shift = true), "|abc")
    @Test fun metaGreater() = check("a|bc", KeyInput(".", '>', alt = true, shift = true), "abc|")

    @Test fun printableNotConsumed() {
        val (out, r) = run("a|b", KeyInput("x", 'x'))
        assertEquals("a|b", out)
        assertFalse(r.consumed)
    }

    @Test fun unknownCtrlConsumedNoChange() {
        val (out, r) = run("a|b", ctrl("q"))
        assertEquals("a|b", out)
        assertTrue(r.consumed)
    }
}
