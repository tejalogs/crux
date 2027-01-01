package org.crux.widget

import android.app.job.JobParameters
import android.app.job.JobService
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.crux.common.SafeLog
import java.util.concurrent.ConcurrentHashMap

/** Runs what [DigestWidgetJobs] scheduled. */
class DigestWidgetJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = ConcurrentHashMap<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val widget = DigestWidget.get(this)
        if (!widget.isPlaced()) return false
        running[params.jobId] =
            scope.launch {
                val isDone = isDone(params.jobId, widget)
                ensureActive()
                jobFinished(params, !isDone)
            }
        return true
    }

    /** Android takes the job back, for example because the network went away. True: it wants another try. */
    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun isDone(
        jobId: Int,
        widget: DigestWidget,
    ): Boolean =
        try {
            when (jobId) {
                JOB_MORNING -> DigestWidgetMorning(applicationContext, widget).run()
                else -> {
                    widget.draw()
                    true
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            Log.w(TAG, "Trying the digest widget again later: ${SafeLog.describe(e)}")
            false
        }

    private companion object {
        const val TAG = "DigestWidgetJobService"
    }
}
