package org.crux.ui.screen.crux

import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.CalmSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingCalmRulesTest {
    private val everySite = LiveWebSite.entries.toSet()
    private val fresh = StartSettings(WebPrivacySettings.Default, CalmSettings())

    private fun rules(
        sites: Set<LiveWebSite>,
        web: WebPrivacySettings = fresh.web,
        linksPossible: Boolean = true,
    ) = startRules(sites, web, linksPossible)

    @Test
    fun everyRuleSetupShowsIsOnFromTheStart() {
        rules(everySite).also { assertEquals(StartRule.entries.toList(), it) }.forEach { assertTrue(it.name, fresh.isOn(it, everySite)) }
    }

    @Test
    fun onlyRulesThatDoSomethingWithThePickedSitesAreShown() {
        assertEquals(listOf(StartRule.Links), rules(emptySet()))
        assertEquals(emptyList<StartRule>(), rules(emptySet(), linksPossible = false))
        val forAnySite = listOf(StartRule.Pause, StartRule.CheckIn, StartRule.FeedEnd, StartRule.Links)
        assertEquals(forAnySite, rules(setOf(LiveWebSite.Reddit)))
        assertEquals(listOf(StartRule.Following) + forAnySite, rules(setOf(LiveWebSite.X)))
        assertEquals(listOf(StartRule.Reels, StartRule.Following) + forAnySite, rules(setOf(LiveWebSite.Instagram)))
    }

    @Test
    fun aSiteThatShowsEverythingHasNoRuleToSwitch() {
        val shown = fresh.web.updateSite(LiveWebSite.Instagram) { it.withHiding(false) }
        assertFalse(StartRule.Reels in rules(setOf(LiveWebSite.Instagram), shown))
        assertTrue(StartRule.Following in rules(setOf(LiveWebSite.Instagram, LiveWebSite.X), shown))
    }

    @Test
    fun everySwitchTurnsItsOwnRuleOffAndOnAgain() {
        StartRule.entries.forEach { rule ->
            val off = fresh.with(rule, on = false, sites = everySite)
            assertFalse(rule.name, off.isOn(rule, everySite))
            StartRule.entries.filter { it != rule }.forEach { assertTrue("$rule changed $it", off.isOn(it, everySite)) }
            assertEquals(rule.name, fresh, off.with(rule, on = true, sites = everySite, before = fresh.calm))
        }
    }

    @Test
    fun aRuleChangesOnlyTheSitesItsRowSpeaksOf() {
        val off = fresh.with(StartRule.Following, on = false, sites = setOf(LiveWebSite.X))
        assertFalse(off.web.isOn(SiteTweak.XOpenOnFollowing))
        assertTrue(off.web.isOn(SiteTweak.InstagramOpenOnFollowing))
    }

    @Test
    fun aRuleThatIsOnlyPartlyOnIsShownOffAndTurnsOnEverywhere() {
        val partly = fresh.with(StartRule.Following, on = false, sites = setOf(LiveWebSite.X))
        assertFalse(partly.isOn(StartRule.Following, everySite))
        assertEquals(fresh, partly.with(StartRule.Following, on = true, sites = everySite))
    }

    @Test
    fun offAndOnAgainBringsBackThePersonsOwnNumber() {
        val own = StartSettings(fresh.web, CalmSettings(pauseSeconds = 10, checkInMinutes = 30, feedEndPosts = 60))
        listOf(StartRule.Pause, StartRule.CheckIn, StartRule.FeedEnd).forEach { rule ->
            assertEquals(own, own.with(rule, false, everySite).with(rule, true, everySite, before = own.calm))
        }
    }

    @Test
    fun aRuleThatWasOffTurnsOnWithTheRecommendedNumber() {
        val off = StartSettings(fresh.web, CalmSettings().off())
        val on = StartRule.entries.fold(off) { all, rule -> all.with(rule, true, everySite, before = off.calm) }
        assertEquals(CalmSettings(), on.calm)
        assertEquals(6, off.calm.numberWhenOn(StartRule.Pause))
    }

    @Test
    fun linksKeepTheReaderChoice() {
        val reader = StartSettings(fresh.web.copy(openLinksInReader = true), fresh.calm)
        assertTrue(reader.with(StartRule.Links, false, everySite).web.openLinksInReader)
    }
}
