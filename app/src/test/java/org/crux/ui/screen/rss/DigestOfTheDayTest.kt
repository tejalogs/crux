package org.crux.ui.screen.rss

import org.crux.rss.DigestReason
import org.crux.rss.DigestReasonKind
import org.crux.rss.RssArticle
import org.crux.rss.RssDigestEntry
import org.crux.rss.RssFeedDisplayMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DigestOfTheDayTest {
    private fun article(
        id: String,
        read: Boolean = false,
    ) = RssArticle(
        id = id,
        feedId = 1,
        feedTitle = "Field Notes",
        feedIconUrl = null,
        feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
        title = "Title $id",
        link = "https://example.org/$id",
        isRead = read,
    )

    private fun why(id: String) = DigestReason(DigestReasonKind.YOUR_TOPICS, names = listOf(id))

    private fun entries(vararg ids: String) = ids.map { RssDigestEntry(article(it), 1.0, why(it)) }

    private fun articles(
        vararg ids: String,
        read: Set<String> = emptySet(),
    ) = ids.map { article(it, it in read) }

    @Test
    fun `the first look at a day takes the fresh picks`() {
        val day = nextDigestDay(null, DAY, entries("a", "b"), articles("a", "b"))
        assertEquals(listOf("a", "b"), day.picks.map { it.articleId })
        assertEquals(DAY, day.day)
    }

    @Test
    fun `reading a pick does not bring another one in its place`() {
        val held = DigestDay(DAY, listOf(DigestPick("a", "Why a"), DigestPick("b", "Why b")))
        val next = nextDigestDay(held, DAY, entries("b", "c"), articles("a", "b", "c", read = setOf("a")))
        assertEquals(held, next)
    }

    @Test
    fun `until something is read the picks follow the newest stories`() {
        val held = DigestDay(DAY, listOf(DigestPick("a", "Why a")))
        val next = nextDigestDay(held, DAY, entries("n", "a"), articles("a", "n"))
        assertEquals(listOf("n", "a"), next.picks.map { it.articleId })
    }

    @Test
    fun `a thumb up or down does not deal the stories anew`() {
        val held = DigestDay(DAY, listOf(DigestPick("a", "Why a"), DigestPick("b", "Why b")))
        val next = nextDigestDay(held, DAY, entries("b", "c"), articles("a", "b", "c"), judged = setOf("a"))
        assertEquals(held, next)
    }

    @Test
    fun `a new day starts new picks`() {
        val held = DigestDay(DAY, listOf(DigestPick("a", "Why a")))
        val next = nextDigestDay(held, DAY + 1, entries("x"), articles("a", "x", read = setOf("a")))
        assertEquals(DigestDay(DAY + 1, listOf(DigestPick("x", reason = "", why = why("x")))), next)
    }

    @Test
    fun `stories the person asked for stay although nothing is read yet`() {
        val chosen = digestDayOf(DAY, entries("x"), isChosen = true)
        assertEquals(chosen, nextDigestDay(chosen, DAY, entries("a"), articles("a", "x")))
        assertEquals(listOf("a"), nextDigestDay(chosen, DAY + 1, entries("a"), articles("a", "x")).picks.map { it.articleId })
    }

    @Test
    fun `picks whose stories are all gone give way to the fresh ones`() {
        val held = DigestDay(DAY, listOf(DigestPick("gone", "Why")))
        val next = nextDigestDay(held, DAY, entries("x"), articles("x"))
        assertEquals(listOf("x"), next.picks.map { it.articleId })
    }

    @Test
    fun `nothing fresh keeps an empty day empty`() {
        assertTrue(nextDigestDay(null, DAY, emptyList(), emptyList()).picks.isEmpty())
    }

    @Test
    fun `the shown stories carry their newest state and keep their order`() {
        val held = DigestDay(DAY, listOf(DigestPick("b", "Why b"), DigestPick("gone", ""), DigestPick("a", "Why a", isExplore = true)))
        val shown = held.stories(articles("a", "b", read = setOf("b")))
        assertEquals(listOf("b", "a"), shown.map { it.article.id })
        assertTrue(shown.first().article.isRead)
        assertTrue(shown.last().isExplore)
    }

    @Test
    fun `a kept day survives being written down`() {
        val held = DigestDay(DAY, listOf(DigestPick("a", "Long read \u00b7 6 min"), DigestPick("b", "", isExplore = true)))
        assertEquals(held, digestDayFrom(held.written()))
    }

    @Test
    fun `a day saved by an earlier version still loads`() {
        val saved = """{"day":20261225,"picks":[{"articleId":"a","reason":"Long read \u00b7 6 min \u00b7 Field Notes"},{"articleId":"b","reason":"Explore \u00b7 Field Notes","isExplore":true}],"isChosen":true}"""
        val day = digestDayFrom(saved)!!
        assertEquals(listOf("a", "b"), day.picks.map { it.articleId })
        assertTrue(day.isChosen && day.picks.last().isExplore)
        assertEquals("Long read", reasonWorthSaying(day.picks.first().reason, "Field Notes"))
        assertEquals(null, day.picks.first().why)
    }

    /** What the app looked like before reasons were facts. */
    @Serializable
    private data class EarlierPick(val articleId: String, val reason: String, val isExplore: Boolean = false)

    @Serializable
    private data class EarlierDay(val day: Long, val picks: List<EarlierPick>, val isChosen: Boolean = false)

    @Test
    fun `an earlier version can read a day saved now`() {
        val written = digestDayOf(DAY, entries("a", "b")).written()
        val read = Json { ignoreUnknownKeys = true }.decodeFromString(EarlierDay.serializer(), written)
        assertEquals(listOf(EarlierPick("a", ""), EarlierPick("b", "")), read.picks)
    }

    @Test
    fun `a reason from a later version is left out, not the day`() {
        val saved = """{"day":20261225,"picks":[{"articleId":"a","reason":"","why":{"kind":"FROM_THE_FUTURE","count":3}}]}"""
        assertEquals(DigestReasonKind.NONE, digestDayFrom(saved)!!.picks.single().why!!.kind)
    }

    @Test
    fun `a damaged note counts as no day at all`() {
        assertEquals(null, digestDayFrom("{not json"))
        assertEquals(null, digestDayFrom(null))
    }

    private companion object {
        const val DAY = 20261225L
    }
}
