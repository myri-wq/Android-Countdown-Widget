package com.countdown.widget.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Reads and writes for [CountdownItem].
 *
 * Reads are exposed as [Flow] so the Compose UI and the Glance widget observe the
 * same source and cannot drift apart. Ordering lives in the queries rather than
 * at call sites, so every caller gets the ordering the spec requires: soonest
 * target date first, with creation order as the tiebreaker.
 */
@Dao
interface CountdownDao {

    /** All countdowns, soonest target date first, `createdAt` breaking ties. */
    @Query(
        """
        SELECT * FROM countdown_items
        ORDER BY target_date ASC, created_at ASC
        """
    )
    fun observeAll(): Flow<List<CountdownItem>>

    /** Emits the countdown with [id], or `null` once it no longer exists. */
    @Query("SELECT * FROM countdown_items WHERE id = :id")
    fun observeById(id: Long): Flow<CountdownItem?>

    /** One-shot read, for callers without a lifecycle to collect on. */
    @Query("SELECT * FROM countdown_items WHERE id = :id")
    suspend fun getById(id: Long): CountdownItem?

    @Query(
        """
        SELECT * FROM countdown_items
        ORDER BY target_date ASC, created_at ASC
        """
    )
    suspend fun getAll(): List<CountdownItem>

    @Query("SELECT COUNT(*) FROM countdown_items")
    suspend fun count(): Int

    /** Inserts [item] and returns its generated id. */
    @Insert
    suspend fun insert(item: CountdownItem): Long

    @Update
    suspend fun update(item: CountdownItem)

    /** Inserts when [CountdownItem.id] is unsaved, updates otherwise. */
    @Upsert
    suspend fun upsert(item: CountdownItem): Long

    @Delete
    suspend fun delete(item: CountdownItem)

    /** Deletes by id. Returns the number of rows removed: 0 if none matched. */
    @Query("DELETE FROM countdown_items WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
