package org.crux.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.crux.common.SafeLog
import org.crux.rss.RssDigestRanker
import org.crux.rss.RssRepository
import org.crux.ui.screen.rss.DigestDayStore

/** The "Today's digest" widgets on the home screen, all of them together. With none placed, nothing here does anything. */
internal class DigestWidget internal constructor(
    private val context: Context,
    private val lock: LockSwitch = AppLockSwitch,
    private val desk: DigestWidgetDesk = DigestWidgetDesk(context, lock),
    private val jobs: DigestWidgetJobs = DigestWidgetJobs(context),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    val notes = DigestWidgetNotes(context)
    private val views = DigestWidgetViews(context)
    private val drawing = Mutex()

    /** What stands on the home screen now. Null when it has to be drawn whatever it says. */
    @Volatile
    private var drawn: DigestWidgetState? = null
    private var watching: Job? = null

    /** Null on the few devices that have no widgets at all. */
    private val manager: AppWidgetManager? get() = AppWidgetManager.getInstance(context)

    fun isPlaced(): Boolean = placed().isNotEmpty()

    private fun placed(): List<Int> = placedWidgets(context, DigestWidgetProvider::class.java)

    /**
     * Draws what is true now. One at a time, and each reads anew, so the last one to draw never shows an older state.
     *
     * @param always false to leave out a drawing that would look like the last one
     */
    suspend fun draw(always: Boolean = true) {
        val ids = placed()
        if (ids.isEmpty()) return
        val today = RssDigestRanker.currentDaySeed()
        drawing.withLock {
            notes.settle(today)
            val state = desk.read(today)
            if (always || state != drawn) show(state, ids, today)
        }
        // The last widget may have been taken away while this one was drawn.
        if (isPlaced()) jobs.ensure(isDoneToday(today))
    }

    private fun show(
        state: DigestWidgetState,
        ids: List<Int>,
        today: Long,
    ) {
        val options = ids.associateWith { manager?.getAppWidgetOptions(it) ?: Bundle.EMPTY }
        options.forEach { (id, room) -> manager?.updateAppWidget(id, views.widget(state, room)) }
        drawn = state
        // While the lock hides them nobody sees a title, but those seen before it was turned on were seen.
        if (state == DigestWidgetState.Locked) return
        val most = options.values.maxOf(views::mostStories)
        val standing = (state as? DigestWidgetState.Stories)?.stories.orEmpty().take(most)
        notes.standing(standing.mapTo(HashSet()) { it.id }, today)
    }

    private fun isDoneToday(today: Long): Boolean =
        notes.fetchedDay == today || DigestDayStore(context).load()?.let { it.day == today && it.picks.isNotEmpty() } == true

    /** After the clock or the time zone changed. */
    suspend fun startOver() {
        if (!isPlaced()) return
        jobs.renew(isDoneToday(RssDigestRanker.currentDaySeed()))
        draw()
    }

    /** From now on, and as long as Crux runs, a change of the picks, the stories or the lock is drawn at once. */
    @Synchronized
    fun watch() {
        if (watching?.isActive == true || !isPlaced()) return
        context.switchReceiver(WidgetClockReceiver::class.java, isOn = true)
        listenToTheLanguage(context)
        watching = scope.launch { changes().conflate().collect { drawOrLog() } }
    }

    /** The last widget was taken away. */
    @Synchronized
    fun stop() {
        watching?.cancel()
        watching = null
        drawn = null
        jobs.cancel()
        notes.forget()
        context.switchReceiver(WidgetClockReceiver::class.java, isOn = false)
        listenToTheLanguage(context)
    }

    private fun changes(): Flow<Unit> =
        merge(
            lock.changes.map {},
            DigestDayStore(context).days().map {},
            RssRepository.storedChanges.map {},
            changesOfLooks(context).map { drawn = null },
        )

    private suspend fun drawOrLog() =
        try {
            draw(always = false)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            // The next change draws again; one that failed must not end the watching.
            Log.w(TAG, "The digest widget was not drawn: ${SafeLog.describe(e)}")
        }

    companion object {
        private const val TAG = "DigestWidget"

        @Volatile
        private var instance: DigestWidget? = null

        fun get(context: Context): DigestWidget =
            instance ?: synchronized(this) {
                instance ?: DigestWidget(context.applicationContext).also { instance = it }
            }
    }
}
