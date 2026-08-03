package com.countdown.widget.domain

import com.countdown.widget.data.CountdownItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleValidationTest {

    @Test
    fun `ordinary title is valid`() {
        assertEquals(TitleValidation.Valid("Final exam"), TitleValidation.of("Final exam"))
    }

    @Test
    fun `title is trimmed`() {
        assertEquals(TitleValidation.Valid("Trip"), TitleValidation.of("   Trip   "))
    }

    @Test
    fun `empty title is blank`() {
        assertEquals(TitleValidation.Blank, TitleValidation.of(""))
    }

    @Test
    fun `whitespace only title is blank`() {
        assertEquals(TitleValidation.Blank, TitleValidation.of("    "))
        assertEquals(TitleValidation.Blank, TitleValidation.of("\t\n "))
    }

    @Test
    fun `title at the length cap is valid`() {
        val exactly50 = "a".repeat(CountdownItem.MAX_TITLE_LENGTH)

        assertEquals(TitleValidation.Valid(exactly50), TitleValidation.of(exactly50))
    }

    @Test
    fun `title one over the cap is rejected`() {
        val tooLong = "a".repeat(CountdownItem.MAX_TITLE_LENGTH + 1)

        assertEquals(TitleValidation.TooLong(51), TitleValidation.of(tooLong))
    }

    @Test
    fun `length is measured after trimming`() {
        // 50 characters plus surrounding spaces is still valid: the spaces go away.
        val padded = "  " + "b".repeat(CountdownItem.MAX_TITLE_LENGTH) + "  "

        assertTrue(TitleValidation.of(padded).isValid)
    }

    @Test
    fun `isValid reflects the outcome`() {
        assertTrue(TitleValidation.of("ok").isValid)
        assertFalse(TitleValidation.of("").isValid)
        assertFalse(TitleValidation.of("x".repeat(80)).isValid)
    }
}
