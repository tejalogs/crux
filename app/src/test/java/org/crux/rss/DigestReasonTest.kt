package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Test

class DigestReasonTest {
    private val plain =
        PickFacts(
            alsoIn = emptyList(), topics = emptyList(), feedTaste = null, site = null, hasCounts = false, discussion = 0.0,
            profile = FeedDepthProfile(), words = null, gapDays = 0.2, isNewestOfFeed = false,
        )

    private fun kindOf(facts: PickFacts) = reasonFor(facts).kind

    @Test
    fun `what was left out for a pick is said first, then what the reader likes`() {
        val all = plain.copy(alsoIn = listOf("Coast News"), topics = listOf("rivers"), feedTaste = FeedTaste(thumbsUp = 3), words = 3_000)
        assertEquals(DigestReason(DigestReasonKind.ALSO_IN, listOf("Coast News")), reasonFor(all))
        assertEquals(DigestReason(DigestReasonKind.YOUR_TOPICS, listOf("rivers")), reasonFor(all.copy(alsoIn = emptyList())))
        assertEquals(DigestReason(DigestReasonKind.LIKED_FROM_FEED, count = 3), reasonFor(all.copy(alsoIn = emptyList(), topics = emptyList())))
    }

    @Test
    fun `one story read from a feed is not a habit yet`() {
        assertEquals(DigestReason(DigestReasonKind.READ_FROM_FEED, count = 2), reasonFor(plain.copy(feedTaste = FeedTaste(readLately = 2))))
        assertEquals(DigestReasonKind.NONE, kindOf(plain.copy(feedTaste = FeedTaste(readLately = 1, thumbsUp = 1))))
    }

    @Test
    fun `discussion is named only with numbers or from a site's own best list`() {
        val hn = plain.copy(site = DiscussionSite.HACKER_NEWS)
        assertEquals(DigestReason(DigestReasonKind.MUCH_DISCUSSED, listOf("Hacker News")), reasonFor(hn.copy(hasCounts = true, discussion = 0.8)))
        assertEquals(DigestReasonKind.NONE, kindOf(hn.copy(hasCounts = true, discussion = 0.2)))
        assertEquals(DigestReasonKind.TOP_OF_SITE, kindOf(hn.copy(profile = FeedDepthProfile(isCuratedDiscussion = true))))
        assertEquals(DigestReasonKind.NONE, kindOf(hn))
    }

    @Test
    fun `length and how often a feed posts are said when known`() {
        assertEquals(DigestReason(DigestReasonKind.LONG_AND_RARE, count = 30), reasonFor(plain.copy(words = 4_000, gapDays = 29.6)))
        assertEquals(DigestReasonKind.LONG, kindOf(plain.copy(words = 4_000)))
        assertEquals(DigestReason(DigestReasonKind.RARE, count = 7), reasonFor(plain.copy(words = 800, gapDays = 7.0)))
        assertEquals(DigestReasonKind.LONG_FORM_FEED, kindOf(plain.copy(profile = FeedDepthProfile(isLongForm = true))))
        assertEquals(DigestReasonKind.SHORT, kindOf(plain.copy(words = 200, isWholeText = true)))
        assertEquals("it may be an extract", DigestReasonKind.NONE, kindOf(plain.copy(words = 200)))
        assertEquals(DigestReasonKind.NEWEST, kindOf(plain.copy(isNewestOfFeed = true)))
        assertEquals("nothing true and useful to say", DigestReasonKind.NONE, kindOf(plain.copy(words = 900, gapDays = null)))
    }
}
