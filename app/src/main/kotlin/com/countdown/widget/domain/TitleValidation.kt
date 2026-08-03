package com.countdown.widget.domain

import com.countdown.widget.data.CountdownItem

/**
 * Outcome of validating a countdown title.
 *
 * Kept as a result type rather than an exception because a blank title is an
 * expected user state that the editor renders as an inline error, not a fault.
 */
sealed interface TitleValidation {

    /** [value] is the trimmed title, safe to persist. */
    data class Valid(val value: String) : TitleValidation

    data object Blank : TitleValidation

    /** Trimmed length exceeded [CountdownItem.MAX_TITLE_LENGTH]. */
    data class TooLong(val length: Int) : TitleValidation

    val isValid: Boolean get() = this is Valid

    companion object {
        /** Validates [raw] against the title rules: non-blank once trimmed, <= 50 chars. */
        fun of(raw: String): TitleValidation {
            val trimmed = raw.trim()
            return when {
                trimmed.isEmpty() -> Blank
                trimmed.length > CountdownItem.MAX_TITLE_LENGTH -> TooLong(trimmed.length)
                else -> Valid(trimmed)
            }
        }
    }
}
