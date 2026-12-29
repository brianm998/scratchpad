package scratchpad.shared.keys.emacs

import scratchpad.shared.keys.KeyInput
import scratchpad.shared.keys.Keys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmacsIsearchHistoryTest {
    private val cs = ctrl("s")
    private val cr = ctrl("r")
    private fun Session.search() = (state as EmacsState).search!!

    @Test fun csCsRepeatsNewestSearch() {
        val s = Session("|ab foo ab")
        s.key(cs); s.type("foo"); s.key(KeyInput(Keys.ENTER))
        s.key(cs); s.key(cs)
        assertEquals("foo", s.search().string)
    }

    @Test fun csOnEmptyMemorySetsDirection() {
        val s = Session("|abc")
        s.key(cr)
        s.key(cs)
        assertTrue(s.search().forward)
        assertEquals("", s.search().string)
    }
}
