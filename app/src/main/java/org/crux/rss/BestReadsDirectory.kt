package org.crux.rss

/**
 * The "Best reads" curated category: long-form essays plus the best of Hacker News and Lobsters,
 * and the depth profile of each feed. Hacker News Best is never picked for anyone: the privacy page
 * promises that it is off until someone adds it.
 */
internal object BestReadsDirectory {
    const val CATEGORY_NAME = "Best reads"
    const val HACKER_NEWS_BEST_URL = "https://hacker-news.firebaseio.com/v0/beststories.json"
    const val LOBSTERS_TOP_URL = "https://lobste.rs/top/1w.rss"
    const val HACKER_NEWS_MIN_REFRESH_MS = 30L * 60L * 1000L

    private val longForm = CuratedPace.longForm
    private val discussion = FeedDepthProfile(isCuratedDiscussion = true)

    val category: CuratedRssDirectory.Category =
        curatedTopic(
            name = CATEGORY_NAME,
            description = "Long essays and magazines, and the best of Hacker News and Lobsters",
            CuratedEntry(
                "Aeon Essays",
                "https://aeon.co/essays/feed.rss",
                "Free long-form essays on philosophy, science, and society",
                longForm,
            ),
            CuratedEntry(
                "Quanta Magazine",
                "https://www.quantamagazine.org/feed/",
                "Calm, careful science writing on math, physics, and biology",
                longForm,
            ),
            CuratedEntry(
                "Hacker News: Best (150+ points)",
                HACKER_NEWS_BEST_URL,
                "Hacker News's own best list, filtered on your device",
                discussion.copy(minRefreshMs = HACKER_NEWS_MIN_REFRESH_MS),
            ),
            CuratedEntry(
                "Lobsters: Top this week",
                LOBSTERS_TOP_URL,
                "The week's top stories on Lobsters",
                discussion,
            ),
            CuratedEntry(
                "Noema",
                "https://www.noemamag.com/feed/",
                "Full essays on technology, philosophy, and culture",
                longForm,
            ),
            CuratedEntry(
                "Works in Progress",
                "https://worksinprogress.co/rss.xml",
                "Essays on progress, science, and how things get built",
                longForm,
            ),
            CuratedEntry(
                "Longreads",
                "https://longreads.com/feed/",
                "Short recommendations of long stories elsewhere, some of them paid",
                longForm,
            ),
            CuratedEntry(
                "The Marginalian",
                "https://www.themarginalian.org/feed/",
                "Unhurried essays on books, art, and living well",
                longForm,
            ),
            CuratedEntry(
                "Psyche",
                "https://psyche.co/feed.rss",
                "Ideas on the mind and how to live, from the makers of Aeon",
                longForm,
            ),
            CuratedEntry(
                "Knowable Magazine",
                "https://knowablemagazine.org/rss",
                "Nonprofit science journalism that explains how things work",
                longForm,
            ),
            CuratedEntry(
                "The New Atlantis",
                "https://www.thenewatlantis.com/feed",
                "Essays on technology and society",
                longForm,
            ),
            CuratedEntry(
                "Asterisk",
                "https://asteriskmag.com/feed",
                "A quarterly magazine of ideas about the future",
                longForm,
            ),
        )

    /** Depth profile for a suggested feed of any topic (trimmed, trailing slash ignored), else null. */
    fun profileFor(url: String): FeedDepthProfile? = CuratedRssDirectory.profileFor(url)
}
