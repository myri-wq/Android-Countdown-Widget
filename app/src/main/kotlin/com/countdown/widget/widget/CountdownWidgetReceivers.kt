package com.countdown.widget.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * One receiver per declared size.
 *
 * A receiver maps to exactly one `appwidget-provider`, so four sizes need four
 * receivers; that is also what makes all four appear as separate entries in the
 * system widget picker rather than one resizable entry.
 */
class CompactCountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget
        get() = CountdownGlanceWidget(WidgetVariant.COMPACT)
}

class StandardCountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget
        get() = CountdownGlanceWidget(WidgetVariant.STANDARD)
}

class WideCountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget
        get() = CountdownGlanceWidget(WidgetVariant.WIDE)
}

/** The square 3x3. */
class LargeCountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget
        get() = CountdownGlanceWidget(WidgetVariant.LARGE)
}
