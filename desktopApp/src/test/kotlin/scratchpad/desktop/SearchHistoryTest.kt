package scratchpad.desktop

import scratchpad.desktop.ui.edit.SearchHistory
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchHistoryTest {
    @Test fun newestFirstAndEmptyIgnored() {
        val h = SearchHistory()
        h.remember("a"); h.remember(""); h.remember("b")
        assertEquals(listOf("b", "a"), h.entries)
    }

    @Test fun repeatedSearchMovesToFront() {
        val h = SearchHistory()
        h.remember("a"); h.remember("b"); h.remember("a")
        assertEquals(listOf("a", "b"), h.entries)
    }

    @Test fun keepsAtMostSixteen() {
        val h = SearchHistory()
        for (i in 1..20) h.remember("q$i")
        assertEquals(16, h.entries.size)
        assertEquals("q20", h.entries.first())
        assertEquals("q5", h.entries.last())
    }
}
