package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmacsSearchTest {
    private val cs = ctrl("s")
    private val cr = ctrl("r")
    private val bs = KeyInput(Keys.BACKSPACE)
    private val enter = KeyInput(Keys.ENTER)
    private val esc = KeyInput(Keys.ESCAPE)

    private fun Session.view() = state.searchView(text.text)
    private fun Session.searching() = (state as EmacsState).search != null

    @Test fun forwardPutsCursorAtMatchEnd() {
        val s = Session("|one two three two")
        s.key(cs); s.type("two")
        assertEquals("one two| three two", s.shown)
        assertEquals(4 until 7, s.view()!!.current)
        assertEquals(listOf(4 until 7, 14 until 17), s.view()!!.all)
        assertTrue(s.view()!!.forward)
    }

    @Test fun backwardPutsCursorAtMatchStart() {
        val s = Session("one two three two|")
        s.key(cr); s.type("two")
        assertEquals("one two three |two", s.shown)
        assertFalse(s.view()!!.forward)
    }

    @Test fun typingKeepsLongerMatchInSamePlace() {
        val s = Session("|ab abc abd")
        s.key(cs); s.type("a")
        assertEquals("a|b abc abd", s.shown)
        s.type("b"); assertEquals("ab| abc abd", s.shown)
        s.type(" a"); assertEquals("ab a|bc abd", s.shown)
        s.type("bc a"); assertEquals("ab abc a|bd", s.shown)
    }

    @Test fun backwardTypingKeepsLongerMatchInSamePlace() {
        val s = Session("abc abd|")
        s.key(cr); s.type("a"); assertEquals("abc |abd", s.shown)
        s.type("b"); assertEquals("abc |abd", s.shown)
        s.type("c"); assertEquals("|abc abd", s.shown)
    }

    @Test fun repeatForwardGoesToNextMatchWithoutOverlap() {
        val s = Session("|aaaa")
        s.key(cs); s.type("aa")
        assertEquals("aa|aa", s.shown)
        s.key(cs); assertEquals("aaaa|", s.shown)
        assertFalse(s.view()!!.failing)
    }

    @Test fun repeatBackward() {
        val s = Session("x ab ab ab|")
        s.key(cr); s.type("ab")
        assertEquals("x ab ab |ab", s.shown)
        s.key(cr); assertEquals("x ab |ab ab", s.shown)
        s.key(cr); assertEquals("x |ab ab ab", s.shown)
    }

    @Test fun directionChangeSearchesFromCursor() {
        val s = Session("|ab ab ab")
        s.key(cs); s.type("ab"); s.key(cs)
        assertEquals("ab ab| ab", s.shown)
        s.key(cr)
        assertEquals("ab |ab ab", s.shown)
        s.key(cr)
        assertEquals("|ab ab ab", s.shown)
        s.key(cs)
        assertEquals("ab| ab ab", s.shown)
    }

    @Test fun failingThenWrapping() {
        val s = Session("|ab x ab")
        s.key(cs); s.type("ab")
        assertEquals("ab| x ab", s.shown)
        s.key(cs); assertEquals("ab x ab|", s.shown)
        s.key(cs)
        var v = s.view()!!
        assertTrue(v.failing); assertFalse(v.wrapped)
        assertEquals("ab x ab|", s.shown)
        s.key(cs)
        v = s.view()!!
        assertFalse(v.failing); assertTrue(v.wrapped)
        assertEquals("ab| x ab", s.shown)
    }

    @Test fun failingThenWrappingBackward() {
        val s = Session("ab x ab|")
        s.key(cr); s.type("ab"); s.key(cr)
        assertEquals("|ab x ab", s.shown)
        s.key(cr)
        assertTrue(s.view()!!.failing)
        assertEquals("|ab x ab", s.shown)
        s.key(cr)
        assertTrue(s.view()!!.wrapped)
        assertEquals("ab x |ab", s.shown)
    }

    @Test fun noMatchFailsAndKeepsCursor() {
        val s = Session("abc|def")
        s.key(cs); s.type("abx")
        val v = s.view()!!
        assertTrue(v.failing)
        assertEquals("abc|def", s.shown)
        s.key(cs)
        assertEquals("abc|def", s.shown)
        assertTrue(s.view()!!.failing)
        assertFalse(s.view()!!.wrapped)
    }

    @Test fun failingPartIsSplitOff() {
        val s = Session("|abcdef")
        s.key(cs); s.type("cdx")
        val v = s.view()!!
        assertEquals("cd", v.matched)
        assertEquals("x", v.failingPart)
        assertTrue(v.failing)
        assertEquals("abcd|ef", s.shown)
    }

    @Test fun emptyStringRepeatsLastSearch() {
        val s = Session("|foo bar foo bar foo")
        s.key(cs); s.type("foo"); s.key(enter)
        assertFalse(s.searching())
        s.key(cs); s.key(cs)
        assertEquals("foo bar foo| bar foo", s.shown)
        assertEquals("foo", s.view()!!.matched)
    }

    @Test fun emptyStringRepeatsLastSearchBackward() {
        val s = Session("foo bar foo|")
        s.key(cs); s.type("bar"); s.key(esc)
        s.key(cr); s.key(cr)
        assertEquals("foo |bar foo", s.shown)
    }

    @Test fun emptyStringWithNoLastSearchDoesNothing() {
        val s = Session("a|bc")
        s.key(cs); s.key(cs)
        assertEquals("a|bc", s.shown)
        assertTrue(s.searching())
        assertEquals("", s.view()!!.matched)
        s.key(cr)
        assertEquals("a|bc", s.shown)
    }

    @Test fun lastSearchIsPerState() {
        val s = Session("|foo")
        assertNull((s.state as EmacsState).lastSearch)
        s.key(cs); s.type("fo"); s.key(enter)
        assertEquals("fo", (s.state as EmacsState).lastSearch)
    }

    @Test fun backspaceRemovesCharacter() {
        val s = Session("|ab abc")
        s.key(cs); s.type("abc")
        assertEquals("ab abc|", s.shown)
        s.key(bs); assertEquals("ab| abc", s.shown)
        assertEquals("ab", s.view()!!.matched)
        s.key(bs); s.key(bs); assertEquals("|ab abc", s.shown)
        assertTrue(s.searching())
        s.key(bs); assertEquals("|ab abc", s.shown)
        assertTrue(s.searching())
    }

    @Test fun backspaceUndoesRepeatMove() {
        val s = Session("|ab ab ab")
        s.key(cs); s.type("ab"); s.key(cs); s.key(cs)
        assertEquals("ab ab ab|", s.shown)
        s.key(bs); assertEquals("ab ab| ab", s.shown)
        assertEquals("ab", s.view()!!.matched)
        s.key(bs); assertEquals("ab| ab ab", s.shown)
        s.key(bs); assertEquals("a|b ab ab", s.shown)
        s.key(bs); assertEquals("|ab ab ab", s.shown)
    }

    @Test fun backspaceRestoresFailingAndWrapped() {
        val s = Session("|ab x")
        s.key(cs); s.type("ab")
        s.key(cs)
        assertTrue(s.view()!!.failing)
        assertEquals("ab| x", s.shown)
        s.key(cs)
        assertTrue(s.view()!!.wrapped)
        s.key(bs)
        assertTrue(s.view()!!.failing); assertFalse(s.view()!!.wrapped)
        assertEquals("ab| x", s.shown)
        s.key(bs)
        assertFalse(s.view()!!.failing)
    }

    @Test fun backspaceOverBackwardMove() {
        val s = Session("ab ab|")
        s.key(cr); s.type("ab"); s.key(cr)
        assertEquals("|ab ab", s.shown)
        s.key(bs); assertEquals("ab |ab", s.shown)
        assertFalse(s.view()!!.forward)
    }

    @Test fun enterEndsAtMatchAndInsertsNothing() {
        val s = Session("|one two")
        s.key(cs); s.type("tw")
        assertTrue(s.key(enter))
        assertFalse(s.searching())
        assertEquals("one tw|o", s.shown)
    }

    @Test fun enterOnEmptyStringJustEnds() {
        val s = Session("a|b")
        s.key(cs)
        assertTrue(s.key(enter))
        assertFalse(s.searching())
        assertEquals("a|b", s.shown)
        assertNull(s.state.searchView("ab"))
    }

    @Test fun escEndsAtMatch() {
        val s = Session("|one two")
        s.key(cs); s.type("tw")
        assertTrue(s.key(esc))
        assertFalse(s.searching())
        assertEquals("one tw|o", s.shown)
    }

    @Test fun ctrlGWhileFailingDropsFailingPart() {
        val s = Session("|abcdef")
        s.key(cs); s.type("cdx")
        s.key(ctrl("g"))
        assertTrue(s.searching())
        assertEquals("abcd|ef", s.shown)
        val v = s.view()!!
        assertEquals("cd", v.matched); assertEquals("", v.failingPart); assertFalse(v.failing)
    }

    @Test fun ctrlGSecondStageGoesBackToOrigin() {
        val s = Session("ab|cdef")
        s.key(cs); s.type("cdx")
        s.key(ctrl("g")); s.key(ctrl("g"))
        assertFalse(s.searching())
        assertEquals("ab|cdef", s.shown)
    }

    @Test fun ctrlGWhenNotFailingAbortsToOrigin() {
        val s = Session("ab|cdef")
        s.key(cs); s.type("ef")
        assertEquals("abcdef|", s.shown)
        s.key(ctrl("g"))
        assertFalse(s.searching())
        assertEquals("ab|cdef", s.shown)
    }

    @Test fun ctrlGAfterFailingRepeatGoesBackToLastMatch() {
        val s = Session("|ab x")
        s.key(cs); s.type("ab"); s.key(cs)
        assertTrue(s.view()!!.failing)
        s.key(ctrl("g"))
        assertTrue(s.searching())
        assertFalse(s.view()!!.failing)
        assertEquals("ab| x", s.shown)
    }

    @Test fun ctrlGBackwardAbortsToOrigin() {
        val s = Session("ab cd|")
        s.key(cr); s.type("ab")
        s.key(ctrl("g"))
        assertEquals("ab cd|", s.shown)
    }

    @Test fun otherKeyEndsSearchAndRunsAsUsual() {
        val s = Session("|one two three")
        s.key(cs); s.type("two")
        s.key(ctrl("a"))
        assertFalse(s.searching())
        assertEquals("|one two three", s.shown)

        s.key(cs); s.type("two"); s.key(meta("f"))
        assertEquals("one two three|", s.shown)
    }

    @Test fun metaFAfterSearchMovesByWordFromMatch() {
        val s = Session("|one two three four")
        s.key(cs); s.type("tw")
        s.key(meta("f"))
        assertEquals("one two| three four", s.shown)
    }

    @Test fun ctrlKAfterSearchKillsFromMatch() {
        val s = Session("|one two\nnext")
        s.key(cs); s.type("one")
        s.key(ctrl("k"))
        assertEquals("one|\nnext", s.shown)
        assertEquals(" two", s.clip.content)
    }

    @Test fun undoKeyAfterSearchRunsUndo() {
        val s = Session("|ab")
        s.type("x")
        s.key(cs); s.type("b")
        s.key(ctrl("/"))
        assertEquals("|ab", s.shown)
    }

    @Test fun unconsumedKeyStillReachesTextField() {
        val s = Session("|one two")
        s.key(cs); s.type("tw")
        val consumed = s.key(KeyInput(Keys.LEFT))
        assertFalse(consumed)
        assertFalse(s.searching())
        assertEquals("one tw|o", s.shown)
    }

    @Test fun unconsumedKeyWithMarkExtendsRegion() {
        val s = Session("|one two")
        s.key(ctrl(" ").copy(key = Keys.SPACE))
        s.key(cs); s.type("tw")
        assertEquals("one tw", s.selected)
        s.key(KeyInput(Keys.RIGHT))
        assertEquals("one two", s.selected)
    }

    @Test fun activeMarkStaysAndRegionExtends() {
        val s = Session("|one two three two")
        s.key(ctrl(" ").copy(key = Keys.SPACE))
        s.key(cs); s.type("two")
        assertEquals("one two", s.selected)
        s.key(cs)
        assertEquals("one two three two", s.selected)
        s.key(enter)
        assertEquals("one two three two", s.selected)
    }

    @Test fun mouseSelectionCollapsesToCursor() {
        val s = Session("one two")
        s.text = scratchpad.shared.keys.EditorText("one two", 0, 3)
        s.key(cs)
        assertFalse(s.text.hasSelection)
        assertEquals(3, s.text.cursor)
        assertNull(s.state.markAnchor())
    }

    @Test fun digitsAndMinusAreSearchedFor() {
        val s = Session("|a 12 b -3 c 12")
        s.key(cs); s.type("12")
        assertEquals("a 12| b -3 c 12", s.shown)
        s.type(" b -3")
        assertEquals("a 12 b -3| c 12", s.shown)
        assertEquals("12 b -3", s.view()!!.matched)
        s.key(KeyInput("-", '-')); // still searching, '-' is consumed as text
        assertTrue(s.view()!!.failing)
    }

    @Test fun digitAfterCtrlUStartsNoCountInSearch() {
        val s = Session("|a1b")
        s.key(cs)
        s.key(KeyInput("1", '1'))
        assertEquals("a1|b", s.shown)
        assertEquals("1", s.view()!!.matched)
    }

    @Test fun spaceIsMatchedLiterally() {
        val s = Session("|a  b a b")
        s.key(cs); s.key(KeyInput(Keys.SPACE, ' '))
        assertEquals("a | b a b", s.shown)
        s.key(KeyInput(Keys.SPACE, ' '))
        assertEquals("a  |b a b", s.shown)
        s.key(KeyInput(Keys.SPACE, ' '))
        assertTrue(s.view()!!.failing)
    }

    @Test fun spaceKeyWithoutCharIsASpace() {
        val s = Session("|a b")
        s.key(cs); s.key(KeyInput(Keys.SPACE))
        assertEquals("a |b", s.shown)
    }

    @Test fun caseIgnoredWithoutUpperCase() {
        val s = Session("|Foo FOO foo")
        s.key(cs); s.type("foo")
        assertEquals("Foo| FOO foo", s.shown)
        s.key(cs); assertEquals("Foo FOO| foo", s.shown)
        s.key(cs); assertEquals("Foo FOO foo|", s.shown)
    }

    @Test fun caseMatteredWithUpperCase() {
        val s = Session("|foo Foo FOO")
        s.key(cs); s.type("Fo")
        assertEquals("foo Fo|o FOO", s.shown)
        s.type("O")
        assertTrue(s.view()!!.failing)
    }

    @Test fun shiftedCharIsTyped() {
        val s = Session("|ab AB")
        s.key(cs); s.key(KeyInput("a", 'A', shift = true))
        assertEquals("ab A|B", s.shown)
    }

    @Test fun caseFoldingThatChangesLengthKeepsOffsets() {
        // 'İ' lower-cases to two chars; offsets must still index the original text.
        val s = Session("|İİ x İİ")
        s.key(cs); s.type("x")
        assertEquals("İİ x| İİ", s.shown)
        assertEquals(3 until 4, s.view()!!.current)
        val t = Session("|İİ x İİ")
        t.key(cs); t.type("İ"); t.key(cs); t.key(cs)
        assertEquals("İİ x İ|İ", t.shown)
    }

    @Test fun ctrlAltAndCmdCharsAreNotTyped() {
        val s = Session("|a b")
        s.key(cs)
        s.key(KeyInput("b", 'b', alt = true))
        assertFalse(s.searching())
    }

    @Test fun emptyFieldSearchFails() {
        val s = Session("")
        s.key(cs); s.type("a")
        assertTrue(s.view()!!.failing)
        assertEquals("|", s.shown)
        s.key(cs); s.key(cs)
        assertEquals("|", s.shown)
        s.key(enter)
        assertFalse(s.searching())
    }

    @Test fun titleField() {
        val s = Session("|my title here", field = FieldKind.TITLE)
        s.key(cs); s.type("tit")
        assertEquals("my tit|le here", s.shown)
        s.key(cs)
        assertTrue(s.view()!!.failing)
        s.key(cs)
        assertEquals("my tit|le here", s.shown)
        s.key(enter)
        assertFalse(s.searching())
    }

    @Test fun searchNeverChangesTextClipboardKillRingOrUndo() {
        val s = Session("|abc abc")
        s.clip.content = "clip"
        s.key(cs); s.type("bc"); s.key(cs); s.key(bs); s.key(cr); s.key(enter)
        assertEquals("abc abc", s.text.text)
        assertEquals("clip", s.clip.content)
        val st = s.state as EmacsState
        assertTrue(st.killRing.isEmpty())
        assertTrue(st.undo.pop() == null)
    }

    @Test fun searchThenUndoRevertsLastEditOnly() {
        val s = Session("hello|")
        s.type(" world")
        s.key(cr); s.type("hello")
        s.key(enter)
        s.key(ctrl("/"))
        assertEquals("hello", s.text.text)
    }

    @Test fun textChangeEndsSearch() {
        val s = Session("|abc")
        s.key(cs); s.type("b")
        val old = s.text
        val new = scratchpad.shared.keys.EditorText("abXc", 3)
        s.state = EmacsKeyHandler.onTextChanged(s.state, old, new)
        assertFalse(s.searching())
        assertEquals("b", (s.state as EmacsState).lastSearch)
    }

    @Test fun selectionOnlyChangeKeepsSearch() {
        val s = Session("|abc")
        s.key(cs); s.type("b")
        val old = s.text
        s.state = EmacsKeyHandler.onTextChanged(s.state, old, scratchpad.shared.keys.EditorText("abc", 0))
        assertTrue(s.searching())
    }

    @Test fun cmdKeyEndsSearchAndPassesThrough() {
        val s = Session("|abc")
        s.key(cs); s.type("b")
        val consumed = s.key(KeyInput("c", 'c', cmd = true))
        assertFalse(consumed)
        assertFalse(s.searching())
        assertNotNull(s.state)
    }

    @Test fun searchViewIsNullWhenNotSearching() {
        assertNull(EmacsState().searchView("abc"))
    }
}
