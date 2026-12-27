package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L
private const val NOW = 1_000_000L

class SiteSheetStateTest {
    private fun defaults(site: LiveWebSite) = SiteWebSettings.defaultsFor(site)

    private fun state(
        site: LiveWebSite,
        settings: SiteWebSettings = defaults(site),
        report: PageReport = PageReport(),
        shown: ShownForNow? = null,
        paused: Set<SiteTweak> = emptySet(),
        leaks: Int = 0,
        steppedBack: SiteHiding.SteppedBack? = null,
        listsHide: Boolean = false,
    ) = siteSheetState(site, settings, report, NOW, shown, paused, leaks, steppedBack, listsHide)

    @Test
    fun theSentenceNamesTheBigThingsEachSiteHidesByDefault() {
        fun things(site: LiveWebSite) = (state(site).hiding as SiteHiding.On).things
        assertEquals(listOf(HiddenThing.Ads, HiddenThing.Reels, HiddenThing.Suggestions), things(LiveWebSite.Instagram))
        assertEquals(listOf(HiddenThing.Ads, HiddenThing.Suggestions, HiddenThing.Trends), things(LiveWebSite.X))
        assertEquals(listOf(HiddenThing.Ads, HiddenThing.Suggestions, HiddenThing.News), things(LiveWebSite.LinkedIn))
        assertEquals(listOf(HiddenThing.Ads, HiddenThing.Suggestions, HiddenThing.Trends), things(LiveWebSite.Reddit))
        assertEquals(listOf(HiddenThing.Trends), things(LiveWebSite.Mastodon))
    }

    @Test
    fun aSwitchThatCoversOnlyAPartOrHidesNothingPromisesNothing() {
        val parts =
            setOf(
                SiteTweak.InstagramStoryReelAdData,
                SiteTweak.InstagramExplore,
                SiteTweak.InstagramOpenOnFollowing,
                SiteTweak.XVideoViewer,
                SiteTweak.XOpenOnFollowing,
                SiteTweak.RedditUnblurNsfw,
            )
        assertEquals(emptyList<HiddenThing>(), hiddenThings(parts))
    }

    @Test
    fun aSwitchedOffThingLeavesTheSentence() {
        val settings = defaults(LiveWebSite.Instagram).withTweak(SiteTweak.InstagramReels, false)
        assertEquals(
            SiteHiding.On(listOf(HiddenThing.Ads, HiddenThing.Suggestions, HiddenThing.Prompts)),
            state(LiveWebSite.Instagram, settings).hiding,
        )
    }

    @Test
    fun withNothingBigToNameTheSentenceSaysHowThingsStand() {
        fun said(
            settings: SiteWebSettings,
            paused: Set<SiteTweak> = emptySet(),
            listsHide: Boolean = false,
        ) = (state(LiveWebSite.X, settings, paused = paused, listsHide = listsHide).hiding as SiteHiding.On).nothingBig
        assertNull("there is enough to name", said(defaults(LiveWebSite.X), listsHide = true))
        val none = defaults(LiveWebSite.X).copy(tweaks = emptySet())
        assertEquals(NothingBig.SwitchesOff, said(none))
        // Where the site opens and where the viewer stops hide nothing.
        val opens = none.withTweak(SiteTweak.XOpenOnFollowing, true).withTweak(SiteTweak.XVideoViewer, true)
        assertEquals(NothingBig.SwitchesOff, said(opens))
        assertEquals("any switch keeps the lists at work", NothingBig.OnlyLists, said(opens, listsHide = true))
        val grok = opens.withTweak(SiteTweak.XPremiumGrok, true)
        val grokPaused = setOf(SiteTweak.XPremiumGrok)
        assertEquals("only a part, but not nothing", NothingBig.SmallThings, said(grok, listsHide = true))
        assertEquals("on, so not said to be off", NothingBig.Paused, said(grok, grokPaused))
        assertEquals(NothingBig.OnlyLists, said(grok, grokPaused, listsHide = true))
    }

    @Test
    fun withEverySwitchOffThereIsNoGoodNewsAndNothingToReportOrToShow() {
        val none = defaults(LiveWebSite.Instagram).copy(tweaks = emptySet())
        val sheet = state(LiveWebSite.Instagram, none, leaks = 2)
        assertTrue(sheet.hiding.hidesNothing)
        assertFalse(sheet.nothingYet || sheet.showsCounts || sheet.canReport || sheet.canShowEverything)
        assertFalse("rules that are off cannot be out of date", sheet.siteChanged)
        assertNull(sheet.requestsNote)
        // What did happen on the page that still stands is told, and so is a warning.
        assertTrue(state(LiveWebSite.Instagram, none, report = PageReport(adsHidden = 3)).showsCounts)
        val strict = state(LiveWebSite.Instagram, none.withProtection(ProtectionLevel.Strict))
        assertEquals(RequestsNote.Strict, strict.requestsNote)
        assertTrue(strict.showsCounts)
        assertFalse(strict.nothingYet)
    }

    @Test
    fun withEverySwitchPausedAnAdIsStillWorthAReport() {
        val sheet = state(LiveWebSite.Mastodon, paused = setOf(SiteTweak.MastodonTrending))
        assertEquals(SiteHiding.On(emptyList(), NothingBig.Paused), sheet.hiding)
        assertTrue(sheet.canReport && sheet.siteChanged)
        assertFalse(sheet.nothingYet || sheet.showsCounts || sheet.canShowEverything)
    }

    @Test
    fun aPausedSwitchIsNotClaimedToHideAnything() {
        val paused = setOf(SiteTweak.InstagramReels)
        val sheet = state(LiveWebSite.Instagram, paused = paused)
        assertFalse(HiddenThing.Reels in (sheet.hiding as SiteHiding.On).things)
        assertTrue(sheet.siteChanged)
        // Two switches take ads out of the feed: with one paused the other still does.
        val ads = state(LiveWebSite.Instagram, paused = setOf(SiteTweak.InstagramAds))
        assertTrue(HiddenThing.Ads in (ads.hiding as SiteHiding.On).things)
    }

    @Test
    fun turnedOffSaysSoWhateverElseIsGoingOn() {
        val off = defaults(LiveWebSite.X).withHiding(false)
        assertEquals(SiteHiding.Off, state(LiveWebSite.X, off).hiding)
        assertEquals(SiteHiding.Off, state(LiveWebSite.X, off, shown = ShownForNow(NOW + MINUTE)).hiding)
        val sheet = state(LiveWebSite.X, off, leaks = 4, paused = setOf(SiteTweak.XPromoted))
        assertFalse(sheet.canReport || sheet.canShowEverything)
        assertFalse(sheet.nothingYet || sheet.showsCounts)
        assertFalse("rules that are off cannot be out of date", sheet.siteChanged)
        assertNull(sheet.requestsNote)
    }

    @Test
    fun afterANoticeAboutTheAccountNothingIsSaidToBeHidden() {
        val rest = SiteHiding.SteppedBack(NOW + MINUTE)
        val sheet = state(LiveWebSite.Instagram, steppedBack = rest, shown = ShownForNow(NOW + MINUTE), leaks = 2)
        assertEquals(rest, sheet.hiding)
        assertFalse(sheet.hiding.hides)
        assertFalse(sheet.canReport)
        assertFalse(sheet.siteChanged)
        assertNull(sheet.requestsNote)
        assertTrue(sheet.switches.othersKept)
        val off = defaults(LiveWebSite.Instagram).withHiding(false)
        assertEquals("the person's own choice comes first", SiteHiding.Off, state(LiveWebSite.Instagram, off, steppedBack = rest).hiding)
        val changed = defaults(LiveWebSite.Instagram).withTweak(SiteTweak.InstagramFeedAdData, false)
        for (settings in listOf(changed, off)) {
            val reset = state(LiveWebSite.Instagram, settings, steppedBack = rest).reset
            assertEquals("a reset would turn the data switches on again", SiteReset.NotNow, reset)
        }
    }

    @Test
    fun onlyInstagramIsEverSteppedBackFrom() {
        val care = InstagramCare(InstagramNotice.Automation, untilMs = NOW + MINUTE)
        assertEquals(SiteHiding.SteppedBack(NOW + MINUTE), steppedBackFrom(LiveWebSite.Instagram, care, NOW))
        assertEquals("over, but not ended yet", SiteHiding.SteppedBack(null), steppedBackFrom(LiveWebSite.Instagram, care, NOW + MINUTE))
        assertNull(steppedBackFrom(LiveWebSite.Instagram, null, NOW))
        for (site in LiveWebSite.entries - LiveWebSite.Instagram) assertNull(steppedBackFrom(site, care, NOW))
    }

    @Test
    fun shownForNowCountsWholeMinutesDown() {
        fun shownFor(leftMs: Long) = state(LiveWebSite.Instagram, shown = ShownForNow(NOW + leftMs)).hiding
        assertEquals(SiteHiding.AllShown(10), shownFor(10 * MINUTE))
        assertEquals(SiteHiding.AllShown(10), shownFor(9 * MINUTE + 1))
        assertEquals(SiteHiding.AllShown(9), shownFor(9 * MINUTE))
        assertEquals(SiteHiding.AllShown(1), shownFor(1))
        assertEquals("the time is up, and everything still shows", SiteHiding.AllShown(0), shownFor(0))
        assertEquals(SiteHiding.AllShown(0), shownFor(-5 * MINUTE))
        assertFalse(state(LiveWebSite.Instagram, shown = ShownForNow(NOW + MINUTE)).hiding.hides)
        val asked = state(LiveWebSite.Instagram, shown = ShownForNow(NOW + MINUTE, waits = true))
        assertTrue("the page still hides", asked.hiding.hides)
        assertTrue("so an ad on it can be told about", asked.canReport)
        assertFalse("asking once is enough", asked.canShowEverything)
    }

    @Test
    fun theSheetLooksAgainExactlyWhenTheMinuteChanges() {
        assertEquals(MINUTE, msUntilNextMinute(untilMs = NOW + 10 * MINUTE, nowMs = NOW))
        assertEquals(1L, msUntilNextMinute(untilMs = NOW + 9 * MINUTE + 1, nowMs = NOW))
        assertEquals(30_000L, msUntilNextMinute(untilMs = NOW + 30_000L, nowMs = NOW))
        assertEquals(0L, msUntilNextMinute(untilMs = NOW, nowMs = NOW))
        assertEquals(0L, msUntilNextMinute(untilMs = NOW - 1, nowMs = NOW))
        for (left in listOf(1L, 59_999L, 60_000L, 60_001L, 599_999L, 600_000L)) {
            val until = NOW + left
            val wait = msUntilNextMinute(until, NOW)
            assertEquals(minutesLeft(until, NOW), minutesLeft(until, NOW + wait - 1))
            assertEquals(minutesLeft(until, NOW) - 1, minutesLeft(until, NOW + wait))
        }
    }

    @Test
    fun onlyReelsShownKeepsTheRestHiddenAndSaysWhatShows() {
        val reels = ShownForNow(NOW + 8 * MINUTE, setOf(SiteTweak.InstagramReels))
        val sheet = state(LiveWebSite.Instagram, shown = reels)
        assertEquals(SiteHiding.PartShown(listOf(HiddenThing.Reels), 8), sheet.hiding)
        assertTrue(sheet.hiding.hides)
        assertTrue(sheet.canReport)
        // Someone who never hid Reels is not told that they show.
        val without = defaults(LiveWebSite.Instagram).withTweak(SiteTweak.InstagramReels, false)
        assertTrue(state(LiveWebSite.Instagram, without, shown = reels).hiding is SiteHiding.On)
    }

    @Test
    fun countsLeaveZeroLinesOutAndNeverAddDifferentThingsUp() {
        assertEquals(emptyList<SheetCount>(), sheetCounts(PageReport(postsSeen = 40)))
        assertEquals(
            listOf(
                SheetCount(SheetCount.Kind.Ads, 12),
                SheetCount(SheetCount.Kind.Extras, 9),
                SheetCount(SheetCount.Kind.Requests, 4),
                SheetCount(SheetCount.Kind.Swipes, 3),
            ),
            sheetCounts(PageReport(adsRemoved = 7, adsHidden = 5, extrasHidden = 9, swipesStopped = 3, requestsStopped = 4)),
        )
    }

    @Test
    fun anAdOnlyCoveredOnThePageIsCalledHidden() {
        assertEquals(listOf(SheetCount(SheetCount.Kind.Ads, 5)), sheetCounts(PageReport(adsHidden = 5)))
    }

    @Test
    fun nothingYetIsSaidOnlyWhileHidingIsOn() {
        assertTrue(state(LiveWebSite.X).nothingYet && state(LiveWebSite.X).showsCounts && state(LiveWebSite.X).canShowEverything)
        assertFalse(state(LiveWebSite.X, report = PageReport(adsHidden = 1)).nothingYet)
        assertFalse(state(LiveWebSite.X, shown = ShownForNow(NOW + MINUTE)).nothingYet)
    }

    @Test
    fun theSmallPrintAboutRequestsIsTrueForTheSwitchesThatAreOn() {
        val instagram = defaults(LiveWebSite.Instagram)
        assertEquals(RequestsNote.ReadsAndShows, state(LiveWebSite.Instagram, instagram).requestsNote)
        val noData = instagram.withTweak(SiteTweak.InstagramStoryReelAdData, false).withTweak(SiteTweak.InstagramFeedAdData, false)
        assertEquals(RequestsNote.ShowsOnly, state(LiveWebSite.Instagram, noData).requestsNote)
        assertEquals(RequestsNote.ShowsOnly, state(LiveWebSite.LinkedIn).requestsNote)
        // Strict does stop requests, so there the calm sentence would be untrue.
        val strict = instagram.withProtection(ProtectionLevel.Strict)
        assertEquals(RequestsNote.Strict, state(LiveWebSite.Instagram, strict).requestsNote)
        for (site in listOf(LiveWebSite.X, LiveWebSite.Reddit, LiveWebSite.Mastodon)) assertNull(state(site).requestsNote)
    }

    @Test
    fun theSiteChangedNoteNeedsASwitchThatIsOnOrALeak() {
        assertFalse(state(LiveWebSite.X).siteChanged)
        assertTrue(state(LiveWebSite.X, leaks = 1).siteChanged)
        val without = defaults(LiveWebSite.X).withTweak(SiteTweak.XTrends, false)
        assertFalse(state(LiveWebSite.X, without, paused = setOf(SiteTweak.XTrends)).siteChanged)
    }

    @Test
    fun resetIsOfferedOnlyWhenSomethingWasChanged() {
        for (site in LiveWebSite.entries) assertEquals(site.name, SiteReset.NothingToDo, state(site).reset)
        val changes =
            listOf<(SiteWebSettings) -> SiteWebSettings>(
                { it.withHiding(false) },
                { it.withTweak(SiteTweak.InstagramReels, false) },
                { it.withBlockAutoplay(false) },
                { it.withProtection(ProtectionLevel.Strict) },
            )
        for (change in changes) {
            assertEquals(SiteReset.Offered, state(LiveWebSite.Instagram, change(defaults(LiveWebSite.Instagram))).reset)
        }
    }
}
