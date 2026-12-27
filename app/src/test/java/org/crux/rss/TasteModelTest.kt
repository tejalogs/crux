package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteModelTest {
    private val now = 1_800_000_000_000L

    private fun article(
        id: String,
        title: String,
        snippet: String = "",
        feedId: Long = 1,
    ) = RssArticle(
        id = id,
        feedId = feedId,
        feedTitle = "Feed $feedId",
        feedIconUrl = null,
        feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
        title = title,
        link = "https://example.org/$id",
        snippet = snippet,
    )

    private fun signal(
        id: String,
        type: RssSignalType,
        daysAgo: Long = 0,
    ) = RssArticleSignal(id, type, now - daysAgo * 86_400_000L)

    @Test
    fun `a thumb down wins and further likes add a little`() {
        assertEquals(-1.0, combinedLabel(listOf(RssSignalType.OPENED, RssSignalType.LESS_LIKE_THIS)), 0.001)
        val combined = combinedLabel(listOf(RssSignalType.OPENED, RssSignalType.SAVED, RssSignalType.MORE_LIKE_THIS))
        assertTrue(combined > 0.95 && combined <= 1.0)
        assertEquals(0.0, combinedLabel(emptyList()), 0.0)
    }

    @Test
    fun `opening a story is neutral and making a post from it is a strong like`() {
        assertEquals(0.0, combinedLabel(listOf(RssSignalType.OPENED)), 0.0)
        assertEquals(0.85, combinedLabel(listOf(RssSignalType.OPENED, RssSignalType.POSTED)), 0.001)
        val text = textVectorsOf(listOf(article("a", "River maps")))
        assertEquals(Taste(), learnTaste(text, listOf(signal("a", RssSignalType.OPENED)), now))
    }

    @Test
    fun `old likes count less`() {
        val text = textVectorsOf(listOf(article("a", "River maps")))
        val fresh = learnTaste(text, listOf(signal("a", RssSignalType.MORE_LIKE_THIS)), now)
        val old = learnTaste(text, listOf(signal("a", RssSignalType.MORE_LIKE_THIS, daysAgo = 90)), now)
        assertEquals(fresh.evidence / 2, old.evidence, 0.001)
    }

    @Test
    fun `places run from last to first and equals share the middle`() {
        val vectors = mapOf("river" to mapOf("river" to 1.0), "x" to mapOf("x" to 1.0), "y" to mapOf("y" to 1.0), "tax" to mapOf("tax" to 1.0))
        val places = Taste(weights = mapOf("river" to 0.02, "tax" to -0.01)).placesOf(vectors)
        assertEquals(1.0, places.getValue("river"), 0.001)
        assertEquals(0.5, places.getValue("x"), 0.001)
        assertEquals(0.5, places.getValue("y"), 0.001)
        assertEquals(0.0, places.getValue("tax"), 0.001)
        assertEquals(listOf(0.5, 0.5), Taste().placesOf(vectors.filterKeys { it in setOf("x", "y") }).values.toList())
    }

    @Test
    fun `an everyday word is no interest and a word is named once`() {
        val liked = (1..3).map { article("l$it", "River maps of people number$it") }
        val rest = (1..30).map { article("r$it", "Story about people in town$it") }
        val candidate = article("c", "New river maps and people")
        val text = textVectorsOf(liked + rest + candidate)
        val taste = learnTaste(text, liked.map { signal(it.id, RssSignalType.READ_DEEPLY) }, now)
        val named = taste.interestsMetBy(text.byArticle.getValue("c"), titleTermsOf(candidate.title))
        assertTrue("$named", named.isNotEmpty())
        assertFalse("$named", named.any { "people" in it })
        assertEquals("$named", named.flatMap { it.split(' ') }.distinct().size, named.flatMap { it.split(' ') }.size)
    }

    @Test
    fun `a word that names no subject, or stands only in the summary, is not named`() {
        val liked = (1..3).map { article("l$it", "The problem with ferry number$it", "Harbours and life") }
        val problem = article("c1", "A problem of life", "ferry")
        val ferry = article("c2", "The last ferry")
        val text = textVectorsOf(liked + problem + ferry)
        val taste = learnTaste(text, liked.map { signal(it.id, RssSignalType.READ_DEEPLY) }, now)
        assertEquals(emptyList<String>(), taste.interestsMetBy(text.byArticle.getValue("c1"), titleTermsOf(problem.title)))
        assertEquals(listOf("ferry"), taste.interestsMetBy(text.byArticle.getValue("c2"), titleTermsOf(ferry.title)))
    }

    @Test
    fun `what was done with a feed's stories is counted per story`() {
        val articles = listOf(article("a", "A"), article("b", "B"), article("c", "C", feedId = 2), article("d", "D", feedId = 3))
        val signals =
            listOf(
                signal("a", RssSignalType.OPENED), signal("a", RssSignalType.READ_DEEPLY), signal("a", RssSignalType.MORE_LIKE_THIS),
                signal("b", RssSignalType.READ_DEEPLY, daysAgo = 60), signal("c", RssSignalType.LESS_LIKE_THIS), signal("gone", RssSignalType.SAVED),
            )
        val tastes = feedTastesFrom(articles, signals, now)
        assertEquals(FeedTaste(liked = 2, disliked = 0, thumbsUp = 1, readLately = 1), tastes[1])
        assertTrue(tastes.getValue(1).lean > 0 && tastes.getValue(2).lean < 0)
        assertFalse(3L in tastes)
    }

    @Test
    fun `pronouns, filler, months and weekdays are never interests`() {
        val tokens =
            tokenizeArticle(article("p", "Lutnick coupons: his deputies said so much in December", "She got these this Friday, every week of the year")).keys
        listOf("his", "she", "said", "got", "these", "much", "december", "friday", "week", "year").forEach { assertFalse(it, it in tokens) }
        listOf("lutnick", "deputies", "coupons").forEach { assertTrue(it, it in tokens) }
    }
}
