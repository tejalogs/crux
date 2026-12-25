package org.crux.ui.screen.settings

import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteHiding
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.SiteDay
import org.junit.Assert.assertEquals
import org.junit.Test

/** A rule that is on and yet does nothing says so, and only then. */
class CalmSiteNowTest {
    private val web = WebPrivacySettings.Default
    private val hides = SiteHiding.On(things = emptyList())

    private fun now(
        site: LiveWebSite,
        hiding: SiteHiding = hides,
        resting: Set<SiteTweak> = emptySet(),
        paused: Set<SiteTweak> = emptySet(),
    ) = mapOf(site to CalmSiteNow(hiding, resting, paused))

    @Test
    fun aRuleAtWorkSaysNothing() {
        CalmSiteRule.entries.forEach { rule ->
            assertEquals("$rule", emptyList<Any>(), rule.rests(web, SITES_IN_ORDER.associateWith { CalmSiteNow(hides) }))
            assertEquals("$rule, nothing known", emptyList<Any>(), rule.rests(web, emptyMap()))
        }
    }

    @Test
    fun aSiteThatShowsEverythingRestsEveryRuleThere() {
        val reddit = now(LiveWebSite.Reddit, SiteHiding.Off)
        assertEquals(listOf(LiveWebSite.Reddit to CalmRest.SiteShows), CalmSiteRule.Trends.rests(web, reddit))
        assertEquals("a rule that is off there has nothing to say", emptyList<Any>(), CalmSiteRule.Trends.rests(web.withCalmRule(CalmSiteRule.Trends, false), reddit))
        assertEquals("not a rule of this site", emptyList<Any>(), CalmSiteRule.Reels.rests(web, reddit))
        assertEquals("a video still waits for a tap", emptyList<Any>(), CalmSiteRule.TapToPlay.rests(web, reddit))
        assertEquals(listOf(LiveWebSite.X to CalmRest.SiteShows), CalmSiteRule.ForYou.rests(web, now(LiveWebSite.X, SiteHiding.AllShown(3))))
    }

    @Test
    fun oneSwitchShownForNowRestsOnlyItsRule() {
        val instagram = now(LiveWebSite.Instagram, resting = setOf(SiteTweak.InstagramReels))
        assertEquals(listOf(LiveWebSite.Instagram to CalmRest.ShownForNow), CalmSiteRule.Reels.rests(web, instagram))
        assertEquals(emptyList<Any>(), CalmSiteRule.Explore.rests(web, instagram))
    }

    @Test
    fun aPausedRuleSaysSoOnlyWhenNothingOfItIsLeft() {
        val linkedIn = now(LiveWebSite.LinkedIn, paused = setOf(SiteTweak.LinkedInNews))
        assertEquals(listOf(LiveWebSite.LinkedIn to CalmRest.RulePaused), CalmSiteRule.Trends.rests(web, linkedIn))
        val half = now(LiveWebSite.X, paused = setOf(SiteTweak.XDiscoverMore))
        assertEquals("the other switch still works", emptyList<Any>(), CalmSiteRule.Suggested.rests(web, half))
    }

    @Test
    fun todayListsOnlySitesThatWereOpenInTheAppsOrder() {
        val today =
            mapOf(
                LiveWebSite.Reddit to SiteDay(seconds = 5),
                LiveWebSite.Mastodon to SiteDay(opens = 1),
                LiveWebSite.X to SiteDay(seconds = 90),
            )
        assertEquals(listOf(LiveWebSite.X to 90, LiveWebSite.Reddit to 5), timeToday(today))
        assertEquals(emptyList<Any>(), timeToday(emptyMap()))
    }
}
