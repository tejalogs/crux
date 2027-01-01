package org.crux.ui.screen.readinglist

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.crux.R
import org.crux.data.readinglist.ReadingListItem
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.label

/** The chips over the bookmarks: one for each site, and a few kinds. */
internal enum class BookmarkFilter(
    private val site: LiveWebSite? = null,
    @param:StringRes private val text: Int? = null,
) {
    All(text = R.string.reading_list_filter_all),
    Unread(text = R.string.reading_list_filter_unread),
    Articles(text = R.string.bookmarks_filter_articles),
    X(site = LiveWebSite.X),
    Instagram(site = LiveWebSite.Instagram),
    LinkedIn(site = LiveWebSite.LinkedIn),
    Reddit(site = LiveWebSite.Reddit),
    Mastodon(site = LiveWebSite.Mastodon),
    Media(text = R.string.bookmarks_filter_pictures),
    ;

    val label: String
        @Composable get() = site?.label ?: stringResource(checkNotNull(text))

    fun matches(item: ReadingListItem): Boolean =
        when (this) {
            All -> true
            Unread -> !item.isRead
            Media -> item.mediaUrls.isNotEmpty()
            Articles -> item.platform == PLATFORM_ARTICLE
            X -> item.platform == "x" || item.platform == "twitter"
            else -> item.platform == site?.name?.lowercase()
        }
}

private const val PLATFORM_ARTICLE = "rss"

private val ReadingListItem.platform: String get() = platformId.trim().lowercase()

internal val ReadingListItem.isArticle: Boolean get() = platform == PLATFORM_ARTICLE

/** The chips worth showing for [items]: those that would find something, and the one in use. */
internal fun bookmarkFiltersFor(
    items: List<ReadingListItem>,
    selected: BookmarkFilter,
): List<BookmarkFilter> =
    BookmarkFilter.entries.filter { filter ->
        filter == BookmarkFilter.All || filter == selected || items.any(filter::matches)
    }

internal fun List<ReadingListItem>.inFolder(folderId: String?): List<ReadingListItem> =
    if (folderId == null) this else filter { it.folderId == folderId }

internal fun ReadingListItem.matchesSearch(query: String): Boolean {
    val words = query.trim()
    return words.isEmpty() ||
        listOf(title, authorName, authorHandle, contentText, note).any { it.contains(words, ignoreCase = true) }
}
