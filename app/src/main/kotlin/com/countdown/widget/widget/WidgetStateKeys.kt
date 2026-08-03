package com.countdown.widget.widget

import androidx.datastore.preferences.core.longPreferencesKey

/** Per-widget-instance state keys. */
object WidgetStateKeys {

    /**
     * Id of the countdown this widget instance is showing.
     *
     * Absent on a freshly placed widget, which then falls back to the first
     * countdown. Stored per instance, so two widgets can show different
     * countdowns.
     */
    val SELECTED_ID = longPreferencesKey("selected_countdown_id")
}
