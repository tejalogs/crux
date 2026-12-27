package org.crux.ui.screen.rss

import kotlinx.coroutines.CancellationException
import org.crux.rss.CuratedRssDirectory
import org.crux.rss.RssFeed
import org.crux.rss.feedUrlKey

/*
 * Following a whole topic from the list of suggested feeds, as plain functions. What is drawn is in
 * RssCuratedSourcesSection.kt.
 */

/** What one tap on "Follow all" did. [addedUrls] are kept so the page can tell how their first update went. */
internal data class TopicFollowResult(
    val addedUrls: Set<String>,
    val failed: Int,
)

/** The feeds of a topic that are not followed yet. */
internal fun feedsToFollow(
    topic: List<CuratedRssDirectory.CuratedFeed>,
    followedUrls: Collection<String>,
): List<CuratedRssDirectory.CuratedFeed> {
    val followed = followedUrls.mapTo(mutableSetOf(), ::feedUrlKey)
    return topic.filter { feedUrlKey(it.url) !in followed }
}

/**
 * Adds every feed of [topic] that is not followed yet. One that cannot be saved does not stop the
 * others; it is counted, so the reader hears about it. [followedUrls] is read here and not taken from
 * the screen, because adding a feed again would undo a name or folder the reader gave it.
 */
internal suspend fun followTopic(
    topic: List<CuratedRssDirectory.CuratedFeed>,
    followedUrls: suspend () -> Collection<String>,
    add: suspend (CuratedRssDirectory.CuratedFeed) -> Long,
): TopicFollowResult {
    val wanted =
        try {
            feedsToFollow(topic, followedUrls())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return TopicFollowResult(addedUrls = emptySet(), failed = topic.size)
        }
    val added = wanted.filter { isAdded(it, add) }
    return TopicFollowResult(addedUrls = added.mapTo(mutableSetOf()) { it.url }, failed = wanted.size - added.size)
}

private suspend fun isAdded(
    feed: CuratedRssDirectory.CuratedFeed,
    add: suspend (CuratedRssDirectory.CuratedFeed) -> Long,
): Boolean =
    try {
        add(feed) > 0L
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

/** How many of the feeds just added could not fetch their first articles, for example without a connection. */
internal fun notUpdatedYet(
    addedUrls: Set<String>,
    feeds: List<RssFeed>,
): Int = feeds.count { it.url in addedUrls && !it.lastError.isNullOrBlank() }
