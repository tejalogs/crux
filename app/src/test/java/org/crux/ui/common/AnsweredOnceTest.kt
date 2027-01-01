package org.crux.ui.common

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.crux.widget.WidgetTap
import org.crux.widget.toIntent
import org.crux.widget.widgetTapFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What started Crux opens one time, however often Android hands the same intent over. */
@RunWith(RobolectricTestRunner::class)
class AnsweredOnceTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun tap() = WidgetTap.Story("a").toIntent(context)

    @Test
    fun theSameScreenDrawnAgainOpensNothingAgain() {
        val opened = mutableListOf<WidgetTap?>()
        var isShown by mutableStateOf(true)
        val own = rule.activity.intent
        rule.runOnUiThread { rule.activity.intent = tap() }
        rule.setContent { if (isShown) OnNewIntent(withOnCreateIntent = true) { opened += widgetTapFrom(it) } }
        rule.waitForIdle()
        isShown = false
        rule.waitForIdle()
        isShown = true
        rule.waitForIdle()
        // The rule knows its activity by the intent, and waits for ever for one that has another.
        rule.runOnUiThread { rule.activity.intent = own }
        assertEquals(listOf<WidgetTap?>(WidgetTap.Story("a")), opened)
    }

    @Test
    fun aProcessThatWasEndedDoesNotOpenItAgain() {
        val saved = Bundle()
        val answered = tap()
        answered.markIfAnsweredBefore(null)
        assertFalse("the first start is news", answered.isAnswered)
        answered.saveAnswered(saved)
        val unanswered = tap().apply { markIfAnsweredBefore(saved) }
        assertFalse("nobody had answered it, for example under the app lock", unanswered.isAnswered)

        Intent(answered).putExtra("org.crux.extra.INTENT_HANDLED", true).saveAnswered(saved)
        assertTrue(tap().apply { markIfAnsweredBefore(saved) }.isAnswered)
    }

    @Test
    fun theListOfRecentAppsDoesNotOpenItAgain() {
        val fromRecents = tap().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertTrue(fromRecents.apply { markIfAnsweredBefore(null) }.isAnswered)
    }
}
