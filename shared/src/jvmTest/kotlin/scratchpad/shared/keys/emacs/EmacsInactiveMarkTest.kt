package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EmacsInactiveMarkTest {
    private val cs = ctrl("s")
    private val cr = ctrl("r")
    private val cg = ctrl("g")
    private val cx = ctrl("x")
    private val enter = KeyInput(Keys.ENTER)

    private fun Session.inactive() = (state as EmacsState).inactiveMark
    private fun Session.exchange() { key(cx); key(cx) }

    /** "|one two three": search for "two", ended by Enter: cursor 7, inactive mark 0. */
    private fun searched(start: String = "|one two three"): Session {
        val s = Session(start)
        s.key(cs); s.type("two"); s.key(enter)
        return s
    }

    @Test fun enterLeavesInactiveMarkAndExchangeHighlightsSpan() {
        val s = searched()
        assertEquals(0, s.inactive())
        assertNull(s.state.markAnchor())
        assertEquals("", s.selected)
        s.exchange()
        assertEquals("|one two three", s.shown)
        assertEquals("one two", s.selected)
        s.exchange()
        assertEquals("one two| three", s.shown)
    }

    @Test fun endedByAnotherCommandKey() {
        val s = Session("|one two three")
        s.key(cs); s.type("two"); s.key(ctrl("e"))
        assertEquals(0, s.inactive())
        s.exchange()
        assertEquals("|one two three", s.shown)
        assertEquals("one two three", s.selected)
    }

    @Test fun reverseSearch() {
        val s = Session("one two three|")
        s.key(cr); s.type("two"); s.key(enter)
        assertEquals(13, s.inactive())
        s.exchange()
        assertEquals("one two three|", s.shown)
        assertEquals("two three", s.selected)
    }

    @Test fun cancelWithCtrlGSetsNothing() {
        val s = Session("|one two three")
        s.key(cs); s.type("two"); s.key(cg); s.key(cg)
        assertNull(s.inactive())
        s.exchange()
        assertEquals("|one two three", s.shown)
        assertNull(s.state.markAnchor())
    }

    @Test fun searchEndingAtOriginSetsNothing() {
        val s = Session("|one two")
        s.key(cs); s.key(enter)
        assertNull(s.inactive())
    }

    @Test fun activeMarkIsKeptAcrossSearch() {
        val s = Session("|one two three")
        s.key(KeyInput(Keys.SPACE, null, ctrl = true))
        s.key(cs); s.type("two"); s.key(enter)
        assertNull(s.inactive())
        assertEquals(0, s.state.markAnchor())
        assertEquals("one two", s.selected)
    }

    @Test fun exchangeWithNoMarksDoesNothing() {
        val s = Session("a|b")
        s.exchange()
        assertEquals("a|b", s.shown)
        assertNull(s.state.markAnchor())
    }

    @Test fun activeMarkExchangeStillWorks() {
        val s = Session("|abc")
        s.key(KeyInput(Keys.SPACE, null, ctrl = true))
        s.key(ctrl("e"))
        s.exchange()
        assertEquals("|abc", s.shown)
        assertEquals(3, s.state.markAnchor())
    }

    @Test fun shiftOffsetCases() {
        // wholly before: shifted
        assertEquals(7, shiftOffset(5, "abcdefgh", "abXYcdefgh"))
        assertEquals(3, shiftOffset(5, "abcdefgh", "abcfgh").let { it })
        // wholly after: unchanged
        assertEquals(2, shiftOffset(2, "abcdefgh", "abcdefghXY"))
        assertEquals(2, shiftOffset(2, "abcdefgh", "abcdef"))
        // across: start of edit
        assertEquals(2, shiftOffset(4, "abcdefgh", "abgh"))
        assertEquals(2, shiftOffset(4, "abcdefgh", "abQQQQQQgh"))
        // within the text
        assertEquals(1, shiftOffset(8, "abcdefgh", "a"))
    }

    @Test fun externalTextChangesBeforeAfterAndAcross() {
        // origin 4 ("one |two three"), search "three"
        val s = Session("one |two three")
        s.key(cs); s.type("three"); s.key(enter)
        assertEquals(4, s.inactive())
        fun adj(new: String) = (EmacsKeyHandler.onTextChanged(s.state, s.text, EditorText(new, 0)) as EmacsState).inactiveMark
        assertEquals(6, adj("XXone two three"))   // inserted before
        assertEquals(3, adj("ne two three"))      // deleted before: shifted down by one
        assertEquals(4, adj("one two three!!"))   // inserted after
        assertEquals(4, adj("one two"))           // deleted after
        assertEquals(1, adj("o three"))           // deleted across: start of the edit
    }

    @Test fun handlerEditsKeepOffsetRight() {
        // origin 8 ("abc def |ghi"), search "ghi" ends at 11; inactive mark = 8
        fun fresh(): Session {
            val s = Session("abc def |ghi")
            s.key(cs); s.type("ghi"); s.key(enter)
            return s
        }
        // kill-line at 0 -> deletes everything after cursor... use C-a, C-k: edit before mark? C-a moves to 0.
        val a = fresh()
        a.key(ctrl("a")); a.key(ctrl("d"))        // delete 'a' before the mark
        assertEquals(7, a.inactive())
        val b = fresh()
        b.key(ctrl("a")); b.key(ctrl("k"))        // kill line covering the mark
        assertEquals(0, b.inactive())
        val c = fresh()
        c.key(ctrl("e")); c.key(ctrl("o"))        // insert newline after the mark
        assertEquals(8, c.inactive())
        val d = fresh()
        d.key(ctrl("e")); d.key(ctrl("/"))        // undo keeps it within the text
        assertEquals(8, d.inactive())
    }

    @Test fun undoKeepsOffsetWithinText() {
        val s = Session("|abcdef")
        s.key(ctrl("e")); s.key(ctrl("e"))
        s.type("XYZ")                       // text grows
        s.key(cr); s.type("Z"); s.key(enter) // inactive mark at end (9), cursor at 8
        assertEquals(9, s.inactive())
        s.key(ctrl("/"))                    // undo removes the typed text
        val m = s.inactive()!!
        assert(m in 0..s.text.text.length)
    }

    @Test fun clickOrFocusLossEndingSearchSetsInactiveMark() {
        val s = Session("|one two three")
        s.key(cs); s.type("two")
        s.state = EmacsKeyHandler.interrupted(s.state)
        assertEquals(0, s.inactive())
        assertNull(s.state.markAnchor())
    }

    @Test fun interruptedAtOriginOrWithActiveMarkSetsNothing() {
        val a = Session("|one two")
        a.key(cs)
        a.state = EmacsKeyHandler.interrupted(a.state)
        assertNull(a.inactive())
        val b = Session("|one two")
        b.key(KeyInput(Keys.SPACE, null, ctrl = true))
        b.key(cs); b.type("two")
        b.state = EmacsKeyHandler.interrupted(b.state)
        assertNull(b.inactive())
    }

    @Test fun killRegionAfterSearchKillsNothing() {
        val s = searched()
        s.key(ctrl("w"))
        assertEquals("one two| three", s.shown)
        assertEquals(0, s.inactive())
    }

    @Test fun typingAroundInactiveMark() {
        val s = Session("ab|cd ef")
        s.key(cs); s.type("ef"); s.key(enter)
        assertEquals(2, s.inactive())
        s.key(ctrl("a")); s.type("XY")
        assertEquals(4, s.inactive())
    }
}
