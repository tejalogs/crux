package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostWriterTest {
    private val river = PostTestArticles.river
    private val riverBrief = PostWriter.brief(river)

    private fun everyPost(
        brief: PostBrief,
        ownView: String = "",
    ): List<String> = PostKind.entries.flatMap { kind -> PostLength.entries.map { PostWriter.write(brief, kind, it, ownView) } }

    @Test
    fun pointsAreTheArticlesOwnSentencesInItsOrder() {
        val places = riverBrief.points.map { river.text.indexOf(it.sentence) }
        assertTrue(riverBrief.points.size in 2..5)
        assertTrue(places.all { it >= 0 })
        assertEquals(places.sorted(), places)
        assertTrue(riverBrief.mainPoint in riverBrief.points)
        assertTrue(riverBrief.points.any { "40 percent" in it.sentence })
    }

    @Test
    fun pointsNeedNothingBeforeThem() {
        val starts = riverBrief.points.map { it.sentence.substringBefore(' ') }
        assertTrue(starts.none { it in setOf("But", "It", "They", "Then", "This") })
    }

    @Test
    fun creditsAndTheAuthorsBiographyNeverAppear() {
        (everyPost(riverBrief) + riverBrief.points.map { it.sentence }).forEach { post ->
            listOf("appeared first on", "good company", "in spring", "Feld found").forEach { assertFalse(it in post) }
        }
    }

    @Test
    fun copiedWordsStayWithinTheLimit() {
        assertTrue(riverBrief.points.sumOf { wordCount(it.sentence) } <= riverBrief.copiedWordLimit)
        assertTrue(riverBrief.copiedWordLimit <= 90)
    }

    @Test
    fun everyPostNamesTheSiteAndKeepsTheLinkAndTheLimit() {
        val view = "I grew up beside this river, and I would like to see it run free again one day."
        for (ownView in listOf("", view)) {
            for (kind in PostKind.entries) {
                val short = PostWriter.write(riverBrief, kind, PostLength.Short, ownView)
                val long = PostWriter.write(riverBrief, kind, PostLength.Long, ownView)
                assertTrue(short, weightedLength(short) <= 280)
                listOf(short, long).forEach { post ->
                    assertTrue(post, river.url in post && "River Notes" in post)
                    assertTrue(post, post.startsWith(ownView))
                }
            }
        }
    }

    @Test
    fun aLongViewIsNeverCutAndTheSourceStays() {
        val view = "word ".repeat(80).trim()
        val post = PostWriter.write(riverBrief, PostKind.KeyPoints, PostLength.Short, view)
        assertEquals("$view\n\nRiver Notes\n${river.url}", post)
    }

    @Test
    fun copiedLinesAreMarkedAsCopied() {
        val list = PostWriter.write(riverBrief, PostKind.KeyPoints, PostLength.Long)
        assertTrue(list, "Key lines from Jonas Feld, River Notes:" in list)
        val idea = PostWriter.write(riverBrief, PostKind.OneIdea, PostLength.Short)
        assertTrue(idea, idea.startsWith("“${riverBrief.mainPoint!!.sentence}”"))
    }

    @Test
    fun rewordedLinesAreCalledPointsAndCopiedOnesBesideThemAreQuoted() {
        val points = listOf(KeyPoint("The long first sentence.", "Short one."), KeyPoint("A copied line."))
        val brief = PostBrief(river, points, points.first())
        val post = PostWriter.write(brief, PostKind.KeyPoints, PostLength.Long)
        assertTrue(post, "Key points from Jonas Feld, River Notes:\n\n- Short one.\n- “A copied line.”" in post)
    }

    @Test
    fun aQuoteKeepsItsWordsAndItsSpeaker() {
        assertEquals(
            PostQuote("We counted fish every morning for nine years, and the numbers never came back", "Mara Lindqvist"),
            riverBrief.quote,
        )
        val post = PostWriter.write(riverBrief, PostKind.Quote, PostLength.Short)
        assertTrue(post, "\n\nMara Lindqvist, in River Notes\n" in post)
    }

    @Test
    fun aSpeakerIsNamedOnlyWhenTheTextDoes() {
        val text = river.text.replace("said Mara Lindqvist, who led the survey.", "one of the visitors to the salmon river said.").replace("counted fish", "counted River Alder salmon")
        val quote = requireNotNull(PostWriter.brief(river.copy(text = text, html = null, author = "")).quote)
        assertTrue(quote.text.startsWith("We counted River Alder salmon"))
        assertEquals("", quote.speaker)
    }

    @Test
    fun anEssayWrittenAsIIsQuotedWithItsAuthor() {
        val brief = PostWriter.brief(PostTestArticles.essay)
        assertEquals(1, brief.points.size)
        val post = PostWriter.write(brief, PostKind.OneIdea, PostLength.Short)
        assertTrue(post, post.contains("“${brief.mainPoint!!.sentence}”") && "Ines Moreau, Slow Pages" in post)
    }

    @Test
    fun aTeaserGivesTitleOneSentenceSourceAndLink() {
        val brief = PostWriter.brief(PostTestArticles.teaser)
        assertEquals(
            "The hidden life of moss\n\n“Moss can survive a century of drought and turn green within minutes of rain.”\n\n" +
                "From Garden Quarterly\nhttps://garden.example/moss",
            PostWriter.write(brief, PostKind.KeyPoints, PostLength.Short),
        )
        assertFalse(PostKind.KeyPoints in brief.kinds)
    }

    @Test
    fun aTeaserWithoutItsFullStopStillCountsAndACutOneDoesNot() {
        val whole = "Moss can survive a century of drought and turn green within minutes of rain"
        val teaser = PostTestArticles.teaser
        assertEquals(whole, PostWriter.brief(teaser.copy(text = "$whole\n\nRead on Garden Quarterly")).mainPoint?.sentence)
        assertNull(PostWriter.brief(teaser.copy(text = "$whole and then…")).mainPoint)
    }

    @Test
    fun aTranscriptIsQuotedWithTheSpeakerAndNeverSpeaksForThePage() {
        val turns =
            (1..6).joinToString("") {
                "<p><strong>Ana Ruiz:</strong> What did the bakery teach you in year $it?</p>" +
                    "<p><strong>Tomas Lind:</strong> Bread punishes hurry, and a good bakery is mostly patience with an oven in year $it.</p>" +
                    "<p>Flour from the same mill changes every month, so a baker has to watch the dough.</p>"
            }
        val source = PostSource("Tomas Lind on running a bakery", "", "<p>Tomas Lind has run a bakery in Malmo since 1998.</p>$turns", "kim", "Shop Talk", "https://t.example/1")
        val brief = PostWriter.brief(source)
        assertTrue(brief.points.none { "Bread" in it.sentence || "Flour" in it.sentence })
        assertEquals("Tomas Lind", brief.quote?.speaker)
        everyPost(brief).forEach { assertFalse(it, "kim" in it || "Lind:" in it) }
    }

    @Test
    fun aBookIsNotASpeaker() {
        val said = "Enchantment ends when somebody tries to own the thing that enchants them."
        val html = "<p>In a line that recalls The Paper Rabbit, he writes:</p><blockquote>$said</blockquote>"
        val quote = PostWriter.brief(PostSource("How enchantment ends", "", html, "", "Reading Room", "https://r.example/1")).quote
        assertEquals(PostQuote(said, ""), quote)
        // Nothing of the page's own is worth a line here, so the quotation carries the post.
        val brief = PostWriter.brief(PostSource("How enchantment ends", "", html, "", "Reading Room", "https://r.example/1"))
        assertTrue(everyPost(brief).all { said in it })
    }

    @Test
    fun noTextStillGivesAnHonestPost() {
        val brief = PostWriter.brief(PostSource("Session 14", "", url = "https://www.talks.example/14"))
        assertNull(brief.mainPoint)
        everyPost(brief).forEach { assertEquals("Session 14\n\ntalks.example\nhttps://www.talks.example/14", it) }
        assertEquals("", PostWriter.write(PostWriter.brief(PostSource("", "")), PostKind.OneIdea, PostLength.Short))
    }

    @Test
    fun aSocialPostIsQuotedAndItsWriterNamed() {
        val brief = PostWriter.brief(PostTestArticles.socialPost)
        everyPost(brief).forEach { post ->
            assertTrue(post, "Rosa Keller" in post && "“" in post && PostTestArticles.socialPost.url in post)
            assertFalse(post, "#bikes" in post || "bikes.example" in post)
        }
    }

    @Test
    fun otherLanguagesGiveWholeSentences() {
        listOf(PostTestArticles.HINDI, PostTestArticles.GERMAN, PostTestArticles.JAPANESE).forEach { text ->
            val brief = PostWriter.brief(PostSource("", text, author = "", siteName = "Brücke", url = "https://b.example/1"))
            val main = assertNotNull(brief.mainPoint).let { brief.mainPoint!!.sentence }
            assertTrue(main, main in text && main.last() in ".。।")
            everyPost(brief).forEach { assertTrue(it, main in it && "https://b.example/1" in it) }
        }
    }

    @Test
    fun marksInsideAQuotationBecomeSingle() {
        assertEquals("“She called it ‘the long wait’ and left.”", quoted("She called it “the long wait” and left."))
        assertEquals("“All of it.”", quoted("“All of it.”"))
        assertNotEquals("", quoted("\"Odd"))
    }

    @Test
    fun aVeryLongArticleIsReadQuickly() {
        val long = river.copy(text = List(28) { river.text }.joinToString("\n\n"), html = null)
        PostWriter.brief(river)
        val start = System.nanoTime()
        PostWriter.brief(long)
        val took = (System.nanoTime() - start) / 1_000_000
        // Loose, for a busy machine: it guards against a pattern that backtracks, not a slow second.
        assertTrue("took $took ms", took < 3_000)
    }

    @Test
    fun hostileTextDoesNotStallThePatterns() {
        val texts = listOf("A".repeat(60_000), "Aa ".repeat(20_000), "“a said Bob, ".repeat(4_000), "a.b.".repeat(15_000), "(((\"".repeat(9_000))
        val start = System.nanoTime()
        texts.forEach { everyPost(PostWriter.brief(PostSource("Title of it", "The $it and the end of it is this.", url = "https://a.example"))) }
        assertTrue((System.nanoTime() - start) / 1_000_000 < 15_000)
    }
}
