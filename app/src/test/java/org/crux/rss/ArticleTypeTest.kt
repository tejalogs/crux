package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleTypeTest {
    private fun assertType(
        type: ArticleType,
        vararg titles: String,
    ) = titles.forEach { assertEquals(it, type, articleTypeOf(it, "https://example.org/2026/12/a-post")) }

    @Test
    fun `threads, job posts and update lists are not stories`() =
        assertType(
            ArticleType.NOT_A_STORY,
            "Open Thread 412",
            "Weekly discussion thread",
            "What are you working on this week?",
            "Ask HN: Who is hiring? (December 2026)",
            "Acme (YC W24) Is Hiring a Founding Engineer",
            "We\u2019re hiring",
            "We\u2019re looking for editors",
            "Security updates for Friday",
            "Friday Squid Blogging: A Very Small Squid",
            "Upcoming Speaking Engagements",
        )

    @Test
    fun `deals, coupons and buying guides are shopping`() =
        assertType(
            ArticleType.SHOPPING,
            "The best early headphone deals right now",
            "Mattress coupons for December",
            "Save $80 on a small vacuum",
            "Headphones are 40% off today",
            "The holiday gift guide for walkers",
            "Best Standing Desks (2026)",
            "The 9 best robot vacuums of 2026",
        )

    @Test
    fun `round-ups and audio posts are lowered`() {
        assertType(
            ArticleType.ROUND_UP_OR_AUDIO,
            "Podcast: talking to a lighthouse keeper",
            "Rivers and maps, Episode 14",
            "Reading the old texts \u2013 Session 14",
            "Transcript: the minister on trains",
            "Weekly links",
            "This week in gardening",
            "2026 in maps: year in review",
            "[AINews] a quiet day",
            "Garden notes, issue #51",
        )
        assertEquals(ArticleType.ROUND_UP_OR_AUDIO, articleTypeOf("Ana Reyes: Building a Bridge", "https://example.org/the-talk-podcast/ana-reyes/"))
    }

    @Test
    fun `numbered lists, best-of lists and product reviews are lowered a little`() =
        assertType(
            ArticleType.LIST_OR_REVIEW,
            "7 ways to sharpen a knife",
            "The 12 quiet habits of good neighbours",
            "Seven lessons from a small farm",
            "Our Top 10 Reads Of 2026",
            "Trees and Birds: Favorite Books of 2026",
            "The best essays of 2026",
            "Acme Kettle 3 review: loud but quick",
            "New Release: Garden Browser 15",
        )

    /** Each of these was, or could be, caught by a rule that is a little too wide. */
    @Test
    fun `ordinary articles stay articles`() =
        assertType(
            ArticleType.ARTICLE,
            "The Lakers RSN Deal",
            "Review: Recession",
            "Starship's triumph in Texas this week",
            "Book review: a life among whales",
            "Why nobody is hiring young carpenters",
            "The best money ever spent",
            "2027 is our last chance to fix the dams",
            "How podcasts changed local radio",
            "300 years of a harbour town",
            "The deal that ended the canal war",
            "A year in the life of a review board",
            "Judicial review: who watches the court",
            "The session that saved the forest",
            "What are you worth? The price of a life",
            "The year in review: what the courts changed",
            "Issue 12 and the vote that split a town",
            "",
        )

    @Test
    fun `only the path of an address counts, not its host or search words`() {
        assertEquals(ArticleType.ARTICLE, articleTypeOf("A bridge", "https://podcast.example.org/a-bridge"))
        assertEquals(ArticleType.ARTICLE, articleTypeOf("A bridge", "https://example.org/a-bridge?from=/deals/"))
        assertEquals(ArticleType.SHOPPING, articleTypeOf("A kettle", "https://example.org/deals/a-kettle"))
    }
}
