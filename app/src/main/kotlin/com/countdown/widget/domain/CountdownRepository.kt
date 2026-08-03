package com.countdown.widget.domain

import com.countdown.widget.data.CountdownItem
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Countdown reads, writes, and the rules that govern them.
 *
 * This is the boundary where validation is enforced: the DAO deliberately does
 * not validate, so every write path goes through here.
 */
interface CountdownRepository {

    /** All countdowns, soonest target date first. */
    fun observeAll(): Flow<List<CountdownItem>>

    /** Emits the countdown with [id], or `null` once it no longer exists. */
    fun observeById(id: Long): Flow<CountdownItem?>

    suspend fun getById(id: Long): CountdownItem?

    /**
     * Creates a countdown.
     *
     * @return the new id, or a [SaveResult.Invalid] describing why nothing was
     *   persisted.
     */
    suspend fun add(
        title: String,
        targetDate: LocalDate,
        themeId: String,
        backgroundImageUri: String? = null,
    ): SaveResult

    /** Updates an existing countdown, leaving `createdAt` untouched. */
    suspend fun update(
        id: Long,
        title: String,
        targetDate: LocalDate,
        themeId: String,
        backgroundImageUri: String? = null,
    ): SaveResult

    suspend fun delete(id: Long)

    /** Classifies [item] against [today]. */
    fun statusOf(item: CountdownItem, today: LocalDate): CountdownStatus

    /** Resolves [item]'s theme, falling back to the default for unknown ids. */
    fun themeOf(item: CountdownItem): CardTheme
}

/** Result of a validated write. */
sealed interface SaveResult {

    /** Write succeeded; [id] is the affected row. */
    data class Saved(val id: Long) : SaveResult

    /** Nothing was persisted. [title] carries the reason when the title was at fault. */
    data class Invalid(val title: TitleValidation) : SaveResult

    /** The targeted countdown no longer exists. */
    data object NotFound : SaveResult
}
