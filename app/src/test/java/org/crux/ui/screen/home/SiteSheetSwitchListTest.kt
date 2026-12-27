package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteSheetSwitchListTest {
    private fun switches(
        site: LiveWebSite,
        settings: SiteWebSettings = SiteWebSettings.defaultsFor(site),
        hiding: SiteHiding = SiteHiding.On(emptyList()),
        resting: Set<SiteTweak> = emptySet(),
        paused: Set<SiteTweak> = emptySet(),
    ) = sheetSwitches(site, settings, hiding, resting, paused)

    private fun List<SheetSwitchGroup>.flat() = flatMap { it.switches }

    @Test
    fun everySwitchOfASiteIsThereOnceInItsOwnGroup() {
        for (site in LiveWebSite.entries) {
            val all = switches(site).all
            assertEquals(site.name, SiteTweak.forSite(site).toSet(), all.flat().mapNotNull { it.tweak }.toSet())
            assertEquals(site.name, SiteTweak.forSite(site).size + 1, all.flat().size)
            assertEquals(site.name, all.flat().size, all.flat().map { it.key }.toSet().size)
            for (group in all) assertTrue(group.switches.all { it.group == group.group })
            assertEquals(all.map { it.group.ordinal }.sorted(), all.map { it.group.ordinal })
        }
    }

    @Test
    fun videosWaitForATapSitsWithReelsAndVideo() {
        val group = switches(LiveWebSite.Instagram).all.single { it.group == TweakGroup.ShortVideo }
        assertEquals(1, group.switches.count { it.tweak == null })
        assertTrue(group.switches.single { it.tweak == null }.isOn)
    }

    @Test
    fun longListsShowAFewFirstAndTheRestOneTapAway() {
        for (site in listOf(LiveWebSite.Instagram, LiveWebSite.X, LiveWebSite.LinkedIn)) {
            val list = switches(site)
            assertTrue(site.name, list.hasMore)
            assertEquals(site.name, 5, list.few.flat().size)
            assertTrue(site.name, list.all.flat().containsAll(list.few.flat()))
        }
        for (site in listOf(LiveWebSite.Reddit, LiveWebSite.Mastodon)) assertFalse(site.name, switches(site).hasMore)
    }

    @Test
    fun aPausedOrRestingSwitchIsAmongTheFewSoItCanBeSeen() {
        val paused = switches(LiveWebSite.X, paused = setOf(SiteTweak.XTrends))
        assertTrue(paused.few.flat().single { it.tweak == SiteTweak.XTrends }.isPaused)
        val resting = switches(LiveWebSite.Instagram, resting = setOf(SiteTweak.InstagramExplore))
        assertTrue(resting.few.flat().single { it.tweak == SiteTweak.InstagramExplore }.isResting)
    }

    @Test
    fun aSwitchThatIsOffIsNeitherPausedNorResting() {
        val off = SiteWebSettings.defaultsFor(LiveWebSite.X).withTweak(SiteTweak.XTrends, false)
        val trends =
            switches(LiveWebSite.X, off, paused = setOf(SiteTweak.XTrends), resting = setOf(SiteTweak.XTrends))
                .all
                .flat()
                .single { it.tweak == SiteTweak.XTrends }
        assertFalse(trends.isPaused || trends.isResting || trends.isOn)
    }

    @Test
    fun theCountCoversEverySwitchOnTheList() {
        val instagram = switches(LiveWebSite.Instagram)
        assertEquals(12, instagram.count)
        assertEquals(10, instagram.onCount)
        val fewer = SiteWebSettings.defaultsFor(LiveWebSite.Instagram).withBlockAutoplay(false).withTweak(SiteTweak.InstagramAi, false)
        assertEquals(8, switches(LiveWebSite.Instagram, fewer).onCount)
    }

    @Test
    fun aSiteThatShowsAsItIsOffersOnlyWhatStillCounts() {
        for (hiding in listOf(SiteHiding.Off, SiteHiding.AllShown(4), SiteHiding.AllShown(0))) {
            val list = switches(LiveWebSite.X, hiding = hiding)
            assertEquals(listOf(null), list.all.flat().map { it.tweak })
            assertTrue(list.othersKept)
            assertFalse(list.hasMore)
        }
        val rest = switches(LiveWebSite.Instagram, hiding = SiteHiding.SteppedBack(untilMs = 1L))
        assertEquals("after a notice nothing of Crux runs there", emptyList<SheetSwitchGroup>(), rest.all)
        assertTrue(rest.othersKept)
        assertFalse(rest.hasMore)
        val reelsOnly = switches(LiveWebSite.Instagram, hiding = SiteHiding.PartShown(listOf(HiddenThing.Reels), 3))
        assertEquals(12, reelsOnly.count)
        assertFalse(reelsOnly.othersKept)
    }

    @Test
    fun aTapChangesThatOneSwitchOnThatOneSite() {
        val before = WebPrivacySettings.Default
        val reels = switches(LiveWebSite.Instagram).all.flat().single { it.tweak == SiteTweak.InstagramReels }
        val after = before.withSheetSwitch(LiveWebSite.Instagram, reels, on = false)
        assertEquals(
            before.site(LiveWebSite.Instagram).withTweak(SiteTweak.InstagramReels, false),
            after.site(LiveWebSite.Instagram),
        )
        for (other in LiveWebSite.entries - LiveWebSite.Instagram) assertEquals(before.site(other), after.site(other))
        val tapToPlay = switches(LiveWebSite.X).all.flat().single { it.tweak == null }
        assertFalse(before.withSheetSwitch(LiveWebSite.X, tapToPlay, on = false).site(LiveWebSite.X).blockAutoplay)
        assertEquals("on again is as if nothing happened", before, after.withSheetSwitch(LiveWebSite.Instagram, reels, on = true))
    }

    @Test
    fun turningTheWholeSiteOffAndOnKeepsEveryChoice() {
        val chosen =
            WebPrivacySettings.Default.updateSite(LiveWebSite.X) {
                it.withTweak(SiteTweak.XTrends, false).withTweak(SiteTweak.XHideVideos, true)
            }
        val offAndOn =
            chosen
                .updateSite(LiveWebSite.X) { it.withHiding(false) }
                .updateSite(LiveWebSite.X) { it.withHiding(true) }
        assertEquals(chosen, offAndOn)
    }

    @Test
    fun resetPutsOneSiteBackAndLeavesTheOthersAlone() {
        val changed =
            WebPrivacySettings.Default
                .updateSite(LiveWebSite.X) { it.withHiding(false).withProtection(ProtectionLevel.Strict).withBlockAutoplay(false) }
                .updateSite(LiveWebSite.Reddit) { it.withTweak(SiteTweak.RedditAi, false) }
        val reset = changed.withSiteReset(LiveWebSite.X)
        assertEquals(SiteWebSettings.defaultsFor(LiveWebSite.X), reset.site(LiveWebSite.X))
        assertEquals(changed.site(LiveWebSite.Reddit), reset.site(LiveWebSite.Reddit))
    }

    @Test
    fun everySwitchHasANameAndTheTapSwitchAnExplanation() {
        for (site in LiveWebSite.entries) switches(site).all.flat().forEach { assertTrue(it.key, it.labelRes != 0) }
        assertNotNull(SheetSwitch(tweak = null, isOn = true).descriptionRes)
    }
}
