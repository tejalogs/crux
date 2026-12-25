package org.crux.ui.screen.settings

import java.time.LocalDate
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.SiteDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteWeekNumbersTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val settings = WebPrivacySettings.Default

    private fun ads(count: Int) = SiteDay(adsRemoved = count)

    private fun day(back: Long) = today.minusDays(back).toString()

    private fun line(
        settings: WebPrivacySettings = this.settings,
        week: Map<LiveWebSite, SiteDay> = emptyMap(),
        shown: Set<LiveWebSite> = emptySet(),
    ) = adsHomeLine(settings, week, shown)

    @Test
    fun theWeekIsTodayAndTheSixDaysBefore() {
        val log =
            mapOf(
                day(-1) to mapOf(LiveWebSite.X to ads(1000)),
                day(0) to mapOf(LiveWebSite.X to ads(1), LiveWebSite.Reddit to ads(2)),
                day(6) to mapOf(LiveWebSite.X to ads(10)),
                day(7) to mapOf(LiveWebSite.X to ads(100)),
            )
        val week = log.lastWeek(today)
        assertEquals(11, week.getValue(LiveWebSite.X).adsRemoved)
        assertEquals(2, week.getValue(LiveWebSite.Reddit).adsRemoved)
        assertEquals(setOf(LiveWebSite.X, LiveWebSite.Reddit), week.keys)
        assertTrue(emptyMap<String, Map<LiveWebSite, SiteDay>>().lastWeek(today).isEmpty())
    }

    @Test
    fun countsOnlySitesThatHadAds() {
        val week = mapOf(LiveWebSite.X to ads(100), LiveWebSite.LinkedIn to ads(28), LiveWebSite.Reddit to SiteDay(hidden = 9))
        val line = line(week = week)
        assertEquals(128, line.ads)
        assertEquals(2, line.adSites)
        assertFalse(line.onEverywhere)
    }

    @Test
    fun saysItIsOnWhenThereIsNothingToCount() {
        assertTrue(line().onEverywhere)
        assertFalse(line().allOff)
    }

    @Test
    fun namesTheSitesThatAreOff() {
        val xOff = settings.updateSite(LiveWebSite.X) { it.withHiding(false) }
        assertEquals(listOf(LiveWebSite.X), line(xOff).off)
        assertFalse(line(xOff).onEverywhere)
    }

    @Test
    fun aSiteWithEverySwitchOffIsOffToo() {
        val bare =
            settings.updateSite(LiveWebSite.X) { site -> SiteTweak.forSite(LiveWebSite.X).fold(site) { all, tweak -> all.withTweak(tweak, false) } }
        assertEquals(listOf(LiveWebSite.X), line(bare).off)
    }

    @Test
    fun aSwitchThatHidesNothingItselfStillLeavesTheListsAtWork() {
        val oneLeft =
            settings.updateSite(LiveWebSite.X) { site ->
                SiteTweak.forSite(LiveWebSite.X).fold(site) { all, tweak -> all.withTweak(tweak, tweak == SiteTweak.XVideoViewer) }
            }
        assertEquals(emptyList<LiveWebSite>(), line(oneLeft).off)
    }

    @Test
    fun everySiteOff() {
        val off = LiveWebSite.entries.fold(settings) { all, site -> all.updateSite(site) { it.withHiding(false) } }
        assertTrue(line(off).allOff)
    }

    @Test
    fun aSiteShownForNowIsNotCalledOn() {
        val line = line(shown = setOf(LiveWebSite.Instagram))
        assertEquals(listOf(LiveWebSite.Instagram), line.shownForNow)
        assertFalse(line.onEverywhere)
        // Turned off says more than shown for a while.
        val off = settings.updateSite(LiveWebSite.Instagram) { it.withHiding(false) }
        assertEquals(emptyList<LiveWebSite>(), line(off, shown = setOf(LiveWebSite.Instagram)).shownForNow)
    }
}
