package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.KeyEffect
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmacsIsearchHistoryTest {
    private val cs = ctrl("s")
    private val cr = ctrl("r")
    private val enter = KeyInput(Keys.ENTER)
    private val bs = KeyInput(Keys.BACKSPACE)

    /** A session whose text carries the shared history, like the UI supplies it. */
    private fun session(start: String, history: List<String>): Session = Session(start).also { it.recent = history }

    private var Session.recent: List<String>
        get() = text.recentSearches
        set(v) { text = text.copy(recentSearches = v) }

    private fun Session.query() = (state as EmacsState).search!!.string
    private fun Session.forward() = (state as EmacsState).search!!.forward
    private fun Session.effects(input: KeyInput): List<KeyEffect> {
        val r = EmacsKeyHandler.handle(state, input, text, field, clip)
        state = r.modeState
        text = r.text
        return r.effects
    }

    @Test fun csCsRepeatsNewest() {
        val s = session("|ab foo ab", listOf("foo", "ab"))
        s.key(cs); s.key(cs)
        assertEquals("foo", s.query())
        assertTrue(s.forward())
        assertEquals("ab foo|", s.shown.substringBefore(" ab"))
    }

    @Test fun crCrSearchesBackward() {
        val s = session("ab foo ab|", listOf("ab"))
        s.key(cr); s.key(cr)
        assertEquals("ab", s.query())
        assertFalse(s.forward())
        assertEquals("ab foo |ab", s.shown)
    }

    @Test fun csCrSwitchesDirectionWithHistory() {
        val s = session("ab foo| ab", listOf("ab"))
        s.key(cs); s.key(cr)
        assertEquals("ab", s.query())
        assertFalse(s.forward())
        assertEquals("|ab foo ab", s.shown)
    }

    @Test fun withoutHistoryOnlyDirectionChanges() {
        val s = session("a|b", emptyList())
        s.key(cs); s.key(cs)
        assertEquals("", s.query())
        assertTrue(s.forward())
        s.key(cr)
        assertEquals("", s.query())
        assertFalse(s.forward())
        assertEquals("a|b", s.shown)
        s.key(cs)
        assertTrue(s.forward())
    }

    @Test fun mpMnWalkSeveralEntriesAndStopAtEnds() {
        val s = session("|one two three", listOf("three", "two", "one"))
        s.key(cs)
        s.key(meta("n")); assertEquals("", s.query())
        s.key(meta("p")); assertEquals("three", s.query()); assertEquals("one two three|", s.shown)
        s.key(meta("p")); assertEquals("two", s.query()); assertEquals("one two|", s.shown.substringBefore(" three"))
        s.key(meta("p")); assertEquals("one", s.query()); assertEquals("one|", s.shown.substringBefore(" two"))
        s.key(meta("p")); assertEquals("one", s.query())
        s.key(meta("n")); assertEquals("two", s.query())
        s.key(meta("n")); s.key(meta("n")); assertEquals("three", s.query())
        s.key(meta("n")); assertEquals("three", s.query())
    }

    @Test fun backspaceUndoesOneRecall() {
        val s = session("|one two", listOf("two", "one"))
        s.key(cs)
        s.key(meta("p")); s.key(meta("p"))
        assertEquals("one", s.query())
        s.key(bs); assertEquals("two", s.query())
        s.key(bs); assertEquals("", s.query())
    }

    @Test fun csCsRecallIsOneStepToo() {
        val s = session("|foo", listOf("foo"))
        s.key(cs); s.key(cs)
        s.key(bs)
        assertEquals("", s.query())
    }

    @Test fun enterAndEscapeEmitRememberSearch() {
        for (end in listOf(enter, KeyInput(Keys.ESCAPE))) {
            val s = Session("|abc")
            s.key(cs); s.type("b")
            assertEquals(listOf<KeyEffect>(KeyEffect.RememberSearch("b")), s.effects(end))
        }
    }

    @Test fun ctrlGEndingTheSearchEmitsButFailingCtrlGDoesNot() {
        val s = Session("|abc")
        s.key(cs); s.type("bz")
        assertEquals(emptyList(), s.effects(ctrl("g")))
        assertEquals(listOf<KeyEffect>(KeyEffect.RememberSearch("b")), s.effects(ctrl("g")))
    }

    @Test fun otherKeyEndingTheSearchEmitsAndRunsAsUsual() {
        val s = Session("|abc")
        s.key(cs); s.type("b")
        assertEquals(listOf<KeyEffect>(KeyEffect.RememberSearch("b")), s.effects(ctrl("e")))
        assertEquals("abc|", s.shown)
    }

    @Test fun emptyQueryEmitsNothing() {
        val s = Session("|abc")
        s.key(cs)
        assertEquals(emptyList(), s.effects(enter))
        s.key(cs)
        assertEquals(emptyList(), s.effects(ctrl("g")))
    }

    @Test fun mpAndMnOutsideSearchAreUnchanged() {
        val a = run("one two|", meta("p"), state = EmacsState())
        val b = Session("one two|").also { it.recent = listOf("x") }
        val before = b.text
        b.key(meta("p"))
        assertEquals(a.second.text.text, b.text.text)
        assertEquals(before.text, b.text.text)
    }

    @Test fun fieldOwnSearchesStillRecallWithoutSharedList() {
        val s = Session("|ab ab")
        s.key(cs); s.type("ab"); s.key(enter)
        s.key(cs); s.key(cs)
        assertEquals("ab", s.query())
    }

    @Test fun editorTextCopyKeepsRecentSearches() {
        assertEquals(listOf("x"), EditorText("a", 0, 0, null, listOf("x")).copy(selectionStart = 1, selectionEnd = 1).recentSearches)
    }
}
