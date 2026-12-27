package org.crux.ui.screen.home.calm

import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.children
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.screen.home.LiveWebPages
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.LiveWebTab
import org.crux.ui.screen.home.LocalLiveWebPages
import org.crux.ui.screen.home.SiteExits
import org.crux.ui.screen.home.messagesUrl
import org.crux.ui.theme.CruxTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

private const val FEED = "https://www.reddit.com/new/"
private const val POST = "https://www.reddit.com/r/pottery/comments/1abc2de/first_bowls_out_of_the_kiln/"
private const val PROFILE = "https://mastodon.social/@some_potter"

/** The stops on real site tabs: one alone, and two side by side as in deck mode. */
class CalmSiteTabTest : ScreenPictureTest() {
    @Before
    fun unlock() = AppLock.markUnlockedWithoutPrompt()

    @After
    fun signOut() = CookieManager.getInstance().removeAllCookies(null)

    private fun show(content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalLiveWebPages provides LiveWebPages()) {
                CruxTheme(darkTheme = false, dynamicColor = false) { content() }
            }
        }
        rule.waitForIdle()
    }

    /** The two columns the way DeckTimelineScreen shows them. */
    private fun showDeck() =
        show {
            Row {
                listOf(LiveWebSite.Reddit, LiveWebSite.Mastodon).forEach { site ->
                    Box(Modifier.weight(1f)) {
                        LiveWebTab(
                            site = site,
                            isCurrentlyVisible = true,
                            contentPadding = PaddingValues(),
                            exits = SiteExits(leave = { false }, openRoute = {}, takesBack = false),
                        )
                    }
                }
            }
        }

    private fun View.webViews(): List<WebView> =
        when (this) {
            is WebView -> listOf(this)
            is ViewGroup -> children.toList().flatMap { it.webViews() }
            else -> emptyList()
        }

    /** The person goes from [from] on to [to], so the page can go back. */
    private fun WebView.goOn(
        from: String,
        to: String,
    ) {
        rule.runOnIdle {
            listOf(from, to).forEach(shadowOf(this)::pushEntryToHistory)
            shadowOf(this).webViewClient.doUpdateVisitedHistory(this, to, false)
        }
        rule.waitForIdle()
    }

    private fun letPass(seconds: Int) {
        repeat(seconds) {
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
            rule.mainClock.advanceTimeBy(1_000)
        }
        rule.waitForIdle()
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    @Test
    fun aStopInOneColumnLeavesBackToTheColumnBesideIt() {
        showDeck()
        val (reddit, mastodon) = rule.runOnIdle { rule.activity.window.decorView.webViews() }
        reddit.goOn(FEED, POST)
        mastodon.goOn("https://mastodon.social/home", PROFILE)
        rule.onNodeWithText("Open Mastodon").assertExists()

        back()
        assertEquals("Back is for the post", 1, shadowOf(reddit).goBackInvocations)
        rule.onNodeWithText("Mastodon is closed").assertDoesNotExist()

        rule.onAllNodesWithText("Not now")[0].performClick()
        letPass(seconds = 1)
        rule.onNodeWithText("Mastodon is closed").assertExists()
        reddit.goOn(FEED, POST)
        back()
        assertEquals(2, shadowOf(reddit).goBackInvocations)
        assertEquals("the page behind stays where it was", 0, shadowOf(mastodon).goBackInvocations)
        assertFalse("Crux stays open", shadowOf(rule.activity).isTaskMovedToBack)
    }

    private fun showTab(site: LiveWebSite) =
        show { LiveWebTab(site, isCurrentlyVisible = true, contentPadding = PaddingValues(), exits = SiteExits(leave = { true }, openRoute = {})) }

    private fun offersMessages(site: LiveWebSite) {
        site.cookieDomains.flatMap { listOf("https://$it/", "https://www.$it/") }.forEach { address ->
            CookieManager.getInstance().setCookie(address, "${site.sessionCookies.first()}=made-up")
        }
        showTab(site)
        letPass(seconds = 1)
        rule.onNodeWithText("Go to messages").performClick()
        rule.waitForIdle()
        val page = rule.runOnIdle { rule.activity.window.decorView.webViews().single() }
        assertEquals(site.messagesUrl, shadowOf(page).lastLoadedUrl)
    }

    @Test
    fun redditsPauseHasTheWayToItsChats() = offersMessages(LiveWebSite.Reddit)

    @Test
    fun mastodonsPauseHasTheWayToPrivateMentions() = offersMessages(LiveWebSite.Mastodon)

    @Test
    fun signedOutThereAreNoMessagesToGoTo() {
        showTab(LiveWebSite.Reddit)
        rule.onNodeWithText("Not now").assertExists()
        rule.onAllNodesWithText("Go to messages").assertCountEquals(0)
    }
}
