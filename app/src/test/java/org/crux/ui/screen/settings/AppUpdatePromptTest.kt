package org.crux.ui.screen.settings

import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import org.crux.R
import org.crux.ui.lock.APP_LOCK_GRACE_MS
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.theme.CruxTheme
import org.crux.update.AppReleaseInfo
import org.crux.update.AppUpdateManager
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Test
import org.robolectric.shadows.ShadowSystemClock

/** The sheet about a new version comes up by itself, so it must know when it may. */
class AppUpdatePromptTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun leaveNothingBehind() {
        AppUpdateManager.pendingPromptUpdate = null
    }

    @Test
    fun itWaitsForTheUnlock() {
        lock()
        prompt()
        assertShown(0)
        AppLock.markUnlockedWithoutPrompt()
        rule.waitForIdle()
        assertShown(1)
    }

    /** The lock's cover lies above a sheet that was open before. Closing it would stop a running download without a word. */
    @Test
    fun onceOpenItStaysUnderTheLock() {
        AppLock.markUnlockedWithoutPrompt()
        prompt()
        assertShown(1)
        rule.runOnIdle { lock() }
        rule.waitForIdle()
        assertShown(1)
    }

    private fun prompt() {
        AppUpdateManager.pendingPromptUpdate =
            AppReleaseInfo(
                tagName = NEWER,
                versionName = "9.9.9",
                title = "Crux 9.9.9",
                changelog = "- Something new",
                releaseUrl = "https://example.org/release",
                apkUrl = null,
                apkSizeBytes = 0L,
            )
        rule.setContent { CruxTheme(darkTheme = false, dynamicColor = false) { AutoAppUpdatePrompt() } }
        rule.waitForIdle()
    }

    private fun assertShown(times: Int) =
        rule.onAllNodesWithText(context.getString(R.string.settings_update_available, NEWER)).assertCountEquals(times)

    /** The way the app itself locks: a check of the owner that was left open too long. */
    private fun lock() {
        AppLock.markUnlockedWithoutPrompt()
        check(SystemClock.elapsedRealtime() > 0 && AppLock.beginConfirmPrompt())
        ShadowSystemClock.advanceBy(Duration.ofMillis(APP_LOCK_GRACE_MS + 1))
        AppLock.onConfirmPromptFinished(success = false)
        assertFalse(AppLock.isUnlocked)
    }

    private companion object {
        const val NEWER = "v9.9.9"
    }
}
