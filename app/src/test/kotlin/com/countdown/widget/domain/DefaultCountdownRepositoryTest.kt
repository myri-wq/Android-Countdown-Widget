package com.countdown.widget.domain

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.countdown.widget.data.AppDatabase
import com.countdown.widget.data.CountdownItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Repository tests against a real in-memory database, with a fixed clock so
 * `createdAt` stamping is deterministic.
 */
@RunWith(RobolectricTestRunner::class)
class DefaultCountdownRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: DefaultCountdownRepository

    private val fixedNow: Instant = Instant.parse("2026-07-29T10:00:00Z")
    private val today: LocalDate = LocalDate.of(2026, 7, 29)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()

        repository = DefaultCountdownRepository(
            dao = database.countdownDao(),
            clock = Clock.fixed(fixedNow, ZoneOffset.UTC),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun addValid(
        title: String = "Exam",
        targetDate: LocalDate = today.plusDays(30),
        themeId: String = CardTheme.CLASSIC_BLACK.id,
    ): Long {
        val result = repository.add(title, targetDate, themeId)
        assertTrue("expected a successful save, got $result", result is SaveResult.Saved)
        return (result as SaveResult.Saved).id
    }

    // --- Create ---------------------------------------------------------------

    @Test
    fun `add persists a valid countdown`() = runTest {
        val id = addValid(title = "Trip", targetDate = LocalDate.of(2027, 1, 1))

        val stored = repository.getById(id)!!
        assertEquals("Trip", stored.title)
        assertEquals(LocalDate.of(2027, 1, 1), stored.targetDate)
        assertEquals(fixedNow, stored.createdAt)
    }

    @Test
    fun `add trims the title before storing`() = runTest {
        val id = addValid(title = "   Spaced out   ")

        assertEquals("Spaced out", repository.getById(id)!!.title)
    }

    @Test
    fun `add rejects a blank title and persists nothing`() = runTest {
        val result = repository.add("   ", today, CardTheme.DEFAULT.id)

        assertEquals(SaveResult.Invalid(TitleValidation.Blank), result)
        assertTrue(repository.observeAll().first().isEmpty())
    }

    @Test
    fun `add rejects an over-long title and persists nothing`() = runTest {
        val result = repository.add("x".repeat(51), today, CardTheme.DEFAULT.id)

        assertEquals(SaveResult.Invalid(TitleValidation.TooLong(51)), result)
        assertTrue(repository.observeAll().first().isEmpty())
    }

    @Test
    fun `add accepts past today and future target dates`() = runTest {
        addValid(title = "past", targetDate = today.minusDays(10))
        addValid(title = "today", targetDate = today)
        addValid(title = "future", targetDate = today.plusDays(10))

        assertEquals(3, repository.observeAll().first().size)
    }

    @Test
    fun `add normalizes an unknown theme id to the default`() = runTest {
        val id = addValid(themeId = "not_a_real_theme")

        assertEquals(CardTheme.DEFAULT.id, repository.getById(id)!!.themeId)
    }

    // --- Read and ordering ----------------------------------------------------

    @Test
    fun `observeAll returns soonest target date first`() = runTest {
        addValid(title = "later", targetDate = today.plusDays(100))
        addValid(title = "sooner", targetDate = today.plusDays(2))

        assertEquals(
            listOf("sooner", "later"),
            repository.observeAll().first().map { it.title },
        )
    }

    // --- Update ---------------------------------------------------------------

    @Test
    fun `update changes fields and preserves createdAt`() = runTest {
        val id = addValid(title = "Before", themeId = CardTheme.PURE_WHITE.id)

        val result = repository.update(
            id = id,
            title = "After",
            targetDate = LocalDate.of(2029, 5, 5),
            themeId = CardTheme.MORANDI_GREEN.id,
        )

        assertEquals(SaveResult.Saved(id), result)
        val stored = repository.getById(id)!!
        assertEquals("After", stored.title)
        assertEquals(LocalDate.of(2029, 5, 5), stored.targetDate)
        assertEquals(CardTheme.MORANDI_GREEN.id, stored.themeId)
        assertEquals(fixedNow, stored.createdAt)
    }

    @Test
    fun `update rejects an invalid title and leaves the row unchanged`() = runTest {
        val id = addValid(title = "Original")

        val result = repository.update(id, "  ", today, CardTheme.DEFAULT.id)

        assertEquals(SaveResult.Invalid(TitleValidation.Blank), result)
        assertEquals("Original", repository.getById(id)!!.title)
    }

    @Test
    fun `update reports NotFound for an unknown id`() = runTest {
        val result = repository.update(9999L, "Valid", today, CardTheme.DEFAULT.id)

        assertEquals(SaveResult.NotFound, result)
    }

    @Test
    fun `update validates before checking existence`() = runTest {
        // A blank title on a missing row is an Invalid, not a NotFound: validation
        // is cheap and its message is the more useful one for the editor.
        val result = repository.update(9999L, "", today, CardTheme.DEFAULT.id)

        assertEquals(SaveResult.Invalid(TitleValidation.Blank), result)
    }

    // --- Delete ---------------------------------------------------------------

    @Test
    fun `delete removes the countdown`() = runTest {
        val id = addValid()

        repository.delete(id)

        assertNull(repository.getById(id))
        assertNull(repository.observeById(id).first())
    }

    @Test
    fun `deleting an unknown id is a no-op`() = runTest {
        val kept = addValid()

        repository.delete(4242L)

        assertEquals(1, repository.observeAll().first().size)
        assertEquals(kept, repository.observeAll().first().single().id)
    }

    // --- Derived values -------------------------------------------------------

    @Test
    fun `statusOf classifies against the supplied date`() = runTest {
        val id = addValid(targetDate = today.plusDays(7))
        val item = repository.getById(id)!!

        assertEquals(CountdownStatus.Upcoming(7), repository.statusOf(item, today))
        assertEquals(CountdownStatus.Today, repository.statusOf(item, today.plusDays(7)))
        assertEquals(CountdownStatus.Passed(1), repository.statusOf(item, today.plusDays(8)))
    }

    @Test
    fun `themeOf resolves the stored theme`() = runTest {
        val id = addValid(themeId = CardTheme.VIBRANT_ORANGE.id)

        assertEquals(CardTheme.VIBRANT_ORANGE, repository.themeOf(repository.getById(id)!!))
    }

    @Test
    fun `themeOf falls back for a row holding an unknown theme`() {
        // Bypasses the repository's write-time normalisation to simulate a row
        // written by an older release whose theme has since been removed.
        val legacyRow = CountdownItem(
            id = 1L,
            title = "Legacy",
            targetDate = today,
            themeId = "retired_theme",
            createdAt = fixedNow,
        )

        assertEquals(CardTheme.DEFAULT, repository.themeOf(legacyRow))
    }

    // --- Background image -----------------------------------------------------

    @Test
    fun `add persists a background image uri`() = runTest {
        val result = repository.add(
            "Trip",
            today.plusDays(10),
            CardTheme.DEFAULT.id,
            "file:///data/bg.jpg",
        )

        val id = (result as SaveResult.Saved).id
        assertEquals("file:///data/bg.jpg", repository.getById(id)!!.backgroundImageUri)
    }

    @Test
    fun `a countdown added without an image has none`() = runTest {
        val id = addValid()

        assertNull(repository.getById(id)!!.backgroundImageUri)
    }

    @Test
    fun `a blank image uri is stored as null`() = runTest {
        val result = repository.add("Trip", today, CardTheme.DEFAULT.id, "   ")

        val id = (result as SaveResult.Saved).id
        // One representation for "no image", so no caller has to test for both.
        assertNull(repository.getById(id)!!.backgroundImageUri)
    }

    @Test
    fun `update sets a background image on a countdown that had none`() = runTest {
        val id = addValid()

        repository.update(id, "Exam", today, CardTheme.DEFAULT.id, "file:///data/new.jpg")

        assertEquals("file:///data/new.jpg", repository.getById(id)!!.backgroundImageUri)
    }

    @Test
    fun `update clears a background image when passed null`() = runTest {
        val result = repository.add("Trip", today, CardTheme.DEFAULT.id, "file:///data/bg.jpg")
        val id = (result as SaveResult.Saved).id

        repository.update(id, "Trip", today, CardTheme.DEFAULT.id, null)

        assertNull(repository.getById(id)!!.backgroundImageUri)
    }

    @Test
    fun `update replaces an existing background image`() = runTest {
        val result = repository.add("Trip", today, CardTheme.DEFAULT.id, "file:///data/old.jpg")
        val id = (result as SaveResult.Saved).id

        repository.update(id, "Trip", today, CardTheme.DEFAULT.id, "file:///data/new.jpg")

        assertEquals("file:///data/new.jpg", repository.getById(id)!!.backgroundImageUri)
    }

    @Test
    fun `editing other fields does not disturb the background image`() = runTest {
        val result = repository.add("Trip", today, CardTheme.DEFAULT.id, "file:///data/bg.jpg")
        val id = (result as SaveResult.Saved).id

        repository.update(
            id,
            "Trip rescheduled",
            today.plusDays(5),
            CardTheme.MACARON_PINK.id,
            "file:///data/bg.jpg",
        )

        val updated = repository.getById(id)!!
        assertEquals("file:///data/bg.jpg", updated.backgroundImageUri)
        assertEquals("Trip rescheduled", updated.title)
        // createdAt still untouched, as with any other edit.
        assertEquals(fixedNow, updated.createdAt)
    }

    @Test
    fun `an invalid title does not persist a background image`() = runTest {
        val result = repository.add("   ", today, CardTheme.DEFAULT.id, "file:///data/bg.jpg")

        assertTrue(result is SaveResult.Invalid)
        assertTrue(database.countdownDao().getAll().isEmpty())
    }
}
