package com.countdown.widget.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.countdown.widget.MainActivity
import com.countdown.widget.R
import com.countdown.widget.data.AppDatabase
import com.countdown.widget.data.BackgroundImageStore
import com.countdown.widget.domain.CardTheme
import com.countdown.widget.domain.CountdownStatus
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * The countdown home screen widget.
 *
 * One implementation serves all four declared sizes; [variant] decides how much
 * of the countdown is rendered. Room is read at render time and the day count is
 * derived from the current date, so nothing here caches a number that could go
 * stale across midnight.
 */
class CountdownGlanceWidget(
    private val variant: WidgetVariant,
) : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dao = AppDatabase.getInstance(context).countdownDao()
        val items = dao.observeAll().first()
        val imageStore = BackgroundImageStore(context)

        // Decoding happens here, outside provideContent: provideGlance is the
        // suspending half, and decoding a bitmap during composition would block it.
        // loadWidgetBitmap, not loadBitmap: these bitmaps cross a Binder
        // transaction to the launcher and must stay under its payload limit.
        val backgrounds: Map<Long, Bitmap> = items
            .mapNotNull { item ->
                imageStore.loadWidgetBitmap(item.backgroundImageUri)?.let { item.id to it }
            }
            .toMap()

        provideContent {
            val storedId = currentState(WidgetStateKeys.SELECTED_ID)
            val position = WidgetPager.resolve(items.map { it.id }, storedId)

            GlanceTheme {
                when (position) {
                    PagerPosition.Empty -> EmptyWidget()
                    is PagerPosition.At -> {
                        val item = items.first { it.id == position.id }
                        CountdownWidgetBody(
                            item = item,
                            status = CountdownStatus.of(item.targetDate, LocalDate.now()),
                            theme = CardTheme.fromId(item.themeId),
                            position = position,
                            variant = variant,
                            background = backgrounds[item.id],
                        )
                    }
                }
            }
        }
    }

    companion object {
        /** Re-renders every placed instance across all four sizes. */
        suspend fun updateAllInstances(context: Context) {
            WidgetVariant.entries.forEach { variant ->
                CountdownGlanceWidget(variant).updateAll(context)
            }
        }
    }
}

/**
 * Placeholder shown when no countdowns exist, or when the bound countdown was
 * deleted and none remain. Tapping opens the app so one can be added.
 */
@Composable
private fun EmptyWidget() {
    val context = LocalContext.current

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(CardTheme.DEFAULT.background)
            .cornerRadius(20.dp)
            .padding(16.dp)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = context.getString(R.string.widget_empty_prompt),
            style = TextStyle(
                color = ColorProvider(CardTheme.DEFAULT.text),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 2,
        )
    }
}
