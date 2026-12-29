package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import scratchpad.shared.keys.ModeState
import scratchpad.shared.keys.NativeKeyHandler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the UI glue adds around the search keys: prompt text, lock keys, interruptions, mark and undo. */
class EmacsIsearchKeysTest {
    private fun Session.view() = state.searchView(text.text)!!
    private fun Session.searching() = (state as EmacsState).search != null
    private val enter = KeyInput(Keys.ENTER)

    @Test fun promptFollowsEmacsWording() {
        val s = Session("|abc abc")
        s.key(ctrl("s"))
        assertEquals("I-search: ", s.view().prompt)
        val r = Session("abc abc|")
        r.key(ctrl("r"))
        assertEquals("I-search backward: ", r.view().prompt)
        r.type("zz")
        assertEquals("Failing I-search backward: ", r.view().prompt)
        s.type("zz")
        assertEquals("Failing I-search: ", s.view().prompt)
        assertEquals("zz", s.view().failingPart)
    }

    @Test fun wrappedPrompt() {
        val s = Session("ab ab|")
        s.key(ctrl("r")); s.type("ab"); s.key(ctrl("r"))
        s.key(ctrl("r"))
        assertEquals("Failing I-search backward: ", s.view().prompt)
        s.key(ctrl("r"))
        assertEquals("Wrapped I-search backward: ", s.view().prompt)
    }

    @Test fun lockKeysDoNotEndTheSearch() {
        val s = Session("|abc")
        s.key(ctrl("s")); s.type("b")
        for (k in listOf("capslock", "numlock", "scrolllock", "shiftleft", "ctrlright")) {
            assertEquals(false, s.key(KeyInput(k)))
            assertTrue(s.searching(), k)
        }
    }

    @Test fun interruptedEndsSearchAndNothingElse() {
        val s = Session("|abc abc")
        s.key(ctrl(Keys.SPACE)); s.key(ctrl("s")); s.type("b")
        val before = s.state as EmacsState
        val after = EmacsKeyHandler.interrupted(before) as EmacsState
        assertNull(after.search)
        assertEquals(before.copy(search = null), after)
        assertEquals(0, after.mark)
    }

    @Test fun interruptedWithoutSearchKeepsTheSameState() {
        val st = EmacsState(mark = 3)
        assertTrue(EmacsKeyHandler.interrupted(st) === st)
        assertTrue(NativeKeyHandler.interrupted(ModeState.None) === ModeState.None)
    }

    @Test fun markSurvivesEnterAndCtrlGAndKillRunsToMatch() {
        val s = Session("|one two three")
        s.key(ctrl(Keys.SPACE)); s.key(ctrl("s")); s.type("two"); s.key(enter)
        assertEquals(0, s.state.markAnchor())
        s.key(ctrl("w"))
        assertEquals(" three", s.text.text)
        val g = Session("|one two")
        g.key(ctrl(Keys.SPACE)); g.key(ctrl("s")); g.type("two"); g.key(ctrl("g"))
        assertEquals(0, g.state.markAnchor())
    }

    @Test fun ctrlXCtrlSStartsNoSearch() {
        val s = Session("|abc")
        s.key(ctrl("x")); s.key(ctrl("s"))
        assertEquals(false, s.searching())
    }

    @Test fun ctrlSlashAfterSearchUndoesLastEdit() {
        val s = Session("|abc")
        s.key(ctrl("d"))
        s.key(ctrl("s")); s.type("c"); s.key(enter)
        s.key(ctrl("/"))
        assertEquals("abc", s.text.text)
    }

    @Test fun ctrlADuringSearchEndsItAndGoesToLineStart() {
        val s = Session("one\ntwo|")
        s.key(ctrl("r")); s.type("w")
        assertEquals(5, s.text.cursor)
        s.key(ctrl("a"))
        assertEquals(false, s.searching())
        assertEquals(4, s.text.cursor)
    }
}
