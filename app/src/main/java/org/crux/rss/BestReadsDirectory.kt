package org.crux.rss

/**
 * The "Best reads" curated category: long-form essays plus the best of Hacker News and Lobsters,
 * and the depth profile of each feed. The first two feeds are the fresh-install preselections.
 */
internal object BestReadsDirectory {
    const val CATEGORY_NAME = "Best reads"
    const val HACKER_NEWS_BEST_URL = "https://hacker-news.firebaseio.com/v0/beststories.json"
    const val LOBSTERS_TOP_URL = "https://lobste.rs/top/1w.rss"
    const val HACKER_NEWS_MIN_REFRESH_MS = 30L * 60L * 1000L

    private val longForm = FeedDepthProfile(isLongForm = true)
    private val discussion = FeedDepthProfile(isCuratedDiscussion = true)

    private data class Entry(
        val title: String,
        val url: String,
        val description: String,
        val profile: FeedDepthProfile,
    )

    private val entries: List<Entry> =
        listOf(
            Entry(
                "Aeon Essays",
                "https://aeon.co/essays/feed.rss",
                "Free long-form essays on philosophy, science, and society",
                longForm,
            ),
            Entry(
                "Quanta Magazine",
                "https://www.quantamagazine.org/feed/",
                "Calm, careful science writing on math, physics, and biology",
                longForm,
            ),
            Entry(
                "Hacker News: Best (150+ points)",
                HACKER_NEWS_BEST_URL,
                "Hacker News's own best list, filtered on your device",
                discussion.copy(minRefreshMs = HACKER_NEWS_MIN_REFRESH_MS),
            ),
            Entry(
                "Lobsters: Top this week",
                LOBSTERS_TOP_URL,
                "The week's top stories on Lobsters",
                discussion,
            ),
            Entry(
                "Noema",
                "https://www.noemamag.com/feed/",
                "Full essays on technology, philosophy, and culture",
                longForm,
            ),
            Entry(
                "Works in Progress",
                "https://worksinprogress.co/rss.xml",
                "Essays on progress, science, and how things get built",
                longForm,
            ),
            Entry(
                "Longreads",
                "https://longreads.com/feed/",
                "Original features and the best long stories from around the web",
                longForm,
            ),
            Entry(
                "The Marginalian",
                "https://www.themarginalian.org/feed/",
                "Unhurried essays on books, art, and living well",
                longForm,
            ),
            Entry(
                "Psyche",
                "https://psyche.co/feed.rss",
                "Ideas on the mind and how to live, from the makers of Aeon",
                longForm,
            ),
            Entry(
                "Knowable Magazine",
                "https://knowablemagazine.org/rss",
                "Nonprofit science journalism that explains how things work",
                longForm,
            ),
            Entry(
                "The New Atlantis",
                "https://www.thenewatlantis.com/feed",
                "Essays on technology and society",
                longForm,
            ),
            Entry(
                "Asterisk",
                "https://asteriskmag.com/feed",
                "A quarterly magazine of ideas about the future",
                longForm,
            ),
        )

    val category: CuratedRssDirectory.Category =
        CuratedRssDirectory.Category(
            name = CATEGORY_NAME,
            description = "High-signal essays, long-form magazines, and the best of Hacker News and Lobsters.",
            feeds =
                entries.map {
                    CuratedRssDirectory.CuratedFeed(
                        title = it.title,
                        url = it.url,
                        description = it.description,
                        category = CATEGORY_NAME,
                        displayMode = RssFeedDisplayMode.FULL_CONTENT,
                    )
                },
        )

    private val profilesByUrl: Map<String, FeedDepthProfile> = entries.associate { normalize(it.url) to it.profile }

    /** Depth profile for one of the Best reads feeds (trimmed, trailing slash ignored), else null. */
    fun profileFor(url: String): FeedDepthProfile? = profilesByUrl[normalize(url)]

    private fun normalize(url: String): String = url.trim().trimEnd('/')
}
