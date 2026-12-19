package scratchpad.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectSelectionTest {
    private val order = listOf(1L, 2L, 3L, 4L, 5L)

    @Test
    fun singleReplacesSelection() {
        val s = ProjectSelection().single(2).single(4)
        assertEquals(setOf(4L), s.ids)
        assertEquals(4L, s.anchor)
    }

    @Test
    fun toggleAddsAndRemoves() {
        val s = ProjectSelection().single(1).toggle(3)
        assertEquals(setOf(1L, 3L), s.ids)
        assertEquals(setOf(1L), s.toggle(3).ids)
    }

    @Test
    fun rangeSelectsBetweenAnchorAndTarget() {
        val s = ProjectSelection().single(2).range(4, order)
        assertEquals(setOf(2L, 3L, 4L), s.ids)
        assertEquals(setOf(1L, 2L), s.range(1, order).ids)
    }

    @Test
    fun rangeAfterToggleUsesToggledAnchor() {
        val s = ProjectSelection().single(1).toggle(3).range(5, order)
        assertEquals(setOf(3L, 4L, 5L), s.ids)
    }

    @Test
    fun rangeWithoutAnchorSelectsSingle() {
        assertEquals(setOf(3L), ProjectSelection().range(3, order).ids)
    }

    @Test
    fun clickDispatches() {
        val s = ProjectSelection().click(1, order, false, false).click(3, order, true, false)
        assertEquals(setOf(1L, 3L), s.ids)
        assertEquals(setOf(3L, 4L), s.click(4, order, false, true).ids)
    }
}
