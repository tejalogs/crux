package org.crux.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.crux.rss.ParsedArticle
import org.crux.rss.RssDatabase
import org.crux.rss.RssDigestRanker
import org.crux.ui.screen.rss.DigestDay
import org.crux.ui.screen.rss.DigestDayStore
import org.crux.ui.screen.rss.DigestPick
import org.robolectric.Shadows.shadowOf

internal const val WIDGET = 7

/** High enough for three stories at the usual text size. */
internal const val TALL = 300

internal val today: Long get() = RssDigestRanker.currentDaySeed()

/** An app lock without the app's settings behind it. */
internal class FakeLock(
    isOn: Boolean = false,
) : LockSwitch {
    val state = MutableStateFlow(isOn)
    override val changes: Flow<Boolean> = state

    override suspend fun isOn(): Boolean = state.value
}

/** Puts a widget of [provider] on the home screen, [height] dp high. */
internal fun placeWidget(
    context: Context,
    height: Int = TALL,
    id: Int = WIDGET,
    provider: Class<out AppWidgetProvider> = DigestWidgetProvider::class.java,
) {
    val component = ComponentName(context, provider)
    val room =
        Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
        }
    val manager = AppWidgetManager.getInstance(context)
    shadowOf(manager).addBoundWidget(id, AppWidgetProviderInfo().apply { this.provider = component })
    manager.updateAppWidgetOptions(id, room)
}

internal fun widgetView(
    context: Context,
    id: Int = WIDGET,
): View? = shadowOf(AppWidgetManager.getInstance(context)).getViewFor(id)

/** Every text a person can see, from top to bottom. */
internal fun View.visibleTexts(): List<String> =
    when {
        visibility != View.VISIBLE -> emptyList()
        this is TextView -> listOf(text.toString()).filter { it.isNotEmpty() }
        this is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).visibleTexts() }
        else -> emptyList()
    }

internal fun sampleArticle(id: String) =
    ParsedArticle(
        externalId = id, title = "Title $id", link = "https://example.org/$id", author = null, summaryHtml = "<p>$id</p>", snippet = "",
        imageUrl = null, publishedAt = System.currentTimeMillis() - 7_200_000L, wordCount = 900,
    )

/** Stores one feed with the stories [ids], synced just now, so that nothing is fetched for it. */
internal fun storeStories(
    context: Context,
    vararg ids: String,
) = withDb(context) { db ->
    val feed = db.upsertFeed(url = "https://example.org/feed.xml", title = "Field Notes")
    db.updateFeedSyncMeta(id = feed, syncedAt = System.currentTimeMillis(), error = null)
    db.upsertArticles(feed, ids.map(::sampleArticle))
}

internal fun <T> withDb(
    context: Context,
    block: (RssDatabase) -> T,
): T {
    val db = RssDatabase(context)
    try {
        return block(db)
    } finally {
        db.close()
    }
}

internal fun dayOf(
    vararg ids: String,
    day: Long = today,
) = DigestDay(day, ids.map { DigestPick(it, reason = "") })

internal fun pickDay(
    context: Context,
    vararg ids: String,
    day: Long = today,
) = DigestDayStore(context).update { dayOf(*ids, day = day) }
