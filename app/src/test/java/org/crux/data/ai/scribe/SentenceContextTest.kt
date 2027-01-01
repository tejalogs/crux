package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A line passed on alone must not say what its article does not. */
class SentenceContextTest {
    private val claim = "Wolves came back to the valley because the farmers left it."

    private fun brief(vararg paragraphs: String) = PostWriter.brief(PostTestArticles.valley(*paragraphs))

    private fun PostBrief.offered(): List<String> = points.map { it.sentence } + listOfNotNull(quote?.text)

    private fun assertNotOffered(
        words: String,
        vararg paragraphs: String,
    ) {
        val offered = brief(*paragraphs).offered()
        assertTrue("${paragraphs.toList()}\n$offered", offered.none { words in it })
    }

    @Test
    fun aClaimThatStandsIsOffered() {
        assertEquals(claim, brief("$claim The county keeps a map of them.").mainPoint?.sentence)
    }

    @Test
    fun aClaimTheNextSentenceAnswersIsNotOffered() {
        listOf(
            "But the records say something else.",
            "Yet the records say something else.",
            "However, the records say something else.",
            "Instead, they followed the deer.",
            "Except that the farmers never left.",
            "That is wrong.",
            "That’s not what the records say.",
            "Not so.",
            "In reality, they followed the deer.",
            "The trouble is, no farmer ever left.",
            "The records, however, say something else.",
            "The records say otherwise.",
            "Is that really true?",
            "That is what the minister believes.",
            "I don’t think so.",
        ).forEach { answer ->
            assertNotOffered(claim, "$claim $answer")
            assertNotOffered(claim, claim, answer)
        }
    }

    @Test
    fun aDenialReachesBackOverWhatLedUpToIt() {
        assertNotOffered(claim, "$claim The hills were empty for ten years. This is a myth.")
        assertNotOffered(claim, "$claim The hills were empty for ten years.", "I think this is mostly impossible: no farmer ever left.")
    }

    @Test
    fun anAnsweredLineIsNotTheAuthorsQuoteEither() {
        val own = "I believe that the valley belongs to the wolves because they were here first."
        assertEquals(own, brief("$own Nobody asked them.").offered().single())
        assertNotOffered(own, "$own But I was wrong about that.")
    }

    @Test
    fun anAnsweredQuotationIsNotOffered() {
        val said = "Wolves came back to the valley because the farmers left it"
        assertEquals("Ana Ruiz", brief("“$said,” said Ana Ruiz. She has counted them for years.").quote?.speaker)
        assertNotOffered(said, "“$said,” said Ana Ruiz. “But the records say something else.”")
        assertNotOffered(said, "“$said,” Ana Ruiz told me. But the records say something else.")
        assertTrue(brief("“$said,” Ana Ruiz falsely claimed, wrote the county.").quote?.text != said)
        val block = PostTestArticles.valley().copy(html = "<p>Ana Ruiz writes:</p><blockquote>$said.</blockquote><p>But the records say something else.</p>")
        assertTrue(PostWriter.brief(block).offered().none { said in it })
    }

    @Test
    fun theMiddleOfAQuotationIsNotTheWritersOwn() {
        val inside = "My wolves taught me that the valley belongs to nobody at all."
        listOf('“' to '”', '"' to '"').forEach { (open, close) ->
            val first = "${open}People here are scared of a story. $claim $inside Ask anyone at the market,$close said Ana Ruiz, who runs a wolf lobby."
            val brief = brief(first)
            assertTrue(brief.points.none { it.sentence == claim || it.sentence == inside })
            assertTrue(brief.quote.toString(), brief.quote?.speaker != "Jonas Feld" || brief.quote.text !in first)
        }
        // Every paragraph of a long quotation opens with a mark, and only the last one closes.
        assertNotOffered(claim, "“People here are scared of a story. $claim", "“Ask anyone at the market,” said Ana Ruiz.")
    }

    @Test
    fun whatOthersThinkIsNotTheWritersClaim() {
        listOf(
            "Many people think wolves came back to the valley because the farmers left it.",
            "It is often said that wolves came back to the valley because the farmers left it.",
            "People have been claiming that the wolves came back because the farmers left.",
            "Critics of the park say the wolves came back because the farmers left it.",
            "The return of the wolves is often attributed to the farmers who left the valley.",
            "The wolves are supposed to leave the valley as soon as the farmers return to it.",
            "Conventional wisdom has wolves leaving the valley as soon as farmers return.",
            "You could argue that wolves came back to the valley because farmers left it.",
            "Maybe wolves came back to the valley because the farmers left it.",
        ).forEach { assertNotOffered(it, "$it The county keeps a map of them.") }
    }

    @Test
    fun aReportedClaimKeepsItsSourceAndIsNotTheMainPoint() {
        val report = "The minister claims that wolves in the valley take 400 sheep because nobody guards them."
        val brief = brief("$report The county keeps a map of them.", "Wolves in the valley eat deer, which means fewer young trees are lost.")
        assertEquals("Wolves in the valley eat deer, which means fewer young trees are lost.", brief.mainPoint?.sentence)
    }

    @Test
    fun wordsThatAreTrueForADayAreNotOffered() {
        listOf(
            "Hale Works will cut 500 jobs in the valley this week, the largest cut in its history.",
            "Yesterday the valley lost 500 jobs, which means the largest cut in its history.",
            "The valley has just lost 500 jobs because of the largest cut in its history.",
            "Hale Works announced the largest cut in the history of the valley today.",
            "Today, March 3rd 2026, is the first anniversary of the largest cut in the valley.",
        ).forEach { assertNotOffered(it, it) }
        val dated = "Hale Works announced on March 3, 2026, that the valley loses 500 jobs, not today but in May."
        assertTrue(dated in brief(dated).offered())
    }

    @Test
    fun wordsThatPointAtAnotherSentenceAreNotOffered() {
        listOf(
            "The new law should fix that gap because it gives every farmer a seat.",
            "Fences in the valley can erode that very skill, leaving fewer people who know the wolves.",
            "What seemed embarrassing at the time turned out to save 400 sheep every year.",
            "Wolves, on the other hand, take 400 sheep every year because nobody guards them.",
        ).forEach { assertNotOffered(it, it) }
        val plain = "What seemed embarrassing in 1990 turned out to save 400 sheep every year."
        assertTrue(plain in brief(plain).offered())
    }

    @Test
    fun aListOfMythsIsNotWhatTheArticleSays() {
        val myth = "Older adults need far less sleep than younger adults, because the body slows down."
        val source = PostTestArticles.valley()
        fun offered(html: String) = PostWriter.brief(source.copy(text = "", html = html + source.text.split("\n\n").joinToString("") { "<p>$it</p>" })).offered()
        assertTrue(offered("<h2>Five facts about sleep</h2><ul><li>$myth</li></ul>").any { it == myth })
        listOf(
            "<h2>Five myths about sleep</h2><ul><li>$myth</li></ul>",
            "<h2>Five myths about sleep</h2><p>$myth</p>",
            "<p>Here is what critics say:</p><ul><li>$myth</li></ul>",
            "<p>Mistakes to avoid:</p><p>$myth</p>",
            "<p>The minister answered:</p><p>$myth</p>",
        ).forEach { assertTrue(it, offered(it).none { line -> line == myth }) }
        assertNotOffered(myth, "Some things that people believe about sleep are wrong:", myth)
    }

    @Test
    fun otherLanguagesHaveTheirOwnTurnsAndMarks() {
        fun main(text: String) = PostWriter.brief(PostSource("", text, author = "", siteName = "Tal", url = "https://t.example/1")).mainPoint?.sentence.orEmpty()
        val german = "Die Wölfe sind im Tal für alle Verluste der Bauern verantwortlich."
        val french = "Les loups sont responsables de toutes les pertes des éleveurs dans la vallée."
        assertTrue(german in main("$german Die Stadt führt eine Karte."))
        assertFalse(german in main("$german Das ist aber falsch."))
        assertTrue(french in main("$french La ville garde une carte."))
        assertFalse(french in main("$french Mais les chiffres disent le contraire."))
        val quoted = "„Wölfe müssen in jedem Tal sofort geschossen werden, sonst sterben die Dörfer.“"
        assertFalse("Wölfe" in main("$quoted Das sagte der Minister am Montag in der Stadt."))
        assertEquals("“Er nannte es ‘das lange Warten’ und ging.”", quoted("Er nannte es „das lange Warten“ und ging."))
        assertEquals("“Il parle de ‘la longue attente’ ici.”", quoted("Il parle de «la longue attente» ici."))
    }

    @Test
    fun anInterviewWithoutNamesIsNotSignedByTheOneWhoAsked() {
        val answers =
            listOf(
                "What did the wolves teach you about the valley?" to "My wolves taught me that the valley belongs to nobody at all.",
                "How did the farmers take it when you told them?" to "We lost friends over the wolves because nobody wanted to listen to us.",
                "Would you do it again?" to "I would, because the valley needs its wolves more than it needs me.",
            )
        val html = "<p>Ana Ruiz has studied the valley since 1998.</p>" + answers.joinToString("") { (asked, said) -> "<p><b>$asked</b></p><p>$said</p>" }
        val source = PostTestArticles.valley().copy(title = "Ana Ruiz on living with wolves", text = "", html = html)
        val brief = PostWriter.brief(source)
        assertEquals("Ana Ruiz", brief.quote?.speaker)
        assertTrue(brief.points.none { point -> answers.any { it.second == point.sentence } })
        val unnamed = PostWriter.brief(source.copy(title = "Living with wolves"))
        assertTrue(unnamed.quote.toString(), unnamed.quote?.speaker != "Jonas Feld")
    }

    @Test
    fun aGuideWithQuestionsIsStillTheWritersOwn() {
        val html =
            (1..3).joinToString("") { "<h3>What should you do in year $it?</h3><p>Fences around the valley keep $it percent of the wolves out, because they climb badly.</p>" }
        assertTrue(PostWriter.brief(PostTestArticles.valley().copy(text = "", html = html)).points.isNotEmpty())
    }

    @Test
    fun speakersWithATimeOrOnALineOfTheirOwnAreKnown() {
        fun blocks(form: (String) -> String) =
            (1..3).flatMap {
                listOf(form("Ana Ruiz"), "I count the wolves every spring in year $it.", form("Ben Holt"), "We count the sheep in year $it.")
            }.joinToString("\n\n")
        listOf<(String) -> String>({ it }, { "$it (00:12)" }, { "$it [1:00:12]:" }).forEach { form ->
            val marked = ArticleBlocks.of(PostSource("Counting", blocks(form)))
            assertEquals(form("Name"), setOf("Ana Ruiz", "Ben Holt"), marked.map { it.speaker }.toSet())
            assertTrue(marked.all { it.kind == BlockKind.Speech && ':' !in it.text })
        }
        val timed = (1..2).joinToString("\n\n") { "Ana Ruiz (00:1$it): I count wolves.\n\nBen Holt (00:2$it): We count sheep." }
        assertEquals("I count wolves.", ArticleBlocks.of(PostSource("Counting", timed)).first().text)
    }
}
