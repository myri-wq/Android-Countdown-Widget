package com.countdown.widget.widget

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * The four declared home screen sizes.
 *
 * Each receiver hands its variant to the shared widget, so all four run one data
 * path and differ only in how much they render. See section 6 of the project spec.
 */
enum class WidgetVariant(
    /** Columns x rows on the launcher grid. */
    val columns: Int,
    val rows: Int,
    /** Size of the day figure. Never reduced to make room for the title. */
    val figureSize: TextUnit,
    /**
     * Size of the title. Sized for reading at arm's length rather than minimised,
     * but always kept below [figureSize] so the figure stays the visual focus.
     */
    val titleSize: TextUnit,
    /** Compact drops the date line; the larger variants show it. */
    val showsDate: Boolean,
    /** How many lines the title may occupy before it truncates. */
    val titleMaxLines: Int,
    /** Wide places the figure beside the detail block instead of above it. */
    val isHorizontal: Boolean,
    /**
     * Whether the paging arrows are rendered.
     *
     * Compact carries no interactive controls, so a compact instance stays on
     * whichever countdown it resolved to rather than offering to page.
     */
    val showsPagerControls: Boolean,
    /**
     * Whether the "days left"/"days ago" qualifier under the figure is rendered.
     *
     * Compact is specified as high-frequency information only - the bare figure
     * and a title - so it carries no secondary text.
     */
    val showsQualifier: Boolean,
) {
    COMPACT(
        columns = 2,
        rows = 2,
        figureSize = 40.sp,
        titleSize = 16.sp,
        showsDate = false,
        titleMaxLines = 1,
        isHorizontal = false,
        showsPagerControls = false,
        showsQualifier = false,
    ),

    STANDARD(
        columns = 3,
        rows = 2,
        figureSize = 44.sp,
        titleSize = 18.sp,
        showsDate = true,
        titleMaxLines = 2,
        isHorizontal = false,
        showsPagerControls = true,
        showsQualifier = true,
    ),

    WIDE(
        columns = 4,
        rows = 2,
        figureSize = 48.sp,
        titleSize = 18.sp,
        showsDate = true,
        titleMaxLines = 2,
        isHorizontal = true,
        showsPagerControls = true,
        showsQualifier = true,
    ),

    /**
     * The square 3x3. The only variant taller than 2 rows: the extra row buys the
     * largest type in the range and a third title line, not extra content.
     */
    LARGE(
        columns = 3,
        rows = 3,
        figureSize = 56.sp,
        titleSize = 20.sp,
        showsDate = true,
        titleMaxLines = 3,
        isHorizontal = false,
        showsPagerControls = true,
        showsQualifier = true,
    ),
}
