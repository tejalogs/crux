package org.crux.ui.screen.home.calm

import android.app.Application
import android.view.View
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.mediaFreezeScripts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CalmPageHoldTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val page by lazy { WebView(RuntimeEnvironment.getApplication()) }
    private var hold by mutableStateOf(CalmHold.None)

    private val script get() = shadowOf(page).lastEvaluatedJavascript

    @Test
    fun nothingTouchesAPageThatIsNotHeld() {
        rule.setContent { CalmPageHold(page, hold) }
        rule.waitForIdle()
        assertNull(script)
    }

    @Test
    fun aHeldPageIsSilentAndOutOfReachAndThenAsItWas() {
        rule.setContent { CalmPageHold(page, hold) }
        hold = CalmHold.Still
        rule.waitForIdle()
        assertEquals(mediaFreezeScripts().first(), script)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, page.importantForAccessibility)
        hold = CalmHold.None
        rule.waitForIdle()
        assertEquals(mediaFreezeScripts().last(), script)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES, page.importantForAccessibility)
        assertNull("holding never loads anything", shadowOf(page).lastLoadedUrl)
        assertEquals(0, shadowOf(page).reloadInvocations)
    }

    @Test
    fun aKeyboardCannotWanderIntoAHeldPage() {
        page.isFocusableInTouchMode = true
        rule.setContent { CalmPageHold(page, hold) }
        hold = CalmHold.Quiet
        rule.waitForIdle()
        assertFalse(page.isFocusable)
        hold = CalmHold.None
        rule.waitForIdle()
        assertTrue(page.isFocusable)
        assertTrue("a tap gives the page the focus again", page.isFocusableInTouchMode)
    }

    /** While one gives way to the other, a tab and a separate screen can both show the same page. */
    @Test
    fun aPageIsHeldUntilTheLastOfTwoScreensLetsGo() {
        var tab by mutableStateOf(CalmHold.Quiet)
        rule.setContent {
            CalmPageHold(page, tab)
            CalmPageHold(page, hold)
        }
        hold = CalmHold.Quiet
        rule.waitForIdle()
        tab = CalmHold.None
        rule.waitForIdle()
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, page.importantForAccessibility)
        assertEquals("still silent", mediaFreezeScripts().first(), script)
        hold = CalmHold.None
        rule.waitForIdle()
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES, page.importantForAccessibility)
        assertEquals(mediaFreezeScripts().last(), script)
    }

    @Test
    fun aHoldThatOnlyChangesItsKindIsNoSecondHold() {
        rule.setContent { CalmPageHold(page, hold) }
        listOf(CalmHold.Quiet, CalmHold.Still, CalmHold.Quiet, CalmHold.None).forEach {
            hold = it
            rule.waitForIdle()
        }
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES, page.importantForAccessibility)
    }

    @Test
    fun aPauseLetsThePageLoadAndACoverStopsIt() {
        assertEquals(CalmHold.None, holdFor(null))
        assertEquals(CalmHold.Quiet, holdFor(CalmStop.Pause(6)))
        assertEquals(CalmHold.Quiet, holdFor(CalmStop.FeedEnd(30)))
        assertEquals(CalmHold.Quiet, holdFor(CalmStop.CaughtUp))
        listOf(CalmStop.Rest, CalmStop.Night(1), CalmStop.DailyLimit(1, 1), CalmStop.CheckIn(1, listOf(LiveWebSite.X)))
            .forEach { assertEquals("$it", CalmHold.Still, holdFor(it)) }
    }
}
