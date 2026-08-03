package com.countdown.widget.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The whole-day relationship between today and a countdown's target date.
 *
 * This is the single place the day count is derived, so the in-app list and the
 * widget cannot disagree. Nothing here is persisted: the count is always
 * recomputed from the current date, which is what makes it correct across
 * midnight rollover.
 */
sealed interface CountdownStatus {

    /** Whole calendar days between today and the target date. Always >= 0. */
    val days: Int

    /** Target date is in the future. */
    data class Upcoming(override val days: Int) : CountdownStatus

    /** Target date is today. Presented as "today", never as "0 days". */
    data object Today : CountdownStatus {
        override val days: Int = 0
    }

    /** Target date has passed. [days] is how many days have elapsed since. */
    data class Passed(override val days: Int) : CountdownStatus

    companion object {
        /**
         * Classifies [targetDate] relative to [today], both as calendar dates.
         *
         * [today] is a parameter rather than read from the clock so callers
         * control the timezone in which "today" is resolved, and so this stays
         * testable without a fake clock.
         */
        fun of(targetDate: LocalDate, today: LocalDate): CountdownStatus {
            val delta = ChronoUnit.DAYS.between(today, targetDate)
            return when {
                delta > 0L -> Upcoming(delta.toInt())
                delta == 0L -> Today
                else -> Passed((-delta).toInt())
            }
        }
    }
}
