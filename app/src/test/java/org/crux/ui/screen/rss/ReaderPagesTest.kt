package org.crux.ui.screen.rss

import android.app.Application
import android.content.Context
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pages mode in the reader: the note that explains it, and a screen that may go dark again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReaderPagesTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val prefs =
        ApplicationProvider
            .getApplicationContext<Context>()
            .getSharedPreferences("reader_pages_test", Context.MODE_PRIVATE)

    @Test
    fun theNoteIsShownOnce() {
        val hint = ReaderPageHint(prefs)
        assertTrue(hint.isDue)
        hint.seen()
        assertFalse(hint.isDue)
        assertFalse("and not when the next article is opened", ReaderPageHint(prefs).isDue)
    }

    @Test
    fun aTapOnTheNoteTurnsNoPage() {
        var turned = 0
        var dismissed = 0
        rule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { turned++ } }) {
                    ReaderPageHintNote(onDismiss = { dismissed++ })
                }
            }
        }
        rule.onNodeWithText(rule.activity.getString(R.string.reader_page_hint_body)).assertIsDisplayed().performClick()
        assertEquals(0, turned)
        assertEquals(0, dismissed)
        rule.onNodeWithText(rule.activity.getString(R.string.live_web_shared_store_note_dismiss)).performClick()
        assertEquals(1, dismissed)
        assertEquals(0, turned)
    }

    @Test
    fun theScreenGoesDarkOnceNobodyTurnsAPageForAWhile() {
        rule.mainClock.autoAdvance = false
        val view = View(rule.activity)
        val scroll = ScrollState(initial = 0)
        rule.setContent { KeepScreenOnWhileTurningPages(view, paged = true, scrollState = scroll) }
        rule.mainClock.advanceTimeByFrame()
        assertTrue(view.keepScreenOn)

        rule.mainClock.advanceTimeBy(READER_SCREEN_ON_MILLIS - 1_000)
        assertTrue("a slow page is still being read", view.keepScreenOn)
        rule.mainClock.advanceTimeBy(2_000)
        assertFalse("the phone was put down", view.keepScreenOn)
    }

    @Test
    fun scrollingNeverKeepsTheScreenOn() {
        val view = View(rule.activity).apply { keepScreenOn = true }
        var isShown by mutableStateOf(true)
        rule.setContent {
            if (isShown) KeepScreenOnWhileTurningPages(view, paged = false, scrollState = ScrollState(initial = 0))
        }
        rule.waitForIdle()
        assertFalse(view.keepScreenOn)
        view.keepScreenOn = true
        isShown = false
        rule.waitForIdle()
        assertFalse("leaving the article hands the screen back", view.keepScreenOn)
    }
}
