package com.countdown.widget.domain

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.countdown.widget.data.AppDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Asserts that every write which changes what a widget would render notifies the
 * refresher, and that writes which change nothing do not.
 *
 * A stale home screen is invisible in normal testing, so this contract is worth
 * pinning down explicitly rather than trusting call sites to remember.
 */
@RunWith(RobolectricTestRunner::class)
class WidgetRefreshTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: DefaultCountdownRepository

    private var refreshCount = 0
    private val today: LocalDate = LocalDate.of(2026, 7, 29)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()

        repository = DefaultCountdownRepository(
            dao = database.countdownDao(),
            clock = Clock.fixed(Instant.parse("2026-07-29T09:00:00Z"), ZoneOffset.UTC),
            widgetRefresher = { refreshCount++ },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun add(title: String = "Exam"): Long =
        (repository.add(title, today.plusDays(5), CardTheme.DEFAULT.id) as SaveResult.Saved).id

    @Test
    fun `adding a countdown refreshes the widgets`() = runTest {
        add()

        assertEquals(1, refreshCount)
    }

    @Test
    fun `updating a countdown refreshes the widgets`() = runTest {
        val id = add()
        refreshCount = 0

        repository.update(id, "Renamed", today.plusDays(9), CardTheme.CLASSIC_BLACK.id)

        assertEquals(1, refreshCount)
    }

    @Test
    fun `deleting a countdown refreshes the widgets`() = runTest {
        val id = add()
        refreshCount = 0

        repository.delete(id)

        assertEquals(1, refreshCount)
    }

    @Test
    fun `a rejected add does not refresh the widgets`() = runTest {
        repository.add("   ", today, CardTheme.DEFAULT.id)

        assertEquals("nothing was persisted, so nothing needs redrawing", 0, refreshCount)
    }

    @Test
    fun `a rejected update does not refresh the widgets`() = runTest {
        val id = add()
        refreshCount = 0

        repository.update(id, "", today, CardTheme.DEFAULT.id)

        assertEquals(0, refreshCount)
    }

    @Test
    fun `updating a missing countdown does not refresh the widgets`() = runTest {
        repository.update(9999L, "Valid", today, CardTheme.DEFAULT.id)

        assertEquals(0, refreshCount)
    }

    @Test
    fun `deleting a missing countdown does not refresh the widgets`() = runTest {
        repository.delete(9999L)

        assertEquals(0, refreshCount)
    }

    @Test
    fun `each write refreshes exactly once`() = runTest {
        val first = add("One")
        add("Two")
        repository.update(first, "One edited", today, CardTheme.DEFAULT.id)
        repository.delete(first)

        assertEquals(4, refreshCount)
    }
}
