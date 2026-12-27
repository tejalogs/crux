package org.crux.rss

/** Reads what the ranker needs from the phone's own storage; nothing here goes to the network. */
internal class DigestDesk(
    private val db: RssDatabase,
    private val offered: OfferedStories,
) {
    /** The best stories now. [excluding] names stories that must not come, such as those on screen. */
    fun pick(
        feeds: List<RssFeed>,
        signals: List<RssArticleSignal>,
        hideSponsored: Boolean,
        excluding: Set<String> = emptySet(),
    ): List<RssDigestEntry> {
        val recent = db.newestRowsPerFeed(feeds.map { it.id }, hideSponsored)
        return RssDigestRanker.buildDailyDigest(
            articles = (recent + db.rowsWithTaste()).distinctBy { it.id },
            signals = signals,
            feedProfiles = depthProfilesFor(feeds),
            offered = offered.load().timesBefore(RssDigestRanker.currentDaySeed()),
            excluded = excluding,
        )
    }

    /** Stories to put in place of everything shown today, [onScreen] included. */
    fun pickOthers(
        feeds: List<RssFeed>,
        signals: List<RssArticleSignal>,
        hideSponsored: Boolean,
        onScreen: Set<String>,
    ): List<RssDigestEntry> = pick(feeds, signals, hideSponsored, excluding = onScreen + shownToday())

    /**
     * The whole rows of [picks] and of what was shown today. The list of all stories holds only the newest,
     * so a pick from a rare feed, or one held since this morning, may not be in it.
     */
    fun rowsFor(picks: List<RssDigestEntry>): List<RssArticle> = db.articlesByIds(picks.map { it.article.id }.toSet() + shownToday())

    private fun shownToday(): Set<String> = offered.load().shownOn(RssDigestRanker.currentDaySeed())

    private fun depthProfilesFor(feeds: List<RssFeed>): Map<Long, FeedDepthProfile> =
        feeds.mapNotNull { feed -> BestReadsDirectory.profileFor(feed.url)?.let { feed.id to it } }.toMap()
}
