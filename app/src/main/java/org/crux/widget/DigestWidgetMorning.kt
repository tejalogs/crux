package org.crux.widget

import android.content.Context
import android.os.PowerManager
import org.crux.rss.RssDigestRanker
import org.crux.rss.RssRepository
import org.crux.ui.screen.rss.DigestDayStore
import org.crux.ui.screen.rss.chooseDay

/** The one quiet update of the day: the feeds, as opening the app would fetch them, and then the day's picks. */
internal class DigestWidgetMorning(
    private val context: Context,
    private val widget: DigestWidget,
    private val repository: () -> RssRepository = { RssRepository.get(context) },
) {
    /**
     * False when it has to be tried again later. Until then the widget says that nothing was picked yet, and an app
     * that is opened in the meantime picks the day by itself.
     */
    suspend fun run(): Boolean {
        if (isSavingPower()) return false
        // Before anything is picked: what stood on the widget yesterday steps back.
        widget.draw()
        val feeds = repository()
        if (!feeds.syncAndWait()) return false
        feeds.chooseDay(DigestDayStore(context))
        widget.notes.fetchedDay = RssDigestRanker.currentDaySeed()
        widget.draw()
        return true
    }

    private fun isSavingPower(): Boolean = context.getSystemService(PowerManager::class.java).isPowerSaveMode
}
