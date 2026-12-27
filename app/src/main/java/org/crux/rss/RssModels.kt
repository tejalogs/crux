package org.crux.rss

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
internal enum class RssFeedDisplayMode {
    FULL_CONTENT,
    DESCRIPTION_ONLY,
    OPEN_IN_BROWSER,
    ;

    companion object {
        fun fromStored(raw: String?): RssFeedDisplayMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FULL_CONTENT
    }
}

@Immutable
internal data class RssFeed(
    val id: Long,
    val url: String,
    val title: String,
    val siteUrl: String? = null,
    val iconUrl: String? = null,
    val category: String? = null,
    val displayMode: RssFeedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastSyncedAt: Long = 0L,
    val lastError: String? = null,
    val unreadCount: Int = 0,
) {
    val host: String
        get() =
            runCatching { java.net.URI(siteUrl ?: url).host?.removePrefix("www.") }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: url
}

@Immutable
internal data class RssArticle(
    val id: String,
    val feedId: Long,
    val feedTitle: String,
    val feedIconUrl: String?,
    val feedDisplayMode: RssFeedDisplayMode,
    val title: String,
    val link: String,
    val author: String? = null,
    val summaryHtml: String? = null,
    val snippet: String = "",
    val imageUrl: String? = null,
    val publishedAt: Long = 0L,
    val isRead: Boolean = false,
    val cachedFullHtml: String? = null,
    val cachedByline: String? = null,
    val cachedSiteName: String? = null,
    val commentsUrl: String? = null,
    val commentCount: Int? = null,
    val score: Int? = null,
    val wordCount: Int? = null,
)

internal data class ParsedArticle(
    val externalId: String,
    val title: String,
    val link: String,
    val author: String?,
    val summaryHtml: String?,
    val snippet: String,
    val imageUrl: String?,
    val publishedAt: Long,
    val commentsUrl: String? = null,
    val commentCount: Int? = null,
    val score: Int? = null,
    val wordCount: Int? = null,
    /** The publisher's own categories. Read for [SponsoredItems] only; what is stored is its answer. */
    val categories: List<String> = emptyList(),
)

internal data class ParsedFeed(
    val title: String,
    val siteUrl: String?,
    val iconUrl: String?,
    val articles: List<ParsedArticle>,
)

@Immutable
internal data class DiscoveredFeed(
    val url: String,
    val title: String,
    val siteUrl: String? = null,
    val iconUrl: String? = null,
    val recommendedMode: RssFeedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
)

internal data class OpmlFeedEntry(
    val url: String,
    val title: String,
    val category: String? = null,
    val siteUrl: String? = null,
)

@Immutable
internal data class RssSyncStatus(
    val syncing: Boolean = false,
    val syncedFeeds: Int = 0,
    val totalFeeds: Int = 0,
    val lastSyncedAt: Long = 0L,
    val errorCount: Int = 0,
)

internal enum class RssDocumentSource {
    Full,
    FeedSummary,
    FeedText,
    OfflineCache,
    FeedFull,
    Discussion,
}

/** How a feed's items should be ranked and synced; supplied by [CuratedRssDirectory] or inferred. */
internal data class FeedDepthProfile(
    val isLongForm: Boolean = false,
    val isCuratedDiscussion: Boolean = false,
    val minRefreshMs: Long = 0L,
    /** Posts seldom, so a piece is worth offering for longer, though it earns no credit for length. */
    val isUnhurried: Boolean = false,
) {
    val isSlow: Boolean get() = isLongForm || isCuratedDiscussion || isUnhurried
}

@Immutable
@Serializable
internal data class RssDocument(
    val title: String,
    val contentHtml: String,
    val textContent: String,
    val byline: String? = null,
    val siteName: String? = null,
    val publishedAt: Long? = null,
    @Transient val source: RssDocumentSource = RssDocumentSource.Full,
)

internal enum class RssArticleFailureReason {
    Unreachable,
    TimedOut,
    NoArticle,
    HttpError,
    Other,
}
