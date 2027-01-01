package org.crux.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.crux.common.SafeLog
import org.crux.data.repository.SettingsRepository
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.liveWebSite
import org.koin.core.context.GlobalContext

/** Told by the system when an "Open in Crux" widget is placed, resized or taken away, and after a restart. */
class SiteWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) = inBackground {
        SiteWidget.get(context).run {
            watch()
            draw()
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) = inBackground { SiteWidget.get(context).draw() }

    override fun onDisabled(context: Context) = SiteWidget.get(context).stop()
}

/**
 * The "Open in Crux" widgets: a button for each site that is a tab of Home, in the same order. They know the person's
 * own list of tabs and nothing else, so there is nothing to fetch and no job. With none placed, nothing here does anything.
 */
internal class SiteWidget internal constructor(
    private val context: Context,
    private val sites: () -> Flow<List<LiveWebSite>> = ::sitesOnHome,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val views = SiteWidgetViews(context)
    private val drawing = Mutex()
    private var watching: Job? = null

    private fun placed(): List<Int> = placedWidgets(context, SiteWidgetProvider::class.java)

    /** One at a time, and each reads anew, so the last one to draw never shows an older list. */
    suspend fun draw() {
        if (placed().isEmpty()) return
        drawing.withLock {
            val now = sites().first()
            val manager: AppWidgetManager = AppWidgetManager.getInstance(context) ?: return
            placed().forEach { id -> manager.updateAppWidget(id, views.widget(now, manager.getAppWidgetOptions(id) ?: Bundle.EMPTY)) }
        }
    }

    /** From now on, and as long as Crux runs, the buttons follow the tabs. */
    @Synchronized
    fun watch() {
        if (watching?.isActive == true || placed().isEmpty()) return
        listenToTheLanguage(context)
        val changes = merge(sites().map {}, changesOfLooks(context)).conflate()
        watching = scope.launch { changes.catch { log(it) }.collect { drawOrLog() } }
    }

    /** The last widget was taken away. */
    @Synchronized
    fun stop() {
        watching?.cancel()
        watching = null
        listenToTheLanguage(context)
    }

    private suspend fun drawOrLog() =
        try {
            draw()
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            // The next change draws again; one that failed must not end the watching.
            log(e)
        }

    private fun log(e: Throwable) {
        Log.w(TAG, "The site buttons were not drawn: ${SafeLog.describe(e)}")
    }

    companion object {
        private const val TAG = "SiteWidget"

        @Volatile
        private var instance: SiteWidget? = null

        fun get(context: Context): SiteWidget =
            instance ?: synchronized(this) {
                instance ?: SiteWidget(context.applicationContext).also { instance = it }
            }
    }
}

/** The sites among the tabs of Home. None before the person has chosen any at setup. */
private fun sitesOnHome(): Flow<List<LiveWebSite>> {
    val settings = GlobalContext.getOrNull()?.get<SettingsRepository>() ?: return flowOf(emptyList())
    val isSetUp = settings.appSettings.map { it.onboardingCompleted }.distinctUntilChanged()
    return combine(settings.homeTimelineTabs, isSetUp) { tabs, ready ->
        if (ready) tabs.mapNotNull { it.liveWebSite() }.distinct() else emptyList()
    }.distinctUntilChanged()
}
