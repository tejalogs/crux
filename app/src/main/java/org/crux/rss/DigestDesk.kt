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
        val now = System.currentTimeMillis()
        return RssDigestRanker.buildDailyDigest(
            articles = db.newestRowsPerFeed(feeds.map { it.id }, hideSponsored),
            learnedFrom = db.rowsWithTaste(),
            touchedFeeds = db.feedsWithSignalSince(now - (LATELY_DAYS * MS_PER_DAY).toLong()),
            signals = signals,
            nowMs = now,
            feedProfiles = depthProfilesFor(feeds),
            offered = offered.load().timesBefore(RssDigestRanker.currentDaySeed()),
            excluded = excluding,
        )
    }

    /**
     * Stories to put in place of everything shown today, [onScreen] included. All of them count as shown from
     * here on, so that [rowsFor] keeps the new ones and none of the others comes back at the next tap.
     */
    fun pickOthers(
        feeds: List<RssFeed>,
        signals: List<RssArticleSignal>,
        hideSponsored: Boolean,
        onScreen: Set<String>,
    ): List<RssDigestEntry> {
        val picks = pick(feeds, signals, hideSponsored, excluding = onScreen + shownToday())
        offered.remember(onScreen + picks.map { it.article.id }, RssDigestRanker.currentDaySeed())
        return picks
    }

    /**
     * The whole rows of [picks], of what was shown today and of what the list holds for today. The list of
     * all stories has only the newest, so a pick from a rare feed, or one held since this morning, may not be in it.
     */
    fun rowsFor(picks: List<RssDigestEntry>): List<RssArticle> =
        db.articlesByIds(picks.map { it.article.id }.toSet() + shownToday() + offered.heldOn(RssDigestRanker.currentDaySeed()))

    private fun shownToday(): Set<String> = offered.load().shownOn(RssDigestRanker.currentDaySeed())

    private fun depthProfilesFor(feeds: List<RssFeed>): Map<Long, FeedDepthProfile> =
        feeds.mapNotNull { feed -> BestReadsDirectory.profileFor(feed.url)?.let { feed.id to it } }.toMap()
}
