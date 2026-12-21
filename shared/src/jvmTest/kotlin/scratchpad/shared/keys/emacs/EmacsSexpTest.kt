package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.*
import kotlin.test.*

class EmacsSexpTest {
    private val cmf = KeyInput("f", null, ctrl = true, alt = true)
    private val cmb = KeyInput("b", null, ctrl = true, alt = true)

    private fun check(before: String, input: KeyInput, after: String) {
        val (out, r) = run(before, input)
        assertEquals(after, out)
        assertTrue(r.consumed)
    }

    @Test fun fParen() = check("|(a (b) c) d", cmf, "(a (b) c)| d")
    @Test fun fQuote() = check("|\"quoted text\" x", cmf, "\"quoted text\"| x")
    @Test fun fSquare() = check("|[x] y", cmf, "[x]| y")
    @Test fun fCurly() = check("|{x} y", cmf, "{x}| y")
    @Test fun fWord() = check("|foo bar", cmf, "foo| bar")
    @Test fun fNested() = check("|[a [b] (c)] d", cmf, "[a [b] (c)]| d")
    @Test fun fUnmatchedOpener() = check("|(a b", cmf, "(a b|")
    @Test fun fUnmatchedCloser() = check("|) a", cmf, ")| a")
    @Test fun fWhitespace() = check("|  (a) b", cmf, "  (a)| b")
    @Test fun fAtEnd() = check("abc|", cmf, "abc|")
    @Test fun bParen() = check("x (a (b) c)| d", cmb, "x |(a (b) c) d")
    @Test fun bQuote() = check("x \"quoted text\"|", cmb, "x |\"quoted text\"")
    @Test fun bSquare() = check("[x]|", cmb, "|[x]")
    @Test fun bCurly() = check("a {x}|", cmb, "a |{x}")
    @Test fun bWord() = check("foo bar|", cmb, "foo |bar")
    @Test fun bNested() = check("d [a [b] (c)]|", cmb, "d |[a [b] (c)]")
    @Test fun bUnmatchedCloser() = check("a b)|", cmb, "|a b)")
    @Test fun bUnmatchedOpener() = check("a (b|", cmb, "a (|b")
    @Test fun bWhitespace() = check("(a)  |b", cmb, "|(a)  b")
    @Test fun bAtStart() = check("|abc", cmb, "|abc")

    @Test fun keepsMark() {
        val (out, r) = run("|(a) b", cmf, state = EmacsState(mark = 0))
        assertEquals("(a)| b", out)
        assertEquals(0, (r.modeState as EmacsState).mark)
    }
}
