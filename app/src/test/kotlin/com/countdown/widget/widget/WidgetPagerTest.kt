package com.countdown.widget.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Paging rules: boundaries, empty data, and recovery when the bound countdown
 * disappears. Plain JVM tests - no widget host involved.
 */
class WidgetPagerTest {

    private val ids = listOf(10L, 20L, 30L)

    // --- Empty data -----------------------------------------------------------

    @Test
    fun `no countdowns resolves to Empty`() {
        assertEquals(PagerPosition.Empty, WidgetPager.resolve(emptyList(), storedId = null))
    }

    @Test
    fun `a stored id with no countdowns still resolves to Empty`() {
        // Every countdown was deleted while the widget stayed on the home screen.
        assertEquals(PagerPosition.Empty, WidgetPager.resolve(emptyList(), storedId = 99L))
    }

    @Test
    fun `paging with no countdowns yields nothing to store`() {
        assertNull(WidgetPager.next(emptyList(), storedId = null))
        assertNull(WidgetPager.previous(emptyList(), storedId = 99L))
    }

    // --- Resolution -----------------------------------------------------------

    @Test
    fun `a freshly placed widget shows the first countdown`() {
        val position = WidgetPager.resolve(ids, storedId = null)

        assertEquals(PagerPosition.At(id = 10L, index = 0, total = 3, wasReset = true), position)
    }

    @Test
    fun `a stored id resolves to its own position`() {
        val position = WidgetPager.resolve(ids, storedId = 20L)

        assertEquals(PagerPosition.At(id = 20L, index = 1, total = 3), position)
    }

    @Test
    fun `a deleted countdown falls back to the first and reports the reset`() {
        val position = WidgetPager.resolve(ids, storedId = 999L) as PagerPosition.At

        assertEquals(10L, position.id)
        assertEquals(0, position.index)
        assertTrue("caller needs to know the binding was replaced", position.wasReset)
    }

    @Test
    fun `position tracks the list order rather than a fixed index`() {
        // 20L moved to the front; the widget must follow the id, not the old index.
        val reordered = listOf(20L, 10L, 30L)

        assertEquals(0, (WidgetPager.resolve(reordered, 20L) as PagerPosition.At).index)
    }

    // --- Control availability -------------------------------------------------

    @Test
    fun `paging stays available on the first countdown`() {
        // The controls must not disappear at a boundary: paging wraps, so both
        // directions remain meaningful wherever the widget currently sits.
        val position = WidgetPager.resolve(ids, storedId = 10L) as PagerPosition.At

        assertTrue(position.canPage)
    }

    @Test
    fun `paging stays available on the last countdown`() {
        val position = WidgetPager.resolve(ids, storedId = 30L) as PagerPosition.At

        assertTrue(position.canPage)
    }

    @Test
    fun `availability does not depend on position`() {
        // Same list, every position: the answer must never vary.
        ids.forEach { id ->
            val position = WidgetPager.resolve(ids, storedId = id) as PagerPosition.At
            assertTrue("id $id should be able to page", position.canPage)
        }
    }

    @Test
    fun `two countdowns are enough to page`() {
        val position = WidgetPager.resolve(listOf(10L, 20L), storedId = 10L) as PagerPosition.At

        assertTrue(position.canPage)
    }

    @Test
    fun `a single countdown cannot page`() {
        val position = WidgetPager.resolve(listOf(42L), storedId = 42L) as PagerPosition.At

        assertFalse(position.canPage)
        assertEquals(1, position.total)
    }

    // --- Stepping -------------------------------------------------------------

    @Test
    fun `next advances one countdown`() {
        assertEquals(20L, WidgetPager.next(ids, storedId = 10L))
        assertEquals(30L, WidgetPager.next(ids, storedId = 20L))
    }

    @Test
    fun `previous steps back one countdown`() {
        assertEquals(20L, WidgetPager.previous(ids, storedId = 30L))
        assertEquals(10L, WidgetPager.previous(ids, storedId = 20L))
    }

    @Test
    fun `next wraps from the last countdown to the first`() {
        assertEquals(10L, WidgetPager.next(ids, storedId = 30L))
    }

    @Test
    fun `previous wraps from the first countdown to the last`() {
        assertEquals(30L, WidgetPager.previous(ids, storedId = 10L))
    }

    @Test
    fun `paging all the way round returns to the starting countdown`() {
        var id: Long? = 10L
        repeat(ids.size) { id = WidgetPager.next(ids, id) }

        assertEquals(10L, id)
    }

    @Test
    fun `next then previous returns to the starting countdown at a boundary`() {
        val forward = WidgetPager.next(ids, storedId = 30L)

        assertEquals(30L, WidgetPager.previous(ids, forward))
    }

    @Test
    fun `paging two countdowns alternates between them`() {
        val pair = listOf(10L, 20L)

        assertEquals(20L, WidgetPager.next(pair, storedId = 10L))
        assertEquals(10L, WidgetPager.next(pair, storedId = 20L))
        assertEquals(20L, WidgetPager.previous(pair, storedId = 10L))
    }

    @Test
    fun `paging a single countdown stays put`() {
        // Nothing to wrap to; the one countdown is both first and last.
        assertEquals(42L, WidgetPager.next(listOf(42L), storedId = 42L))
        assertEquals(42L, WidgetPager.previous(listOf(42L), storedId = 42L))
    }

    @Test
    fun `paging from a deleted countdown lands on the fallback`() {
        // The user has not seen the fallback yet, so the tap should reveal it
        // rather than skipping past it.
        assertEquals(10L, WidgetPager.next(ids, storedId = 999L))
        assertEquals(10L, WidgetPager.previous(ids, storedId = 999L))
    }

    @Test
    fun `paging across the whole list and back returns to the start`() {
        var current: Long? = null
        current = WidgetPager.next(ids, current) // fallback -> 10
        current = WidgetPager.next(ids, current) // 10 -> 20
        current = WidgetPager.next(ids, current) // 20 -> 30
        assertEquals(30L, current)

        current = WidgetPager.previous(ids, current)
        current = WidgetPager.previous(ids, current)
        assertEquals(10L, current)
    }

    @Test
    fun `stepping never produces an id outside the list`() {
        listOf(null, 10L, 20L, 30L, 999L).forEach { stored ->
            WidgetPager.next(ids, stored)?.let { assertTrue(it in ids) }
            WidgetPager.previous(ids, stored)?.let { assertTrue(it in ids) }
        }
    }
}
