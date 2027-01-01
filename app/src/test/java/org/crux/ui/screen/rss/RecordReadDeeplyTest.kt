package org.crux.ui.screen.rss

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.Lifecycle
import org.crux.rss.RssDocument
import org.crux.ui.picture.ScreenPictureTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordReadDeeplyTest : ScreenPictureTest() {
    private var document by mutableStateOf<RssDocument?>(null)
    private var isSettled by mutableStateOf(true)
    private var recorded = 0

    private fun open() {
        rule.mainClock.autoAdvance = false
        rule.setContent { RecordReadDeeply("https://example.org/a", document, isSettled, ScrollState(0)) { recorded++ } }
    }

    private fun pass(seconds: Int) = rule.mainClock.advanceTimeBy(seconds * 1_000L)

    private val short = RssDocument(title = "A", contentHtml = "<p>Few words</p>", textContent = "Few words")

    @Test
    fun `an article that never loads is never read`() {
        open()
        pass(120)
        assertEquals(0, recorded)
    }

    @Test
    fun `time counts from when the article is there, and it is recorded once`() {
        open()
        pass(60)
        document = short
        Snapshot.sendApplyNotifications()
        pass(15)
        assertEquals(0, recorded)
        pass(10)
        assertEquals(1, recorded)
        pass(120)
        assertEquals(1, recorded)
    }

    @Test
    fun `time in the background does not count`() {
        document = short
        open()
        pass(10)
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        pass(120)
        assertEquals(0, recorded)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        pass(15)
        assertEquals(1, recorded)
    }
}
