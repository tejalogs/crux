package org.crux.widget

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

/** Looks at the feeds once and picks the day. The numbers are the app's own names for its jobs. */
internal const val JOB_MORNING = 4_101

/** Clears yesterday's stories from the widget when the date changes. */
internal const val JOB_DAY_TURN = 4_102

/** Early enough to be done before breakfast, and late enough for the papers of the day. */
private val MORNING: LocalTime = LocalTime.of(5, 0)

private val A_MOMENT: Duration = Duration.ofSeconds(5)

/** The first wait after a failed look at the feeds; Android doubles it each time, up to five hours. */
private const val FIRST_RETRY_MS = 30 * 60 * 1000L

/** How long until the day's quiet update. It is due at once when the morning has passed without one. */
internal fun untilMorning(
    now: ZonedDateTime,
    isDoneToday: Boolean,
): Duration {
    val hasPassed = now.toLocalTime() >= MORNING
    if (hasPassed && !isDoneToday) return Duration.ZERO
    val day = if (hasPassed) now.toLocalDate().plusDays(1) else now.toLocalDate()
    return Duration.between(now, day.atTime(MORNING).atZone(now.zone))
}

/** Just after midnight: a clock that was set back by a moment must not make it yesterday still. */
internal fun untilDayTurns(now: ZonedDateTime): Duration =
    Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.zone)) + A_MOMENT

/**
 * The widget's two jobs. Neither is kept over a restart, which would need a permission: the system asks every widget
 * to draw itself after one, and drawing calls [ensure].
 *
 * A job that is running still counts as pending. So neither can schedule itself again, and each run schedules the
 * other one; whatever is drawn in between does the same.
 */
internal class DigestWidgetJobs(
    private val context: Context,
    private val now: () -> ZonedDateTime = ZonedDateTime::now,
) {
    private val scheduler = context.getSystemService(JobScheduler::class.java)

    /** Schedules what is not scheduled. */
    fun ensure(isDoneToday: Boolean) {
        if (scheduler.getPendingJob(JOB_MORNING) == null) scheduler.schedule(morning(isDoneToday))
        if (scheduler.getPendingJob(JOB_DAY_TURN) == null) scheduler.schedule(dayTurn())
    }

    /** After the clock or the time zone changed, when every wait that was worked out before is wrong. */
    fun renew(isDoneToday: Boolean) {
        cancel()
        ensure(isDoneToday)
    }

    fun cancel() {
        scheduler.cancel(JOB_MORNING)
        scheduler.cancel(JOB_DAY_TURN)
    }

    private fun morning(isDoneToday: Boolean): JobInfo =
        job(JOB_MORNING, untilMorning(now(), isDoneToday))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setRequiresBatteryNotLow(true)
            .setBackoffCriteria(FIRST_RETRY_MS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .build()

    private fun dayTurn(): JobInfo = job(JOB_DAY_TURN, untilDayTurns(now())).build()

    private fun job(
        id: Int,
        wait: Duration,
    ) = JobInfo.Builder(id, ComponentName(context, DigestWidgetJobService::class.java)).setMinimumLatency(wait.toMillis())
}
