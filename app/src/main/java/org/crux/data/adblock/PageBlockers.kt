package org.crux.data.adblock

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import org.crux.BuildConfig
import org.crux.data.privacy.UBlockLiteFilter
import org.crux.ui.screen.home.ScriptletCatalogStore
import org.crux.ui.screen.home.SiteFixesRefresher
import org.crux.ui.screen.home.SiteRulesPrefs
import java.io.File
import java.util.TimeZone
import android.icu.util.TimeZone as IcuTimeZone

/**
 * The blocker of Crux's own browser, one for the whole app. Only that browser may use it: the five
 * signed-in sites have their own, much gentler rules.
 */
internal object PageBlockers {
    private const val LOG_TAG = "PageBlockers"
    private const val DIRECTORY = "browser_lists"

    /** Its own scope, so closing the browser does not cut off a download or a build half way. */
    private val scope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> Log.w(LOG_TAG, "Background work failed", e) })

    private class Parts(
        val keeper: EngineKeeper,
        val blocker: PageBlocker,
        val standIns: RequestStandIns,
    )

    @Volatile
    private var parts: Parts? = null

    /**
     * The blocker. Quick, and right for any thread. The first call also starts loading the engine in
     * the background; until it is there the built-in host list is at work, so no page waits for it.
     */
    fun get(context: Context): PageBlocker = partsFor(context).blocker

    /** What to answer a request the blocker stopped, where the lists name something for it. */
    fun standIns(context: Context): RequestStandIns = partsFor(context).standIns

    /**
     * Loads the engine in the background, so the first link opened finds it ready. For when a feed
     * comes on screen. Reads only what is saved on the phone and fetches nothing; repeating it
     * costs nothing.
     */
    fun warmUp(context: Context) {
        partsFor(context)
    }

    /**
     * Fetches the lists now, on any network, because the person asked. Goes on when the caller stops
     * waiting. True when the lists are in place; [PageBlocker.status] tells the rest.
     */
    suspend fun updateNow(context: Context): Boolean {
        val keeper = partsFor(context).keeper
        return scope.async { keeper.refresh(byHand = true) }.await()
    }

    private fun partsFor(context: Context): Parts =
        parts ?: synchronized(this) {
            parts ?: make(context.applicationContext).also {
                parts = it
                scope.launch { it.keeper.prepare() }
            }
        }

    private fun make(app: Context): Parts {
        val log: (String) -> Unit = { Log.w(LOG_TAG, it) }
        val store = ListStore(File(app.noBackupFilesDir, DIRECTORY), app.getSharedPreferences(DIRECTORY, Context.MODE_PRIVATE))
        val keeper = EngineKeeper(AdblockNative, store, ListFetcher(store), scope, surroundings(app, log))
        val blocker =
            AdblockPageBlocker(
                engine = keeper.engine,
                status = keeper.status,
                hostList = { host -> UBlockLiteFilter.get(app).shouldBlock(host) },
                onUse = keeper::used,
                log = log,
            )
        return Parts(keeper, blocker, RequestStandIns(keeper.engine))
    }

    private fun surroundings(
        app: Context,
        log: (String) -> Unit,
    ) = Surroundings(
        appVersion = BuildConfig.VERSION_CODE,
        regions = { regionsOf(app) },
        network = { networkCost(app) },
        mayFetch = { SiteFixesRefresher.isAllowed && SiteRulesPrefs.get(app).enabled.value },
        scriptlets = {
            val asset = app.assets.open(ScriptletCatalogStore.ASSET)
            EngineScriptlets.fromAsset(asset.bufferedReader().use { it.readText() })
        },
        titleOf = { app.getString(it.title) },
        log = log,
    )

    /** Not knowing counts as mobile data. */
    private fun networkCost(app: Context): NetworkCost {
        val network = app.getSystemService(ConnectivityManager::class.java)
        val isMetered = runCatching { network?.isActiveNetworkMetered }.getOrNull() ?: true
        if (!isMetered) return NetworkCost.Free
        val dataSaver = runCatching { network?.restrictBackgroundStatus }.getOrNull()
        return if (dataSaver == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED) NetworkCost.Saving else NetworkCost.Metered
    }
}

/**
 * The countries the phone seems to be in, as two letters: from its languages and its time zone.
 * Nothing is looked up and no permission is needed.
 */
internal fun regionsOf(context: Context): Set<String> {
    val locales = context.resources.configuration.locales
    val fromLanguages = (0 until locales.size()).map { locales[it].country }
    val fromTimeZone = runCatching { IcuTimeZone.getRegion(TimeZone.getDefault().id) }.getOrNull()
    return (fromLanguages + fromTimeZone).filterNotNull().filter { it.length == 2 }.toSet()
}
