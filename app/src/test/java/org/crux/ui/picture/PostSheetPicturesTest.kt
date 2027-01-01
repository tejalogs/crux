package org.crux.ui.picture

import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.data.ai.scribe.PostBrief
import org.crux.data.ai.scribe.PostSource
import org.crux.data.ai.scribe.PostTestArticles
import org.crux.ui.component.SheetDismissGuard
import org.crux.ui.route.Route
import org.crux.ui.screen.rss.PostFromArticleCard
import org.crux.ui.screen.status.action.PostFromArticle
import org.crux.ui.screen.status.action.PostRequest
import org.crux.ui.screen.status.action.PostTextGone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowToast

/** The sheet that makes a post and slides, and the way to it at the end of an article. */
class PostSheetPicturesTest : ScreenPictureTest() {
    private var opened = emptyList<Route>()
    private var recorded = emptyList<String>()
    private var closed = 0

    private fun string(id: Int) = rule.activity.getString(id)

    private fun tap(id: Int) = rule.onNodeWithText(string(id)).performScrollTo().performClick()

    private val guard = SheetDismissGuard()

    private fun show(
        name: String,
        dark: Boolean = false,
        source: PostSource = PostTestArticles.river,
        shorten: (suspend (PostBrief) -> PostBrief?)? = null,
    ) {
        picture(name, dark) {
            // The colour the real sheet gives to what is on it.
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                PostFromArticle(
                    request = PostRequest(source, feedLink = "https://feed.example/1"),
                    shorten = shorten,
                    recordPosted = { recorded = recorded + it },
                    navigate = { opened = opened + it },
                    onBack = { closed++ },
                    dismissGuard = guard,
                )
            }
        }
    }

    private fun waitForSlides() {
        val slide = hasContentDescription(rule.activity.getString(R.string.post_slide_described, 1, 0, "").substringBefore(" of"), substring = true)
        rule.waitUntil(timeoutMillis = 20_000) { rule.onAllNodes(slide).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The picture again, now that everything slow is on the screen. */
    private fun ready(name: String) {
        waitForSlides()
        rule.savePicture(name)
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun wholeSheet() {
        show("post-sheet", shorten = { it })
        ready("post-sheet")
        assertSays(R.string.post_sheet_title)
        assertSays(PostTestArticles.river.title)
        assertSays("lost 40 percent of its salmon")
        assertSays(R.string.post_share_with_pictures)
        assertSays(R.string.post_shorten)
        tap(R.string.post_slides_change)
        tap(R.string.post_more_ways)
        ready("post-sheet-open")
        assertSays(R.string.post_slides_name)
        assertSays(R.string.post_open_composer_text_only)
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun wholeSheetDark() {
        show("post-sheet-dark", dark = true)
        ready("post-sheet-dark")
        assertSays(R.string.post_slides_title)
    }

    @Test
    fun firstLook() {
        show("post-sheet-first-look")
        waitForSlides()
        rule.savePicture("post-sheet-first-look")
        assertSays(R.string.post_own_view_label)
        rule.onNodeWithText(string(R.string.post_share_with_pictures)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun firstLookOnASmallPhone() {
        show("post-sheet-first-look-small")
        ready("post-sheet-first-look-small")
        rule.onNodeWithText(string(R.string.post_share_with_pictures)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h3400dp-xhdpi", fontScale = 1.6f)
    fun smallPhoneLargeText() {
        show("post-sheet-small-large", shorten = { it })
        ready("post-sheet-small-large")
        rule.savePicture("post-sheet-small-large-folded")
        tap(R.string.post_slides_change)
        tap(R.string.post_slide_edit)
        tap(R.string.post_more_ways)
        rule.onNodeWithText("LinkedIn").performScrollTo().performClick()
        ready("post-sheet-small-large")
        assertSays(R.string.post_sites_open_one, "LinkedIn")
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun quote() {
        show("post-sheet-quote")
        waitForSlides()
        tap(R.string.post_kind_quote)
        rule.onNodeWithText(string(R.string.post_kind_quote)).assertIsSelected()
        ready("post-sheet-quote")
        assertSays("Mara Lindqvist")
        assertSays("We counted fish every morning")
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun almostNoText() {
        val source = PostSource("What is a careful risk?", "", siteName = "Slow Pages", url = "https://slowpages.example/risk")
        show("post-sheet-little", source = source)
        rule.waitUntil(timeoutMillis = 20_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasText(string(R.string.post_slides_too_little))).fetchSemanticsNodes().isNotEmpty()
        }
        rule.savePicture("post-sheet-little")
        assertSays("https://slowpages.example/risk")
        assertSays(R.string.post_share)
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun aSocialPost() {
        show("post-sheet-social", source = PostTestArticles.socialPost)
        ready("post-sheet-social")
        assertSays(R.string.post_sheet_title_saved)
        assertSays("Rosa Keller")
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun aSlideWithTooMuchText() {
        show("post-sheet-too-long")
        waitForSlides()
        rule.onNodeWithContentDescriptionOf(R.string.post_slide_next).performClick()
        tap(R.string.post_slides_change)
        tap(R.string.post_slide_edit)
        val long = "The old boats lay on the sand behind the harbour wall all winter long, and nobody went to look at them. ".repeat(6).trim()
        rule.onNodeWithText(string(R.string.post_slide_text)).performTextReplacement(long)
        rule.waitUntil(timeoutMillis = 20_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasText(string(R.string.post_slide_too_long_shareable))).fetchSemanticsNodes().isNotEmpty()
        }
        ready("post-sheet-too-long")
        assertSays(R.string.post_slide_too_long_reminder, 2)
        assertSays(R.string.post_slides_undo_all)
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun shortenedLinesCanBeTakenBack() {
        show("post-sheet-shortened", shorten = { brief -> brief.copy(points = brief.points.map { it.copy(shown = "The dam cost the river its salmon.") }) })
        waitForSlides()
        tap(R.string.post_shorten)
        rule.waitForIdle()
        ready("post-sheet-shortened")
        assertSays("lines made shorter")
        tap(R.string.post_shorten_undo)
        assertSays("lost 40 percent of its salmon")
    }

    @Test
    fun ownWordsAreAskedAboutBeforeClosing() {
        show("post-sheet-own-words")
        waitForSlides()
        rule.onNodeWithText(string(R.string.post_own_view_label)).performScrollTo().performTextInput("I grew up on that river.")
        assertSays("I grew up on that river.\n\n")
        rule.onNodeWithContentDescriptionOf(R.string.post_close).performScrollTo().performClick()
        rule.savePicture("post-sheet-close")
        assertSays(R.string.post_close_title)
        assertEquals(0, closed)
    }

    @Test
    fun aCopiedPostIsOnTheClipboardAndTheDigestHearsOfIt() {
        show("post-sheet-copied")
        waitForSlides()
        tap(R.string.post_copy)
        rule.waitForIdle()
        val clip = rule.activity.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text
        assertTrue(clip.contains(PostTestArticles.river.url))
        assertSays(R.string.post_copied)
        assertEquals(listOf("https://feed.example/1"), recorded)
    }

    @Test
    fun theComposerOpensAboveAndTheSheetStays() {
        show("post-sheet-composer")
        waitForSlides()
        rule.onNodeWithText(string(R.string.post_own_view_label)).performScrollTo().performTextInput("I grew up on that river.")
        rule.waitForIdle()
        assertTrue(guard.needsConfirm)
        tap(R.string.post_more_ways)
        repeat(2) { tap(R.string.post_open_composer_text_only) }
        rule.waitForIdle()
        // The back stack takes the same route once, so a double tap opens one composer.
        assertEquals(1, opened.distinct().size)
        assertTrue((opened.first() as Route.CruxCompose).initialText.startsWith("I grew up on that river."))
        assertEquals("the sheet stays below", 0, closed)
        assertFalse("nothing is lost, so nothing is asked", guard.needsConfirm)
    }

    @Test
    fun slidesThatCannotBeSavedKeepTheSheet() {
        ShadowContentResolver.registerProviderInternal("media", FullGallery())
        show("post-sheet-full-phone")
        waitForSlides()
        tap(R.string.post_more_ways)
        rule.onNodeWithText("LinkedIn").performScrollTo().performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.post_sites_open_one, "LinkedIn")).performScrollTo().performClick()
        rule.waitWhileTheAppWorks(timeoutMillis = 20_000) { ShadowToast.getTextOfLatestToast() == string(R.string.post_pictures_not_saved) }
        assertEquals(emptyList<Route>(), opened)
        assertEquals(0, closed)
    }

    /** A phone without room: the gallery takes no picture. */
    private class FullGallery : ContentProvider() {
        override fun onCreate() = true

        override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0

        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    }

    @Test
    fun aLongPostSaysWhichSiteCannotTakeIt() {
        show("post-sheet-long-for-x")
        waitForSlides()
        rule.onNodeWithText(string(R.string.post_own_view_label)).performScrollTo().performTextInput("I grew up on that river. ".repeat(12))
        tap(R.string.post_length_long)
        tap(R.string.post_more_ways)
        rule.onNodeWithText("X").performScrollTo().performClick()
        assertSays("X takes up to 280 characters.")
    }

    @Test
    fun chosenSitesGetTheTextAndTheLinkOnce() {
        show("post-sheet-sites")
        waitForSlides()
        tap(R.string.post_with_pictures)
        tap(R.string.post_more_ways)
        rule.onNodeWithText("LinkedIn").performScrollTo().performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.post_sites_open_one, "LinkedIn")).performScrollTo().performClick()
        rule.waitForIdle()
        val share = opened.single() as Route.LiveShare
        assertEquals(listOf("LinkedIn"), share.sites)
        assertEquals(PostTestArticles.river.url, share.url)
        assertTrue("the link is not in the text as well", share.url !in share.text)
        assertEquals(false, share.slidesSaved)
    }

    @Test
    fun theTextIsGone() {
        picture("post-gone") { PostTextGone("The quiet harbour", "https://coast.example/harbour", { opened = opened + it }, { closed++ }) }
        tap(R.string.post_gone_open_article)
        assertEquals(listOf(Route.Rss.Detail(url = "https://coast.example/harbour", title = "The quiet harbour")), opened)
        assertEquals(1, closed)
    }

    @Test fun articleEnd() = drawArticleEnd("article-end")

    @Test fun articleEndDark() = drawArticleEnd("article-end-dark", dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE, fontScale = 1.6f)
    fun articleEndSmallLargeText() = drawArticleEnd("article-end-small-large")

    private fun drawArticleEnd(
        name: String,
        dark: Boolean = false,
    ) {
        picture(name, dark) { ArticleEnd() }
        assertSays(R.string.rss_create_post_title)
    }

    @Composable
    private fun ArticleEnd() =
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("They walked along the bank for a while and talked about supper.", style = MaterialTheme.typography.bodyLarge)
                Text("Nobody was in a hurry to go back inside.", style = MaterialTheme.typography.bodyLarge)
                PostFromArticleCard(onClick = {})
            }
        }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onNodeWithContentDescriptionOf(id: Int) =
        onNode(hasContentDescription(string(id)))
}
