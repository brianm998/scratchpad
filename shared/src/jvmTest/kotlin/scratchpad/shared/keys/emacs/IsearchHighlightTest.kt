package scratchpad.shared.keys.emacs

import kotlin.test.Test
import kotlin.test.assertEquals

class IsearchHighlightTest {
    private fun others(text: String, q: String, cur: IntRange?) = Isearch.otherMatches(text, q, cur)

    @Test fun severalMatches() {
        assertEquals(listOf(0 until 1, 8 until 9), others("a b a c a", "a", 4 until 5))
    }

    @Test fun adjacentMatches() {
        assertEquals(listOf(0 until 2, 4 until 6, 6 until 8), others("abababab", "ab", 2 until 4))
    }

    @Test fun overlappingCandidates() {
        assertEquals(listOf(2 until 4), others("aaaa", "aa", 0 until 2))
        assertEquals(emptyList(), others("aaaa", "aa", 1 until 3))
    }

    @Test fun lowerCaseQueryIgnoresCase() {
        assertEquals(listOf(0 until 1, 3 until 4), others("a xA a", "a", 5 until 6))
    }

    @Test fun upperCaseQueryIsExact() {
        assertEquals(listOf(3 until 4), others("a xA a A".take(6), "A", null))
    }

    @Test fun emptyQueryHasNone() {
        assertEquals(emptyList(), others("abc", "", null))
    }

    @Test fun noMatches() {
        assertEquals(emptyList(), others("abc", "z", null))
    }
}
