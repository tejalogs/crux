package org.crux.widget

/*
 * How much room the widget needs, in dp. A home screen gives a height and the widget has to fit into it, so
 * these follow the measures in the layouts and grow with the person's text size.
 */

/** The title row is a tap target, so it is never lower than this. */
private const val LEAST_TITLE_ROW = 48f
private const val TITLE_ROW_TEXT = 22f
private const val TITLE_ROW_SPACE = 12f

/** Two lines of title and one of source. */
private const val STORY_TEXT = 58f
private const val STORY_SPACE = 16f

/** Below the last story. */
private const val CARD_SPACE = 8f

/** The height at which [stories] stories fit, below the title row or without one. */
internal fun heightFor(
    stories: Int,
    fontScale: Float,
    hasTitleRow: Boolean = true,
): Float {
    val titleRow = if (hasTitleRow) maxOf(LEAST_TITLE_ROW, TITLE_ROW_SPACE + TITLE_ROW_TEXT * fontScale) else 0f
    return titleRow + stories * (STORY_SPACE + STORY_TEXT * fontScale) + CARD_SPACE
}

/** For a home screen that does not tell the height: about two rows, enough for the title row and a story at the usual text size. */
internal const val USUAL_HEIGHT = 130f

/** The lowest the widget can be made (widget_digest_info.xml), and a line of the smallest text in widget_digest_note_low.xml. */
private const val LEAST_HEIGHT = 80f
private const val LEAST_NOTE_LINE = 12f
private const val MOST_NOTE_LINES = 4

/** Lines of a note on the lowest widget. With large text the last one ends in three dots instead of being cut through. */
internal fun leastNoteLines(fontScale: Float): Int = (LEAST_HEIGHT / (LEAST_NOTE_LINE * fontScale)).toInt().coerceIn(1, MOST_NOTE_LINES)

/** How a widget of some height is filled. */
internal data class WidgetFill(
    val stories: Int = 1,
    val hasTitleRow: Boolean = true,
    /** Lines of a story's title. A longer one ends in three dots; the screen reader still says all of it. */
    val titleLines: Int = 2,
)

/** On a widget too low for the title row the story goes first. */
internal val LOW_FILL = WidgetFill(hasTitleRow = false)

/** For the lowest widget, or a low one with large text. */
internal val LEAST_FILL = WidgetFill(hasTitleRow = false, titleLines = 1)

/** The most that fits into [height], and at least one story. */
internal fun fillFor(
    height: Float,
    fontScale: Float,
): WidgetFill {
    val fitting = (MOST_WIDGET_STORIES downTo 1).firstOrNull { heightFor(it, fontScale) <= height }
    return when {
        fitting != null -> WidgetFill(stories = fitting)
        heightFor(1, fontScale, hasTitleRow = false) <= height -> LOW_FILL
        else -> LEAST_FILL
    }
}
