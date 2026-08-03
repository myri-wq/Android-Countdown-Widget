package com.countdown.widget.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.countdown.widget.data.AppDatabase
import com.countdown.widget.data.BackgroundImageStore
import com.countdown.widget.data.CountdownItem
import com.countdown.widget.domain.CardTheme
import com.countdown.widget.domain.CountdownRepository
import com.countdown.widget.domain.CountdownStatus
import com.countdown.widget.domain.DefaultCountdownRepository
import com.countdown.widget.domain.SaveResult
import com.countdown.widget.domain.TitleValidation
import com.countdown.widget.widget.CountdownGlanceWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

/** One countdown, together with everything the card needs to render it. */
data class CountdownCard(
    val item: CountdownItem,
    val status: CountdownStatus,
    val theme: CardTheme,
) {
    val id: Long get() = item.id
}

/** State of the list screen. */
data class ListUiState(
    val cards: List<CountdownCard> = emptyList(),
    val isLoading: Boolean = true,
) {
    val isEmpty: Boolean get() = !isLoading && cards.isEmpty()
}

/**
 * State of the add/edit dialog.
 *
 * [editingId] being null means "creating"; a non-null value means "editing", which
 * is also what enables the delete action.
 */
data class EditorUiState(
    val isVisible: Boolean = false,
    val editingId: Long? = null,
    val title: String = "",
    val targetDate: LocalDate = LocalDate.now(),
    val themeId: String = CardTheme.DEFAULT.id,
    /**
     * URI of the chosen background photo, or null for the theme colour.
     *
     * While the editor is open this may still be the picker's `content://` URI; it
     * is copied into app storage on save.
     */
    val backgroundImageUri: String? = null,
    val titleError: TitleValidation? = null,
) {
    val hasBackgroundImage: Boolean get() = !backgroundImageUri.isNullOrBlank()
    val isEditing: Boolean get() = editingId != null
    val canDelete: Boolean get() = isEditing
    val theme: CardTheme get() = CardTheme.fromId(themeId)
    val titleLength: Int get() = title.trim().length
    val maxTitleLength: Int get() = CountdownItem.MAX_TITLE_LENGTH
}

/**
 * Holds list and editor state for the in-app UI.
 *
 * `today` is read through [clock] whenever state is recomputed rather than being
 * captured once, so the day counts stay honest across a rollover while the app
 * sits in the background.
 */
class CountdownViewModel(
    private val repository: CountdownRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
    /**
     * Copies picked photos into app storage on save. Optional so tests can run
     * without a filesystem; absent, the picked URI is stored as-is.
     */
    private val imageStore: BackgroundImageStore? = null,
) : ViewModel() {

    /** Bumped to force a recompute of the day counts, e.g. after date rollover. */
    private val refreshTicks = MutableStateFlow(0)

    val listState: StateFlow<ListUiState> =
        combine(repository.observeAll(), refreshTicks) { items, _ ->
            val today = LocalDate.now(clock)
            ListUiState(
                cards = items.map { item ->
                    CountdownCard(
                        item = item,
                        status = repository.statusOf(item, today),
                        theme = repository.themeOf(item),
                    )
                },
                isLoading = false,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ListUiState(),
        )

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    /** Recomputes derived state. Call when the date may have changed. */
    fun refresh() {
        refreshTicks.update { it + 1 }
    }

    // --- Editor lifecycle -----------------------------------------------------

    fun openForCreate() {
        _editorState.value = EditorUiState(
            isVisible = true,
            editingId = null,
            title = "",
            targetDate = LocalDate.now(clock),
            themeId = CardTheme.DEFAULT.id,
        )
    }

    fun openForEdit(item: CountdownItem) {
        _editorState.value = EditorUiState(
            isVisible = true,
            editingId = item.id,
            title = item.title,
            targetDate = item.targetDate,
            // Normalised so the picker highlights a real swatch even if the row
            // carries a theme id this release no longer knows.
            themeId = CardTheme.fromId(item.themeId).id,
            backgroundImageUri = item.backgroundImageUri,
        )
    }

    fun dismissEditor() {
        _editorState.value = EditorUiState()
    }

    // --- Editor field changes -------------------------------------------------

    /** Updates the title, clearing any error so it does not nag mid-typing. */
    fun onTitleChange(title: String) {
        _editorState.update { it.copy(title = title, titleError = null) }
    }

    fun onTargetDateChange(date: LocalDate) {
        _editorState.update { it.copy(targetDate = date) }
    }

    fun onThemeChange(theme: CardTheme) {
        _editorState.update { it.copy(themeId = theme.id) }
    }

    /**
     * Records the photo the user picked. [uri] is the picker's URI; it is not
     * copied into app storage until save, so cancelling costs nothing.
     */
    fun onBackgroundImagePicked(uri: String?) {
        _editorState.update { it.copy(backgroundImageUri = uri?.takeIf { u -> u.isNotBlank() }) }
    }

    /** Drops the background photo, returning the countdown to its theme colour. */
    fun clearBackgroundImage() {
        _editorState.update { it.copy(backgroundImageUri = null) }
    }

    // --- Commands -------------------------------------------------------------

    /**
     * Validates and saves the editor's contents.
     *
     * On invalid input the dialog stays open carrying the error; on success it closes.
     */
    fun save() {
        val state = _editorState.value
        val validation = TitleValidation.of(state.title)
        if (validation !is TitleValidation.Valid) {
            _editorState.update { it.copy(titleError = validation) }
            return
        }

        viewModelScope.launch {
            val storedUri = persistBackgroundImage(state)

            val result = if (state.editingId == null) {
                repository.add(state.title, state.targetDate, state.themeId, storedUri)
            } else {
                repository.update(
                    state.editingId,
                    state.title,
                    state.targetDate,
                    state.themeId,
                    storedUri,
                )
            }

            when (result) {
                is SaveResult.Saved -> dismissEditor()
                is SaveResult.Invalid -> _editorState.update { it.copy(titleError = result.title) }
                // The row vanished under us; nothing left to edit.
                SaveResult.NotFound -> dismissEditor()
            }
        }
    }

    /**
     * Copies a newly picked photo into app storage, returning the URI to persist.
     *
     * A value already inside the store is passed straight through: re-copying on
     * every unrelated edit would churn the file for no reason. When no store is
     * configured, or the copy fails, the incoming value is used as-is - a countdown
     * must still be savable even if its image could not be kept.
     */
    private fun persistBackgroundImage(state: EditorUiState): String? {
        val picked = state.backgroundImageUri?.takeIf { it.isNotBlank() } ?: return null
        val store = imageStore ?: return picked
        if (store.exists(picked)) return picked

        val key = state.editingId?.toString() ?: "new_${clock.millis()}"
        return store.save(Uri.parse(picked), key) ?: picked
    }

    /** Deletes the countdown being edited. No-op while creating. */
    fun deleteEditing() {
        val id = _editorState.value.editingId ?: return
        viewModelScope.launch {
            repository.delete(id)
            dismissEditor()
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Factory wiring the ViewModel to the app database. */
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val dao = AppDatabase.getInstance(application).countdownDao()
                    val imageStore = BackgroundImageStore(application)
                    val repository = DefaultCountdownRepository(
                        dao = dao,
                        // Any add/edit/delete re-renders every placed widget.
                        widgetRefresher = {
                            CountdownGlanceWidget.updateAllInstances(application)
                        },
                        imageStore = imageStore,
                    )
                    return CountdownViewModel(
                        repository = repository,
                        imageStore = imageStore,
                    ) as T
                }
            }
    }
}
