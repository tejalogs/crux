package org.crux.ui.screen.home.calm

import android.content.Context
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class SavedCalmMemoryTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("calm-memory-test", Context.MODE_PRIVATE)

    private val counts =
        CalmCounts(
            visits =
                mapOf(
                    LiveWebSite.X to SiteVisit(admitted = true, lastSeenMs = 5, posts = 12, caughtUpAnswered = true),
                    LiveWebSite.Reddit to SiteVisit(resting = true, lastSeenMs = 6, pausedMs = 4_000),
                ),
            run = FeedRun(msBySite = mapOf(LiveWebSite.X to 61_000L, LiveWebSite.Reddit to 5L), lastMs = 7),
            limitAsk = LimitAsk(day = "2026-12-24", atSeconds = 4500),
            nightOpenUntilMs = 9,
            quietUntilMs = 11,
        )

    @Test
    fun everythingIsReadBack() {
        SavedCalmMemory(prefs).write(counts)
        assertEquals(counts, SavedCalmMemory(prefs).read())
    }

    @Test
    fun anEmptyOrDamagedFileStartsFromNothing() {
        assertEquals(CalmCounts(), SavedCalmMemory(prefs).read())
        listOf("", "{not json", "[]", """{"visits":{"Threads":{}}}""", """{"run":7}""").forEach { text ->
            prefs.edit().putString("counts", text).commit()
            assertEquals(text, CalmCounts(), SavedCalmMemory(prefs).read())
        }
    }

    @Test
    fun aFieldFromANewerVersionIsSkipped() {
        prefs.edit().putString("counts", """{"quietUntilMs":3,"somethingNew":true}""").commit()
        assertEquals(CalmCounts(quietUntilMs = 3), SavedCalmMemory(prefs).read())
    }

    @Test
    fun nothingAboutWhatWasReadIsSaved() {
        SavedCalmMemory(prefs).write(counts)
        val text = prefs.getString("counts", "").orEmpty()
        listOf("http", "/", "@", "url").forEach { assertFalse(it, text.contains(it, ignoreCase = true)) }
    }
}
