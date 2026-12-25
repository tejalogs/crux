package org.crux.ui.screen.home.calm

import org.crux.data.model.appearance.GlobalAppearance
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.WebPrivacySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private const val WHY =
    "docs/CALM_RULES.md says why. A default is what most people will live with: to change it on purpose, " +
        "change the table, its reason and this test in the same commit."

/**
 * Guards what Crux does for people who never open its settings. It fails when a calm default gets
 * weaker, and when the table in docs/CALM_RULES.md no longer says what the code does.
 */
class CalmDefaultsTest {
    private val calm = CalmSettings()

    /** Rule in the document, and the switches it stands for. */
    private val switches: Map<String, List<SiteTweak>> =
        mapOf(
            "Reels" to listOf(SiteTweak.InstagramReels),
            "Endless video viewer on X" to listOf(SiteTweak.XVideoViewer),
            "Explore" to listOf(SiteTweak.InstagramExplore),
            "Suggested posts and people" to
                listOf(
                    SiteTweak.InstagramSuggested,
                    SiteTweak.XHideForYou,
                    SiteTweak.XWhoToFollow,
                    SiteTweak.XDiscoverMore,
                    SiteTweak.RedditRecommended,
                    SiteTweak.LinkedInSuggested,
                ),
            "Trends and news" to
                listOf(SiteTweak.XTrends, SiteTweak.RedditTrending, SiteTweak.MastodonTrending, SiteTweak.LinkedInNews),
            "Open on Following" to listOf(SiteTweak.InstagramOpenOnFollowing, SiteTweak.XOpenOnFollowing),
            "Games and job promos on LinkedIn" to listOf(SiteTweak.LinkedInJobsAndGames),
            "Stories tray" to listOf(SiteTweak.InstagramStories),
            "Hide video posts" to listOf(SiteTweak.InstagramHideVideos, SiteTweak.XHideVideos),
        )

    private val optional = setOf("Stories tray", "Hide video posts")

    @Test
    fun thePausesAndStopsAreNotLoosened() {
        assertTrue("The pause before a feed got shorter. $WHY", calm.pauseSeconds >= 6)
        assertTrue("The check while scrolling comes later or never. $WHY", calm.checkInMinutes in 1..15)
        assertTrue("A feed ends later or never. $WHY", calm.feedEndPosts in 1..30)
    }

    @Test
    fun whatDependsOnSomeonesOwnDayIsTheirs() {
        assertEquals("A daily limit is the person's own number. $WHY", 0, calm.dailyMinutes)
        assertEquals("Quiet nights are the person's own hours. $WHY", false, calm.nightPause)
    }

    @Test
    fun videosWaitForATapOnEverySite() {
        LiveWebSite.entries.forEach { site ->
            val settings = SiteWebSettings.defaultsFor(site)
            assertTrue("Videos on $site start by themselves. $WHY", settings.blockAutoplay)
            assertTrue("Hiding is off on $site, and every rule with it. $WHY", settings.hiding)
        }
    }

    @Test
    fun feedsWithoutAnEndStayHidden() {
        val calmSwitches = switches.filterKeys { it !in optional }.values.flatten()
        calmSwitches.forEach { tweak ->
            assertTrue("$tweak is off for people who never chose. $WHY", SiteWebSettings.defaultsFor(tweak.site).isOn(tweak))
        }
    }

    @Test
    fun theTableSaysWhatTheCodeDoes() {
        val expected =
            mapOf(
                "Pause before a feed" to Row("${calm.pauseSeconds} seconds", choices(CalmSettings.PAUSE_CHOICES, "seconds")),
                "Check while scrolling" to Row("${calm.checkInMinutes} minutes", choices(CalmSettings.CHECK_IN_CHOICES, "minutes")),
                "End of the feed" to Row("${calm.feedEndPosts} posts", choices(CalmSettings.FEED_END_CHOICES, "posts")),
                "Daily limit" to
                    Row(
                        onOff(calm.dailyMinutes > 0),
                        choices(CalmSettings.DAILY_CHOICES, "minutes") + " (${CalmSettings.DAILY_SUGGESTION} is suggested)",
                    ),
                "Quiet nights" to
                    Row(onOff(calm.nightPause) + " (${clock(calm.nightStartMinute)} to ${clock(calm.nightEndMinute)} is filled in)"),
                "Videos wait for a tap" to
                    Row(onOff(LiveWebSite.entries.all { SiteWebSettings.defaultsFor(it).blockAutoplay }) + ", all five sites"),
                "Hide counts" to Row(onOff(WebPrivacySettings(sites = emptyMap()).hideEngagementCounts)),
                "Grayscale, paper tint" to Row(onOff(GlobalAppearance().grayscale || GlobalAppearance().paperTint)),
            ) + switches.mapValues { (_, tweaks) -> Row(sameDefault(tweaks)) }

        val table = rowsOfTheDocument()
        assertEquals("The rules in the table and the rules in the code differ. $WHY", expected.keys.sorted(), table.keys.sorted())
        expected.forEach { (rule, row) ->
            val written = table.getValue(rule)
            assertEquals("\"$rule\" has another default now. $WHY", row.default, written.default)
            row.choices?.let { assertEquals("\"$rule\" has other choices now. $WHY", it, written.choices) }
        }
    }

    @Test
    fun theNumbersNobodyMeasuredAreWrittenDownToo() {
        val own = document().substringAfter("## What we chose without evidence").substringBefore("\n## ")
        listOf(
            "$AWAY_MINUTES minutes away before the pause",
            "$BREAK_MINUTES minutes as the break",
            "$EXTRA_MINUTES more minutes after a daily limit",
            "Two minutes without another question".also { assertEquals("two", 2, QUIET_MINUTES) },
            "${calm.feedEndPosts} posts before a feed ends",
        ).forEach { assertTrue("\"$it\" is not among our own choices. $WHY", own.contains(it)) }
    }

    @Test
    fun everySourceInTheTableIsListed() {
        val (rules, sources) = document().split("\n## Sources\n").also { assertEquals(2, it.size) }
        val listed = Regex("""^(\d+)\. .*https?://""", RegexOption.MULTILINE).findAll(sources).map { it.groupValues[1].toInt() }.toList()
        val named = Regex("""\[(\d+)]""").findAll(rules).map { it.groupValues[1].toInt() }.toSet()
        assertEquals("numbered without a gap, each with a link", (1..listed.size).toList(), listed)
        assertEquals("every source is used, and none is missing", listed.toSet(), named)
    }

    private data class Row(
        val default: String,
        val choices: String? = null,
    )

    private fun document(): String = File("../docs/CALM_RULES.md").readText().replace("\r\n", "\n")

    /** The columns are: rule, what it does, default, choices, where it comes from, how sure. */
    private fun rowsOfTheDocument(): Map<String, Row> =
        document()
            .substringAfter("## The rules")
            .substringBefore("\n## ")
            .lines()
            .filter { it.startsWith("| ") && !it.startsWith("| Rule |") && !it.startsWith("| ---") }
            .map { line -> line.trim('|', ' ').split(" | ").also { assertEquals(line, 6, it.size) } }
            .associate { cells -> cells[0] to Row(default = cells[2], choices = cells[3]) }

    private fun onOff(isOn: Boolean): String = if (isOn) "On" else "Off"

    private fun sameDefault(tweaks: List<SiteTweak>): String {
        val defaults = tweaks.map { SiteWebSettings.defaultsFor(it.site).isOn(it) }.distinct()
        return if (defaults.size == 1) onOff(defaults.single()) else "different defaults for $tweaks"
    }

    private fun choices(
        values: List<Int>,
        unit: String,
    ): String = values.joinToString(", ") { if (it == 0) "Off" else "$it" } + " $unit"

    private fun clock(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)
}
