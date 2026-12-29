package scratchpad.desktop

import androidx.compose.ui.text.AnnotatedString
import scratchpad.desktop.ui.edit.LAZY_MATCH_COLOR
import scratchpad.desktop.ui.edit.MATCH_COLOR
import scratchpad.desktop.ui.edit.REGION_COLOR
import scratchpad.desktop.ui.edit.regionHighlight
import scratchpad.shared.keys.emacs.Isearch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class EmacsIsearchHighlightUiTest {
    private val text = "foo bar foo baz foo"

    private fun backgrounds(mark: Int?, cursor: Int, query: String, current: IntRange?): List<Triple<Int, Int, androidx.compose.ui.graphics.Color>> {
        val others = Isearch.otherMatches(text, query, current)
        val out = regionHighlight(mark, cursor, current, others = others).filter(AnnotatedString(text)).text
        return out.spanStyles.map { Triple(it.start, it.end, it.item.background) }
    }

    @Test fun currentAndOthersHaveDifferentBackgrounds() {
        val spans = backgrounds(null, 3, "foo", 0 until 3)
        assertEquals(listOf(Triple(8, 11, LAZY_MATCH_COLOR), Triple(16, 19, LAZY_MATCH_COLOR), Triple(0, 3, MATCH_COLOR)), spans)
        assertNotEquals(LAZY_MATCH_COLOR, MATCH_COLOR)
    }

    @Test fun currentMovesOnNextMatch() {
        val spans = backgrounds(null, 11, "foo", 8 until 11)
        assertEquals(listOf(Triple(0, 3, LAZY_MATCH_COLOR), Triple(16, 19, LAZY_MATCH_COLOR), Triple(8, 11, MATCH_COLOR)), spans)
    }

    @Test fun noHighlightAfterSearchEnds() {
        assertEquals(emptyList(), backgrounds(null, 3, "", null))
    }

    @Test fun regionStaysVisible() {
        val spans = backgrounds(4, 7, "foo", 8 until 11)
        assertEquals(Triple(4, 7, REGION_COLOR), spans.first())
    }
}
