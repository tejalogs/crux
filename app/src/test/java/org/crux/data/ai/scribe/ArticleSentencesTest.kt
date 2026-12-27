package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSentencesTest {
    @Test
    fun abbreviationsAndInitialsDoNotEndASentence() {
        val text = "Dr. Hale met J. R. Moss at 9 a.m. on Jan. 5. The U.S. office, e.g. the lab, paid $2.5 million. “Was it worth it?” Moss asked."
        assertEquals(
            listOf(
                "Dr. Hale met J. R. Moss at 9 a.m. on Jan. 5.",
                "The U.S. office, e.g. the lab, paid $2.5 million.",
                "“Was it worth it?”",
                "Moss asked.",
            ),
            splitSentences(text),
        )
    }

    @Test
    fun anAbbreviationCanEndASentenceWhenTheNextWordStartsOne() {
        assertEquals(listOf("She moved to the U.S. in May.", "He works at Hale Inc.", "The firm is small."), splitSentences("She moved to the U.S. in May. He works at Hale Inc. The firm is small."))
    }

    @Test
    fun aCourtCaseIsOneName() {
        assertEquals(1, splitSentences("The brief in Hale Health v. Moss argues that the law is too broad.").size)
    }

    @Test
    fun aFootnoteNumberBelongsToNoSentence() {
        assertEquals(listOf("Moss grows slowly.", "Ferns do not."), splitSentences("Moss grows slowly.[12] Ferns do not."))
    }

    @Test
    fun otherLanguagesAreSplitByTheirOwnMarks() {
        assertEquals(3, splitSentences(PostTestArticles.HINDI, isEnglish = false).size)
        assertEquals(3, splitSentences(PostTestArticles.JAPANESE, isEnglish = false).size)
        val german = splitSentences(PostTestArticles.GERMAN, isEnglish = false)
        assertEquals(3, german.size)
        assertTrue(german.first().startsWith("Am 3. Oktober wurde"))
    }

    @Test
    fun htmlKeepsParagraphsListsAndQuotesApart() {
        val blocks =
            ArticleBlocks.fromHtml(
                "<div>Loose text.<br><br>More text.<h2>Heading</h2><ul><li>One item.</li></ul>" +
                    "<blockquote><p>A quoted line.</p></blockquote><script>bad()</script><pre>code</pre></div>",
            )
        assertEquals(
            listOf(
                BlockKind.Paragraph to "Loose text.",
                BlockKind.Paragraph to "More text.",
                BlockKind.Heading to "Heading",
                BlockKind.ListItem to "One item.",
                BlockKind.Quote to "A quoted line.",
            ),
            blocks.map { it.kind to it.text },
        )
    }

    @Test
    fun raisedNumbersNeverChangeAFigure() {
        val blocks = ArticleBlocks.fromHtml("<p>Found it.<sup>2</sup> On the 5<sup>th</sup> try, 10<sup>6</sup> cells grew.</p>")
        assertTrue(blocks.single().text.startsWith("Found it. On the 5th try, 10"))
        assertFalse("106" in blocks.single().text)
    }

    @Test
    fun struckOutWordsAreGoneAndQuotedOnesKeepTheirMarks() {
        val html = "<p>The law protects <del>every wolf</del> only the wolves <s>here</s> in what Holt calls <q>the quiet park</q>.</p>"
        assertEquals("The law protects only the wolves in what Holt calls “the quiet park”.", ArticleBlocks.fromHtml(html).single().text)
    }

    @Test
    fun creditsSignUpLinesAndChapterListsAreNotTheArticle() {
        val text =
            listOf(
                "By Jonas Feld",
                "00:57 How the dam was built",
                "Alder salmon are back in the upper river, and the county wants to know why they came.",
                "Subscribe to our newsletter for more stories.",
                "Photo by Ana Ruiz.",
                "Read on River Notes",
                "The post Alder salmon appeared first on River Notes.",
            ).joinToString("\n\n")
        val kept = Article.of(PostSource("Alder", text)).sentences.map { it.text }
        assertEquals(listOf("Alder salmon are back in the upper river, and the county wants to know why they came."), kept)
    }

    @Test
    fun aTeaserInHtmlDoesNotHideTheFullText() {
        val source = PostTestArticles.river.copy(html = "<p>Salmon left the River Alder.</p>")
        assertTrue(Article.of(source).words > 300)
    }

    @Test
    fun languageIsToldByItsCommonWords() {
        assertTrue(isEnglish(PostTestArticles.river.text))
        assertFalse(isEnglish(PostTestArticles.GERMAN))
        assertFalse(isEnglish(PostTestArticles.HINDI))
        assertFalse(isEnglish(PostTestArticles.JAPANESE))
    }
}
