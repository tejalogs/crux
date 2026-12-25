package org.crux.ui.screen.crux

import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.CALM_INTRO_VERSION
import org.crux.ui.screen.home.calm.CalmSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatChangedTest {
    private val web = WebPrivacySettings.Default
    private val everySite = LiveWebSite.entries.toSet()

    private fun facts(
        sites: Set<LiveWebSite> = everySite,
        web: WebPrivacySettings = this.web,
        calm: CalmSettings = CalmSettings(),
        linksPossible: Boolean = true,
    ) = changedFacts(sites, web, calm, linksPossible)

    @Test
    fun shownOnceToPeopleWhoUsedCruxBefore() {
        assertTrue(shouldShowWhatChanged(introSeen = 0, setupDone = true))
        assertFalse("new here, setup said it", shouldShowWhatChanged(introSeen = 0, setupDone = false))
        assertFalse("seen", shouldShowWhatChanged(introSeen = CALM_INTRO_VERSION, setupDone = true))
        assertFalse("seen a later one", shouldShowWhatChanged(introSeen = CALM_INTRO_VERSION + 1, setupDone = true))
    }

    @Test
    fun neverOverASiteAnotherSheetOrTheLock() {
        assertFalse(shouldShowWhatChanged(introSeen = 0, setupDone = true, onSite = true))
        assertFalse(shouldShowWhatChanged(introSeen = 0, setupDone = true, inFront = false))
        assertFalse(shouldShowWhatChanged(introSeen = 0, setupDone = true, hasNews = false))
    }

    @Test
    fun theDefaultsGiveEveryFact() {
        val all = facts()
        assertEquals(listOf(LiveWebSite.Instagram, LiveWebSite.X), all.oneVideo)
        assertEquals(listOf(LiveWebSite.Instagram, LiveWebSite.X), all.openOnFollowing)
        assertTrue(all.hidesSuggestions)
        assertEquals(listOf(6, 15, 30), listOf(all.pauseSeconds, all.checkInMinutes, all.feedEndPosts))
        assertTrue(all.hasShield && all.links)
    }

    @Test
    fun whatIsTurnedOffIsNotClaimed() {
        val without =
            web
                .updateSite(LiveWebSite.X) { it.withHiding(false) }
                .updateSite(LiveWebSite.Instagram) { it.withTweak(SiteTweak.InstagramReels, false) }
                .updateSite(LiveWebSite.LinkedIn) { it.withTweak(SiteTweak.LinkedInSuggested, false) }
        val some = facts(web = without, calm = CalmSettings(pauseSeconds = 0))
        assertEquals(emptyList<LiveWebSite>(), some.oneVideo)
        assertEquals(listOf(LiveWebSite.Instagram), some.openOnFollowing)
        assertFalse(some.hidesSuggestions)
        assertEquals(0, some.pauseSeconds)
    }

    @Test
    fun peopleWithoutSitesOnlyHearAboutLinks() {
        val feedsOnly = facts(sites = emptySet())
        assertEquals(ChangedFacts(emptyList(), emptyList(), false, 0, 0, 0, hasShield = false, links = true), feedsOnly)
        assertFalse(feedsOnly.isEmpty)
        assertTrue(facts(sites = emptySet(), linksPossible = false).isEmpty)
    }
}
