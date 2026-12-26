package org.crux.ui.screen.home.calm

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class DayLogTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("day-log-test", Context.MODE_PRIVATE)
    private var now = LocalDateTime.of(2026, 12, 24, 23, 50)

    /** What the log asked to have written later. */
    private val waiting = mutableListOf<() -> Unit>()

    private fun log() = DayLog(prefs, writeLater = { waiting += it }) { now }

    private fun writeNow() = waiting.toList().also { waiting.clear() }.forEach { it() }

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
        writeNow()
        assertEquals(2, log().today(LiveWebSite.Instagram).opens)
        now = now.plusDays(DAY_LOG_KEPT_DAYS.toLong())
        log.add(LiveWebSite.X) { it.copy(opens = 1) }
        writeNow()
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
    fun manyCountsAreOneWriteAndNothingCountedMeanwhileIsLost() {
        val log = log()
        repeat(200) { log.add(LiveWebSite.Reddit) { it.copy(requestsStopped = it.requestsStopped + 1) } }
        assertEquals("known at once", 200, log.today(LiveWebSite.Reddit).requestsStopped)
        assertEquals("one write for all of them", 1, waiting.size)
        assertTrue("nothing was written on the caller's thread", log().days.value.isEmpty())
        writeNow()
        assertEquals(200, log().today(LiveWebSite.Reddit).requestsStopped)
        log.add(LiveWebSite.Reddit) { it.copy(requestsStopped = it.requestsStopped + 1) }
        log.add(LiveWebSite.Reddit) { it }
        assertEquals("the next count asks again", 1, waiting.size)
        writeNow()
        assertEquals(201, log().today(LiveWebSite.Reddit).requestsStopped)
    }

    @Test
    fun countingNeverWaitsForAWriteAndNoCountIsLostBetweenThreads() {
        lateinit var log: DayLog
        val isWriting = CountDownLatch(1)
        val mayGoOn = CountDownLatch(1)
        val slow =
            object : SharedPreferences by prefs {
                override fun edit(): SharedPreferences.Editor {
                    isWriting.countDown()
                    mayGoOn.await(20, TimeUnit.SECONDS)
                    return prefs.edit()
                }
            }
        log = DayLog(slow, writeLater = { waiting += it }) { now }
        log.add(LiveWebSite.X) { it.copy(opens = 1) }
        val writer = thread { log.write() }
        assertTrue(isWriting.await(10, TimeUnit.SECONDS))
        val counters = List(4) { thread { repeat(500) { log.add(LiveWebSite.X) { it.copy(requestsStopped = it.requestsStopped + 1) } } } }
        counters.forEach { it.join(10_000) }
        assertTrue("a count waited for the write", counters.none { it.isAlive })
        assertEquals(2_000, log.today(LiveWebSite.X).requestsStopped)
        mayGoOn.countDown()
        writer.join(10_000)
        log.write()
        assertEquals(SiteDay(opens = 1, requestsStopped = 2_000), log().today(LiveWebSite.X))
    }

    @Test
    fun whatWasCountedIsWrittenWhenAScreenIsLeft() {
        // Another test's app may have left its log behind in the field.
        DayLog::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        val log = DayLog.get(RuntimeEnvironment.getApplication())
        log.clear()
        val screen = Robolectric.buildActivity(Activity::class.java).setup()
        log.add(LiveWebSite.Mastodon) { it.copy(posts = 7) }
        screen.pause().stop()
        val file = RuntimeEnvironment.getApplication().getSharedPreferences("crux_day_log", Context.MODE_PRIVATE)
        assertEquals(7, DayLog(file).today(LiveWebSite.Mastodon).posts)
        log.clear()
        assertTrue("clearing does not wait", DayLog(file).days.value.isEmpty())
    }

    @Test
    fun sitesAddUpForTheDay() {
        val log = log()
        log.add(LiveWebSite.X) { it.copy(seconds = 100, adsRemoved = 3) }
        log.add(LiveWebSite.Reddit) { it.copy(seconds = 50, requestsStopped = 4) }
        assertEquals(SiteDay(seconds = 150, adsRemoved = 3, requestsStopped = 4), log.days.value.total(log.currentDay()))
    }
}
