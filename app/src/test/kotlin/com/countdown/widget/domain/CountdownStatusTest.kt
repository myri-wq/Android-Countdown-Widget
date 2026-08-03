package com.countdown.widget.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * Day-count rules. `today` is passed explicitly, so these assert real calendar
 * arithmetic rather than whatever the machine clock happens to read.
 */
class CountdownStatusTest {

    private val today = LocalDate.of(2026, 7, 29)

    // --- Future ---------------------------------------------------------------

    @Test
    fun `future date reports days remaining`() {
        val status = CountdownStatus.of(today.plusDays(10), today)

        assertEquals(CountdownStatus.Upcoming(10), status)
        assertEquals(10, status.days)
    }

    @Test
    fun `tomorrow is one day remaining`() {
        assertEquals(CountdownStatus.Upcoming(1), CountdownStatus.of(today.plusDays(1), today))
    }

    @Test
    fun `far future date counts whole days across months`() {
        // 2026-07-29 -> 2026-12-25 is 149 days.
        assertEquals(
            CountdownStatus.Upcoming(149),
            CountdownStatus.of(LocalDate.of(2026, 12, 25), today),
        )
    }

    @Test
    fun `count spans a year boundary`() {
        assertEquals(
            CountdownStatus.Upcoming(365),
            CountdownStatus.of(LocalDate.of(2027, 7, 29), today),
        )
    }

    @Test
    fun `leap day is counted`() {
        // 2028 is a leap year, so 2027-07-29 -> 2028-07-29 is 366 days.
        assertEquals(
            CountdownStatus.Upcoming(366),
            CountdownStatus.of(LocalDate.of(2028, 7, 29), LocalDate.of(2027, 7, 29)),
        )
    }

    // --- Today ----------------------------------------------------------------

    @Test
    fun `target date equal to today is Today not zero days`() {
        val status = CountdownStatus.of(today, today)

        assertEquals(CountdownStatus.Today, status)
        assertEquals(0, status.days)
    }

    @Test
    fun `Today is never reported as Upcoming zero`() {
        // Guards the spec rule that 0 days is presented as "today". If the
        // branch used >= instead of >, this would come back as Upcoming(0).
        val status = CountdownStatus.of(today, today)

        assertEquals(false, status is CountdownStatus.Upcoming)
        assertEquals(false, status is CountdownStatus.Passed)
    }

    // --- Past -----------------------------------------------------------------

    @Test
    fun `past date reports elapsed days as a positive number`() {
        val status = CountdownStatus.of(today.minusDays(3), today)

        assertEquals(CountdownStatus.Passed(3), status)
        assertEquals(3, status.days)
    }

    @Test
    fun `yesterday is one day elapsed`() {
        assertEquals(CountdownStatus.Passed(1), CountdownStatus.of(today.minusDays(1), today))
    }

    @Test
    fun `days is never negative for a past date`() {
        val status = CountdownStatus.of(today.minusDays(500), today)

        assertEquals(500, status.days)
        assertEquals(true, status.days > 0)
    }

    // --- Rollover -------------------------------------------------------------

    @Test
    fun `advancing today by one day decreases the remaining count`() {
        val target = today.plusDays(5)

        assertEquals(CountdownStatus.Upcoming(5), CountdownStatus.of(target, today))
        assertEquals(CountdownStatus.Upcoming(4), CountdownStatus.of(target, today.plusDays(1)))
    }

    @Test
    fun `an upcoming countdown becomes Today then Passed as days advance`() {
        val target = today.plusDays(1)

        assertEquals(CountdownStatus.Upcoming(1), CountdownStatus.of(target, today))
        assertEquals(CountdownStatus.Today, CountdownStatus.of(target, target))
        assertEquals(CountdownStatus.Passed(1), CountdownStatus.of(target, target.plusDays(1)))
    }
}
