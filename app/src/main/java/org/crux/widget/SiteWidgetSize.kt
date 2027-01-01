package org.crux.widget

import org.crux.ui.screen.home.LiveWebSite

/*
 * Which buttons "Open in Crux" has room for. The sites go first, with their names if those fit, and what is left is
 * for the Reading List and Write once. All in dp.
 */

/** The narrowest and lowest a button may be: a finger needs that much. */
private const val LEAST_BUTTON = 48f

/** For the longest name at the usual text size. */
private const val NAMED_WIDTH = 64f

/** The icon and the space around it and the name. */
private const val ICON_AND_SPACE = 32f
private const val NAME_LINE = 16f

/** Left and right of the buttons together. */
private const val CARD_SIDES = 12f

/** Shown after the sites, the first one first. */
private val AFTER_THE_SITES = listOf(WidgetTap.ReadingList, WidgetTap.Write)

/** The buttons in their order, laid out in rows of [columns]. */
internal data class SiteWidgetFill(
    val buttons: List<WidgetTap>,
    val columns: Int,
    val hasNames: Boolean,
)

private data class Grid(
    val columns: Int,
    val rows: Int,
) {
    val places get() = columns * rows

    /** As few rows as possible, and those equally full. */
    fun fill(
        buttons: List<WidgetTap>,
        hasNames: Boolean,
    ): SiteWidgetFill {
        val rowsNeeded = (buttons.size + columns - 1) / columns
        return SiteWidgetFill(buttons, columns = (buttons.size + rowsNeeded - 1) / rowsNeeded, hasNames)
    }
}

internal fun siteFillFor(
    sites: List<LiveWebSite>,
    width: Float,
    height: Float,
    fontScale: Float,
): SiteWidgetFill {
    val ofSites = sites.map(WidgetTap::Site)
    val choices = (AFTER_THE_SITES.size downTo 0).map { ofSites + AFTER_THE_SITES.take(it) }.filter { it.isNotEmpty() }
    val inner = width - CARD_SIDES
    val nameHeight = maxOf(LEAST_BUTTON, ICON_AND_SPACE + NAME_LINE * fontScale)
    val named = Grid((inner / maxOf(LEAST_BUTTON, NAMED_WIDTH * fontScale)).toInt(), (height / nameHeight).toInt())
    choices.firstOrNull { it.size <= named.places }?.let { return named.fill(it, hasNames = true) }
    // A home screen with very low rows still gets one row, as high as there is room.
    val plain = Grid((inner / LEAST_BUTTON).toInt().coerceAtLeast(1), (height / LEAST_BUTTON).toInt().coerceAtLeast(1))
    return plain.fill(choices.firstOrNull { it.size <= plain.places } ?: ofSites.take(plain.places), hasNames = false)
}
