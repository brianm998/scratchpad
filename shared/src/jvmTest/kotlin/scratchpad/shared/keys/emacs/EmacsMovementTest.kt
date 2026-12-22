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

    private val metaBrace = KeyInput("]", '}', alt = true, shift = true)
    private val metaOpenBrace = KeyInput("[", '{', alt = true, shift = true)

    @Test fun paragraphForwardMid() = check("on|e\ntwo\n\nthree", metaBrace, "one\ntwo|\n\nthree")
    @Test fun paragraphForwardAtBoundaryGoesToNext() = check("one|\n\nthree\n\nfour", metaBrace, "one\n\nthree|\n\nfour")
    @Test fun paragraphForwardSeveralBlankLines() = check("one|\n\n\n\nthree\n\nfour", metaBrace, "one\n\n\n\nthree|\n\nfour")
    @Test fun paragraphForwardLast() = check("one\n\nth|ree", metaBrace, "one\n\nthree|")
    @Test fun paragraphForwardEmpty() = check("|", metaBrace, "|")
    @Test fun paragraphBackwardMid() = check("one\n\nthr|ee", metaOpenBrace, "one\n\n|three")
    @Test fun paragraphBackwardAtStartGoesToPrevious() = check("one\n\n|three", metaOpenBrace, "|one\n\nthree")
    @Test fun paragraphBackwardSeveralBlankLines() = check("one\n\n\n\n|three", metaOpenBrace, "|one\n\n\n\nthree")
    @Test fun paragraphBackwardFirst() = check("on|e\ntwo", metaOpenBrace, "|one\ntwo")
    @Test fun paragraphBackwardEmpty() = check("|", metaOpenBrace, "|")
    @Test fun paragraphForwardExtendsRegion() {
        val s = Session("o|ne\n\nthree")
        s.key(KeyInput(Keys.SPACE, null, ctrl = true))
        s.key(metaBrace)
        assertEquals("ne", s.selected)
    }
    @Test fun paragraphBackwardExtendsRegion() {
        val s = Session("one\n\nth|ree")
        s.key(KeyInput(Keys.SPACE, null, ctrl = true))
        s.key(metaOpenBrace)
        assertEquals("th", s.selected)
    }

    @Test fun sentenceForwardMid() = check("One. Tw|o three. Four.", meta("e"), "One. Two three.| Four.")
    @Test fun sentenceForwardAtEndGoesToNext() = check("One. Two.| Three.", meta("e"), "One. Two. Three.|")
    @Test fun sentenceForwardQuoteSentence() = check("|\"Hi.\" He said. Ok.", meta("e"), "\"Hi.\"| He said. Ok.")
    @Test fun sentenceForwardShortSentence() = check("|Hi. He said", meta("e"), "Hi.| He said")
    @Test fun sentenceForwardQuestion() = check("Why| now? Yes.", meta("e"), "Why now?| Yes.")
    @Test fun sentenceForwardBang() = check("Stop| it! Go.", meta("e"), "Stop it!| Go.")
    @Test fun sentenceForwardParen() = check("(See x.)| Next. Y", meta("e"), "(See x.) Next.| Y")
    @Test fun sentenceForwardDecimalNotEnd() = check("|Pi is 3.14 ok. Z", meta("e"), "Pi is 3.14 ok.| Z")
    @Test fun sentenceForwardParagraphBreak() = check("on|e\n\ntwo. Three", meta("e"), "one|\n\ntwo. Three")
    @Test fun sentenceForwardAtTextEnd() = check("One. Two|", meta("e"), "One. Two|")
    @Test fun sentenceForwardNoPunctuation() = check("ab|c", meta("e"), "abc|")
    @Test fun sentenceForwardEmpty() = check("|", meta("e"), "|")
    @Test fun sentenceBackwardMid() = check("One. Two th|ree. Four.", meta("a"), "One. |Two three. Four.")
    @Test fun sentenceBackwardAtStartGoesToPrevious() = check("One. Two. |Three.", meta("a"), "One. |Two. Three.")
    @Test fun sentenceBackwardFirst() = check("One. Tw|o.", meta("a"), "One. |Two.")
    @Test fun sentenceBackwardToTextStart() = check("On|e. Two.", meta("a"), "|One. Two.")
    @Test fun sentenceBackwardAtTextStart() = check("|One.", meta("a"), "|One.")
    @Test fun sentenceBackwardQuote() = check("\"Hi.\" He sa|id.", meta("a"), "\"Hi.\" |He said.")
    @Test fun sentenceBackwardQuestionBang() = check("Why? Stop! Go| on", meta("a"), "Why? Stop! |Go on")
    @Test fun sentenceBackwardParagraphBreak() = check("one\n\ntw|o", meta("a"), "one\n\n|two")
    @Test fun sentenceBackwardFromParagraphStart() = check("one\n\n|two", meta("a"), "|one\n\ntwo")
    @Test fun sentenceBackwardEmpty() = check("|", meta("a"), "|")
    @Test fun sentenceForwardExtendsRegion() {
        val s = Session("o|ne. Two.")
        s.key(KeyInput(Keys.SPACE, null, ctrl = true))
        s.key(meta("e"))
        assertEquals("ne.", s.selected)
    }
    @Test fun sentenceBackwardExtendsRegion() {
        val s = Session("One. Tw|o.")
        s.key(KeyInput(Keys.SPACE, null, ctrl = true))
        s.key(meta("a"))
        assertEquals("Tw", s.selected)
    }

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

    @Test fun backToIndentation() = check("    ab|c", meta("m"), "    |abc")
    @Test fun backToIndentationTabs() = check("\t \tabc|", meta("m"), "\t \t|abc")
    @Test fun backToIndentationUnindented() = check("ab|c", meta("m"), "|abc")
    @Test fun backToIndentationBlank() = check("  | ", meta("m"), "   |")
    @Test fun backToIndentationEmpty() = check("|", meta("m"), "|")
    @Test fun backToIndentationAlreadyPast() = check("  a|bc", meta("m"), "  |abc")
    @Test fun backToIndentationBeforeIndent() = check("| a", meta("m"), " |a")
    @Test fun backToIndentationMultiline() = check("  one\n    tw|o\n  three", meta("m"), "  one\n    |two\n  three")
    @Test fun backToIndentationFirstOfSeveral() = check("  o|ne\n    two", meta("m"), "  |one\n    two")
    @Test fun backToIndentationKeepsMark() {
        val (out, r) = run("  ab|c", meta("m"), state = EmacsState(mark = 0))
        assertEquals("  |abc", out)
        assertEquals(0, r.modeState.markAnchor())
    }
}

class EmacsArrowClusterTest {
    private val withMark = EmacsState(mark = 0)

    private fun check(before: String, input: KeyInput, after: String) {
        val (out, r) = run(before, input)
        assertEquals(after, out)
        assertTrue(r.consumed)
    }

    @Test fun metaArrowsMoveByWord() {
        check("foo ba|r baz", meta(Keys.LEFT), "foo |bar baz")
        check("foo ba|r baz", meta(Keys.RIGHT), "foo bar| baz")
    }

    @Test fun ctrlArrowsMoveByWord() {
        check("foo ba|r baz", ctrl(Keys.LEFT), "foo |bar baz")
        check("foo ba|r baz", ctrl(Keys.RIGHT), "foo bar| baz")
    }

    @Test fun metaWordMovesStopOnlyAtWhiteSpace() {
        for (f in listOf("f", Keys.RIGHT)) check("|foo-bar baz", meta(f), "foo-bar| baz")
        for (b in listOf("b", Keys.LEFT)) {
            check("foo-bar baz|", meta(b), "foo-bar |baz")
            check("foo-bar |baz", meta(b), "|foo-bar baz")
        }
    }

    @Test fun metaWordMovesTakeACount() {
        val three = EmacsState(count = 3, countDigits = true)
        assertEquals("a.b c-d e,f| g", run("|a.b c-d e,f g", meta("f"), state = three).first)
        assertEquals("a |b.c d-e f,g", run("a b.c d-e f,g|", meta("b"), state = three).first)
    }

    @Test fun otherWordKeysStillStopAtPunctuation() {
        check("|foo-bar", ctrl(Keys.RIGHT), "foo|-bar")
        check("foo-bar|", ctrl(Keys.LEFT), "foo-|bar")
        check("|foo-bar", meta("d"), "|-bar")
        check("foo-bar|", meta(Keys.BACKSPACE), "foo-|")
        check("|foo-bar", meta("u"), "FOO|-bar")
        check("|foo-bar", meta("l"), "foo|-bar")
        check("|foo-bar", meta("c"), "Foo|-bar")
        check("foo|-bar", meta("t"), "bar-foo|")
    }

    @Test fun markWordStillStopsAtPunctuation() {
        val s = Session("|foo-bar")
        s.key(KeyInput("2", '@', alt = true, shift = true))
        assertEquals("foo", s.selected)
    }

    @Test fun wordArrowsAgreeWithMetaFB() {
        val s = "a.b, (foo-bar) 'baz'"
        for (i in 0..s.length) {
            val t = s.substring(0, i) + "|" + s.substring(i)
            assertEquals(run(t, meta("b")).first, run(t, meta(Keys.LEFT)).first)
            assertEquals(run(t, meta("f")).first, run(t, meta(Keys.RIGHT)).first)
        }
    }

    @Test fun ctrlHomeEnd() {
        check("ab\nc|d\nef", ctrl(Keys.HOME), "|ab\ncd\nef")
        check("ab\nc|d\nef", ctrl(Keys.END), "ab\ncd\nef|")
    }

    @Test fun plainArrowsNativeWithoutMark() {
        for (k in listOf(Keys.LEFT, Keys.RIGHT, Keys.UP, Keys.DOWN, Keys.HOME, Keys.END)) {
            val (t, r) = run("ab|c", KeyInput(k))
            assertEquals("ab|c", t)
            assertEquals(false, r.consumed)
        }
    }

    @Test fun plainArrowsWithMarkMoveAndKeepMark() {
        val (t, r) = run("ab|c", KeyInput(Keys.LEFT), state = withMark)
        assertEquals("a|bc", t)
        assertEquals(true, r.consumed)
        assertEquals(0, (r.modeState as EmacsState).mark)
        assertEquals("abc|", run("ab|c", KeyInput(Keys.RIGHT), state = withMark).first)
        assertEquals("abc|", run("a|bc", KeyInput(Keys.END), state = withMark).first)
        assertEquals("|abc", run("a|bc", KeyInput(Keys.HOME), state = withMark).first)
        assertEquals("ab|c", run("a|bc", KeyInput(Keys.RIGHT), state = withMark).first)
        assertEquals("ab\nc|d", run("a|b\ncd", KeyInput(Keys.DOWN), state = withMark).first)
        assertEquals("a|b\ncd", run("ab\nc|d", KeyInput(Keys.UP), state = withMark).first)
    }

    @Test fun shiftArrowsStayNativeWithMark() {
        val (_, r) = run("ab|c", KeyInput(Keys.LEFT, shift = true), state = withMark)
        assertEquals(false, r.consumed)
    }

    @Test fun upDownInTitleAreNoOpWithMark() {
        val (t, r) = run("ab|c", KeyInput(Keys.DOWN), FieldKind.TITLE, withMark)
        assertEquals("ab|c", t)
        assertEquals(true, r.consumed)
    }
}
