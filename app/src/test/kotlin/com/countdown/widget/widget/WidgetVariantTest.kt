package com.countdown.widget.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the three declared sizes to the spec's sizing and adaptation rules.
 *
 * These are plain data assertions rather than render tests: they catch a variant
 * being retuned in a way that contradicts section 6 without needing a widget host.
 */
class WidgetVariantTest {

    @Test
    fun `exactly four variants are declared`() {
        assertEquals(4, WidgetVariant.entries.size)
    }

    @Test
    fun `grid sizes match the declared columns by rows`() {
        assertEquals(2, WidgetVariant.COMPACT.columns)
        assertEquals(3, WidgetVariant.STANDARD.columns)
        assertEquals(4, WidgetVariant.WIDE.columns)
        assertEquals(3, WidgetVariant.LARGE.columns)
    }

    @Test
    fun `large is the only variant taller than two rows`() {
        assertEquals(3, WidgetVariant.LARGE.rows)

        listOf(WidgetVariant.COMPACT, WidgetVariant.STANDARD, WidgetVariant.WIDE)
            .forEach { variant ->
                assertEquals("${variant.name} must be 2 rows", 2, variant.rows)
            }
    }

    @Test
    fun `large is square`() {
        assertEquals(WidgetVariant.LARGE.columns, WidgetVariant.LARGE.rows)
    }

    @Test
    fun `no variant is taller than it is wide`() {
        WidgetVariant.entries.forEach { variant ->
            assertTrue("${variant.name} is taller than wide", variant.columns >= variant.rows)
        }
    }

    // --- Compact: high-frequency information only -----------------------------

    @Test
    fun `compact omits the date line`() {
        assertFalse(WidgetVariant.COMPACT.showsDate)
    }

    @Test
    fun `compact omits interactive controls`() {
        assertFalse(
            "compact is specified to carry no interactive controls",
            WidgetVariant.COMPACT.showsPagerControls,
        )
    }

    @Test
    fun `compact omits secondary text`() {
        assertFalse(
            "compact is the bare figure and a title, with no secondary text",
            WidgetVariant.COMPACT.showsQualifier,
        )
    }

    @Test
    fun `compact truncates the title to a single line`() {
        assertEquals(1, WidgetVariant.COMPACT.titleMaxLines)
    }

    // --- Standard and wide: full layout ---------------------------------------

    @Test
    fun `larger variants show the date and full title`() {
        LARGER_VARIANTS.forEach { variant ->
            assertTrue("${variant.name} must show the date", variant.showsDate)
            assertTrue("${variant.name} must not truncate", variant.titleMaxLines > 1)
        }
    }

    @Test
    fun `larger variants have room for interactive controls`() {
        LARGER_VARIANTS.forEach { variant ->
            assertTrue(variant.name, variant.showsPagerControls)
            assertTrue(variant.name, variant.showsQualifier)
        }
    }

    @Test
    fun `every variant with controls covers the sizes paging was reported broken on`() {
        // 3x2, 4x2, and 3x3 are the sizes the arrows must be present on.
        listOf(WidgetVariant.STANDARD, WidgetVariant.WIDE, WidgetVariant.LARGE)
            .forEach { variant ->
                assertTrue(
                    "${variant.name} must offer paging controls",
                    variant.showsPagerControls,
                )
            }
    }

    // --- Large: the standard layout with room to breathe ----------------------

    @Test
    fun `large carries the largest type in the range`() {
        WidgetVariant.entries.filter { it != WidgetVariant.LARGE }.forEach { other ->
            assertTrue(
                "LARGE figure must exceed ${other.name}",
                WidgetVariant.LARGE.figureSize.value > other.figureSize.value,
            )
            assertTrue(
                "LARGE title must be at least ${other.name}",
                WidgetVariant.LARGE.titleSize.value >= other.titleSize.value,
            )
        }
    }

    @Test
    fun `large allows a third title line`() {
        assertEquals(3, WidgetVariant.LARGE.titleMaxLines)
    }

    @Test
    fun `large stacks rather than arranging horizontally`() {
        // The extra row buys vertical room; it does not become a wide layout.
        assertFalse(WidgetVariant.LARGE.isHorizontal)
    }

    @Test
    fun `large adds no content standard does not have`() {
        assertEquals(WidgetVariant.STANDARD.showsDate, WidgetVariant.LARGE.showsDate)
        assertEquals(WidgetVariant.STANDARD.showsQualifier, WidgetVariant.LARGE.showsQualifier)
    }

    // --- Title legibility -----------------------------------------------------

    @Test
    fun `every title is large enough to read at arm's length`() {
        // The real-device complaint was that titles read as fine print. 16sp is
        // the floor that fixed it; a future tweak must not slip back under it.
        WidgetVariant.entries.forEach { variant ->
            assertTrue(
                "${variant.name} title ${variant.titleSize} is too small",
                variant.titleSize.value >= 16f,
            )
        }
    }

    @Test
    fun `the title never overtakes the figure`() {
        WidgetVariant.entries.forEach { variant ->
            assertTrue(
                "${variant.name} title must stay below its figure",
                variant.titleSize.value < variant.figureSize.value,
            )
        }
    }

    @Test
    fun `only wide arranges the figure horizontally`() {
        assertTrue(WidgetVariant.WIDE.isHorizontal)
        assertFalse(WidgetVariant.COMPACT.isHorizontal)
        assertFalse(WidgetVariant.STANDARD.isHorizontal)
    }

    // --- The figure is always the primary element -----------------------------

    @Test
    fun `the day figure outsizes the title in every variant`() {
        WidgetVariant.entries.forEach { variant ->
            assertTrue(
                "${variant.name}: the figure must be the largest element",
                variant.figureSize.value > variant.titleSize.value,
            )
        }
    }

    @Test
    fun `the figure never shrinks as the widget grows`() {
        assertTrue(
            WidgetVariant.STANDARD.figureSize.value >= WidgetVariant.COMPACT.figureSize.value,
        )
        assertTrue(
            WidgetVariant.WIDE.figureSize.value >= WidgetVariant.STANDARD.figureSize.value,
        )
        assertTrue(
            WidgetVariant.LARGE.figureSize.value >= WidgetVariant.STANDARD.figureSize.value,
        )
    }

    private companion object {
        /** The variants specified to carry full detail and interactive controls. */
        val LARGER_VARIANTS = listOf(
            WidgetVariant.STANDARD,
            WidgetVariant.WIDE,
            WidgetVariant.LARGE,
        )
    }
}
