package com.countdown.widget.widget

/**
 * Which countdown a widget instance is currently showing, and where it can move.
 *
 * Position is resolved from a stored **id** rather than a stored index. An index
 * silently points at a different countdown as soon as the list is reordered or an
 * earlier item is deleted; an id either still exists or clearly does not.
 */
sealed interface PagerPosition {

    /** No countdowns exist, so there is nothing to show. */
    data object Empty : PagerPosition

    /**
     * Showing the countdown [id], which sits at [index] of [total].
     *
     * [wasReset] is true when the stored id no longer existed and the widget fell
     * back to the first countdown - the "bound item was deleted" case.
     */
    data class At(
        val id: Long,
        val index: Int,
        val total: Int,
        val wasReset: Boolean = false,
    ) : PagerPosition {
        /**
         * Whether paging is possible at all, which depends only on how many
         * countdowns exist - not on where this instance sits among them.
         *
         * Both directions are always available when there is more than one
         * countdown, because paging wraps. A control that vanishes at a boundary
         * reads as the widget having lost its paging ability, which is a worse
         * failure on a glanceable surface than looping around.
         */
        val canPage: Boolean get() = total > 1
    }
}

/**
 * Paging rules for a widget instance.
 *
 * Pure functions over an ordered list of countdown ids, so the boundary and
 * empty-state behaviour is testable without a widget host.
 *
 * Paging wraps at both ends. That is what lets both controls stay present and
 * enabled whenever more than one countdown exists: with clamping, the arrows had
 * to disappear at the first and last countdown, which users read as the widget
 * losing its ability to switch rather than as a boundary.
 */
object WidgetPager {

    /**
     * Resolves what [storedId] should display, given the countdowns that exist.
     *
     * Falls back to the first countdown when [storedId] is null (a freshly placed
     * widget) or no longer present (its countdown was deleted).
     */
    fun resolve(orderedIds: List<Long>, storedId: Long?): PagerPosition {
        if (orderedIds.isEmpty()) return PagerPosition.Empty

        val index = orderedIds.indexOf(storedId)
        return if (index >= 0) {
            PagerPosition.At(id = orderedIds[index], index = index, total = orderedIds.size)
        } else {
            PagerPosition.At(
                id = orderedIds.first(),
                index = 0,
                total = orderedIds.size,
                wasReset = true,
            )
        }
    }

    /** Id to store when the user taps next. Wraps to the first countdown. */
    fun next(orderedIds: List<Long>, storedId: Long?): Long? =
        step(orderedIds, storedId, delta = 1)

    /** Id to store when the user taps previous. Wraps to the last countdown. */
    fun previous(orderedIds: List<Long>, storedId: Long?): Long? =
        step(orderedIds, storedId, delta = -1)

    private fun step(orderedIds: List<Long>, storedId: Long?, delta: Int): Long? {
        val current = resolve(orderedIds, storedId)
        if (current !is PagerPosition.At) return null

        // A reset position has not been shown to the user yet, so treat the tap as
        // landing on the fallback item rather than stepping away from it.
        if (current.wasReset) return current.id

        // Wrap with a floored modulo so a negative step from index 0 lands on the
        // last item rather than going out of range.
        val size = orderedIds.size
        val target = ((current.index + delta) % size + size) % size
        return orderedIds[target]
    }
}
