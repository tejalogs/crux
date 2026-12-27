package org.crux.ui.screen.home.calm

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.children
import org.crux.R
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.picture.savePicture
import org.crux.ui.screen.home.LiveWebPages
import org.crux.ui.screen.home.LiveWebScreen
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.LocalLiveWebPages
import org.crux.ui.theme.CruxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val LINKED_POST = "https://www.reddit.com/r/pottery/comments/1abc2de/first_bowls_out_of_the_kiln/"
private const val COMMUNITY = "https://www.reddit.com/r/pottery/"

/** The gate on a real separate screen of a site, opened for a link as a tap on one does. */
@Config(qualifiers = PICTURE_SMALL_PHONE)
class CalmSiteScreenTest : ScreenPictureTest() {
    private var left = 0

    /** As it is once the person has opened the app: a locked app counts as not in front. */
    @Before
    fun unlock() = AppLock.markUnlockedWithoutPrompt()

    private fun openLink() {
        rule.setContent {
            CompositionLocalProvider(LocalLiveWebPages provides LiveWebPages()) {
                CruxTheme(darkTheme = false, dynamicColor = false) {
                    LiveWebScreen(
                        siteName = LiveWebSite.Reddit.name,
                        onBack = { left++ },
                        initialUrl = LINKED_POST,
                        onNavigate = {},
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private fun webView(): WebView = checkNotNull(rule.runOnIdle { rule.activity.window.decorView.findWebView() })

    private fun View.findWebView(): WebView? =
        when (this) {
            is WebView -> this
            is ViewGroup -> children.firstNotNullOfOrNull { it.findWebView() }
            else -> null
        }

    /** The person taps something on the page, and the site goes on to [url] without a load of its own. */
    private fun WebView.tapThrough(url: String) {
        rule.onRoot().performTouchInput {
            down(center)
            up()
        }
        rule.runOnIdle {
            // Where the person came from, then where they went.
            listOf(LINKED_POST, url).forEach(shadowOf(this)::pushEntryToHistory)
            shadowOf(this).webViewClient.doUpdateVisitedHistory(this, url, false)
        }
        rule.waitForIdle()
    }

    @Test
    fun aLinkedPostOpensAtOnceAndTheFeedAfterItWaits() {
        openLink()
        rule.onNodeWithText("Not now").assertDoesNotExist()
        webView().tapThrough(COMMUNITY)
        rule.onNodeWithText("Not now").assertExists()
        rule.savePicture("calm-on-site-screen")
    }

    @Test
    fun backUnderAPauseLeavesTheScreenAndNotTheHiddenPage() {
        openLink()
        val page = webView()
        page.tapThrough(COMMUNITY)
        assertTrue("the page could go back", page.canGoBack())
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(1, left)
        assertEquals("the page behind stays where it was", 0, shadowOf(page).goBackInvocations)
    }

    @Test
    fun theArrowUnderAPauseLeavesTheScreenAndNotTheHiddenPage() {
        openLink()
        val page = webView()
        page.tapThrough(COMMUNITY)
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.navigate_back)).performClick()
        rule.waitForIdle()
        assertEquals(1, left)
        assertEquals("the page behind stays where it was", 0, shadowOf(page).goBackInvocations)
    }
}
