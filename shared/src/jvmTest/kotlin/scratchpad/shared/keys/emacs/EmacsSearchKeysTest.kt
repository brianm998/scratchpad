package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmacsSearchKeysTest {
    private val cs = ctrl("s")
    private val cr = ctrl("r")
    private val cw = ctrl("w")
    private val cy = ctrl("y")
    private val bs = KeyInput(Keys.BACKSPACE)
    private val enter = KeyInput(Keys.ENTER)

    private fun Session.sr() = (state as EmacsState).search!!
    private fun Session.str() = sr().string
    private fun Session.searches() = (state as EmacsState).searches

    @Test fun cwAddsRestOfWordThenWordByWord() {
        val s = Session("|foo bar baz")
        s.key(cs); s.type("f")
        s.key(cw); assertEquals("foo", s.str()); assertEquals("foo| bar baz", s.shown)
        s.key(cw); assertEquals("foo ", s.str()) // next char is a space: one char
    }

    @Test fun cwGrowsWordByWordForward() {
        val s = Session("|aa bb cc aa bb cc")
        s.key(cs); s.type("a")
        s.key(cw); assertEquals("aa", s.str())
        s.key(cw); assertEquals("aa ", s.str())
        s.key(cw); assertEquals("aa bb", s.str())
        s.key(cw); assertEquals("aa bb ", s.str())
        s.key(cw); assertEquals("aa bb cc", s.str())
        assertEquals("aa bb cc| aa bb cc", s.shown)
    }

    @Test fun cwGrowsWordByWordBackward() {
        val s = Session("aa bb cc aa bb cc|")
        s.key(cr); s.type("aa")
        assertEquals("aa bb cc |aa bb cc", s.shown)
        s.key(cw); assertEquals("aa ", s.str())
        s.key(cw); assertEquals("aa bb", s.str())
        assertEquals("aa bb cc |aa bb cc", s.shown)
    }

    @Test fun cwBeforeMatchStartsAtCursor() {
        val s = Session("x |foo bar")
        s.key(cs); s.key(cw)
        assertEquals("foo", s.str())
        assertEquals("x foo| bar", s.shown)
    }

    @Test fun cwAtEndDoesNothing() {
        val s = Session("ab|")
        s.key(cs); s.key(cw)
        assertEquals("", s.str())
        assertEquals("ab|", s.shown)
    }

    @Test fun cwBackspaceUndoesOneStep() {
        val s = Session("|foo bar")
        s.key(cs); s.type("f"); s.key(cw); s.key(bs)
        assertEquals("f", s.str())
        assertEquals("f|oo bar", s.shown)
    }

    @Test fun cwLowerCasesWhenIgnoringCase() {
        val s = Session("|Foo foo")
        s.key(cs); s.key(cw)
        assertEquals("foo", s.str())
        assertEquals("Foo|", s.shown.substringBefore(" "))
        assertTrue(s.sr().folding)
    }

    @Test fun cwKeepsCaseWhenSearchIsSensitive() {
        val s = Session("|xFoo Foo")
        s.key(cs); s.type("F"); s.key(cw)
        assertEquals("Foo", s.str())
    }

    @Test fun cyAddsClipboard() {
        val s = Session("|one two three")
        s.clip.content = "TWO"
        s.key(cs); s.key(cy)
        assertEquals("two", s.str())
        assertEquals("one two| three", s.shown)
        s.key(bs); assertEquals("", s.str())
    }

    @Test fun cyKeepsCaseWhenSensitive() {
        val s = Session("|aB Cd")
        s.clip.content = " C"
        s.key(cs); s.type("B"); s.key(cy)
        assertEquals("B C", s.str())
    }

    @Test fun cyEmptyClipboardDoesNothing() {
        val s = Session("|abc")
        s.key(cs); s.type("a")
        s.clip.content = ""
        s.key(cy); assertEquals("a", s.str())
        s.clip.content = null
        s.key(cy); assertEquals("a", s.str())
        assertTrue((s.state as EmacsState).search != null)
    }

    @Test fun mcTogglesCase() {
        val s = Session("|foo Foo")
        s.key(cs); s.type("foo")
        assertEquals("foo| Foo", s.shown)
        s.key(meta("c"))
        assertEquals(false, s.sr().folding)
        s.key(cs)
        assertEquals("foo| Foo", s.shown) // exact: Foo no longer matches, so it fails
        assertTrue(s.sr().failing)
        s.key(meta("c"))
        assertTrue(s.sr().folding)
    }

    @Test fun mcOverridesUpperCaseRuleAndBackspaceUndoes() {
        val s = Session("|Foo foo")
        s.key(cs); s.type("Foo")
        s.key(cs)
        assertTrue(s.sr().failing) // sensitive: no second match
        s.key(bs)
        s.key(meta("c"))
        assertTrue(s.sr().folding)
        s.key(cs)
        assertEquals("Foo foo|", s.shown)
        s.key(bs); s.key(bs)
        assertEquals(null, s.sr().caseFold)
        assertEquals("Foo|", s.shown.substringBefore(" "))
    }

    @Test fun mcWithEmptyStringStillSwitches() {
        val s = Session("|Foo")
        s.key(cs); s.key(meta("c"))
        assertEquals(false, s.sr().folding)
        s.type("f")
        assertTrue(s.sr().failing)
    }

    @Test fun mpAndMnWalkTheList() {
        val s = Session("|alpha beta gamma")
        for (q in listOf("alpha", "beta", "gamma")) {
            s.key(cs); s.type(q); s.key(enter)
            s.text = scratchpad.shared.keys.EditorText(s.text.text, 0)
        }
        assertEquals(listOf("gamma", "beta", "alpha"), s.searches())
        s.key(cs); s.key(meta("n"))
        assertEquals("", s.str())
        s.key(meta("p")); assertEquals("gamma", s.str()); assertEquals("alpha beta gamma|", s.shown)
        s.key(meta("p")); assertEquals("beta", s.str()); assertEquals("alpha beta|", s.shown.substringBefore(" gamma"))
        s.key(meta("p")); assertEquals("alpha", s.str())
        s.key(meta("p")); assertEquals("alpha", s.str())
        s.key(meta("n")); assertEquals("beta", s.str())
        s.key(bs); assertEquals("alpha", s.str())
        s.key(meta("n")); s.key(meta("n")); s.key(meta("n"))
        assertEquals("gamma", s.str())
        s.key(meta("n")); assertEquals("gamma", s.str())
    }

    @Test fun mpWithEmptyListDoesNothing() {
        val s = Session("|abc")
        s.key(cs); s.key(meta("p"))
        assertEquals("", s.str())
        assertEquals("|abc", s.shown)
    }

    @Test fun listIsNewestFirstWithoutDuplicatesAndCapped() {
        val s = Session("|x")
        for (i in 1..20) { s.key(cs); s.type("q$i"); s.key(enter) }
        s.key(cs); s.type("q5"); s.key(enter)
        val l = s.searches()
        assertEquals(16, l.size)
        assertEquals("q5", l[0])
        assertEquals(1, l.count { it == "q5" })
        assertEquals("q20", l[1])
    }

    @Test fun cancelToOriginDoesNotSave() {
        val s = Session("|abc")
        s.key(cs); s.type("b"); s.key(ctrl("g"))
        assertEquals(emptyList(), s.searches())
    }

    @Test fun csCsUsesNewest() {
        val s = Session("|ab ba")
        s.key(cs); s.type("a"); s.key(enter)
        s.key(cs); s.type("b"); s.key(enter)
        s.text = scratchpad.shared.keys.EditorText(s.text.text, 0)
        s.key(cs); s.key(cs)
        assertEquals("b", s.str())
    }

    @Test fun keysDoNotTouchTextKillRingOrUndo() {
        val s = Session("|foo bar")
        s.clip.content = "bar"
        val before = s.state as EmacsState
        s.key(cs); s.key(cw); s.key(cy); s.key(meta("c")); s.key(meta("p")); s.key(meta("n"))
        val after = s.state as EmacsState
        assertEquals("foo bar", s.text.text)
        assertEquals(before.killRing, after.killRing)
        assertEquals(before.undo, after.undo)
        assertEquals("bar", s.clip.content)
    }

    @Test fun outsideSearchKeysKeepMeaning() {
        assertEquals("foo Bar|", run("foo |bar", meta("c")).first)
        assertEquals("foo |bar", run("foo |bar", meta("p")).first)
        assertEquals("foo |bar", run("foo |bar", meta("n")).first)
    }
}
