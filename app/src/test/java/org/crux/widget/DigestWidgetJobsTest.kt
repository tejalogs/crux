package org.crux.widget

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class DigestWidgetJobsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val scheduler get() = context.getSystemService(JobScheduler::class.java)
    private var now = at(9, 0)
    private val jobs = DigestWidgetJobs(context) { now }

    private fun at(
        hour: Int,
        minute: Int,
        zone: String = "Europe/Berlin",
        month: Int = 12,
        day: Int = 27,
    ) = ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, ZoneId.of(zone))

    private fun job(id: Int): JobInfo = checkNotNull(scheduler.getPendingJob(id))

    @Test
    fun `the quiet update comes early in the morning`() {
        assertEquals(Duration.ofHours(2), untilMorning(at(3, 0), isDoneToday = false))
        assertEquals("an app opened at night does not cancel it", Duration.ofHours(2), untilMorning(at(3, 0), isDoneToday = true))
        assertEquals(Duration.ofHours(20), untilMorning(at(9, 0), isDoneToday = true))
    }

    @Test
    fun `a morning that was missed is made up for at once`() {
        assertEquals(Duration.ZERO, untilMorning(at(9, 0), isDoneToday = false))
    }

    @Test
    fun `summer time moves neither the morning nor midnight`() {
        // The clocks go forward at two in this night, so it has an hour less.
        assertEquals(Duration.ofHours(6), untilMorning(at(22, 0, month = 3, day = 28), isDoneToday = true))
        val turn = untilDayTurns(at(1, 0, month = 3, day = 29))
        assertTrue(turn >= Duration.ofHours(22) && turn < Duration.ofHours(22).plusMinutes(1))
    }

    @Test
    fun `the morning job needs a network and waits longer after each failure`() {
        jobs.ensure(isDoneToday = true)
        val morning = job(JOB_MORNING)
        assertEquals(Duration.ofHours(20).toMillis(), morning.minLatencyMillis)
        assertEquals(JobInfo.NETWORK_TYPE_ANY, morning.networkType)
        assertEquals(JobInfo.BACKOFF_POLICY_EXPONENTIAL, morning.backoffPolicy)
        assertTrue(morning.isRequireBatteryNotLow)
        assertFalse("it would need a permission", morning.isPersisted)
        assertFalse(morning.isPeriodic)
        assertEquals("midnight needs no network", JobInfo.NETWORK_TYPE_NONE, job(JOB_DAY_TURN).networkType)
    }

    @Test
    fun `what is scheduled already is left alone`() {
        jobs.ensure(isDoneToday = true)
        val first = job(JOB_MORNING).minLatencyMillis
        now = at(10, 0)
        jobs.ensure(isDoneToday = false)
        assertEquals(first, job(JOB_MORNING).minLatencyMillis)
    }

    @Test
    fun `each run schedules the job that has ended`() {
        jobs.ensure(isDoneToday = true)
        scheduler.cancel(JOB_MORNING)
        now = at(0, 1)
        jobs.ensure(isDoneToday = false)
        assertEquals(Duration.ofMinutes(299).toMillis(), job(JOB_MORNING).minLatencyMillis)
    }

    @Test
    fun `another time zone works everything out again`() {
        jobs.ensure(isDoneToday = true)
        now = at(20, 0, zone = "Asia/Tokyo")
        jobs.renew(isDoneToday = true)
        assertEquals(Duration.ofHours(9).toMillis(), job(JOB_MORNING).minLatencyMillis)
    }

    @Test
    fun `nothing is left when the widget goes`() {
        jobs.ensure(isDoneToday = false)
        jobs.cancel()
        assertNull(scheduler.getPendingJob(JOB_MORNING))
        assertNull(scheduler.getPendingJob(JOB_DAY_TURN))
    }
}
