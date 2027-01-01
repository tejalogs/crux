package org.crux.ui.picture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.rss.DigestReason
import org.crux.rss.DigestReasonKind
import org.crux.rss.RssArticle
import org.crux.rss.RssFeedDisplayMode
import org.crux.ui.screen.rss.RssDigestBanner
import org.crux.ui.screen.rss.RssNoDigestNote
import org.crux.ui.screen.rss.RssStoryCard
import org.crux.ui.screen.rss.StoryCardActions
import org.crux.ui.screen.rss.StoryCardState
import org.crux.ui.screen.rss.words
import org.junit.Test
import org.robolectric.annotation.Config

/** Why each story was picked, as the cards say it, and what is said when there is nothing to pick. */
class DigestReasonPicturesTest : ScreenPictureTest() {
    @Test fun reasons() = draw("feed-reasons")

    @Test fun reasonsDark() = draw("feed-reasons-dark", dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE, fontScale = 1.5f)
    fun reasonsSmallLargeText() = draw("feed-reasons-small-large")

    @Test
    fun nothingPicked() {
        picture("feed-nothing-picked") {
            Page {
                RssNoDigestNote(modifier = SIDES)
                Card("Letters from a lighthouse", null)
            }
        }
        assertSays(R.string.feed_digest_none)
    }

    private fun draw(
        name: String,
        dark: Boolean = false,
    ) {
        picture(name, dark) {
            Page {
                RssDigestBanner(storyCount = 3, readCount = 0, explainsThumbs = false, onPickOthers = {}, modifier = SIDES, hasNoOthers = true)
                Card("Court bans night ferries in the old harbour", DigestReason(DigestReasonKind.ALSO_IN, listOf("Coast Paper", "Field Notes", "Daily Mast")))
                Card("How rivers remember their old paths", DigestReason(DigestReasonKind.LONG_AND_RARE, count = 30))
                Card("Letters from a lighthouse", DigestReason(DigestReasonKind.READ_FROM_FEED, count = 4))
            }
        }
        assertSays(R.string.feed_digest_no_others)
        assertSays("Also in Coast Paper, Field Notes and 1 more")
        assertSays("Long read from a feed that posts monthly")
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) =
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }

    @Composable
    private fun Card(
        title: String,
        reason: DigestReason?,
    ) = RssStoryCard(
        story =
            StoryCardState(
                article =
                    RssArticle(
                        id = title, feedId = 1, feedTitle = "Harbour News", feedIconUrl = null, feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
                        title = title, link = "https://example.org", snippet = "A short sample summary for the card.",
                        publishedAt = System.currentTimeMillis() - 3_600_000L, wordCount = 1_800,
                    ),
                isPick = reason != null,
                reason = reason?.words(),
            ),
        onClick = {},
        actions = StoryCardActions({}, {}, {}, {}, {}),
        modifier = SIDES,
    )

    private companion object {
        val SIDES = Modifier.padding(horizontal = 16.dp)
    }
}
