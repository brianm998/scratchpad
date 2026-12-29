package scratchpad.shared.keys.emacs

import kotlin.test.*

class IsearchTest {
    private fun fwd(pos: Int = 0) = Isearch.start(pos, true)
    private fun bwd(pos: Int) = Isearch.start(pos, false)

    @Test fun startPrompt() {
        assertEquals("I-search: ", fwd().prompt)
        assertEquals("I-search backward: ", bwd(0).prompt)
    }

    @Test fun forwardAppendPointAtMatchEnd() {
        val s = fwd().append("foo bar", "b")
        assertEquals(4, s.current.matchStart)
        assertEquals(5, s.point)
        assertFalse(s.failing)
    }

    @Test fun forwardAppendStaysOnCurrentMatch() {
        val t = "abc abd"
        val s = fwd().append(t, "a").append(t, "b")
        assertEquals(0, s.current.matchStart)
        assertEquals(2, s.point)
        assertEquals(4, s.append(t, "d").current.matchStart)
    }

    @Test fun forwardStartsAtOrigin() {
        assertEquals(3, fwd(2).append("ab ab", "a").current.matchStart)
        assertEquals(2, fwd(2).append("abab", "a").current.matchStart)
    }

    @Test fun backwardPointAtMatchStart() {
        val s = bwd(7).append("ab ab ab", "ab")
        assertEquals(3, s.current.matchStart)
        assertEquals(3, s.point)
    }

    @Test fun backwardFirstMatchEndsAtOrBeforeOrigin() {
        // origin 4: "ab" at 3 would end at 5, so the match at 0 wins.
        assertEquals(0, bwd(4).append("ab ab", "ab").current.matchStart)
        assertEquals(3, bwd(5).append("ab ab", "ab").current.matchStart)
    }

    @Test fun backwardAppendAtOrBeforeCurrentMatchStart() {
        val t = "abc abd"
        val s = bwd(7).append(t, "a")
        assertEquals(4, s.current.matchStart)
        assertEquals(4, s.append(t, "b").current.matchStart)
        assertEquals(4, s.append(t, "b").append(t, "d").current.matchStart)
    }

    @Test fun noMatchFails() {
        val s = fwd().append("abc", "z")
        assertTrue(s.failing)
        assertEquals(0, s.point)
        assertNull(s.current.matchStart)
        assertEquals("Failing I-search: ", s.prompt)
    }

    @Test fun failingStaysFailingOnAppend() {
        val s = fwd().append("abc", "a").append("abc", "z").append("abc", "c")
        assertTrue(s.failing)
        assertEquals(1, s.point)
        assertEquals(1, s.current.matchedLength)
    }

    @Test fun emptyText() {
        assertTrue(fwd().append("", "a").failing)
        assertTrue(bwd(0).append("", "a").failing)
        assertTrue(fwd().append("", "a").repeat("", true).failing)
    }

    @Test fun matchAtStartAndEnd() {
        assertEquals(0, fwd().append("abc", "a").current.matchStart)
        assertEquals(2, fwd().append("abc", "c").current.matchStart)
        assertEquals(3, fwd().append("abc", "c").point)
        assertEquals(0, bwd(3).append("abc", "a").point)
        assertEquals(2, bwd(3).append("abc", "c").point)
    }

    @Test fun repeatNextNonOverlapping() {
        val t = "aaaa"
        val s = fwd().append(t, "aa")
        assertEquals(0, s.current.matchStart)
        assertEquals(2, s.repeat(t, true).current.matchStart)
        assertTrue(s.repeat(t, true).repeat(t, true).failing)
    }

    @Test fun repeatBackwardNonOverlapping() {
        val t = "aaaa"
        val s = bwd(4).append(t, "aa")
        assertEquals(2, s.current.matchStart)
        assertEquals(0, s.repeat(t, false).current.matchStart)
        assertTrue(s.repeat(t, false).repeat(t, false).failing)
    }

    @Test fun repeatFailingKeepsPointThenWraps() {
        val t = "ab xx ab"
        var s = fwd(3).append(t, "ab").repeat(t, true)
        assertTrue(s.failing)
        assertEquals(8, s.point)
        s = s.repeat(t, true)
        assertFalse(s.failing)
        assertTrue(s.wrapped)
        assertEquals(0, s.current.matchStart)
        assertEquals("Wrapped I-search: ", s.prompt)
    }

    @Test fun repeatBackwardWraps() {
        val t = "ab xx ab"
        var s = bwd(5).append(t, "ab")
        assertEquals(0, s.point)
        s = s.repeat(t, false)
        assertTrue(s.failing)
        s = s.repeat(t, false)
        assertEquals(6, s.point)
        assertEquals("Wrapped I-search backward: ", s.prompt)
    }

    @Test fun wrapFailsWhenNothingToFind() {
        val s = fwd().append("abc", "z").repeat("abc", true)
        assertTrue(s.failing)
        assertTrue(s.wrapped)
        assertEquals("Failing wrapped I-search: ", s.prompt)
    }

    @Test fun overwrapped() {
        val t = "ab xx ab"
        var s = fwd(3).append(t, "ab").repeat(t, true).repeat(t, true)
        assertEquals("Wrapped I-search: ", s.prompt)
        s = s.repeat(t, true)
        assertEquals(6, s.current.matchStart)
        assertEquals("Overwrapped I-search: ", s.prompt)
        s = s.repeat(t, true)
        assertEquals("Failing overwrapped I-search: ", s.prompt)
    }

    @Test fun reverseLandsOnStartOfSameMatch() {
        val t = "xx ab xx ab"
        val s = fwd().append(t, "ab")
        assertEquals(3, s.current.matchStart)
        val r = s.repeat(t, false)
        assertFalse(r.forward)
        assertEquals(3, r.current.matchStart)
        assertEquals(3, r.point)
        assertEquals("I-search backward: ", r.prompt)
    }

    @Test fun reverseBackwardToForward() {
        val t = "xx ab xx ab"
        val r = bwd(11).append(t, "ab").repeat(t, true)
        assertTrue(r.forward)
        assertEquals(9, r.current.matchStart)
        assertEquals(11, r.point)
    }

    @Test fun reverseWithNoOtherMatchStillFindsSame() {
        val r = fwd().append("ab", "b").repeat("ab", false)
        assertEquals(1, r.point)
        assertFalse(r.failing)
    }

    @Test fun repeatEmptyQueryOnlySetsDirection() {
        val s = fwd(2).repeat("abc", false)
        assertFalse(s.forward)
        assertEquals("", s.query)
        assertEquals(2, s.point)
        assertNull(s.current.matchStart)
        assertEquals("I-search backward: ", s.prompt)
    }

    @Test fun backDropsNewestStep() {
        val t = "abc abd"
        val s = fwd().append(t, "a").append(t, "b").append(t, "d")
        assertEquals(4, s.current.matchStart)
        assertEquals(0, s.back().current.matchStart)
        assertEquals("a", s.back().back().query)
        assertEquals("", s.back().back().back().query)
    }

    @Test fun backOnFirstStepChangesNothing() {
        val s = fwd(3)
        assertEquals(s, s.back())
    }

    @Test fun backUndoesRepeat() {
        val t = "ab ab"
        val s = fwd().append(t, "ab")
        assertEquals(s, s.repeat(t, true).back())
    }

    @Test fun cancelWhenNotFailingEndsAtOrigin() {
        assertEquals(IsearchCancel.End(2), fwd(2).append("xxab", "a").cancel())
    }

    @Test fun cancelWhileFailingDropsFailingSteps() {
        val t = "abc"
        val s = fwd().append(t, "b").append(t, "z").append(t, "y")
        val c = assertIs<IsearchCancel.Continue>(s.cancel())
        assertEquals("b", c.search.query)
        assertFalse(c.search.failing)
        assertEquals(IsearchCancel.End(0), c.search.cancel())
    }

    @Test fun cancelFailingOnlyFailingStepsEnds() {
        assertEquals(IsearchCancel.Continue(fwd().append("abc", "z").back()), IsearchCancel.Continue(fwd()))
        assertIs<IsearchCancel.End>(fwd().append("abc", "z").cancel().let { (it as IsearchCancel.Continue).search.cancel() })
    }

    @Test fun capitalMakesCaseSensitive() {
        val t = "foo Foo"
        val s = fwd().append(t, "f")
        assertEquals(0, s.current.matchStart)
        val upper = s.append(t, "o").append(t, "o")
        assertEquals(0, upper.current.matchStart)
        val cs = fwd().append(t, "F")
        assertEquals(4, cs.current.matchStart)
        assertTrue(fwd().append("foo", "F").failing)
        // deleting the capital makes it insensitive again
        val gone = fwd().append("foo", "F").back()
        assertEquals("", gone.query)
        assertFalse(gone.append("foo", "f").failing)
        val two = fwd().append("xfoo", "f").append("xfoo", "O")
        assertTrue(two.failing)
        assertFalse(two.back().append("xfoo", "o").failing)
    }

    @Test fun offsetsStayRightWithCaseFolding() {
        val t = "İİ ab"
        assertEquals(3, fwd().append(t, "a").current.matchStart)
    }
}
