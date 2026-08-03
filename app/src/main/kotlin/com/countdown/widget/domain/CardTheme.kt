package com.countdown.widget.domain

import androidx.compose.ui.graphics.Color
import com.countdown.widget.R

/**
 * A built-in card colour theme.
 *
 * Colours are held as raw ARGB longs rather than Compose [Color] values so this
 * type stays usable from the Glance widget, which composes against a different
 * colour type. [background], [text], and [secondaryText] are the three roles the
 * card layout needs.
 *
 * @property id stable identifier persisted on `CountdownItem.themeId`. Never
 *   change an existing id: doing so would repoint stored rows at a different theme.
 * @property dynamic when true, the theme defers to the platform's dynamic colour
 *   scheme and the literal colours here are only a fallback for API levels or
 *   surfaces where dynamic colour is unavailable.
 */
enum class CardTheme(
    val id: String,
    val backgroundArgb: Long,
    val textArgb: Long,
    val secondaryTextArgb: Long,
    val dynamic: Boolean = false,
) {
    /** Pure white - the default. */
    PURE_WHITE(
        id = "pure_white",
        backgroundArgb = 0xFFFFFFFF,
        textArgb = 0xFF1A1A1A,
        secondaryTextArgb = 0xFF6B6B6B,
    ),

    /** Classic black. */
    CLASSIC_BLACK(
        id = "classic_black",
        backgroundArgb = 0xFF1C1C1E,
        textArgb = 0xFFF5F5F7,
        secondaryTextArgb = 0xFFA1A1A6,
    ),

    /** Vibrant orange. */
    VIBRANT_ORANGE(
        id = "vibrant_orange",
        backgroundArgb = 0xFFFF7A3D,
        textArgb = 0xFFFFFFFF,
        secondaryTextArgb = 0xFFFFE3D4,
    ),

    /** Macaron pink. */
    MACARON_PINK(
        id = "macaron_pink",
        backgroundArgb = 0xFFF8C8D8,
        textArgb = 0xFF5C2E3E,
        secondaryTextArgb = 0xFF9A6B7B,
    ),

    /** Morandi green - muted, low saturation. */
    MORANDI_GREEN(
        id = "morandi_green",
        backgroundArgb = 0xFF9CAF9F,
        textArgb = 0xFF20302A,
        secondaryTextArgb = 0xFF4F6157,
    ),

    /** System dynamic colour, with a neutral fallback baked in. */
    SYSTEM_DYNAMIC(
        id = "system_dynamic",
        backgroundArgb = 0xFFE7E0EC,
        textArgb = 0xFF1D1B20,
        secondaryTextArgb = 0xFF49454F,
        dynamic = true,
    ),
    ;

    /** String resource holding this theme's display name. */
    val labelRes: Int
        get() = when (this) {
            PURE_WHITE -> R.string.theme_pure_white
            CLASSIC_BLACK -> R.string.theme_classic_black
            VIBRANT_ORANGE -> R.string.theme_vibrant_orange
            MACARON_PINK -> R.string.theme_macaron_pink
            MORANDI_GREEN -> R.string.theme_morandi_green
            SYSTEM_DYNAMIC -> R.string.theme_system_dynamic
        }

    val background: Color get() = Color(backgroundArgb)
    val text: Color get() = Color(textArgb)
    val secondaryText: Color get() = Color(secondaryTextArgb)

    /**
     * True when this theme's foreground text is light, and therefore needs a dark
     * surface behind it.
     *
     * Computed from the text colour's relative luminance rather than declared per
     * theme, so adding a theme cannot forget to set it.
     */
    val hasLightText: Boolean get() = relativeLuminance(textArgb) > 0.5

    /**
     * Overlay drawn between a user's background photo and the content.
     *
     * A gallery photo can be any brightness, so the scrim is what guarantees the
     * theme's text colour still has contrast. It opposes the text: light text gets
     * a dark scrim, dark text a light one. Without it, legibility would depend on
     * whichever image the user happened to pick.
     */
    val scrim: Color get() = Color(scrimArgb)

    /** [scrim] as a raw ARGB long, for the Glance side and for assertions. */
    val scrimArgb: Long
        get() = if (hasLightText) SCRIM_DARK_ARGB else SCRIM_LIGHT_ARGB

    companion object {
        /** Theme applied when a stored id matches nothing known. */
        val DEFAULT: CardTheme = PURE_WHITE

        /** ~55% black, behind light text. */
        private const val SCRIM_DARK_ARGB: Long = 0x8C000000

        /** ~62% white, behind dark text. Lighter text needs less help than dark. */
        private const val SCRIM_LIGHT_ARGB: Long = 0x9EFFFFFF

        /**
         * Relative luminance of an ARGB colour, using the sRGB coefficients.
         *
         * The simple (non-linearised) form is enough here: the only question asked
         * of it is "is this closer to white or black".
         */
        internal fun relativeLuminance(argb: Long): Double {
            val r = ((argb shr 16) and 0xFF) / 255.0
            val g = ((argb shr 8) and 0xFF) / 255.0
            val b = (argb and 0xFF) / 255.0
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }

        private val byId: Map<String, CardTheme> = entries.associateBy(CardTheme::id)

        /**
         * Resolves a persisted [themeId] to a theme, falling back to [DEFAULT]
         * for unknown or null ids. Per the spec this never throws: an
         * unrecognised theme degrades to the default at render time.
         */
        fun fromId(themeId: String?): CardTheme = byId[themeId] ?: DEFAULT

        /** True when [themeId] names a built-in theme. */
        fun isKnown(themeId: String?): Boolean = themeId != null && themeId in byId
    }
}
