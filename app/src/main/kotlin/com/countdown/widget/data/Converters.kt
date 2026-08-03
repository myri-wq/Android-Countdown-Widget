package com.countdown.widget.data

import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate

/**
 * Room type converters for the `java.time` values on [CountdownItem].
 *
 * [LocalDate] is stored as an ISO-8601 `yyyy-MM-dd` string so rows stay readable
 * and sort correctly with a plain `ORDER BY`. [Instant] is stored as epoch
 * milliseconds.
 */
class Converters {

    @TypeConverter
    fun localDateToString(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun stringToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun instantToEpochMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun epochMillisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
}
