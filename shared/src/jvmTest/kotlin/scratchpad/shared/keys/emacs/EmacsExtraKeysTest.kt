package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.*
import kotlin.test.*

class EmacsExtraKeysTest {
    private val space = KeyInput(Keys.SPACE, null, ctrl = true)
    private fun plain(c: Char) = KeyInput(c.toString(), c)

    @Test fun ctrlXCtrlXSwapsPointAndMark() {
        val s = Session("|hello world")
        s.key(space); s.key(meta("f"))
        s.key(ctrl("x")); s.key(ctrl("x"))
        assertEquals("|hello world", s.shown)
        assertEquals("hello", s.selected)
        s.key(ctrl("x")); s.key(ctrl("x"))
        assertEquals("hello| world", s.shown)
    }

    @Test fun ctrlXCtrlXWithoutMarkIsNoop() {
        val s = Session("ab|c")
        s.key(ctrl("x")); s.key(ctrl("x"))
        assertEquals("ab|c", s.shown)
        assertFalse(s.text.hasSelection)
    }

    @Test fun ctrlXHSelectsAll() {
        val s = Session("ab|c\ndef")
        s.key(ctrl("x")); s.key(plain('h'))
        assertEquals("abc\ndef", s.selected)
        s.key(ctrl("w"))
        assertEquals("|", s.shown)
    }

    @Test fun ctrlXUUndoes() {
        val s = Session("a|bc def")
        s.key(ctrl("k"))
        s.key(ctrl("x")); s.key(plain('u'))
        assertEquals("a|bc def", s.shown)
    }

    @Test fun ctrlXThenOtherKeyCancelsPrefix() {
        val s = Session("a|bc")
        s.key(ctrl("x")); s.key(plain('q'))
        s.key(plain('h'))
        assertFalse(s.text.hasSelection)
    }

    @Test fun ctrlXCtrlGCancelsPrefix() {
        val s = Session("a|bc")
        s.key(ctrl("x")); s.key(ctrl("g")); s.key(plain('h'))
        assertFalse(s.text.hasSelection)
    }

    @Test fun modifierKeyDoesNotBreakPrefix() {
        val s = Session("ab|c")
        s.key(ctrl("x"))
        s.key(KeyInput("shiftleft", null, shift = true))
        s.key(plain('h'))
        assertEquals("abc", s.selected)
    }

    @Test fun ctrlOOpensLineKeepsCursor() {
        val s = Session("ab|cd")
        s.key(ctrl("o"))
        assertEquals("ab|\ncd", s.shown)
    }

    @Test fun ctrlJInsertsNewline() {
        val s = Session("ab|cd")
        s.key(ctrl("j"))
        assertEquals("ab\n|cd", s.shown)
    }

    @Test fun ctrlOInTitleIsNoop() {
        val (out, r) = run("ab|cd", ctrl("o"), FieldKind.TITLE)
        assertEquals("ab|cd", out)
        assertTrue(r.consumed)
    }

    @Test fun metaTTransposesWords() {
        val (out, _) = run("foo bar|", meta("t"))
        assertEquals("bar foo|", out)
        val (mid, _) = run("foo| bar baz", meta("t"))
        assertEquals("bar foo| baz", mid)
    }

    @Test fun metaTWithOneWordIsNoop() {
        val (out, _) = run("foo|", meta("t"))
        assertEquals("foo|", out)
    }

    @Test fun metaAtSelectsNextWord() {
        val s = Session("a|bc def")
        s.key(KeyInput("2", null, alt = true, shift = true))
        assertEquals("bc", s.selected)
    }

    @Test fun metaHSelectsParagraph() {
        val s = Session("one\ntwo\n\nthr|ee\nfour\n\nfive")
        s.key(meta("h"))
        assertEquals("three\nfour", s.selected)
    }

    @Test fun metaHInFirstParagraph() {
        val s = Session("on|e\ntwo\n\nthree")
        s.key(meta("h"))
        assertEquals("one\ntwo", s.selected)
    }

    @Test fun metaZZapsThroughChar() {
        val s = Session("|hello world")
        s.key(meta("z")); s.key(plain('o'))
        assertEquals("| world", s.shown)
        assertEquals("hello", s.clip.content)
    }

    @Test fun metaZMissingCharIsNoop() {
        val s = Session("|hello")
        s.key(meta("z")); s.key(plain('q'))
        assertEquals("|hello", s.shown)
    }

    @Test fun metaYCyclesKillRing() {
        val s = Session("|aa bb cc")
        s.key(meta("d"))            // kills "aa"
        s.key(meta("d"))            // consecutive: appends " bb" -> "aa bb"
        s.key(ctrl("e")); s.key(ctrl("k"))   // nothing to kill at end
        s.key(ctrl("a")); s.key(meta("d"))   // kills " cc"? text is now " cc"
        // ring: [" cc", "aa bb"]
        s.key(ctrl("y"))
        assertEquals(" cc", s.text.text.substring(0, 3))
        s.key(meta("y"))
        assertEquals("aa bb|", s.shown)
    }

    @Test fun metaYWithoutYankIsNoop() {
        val s = Session("|aa bb")
        s.key(meta("d"))
        s.key(meta("y"))
        assertEquals("| bb", s.shown)
    }
}

class EmacsRegionVerticalTest {
    private val space = KeyInput(Keys.SPACE, null, ctrl = true)

    @Test fun ctrlNExtendsRegionDownAndCtrlPBack() {
        val s = Session("ab|c\ndef\nghi")
        s.key(space)
        s.key(ctrl("n")); s.key(ctrl("n"))
        assertEquals("c\ndef\ngh", s.selected)
        s.key(ctrl("p"))
        assertEquals("c\nde", s.selected)
    }
}

/** Pretends every 5 characters wrap onto a new visual line (no newlines in the text). */
private class FiveWide(private val length: Int) : VisualLines {
    override fun moveVertical(pos: Int, dir: Int, goalX: Int?): Pair<Int, Int> {
        val x = goalX ?: (pos % 5)
        val to = pos + dir * 5
        return (if (to < 0 || to > length) pos else minOf(to - (to % 5) + x, length)) to x
    }
}

class EmacsVisualLinesTest {
    @Test fun ctrlNMovesByWrappedLineAndKeepsMark() {
        val text = "abcdefghijklmnopqrstuvwxy"
        val st0 = EmacsState(mark = 2)
        val r = EmacsKeyHandler.handle(
            st0, KeyInput("n", null, ctrl = true), EditorText(text, 2, 2, FiveWide(text.length)),
            FieldKind.BODY, noClip,
        )
        assertEquals(7, r.text.cursor)
        assertEquals(2, r.modeState.markAnchor())
        val r2 = EmacsKeyHandler.handle(
            r.modeState, KeyInput("n", null, ctrl = true), EditorText(text, 7, 7, FiveWide(text.length)),
            FieldKind.BODY, noClip,
        )
        assertEquals(12, r2.text.cursor)
        val back = EmacsKeyHandler.handle(
            r2.modeState, KeyInput("p", null, ctrl = true), EditorText(text, 12, 12, FiveWide(text.length)),
            FieldKind.BODY, noClip,
        )
        assertEquals(7, back.text.cursor)
    }
}

class EmacsPageTest {
    private val text = (0 until 20).joinToString("") { "abcde" } // 100 chars, 20 visual lines of 5
    private fun page(c: Char, pos: Int, vis: VisualLines?, field: FieldKind = FieldKind.BODY, t: String = text, st: ModeState = EmacsState(), sel: Int = pos) =
        EmacsKeyHandler.handle(
            st, if (c == 'v') KeyInput("v", null, ctrl = true) else KeyInput("v", 'v', alt = true),
            EditorText(t, sel, pos, vis), field, noClip,
        )

    private val vis = object : VisualLines {
        private val inner = FiveWide(text.length)
        override fun moveVertical(pos: Int, dir: Int, goalX: Int?) = inner.moveVertical(pos, dir, goalX)
        override val pageLines = 5
    }

    @Test fun downAndUpAPageKeepGoalColumn() {
        val r = page('v', 2, vis)
        assertEquals(17, r.text.cursor) // 3 lines of 5
        val back = EmacsKeyHandler.handle(
            r.modeState, KeyInput("v", 'v', alt = true), EditorText(text, 17, 17, vis), FieldKind.BODY, noClip,
        )
        assertEquals(2, back.text.cursor)
    }

    @Test fun lastPageGoesToEndAndFirstToStart() {
        assertEquals(100, page('v', 88, vis).text.cursor)
        val up = EmacsKeyHandler.handle(
            EmacsState(), KeyInput("v", 'v', alt = true), EditorText(text, 7, 7, vis), FieldKind.BODY, noClip,
        )
        assertEquals(0, up.text.cursor)
    }

    @Test fun activeMarkExtendsRegion() {
        val r = page('v', 2, vis, st = EmacsState(mark = 2))
        assertEquals(2, r.modeState.markAnchor())
        assertEquals(17, r.text.cursor)
    }

    @Test fun titleIsNoOp() {
        val r = page('v', 2, vis, FieldKind.TITLE)
        assertEquals(2, r.text.cursor)
        assertEquals(true, r.consumed)
    }

    @Test fun withoutLayoutMovesTwentyLogicalLines() {
        val t = (1..50).joinToString("\n") { "line$it" }
        val start = 2
        val r = page('v', start, null, t = t)
        val expectedLine = 20
        assertEquals(t.lines().take(expectedLine).sumOf { it.length + 1 } + 2, r.text.cursor)
        val end = page('v', t.length - 3, null, t = t)
        assertEquals(t.length, end.text.cursor)
        val up = EmacsKeyHandler.handle(
            EmacsState(), KeyInput("v", 'v', alt = true), EditorText(t, 2, 2, null), FieldKind.BODY, noClip,
        )
        assertEquals(0, up.text.cursor)
    }
}
