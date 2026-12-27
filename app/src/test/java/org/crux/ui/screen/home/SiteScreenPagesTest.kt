package org.crux.ui.screen.home

import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.core.view.children
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.route.Route
import org.crux.ui.route.asNewVisit
import org.crux.ui.theme.CruxTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val POST = "https://www.reddit.com/r/pottery/comments/1abc2de/first_bowls/"
private const val NEXT_POST = "https://www.reddit.com/r/pottery/comments/9xyz8wv/second_try/"
private const val GOOGLE = "https://accounts.google.com/signin/oauth"

private data class SiteEntry(
    val url: String?,
    val forSignIn: Boolean = false,
) : NavKey

private data object Below : NavKey

private data object Cover : NavKey

/** A site's separate screen on a real back stack, with another screen laid over it and taken away again. */
@Config(qualifiers = PICTURE_SMALL_PHONE, shadows = [AnsweringWebView::class])
class SiteScreenPagesTest : ScreenPictureTest() {
    private val stack = mutableStateListOf<NavKey>()
    private val home = LiveWebPages()

    @Before
    fun unlock() = AppLock.markUnlockedWithoutPrompt()

    @After
    fun tidy() {
        AnsweringWebView.holdsText = false
        rule.runOnUiThread(home::destroy)
    }

    private fun open(first: NavKey) {
        stack += listOf(Below, first)
        rule.setContent {
            CompositionLocalProvider(LocalLiveWebPages provides home) {
                CruxTheme(darkTheme = false, dynamicColor = false) { Screens() }
            }
        }
        rule.waitForIdle()
    }

    @Composable
    private fun Screens() =
        NavDisplay(
            backStack = stack,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
            entryProvider =
                entryProvider {
                    entry<Below> { BasicText("under it") }
                    entry<Cover> { BasicText("over it") }
                    entry<SiteEntry> {
                        LiveWebScreen(siteName = LiveWebSite.Reddit.name, onBack = ::close, initialUrl = it.url, forSignIn = it.forSignIn)
                    }
                    entry<Route.LiveWeb> { LiveWebScreen(siteName = it.site, onBack = ::close, initialUrl = it.initialUrl) }
                },
        )

    private fun cover() = change { stack += Cover }

    private fun close() {
        stack.removeAt(stack.lastIndex)
    }

    private fun change(what: () -> Unit) {
        rule.runOnIdle(what)
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }

    private fun shownView(): WebView? = rule.runOnIdle { rule.activity.window.decorView.findWebView() }

    private fun View.findWebView(): WebView? =
        when (this) {
            is WebView -> this
            is ViewGroup -> children.firstNotNullOfOrNull { it.findWebView() }
            else -> null
        }

    private fun WebView.movesTo(url: String) {
        rule.runOnIdle { shadowOf(this).webViewClient.doUpdateVisitedHistory(this, url, false) }
        rule.waitForIdle()
    }

    private val WebView.isDestroyed: Boolean get() = shadowOf(this).wasDestroyCalled()

    @Test
    fun aPageOpenedFromALinkIsThereAsItWasWhenTheScreenOverItCloses() {
        open(SiteEntry(POST))
        val page = checkNotNull(shownView())
        page.movesTo(NEXT_POST)
        assertFalse(AnsweringWebView.of(page).isPaused)

        cover()
        assertNull("another screen is in front", shownView())
        assertFalse("and the page waits under it", page.isDestroyed)
        assertTrue("without running on", AnsweringWebView.of(page).isPaused)

        change(::close)
        assertSame("the same page, with its history and its draft", page, shownView())
        assertFalse(AnsweringWebView.of(page).isPaused)
        assertEquals("nothing is loaded again", listOf(POST), AnsweringWebView.of(page).loads)
        assertEquals(NEXT_POST, checkNotNull(liveWebPageOf(page)).currentUrl)
    }

    @Test
    fun aSettingChangedOnTheScreenOverItComesInOnTheWayBackAndKeepsThePlace() {
        open(SiteEntry(POST))
        val page = checkNotNull(shownView())
        page.movesTo(NEXT_POST)
        cover()
        LiveWebPrivacyStore.get(rule.activity).update { all ->
            all.updateSite(LiveWebSite.Reddit) { it.withTweak(SiteTweak.RedditTrending, on = false) }
        }
        change(::close)
        val fresh = checkNotNull(shownView())
        assertNotSame(page, fresh)
        assertTrue("the old one is gone", page.isDestroyed)
        assertEquals(listOf(NEXT_POST), AnsweringWebView.of(fresh).loads)
    }

    @Test
    fun aHalfWrittenReplyOutlivesTheSettingsScreenOverIt() {
        open(SiteEntry(POST))
        val page = checkNotNull(shownView())
        AnsweringWebView.holdsText = true
        cover()
        LiveWebPrivacyStore.get(rule.activity).update { all ->
            all.updateSite(LiveWebSite.Reddit) { it.withTweak(SiteTweak.RedditTrending, on = false) }
        }
        change(::close)
        assertSame(page, shownView())
    }

    @Test
    fun aPageWhoseProcessEndedComesBackWhereThePersonWas() {
        open(SiteEntry(POST))
        val page = checkNotNull(shownView())
        page.movesTo(NEXT_POST)
        rule.runOnIdle { shadowOf(page).webViewClient.onRenderProcessGone(page, MemoryTakenBack()) }
        rule.waitForIdle()
        val fresh = checkNotNull(shownView())
        assertNotSame(page, fresh)
        assertTrue(page.isDestroyed)
        assertEquals(listOf(NEXT_POST), AnsweringWebView.of(fresh).loads)
    }

    private class MemoryTakenBack : RenderProcessGoneDetail() {
        override fun didCrash() = false

        override fun rendererPriorityAtExit() = 0
    }

    @Test
    fun aPageOpenedFromALinkEndsWithItsScreen() {
        open(SiteEntry(POST))
        val page = checkNotNull(shownView())
        change(::close)
        assertTrue(page.isDestroyed)
    }

    @Test
    fun theSameLinkOpenedFromAScreenOverItOpensThatLink() {
        val link = Route.LiveWeb(LiveWebSite.Reddit.name, POST)
        open(link.asNewVisit(current = null))
        val page = checkNotNull(shownView())
        page.movesTo(NEXT_POST)
        cover()
        change { stack += link.asNewVisit(current = null) }
        val second = checkNotNull(shownView())
        assertNotSame("a visit of its own", page, second)
        assertEquals(listOf(POST), AnsweringWebView.of(second).loads)
        change(::close)
        change(::close)
        assertSame("and the first one is where the person left it", page, shownView())
        assertEquals(NEXT_POST, checkNotNull(liveWebPageOf(page)).currentUrl)
    }

    /** Crux keeps its back stack only as long as the activity lives, unlike the page of a covered visit. */
    @Test
    fun aCoveredPageEndsWithTheActivityThatShowedIt() {
        open(SiteEntry(POST))
        val page = checkNotNull(shownView())
        cover()
        rule.runOnUiThread(home::destroy)
        rule.activityRule.scenario.recreate()
        assertTrue("nobody can come back to it", page.isDestroyed)
    }

    @Test
    fun onlyTheNewestThreeCoveredLinkPagesStay() {
        val posts = (1..5).map { "https://www.reddit.com/r/pottery/comments/1abc2d$it/bowl_$it/" }
        open(SiteEntry(posts[0]))
        val pages = mutableListOf(checkNotNull(shownView()))
        pages[0].movesTo(NEXT_POST)
        posts.drop(1).forEach { post ->
            change { stack += SiteEntry(post) }
            pages += checkNotNull(shownView())
        }
        assertEquals(listOf(true, false, false, false, false), pages.map { it.isDestroyed })
        repeat(4) { change(::close) }
        val fresh = checkNotNull(shownView())
        assertNotSame(pages[0], fresh)
        assertEquals("it opens again where the person was", listOf(NEXT_POST), AnsweringWebView.of(fresh).loads)
    }

    @Test
    fun aCoveredPageWithAHalfWrittenReplyIsNeverLetGo() {
        AnsweringWebView.holdsText = true
        val posts = (1..5).map { "https://www.reddit.com/r/pottery/comments/1abc2d$it/bowl_$it/" }
        open(SiteEntry(posts[0]))
        val page = checkNotNull(shownView())
        posts.drop(1).forEach { post -> change { stack += SiteEntry(post) } }
        assertFalse(page.isDestroyed)
        repeat(4) { change(::close) }
        assertSame(page, shownView())
    }

    @Test
    fun aCoveredPageKeepsNoScreenAlive() {
        open(SiteEntry(POST))
        val page = checkNotNull(shownView())
        assertTrue("it talks to the screen in front", page.context.unwrapsTo(rule.activity))
        cover()
        assertFalse("and to none while it is covered", page.context.unwrapsTo(rule.activity))
        change(::close)
        assertTrue(page.context.unwrapsTo(rule.activity))
    }

    private fun Context.unwrapsTo(wanted: Context): Boolean =
        this === wanted || ((this as? ContextWrapper)?.baseContext?.unwrapsTo(wanted) ?: false)

    @Test
    fun aSignInHalfwayThroughIsNotTakenAwayByAScreenOverIt() {
        open(SiteEntry(url = null, forSignIn = true))
        val page = checkNotNull(shownView())
        page.movesTo(GOOGLE)
        rule.runOnIdle { shadowOf(page).pushEntryToHistory(GOOGLE) }
        val loads = AnsweringWebView.of(page).loads
        loads.clear()
        cover()
        change(::close)
        assertSame(page, shownView())
        assertEquals("the person is still at the other company's sign-in", emptyList<String>(), loads)

        change(::close)
        assertFalse("the page is the home tab's", page.isDestroyed)
        assertEquals("left for good, it goes back to the site", listOf(LiveWebSite.Reddit.startUrlForSession()), loads)
    }

    @Test
    fun theScreenNeverTakesTheHomeTabsPageOutOfAnotherPlace() {
        open(SiteEntry(url = null))
        val page = checkNotNull(shownView())
        val elsewhere = rule.runOnIdle { FrameLayout(rule.activity) }
        rule.runOnIdle {
            (page.parent as ViewGroup).removeView(page)
            elsewhere.addView(page)
        }
        change(::close)
        assertSame("the home tab has it already", elsewhere, page.parent)
        assertNotNull(liveWebPageOf(page))
    }
}
