package org.crux.ui.screen.home.calm

import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.LiveWebSite.Instagram
import org.crux.ui.screen.home.LiveWebSite.Reddit
import org.crux.ui.screen.home.LiveWebSite.X
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** The pauses and stops as a person meets them, second by second, without a phone. */
class CalmSessionTest {
    private val phone = CalmPhone()

    // The pause

    @Test
    fun theFirstFeedOrVideoOfASiteWaits() {
        listOf(PageKind.Feed, PageKind.Video).forEach { kind ->
            LiveWebSite.entries.forEach { site ->
                val fresh = CalmPhone()
                assertEquals("$site $kind", CalmStop.Pause(6), fresh.show(site, kind))
            }
        }
    }

    @Test
    fun aPostAMessageWritingAndSigningInNeverWait() {
        listOf(PageKind.Post, PageKind.Messages, PageKind.Compose, PageKind.SignIn, PageKind.Other).forEach { kind ->
            assertNull("$kind", phone.show(X, kind))
        }
        // Going on from there to the feed does.
        assertEquals(CalmStop.Pause(6), phone.show(X, PageKind.Feed))
    }

    @Test
    fun anOpeningCountsOnlyWhenThePersonGoesIn() {
        phone.show(X)
        phone.session.leave(X)
        assertEquals(0, phone.days.opens(X))
        phone.session.openAgain(X)
        phone.show(X)
        phone.session.goOn(X)
        assertNull(phone.show(X))
        assertEquals(1, phone.days.opens(X))
        phone.show(X, PageKind.Post)
        phone.show(X)
        assertEquals("back from a post is the same visit", 1, phone.days.opens(X))
    }

    @Test
    fun thePauseComesAgainAfterFifteenMinutesAway() {
        phone.goIn(X)
        phone.leaveScreen(X, minutes = 14)
        assertNull(phone.show(X))
        phone.leaveScreen(X, minutes = 15)
        assertEquals(CalmStop.Pause(6), phone.show(X))
    }

    @Test
    fun eachSiteHasItsOwnPause() {
        phone.goIn(X)
        assertEquals(CalmStop.Pause(6), phone.show(Instagram))
        phone.session.goOn(Instagram)
        assertNull(phone.show(X))
    }

    @Test
    fun aPauseLeftHalfWayIsStillThere() {
        phone.show(X)
        phone.leaveScreen(X, minutes = 1)
        assertEquals(CalmStop.Pause(6), phone.show(X))
    }

    @Test
    fun thePauseGoesOnAfterALookElsewhereAndStartsAgainWithEveryNewDoor() {
        phone.show(X)
        phone.look(X, times = 4)
        phone.leaveScreen(X, minutes = 10)
        assertEquals("time elsewhere is not part of it", 4_000, phone.session.pausedMs(X))
        assertEquals("each site has its own", 0, phone.session.pausedMs(Instagram))
        phone.restart()
        assertEquals("nor is it lost with the app", 4_000, phone.session.pausedMs(X))
        phone.look(X, times = 3)
        phone.session.leave(X)
        phone.show(X)
        phone.session.openAgain(X)
        phone.show(X)
        assertEquals("the person said not now, so it is a new pause", 0, phone.session.pausedMs(X))
        phone.look(X, times = 7)
        phone.leaveScreen(X, minutes = 15)
        assertEquals("a new visit, a new pause", 0, phone.session.pausedMs(X))
    }

    @Test
    fun withThePauseOffTheSiteOpensAndTheOpeningStillCounts() {
        phone.settings = phone.settings.copy(pauseSeconds = 0)
        assertNull(phone.show(X))
        assertNull(phone.show(X))
        assertEquals(1, phone.days.opens(X))
        phone.leaveScreen(X, minutes = 20)
        phone.show(X)
        assertEquals(2, phone.days.opens(X))
    }

    @Test
    fun afterNotNowTheSiteRestsUntilThePersonOpensIt() {
        phone.show(X)
        phone.session.leave(X)
        assertEquals(CalmStop.Rest, phone.show(X))
        phone.leaveScreen(X, minutes = 5)
        assertEquals(CalmStop.Rest, phone.show(X))
        assertNull("messages stay open while a site rests", phone.show(X, PageKind.Messages))
        phone.session.openAgain(X)
        assertEquals("opening starts the pause again", CalmStop.Pause(6), phone.show(X))
        phone.session.leave(X)
        phone.show(X)
        phone.leaveScreen(X, minutes = 15)
        assertEquals("a new visit starts with the pause, not the closed page", CalmStop.Pause(6), phone.show(X))
    }

    @Test
    fun withThePauseOffARestingSiteOpensAtOnce() {
        phone.goIn(X)
        phone.scroll(X, minutes = 15)
        phone.session.leave(X)
        phone.settings = phone.settings.copy(pauseSeconds = 0)
        assertEquals(CalmStop.Rest, phone.show(X))
        phone.session.openAgain(X)
        assertNull(phone.show(X))
        assertEquals(2, phone.days.opens(X))
    }

    @Test
    fun withThePauseOffAClosedSiteIsStillClosedHoursLater() {
        phone.settings = phone.settings.copy(pauseSeconds = 0)
        phone.goIn(X)
        phone.seePosts(X, 30)
        phone.show(X)
        phone.session.leave(X)
        phone.leaveScreen(X, minutes = 90)
        assertEquals("it said: it stays closed until you open it", CalmStop.Rest, phone.show(X))
        phone.restart()
        assertEquals(CalmStop.Rest, phone.show(X))
        phone.session.openAgain(X)
        assertNull(phone.show(X))
    }

    @Test
    fun aPageFromALinkOpensAtOnceAndTheFeedAfterItWaits() {
        phone.settings = phone.settings.copy(nightPause = true)
        phone.now = LocalDateTime.of(2026, 12, 25, 0, 40)
        assertNull(phone.show(X, PageKind.Video, fromLink = true))
        assertEquals(0, phone.days.opens(X))
        assertEquals(CalmStop.Night(untilMinute = 360), phone.show(X))
    }

    @Test
    fun aLinkOpensOnARestingSiteToo() {
        phone.show(X)
        phone.session.leave(X)
        assertNull(phone.show(X, PageKind.Feed, fromLink = true))
        assertEquals(CalmStop.Rest, phone.show(X))
    }

    // Time

    @Test
    fun timeCountsOnFeedsVideoAndPostsOnly() {
        phone.settings = phone.settings.off()
        val counted = mapOf(PageKind.Feed to true, PageKind.Video to true, PageKind.Post to true)
        PageKind.entries.forEach { kind ->
            val fresh = CalmPhone(phone.settings)
            fresh.scroll(X, minutes = 2, kind = kind)
            fresh.session.away(X)
            assertEquals("$kind", if (counted[kind] == true) 120 else 0, fresh.days.seconds(X))
        }
    }

    @Test
    fun timeStandsStillWhileTypingAwayOrStopped() {
        phone.goIn(X)
        phone.scroll(X, minutes = 1)
        phone.scroll(X, minutes = 3, typing = true)
        phone.leaveScreen(X, minutes = 5)
        assertEquals(60, phone.days.seconds(X))
        phone.show(Instagram)
        phone.letPass(seconds = 90)
        phone.show(Instagram)
        phone.session.away(Instagram)
        assertEquals("the pause itself is not time on the site", 0, phone.days.seconds(Instagram))
    }

    @Test
    fun timeGoesToTheDayLogInSmallSteps() {
        phone.goIn(X)
        phone.scroll(X, seconds = 14)
        assertEquals(0, phone.days.seconds(X))
        phone.scroll(X, seconds = 2)
        assertTrue("${phone.days.seconds(X)}", phone.days.seconds(X) in 15..16)
        phone.scroll(X, seconds = 5)
        phone.session.away(X)
        assertEquals("the rest is added when the tab is left", 21, phone.days.seconds(X))
    }

    @Test
    fun aLongGapBetweenTwoLooksIsNotReadingTime() {
        phone.goIn(X)
        phone.letPass(seconds = 600)
        phone.show(X)
        phone.session.away(X)
        assertEquals(LONGEST_LOOK_MS / 1000, phone.days.seconds(X).toLong())
    }

    @Test
    fun timeIsCountedForThePageThatWasOpenNotTheOneThatFollows() {
        phone.goIn(X)
        repeat(30) {
            phone.show(X, PageKind.Messages)
            phone.letPass(seconds = 1)
            phone.show(X, PageKind.Feed)
        }
        phone.session.away(X)
        assertEquals(0, phone.days.seconds(X))
    }

    // The check while scrolling

    @Test
    fun afterFifteenMinutesOfFeedsItAsks() {
        phone.goIn(X)
        phone.scroll(X, minutes = 14)
        assertNull(phone.show(X))
        phone.scroll(X, minutes = 1)
        assertEquals(CalmStop.CheckIn(minutes = 15, sites = listOf(X)), phone.show(X))
        phone.session.goOn(X)
        assertNull(phone.show(X))
        phone.scroll(X, minutes = 14)
        assertNull(phone.show(X))
        phone.scroll(X, minutes = 1)
        assertEquals(CalmStop.CheckIn(minutes = 15, sites = listOf(X)), phone.show(X))
    }

    @Test
    fun allSitesCountTogetherAndPostsDoNot() {
        phone.goIn(X)
        phone.scroll(X, minutes = 9)
        phone.scroll(X, minutes = 8, kind = PageKind.Post)
        phone.session.away(X)
        phone.goIn(Instagram)
        phone.scroll(Instagram, minutes = 6, kind = PageKind.Video)
        assertEquals(CalmStop.CheckIn(minutes = 15, sites = listOf(X, Instagram)), phone.show(Instagram, PageKind.Video))
    }

    @Test
    fun aSiteSeenForSecondsIsNotNamed() {
        phone.goIn(X)
        phone.scroll(X, seconds = 20)
        phone.session.away(X)
        phone.goIn(Reddit)
        phone.scroll(Reddit, minutes = 15)
        assertEquals(CalmStop.CheckIn(minutes = 15, sites = listOf(Reddit)), phone.show(Reddit))
    }

    @Test
    fun aBreakOfTenMinutesStartsTheCountAgain() {
        phone.goIn(X)
        phone.scroll(X, minutes = 14)
        phone.leaveScreen(X, minutes = 10)
        phone.scroll(X, minutes = 14)
        assertNull(phone.show(X))
        phone.leaveScreen(X, minutes = 9)
        phone.scroll(X, minutes = 1)
        assertEquals(CalmStop.CheckIn(minutes = 15, sites = listOf(X)), phone.show(X))
    }

    @Test
    fun aCheckLeftUnansweredGoesAwayAfterTheBreakItAskedFor() {
        phone.goIn(X)
        phone.scroll(X, minutes = 15)
        phone.leaveScreen(X, minutes = 3)
        assertTrue(phone.show(X) is CalmStop.CheckIn)
        assertTrue("it never goes by itself while it is on the screen", phone.look(X, times = 1200) is CalmStop.CheckIn)
        phone.leaveScreen(X, minutes = 11)
        assertNull(phone.show(X))
    }

    @Test
    fun aCheckStaysAwayForTwoMinutesAfterGoingIn() {
        phone.goIn(X)
        phone.scroll(X, seconds = 14 * 60 + 50)
        phone.session.away(X)
        phone.goIn(Instagram)
        phone.scroll(Instagram, seconds = 100)
        assertNull(phone.show(Instagram))
        phone.scroll(Instagram, seconds = 40)
        assertEquals(CalmStop.CheckIn(minutes = 16, sites = listOf(X, Instagram)), phone.show(Instagram))
    }

    // The end of the feed

    @Test
    fun aFeedEndsAfterThirtyPosts() {
        phone.goIn(X)
        phone.seePosts(X, 29)
        assertNull(phone.show(X))
        phone.seePosts(X, 1)
        assertEquals(CalmStop.FeedEnd(posts = 30), phone.show(X))
        phone.session.goOn(X)
        phone.seePosts(X, 29)
        assertNull(phone.show(X))
        phone.seePosts(X, 1)
        assertEquals(CalmStop.FeedEnd(posts = 30), phone.show(X))
    }

    @Test
    fun postsAreCountedPerSiteAndStartOverWithAVisit() {
        phone.goIn(X)
        phone.seePosts(X, 20)
        phone.goIn(Reddit)
        phone.seePosts(Reddit, 20)
        assertNull(phone.show(Reddit))
        phone.leaveScreen(Reddit, minutes = 15)
        phone.goIn(X)
        phone.seePosts(X, 20)
        assertNull(phone.show(X))
    }

    @Test
    fun aVideoPageHasNoFeedEnd() {
        phone.goIn(X)
        phone.seePosts(X, 40)
        assertNull(phone.show(X, PageKind.Video))
        assertEquals(CalmStop.FeedEnd(posts = 40), phone.show(X, PageKind.Feed))
    }

    @Test
    fun aCheckThatIsNearComesInsteadOfTheFeedEnd() {
        phone.goIn(X)
        phone.scroll(X, minutes = 13)
        phone.seePosts(X, 30)
        assertEquals(CalmStop.CheckIn(minutes = 13, sites = listOf(X)), phone.show(X))
        phone.session.goOn(X)
        assertNull("one answer settles both", phone.show(X))
        phone.seePosts(X, 29)
        assertNull(phone.show(X))
    }

    @Test
    fun aFeedEndStartsTheCheckOver() {
        phone.goIn(X)
        phone.scroll(X, minutes = 10)
        phone.seePosts(X, 30)
        assertTrue(phone.show(X) is CalmStop.FeedEnd)
        phone.session.goOn(X)
        phone.scroll(X, minutes = 14)
        assertNull(phone.show(X))
    }

    @Test
    fun upToDateIsSaidOnceUntilThePageLoadsAgain() {
        phone.goIn(Instagram)
        phone.caughtUp = true
        assertEquals(CalmStop.CaughtUp, phone.show(Instagram))
        phone.session.goOn(Instagram)
        assertNull(phone.show(Instagram))
        phone.caughtUp = false
        phone.session.postsSeen(Instagram, fresh = 0, reloaded = true)
        assertNull(phone.show(Instagram))
        phone.caughtUp = true
        assertEquals(CalmStop.CaughtUp, phone.show(Instagram))
    }

    /** A page can bring posts by people the person follows after it had reached its end. "Only suggested posts are left" is untrue then. */
    @Test
    fun theCardGoesWhenThePageGoesOnByItself() {
        phone.goIn(Instagram)
        phone.caughtUp = true
        assertEquals(CalmStop.CaughtUp, phone.show(Instagram))
        phone.caughtUp = false
        assertNull(phone.show(Instagram))
        phone.caughtUp = true
        assertEquals("nobody has answered it", CalmStop.CaughtUp, phone.show(Instagram))
    }

    @Test
    fun afterTheWayBackTheCardWaitsUntilThePageHasBroughtMorePosts() {
        phone.goIn(Instagram)
        phone.caughtUp = true
        phone.show(Instagram)
        phone.session.goOn(Instagram)
        assertNull("the end is still in view", phone.look(Instagram, times = 30))
        phone.caughtUp = false
        phone.seePosts(Instagram, 2)
        assertNull(phone.show(Instagram))
        phone.caughtUp = true
        assertEquals("a new end", CalmStop.CaughtUp, phone.show(Instagram))
    }

    @Test
    fun aReloadTakesTheUpToDateCardAway() {
        phone.goIn(Instagram)
        phone.caughtUp = true
        phone.show(Instagram)
        phone.caughtUp = false
        phone.session.postsSeen(Instagram, fresh = 0, reloaded = true)
        assertNull(phone.show(Instagram))
    }

    @Test
    fun theWayOnFromWhatIsHiddenIsThereAgainWhenTheSiteIsOpenedAgain() {
        phone.goIn(Instagram)
        phone.caughtUp = true
        phone.show(Instagram)
        phone.session.leave(Instagram)
        assertEquals(CalmStop.Rest, phone.show(Instagram))
        phone.session.openAgain(Instagram)
        assertEquals(CalmStop.Pause(6), phone.show(Instagram))
        phone.session.goOn(Instagram)
        assertEquals("nothing was shown yet, so the page is as empty as before", CalmStop.CaughtUp, phone.show(Instagram))
    }

    /** Somebody who follows nobody has seen no post, so no smaller number tells that the page is a new one. */
    @Test
    fun aNewPageWithoutAPostHasItsWayOnToo() {
        phone.goIn(Instagram)
        phone.caughtUp = true
        phone.show(Instagram)
        phone.session.goOn(Instagram)
        assertNull("until the page has shown them", phone.show(Instagram))
        phone.restart()
        phone.caughtUp = false
        assertNull("loading", phone.show(Instagram))
        phone.caughtUp = true
        assertEquals(CalmStop.CaughtUp, phone.show(Instagram))
    }

    @Test
    fun withTheFeedEndOffOnlyWhatCruxHidesEndsAFeed() {
        phone.settings = phone.settings.copy(feedEndPosts = 0)
        phone.goIn(Instagram)
        phone.seePosts(Instagram, 200)
        assertNull(phone.show(Instagram))
        phone.caughtUp = true
        assertEquals(CalmStop.CaughtUp, phone.show(Instagram))
        phone.session.goOn(Instagram)
        assertNull(phone.show(Instagram))
    }

    @Test
    fun withEveryRuleOffWhatCruxHidesStillHasAWayOn() {
        phone.settings = phone.settings.off()
        assertNull(phone.show(Instagram))
        phone.caughtUp = true
        assertEquals(CalmStop.CaughtUp, phone.show(Instagram))
        assertEquals("on a page from a link too", CalmStop.CaughtUp, phone.show(Instagram, fromLink = true))
        phone.session.leave(Instagram)
        assertEquals("Stop here closes the site, as always", CalmStop.Rest, phone.show(Instagram))
        phone.restart()
        phone.leaveScreen(Instagram, minutes = 90)
        assertEquals("it said: it stays closed until you open it", CalmStop.Rest, phone.show(Instagram))
        phone.session.openAgain(Instagram)
        assertEquals("no pause, but never an empty page", CalmStop.CaughtUp, phone.show(Instagram))
        phone.session.goOn(Instagram)
        assertNull(phone.show(Instagram))
    }

    @Test
    fun turningTheRulesOffKeepsTheWayOnFromWhatIsHidden() {
        phone.goIn(Instagram)
        phone.caughtUp = true
        phone.show(Instagram)
        phone.settings = phone.settings.copy(feedEndPosts = 0)
        assertEquals(CalmStop.CaughtUp, phone.show(Instagram))
        phone.settings = phone.settings.off()
        assertEquals(CalmStop.CaughtUp, phone.show(Instagram))
    }

    // The daily limit

    @Test
    fun theDailyLimitCountsAllSitesAndAsksEveryFifteenMinutesMore() {
        phone.settings = phone.settings.copy(dailyMinutes = 30, checkInMinutes = 0)
        phone.goIn(X)
        phone.scroll(X, minutes = 20, kind = PageKind.Post)
        phone.session.away(X)
        phone.goIn(Reddit)
        phone.scroll(Reddit, minutes = 10)
        assertEquals(CalmStop.DailyLimit(minutesToday = 30, limitMinutes = 30), phone.show(Reddit))
        phone.session.goOn(Reddit)
        phone.scroll(Reddit, minutes = 14)
        assertNull(phone.show(Reddit))
        phone.scroll(Reddit, minutes = 1)
        assertEquals(CalmStop.DailyLimit(minutesToday = 45, limitMinutes = 30), phone.show(Reddit))
    }

    @Test
    fun overTheLimitAnySiteAsksAtItsDoorOnceAndNotTwice() {
        phone.settings = phone.settings.copy(dailyMinutes = 30)
        phone.days.add(X, seconds = 1800)
        assertEquals(CalmStop.DailyLimit(minutesToday = 30, limitMinutes = 30), phone.show(Instagram))
        phone.session.goOn(Instagram)
        assertNull("no pause on top of it", phone.show(Instagram))
        assertEquals(1, phone.days.opens(Instagram))
    }

    @Test
    fun aNewDayStartsFromZero() {
        phone.settings = phone.settings.copy(dailyMinutes = 30, pauseSeconds = 0)
        phone.days.add(X, seconds = 1800)
        assertTrue(phone.show(X) is CalmStop.DailyLimit)
        phone.session.goOn(X)
        phone.session.away(X)
        phone.now = phone.now.plusDays(1)
        phone.days.newDay()
        assertNull(phone.show(X))
        phone.days.add(X, seconds = 1800)
        assertTrue("yesterday's extra time is gone", phone.show(X) is CalmStop.DailyLimit)
    }

    @Test
    fun aHigherLimitChosenWhileItAsksLetsThePersonOn() {
        phone.settings = phone.settings.copy(dailyMinutes = 30)
        phone.goIn(X)
        phone.days.add(X, seconds = 1800)
        phone.letPass(seconds = 121)
        assertTrue(phone.show(X) is CalmStop.DailyLimit)
        phone.settings = phone.settings.copy(dailyMinutes = 60)
        assertNull(phone.show(X))
    }

    // Quiet nights

    @Test
    fun theNightAsksAtTheDoorAndAgainAfterFifteenMinutes() {
        phone.settings = phone.settings.copy(nightPause = true)
        phone.now = LocalDateTime.of(2026, 12, 25, 0, 40)
        assertEquals(CalmStop.Night(untilMinute = 360), phone.show(X))
        phone.session.goOn(X)
        assertNull("no pause on top of it", phone.show(X))
        phone.scroll(X, minutes = 14)
        assertNull(phone.show(X))
        phone.scroll(X, minutes = 1)
        assertEquals(CalmStop.Night(untilMinute = 360), phone.show(X))
    }

    @Test
    fun theNightAsksWhenItBeginsWhileAFeedIsOpen() {
        phone.settings = phone.settings.copy(nightPause = true, checkInMinutes = 0)
        phone.now = LocalDateTime.of(2026, 12, 24, 23, 50)
        phone.goIn(X)
        phone.scroll(X, minutes = 9)
        assertNull(phone.show(X))
        phone.scroll(X, minutes = 2)
        assertEquals(CalmStop.Night(untilMinute = 360), phone.show(X))
    }

    @Test
    fun theNightIsOverInTheMorning() {
        phone.settings = phone.settings.copy(nightPause = true)
        phone.now = LocalDateTime.of(2026, 12, 25, 5, 59)
        assertTrue(phone.show(X) is CalmStop.Night)
        phone.letPass(seconds = 60)
        assertEquals(CalmStop.Pause(6), phone.show(X))
    }

    @Test
    fun oneAnswerCoversTheNightAndTheLimit() {
        phone.settings = phone.settings.copy(nightPause = true, dailyMinutes = 30, checkInMinutes = 0)
        phone.now = LocalDateTime.of(2026, 12, 25, 0, 40)
        phone.days.add(X, seconds = 1800)
        assertTrue(phone.show(X) is CalmStop.Night)
        phone.session.goOn(X)
        phone.scroll(X, minutes = 14)
        assertNull(phone.show(X))
        phone.scroll(X, minutes = 1)
        assertTrue(phone.show(X) is CalmStop.Night)
    }

    // Together

    @Test
    fun theOrderIsNightThenLimitThenCheckThenUpToDateThenFeedEnd() {
        val everything = EverythingDue(CalmSettings(nightPause = true, dailyMinutes = 30), Instagram)
        listOf("Night", "DailyLimit", "CheckIn", "CaughtUp", "FeedEnd").forEach { expected ->
            val stop = everything.stop()
            assertEquals(expected, stop?.let { it::class.simpleName })
            everything.settle(stop)
        }
        assertNull(everything.stop())
    }

    @Test
    fun aStopThatIsShowingIsNotReplacedByAnother() {
        phone.settings = phone.settings.copy(nightPause = true)
        phone.now = LocalDateTime.of(2026, 12, 24, 23, 59, 30)
        phone.goIn(X)
        phone.seePosts(X, 30)
        assertTrue(phone.show(X) is CalmStop.FeedEnd)
        phone.letPass(seconds = 60)
        assertTrue("midnight does not swap the card under a finger", phone.show(X) is CalmStop.FeedEnd)
        phone.session.goOn(X)
        assertNull(phone.show(X))
        phone.scroll(X, minutes = 2)
        assertTrue(phone.show(X) is CalmStop.Night)
    }

    @Test
    fun aStopWaitsWhileThePersonIsBusy() {
        phone.goIn(X)
        phone.seePosts(X, 30)
        assertNull(phone.show(X, waiting = true))
        assertEquals(CalmStop.FeedEnd(posts = 30), phone.show(X))
        assertEquals("once shown it stays", CalmStop.FeedEnd(posts = 30), phone.show(X, waiting = true))
    }

    @Test
    fun aFingerHoldsUpAStopInTheFeedButNotTheDoor() {
        assertEquals("nothing of the feed was in use yet", CalmStop.Pause(6), phone.show(X, touching = true))
        phone.session.leave(X)
        assertEquals(CalmStop.Rest, phone.show(X, touching = true))
        phone.session.openAgain(X)
        phone.goIn(X)
        phone.seePosts(X, 30)
        assertNull(phone.show(X, touching = true))
        assertEquals(CalmStop.FeedEnd(posts = 30), phone.show(X))
        assertEquals("once shown it stays", CalmStop.FeedEnd(posts = 30), phone.show(X, touching = true))
    }

    @Test
    fun aFingerOnALinkedFeedHoldsUpItsEnd() {
        phone.show(Reddit, fromLink = true)
        phone.seePosts(Reddit, 30)
        assertNull(phone.show(Reddit, fromLink = true, touching = true))
        assertEquals(CalmStop.FeedEnd(posts = 30), phone.show(Reddit, fromLink = true))
    }

    @Test
    fun aFirstFeedSeenWhileBusyIsNotLetInUnasked() {
        assertNull(phone.show(X, waiting = true))
        assertEquals(CalmStop.Pause(6), phone.show(X))
        assertEquals(0, phone.days.opens(X))
    }

    @Test
    fun aStopIsOnlyOverFeedsAndVideoAndComesBackThere() {
        phone.goIn(X)
        phone.seePosts(X, 30)
        phone.show(X)
        assertNull(phone.show(X, PageKind.Messages))
        assertEquals(CalmStop.FeedEnd(posts = 30), phone.show(X))
    }

    @Test
    fun aRuleTurnedOffTakesItsStopAway() {
        phone.show(X)
        phone.settings = phone.settings.copy(pauseSeconds = 0)
        assertNull(phone.show(X))
        phone.seePosts(X, 30)
        assertTrue(phone.show(X) is CalmStop.FeedEnd)
        phone.settings = phone.settings.copy(feedEndPosts = 0)
        assertNull(phone.show(X))
    }

    @Test
    fun withEverythingOffNothingEverShows() {
        phone.show(X)
        phone.session.leave(X)
        assertEquals(CalmStop.Rest, phone.show(X))
        phone.settings = phone.settings.off()
        assertNull(phone.show(X))
        phone.seePosts(X, 500)
        phone.scroll(X, minutes = 90)
        assertNull(phone.show(X))
        phone.session.away(X)
        assertEquals("time is still counted for the numbers", 90 * 60, phone.days.seconds(X))
    }

    @Test
    fun askingWhatWouldShowChangesNothing() {
        val scene = CalmScene(X, PageKind.Feed)
        repeat(3) { assertEquals(CalmStop.Pause(6), phone.session.stopFor(scene)) }
        phone.settings = phone.settings.copy(pauseSeconds = 0)
        repeat(3) { assertNull(phone.session.stopFor(scene)) }
        assertEquals(0, phone.days.opens(X))
        assertNull(phone.session.showing.value)
    }

    @Test
    fun twoScreensOfOneSiteShareOneVisit() {
        phone.goIn(X)
        // A separate screen of the same site comes over the tab; the tab stops looking.
        phone.session.away(X)
        assertNull(phone.show(X))
        phone.session.leave(X)
        assertEquals(CalmStop.Rest, phone.show(X))
        assertEquals(1, phone.days.opens(X))
    }

    // Restarts and clocks

    @Test
    fun theSameStopIsThereAfterARestart() {
        phone.goIn(X)
        phone.seePosts(X, 30)
        assertTrue(phone.show(X) is CalmStop.FeedEnd)
        phone.restart()
        assertEquals(CalmStop.FeedEnd(posts = 30), phone.show(X))
        phone.session.goOn(X)
        phone.restart()
        assertNull("an answer is kept", phone.show(X))
        phone.session.leave(X)
        phone.restart()
        assertEquals(CalmStop.Rest, phone.show(X))
    }

    @Test
    fun countsSurviveBeingClosedInTheMiddle() {
        phone.goIn(X)
        phone.scroll(X, minutes = 10)
        phone.session.away(X)
        phone.restart()
        phone.scroll(X, minutes = 5)
        assertEquals(CalmStop.CheckIn(minutes = 15, sites = listOf(X)), phone.show(X))
    }

    @Test
    fun clearingTheCountsStartsTheDailyLimitFromZero() {
        phone.settings = phone.settings.copy(dailyMinutes = 30, checkInMinutes = 0)
        phone.goIn(X)
        phone.scroll(X, minutes = 30)
        assertTrue(phone.show(X) is CalmStop.DailyLimit)
        phone.session.goOn(X)
        phone.scroll(X, seconds = 10)
        phone.session.clearCounts()
        assertEquals("the seconds not logged yet are gone too", 0, phone.days.secondsToday())
        assertEquals("as if it had never been open", CalmStop.Pause(6), phone.show(X))
        phone.session.goOn(X)
        phone.scroll(X, minutes = 29)
        assertNull(phone.show(X))
        phone.scroll(X, minutes = 1)
        assertEquals("not fifteen minutes later", CalmStop.DailyLimit(minutesToday = 30, limitMinutes = 30), phone.show(X))
    }

    @Test
    fun clearedCountsAreGoneForGood() {
        phone.goIn(X)
        phone.seePosts(X, 30)
        assertTrue(phone.show(X) is CalmStop.FeedEnd)
        phone.session.away(X)
        phone.session.clearCounts()
        assertNull(phone.session.showing.value)
        assertEquals("not even when a site was last open", CalmCounts(), phone.saved)
        phone.restart()
        assertEquals(CalmStop.Pause(6), phone.show(X))
    }

    @Test
    fun aClockSetBackDoesNotOpenADoorOrShutOneForGood() {
        phone.settings = phone.settings.copy(nightPause = true)
        phone.now = LocalDateTime.of(2026, 12, 25, 3, 0)
        phone.show(X)
        phone.session.goOn(X)
        phone.session.away(X)
        phone.now = LocalDateTime.of(2026, 12, 25, 1, 0)
        assertTrue("fifteen minutes do not become two hours", phone.show(X) is CalmStop.Night)
        phone.session.leave(X)
        phone.now = LocalDateTime.of(2026, 12, 24, 12, 0)
        assertEquals(CalmStop.Pause(6), phone.show(X))
    }

    @Test
    fun aSmallCorrectionOfTheClockIsNotAnAbsence() {
        phone.goIn(X)
        phone.now = phone.now.minusSeconds(5)
        assertNull(phone.show(X))
    }

    @Test
    fun answeringTwiceCountsOnce() {
        phone.show(X)
        phone.session.goOn(X)
        phone.session.goOn(X)
        assertEquals(1, phone.days.opens(X))
        phone.session.leave(X)
        phone.session.leave(X)
        assertEquals(CalmStop.Rest, phone.show(X))
    }
}
