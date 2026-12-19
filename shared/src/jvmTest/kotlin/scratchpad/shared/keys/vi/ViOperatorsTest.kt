package scratchpad.shared.keys.vi

import scratchpad.shared.keys.ClipboardPort
import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyEffect
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.ModeState
import kotlin.test.Test
import kotlin.test.assertEquals

class ViOperatorsTest {
    private class Clip(var value: String? = null) : ClipboardPort {
        override fun read() = value
        override fun write(text: String) { value = text }
    }

    private class Result(val text: String, val pos: Int, val mode: ViMode, val writes: List<String>, val state: ViState)

    private fun run(text: String, at: Int, keys: String, clip: Clip = Clip(), reg: ViRegister? = null): Result {
        var et = EditorText(text, at, minOf(at + 1, text.length))
        var st: ModeState = ViState(ViMode.NORMAL, register = reg)
        val writes = mutableListOf<String>()
        for (c in keys) {
            val r = ViKeyHandler.handle(st, KeyInput(c.lowercaseChar().toString(), c, shift = c.isUpperCase()), et, FieldKind.BODY, clip)
            et = r.text; st = r.modeState
            r.effects.filterIsInstance<KeyEffect.WriteClipboard>().forEach { writes += it.text; clip.write(it.text) }
        }
        val pos = if (et.hasSelection) et.selectionStart else et.cursor
        return Result(et.text, pos, (st as ViState).mode, writes, st)
    }

    private fun check(text: String, at: Int, keys: String, want: String, pos: Int? = null) {
        val r = run(text, at, keys)
        assertEquals(want, r.text, "text after $keys")
        if (pos != null) assertEquals(pos, r.pos, "cursor after $keys")
    }

    @Test fun deleteWithMotions() {
        check("foo bar baz", 0, "dw", "bar baz", 0)
        check("foo bar baz", 0, "d2w", "baz")
        check("foo bar baz", 0, "2dw", "baz")
        check("foo bar baz", 4, "db", "bar baz")
        check("foo bar baz", 0, "de", " bar baz")
        check("foo bar baz", 4, "d$", "foo ", 3)
        check("foo bar baz", 4, "d0", "bar baz", 0)
        check("a,b,c", 0, "dt,", ",b,c")
        check("a,b,c", 0, "df,", "b,c")
        check("a,b,c", 4, "dF,", "a,bc")
        check("a,b,c", 0, "d2f,", "c")
        check("foo bar", 0, "dl", "oo bar")
        check("foo bar", 2, "dh", "fo bar")
        check("one two\nthree", 0, "dw", "two\nthree")
        check("one\ntwo", 0, "dw", "\ntwo")
    }

    @Test fun deleteLinewise() {
        check("a\nb\nc", 0, "dj", "c", 0)
        check("a\nb\nc", 2, "dk", "c")
        check("a\nb\nc", 2, "dG", "a")
        check("a\nb\nc", 4, "dgg", "")
        check("a\nb\nc", 0, "dG", "")
        check("a\nb\nc", 4, "dj", "a\nb\nc")
    }

    @Test fun changeOperator() {
        assertEquals(ViMode.INSERT, run("foo bar", 0, "cw").mode)
        assertEquals(" bar", run("foo bar", 0, "cw").text)
        check("foo bar", 0, "ce", " bar")
        check("foo bar baz", 0, "c2w", " baz")
        check("foo bar", 4, "c$", "foo ")
        check("a,b,c", 0, "ct,", ",b,c")
        check("a\nb\nc", 0, "cj", "\nc")
        check("foo bar", 1, "cw", "f bar")
        assertEquals(ViMode.INSERT, run("a,b", 0, "ct,").mode)
        assertEquals(0, run("foo bar", 0, "cw").pos)
    }

    @Test fun yankOperator() {
        val r = run("foo bar baz", 0, "yw")
        assertEquals("foo bar baz", r.text)
        assertEquals(listOf("foo "), r.writes)
        assertEquals(0, r.pos)
        assertEquals(listOf("foo bar "), run("foo bar baz", 0, "y2w").writes)
        assertEquals(listOf("foo bar "), run("foo bar baz", 0, "2yw").writes)
        assertEquals(listOf("bar"), run("foo bar baz", 4, "ye").writes)
        assertEquals(listOf("bar baz"), run("foo bar baz", 4, "y$").writes)
        assertEquals(listOf("bar"), run("foo bar,baz", 4, "yt,").writes)
        assertEquals(listOf("a,"), run("a,b", 0, "yf,").writes)
        assertEquals(listOf("a\nb\n"), run("a\nb\nc", 0, "yj").writes)
        assertEquals(0, run("foo bar", 4, "yb").pos)
        assertEquals(0, run("foo bar", 4, "y0").pos)
    }

    @Test fun doubledForms() {
        check("a\nb\nc", 2, "dd", "a\nc", 2)
        check("a\nb\nc", 0, "2dd", "c")
        check("a\nb\nc", 0, "d2d", "c")
        check("a\nb\nc", 4, "dd", "a\nb", 2)
        check("only", 0, "dd", "")
        check("a\nb\nc", 2, "cc", "a\n\nc", 2)
        assertEquals(ViMode.INSERT, run("a\nb", 0, "cc").mode)
        check("a\nb\nc", 0, "2cc", "\nc")
        assertEquals(listOf("b\n"), run("a\nb\nc", 2, "yy").writes)
        assertEquals(listOf("a\nb\n"), run("a\nb\nc", 0, "2yy").writes)
        assertEquals(listOf("a\nb\n"), run("a\nb\nc", 0, "y2y").writes)
        assertEquals(listOf("a\n"), run("a\nb", 0, "dd").writes)
    }

    @Test fun lineEndOperators() {
        check("foo bar\nx", 4, "D", "foo \nx", 3)
        check("foo bar\nx\ny", 4, "2D", "foo \ny")
        check("foo bar", 4, "C", "foo ")
        assertEquals(ViMode.INSERT, run("foo bar", 4, "C").mode)
        assertEquals(listOf("bar"), run("foo bar", 4, "D").writes)
    }

    @Test fun xAndX() {
        check("abcd", 1, "x", "acd", 1)
        check("abcd", 1, "2x", "ad")
        check("abcd", 1, "9x", "a", 0)
        check("abcd", 3, "x", "abc", 2)
        check("abcd", 2, "X", "acd", 1)
        check("abcd", 2, "5X", "cd", 0)
        check("abcd", 0, "X", "abcd")
        check("", 0, "x", "")
        assertEquals(listOf("bc"), run("abcd", 1, "2x").writes)
    }

    @Test fun replaceChar() {
        check("abcd", 1, "rx", "axcd", 1)
        check("abcd", 1, "2rx", "axxd", 2)
        check("abcd", 2, "5rx", "abcd")
        check("abcd", 0, "rz", "zbcd")
    }

    @Test fun joinLines() {
        check("a\nb", 0, "J", "a b", 1)
        check("a\n   b\nc", 0, "J", "a b\nc")
        check("a\nb\nc", 0, "3J", "a b c")
        check("a\nb\nc", 0, "2J", "a b\nc")
        check("a \nb", 0, "J", "a b")
        check("a\n\nb", 0, "J", "a\nb")
        check("a", 0, "J", "a")
        check("a\nb", 2, "J", "a\nb")
    }

    @Test fun tildeToggles() {
        check("abC", 0, "~", "AbC", 1)
        check("abC", 0, "3~", "ABc", 2)
        check("abC", 1, "9~", "aBc", 2)
        check("a1", 0, "~", "A1")
    }

    @Test fun pasteCharwise() {
        val c = Clip()
        val r = run("foo bar", 0, "dwp", c)
        assertEquals("bfoo ar", r.text)
        assertEquals(4, r.pos)
        check("ab", 0, "ylp", "aab")
        check("ab", 1, "ylP", "abb")
        check("ab", 0, "yl2p", "aaab")
        check("abc", 0, "xp", "bac")
        check("abc", 0, "xP", "abc")
    }

    @Test fun pasteLinewise() {
        check("a\nb", 0, "yyp", "a\na\nb", 2)
        check("a\nb", 0, "yyP", "a\na\nb", 0)
        check("a\nb", 2, "yyp", "a\nb\nb", 4)
        check("a\nb", 0, "yy2p", "a\na\na\nb")
        check("a\nb\nc", 0, "ddp", "b\na\nc")
        check("a\nb\nc", 0, "jddP", "a\nb\nc")
        check("  a\nb", 0, "yyjp", "  a\nb\n  a", 8)
    }

    @Test fun pasteReadsClipboard() {
        val clip = Clip("ext")
        assertEquals("aextb", run("ab", 0, "p", clip).text)
        val lines = Clip("x\ny\n")
        assertEquals("a\nx\ny\nb", run("a\nb", 0, "p", lines).text)
        // Clipboard changed by another app after a yank: the clipboard wins.
        val reg = ViRegister("old\n", true)
        assertEquals("anewb", run("ab", 0, "p", Clip("new"), reg).text)
        // Same text as the register keeps its linewise flag.
        assertEquals("a\nold\nb", run("a\nb", 0, "p", Clip("old\n"), reg).text)
        assertEquals("ab", run("ab", 0, "p", Clip(null)).text)
    }

    @Test fun clipboardWrites() {
        val c = Clip()
        run("foo bar", 0, "dw", c)
        assertEquals("foo ", c.value)
        run("foo bar", 0, "yy", c)
        assertEquals("foo bar\n", c.value)
        run("abc", 1, "x", c)
        assertEquals("b", c.value)
    }

    @Test fun cancelAndFailures() {
        val r = run("foo bar", 0, "dq")
        assertEquals("foo bar", r.text)
        assertEquals(null, r.state.op)
        check("foo bar", 0, "dz", "foo bar")
    }
}
