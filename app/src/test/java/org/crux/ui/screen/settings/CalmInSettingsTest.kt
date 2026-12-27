package org.crux.ui.screen.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.route.Route
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.CalmSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the rest of Settings says about the Calm page, and what its search finds there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class CalmInSettingsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val entries by lazy { calmSearchEntries(context::getString) }

    private fun line(
        calm: CalmSettings,
        web: WebPrivacySettings = WebPrivacySettings.Default,
        grayscale: Boolean = false,
    ) = calmHomeLineOf(CalmPageState.of(web, calm, grayscale, paperTint = false))

    private val everythingOff = CalmPageState.of(WebPrivacySettings.Default, CalmSettings(), false, false).allOff().applyTo(WebPrivacySettings.Default)

    @Test
    fun theLineNamesTheFirstTwoFacts() {
        assertEquals(
            CalmHomeLine.Facts(listOf(CalmFact(R.plurals.calm_home_pause, 6), CalmFact(R.plurals.calm_home_check, 15))),
            line(CalmSettings()),
        )
        assertEquals(
            CalmHomeLine.Facts(listOf(CalmFact(R.plurals.calm_home_feed_end, 30), CalmFact(R.plurals.calm_home_limit, 60))),
            line(CalmSettings(pauseSeconds = 0, checkInMinutes = 0, dailyMinutes = 60, nightPause = true)),
        )
        assertEquals(CalmHomeLine.Facts(listOf(CalmFact(null))), line(CalmSettings().off().copy(nightPause = true)))
    }

    @Test
    fun withoutPausesTheLineSaysSoAndOnlyAllOffIsAllOff() {
        assertEquals(CalmHomeLine.NoStops, line(CalmSettings().off()))
        assertEquals(CalmHomeLine.AllOff, line(CalmSettings().off(), everythingOff))
        assertEquals(CalmHomeLine.NoStops, line(CalmSettings().off(), everythingOff, grayscale = true))
    }

    private fun found(query: String): List<String> = filterSettingsSearch(entries, query).map { it.id }

    @Test
    fun peopleFindARuleByTheWordTheyWouldType() {
        val expected =
            mapOf(
                "reels" to CalmSiteRule.Reels.id,
                "shorts" to CalmSiteRule.Reels.id,
                "short video" to CalmSiteRule.VideoViewer.id,
                "autoplay" to CalmSiteRule.TapToPlay.id,
                "for you" to CalmSiteRule.ForYou.id,
                "suggested" to CalmSiteRule.Suggested.id,
                "trending" to CalmSiteRule.Trends.id,
                "infinite scroll" to CalmChoiceRule.FeedEnd.id,
                "time limit" to CalmChoiceRule.Limit.id,
                "screen time" to CALM_TODAY_ID,
                "bedtime" to CALM_NIGHTS_ID,
                "break" to CalmChoiceRule.Check.id,
                "likes" to CalmLookRule.Counts.id,
                "black and white" to CalmLookRule.Grayscale.id,
                "calm reddit" to CalmSiteRule.Suggested.id,
            )
        expected.forEach { (query, id) -> assertTrue("\"$query\" finds ${found(query)}", id in found(query)) }
        assertEquals("a title goes first", CalmSiteRule.Reels.id, found("hide reels").first())
        assertEquals(CalmSiteRule.ForYou.id, found("for you").first())
    }

    @Test
    fun everyRuleHasOneEntryThatOpensThisPage() {
        val rules = CalmSiteRule.entries.map { it.id } + CalmChoiceRule.entries.map { it.id } + CalmLookRule.entries.map { it.id }
        assertTrue(entries.map { it.id }.containsAll(rules + CALM_NIGHTS_ID))
        assertEquals("unique ids", entries.map { it.id }.distinct(), entries.map { it.id })
        assertTrue(entries.all { it.route == Route.Settings.Calm && it.title.isNotBlank() })
        assertEquals("the page itself comes without a path", listOf("calm"), entries.filter { it.path.isEmpty() }.map { it.id })
        assertEquals(entries.size - 1, CALM_ROW_IDS.size)
    }

    @Test
    fun noIdIsTakenByAnotherPage() {
        // Appearance has a row for these two as well, under its own names.
        assertTrue(entries.none { it.id == "grayscale" || it.id == "paper_tint" })
        val others = buildSettingsSearchIndex(text = { "t$it" }, sdkInt = 99, isDebug = true, isBigScreen = true).filter { it.route != Route.Settings.Calm }
        assertEquals(emptySet<String>(), others.map { it.id }.toSet() intersect entries.map { it.id }.toSet())
    }
}
