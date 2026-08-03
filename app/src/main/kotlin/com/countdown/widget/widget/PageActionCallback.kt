package com.countdown.widget.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.appwidget.action.ActionCallback
import com.countdown.widget.data.AppDatabase
import com.countdown.widget.domain.DefaultCountdownRepository
import kotlinx.coroutines.flow.first

/**
 * Handles a tap on the previous/next arrows.
 *
 * Reads the current countdown order from the database, asks [WidgetPager] which
 * id to move to, writes it into this instance's state, and re-renders.
 */
class PageActionCallback : ActionCallback {

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val direction = parameters[DIRECTION_KEY] ?: return

        val dao = AppDatabase.getInstance(context).countdownDao()
        val repository = DefaultCountdownRepository(dao)
        val orderedIds = repository.observeAll().first().map { it.id }
        if (orderedIds.isEmpty()) return

        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            val stored = prefs[WidgetStateKeys.SELECTED_ID]
            val target = when (direction) {
                DIRECTION_NEXT -> WidgetPager.next(orderedIds, stored)
                DIRECTION_PREVIOUS -> WidgetPager.previous(orderedIds, stored)
                else -> null
            }

            if (target == null) {
                prefs
            } else {
                prefs.toMutablePreferences().apply {
                    this[WidgetStateKeys.SELECTED_ID] = target
                }
            }
        }

        // The instance's stored id changed, so re-render it.
        CountdownGlanceWidget.updateAllInstances(context)
    }

    companion object {
        const val DIRECTION_PREVIOUS = "previous"
        const val DIRECTION_NEXT = "next"

        val DIRECTION_KEY = ActionParameters.Key<String>("direction")
    }
}
