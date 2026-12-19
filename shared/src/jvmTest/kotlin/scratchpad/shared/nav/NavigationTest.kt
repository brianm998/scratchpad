package scratchpad.shared.nav

import scratchpad.shared.data.DatabaseFactory
import scratchpad.shared.model.Priority
import kotlin.test.*

class NavigationTest {
    private fun e(id: Long) = NavEntry(Screen.EDIT, projectIds = listOf(1), itemId = id)

    @Test fun pushBackForward() {
        val h = NavigationHistory()
        assertNull(h.current); assertFalse(h.canGoBack)
        h.navigate(e(1)); h.navigate(e(2)); h.navigate(e(2))
        assertEquals(2, h.entries.size)
        assertTrue(h.canGoBack); assertFalse(h.canGoForward)
        assertEquals(e(1), h.back()); assertTrue(h.canGoForward)
        assertNull(h.back())
        assertEquals(e(2), h.forward())
    }

    @Test fun navigateAfterBackDropsForward() {
        val h = NavigationHistory()
        h.navigate(e(1)); h.navigate(e(2)); h.navigate(e(3))
        h.back(); h.back()
        h.navigate(e(9))
        assertEquals(listOf(e(1), e(9)), h.entries)
        assertFalse(h.canGoForward)
    }

    @Test fun capDropsOldest() {
        val h = NavigationHistory()
        for (i in 1L..250L) h.navigate(e(i))
        assertEquals(200, h.entries.size)
        assertEquals(e(51), h.entries.first())
        assertEquals(e(250), h.current)
        assertEquals(199, h.position)
    }

    @Test fun skipsInvalidBothDirections() {
        val h = NavigationHistory()
        for (i in 1L..4L) h.navigate(e(i))
        val valid = { n: NavEntry -> n.itemId == 1L || n.itemId == 4L }
        assertEquals(e(1), h.back(valid))
        assertNull(h.back(valid))
        assertEquals(e(4), h.forward(valid))
        assertNull(h.forward(valid))
        h.back(valid)
        assertEquals(e(1), h.current)
    }

    @Test fun updateCurrentPersistsIntoEntry() {
        val h = NavigationHistory()
        h.navigate(e(1)); h.navigate(e(2))
        h.updateCurrent { it.copy(scrollIndex = 7, cursorStart = 3) }
        h.back()
        assertEquals(0, h.current!!.scrollIndex)
        assertEquals(7, h.forward()!!.scrollIndex)
        assertEquals(3, h.current!!.cursorStart)
    }

    @Test fun sqliteRoundTrip() {
        val tmp = kotlin.io.path.createTempDirectory("sp").toFile()
        try {
            val repo = NavStateRepository(DatabaseFactory.open(tmp))
            assertNull(repo.load().current)
            val h = NavigationHistory()
            h.navigate(NavEntry(Screen.LIST, projectIds = listOf(1, 2), filter = NavFilter(setOf(1, 2), setOf(Priority.HIGH))))
            h.navigate(e(5).copy(focusedField = FocusedField.BODY, cursorStart = 2, cursorEnd = 4))
            h.navigate(NavEntry(Screen.SEARCH, search = NavSearch("x", "ALL", true)))
            h.back()
            repo.save(h)
            repo.save(h)
            val l = repo.load()
            assertEquals(h.entries, l.entries)
            assertEquals(h.position, l.position)
        } finally { tmp.deleteRecursively() }
    }
}
