package com.countdown.widget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardThemeTest {

    @Test
    fun `there are exactly six built-in themes`() {
        assertEquals(6, CardTheme.entries.size)
    }

    @Test
    fun `theme ids are unique`() {
        val ids = CardTheme.entries.map { it.id }

        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `every theme resolves from its own id`() {
        CardTheme.entries.forEach { theme ->
            assertEquals(theme, CardTheme.fromId(theme.id))
        }
    }

    @Test
    fun `unknown id falls back to the default rather than throwing`() {
        assertEquals(CardTheme.DEFAULT, CardTheme.fromId("no_such_theme"))
    }

    @Test
    fun `null id falls back to the default`() {
        assertEquals(CardTheme.DEFAULT, CardTheme.fromId(null))
    }

    @Test
    fun `isKnown distinguishes real ids from junk`() {
        assertTrue(CardTheme.isKnown(CardTheme.MACARON_PINK.id))
        assertFalse(CardTheme.isKnown("macaron_puce"))
        assertFalse(CardTheme.isKnown(null))
        assertFalse(CardTheme.isKnown(""))
    }

    @Test
    fun `every theme distinguishes primary from secondary text`() {
        // Secondary text collapsing into primary would silently flatten the card
        // hierarchy, which is the whole point of having both roles.
        CardTheme.entries.forEach { theme ->
            assertNotEquals(
                "theme ${theme.id} has identical text and secondaryText",
                theme.textArgb,
                theme.secondaryTextArgb,
            )
        }
    }

    @Test
    fun `every colour is fully opaque`() {
        CardTheme.entries.forEach { theme ->
            listOf(theme.backgroundArgb, theme.textArgb, theme.secondaryTextArgb).forEach { argb ->
                assertEquals(
                    "theme ${theme.id} has a non-opaque colour",
                    0xFFL,
                    (argb shr 24) and 0xFFL,
                )
            }
        }
    }

    @Test
    fun `exactly one theme is dynamic`() {
        assertEquals(1, CardTheme.entries.count { it.dynamic })
        assertTrue(CardTheme.SYSTEM_DYNAMIC.dynamic)
    }

    @Test
    fun `default theme is pure white`() {
        assertEquals(CardTheme.PURE_WHITE, CardTheme.DEFAULT)
    }

    // --- Background photo scrim -----------------------------------------------

    @Test
    fun `every theme declares a scrim`() {
        // Mandatory, not styling: without it a user's photo can leave the theme's
        // text with no contrast at all.
        CardTheme.entries.forEach { theme ->
            assertTrue("${theme.name} scrim must be visible", theme.scrim.alpha > 0f)
        }
    }

    @Test
    fun `no scrim is fully opaque`() {
        // A fully opaque scrim would hide the photo the user chose.
        CardTheme.entries.forEach { theme ->
            assertTrue("${theme.name} scrim hides the photo", theme.scrim.alpha < 1f)
        }
    }

    @Test
    fun `the scrim opposes the theme's text colour`() {
        CardTheme.entries.forEach { theme ->
            val textLuminance = CardTheme.relativeLuminance(theme.textArgb)
            val scrimLuminance = CardTheme.relativeLuminance(theme.scrimArgb)

            assertTrue(
                "${theme.name}: scrim and text are both ${if (textLuminance > 0.5) "light" else "dark"}",
                (textLuminance > 0.5) != (scrimLuminance > 0.5),
            )
        }
    }

    @Test
    fun `a dark-text theme gets a light scrim`() {
        // Pure white's text is near-black, so it needs the photo lightened.
        assertFalse(CardTheme.PURE_WHITE.hasLightText)
        assertTrue(CardTheme.relativeLuminance(CardTheme.PURE_WHITE.scrimArgb) > 0.5)
    }

    @Test
    fun `a light-text theme gets a dark scrim`() {
        assertTrue(CardTheme.CLASSIC_BLACK.hasLightText)
        assertTrue(CardTheme.relativeLuminance(CardTheme.CLASSIC_BLACK.scrimArgb) < 0.5)
    }

    @Test
    fun `light text is detected from the text colour`() {
        assertTrue(CardTheme.VIBRANT_ORANGE.hasLightText)
        assertFalse(CardTheme.MORANDI_GREEN.hasLightText)
        assertFalse(CardTheme.MACARON_PINK.hasLightText)
    }

    @Test
    fun `relative luminance brackets black and white`() {
        assertEquals(0.0, CardTheme.relativeLuminance(0xFF000000), 0.001)
        assertEquals(1.0, CardTheme.relativeLuminance(0xFFFFFFFF), 0.001)
    }
}
