package org.crux.ui.screen.home.calm

import android.content.Context
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class DayLogTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("day-log-test", Context.MODE_PRIVATE)
    private var now = LocalDateTime.of(2026, 12, 24, 23, 50)

    private fun log() = DayLog(prefs) { now }

    @Test
    fun theHoursAfterMidnightBelongToTheEveningBefore() {
        val log = log()
        log.add(LiveWebSite.X) { it.copy(seconds = it.seconds + 60) }
        now = LocalDateTime.of(2026, 12, 25, 3, 59)
        log.add(LiveWebSite.X) { it.copy(seconds = it.seconds + 60) }
        assertEquals(120, log.today(LiveWebSite.X).seconds)
        now = LocalDateTime.of(2026, 12, 25, 4, 0)
        assertEquals(0, log.today(LiveWebSite.X).seconds)
        assertEquals(120, log.days.value.total(LocalDate.of(2026, 12, 24)).seconds)
    }

    @Test
    fun itIsReadBackAfterARestartAndOldDaysAreDropped() {
        val log = log()
        log.add(LiveWebSite.Instagram) { it.copy(opens = 2, adsRemoved = 5) }
        assertEquals(2, log().today(LiveWebSite.Instagram).opens)
        now = now.plusDays(DAY_LOG_KEPT_DAYS.toLong())
        log.add(LiveWebSite.X) { it.copy(opens = 1) }
        assertEquals(setOf(log.currentDay().toString()), log().days.value.keys)
        log.clear()
        assertTrue(log().days.value.isEmpty())
    }

    @Test
    fun aDamagedFileOrAnUnknownSiteNeverStopsTheApp() {
        prefs.edit().putString("days", "{not json").commit()
        assertTrue(log().days.value.isEmpty())
        prefs.edit().putString("days", """{"2026-12-24":{"Threads":{"seconds":9},"X":{"seconds":7}},"soon":{"X":{"seconds":1}}}""").commit()
        assertEquals(mapOf("2026-12-24" to mapOf(LiveWebSite.X to SiteDay(seconds = 7))), log().days.value)
    }

    @Test
    fun sitesAddUpForTheDay() {
        val log = log()
        log.add(LiveWebSite.X) { it.copy(seconds = 100, adsRemoved = 3) }
        log.add(LiveWebSite.Reddit) { it.copy(seconds = 50, requestsStopped = 4) }
        assertEquals(SiteDay(seconds = 150, adsRemoved = 3, requestsStopped = 4), log.days.value.total(log.currentDay()))
    }
}
