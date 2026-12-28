package org.crux.ui.picture

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.crux.R
import org.crux.data.ai.scribe.PostTestArticles
import org.crux.ui.component.TopLevelBackStack
import org.crux.ui.route.Route
import org.crux.ui.route.Router
import org.crux.ui.screen.status.action.PostRequest
import org.crux.ui.screen.status.action.PostRequests
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

/** The post sheet among the other screens: what opens above it must give it back as it was. */
class PostSheetNavigationTest : ScreenPictureTest() {
    private val stack = TopLevelBackStack<Route>(Route.Settings.About)

    private fun string(id: Int) = rule.activity.getString(id)

    private var site: Route.LiveShare? = null

    /** A site's own page cannot be drawn in a test, so another full screen takes its place. */
    private fun open(route: Route) {
        site = route as? Route.LiveShare ?: site
        stack.add(if (route is Route.LiveShare) Route.Settings.Storage else route)
    }

    private fun showWithOwnWords() {
        val key = PostRequests.put(PostRequest(PostTestArticles.river))
        stack.add(Route.Status.PostFromArticle(key))
        picture("post-sheet-in-app") {
            Router(backStack = stack.backStack, navigate = ::open, onBack = stack::removeLast, openDrawer = {})
        }
        rule.waitUntil(timeoutMillis = 20_000) {
            rule.onAllNodes(hasContentDescription("Slide 1", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText(string(R.string.post_own_view_label)).performScrollTo().performTextInput(OWN)
        rule.onNodeWithText(string(R.string.post_more_ways)).performScrollTo().performClick()
    }

    private fun assertTheSheetIsBack() {
        rule.waitUntil(timeoutMillis = 20_000) {
            rule.onAllNodes(hasText("$OWN\n\n", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("nobody asked for it to close", 0, rule.onAllNodes(hasText(string(R.string.post_close_title))).fetchSemanticsNodes().size)
    }

    @Test
    fun backFromTheComposerGivesTheSheetBack() {
        showWithOwnWords()
        rule.onNodeWithText(string(R.string.post_open_composer_text_only)).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(3, stack.backStack.size)
        rule.runOnUiThread { stack.removeLast() }
        rule.waitForIdle()
        assertTheSheetIsBack()
    }

    /** The composer closes and a site opens in one step, while the post sheet is below both. */
    @Test
    @Config(qualifiers = "w1000dp-h1400dp-xhdpi")
    fun goingOnFromTheComposerAsksNothingEither() {
        showWithOwnWords()
        rule.onNodeWithText(string(R.string.post_open_composer_text_only)).performScrollTo().performClick()
        rule.waitForIdle()
        rule.runOnUiThread {
            stack.removeLast()
            stack.add(Route.Settings.Storage)
        }
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodes(hasText(string(R.string.post_close_title))).fetchSemanticsNodes().size)
        rule.runOnUiThread { stack.removeLast() }
        rule.waitForIdle()
        assertTheSheetIsBack()
    }

    /** On a large screen, because the way a phone moves between pages needs a part of Android that tests do not have. */
    @Test
    @Config(qualifiers = "w1000dp-h1400dp-xhdpi")
    fun aSiteOpensAboveWithoutAQuestionAndGivesTheSheetBack() {
        showWithOwnWords()
        rule.onNodeWithText(string(R.string.post_with_pictures)).performScrollTo().performClick()
        rule.onNodeWithText("Mastodon").performScrollTo().performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.post_sites_open_one, "Mastodon")).performScrollTo().performClick()
        rule.waitWhileTheAppWorks(timeoutMillis = 20_000) { stack.backStack.last() == Route.Settings.Storage }
        rule.waitForIdle()
        assertEquals(listOf("Mastodon"), site?.sites)
        assertEquals(0, rule.onAllNodes(hasText(string(R.string.post_close_title))).fetchSemanticsNodes().size)
        rule.runOnUiThread { stack.removeLast() }
        rule.waitForIdle()
        assertTheSheetIsBack()
    }

    private companion object {
        const val OWN = "I grew up on that river."
    }
}
