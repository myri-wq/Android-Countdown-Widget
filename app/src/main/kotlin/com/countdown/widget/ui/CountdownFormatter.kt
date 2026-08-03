package com.countdown.widget.ui

import android.content.Context
import com.countdown.widget.R
import com.countdown.widget.domain.CountdownStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Turns a [CountdownStatus] into display strings.
 *
 * Split out from the composables so the widget can reuse the same wording, and
 * so the presentation rules are assertable without rendering anything.
 */
object CountdownFormatter {

    /**
     * Dates are formatted from an explicit Chinese pattern rather than through
     * `ofLocalizedDate`, which follows the device locale: on an English device that
     * would print "Jul 30, 2026" beside otherwise Chinese copy.
     */
    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern(DATE_PATTERN, Locale.SIMPLIFIED_CHINESE)

    /**
     * The large figure on the card: a bare number for upcoming and passed
     * countdowns, or the "today" word when the target is today.
     */
    fun primaryText(context: Context, status: CountdownStatus): String = when (status) {
        is CountdownStatus.Today -> context.getString(R.string.countdown_today)
        is CountdownStatus.Upcoming, is CountdownStatus.Passed -> status.days.toString()
    }

    /** The qualifier under the figure: "days left", "days elapsed", or nothing for today. */
    fun qualifierText(context: Context, status: CountdownStatus): String? = when (status) {
        is CountdownStatus.Today -> null
        is CountdownStatus.Upcoming -> context.resources.getQuantityString(
            R.plurals.countdown_days_remaining,
            status.days,
        )
        is CountdownStatus.Passed -> context.resources.getQuantityString(
            R.plurals.countdown_days_elapsed,
            status.days,
        )
    }

    /** Full phrase, for content descriptions and compact contexts. */
    fun describe(context: Context, status: CountdownStatus): String = when (status) {
        is CountdownStatus.Today -> context.getString(R.string.countdown_today)
        is CountdownStatus.Upcoming -> context.resources.getQuantityString(
            R.plurals.countdown_remaining_phrase,
            status.days,
            status.days,
        )
        is CountdownStatus.Passed -> context.resources.getQuantityString(
            R.plurals.countdown_elapsed_phrase,
            status.days,
            status.days,
        )
    }

    fun formatDate(date: LocalDate): String = date.format(dateFormatter)

    /**
     * Kept in code rather than in `strings.xml` because [formatDate] takes no
     * `Context` to resolve a resource against, and the product ships one locale.
     */
    private const val DATE_PATTERN = "yyyy年M月d日"
}
