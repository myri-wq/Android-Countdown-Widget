package com.countdown.widget.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.countdown.widget.data.BackgroundImageStore
import com.countdown.widget.domain.CardTheme
import com.countdown.widget.domain.CountdownStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One countdown, rendered in its own theme colours.
 *
 * The day figure is the largest element, matching the widget's hierarchy so the
 * in-app list previews what the user will see on the home screen.
 */
@Composable
fun CountdownCardItem(
    card: CountdownCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val theme = card.theme
    val status = card.status

    // One description for the whole card: reading title, date, and count as
    // three separate nodes is noise for a screen reader.
    val description = buildString {
        append(card.item.title)
        append(", ")
        append(CountdownFormatter.describe(context, status))
        append(", ")
        append(CountdownFormatter.formatDate(card.item.targetDate))
    }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = theme.background),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            BackgroundPhoto(uri = card.item.backgroundImageUri, theme = theme)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = card.item.title,
                        // titleLarge over titleMedium: the name is what the user
                        // scans the list by, so it reads at a glance.
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = CountdownFormatter.formatDate(card.item.targetDate),
                        style = MaterialTheme.typography.bodyMedium,
                        color = theme.secondaryText,
                        maxLines = 1,
                    )
                }

                DayFigure(status = status, theme = theme)
            }
        }
    }
}

/**
 * The countdown's background photo, plus the scrim that keeps text legible on it.
 *
 * Decoded off the composition thread via [produceState] and keyed on the URI, so
 * scrolling the list does not re-decode and a changed image does reload. Renders
 * nothing when there is no image or it cannot be decoded, leaving the card's own
 * theme colour showing.
 */
@Composable
private fun BoxScope.BackgroundPhoto(uri: String?, theme: CardTheme) {
    if (uri.isNullOrBlank()) return

    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { BackgroundImageStore(context).loadBitmap(uri) }
    }

    bitmap?.let { image ->
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            // Crop, so an arbitrary aspect ratio fills the card instead of
            // leaving bars of theme colour.
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(modifier = Modifier.matchParentSize().background(theme.scrim))
    }
}

/** The large day count, or the "today" word. */
@Composable
private fun DayFigure(
    status: CountdownStatus,
    theme: CardTheme,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Column(
        modifier = modifier.padding(start = 16.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            text = CountdownFormatter.primaryText(context, status),
            fontSize = if (status is CountdownStatus.Today) 30.sp else 42.sp,
            lineHeight = 46.sp,
            fontWeight = FontWeight.Bold,
            color = theme.text,
            maxLines = 1,
        )
        CountdownFormatter.qualifierText(context, status)?.let { qualifier ->
            Text(
                text = qualifier,
                style = MaterialTheme.typography.labelMedium,
                color = theme.secondaryText,
                maxLines = 1,
            )
        }
    }
}
