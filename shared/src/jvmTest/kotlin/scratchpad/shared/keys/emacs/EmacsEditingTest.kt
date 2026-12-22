package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.*
import kotlin.test.*

class EmacsEditingTest {
    private fun check(before: String, input: KeyInput, after: String) {
        val (out, r) = run(before, input)
        assertEquals(after, out)
        assertTrue(r.consumed)
    }

    private fun clip(r: KeyResult) = r.effects.filterIsInstance<KeyEffect.WriteClipboard>().single().text

    @Test fun ctrlD() = check("a|bc", ctrl("d"), "a|c")
    @Test fun ctrlDAtEnd() = check("abc|", ctrl("d"), "abc|")
    @Test fun metaD() {
        val (out, r) = run("a|bc def", meta("d"))
        assertEquals("a| def", out)
        assertEquals("bc", clip(r))
    }
    @Test fun metaBackspace() {
        val (out, r) = run("abc de|f", KeyInput(Keys.BACKSPACE, null, alt = true))
        assertEquals("abc |f", out)
        assertEquals("de", clip(r))
    }
    @Test fun ctrlKToEol() {
        val (out, r) = run("a|bc\ndef", ctrl("k"))
        assertEquals("a|\ndef", out)
        assertEquals("bc", clip(r))
    }
    @Test fun ctrlKAtEolKillsNewline() {
        val (out, r) = run("abc|\ndef", ctrl("k"))
        assertEquals("abc|def", out)
        assertEquals("\n", clip(r))
    }
    @Test fun consecutiveCtrlKAppends() {
        val (o1, r1) = run("a|bc\ndef", ctrl("k"))
        val (o2, r2) = run(o1, ctrl("k"), state = r1.modeState)
        assertEquals("a|def", o2)
        assertEquals("bc\n", clip(r2))
        val (o3, r3) = run(o2, ctrl("k"), state = r2.modeState)
        assertEquals("a|", o3)
        assertEquals("bc\ndef", clip(r3))
    }
    @Test fun otherKeyResetsKill() {
        val (o1, r1) = run("a|bc\ndef", ctrl("k"))
        val (o2, r2) = run(o1, ctrl("f"), state = r1.modeState)
        val (_, r3) = run(o2, ctrl("k"), state = r2.modeState)
        assertEquals("def", clip(r3))
    }
    @Test fun ctrlTMid() = check("a|bc", ctrl("t"), "ba|c")
    @Test fun ctrlTAtEnd() = check("abc|", ctrl("t"), "acb|")
    @Test fun ctrlTAtEol() = check("abc|\nx", ctrl("t"), "acb|\nx")
    @Test fun ctrlTAtStart() = check("|abc", ctrl("t"), "|abc")
    @Test fun metaU() = check("|foo bar", meta("u"), "FOO| bar")
    @Test fun metaL() = check("|FOO bar", meta("l"), "foo| bar")
    @Test fun metaC() = check("|fOO bar", meta("c"), "Foo| bar")
    @Test fun metaCApostrophe() = check("|don't go", meta("c"), "Don't| go")
    @Test fun metaDApostrophe() {
        val (out, r) = run("|don't go", meta("d"))
        assertEquals("| go", out)
        assertEquals("don't", clip(r))
    }
    @Test fun metaBackspaceApostrophe() {
        val (out, r) = run("go don't|", KeyInput(Keys.BACKSPACE, null, alt = true))
        assertEquals("go |", out)
        assertEquals("don't", clip(r))
    }

    private val shiftEnter = KeyInput(Keys.ENTER, null, shift = true)

    @Test fun shiftEnter() = check("a|bc", shiftEnter, "a\n|bc")
    @Test fun shiftEnterReplacesSelection() {
        val r = EmacsKeyHandler.handle(EmacsState(), shiftEnter, EditorText("abcd", 1, 3), FieldKind.BODY, noClip)
        assertTrue(r.consumed)
        assertEquals("a\nd", r.text.text)
        assertEquals(2, r.text.cursor)
    }
    @Test fun shiftEnterInTitle() {
        val (out, r) = run("a|bc", shiftEnter, FieldKind.TITLE)
        assertEquals("a|bc", out)
        assertFalse(r.consumed)
    }
    @Test fun undoAfterShiftEnter() {
        val (o1, r1) = run("a|bc", shiftEnter)
        val (o2, _) = run(o1, ctrl("/"), state = r1.modeState)
        assertEquals("a|bc", o2)
    }
    @Test fun plainEnterAndShiftBackspaceLeftToTheField() {
        for (input in listOf(KeyInput(Keys.ENTER), KeyInput(Keys.BACKSPACE), KeyInput(Keys.BACKSPACE, shift = true))) {
            val (out, r) = run("a|bc", input)
            assertEquals("a|bc", out)
            assertFalse(r.consumed)
        }
    }
}
