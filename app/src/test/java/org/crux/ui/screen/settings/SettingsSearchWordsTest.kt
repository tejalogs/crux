package org.crux.ui.screen.settings

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.crux.ui.route.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What people would type into Settings' search, with the app's real words. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SettingsSearchWordsTest {
    private val index = buildSettingsSearchIndex(text = ApplicationProvider.getApplicationContext<Context>()::getString, sdkInt = 35, isDebug = false)

    private fun found(query: String) = filterSettingsSearch(index, query).map { it.id }

    private fun assertFinds(
        query: String,
        vararg ids: String,
    ) {
        val found = found(query)
        ids.forEach { assertTrue("\"$query\" finds $it, not only $found", it in found) }
    }

    @Test
    fun aSiteFindsItsCardFirst() {
        assertEquals("site_instagram", found("Instagram").first())
        assertEquals("site_reddit", found("reddit").first())
        assertFinds("twitter", "site_x", "site_x_xtrends")
    }

    @Test
    fun adsFindThePageTheSwitchesAndTheFeeds() {
        assertEquals("site_tweaks", found("ads").first())
        assertFinds("ads", "site_x_xpromoted", "site_instagram_instagramfeedaddata", "hide_sponsored")
        assertFinds("sponsored", "hide_sponsored", "site_instagram_instagramads")
        assertFinds("instagram ads", "site_instagram_instagramads")
    }

    @Test
    fun shortVideoIsFoundByEveryName() {
        listOf("reels", "shorts", "short video").forEach { assertFinds(it, "site_instagram_instagramreels") }
        assertFinds("autoplay", "site_x_taptoplay", "site_reddit_taptoplay")
        assertFinds("for you", "site_x_xhideforyou")
    }

    @Test
    fun timeLeadsToCalm() {
        listOf("time limit", "screen time", "bedtime").forEach { query ->
            val routes = filterSettingsSearch(index, query).map { it.route }
            assertTrue("$query: $routes", Route.Settings.Calm in routes)
        }
    }

    @Test
    fun theBrowserAndTheRulesAreFound() {
        assertFinds("browser", "in_app_browser", "open_links_in")
        assertFinds("easylist", "site_fixes")
        assertFinds("reset", "reset_web_tweaks")
        assertFinds("grayscale", "grayscale", "calm_grayscale")
    }

    @Test
    fun noTwoResultsShareAnId() = assertEquals(index.size, index.map { it.id }.toSet().size)
}
