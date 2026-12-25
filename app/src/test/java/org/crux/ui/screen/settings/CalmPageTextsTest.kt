package org.crux.ui.screen.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.crux.R
import org.crux.ui.screen.home.calm.CalmSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The page may not say more than docs/CALM_RULES.md does, nor use words Crux has ruled out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class CalmPageTextsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val document by lazy { File("../docs/CALM_RULES.md").readText().replace("\r\n", "\n") }

    /** What the document calls each reason in "Why, in a line or two". */
    private val nameInTheDocument =
        mapOf(
            CalmWhy.ShortVideo to "Reels and endless video",
            CalmWhy.TapToPlay to "Videos wait for a tap",
            CalmWhy.Following to "Open on Following",
            CalmWhy.SideContent to "Explore, suggestions, trends",
            CalmWhy.FeedEnd to "End of the feed",
            CalmWhy.Pause to "Pause before a feed",
            CalmWhy.Check to "Check while scrolling",
            CalmWhy.Limit to "Daily limit",
            CalmWhy.Nights to "Quiet nights",
            CalmWhy.Counts to "Hide counts",
            CalmWhy.Grayscale to "Grayscale",
            CalmWhy.PaperTint to "Paper tint",
        )

    /** The row of the document's table each rule stands in. */
    private val rowInTheTable: Map<String, CalmWhy> =
        mapOf(
            "Reels" to CalmSiteRule.Reels.why,
            "Endless video viewer on X" to CalmSiteRule.VideoViewer.why,
            "Videos wait for a tap" to CalmSiteRule.TapToPlay.why,
            "Hide video posts" to CalmSiteRule.HideVideos.why,
            "Open on Following" to CalmSiteRule.Following.why,
            "Suggested posts and people" to CalmSiteRule.Suggested.why,
            "Explore" to CalmSiteRule.Explore.why,
            "Trends and news" to CalmSiteRule.Trends.why,
            "Games and job promos on LinkedIn" to CalmSiteRule.Games.why,
            "Stories tray" to CalmSiteRule.Stories.why,
            "End of the feed" to CalmChoiceRule.FeedEnd.why,
            "Pause before a feed" to CalmChoiceRule.Pause.why,
            "Check while scrolling" to CalmChoiceRule.Check.why,
            "Daily limit" to CalmChoiceRule.Limit.why,
            "Quiet nights" to CalmWhy.Nights,
            "Hide counts" to CalmLookRule.Counts.why,
            "Grayscale, paper tint" to CalmLookRule.Grayscale.why,
        )

    @Test
    fun everyReasonIsTheDocumentsWordForWord() {
        val written =
            Regex("""^- \*\*(.+?)\.\*\* (.+)$""", RegexOption.MULTILINE)
                .findAll(document.substringAfter("## Why, in a line or two").substringBefore("\n## "))
                .associate { it.groupValues[1] to it.groupValues[2].trim() }
        assertEquals("a reason is missing on one side", nameInTheDocument.values.toSet(), written.keys)
        nameInTheDocument.forEach { (why, name) -> assertEquals(name, written[name], context.getString(why.textRes)) }
    }

    @Test
    fun howSureThePageIsMatchesTheTable() {
        val rows =
            document
                .substringAfter("## The rules")
                .substringBefore("\n## ")
                .lines()
                .filter { it.startsWith("| ") && !it.startsWith("| Rule |") && !it.startsWith("| ---") }
                .map { it.trim('|', ' ').split(" | ") }
                .associate { it.first() to it.last() }
        assertEquals("every rule of the table is on the page", rows.keys, rowInTheTable.keys)
        rowInTheTable.forEach { (rule, why) ->
            assertTrue("\"$rule\" is \"${rows[rule]}\" there and ${why.howSure} here", rows.getValue(rule).startsWith(why.howSure.name))
        }
    }

    @Test
    fun onlyOurOwnChoicesNameNoSource() {
        CalmWhy.entries.forEach { why ->
            val saysOwnChoice = context.getString(why.textRes).startsWith("Our own choice")
            assertEquals("$why", why.howSure == HowSure.None, saysOwnChoice)
        }
    }

    @Test
    fun theGuessedNumberInTheReasonIsTheDefault() {
        assertTrue(context.getString(R.string.calm_why_feed_end).contains("${CalmSettings().feedEndPosts} is our guess"))
    }

    @Test
    fun theWordsStayCalm() {
        val file = File("src/main/res/values/strings_ux_settings.xml").readText()
        val texts = Regex("""<(?:string|item)[^>]*>(.*?)</(?:string|item)>""", RegexOption.DOT_MATCHES_ALL).findAll(file).map { it.groupValues[1] }.toList()
        assertTrue("found the texts", texts.size > 60)
        texts.forEach { text ->
            assertFalse("no exclamation marks: $text", text.contains("!"))
            listOf("addict", "brain rot", "doomscroll", "wasted", "block", "streak", "—").forEach { word ->
                assertFalse("\"$word\" in: $text", text.contains(word, ignoreCase = true))
            }
        }
    }
}
