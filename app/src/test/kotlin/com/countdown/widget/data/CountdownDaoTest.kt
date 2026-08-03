package com.countdown.widget.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate

/**
 * DAO tests against a real in-memory SQLite database.
 *
 * Robolectric is used so these run on the JVM without an emulator; the SQLite
 * engine and Room code paths exercised are the real ones, not fakes.
 */
@RunWith(RobolectricTestRunner::class)
class CountdownDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: CountdownDao

    private val baseInstant: Instant = Instant.parse("2026-01-01T00:00:00Z")

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = database.countdownDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun item(
        title: String = "Exam",
        targetDate: LocalDate = LocalDate.of(2026, 12, 25),
        themeId: String = "default",
        createdAt: Instant = baseInstant,
    ) = CountdownItem(
        title = title,
        targetDate = targetDate,
        themeId = themeId,
        createdAt = createdAt,
    )

    // --- Create ---------------------------------------------------------------

    @Test
    fun `insert assigns a generated id`() = runTest {
        val id = dao.insert(item())

        assertNotEquals(CountdownItem.UNSAVED_ID, id)
        assertEquals(1, dao.count())
    }

    @Test
    fun `insert round-trips every field`() = runTest {
        val original = item(
            title = "Trip to Osaka",
            targetDate = LocalDate.of(2027, 3, 14),
            themeId = "sunset",
            createdAt = Instant.parse("2026-02-03T04:05:06Z"),
        )

        val id = dao.insert(original)
        val loaded = dao.getById(id)!!

        assertEquals(original.title, loaded.title)
        assertEquals(original.targetDate, loaded.targetDate)
        assertEquals(original.themeId, loaded.themeId)
        assertEquals(original.createdAt, loaded.createdAt)
    }

    @Test
    fun `target date survives as a calendar date`() = runTest {
        val target = LocalDate.of(2026, 2, 29 - 1) // 2026-02-28
        val id = dao.insert(item(targetDate = target))

        assertEquals(target, dao.getById(id)!!.targetDate)
    }

    @Test
    fun `past today and future target dates are all accepted`() = runTest {
        val today = LocalDate.of(2026, 6, 15)
        dao.insert(item(title = "past", targetDate = today.minusDays(30)))
        dao.insert(item(title = "today", targetDate = today))
        dao.insert(item(title = "future", targetDate = today.plusDays(30)))

        assertEquals(3, dao.count())
    }

    // --- Read -----------------------------------------------------------------

    @Test
    fun `getById returns null for an unknown id`() = runTest {
        assertNull(dao.getById(4242L))
    }

    @Test
    fun `observeAll emits the current contents`() = runTest {
        dao.insert(item(title = "One"))
        dao.insert(item(title = "Two", targetDate = LocalDate.of(2026, 11, 1)))

        val emitted = dao.observeAll().first()

        assertEquals(listOf("Two", "One"), emitted.map { it.title })
    }

    @Test
    fun `observeById emits null once the item is deleted`() = runTest {
        val id = dao.insert(item())
        assertEquals("Exam", dao.observeById(id).first()!!.title)

        dao.deleteById(id)

        assertNull(dao.observeById(id).first())
    }

    // --- Ordering -------------------------------------------------------------

    @Test
    fun `items are ordered by soonest target date first`() = runTest {
        dao.insert(item(title = "later", targetDate = LocalDate.of(2027, 3, 1)))
        dao.insert(item(title = "soonest", targetDate = LocalDate.of(2026, 8, 1)))
        dao.insert(item(title = "middle", targetDate = LocalDate.of(2026, 12, 25)))

        assertEquals(
            listOf("soonest", "middle", "later"),
            dao.getAll().map { it.title },
        )
    }

    @Test
    fun `identical target dates fall back to creation order`() = runTest {
        val sameDate = LocalDate.of(2026, 9, 9)
        dao.insert(
            item(title = "created second", targetDate = sameDate, createdAt = baseInstant.plusSeconds(60)),
        )
        dao.insert(
            item(title = "created first", targetDate = sameDate, createdAt = baseInstant),
        )

        assertEquals(
            listOf("created first", "created second"),
            dao.getAll().map { it.title },
        )
    }

    @Test
    fun `ordering spans year boundaries rather than sorting lexically by day`() = runTest {
        // A naive sort on the day-of-month, or on a non-ISO date format, would
        // put 2027-01-02 before 2026-12-31. ISO-8601 storage sorts correctly.
        dao.insert(item(title = "next year", targetDate = LocalDate.of(2027, 1, 2)))
        dao.insert(item(title = "this year", targetDate = LocalDate.of(2026, 12, 31)))

        assertEquals(listOf("this year", "next year"), dao.getAll().map { it.title })
    }

    // --- Update ---------------------------------------------------------------

    @Test
    fun `update changes stored values without adding a row`() = runTest {
        val id = dao.insert(item(title = "Old title", themeId = "default"))

        val edited = dao.getById(id)!!.copy(
            title = "New title",
            targetDate = LocalDate.of(2028, 1, 1),
            themeId = "ocean",
        )
        dao.update(edited)

        val loaded = dao.getById(id)!!
        assertEquals(1, dao.count())
        assertEquals("New title", loaded.title)
        assertEquals(LocalDate.of(2028, 1, 1), loaded.targetDate)
        assertEquals("ocean", loaded.themeId)
    }

    @Test
    fun `update leaves createdAt untouched`() = runTest {
        val created = Instant.parse("2026-04-05T06:07:08Z")
        val id = dao.insert(item(createdAt = created))

        dao.update(dao.getById(id)!!.copy(title = "Renamed"))

        assertEquals(created, dao.getById(id)!!.createdAt)
    }

    @Test
    fun `upsert inserts when unsaved and updates when it has an id`() = runTest {
        val newId = dao.upsert(item(title = "First"))
        assertEquals(1, dao.count())

        dao.upsert(dao.getById(newId)!!.copy(title = "Edited"))

        assertEquals(1, dao.count())
        assertEquals("Edited", dao.getById(newId)!!.title)
    }

    // --- Delete ---------------------------------------------------------------

    @Test
    fun `delete removes the row`() = runTest {
        val id = dao.insert(item())

        dao.delete(dao.getById(id)!!)

        assertEquals(0, dao.count())
        assertNull(dao.getById(id))
    }

    @Test
    fun `deleteById reports whether a row matched`() = runTest {
        val id = dao.insert(item())

        assertEquals(1, dao.deleteById(id))
        assertEquals(0, dao.deleteById(id))
    }

    @Test
    fun `deleting one item leaves the others intact`() = runTest {
        val keptEarlier = dao.insert(item(title = "keep me", targetDate = LocalDate.of(2026, 7, 1)))
        val removed = dao.insert(item(title = "remove me", targetDate = LocalDate.of(2026, 8, 1)))

        dao.deleteById(removed)

        val remaining = dao.getAll()
        assertEquals(1, remaining.size)
        assertEquals(keptEarlier, remaining.single().id)
        assertTrue(remaining.none { it.title == "remove me" })
    }
}
