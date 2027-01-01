package org.crux.widget

import org.crux.rss.RssArticle
import org.crux.ui.screen.rss.DigestDay
import org.crux.ui.screen.rss.sourceLine
import org.crux.ui.screen.rss.stories

/** A story as the widget shows it. */
internal data class WidgetStory(
    val id: String,
    val title: String,
    val source: String,
)

/** What the widget has to say. Each one has its own line and its own place to open. */
internal sealed interface DigestWidgetState {
    /** The app lock is on: a home screen is seen by everybody, so no title may stand on it. */
    data object Locked : DigestWidgetState

    data object NoFeeds : DigestWidgetState

    /** Nothing was picked for today yet. Yesterday's stories are no answer to that. */
    data object NotPickedYet : DigestWidgetState

    /** Today's stories were looked at and none was worth picking. The Digest in the app says the same. */
    data object NothingPicked : DigestWidgetState

    data object AllRead : DigestWidgetState

    /** Today's picks that are still unread, in the order of the list in the app. */
    data class Stories(
        val stories: List<WidgetStory>,
    ) : DigestWidgetState
}

/** The tallest widget shows this many. */
internal const val MOST_WIDGET_STORIES = 3

/** A longer title is cut off on the screen anyway, and what is sent to a home screen has to stay small. */
private const val MAX_TITLE_LENGTH = 200

/**
 * The same picks as the list in the app, see [DigestDay.stories]: a story that was read leaves, and the next
 * pick moves up.
 *
 * @param articles the rows of the picks, with the newest state of each
 * @param wasLookedAt the morning's quiet update is done; the app says so by storing the day, with or without picks
 */
internal fun digestWidgetState(
    isLocked: Boolean,
    hasFeeds: Boolean,
    day: DigestDay?,
    today: Long,
    articles: List<RssArticle>,
    wasLookedAt: Boolean = false,
): DigestWidgetState {
    if (isLocked) return DigestWidgetState.Locked
    if (!hasFeeds) return DigestWidgetState.NoFeeds
    val daysPicks = day?.takeIf { it.day == today }
    val picks = daysPicks?.stories(articles).orEmpty()
    if (picks.isEmpty()) return if (wasLookedAt || daysPicks != null) DigestWidgetState.NothingPicked else DigestWidgetState.NotPickedYet
    val unread = picks.map { it.article }.filterNot { it.isRead }
    if (unread.isEmpty()) return DigestWidgetState.AllRead
    return DigestWidgetState.Stories(unread.take(MOST_WIDGET_STORIES).map { it.forWidget() })
}

private fun RssArticle.forWidget() =
    WidgetStory(id = id, title = title.trim().take(MAX_TITLE_LENGTH).ifEmpty { feedTitle }, source = sourceLine(feedTitle))
