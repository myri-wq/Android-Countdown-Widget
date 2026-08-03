package com.countdown.widget.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * Plain JVM tests for the Room type converters. No Android dependency needed.
 */
class ConvertersTest {

    private val converters = Converters()

    @Test
    fun `local date is stored in ISO-8601 form`() {
        assertEquals("2026-12-25", converters.localDateToString(LocalDate.of(2026, 12, 25)))
    }

    @Test
    fun `single digit month and day are zero padded`() {
        // Zero padding is what makes a lexical ORDER BY on the stored string
        // agree with chronological order.
        assertEquals("2026-01-02", converters.localDateToString(LocalDate.of(2026, 1, 2)))
    }

    @Test
    fun `local date round-trips`() {
        val date = LocalDate.of(2027, 3, 14)
        assertEquals(date, converters.stringToLocalDate(converters.localDateToString(date)))
    }

    @Test
    fun `leap day round-trips`() {
        val leapDay = LocalDate.of(2028, 2, 29)
        assertEquals(leapDay, converters.stringToLocalDate(converters.localDateToString(leapDay)))
    }

    @Test
    fun `instant round-trips at millisecond precision`() {
        val instant = Instant.parse("2026-05-06T07:08:09.123Z")
        assertEquals(instant, converters.epochMillisToInstant(converters.instantToEpochMillis(instant)))
    }

    @Test
    fun `null values pass through as null`() {
        assertNull(converters.localDateToString(null))
        assertNull(converters.stringToLocalDate(null))
        assertNull(converters.instantToEpochMillis(null))
        assertNull(converters.epochMillisToInstant(null))
    }
}
