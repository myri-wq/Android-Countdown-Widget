package com.countdown.widget.ui

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.countdown.widget.data.AppDatabase
import com.countdown.widget.data.CountdownItem
import com.countdown.widget.domain.CardTheme
import com.countdown.widget.domain.CountdownStatus
import com.countdown.widget.domain.DefaultCountdownRepository
import com.countdown.widget.domain.TitleValidation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * ViewModel tests over a real repository and in-memory database.
 *
 * The clock is fixed so "today" is deterministic, and `Dispatchers.Main` is
 * replaced with a test dispatcher so `viewModelScope` work is drainable.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CountdownViewModelTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: DefaultCountdownRepository
    private lateinit var viewModel: CountdownViewModel

    private val dispatcher = StandardTestDispatcher()
    private val fixedNow: Instant = Instant.parse("2026-07-29T09:00:00Z")
    private val today: LocalDate = LocalDate.of(2026, 7, 29)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        // Room's suspend functions dispatch to Room's own executors, which the
        // test scheduler knows nothing about. Pointing both at the test
        // dispatcher makes advanceUntilIdle() actually drain database work
        // instead of racing it.
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        )
            .setQueryExecutor(dispatcher.asExecutor())
            .setTransactionExecutor(dispatcher.asExecutor())
            .allowMainThreadQueries()
            .build()

        val clock = Clock.fixed(fixedNow, ZoneOffset.UTC)
        repository = DefaultCountdownRepository(database.countdownDao(), clock)
        viewModel = CountdownViewModel(repository, clock)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    /** Drives the editor through a full create, as the UI would. */
    private fun TestScope.createCountdown(
        title: String,
        targetDate: LocalDate,
        theme: CardTheme = CardTheme.PURE_WHITE,
    ) {
        viewModel.openForCreate()
        viewModel.onTitleChange(title)
        viewModel.onTargetDateChange(targetDate)
        viewModel.onThemeChange(theme)
        viewModel.save()
        advanceUntilIdle()
    }

    // --- Editor lifecycle -----------------------------------------------------

    @Test
    fun `editor starts hidden`() {
        assertFalse(viewModel.editorState.value.isVisible)
    }

    @Test
    fun `openForCreate shows an empty editor defaulted to today`() {
        viewModel.openForCreate()

        val state = viewModel.editorState.value
        assertTrue(state.isVisible)
        assertFalse(state.isEditing)
        assertFalse(state.canDelete)
        assertEquals("", state.title)
        assertEquals(today, state.targetDate)
        assertEquals(CardTheme.DEFAULT.id, state.themeId)
    }

    @Test
    fun `openForEdit prefills the item and enables delete`() {
        val item = CountdownItem(
            id = 7L,
            title = "Launch",
            targetDate = LocalDate.of(2027, 4, 1),
            themeId = CardTheme.VIBRANT_ORANGE.id,
            createdAt = fixedNow,
        )

        viewModel.openForEdit(item)

        val state = viewModel.editorState.value
        assertTrue(state.isVisible)
        assertTrue(state.isEditing)
        assertTrue(state.canDelete)
        assertEquals(7L, state.editingId)
        assertEquals("Launch", state.title)
        assertEquals(LocalDate.of(2027, 4, 1), state.targetDate)
        assertEquals(CardTheme.VIBRANT_ORANGE, state.theme)
    }

    @Test
    fun `openForEdit normalizes an unknown theme so a real swatch is selected`() {
        val legacy = CountdownItem(
            id = 1L,
            title = "Legacy",
            targetDate = today,
            themeId = "retired_theme",
            createdAt = fixedNow,
        )

        viewModel.openForEdit(legacy)

        assertEquals(CardTheme.DEFAULT, viewModel.editorState.value.theme)
    }

    @Test
    fun `dismissEditor hides and clears the editor`() {
        viewModel.openForCreate()
        viewModel.onTitleChange("half typed")

        viewModel.dismissEditor()

        val state = viewModel.editorState.value
        assertFalse(state.isVisible)
        assertEquals("", state.title)
    }

    // --- Field changes --------------------------------------------------------

    @Test
    fun `onTitleChange updates the title and its length`() {
        viewModel.openForCreate()

        viewModel.onTitleChange("  Exam  ")

        val state = viewModel.editorState.value
        assertEquals("  Exam  ", state.title)
        // Length reflects the trimmed value, which is what the cap applies to.
        assertEquals(4, state.titleLength)
    }

    @Test
    fun `onTitleChange clears a pending error`() {
        viewModel.openForCreate()
        viewModel.save()
        assertEquals(TitleValidation.Blank, viewModel.editorState.value.titleError)

        viewModel.onTitleChange("N")

        assertNull(viewModel.editorState.value.titleError)
    }

    @Test
    fun `onThemeChange selects the theme`() {
        viewModel.openForCreate()

        viewModel.onThemeChange(CardTheme.MORANDI_GREEN)

        assertEquals(CardTheme.MORANDI_GREEN, viewModel.editorState.value.theme)
    }

    @Test
    fun `maxTitleLength is exposed for the counter`() {
        viewModel.openForCreate()

        assertEquals(CountdownItem.MAX_TITLE_LENGTH, viewModel.editorState.value.maxTitleLength)
    }

    // --- Save -----------------------------------------------------------------

    @Test
    fun `save persists a valid countdown and closes the editor`() = runTest(dispatcher) {
        createCountdown("Exam", today.plusDays(5), CardTheme.CLASSIC_BLACK)

        assertFalse(viewModel.editorState.value.isVisible)
        val stored = repository.observeAll().first()
        assertEquals(1, stored.size)
        assertEquals("Exam", stored.single().title)
        assertEquals(CardTheme.CLASSIC_BLACK.id, stored.single().themeId)
    }

    @Test
    fun `save with a blank title keeps the editor open and reports the error`() = runTest(dispatcher) {
        viewModel.openForCreate()
        viewModel.onTitleChange("   ")

        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.editorState.value
        assertTrue("editor should stay open on invalid input", state.isVisible)
        assertEquals(TitleValidation.Blank, state.titleError)
    }

    @Test
    fun `save with a blank title persists nothing`() = runTest(dispatcher) {
        viewModel.openForCreate()
        viewModel.onTitleChange("")
        viewModel.save()
        advanceUntilIdle()

        assertTrue(repository.observeAll().first().isEmpty())
    }

    @Test
    fun `save trims the stored title`() = runTest(dispatcher) {
        createCountdown("   Trip   ", today.plusDays(2))

        assertEquals("Trip", repository.observeAll().first().single().title)
    }

    @Test
    fun `save in edit mode updates instead of inserting`() = runTest(dispatcher) {
        createCountdown("Before", today.plusDays(3))
        val original = repository.observeAll().first().single()

        viewModel.openForEdit(original)
        viewModel.onTitleChange("After")
        viewModel.onThemeChange(CardTheme.MACARON_PINK)
        viewModel.save()
        advanceUntilIdle()

        val all = repository.observeAll().first()
        assertEquals(1, all.size)
        assertEquals("After", all.single().title)
        assertEquals(CardTheme.MACARON_PINK.id, all.single().themeId)
        // createdAt must survive an edit.
        assertEquals(original.createdAt, all.single().createdAt)
    }

    @Test
    fun `save accepts past today and future dates`() = runTest(dispatcher) {
        createCountdown("past", today.minusDays(4))
        createCountdown("today", today)
        createCountdown("future", today.plusDays(4))

        assertEquals(3, repository.observeAll().first().size)
    }

    // --- Delete ---------------------------------------------------------------

    @Test
    fun `deleteEditing removes the countdown and closes the editor`() = runTest(dispatcher) {
        createCountdown("Doomed", today.plusDays(1))
        val stored = repository.observeAll().first().single()

        viewModel.openForEdit(stored)
        viewModel.deleteEditing()
        advanceUntilIdle()

        assertTrue(repository.observeAll().first().isEmpty())
        assertFalse(viewModel.editorState.value.isVisible)
    }

    @Test
    fun `deleteEditing is a no-op while creating`() = runTest(dispatcher) {
        createCountdown("Keep me", today.plusDays(1))

        viewModel.openForCreate()
        viewModel.deleteEditing()
        advanceUntilIdle()

        assertEquals(1, repository.observeAll().first().size)
    }

    @Test
    fun `delete by id removes only that countdown`() = runTest(dispatcher) {
        createCountdown("keep", today.plusDays(1))
        createCountdown("remove", today.plusDays(2))
        val toRemove = repository.observeAll().first().first { it.title == "remove" }

        viewModel.delete(toRemove.id)
        advanceUntilIdle()

        val remaining = repository.observeAll().first()
        assertEquals(1, remaining.size)
        assertEquals("keep", remaining.single().title)
    }

    // --- List state -----------------------------------------------------------

    @Test
    fun `listState exposes cards ordered soonest first with status and theme`() = runTest(dispatcher) {
        createCountdown("later", today.plusDays(30), CardTheme.CLASSIC_BLACK)
        createCountdown("sooner", today.plusDays(3), CardTheme.MORANDI_GREEN)

        val state = viewModel.listState.first { !it.isLoading }

        assertEquals(listOf("sooner", "later"), state.cards.map { it.item.title })
        assertEquals(CountdownStatus.Upcoming(3), state.cards[0].status)
        assertEquals(CountdownStatus.Upcoming(30), state.cards[1].status)
        assertEquals(CardTheme.MORANDI_GREEN, state.cards[0].theme)
        assertEquals(CardTheme.CLASSIC_BLACK, state.cards[1].theme)
    }

    @Test
    fun `listState classifies today and past dates`() = runTest(dispatcher) {
        createCountdown("past", today.minusDays(6))
        createCountdown("today", today)

        val state = viewModel.listState.first { it.cards.size == 2 }
        val byTitle = state.cards.associateBy { it.item.title }

        assertEquals(CountdownStatus.Passed(6), byTitle.getValue("past").status)
        assertEquals(CountdownStatus.Today, byTitle.getValue("today").status)
    }

    @Test
    fun `listState reports empty once loaded with no data`() = runTest(dispatcher) {
        val state = viewModel.listState.first { !it.isLoading }

        assertTrue(state.isEmpty)
        assertTrue(state.cards.isEmpty())
    }

    @Test
    fun `listState is not empty while still loading`() {
        // Guards against the empty-state view flashing before the first emission.
        val initial = viewModel.listState.value

        assertTrue(initial.isLoading)
        assertFalse(initial.isEmpty)
    }

    // --- Background image -----------------------------------------------------

    @Test
    fun `a new countdown starts with no background image`() {
        viewModel.openForCreate()

        val state = viewModel.editorState.value
        assertNull(state.backgroundImageUri)
        assertFalse(state.hasBackgroundImage)
    }

    @Test
    fun `picking an image records it on the editor`() {
        viewModel.openForCreate()

        viewModel.onBackgroundImagePicked("content://media/42")

        val state = viewModel.editorState.value
        assertEquals("content://media/42", state.backgroundImageUri)
        assertTrue(state.hasBackgroundImage)
    }

    @Test
    fun `cancelling the picker leaves the current image alone`() {
        viewModel.openForCreate()
        viewModel.onBackgroundImagePicked("content://media/42")

        // A null pick is "the user backed out", not "clear it".
        viewModel.onBackgroundImagePicked(null)

        assertNull(viewModel.editorState.value.backgroundImageUri)
    }

    @Test
    fun `a blank picked uri is treated as no image`() {
        viewModel.openForCreate()

        viewModel.onBackgroundImagePicked("  ")

        assertFalse(viewModel.editorState.value.hasBackgroundImage)
    }

    @Test
    fun `clearing drops the picked image`() {
        viewModel.openForCreate()
        viewModel.onBackgroundImagePicked("content://media/42")

        viewModel.clearBackgroundImage()

        assertNull(viewModel.editorState.value.backgroundImageUri)
        assertFalse(viewModel.editorState.value.hasBackgroundImage)
    }

    @Test
    fun `saving persists the picked image`() = runTest(dispatcher) {
        viewModel.openForCreate()
        viewModel.onTitleChange("Trip")
        viewModel.onBackgroundImagePicked("file:///data/bg.jpg")

        viewModel.save()
        advanceUntilIdle()

        val stored = repository.observeAll().first().single()
        assertEquals("file:///data/bg.jpg", stored.backgroundImageUri)
    }

    @Test
    fun `opening an existing countdown for edit loads its image`() = runTest(dispatcher) {
        val item = CountdownItem(
            id = 3L,
            title = "Trip",
            targetDate = today.plusDays(4),
            themeId = CardTheme.DEFAULT.id,
            backgroundImageUri = "file:///data/bg.jpg",
            createdAt = fixedNow,
        )

        viewModel.openForEdit(item)

        assertEquals("file:///data/bg.jpg", viewModel.editorState.value.backgroundImageUri)
        assertTrue(viewModel.editorState.value.hasBackgroundImage)
    }

    @Test
    fun `clearing an existing image and saving removes it`() = runTest(dispatcher) {
        viewModel.openForCreate()
        viewModel.onTitleChange("Trip")
        viewModel.onBackgroundImagePicked("file:///data/bg.jpg")
        viewModel.save()
        advanceUntilIdle()

        val saved = repository.observeAll().first().single()
        viewModel.openForEdit(saved)
        viewModel.clearBackgroundImage()
        viewModel.save()
        advanceUntilIdle()

        assertNull(repository.observeAll().first().single().backgroundImageUri)
    }

    @Test
    fun `dismissing the editor discards a picked image`() {
        viewModel.openForCreate()
        viewModel.onBackgroundImagePicked("content://media/42")

        viewModel.dismissEditor()
        viewModel.openForCreate()

        assertNull(viewModel.editorState.value.backgroundImageUri)
    }
}
