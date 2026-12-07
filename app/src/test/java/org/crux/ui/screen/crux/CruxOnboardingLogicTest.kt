package org.crux.ui.screen.crux

import org.crux.data.datastore.model.AppSettings
import org.crux.rss.CuratedRssDirectory
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CruxOnboardingLogicTest {
    private val allSteps = OnboardingStep.entries.toList()
    private val withoutSignIn = listOf(OnboardingStep.Welcome, OnboardingStep.Platforms, OnboardingStep.Calm)

    @Test
    fun signInStepIsHiddenWhenOnlyFeedsArePicked() {
        assertEquals(withoutSignIn, visibleOnboardingSteps(listOf(CruxPlatform.Rss)))
        assertEquals(withoutSignIn, visibleOnboardingSteps(emptyList()))
        assertEquals(allSteps, visibleOnboardingSteps(listOf(CruxPlatform.Rss, CruxPlatform.Mastodon)))
    }

    @Test
    fun backFromAppearanceSkipsHiddenSignInStep() {
        assertEquals(OnboardingStep.Platforms, previousOnboardingStep(OnboardingStep.Calm, withoutSignIn))
        assertEquals(OnboardingStep.SignIn, previousOnboardingStep(OnboardingStep.Calm, allSteps))
        assertNull(previousOnboardingStep(OnboardingStep.Welcome, allSteps))
    }

    @Test
    fun nextFollowsVisibleSteps() {
        assertEquals(OnboardingStep.Calm, nextOnboardingStep(OnboardingStep.Platforms, withoutSignIn))
        assertEquals(OnboardingStep.SignIn, nextOnboardingStep(OnboardingStep.Platforms, allSteps))
        assertNull(nextOnboardingStep(OnboardingStep.Calm, allSteps))
        // A restored SignIn step that is no longer visible still moves forward and back sensibly.
        assertEquals(OnboardingStep.Calm, nextOnboardingStep(OnboardingStep.SignIn, withoutSignIn))
        assertEquals(OnboardingStep.Platforms, previousOnboardingStep(OnboardingStep.SignIn, withoutSignIn))
    }

    @Test
    fun stepPositionCountsOnlyVisibleSteps() {
        assertEquals(1, onboardingStepPosition(OnboardingStep.Welcome, withoutSignIn))
        assertEquals(3, onboardingStepPosition(OnboardingStep.Calm, withoutSignIn))
        assertEquals(4, onboardingStepPosition(OnboardingStep.Calm, allSteps))
    }

    @Test
    fun freshInstallStartsWithOnlyFeeds() {
        val stored = AppSettings.DEFAULT_CRUX_PLATFORMS.mapNotNull { CruxPlatform.fromName(it) }
        assertEquals(listOf(CruxPlatform.Rss), initialOnboardingPicks(stored, emptySet()))
        assertEquals(listOf(CruxPlatform.Rss), initialOnboardingPicks(emptyList(), emptySet()))
    }

    @Test
    fun existingChoicesOrSignInsAreKept() {
        val stored = AppSettings.DEFAULT_CRUX_PLATFORMS.mapNotNull { CruxPlatform.fromName(it) }
        assertEquals(stored, initialOnboardingPicks(stored, setOf(CruxPlatform.Instagram)))
        val custom = listOf(CruxPlatform.Rss, CruxPlatform.Reddit)
        assertEquals(custom, initialOnboardingPicks(custom, emptySet()))
    }

    @Test
    fun replayedTourKeepsStoredDefaultsForReturningUser() {
        val stored = AppSettings.DEFAULT_CRUX_PLATFORMS.mapNotNull { CruxPlatform.fromName(it) }
        assertEquals(stored, initialOnboardingPicks(stored, emptySet(), returningUser = true))
        assertEquals(listOf(CruxPlatform.Rss), initialOnboardingPicks(emptyList(), emptySet(), returningUser = true))
    }

    @Test
    fun returningUserIsDetectedFromSettingsOrFeeds() {
        val fresh = AppSettings(version = "")
        assertFalse(isReturningOnboardingUser(fresh, existingFeedCount = 0))
        assertTrue(isReturningOnboardingUser(fresh.copy(liveWebTabsMigrated = true), existingFeedCount = 0))
        assertTrue(isReturningOnboardingUser(fresh.copy(rssDefaultsSeeded = true), existingFeedCount = 0))
        assertTrue(isReturningOnboardingUser(fresh, existingFeedCount = 3))
    }

    @Test
    fun returningUserSetOverloadTreatsExactStarterSeedAsFresh() {
        val fresh = AppSettings(version = "")
        val seed = CuratedRssDirectory.starterFeeds.map { it.url }.toSet()
        assertFalse(isReturningOnboardingUser(fresh, emptySet<String>()))
        assertFalse(isReturningOnboardingUser(fresh, seed))
        assertTrue(isReturningOnboardingUser(fresh, seed + "https://example.com/feed"))
        assertTrue(isReturningOnboardingUser(fresh, seed.drop(1).toSet()))
        assertTrue(isReturningOnboardingUser(fresh, setOf("https://example.com/feed")))
        assertTrue(isReturningOnboardingUser(fresh.copy(liveWebTabsMigrated = true), seed))
        assertTrue(isReturningOnboardingUser(fresh.copy(rssDefaultsSeeded = true), emptySet<String>()))
    }

    @Test
    fun silentStarterSeedIsOnlyTheExactSetWithNoFlags() {
        val fresh = AppSettings(version = "")
        val seed = CuratedRssDirectory.starterFeeds.map { it.url }.toSet()
        assertTrue(isSilentStarterSeedOnly(fresh, seed))
        assertFalse(isSilentStarterSeedOnly(fresh, emptySet()))
        assertFalse(isSilentStarterSeedOnly(fresh, seed + "https://example.com/feed"))
        assertFalse(isSilentStarterSeedOnly(fresh.copy(rssDefaultsSeeded = true), seed))
        assertFalse(isSilentStarterSeedOnly(fresh.copy(liveWebTabsMigrated = true), seed))
    }

    @Test
    fun onlyUntickedSeededFeedsAreRemoved() {
        val seed = CuratedRssDirectory.starterFeeds.map { it.url }
        assertEquals(setOf(seed[0]), untickedSeededFeedUrls(seed.toSet(), seed.drop(1).toSet()))
        assertEquals(emptySet<String>(), untickedSeededFeedUrls(seed.toSet(), seed.toSet()))
        assertEquals(seed.toSet(), untickedSeededFeedUrls(seed.toSet(), emptySet()))
        // Feeds the user added themselves are never removed.
        assertEquals(emptySet<String>(), untickedSeededFeedUrls(setOf("https://example.com/feed"), emptySet()))
    }

    @Test
    fun everyKnownNonSavedSiteIsEvicted() {
        val sites = LiveWebSite.entries.toSet()
        val saved = setOf(sites.first())
        assertEquals(sites - saved, onboardingSitesToEvict(sites, saved))
        assertEquals(emptySet<LiveWebSite>(), onboardingSitesToEvict(saved, saved))
    }

    @Test
    fun skippingAReplayBeforePlatformsKeepsEveryTab() {
        val stored = AppSettings.DEFAULT_CRUX_PLATFORMS.mapNotNull { CruxPlatform.fromName(it) }
        val feedsOnly = listOf(CruxPlatform.Rss)
        // Returning user, or settings not loaded yet: Skip on Welcome keeps what they have.
        assertEquals(stored, onboardingPlatformsToSave(feedsOnly, stored, returningUser = true, platformsVisited = false))
        assertEquals(stored, onboardingPlatformsToSave(feedsOnly, stored, returningUser = null, platformsVisited = false))
        // A known new user gets the honest Feeds-only start.
        assertEquals(feedsOnly, onboardingPlatformsToSave(feedsOnly, stored, returningUser = false, platformsVisited = false))
        // Whoever reached Platforms saves exactly what they picked.
        assertEquals(feedsOnly, onboardingPlatformsToSave(feedsOnly, stored, returningUser = true, platformsVisited = true))
        assertEquals(feedsOnly, onboardingPlatformsToSave(feedsOnly, emptyList(), returningUser = null, platformsVisited = false))
    }

    @Test
    fun bannerSplitsSignedOutSitesFromSitesThatNeedSignIn() {
        val picks = listOf(CruxPlatform.Rss, CruxPlatform.X, CruxPlatform.Instagram, CruxPlatform.Reddit, CruxPlatform.Mastodon)
        val parts = signInBannerParts(picks, signedIn = setOf(CruxPlatform.X))
        assertEquals(listOf(CruxPlatform.Reddit, CruxPlatform.Mastodon), parts.browseSignedOut)
        assertEquals(listOf(CruxPlatform.Instagram), parts.needSignIn)
    }

    @Test
    fun xInstagramAndLinkedInNeedSignInWhileRedditAndMastodonDoNot() {
        assertFalse(CruxPlatform.X.worksSignedOut)
        assertFalse(CruxPlatform.Instagram.worksSignedOut)
        assertFalse(CruxPlatform.LinkedIn.worksSignedOut)
        assertTrue(CruxPlatform.Reddit.worksSignedOut)
        assertTrue(CruxPlatform.Mastodon.worksSignedOut)
    }

    @Test
    fun namesJoinWithFinalJoiner() {
        val and = { a: String, b: String -> "$a and $b" }
        assertEquals("", joinPlatformNames(emptyList(), and))
        assertEquals("Reddit", joinPlatformNames(listOf("Reddit"), and))
        assertEquals("Reddit and Mastodon", joinPlatformNames(listOf("Reddit", "Mastodon"), and))
        assertEquals("X, Instagram and LinkedIn", joinPlatformNames(listOf("X", "Instagram", "LinkedIn"), and))
    }

    @Test
    fun removeOffersChoiceOnlyWhenASessionWouldBeLost() {
        assertTrue(removeNeedsChoice(CruxPlatform.Instagram, signedIn = true))
        assertFalse(removeNeedsChoice(CruxPlatform.Instagram, signedIn = false))
        assertFalse(removeNeedsChoice(CruxPlatform.Rss, signedIn = true))
    }
}
