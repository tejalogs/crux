package org.crux.widget

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.crux.rss.RssDatabase
import org.crux.rss.articlesByIds
import org.crux.ui.screen.rss.DigestDayStore

/**
 * Reads what the widget shows from the phone's own storage. It makes no repository, since a new one starts to fetch
 * the feeds, and the widget may be drawn many times a day.
 */
internal class DigestWidgetDesk(
    private val context: Context,
    private val lock: LockSwitch,
    private val openDb: () -> RssDatabase = { RssDatabase(context) },
) {
    suspend fun read(today: Long): DigestWidgetState {
        // Asked first, and while it is on not even the titles are read.
        if (lock.isOn()) return DigestWidgetState.Locked
        return withContext(Dispatchers.IO) { readUnlocked(today) }
    }

    private fun readUnlocked(today: Long): DigestWidgetState {
        val day = DigestDayStore(context).load()
        val db = openDb()
        try {
            return digestWidgetState(
                isLocked = false,
                hasFeeds = db.getAllFeeds().isNotEmpty(),
                day = day,
                today = today,
                articles = db.articlesByIds(day?.picks.orEmpty().map { it.articleId }),
                wasLookedAt = DigestWidgetNotes(context).fetchedDay == today,
            )
        } finally {
            db.close()
        }
    }
}
