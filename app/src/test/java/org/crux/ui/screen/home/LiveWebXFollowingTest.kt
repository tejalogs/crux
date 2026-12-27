package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** X opens on Following: the script for the first page, and which site and settings get one. */
class LiveWebXFollowingTest {
    private val config = LiveWebConfig.defaultsFor(LiveWebSite.X)

    @Test
    fun itSavesXsOwnTwoChoicesAndOnlyWhenTheyDiffer() {
        val cases = LiveWebXPages.run("following.js")
        assertEquals(2, cases.size)
        cases.forEach { (name, problem) -> assertNull("$name: $problem", problem) }
    }

    @Test
    fun onlyXHasOneAndOnlyWhileItsSwitchIsOn() {
        assertNotNull("on by default", config.firstPageScript(LiveWebSite.X))
        assertNull(config.copy(tweaks = config.tweaks - SiteTweak.XOpenOnFollowing).firstPageScript(LiveWebSite.X))
        LiveWebSite.entries.filter { it != LiveWebSite.X }.forEach { site ->
            assertNull(site.name, LiveWebConfig.defaultsFor(site).firstPageScript(site))
        }
        val everything = config.copy(tweaks = SiteTweak.entries.toSet())
        assertNull("X's switch means nothing elsewhere", everything.firstPageScript(LiveWebSite.Reddit))
    }

    @Test
    fun aPublishedFixCanTurnItOff() {
        val fix = SiteRulesOverlay.Empty.copy(patches = mapOf(SiteTweak.XOpenOnFollowing to TweakPatch(disable = true)))
        assertNull(config.copy(rulesOverlay = fix).firstPageScript(LiveWebSite.X))
    }

    @Test
    fun itIsNotAmongTheScriptsOfEveryPage() {
        // On a later page it would undo a tap on "For you" that the person has just made.
        val every = config.documentStartScripts(LiveWebSite.X, catalog = null)
        assertFalse(every.any { "home.selectedTimeline" in it })
        assertTrue("home.selectedTimeline" in xOpenOnFollowingScript())
    }

    @Test
    fun aPageCannotTellWhoWroteIt() {
        assertFalse(Regex("crux|cx", RegexOption.IGNORE_CASE).containsMatchIn(xOpenOnFollowingScript()))
    }
}
