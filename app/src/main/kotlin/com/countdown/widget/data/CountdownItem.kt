package com.countdown.widget.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

/**
 * A single countdown, and the only persisted aggregate in the app.
 *
 * [targetDate] is a calendar date rather than an instant on purpose: a countdown
 * is a whole-day count, so storing a timestamp would bake in a timezone
 * interpretation that has no correct answer.
 */
@Entity(tableName = "countdown_items")
data class CountdownItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = UNSAVED_ID,

    val title: String,

    /** Stored as an ISO-8601 `yyyy-MM-dd` string. May be past, today, or future. */
    @ColumnInfo(name = "target_date")
    val targetDate: LocalDate,

    /** Identifier of a built-in theme. A string so theme reordering cannot repoint rows. */
    @ColumnInfo(name = "theme_id")
    val themeId: String,

    /**
     * URI of the user's chosen background photo, or `null` to use the theme's flat
     * colour. Defaulted so every existing construction site stays valid.
     *
     * This points at the app's own copy of the image in internal storage, not at
     * the `content://` URI the photo picker returned: a picker grant is temporary
     * and would leave a placed widget unable to read its background after reboot.
     */
    @ColumnInfo(name = "background_image_uri")
    val backgroundImageUri: String? = null,

    /** Set once at creation and never mutated. Tiebreaker when target dates match. */
    @ColumnInfo(name = "created_at")
    val createdAt: Instant,
) {
    companion object {
        /** Id of an item that has not been persisted yet. */
        const val UNSAVED_ID: Long = 0L

        /** Upper bound on [title] length, to keep widget layout predictable. */
        const val MAX_TITLE_LENGTH: Int = 50
    }
}
