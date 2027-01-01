package org.crux.ui.screen.rss

import org.crux.rss.DigestReason
import org.crux.rss.DigestReasonKind
import org.crux.ui.picture.ScreenPictureTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DigestReasonTextTest : ScreenPictureTest() {
    /** Draws one text per reason, so the words come from the same resources as on the phone. */
    private fun wordsOf(vararg reasons: DigestReason): List<String?> {
        val words = mutableListOf<String?>()
        rule.setContent { reasons.forEach { words += it.words() } }
        rule.waitForIdle()
        return words.take(reasons.size)
    }

    @Test
    fun `every reason has plain words`() {
        val expected =
            mapOf(
                DigestReason() to null,
                DigestReason(DigestReasonKind.ALSO_IN, listOf("Coast Paper")) to "Also in Coast Paper",
                DigestReason(DigestReasonKind.ALSO_IN, listOf("Coast Paper", "Field Notes")) to "Also in Coast Paper, Field Notes",
                DigestReason(DigestReasonKind.ALSO_IN, listOf("Coast Paper", "Field Notes", "Daily Mast")) to "Also in Coast Paper, Field Notes and 1 more",
                DigestReason(DigestReasonKind.YOUR_TOPICS, listOf("maps", "rivers")) to "Matches your interest in maps, rivers",
                DigestReason(DigestReasonKind.READ_FROM_FEED, count = 4) to "You read 4 stories from this feed lately",
                DigestReason(DigestReasonKind.LIKED_FROM_FEED, count = 2) to "You liked 2 stories from this feed",
                DigestReason(DigestReasonKind.MUCH_DISCUSSED, listOf("Lobsters")) to "Well discussed on Lobsters",
                DigestReason(DigestReasonKind.TOP_OF_SITE, listOf("Lobsters")) to "Among the top stories on Lobsters",
                DigestReason(DigestReasonKind.LONG_AND_RARE, count = 30) to "Long read from a feed that posts monthly",
                DigestReason(DigestReasonKind.LONG) to "Long read",
                DigestReason(DigestReasonKind.RARE, count = 7) to "This feed posts about once a week",
                DigestReason(DigestReasonKind.LONG_FORM_FEED) to "From a feed of long reads",
                DigestReason(DigestReasonKind.SHORT) to "A short read",
                DigestReason(DigestReasonKind.NEWEST) to "The newest from this feed",
                DigestReason(DigestReasonKind.UNREAD_FEED) to "From a feed you have not read lately",
            )
        assertEquals("all kinds are here", DigestReasonKind.entries.toSet(), expected.keys.map { it.kind }.toSet())
        assertEquals(expected.values.toList(), wordsOf(*expected.keys.toTypedArray()))
    }

    @Test
    fun `a reason that lost its names says nothing`() =
        assertEquals(
            listOf(null, null, null),
            wordsOf(DigestReason(DigestReasonKind.ALSO_IN), DigestReason(DigestReasonKind.YOUR_TOPICS), DigestReason(DigestReasonKind.TOP_OF_SITE)),
        )

    @Test
    fun `the gap between posts becomes words`() =
        assertEquals(
            listOf(PostsAbout.WEEKLY, PostsAbout.EVERY_TWO_WEEKS, PostsAbout.MONTHLY, PostsAbout.A_FEW_TIMES_A_YEAR),
            listOf(7, 14, 31, 90).map(PostsAbout::every),
        )
}
