package org.crux.ui.screen.rss

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.rss.CuratedRssDirectory
import org.crux.rss.RssFeed
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.picture.savePicture
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The suggested feeds in the add-feed sheet, drawn and tapped. */
class RssCuratedSourcesPicturesTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val history = CuratedRssDirectory.categories.single { it.name == "History" }
    private val followed = mutableStateOf<List<RssFeed>>(emptyList())

    @Test
    fun oneTapFollowsATopicAndSaysHowMany() {
        show("rss-suggested")
        pick(history.name)
        followAll().performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertSays(quantity(R.plurals.ux_rss_topic_added, 3))
        assertEquals(history.feeds.map { it.url }, followed.value.map { it.url })
        button(R.string.ux_rss_feed_added_named, history.feeds.first().title).assertIsNotEnabled()
        rule.savePicture("rss-suggested-followed")
    }

    @Test
    fun withoutAConnectionTheFeedsAreKeptAndTheReaderIsTold() {
        show("rss-suggested-before-offline", lastError = "unreachable")
        pick(history.name)
        followAll().performScrollTo().performClick()
        assertSays(quantity(R.plurals.ux_rss_topic_added, 3))
        assertSays(R.string.ux_rss_topic_no_articles_yet)
        rule.savePicture("rss-suggested-offline")
    }

    @Test
    fun aTopicFollowedInPartOffersTheRest() {
        followed.value = listOf(feed(1, history.feeds.first(), lastError = null))
        show("rss-suggested-part")
        pick(history.name)
        assertSays(quantity(R.plurals.ux_rss_topic_follow_rest, 2))
    }

    @Test
    fun aTopicFollowedBeforeSaysSo() {
        followed.value = history.feeds.mapIndexed { index, from -> feed(index + 1L, from, lastError = null) }
        show("rss-suggested-all-followed")
        pick(history.name)
        assertSays(R.string.ux_rss_topic_all_followed, 3)
        followAll().assertDoesNotExist()
    }

    @Test
    fun everyAddButtonNamesItsFeed() {
        show("rss-suggested-names")
        pick(history.name)
        history.feeds.forEach { button(R.string.ux_rss_feed_add_named, it.title).assertExists() }
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun smallPhoneWithLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        show("rss-suggested-small-large")
        assertSays(R.string.ux_rss_suggested_title)
    }

    @Test
    fun dark() {
        show("rss-suggested-dark", dark = true)
        assertSays(R.string.ux_rss_suggested_title)
    }

    private fun show(
        name: String,
        lastError: String? = null,
        dark: Boolean = false,
    ) = picture(name, dark) {
        Box(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            RssCuratedSourcesSection(
                feeds = followed.value,
                onQuickAdd = {},
                onFillUrl = {},
                onFollowTopic = { topic ->
                    followTopic(topic, { followed.value.map { it.url } }) {
                        val id = followed.value.size + 1L
                        followed.value = followed.value + feed(id, it, lastError)
                        id
                    }
                },
            )
        }
    }

    private fun feed(
        id: Long,
        from: CuratedRssDirectory.CuratedFeed,
        lastError: String?,
    ) = RssFeed(id = id, url = from.url, title = from.title, lastError = lastError)

    private fun pick(topic: String) {
        rule.onNode(hasText(topic) and hasClickAction()).performScrollTo().performClick()
        rule.waitForIdle()
    }

    private fun followAll() =
        rule.onNode(hasText(context.getString(R.string.ux_rss_topic_follow_all, history.feeds.size)) and hasClickAction())

    private fun button(
        text: Int,
        title: String,
    ) = rule.onNode(hasContentDescription(context.getString(text, title)) and hasClickAction())

    private fun quantity(
        plural: Int,
        count: Int,
    ) = context.resources.getQuantityString(plural, count, count)
}
