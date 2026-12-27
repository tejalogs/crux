package org.crux.rss

/**
 * The feeds Crux suggests, by topic. The lists are in BestReadsDirectory.kt and the CuratedTopics*.kt
 * files beside it; `scripts/check-curated-feeds.sh` reads the addresses from those files.
 *
 * A feed taken off the list stays with the people who follow it: nothing here removes a feed.
 */
internal object CuratedRssDirectory {
    data class Category(
        val name: String,
        val description: String,
        val feeds: List<CuratedFeed>,
    )

    data class CuratedFeed(
        val title: String,
        val url: String,
        val description: String,
        val category: String,
        val displayMode: RssFeedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
        /** What is known about how this feed writes; null leaves it to the word counts of its articles. */
        val profile: FeedDepthProfile? = null,
    )

    val categories: List<Category> =
        listOf(BestReadsDirectory.category) + curatedWorldTopics + curatedLifeTopics + curatedTechTopics

    val allFeeds: List<CuratedFeed> = categories.flatMap { it.feeds }

    /**
     * What older builds added by themselves on the first launch. Setup recognises such an install by
     * exactly these four addresses, so they must not change and must stay in [allFeeds].
     */
    val starterFeeds: List<CuratedFeed> =
        listOf(
            "https://feeds.arstechnica.com/arstechnica/index",
            "https://news.ycombinator.com/rss",
            "https://www.eff.org/rss/updates.xml",
            "https://simonwillison.net/atom/entries/",
        ).map { url -> allFeeds.first { it.url == url } }

    private val profilesByUrl: Map<String, FeedDepthProfile> =
        allFeeds.mapNotNull { feed -> feed.profile?.let { feedUrlKey(feed.url) to it } }.toMap()

    /** What is known about the feed at [url], or null for a feed that is not listed or has no profile. */
    fun profileFor(url: String): FeedDepthProfile? = profilesByUrl[feedUrlKey(url)]
}

/** One line of a curated list, before it knows its topic. */
internal data class CuratedEntry(
    val title: String,
    val url: String,
    val description: String,
    val profile: FeedDepthProfile? = null,
)

/** The two profiles the topic lists use. A feed that posts every day and briefly needs none. */
internal object CuratedPace {
    /** Mostly essays or reports of about 1,400 words or more. */
    val longForm = FeedDepthProfile(isLongForm = true)

    /** Shorter or mixed pieces a few times a week or less: they stay in the Digest's reach for a week. */
    val unhurried = FeedDepthProfile(isUnhurried = true)
}

internal fun curatedTopic(
    name: String,
    description: String,
    vararg entries: CuratedEntry,
): CuratedRssDirectory.Category =
    CuratedRssDirectory.Category(
        name = name,
        description = description,
        feeds =
            entries.map {
                CuratedRssDirectory.CuratedFeed(
                    title = it.title,
                    url = it.url,
                    description = it.description,
                    category = name,
                    profile = it.profile,
                )
            },
    )

/** The same feed typed with a space or a last slash is still the same feed. */
internal fun feedUrlKey(url: String): String = url.trim().trimEnd('/')
