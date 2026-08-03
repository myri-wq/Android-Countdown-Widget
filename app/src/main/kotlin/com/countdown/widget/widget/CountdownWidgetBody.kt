package com.countdown.widget.widget

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.layout.ContentScale
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.countdown.widget.MainActivity
import com.countdown.widget.R
import com.countdown.widget.data.CountdownItem
import com.countdown.widget.domain.CardTheme
import com.countdown.widget.domain.CountdownStatus
import com.countdown.widget.ui.CountdownFormatter

/**
 * The rendered countdown, in whichever size [variant] asks for.
 *
 * All four variants share this one composable: the day figure is always the
 * primary element, and [variant] decides how much supporting content earns its
 * place. Tapping the body opens the app; the arrows page between countdowns.
 *
 * [background] is the user's chosen photo, already decoded and downsized, or null
 * to use the theme's flat colour.
 */
@Composable
fun CountdownWidgetBody(
    item: CountdownItem,
    status: CountdownStatus,
    theme: CardTheme,
    position: PagerPosition.At,
    variant: WidgetVariant,
    background: Bitmap? = null,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            // The theme colour stays underneath the photo: it is what shows if the
            // image fails to cover, and it is the whole background when there is none.
            .background(theme.background)
            .cornerRadius(20.dp)
            // Body tap opens the app. The arrows sit above this and consume their
            // own taps, so paging does not also launch the activity.
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        if (background != null) {
            BackgroundPhoto(background, theme)
        }

        Box(modifier = GlanceModifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
            if (variant.isHorizontal) {
                WideContent(item, status, theme, position, variant)
            } else {
                StackedContent(item, status, theme, position, variant)
            }
        }
    }
}

/**
 * The user's photo, plus the scrim that keeps the foreground readable over it.
 *
 * The scrim is not decoration: a gallery photo can be any brightness, so without
 * it the theme's text colour has no guaranteed contrast. Its colour is derived
 * from the theme so a light theme darkens and a dark theme's text still reads.
 */
@Composable
private fun BackgroundPhoto(bitmap: Bitmap, theme: CardTheme) {
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = null,
        // Crop rather than letterbox: an arbitrary aspect ratio must still fill
        // the widget instead of leaving bars of theme colour.
        contentScale = ContentScale.Crop,
        modifier = GlanceModifier.fillMaxSize(),
    )
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(theme.scrim)),
    ) {}
}

/**
 * Compact and standard: title and date stacked above the figure.
 */
@Composable
private fun StackedContent(
    item: CountdownItem,
    status: CountdownStatus,
    theme: CardTheme,
    position: PagerPosition.At,
    variant: WidgetVariant,
) {
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        TitleText(item.title, theme, variant, GlanceModifier.fillMaxWidth())

        if (variant.showsDate) {
            Spacer(GlanceModifier.height(2.dp))
            DateText(item, theme, GlanceModifier.fillMaxWidth())
        }

        Spacer(GlanceModifier.height(6.dp))
        DayFigure(status, theme, variant)

        // Compact renders no controls, so it must not reserve the gap either.
        if (variant.showsPagerControls) {
            Spacer(GlanceModifier.height(6.dp))
            PagerControls(position, theme, variant)
        }
    }
}

/**
 * Wide: the figure sits beside the detail block rather than below it, so the extra
 * width buys a different arrangement instead of just stretching the standard one.
 */
@Composable
private fun WideContent(
    item: CountdownItem,
    status: CountdownStatus,
    theme: CardTheme,
    position: PagerPosition.At,
    variant: WidgetVariant,
) {
    Row(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Column(
            modifier = GlanceModifier.defaultWeight(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            TitleText(item.title, theme, variant, GlanceModifier.fillMaxWidth())
            Spacer(GlanceModifier.height(2.dp))
            DateText(item, theme, GlanceModifier.fillMaxWidth())
            Spacer(GlanceModifier.height(6.dp))
            PagerControls(position, theme, variant, centered = false)
        }

        Spacer(GlanceModifier.width(12.dp))

        Box(contentAlignment = Alignment.Center) {
            DayFigure(status, theme, variant)
        }
    }
}

@Composable
private fun TitleText(
    title: String,
    theme: CardTheme,
    variant: WidgetVariant,
    modifier: GlanceModifier = GlanceModifier,
) {
    Text(
        text = title,
        style = TextStyle(
            color = ColorProvider(theme.text),
            fontSize = variant.titleSize,
            fontWeight = FontWeight.Medium,
            textAlign = if (variant.isHorizontal) TextAlign.Start else TextAlign.Center,
        ),
        // Compact truncates to one line. The figure is never shrunk to fit a
        // title; the title gives way instead.
        maxLines = variant.titleMaxLines,
        modifier = modifier,
    )
}

@Composable
private fun DateText(
    item: CountdownItem,
    theme: CardTheme,
    modifier: GlanceModifier = GlanceModifier,
) {
    Text(
        text = CountdownFormatter.formatDate(item.targetDate),
        style = TextStyle(
            color = ColorProvider(theme.secondaryText),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
        modifier = modifier,
    )
}

/** The large day count, or the "today" word. Always the biggest element. */
@Composable
private fun DayFigure(
    status: CountdownStatus,
    theme: CardTheme,
    variant: WidgetVariant,
) {
    val context = LocalContext.current
    val isToday = status is CountdownStatus.Today

    Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
        Text(
            text = CountdownFormatter.primaryText(context, status),
            style = TextStyle(
                color = ColorProvider(theme.text),
                // "Today" is a word, not a numeral, so it needs less room.
                fontSize = if (isToday) variant.figureSize * 0.62f else variant.figureSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
        val qualifier = if (variant.showsQualifier) {
            CountdownFormatter.qualifierText(context, status)
        } else {
            null
        }
        qualifier?.let { qualifier ->
            Text(
                text = qualifier,
                style = TextStyle(
                    color = ColorProvider(theme.secondaryText),
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * Previous/next arrows plus a position indicator.
 *
 * Both arrows are present and tappable whenever more than one countdown exists,
 * at every position including the ends, because paging wraps. They are never
 * rendered as inert placeholders: an arrow that looks tappable but does nothing is
 * exactly the "switching is broken" impression this layout must avoid.
 */
@Composable
private fun PagerControls(
    position: PagerPosition.At,
    theme: CardTheme,
    variant: WidgetVariant,
    centered: Boolean = true,
) {
    val context = LocalContext.current

    // Compact declares no interactive controls at all.
    if (!variant.showsPagerControls) return

    // A single countdown has nowhere to page to, so the controls earn no space.
    if (!position.canPage) return

    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = if (centered) {
            Alignment.Horizontal.CenterHorizontally
        } else {
            Alignment.Horizontal.Start
        },
    ) {
        ArrowButton(
            label = context.getString(R.string.widget_page_previous),
            direction = PageActionCallback.DIRECTION_PREVIOUS,
            theme = theme,
        )

        Spacer(GlanceModifier.width(6.dp))

        Text(
            text = context.getString(
                R.string.widget_page_indicator,
                position.index + 1,
                position.total,
            ),
            style = TextStyle(
                color = ColorProvider(theme.secondaryText),
                fontSize = 10.sp,
            ),
            maxLines = 1,
        )

        Spacer(GlanceModifier.width(6.dp))

        ArrowButton(
            label = context.getString(R.string.widget_page_next),
            direction = PageActionCallback.DIRECTION_NEXT,
            theme = theme,
        )
    }
}

@Composable
private fun ArrowButton(
    label: String,
    direction: String,
    theme: CardTheme,
) {
    Box(
        modifier = GlanceModifier
            .size(ARROW_SIZE)
            .cornerRadius(ARROW_SIZE / 2)
            .clickable(
                actionRunCallback<PageActionCallback>(
                    actionParametersOf(PageActionCallback.DIRECTION_KEY to direction),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = ColorProvider(theme.text),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}

private val ARROW_SIZE = 26.dp
