package com.countdown.widget.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.countdown.widget.domain.CountdownStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * Asserts the user-facing copy resolves to Simplified Chinese.
 *
 * Runs under Robolectric so the real `strings.xml` is resolved rather than mocked:
 * that is what makes this a regression test for an English string reappearing.
 */
@RunWith(RobolectricTestRunner::class)
class CountdownFormatterTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    // --- Primary figure -------------------------------------------------------

    @Test
    fun `today is presented as the Chinese word`() {
        assertEquals("今天", CountdownFormatter.primaryText(context, CountdownStatus.Today))
    }

    @Test
    fun `the figure stays a bare numeral for upcoming and passed`() {
        assertEquals("16", CountdownFormatter.primaryText(context, CountdownStatus.Upcoming(16)))
        assertEquals("3", CountdownFormatter.primaryText(context, CountdownStatus.Passed(3)))
    }

    // --- Qualifier under the figure -------------------------------------------

    @Test
    fun `upcoming and passed qualifiers are Chinese`() {
        assertEquals("天后", CountdownFormatter.qualifierText(context, CountdownStatus.Upcoming(16)))
        assertEquals("天前", CountdownFormatter.qualifierText(context, CountdownStatus.Passed(3)))
    }

    @Test
    fun `today carries no qualifier`() {
        assertNull(CountdownFormatter.qualifierText(context, CountdownStatus.Today))
    }

    @Test
    fun `a one day qualifier reads the same as any other count`() {
        // Chinese draws no singular/plural distinction; both plural forms must match.
        assertEquals(
            CountdownFormatter.qualifierText(context, CountdownStatus.Upcoming(2)),
            CountdownFormatter.qualifierText(context, CountdownStatus.Upcoming(1)),
        )
    }

    // --- Full phrase, used for accessibility ----------------------------------

    @Test
    fun `the full phrase spells out the remaining days`() {
        assertEquals("剩 16 天", CountdownFormatter.describe(context, CountdownStatus.Upcoming(16)))
    }

    @Test
    fun `the full phrase spells out the elapsed days`() {
        assertEquals("已过去 3 天", CountdownFormatter.describe(context, CountdownStatus.Passed(3)))
    }

    @Test
    fun `the full phrase for today is the Chinese word`() {
        assertEquals("今天", CountdownFormatter.describe(context, CountdownStatus.Today))
    }

    // --- Dates ----------------------------------------------------------------

    @Test
    fun `dates render in the Chinese pattern`() {
        assertEquals("2026年7月30日", CountdownFormatter.formatDate(LocalDate.of(2026, 7, 30)))
    }

    @Test
    fun `dates do not pad the month or day`() {
        assertEquals("2027年1月1日", CountdownFormatter.formatDate(LocalDate.of(2027, 1, 1)))
    }

    // --- No English survives anywhere -----------------------------------------

    @Test
    fun `no rendered string contains Latin letters`() {
        val rendered = buildList {
            listOf(
                CountdownStatus.Today,
                CountdownStatus.Upcoming(1),
                CountdownStatus.Upcoming(30),
                CountdownStatus.Passed(1),
                CountdownStatus.Passed(30),
            ).forEach { status ->
                add(CountdownFormatter.primaryText(context, status))
                add(CountdownFormatter.describe(context, status))
                CountdownFormatter.qualifierText(context, status)?.let(::add)
            }
        }

        rendered.forEach { text ->
            // Digits are expected; Latin letters would mean English copy leaked back in.
            assertTrue("\"$text\" still contains English", text.none { it in 'a'..'z' || it in 'A'..'Z' })
        }
    }
}
