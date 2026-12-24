package org.crux.ui.screen.home.calm

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class CalmSettingsTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("calm-test", Context.MODE_PRIVATE)

    @Test
    fun choicesAreSavedAndReadBack() {
        CalmSettingsStore(prefs).update { it.copy(pauseSeconds = 3, dailyMinutes = 60, nightPause = true, nightStartMinute = 23 * 60) }
        val read = CalmSettingsStore(prefs).settings.value
        assertEquals(CalmSettings(pauseSeconds = 3, dailyMinutes = 60, nightPause = true, nightStartMinute = 23 * 60), read)
    }

    @Test
    fun aValueNoChoiceHasMovesToTheNearestOne() {
        val odd = CalmSettings(pauseSeconds = 9, checkInMinutes = 500, feedEndPosts = -4, dailyMinutes = 80, nightStartMinute = 5_000, nightEndMinute = -1)
        assertEquals(
            CalmSettings(pauseSeconds = 10, checkInMinutes = 30, feedEndPosts = 0, dailyMinutes = 60, nightStartMinute = 1439, nightEndMinute = 0),
            odd.coerced(),
        )
    }

    @Test
    fun aNightMayRunPastMidnight() {
        val late = CalmSettings(nightPause = true, nightStartMinute = 22 * 60, nightEndMinute = 7 * 60)
        assertTrue(late.isNight(23 * 60))
        assertTrue(late.isNight(0))
        assertTrue(late.isNight(7 * 60 - 1))
        assertFalse(late.isNight(7 * 60))
        assertFalse(late.isNight(12 * 60))
        assertFalse(late.copy(nightPause = false).isNight(23 * 60))
        assertFalse("no night at all", late.copy(nightEndMinute = 22 * 60).isNight(22 * 60))
    }

    @Test
    fun everythingOffAndBackToRecommendedKeepWhatWasAlreadySaid() {
        val seen = CalmSettings(introSeen = 1, dailyMinutes = 30)
        assertTrue(seen.off().allOff)
        assertEquals(CalmSettings(introSeen = 1), seen.off().recommended())
        assertFalse(CalmSettings().allOff)
    }
}
