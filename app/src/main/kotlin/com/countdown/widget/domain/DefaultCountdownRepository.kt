package com.countdown.widget.domain

import com.countdown.widget.data.BackgroundImageStore
import com.countdown.widget.data.CountdownDao
import com.countdown.widget.data.CountdownItem
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/**
 * Notified after any write that changes what a widget would render.
 *
 * An interface rather than a direct Glance call so the repository stays testable
 * without a widget host, and so the data layer holds no dependency on the widget
 * surface.
 */
fun interface WidgetRefresher {
    suspend fun refresh()

    companion object {
        /** Default for tests and any caller with no widgets to update. */
        val None: WidgetRefresher = WidgetRefresher { }
    }
}

/**
 * Room-backed [CountdownRepository].
 *
 * [clock] is injected so `createdAt` stamping is deterministic under test.
 *
 * Every mutating path notifies [widgetRefresher] on success. Putting it here
 * rather than at ViewModel call sites means a future caller cannot forget it and
 * leave the home screen stale.
 */
class DefaultCountdownRepository(
    private val dao: CountdownDao,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val widgetRefresher: WidgetRefresher = WidgetRefresher.None,
    /**
     * Reclaims stored background copies when one is replaced or its countdown is
     * deleted. Optional so tests and any caller without a filesystem can omit it;
     * absent, images simply are not garbage-collected.
     */
    private val imageStore: BackgroundImageStore? = null,
) : CountdownRepository {

    override fun observeAll(): Flow<List<CountdownItem>> = dao.observeAll()

    override fun observeById(id: Long): Flow<CountdownItem?> = dao.observeById(id)

    override suspend fun getById(id: Long): CountdownItem? = dao.getById(id)

    override suspend fun add(
        title: String,
        targetDate: LocalDate,
        themeId: String,
        backgroundImageUri: String?,
    ): SaveResult {
        val validated = TitleValidation.of(title)
        if (validated !is TitleValidation.Valid) return SaveResult.Invalid(validated)

        val id = dao.insert(
            CountdownItem(
                title = validated.value,
                targetDate = targetDate,
                themeId = normalizeThemeId(themeId),
                backgroundImageUri = normalizeImageUri(backgroundImageUri),
                createdAt = Instant.now(clock),
            ),
        )
        widgetRefresher.refresh()
        return SaveResult.Saved(id)
    }

    override suspend fun update(
        id: Long,
        title: String,
        targetDate: LocalDate,
        themeId: String,
        backgroundImageUri: String?,
    ): SaveResult {
        val validated = TitleValidation.of(title)
        if (validated !is TitleValidation.Valid) return SaveResult.Invalid(validated)

        val existing = dao.getById(id) ?: return SaveResult.NotFound
        val normalizedUri = normalizeImageUri(backgroundImageUri)

        // A replaced or cleared background leaves the old stored copy orphaned.
        if (existing.backgroundImageUri != normalizedUri) {
            imageStore?.delete(existing.backgroundImageUri)
        }

        // copy() preserves createdAt, which must never be mutated.
        dao.update(
            existing.copy(
                title = validated.value,
                targetDate = targetDate,
                themeId = normalizeThemeId(themeId),
                backgroundImageUri = normalizedUri,
            ),
        )
        widgetRefresher.refresh()
        return SaveResult.Saved(id)
    }

    override suspend fun delete(id: Long) {
        // Read before deleting: afterwards there is no row to learn the image from.
        val doomedImage = dao.getById(id)?.backgroundImageUri

        val removed = dao.deleteById(id)
        // Only refresh when something actually changed; a no-op delete should not
        // cost every placed widget a re-render.
        if (removed > 0) {
            imageStore?.delete(doomedImage)
            widgetRefresher.refresh()
        }
    }

    override fun statusOf(item: CountdownItem, today: LocalDate): CountdownStatus =
        CountdownStatus.of(item.targetDate, today)

    override fun themeOf(item: CountdownItem): CardTheme = CardTheme.fromId(item.themeId)

    /**
     * Stores a known theme id, or the default's id when given something unknown.
     *
     * Rendering already falls back for unknown ids; normalising on write keeps
     * bad ids from accumulating in the database in the first place.
     */
    private fun normalizeThemeId(themeId: String): String =
        if (CardTheme.isKnown(themeId)) themeId else CardTheme.DEFAULT.id

    /**
     * Collapses a blank URI to `null` so "no background image" has exactly one
     * stored representation, and callers never have to test for both.
     */
    private fun normalizeImageUri(uri: String?): String? = uri?.takeIf { it.isNotBlank() }
}
