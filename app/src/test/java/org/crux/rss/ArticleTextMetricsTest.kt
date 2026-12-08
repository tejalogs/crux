package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleTextMetricsTest {
    @Test
    fun countsWordsInPlainText() {
        assertEquals(0, ArticleTextMetrics.countWords("   "))
        assertEquals(4, ArticleTextMetrics.countWords("one two\nthree\t four "))
    }

    @Test
    fun htmlCountIgnoresTagsScriptsStylesAndEntities() {
        val html =
            "<p>Hello <b>big</b> world</p><script>var a = 1; var b = 2;</script>" +
                "<style>p { color: red }</style><noscript>enable js please</noscript>&nbsp;<p>again</p>"
        assertEquals(4, ArticleTextMetrics.countWordsInHtml(html))
    }

    @Test
    fun htmlCountIsNullForBlankInput() {
        assertNull(ArticleTextMetrics.countWordsInHtml(null))
        assertNull(ArticleTextMetrics.countWordsInHtml("  \n"))
    }

    @Test
    fun readingMinutesRoundsUpAndNeverDropsBelowOne() {
        assertEquals(1, ArticleTextMetrics.readingMinutes(0))
        assertEquals(1, ArticleTextMetrics.readingMinutes(1))
        assertEquals(1, ArticleTextMetrics.readingMinutes(220))
        assertEquals(2, ArticleTextMetrics.readingMinutes(221))
        assertEquals(10, ArticleTextMetrics.readingMinutes(2_200))
    }

    @Test
    fun fullBodyThresholdIs600Words() {
        assertEquals(600, FULL_BODY_MIN_WORDS)
    }

    @Test
    fun commentsBoilerplateMatchesOnlyTheBarePlaceholder() {
        assertTrue(ArticleTextMetrics.isCommentsBoilerplate("Comments"))
        assertTrue(ArticleTextMetrics.isCommentsBoilerplate("  comments \n"))
        assertFalse(ArticleTextMetrics.isCommentsBoilerplate("Comments are closed"))
        assertFalse(ArticleTextMetrics.isCommentsBoilerplate(null))
        assertFalse(ArticleTextMetrics.isCommentsBoilerplate(""))
    }
}
