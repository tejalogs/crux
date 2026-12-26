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
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.MagnifyingGlass
import org.crux.R
import org.crux.data.model.appearance.GlobalAppearance
import org.crux.rss.RssArticle
import org.crux.rss.RssFeed
import org.crux.rss.RssFeedDisplayMode
import org.crux.rss.RssSignalType
import org.crux.ui.screen.rss.FeedEnd
import org.crux.ui.screen.rss.FeedFilterChip
import org.crux.ui.screen.rss.FeedMenuEntry
import org.crux.ui.screen.rss.FeedPickerList
import org.crux.ui.screen.rss.RssDigestBanner
import org.crux.ui.screen.rss.RssEmptyNote
import org.crux.ui.screen.rss.RssFeedEndNote
import org.crux.ui.screen.rss.RssFeedView
import org.crux.ui.screen.rss.RssSearchRow
import org.crux.ui.screen.rss.RssStoryCard
import org.crux.ui.screen.rss.RssViewChips
import org.crux.ui.screen.rss.StoryCardActions
import org.crux.ui.screen.rss.StoryCardState
import org.junit.Test
import org.robolectric.annotation.Config

/** The story list in Crux's own colours: new and read stories, the end of the list, and the empty list. */
class HomeFeedPicturesTest : ScreenPictureTest() {
    @Test fun light() = feed("feed-digest")

    @Test fun dark() = feed("feed-digest-dark", dark = true)

    @Test fun tonal() = feed("feed-digest-tonal", appearance = GlobalAppearance(pureColorMode = false))

    @Test fun tonalDark() = feed("feed-digest-tonal-dark", dark = true, appearance = GlobalAppearance(pureColorMode = false))

    @Test fun paper() = feed("feed-digest-paper", appearance = GlobalAppearance(paperTint = true))

    @Test fun paperDark() = feed("feed-digest-paper-dark", dark = true, appearance = GlobalAppearance(paperTint = true))

    @Test fun grey() = feed("feed-digest-grey", appearance = GlobalAppearance(grayscale = true))

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE, fontScale = 1.5f)
    fun smallLargeText() = feed("feed-digest-small-large")

    @Test fun list() = stories("feed-list")

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE, fontScale = 1.5f)
    fun listSmallLargeText() = stories("feed-list-small-large")

    @Test
    fun picker() {
        picture("feed-picker") { Surface { FeedPickerList(FEEDS, chosenId = 2, onChoose = {}) } }
        FEEDS.forEach { assertSays(it.title) }
    }

    @Test
    fun nothingFound() {
        picture("feed-nothing-found") {
            Page {
                RssEmptyNote(
                    icon = FontAwesomeIcons.Solid.MagnifyingGlass,
                    title = "Nothing found",
                    body = "No story here has \u201cvolcano\u201d in it.",
                    actionLabel = "Clear search",
                )
            }
        }
        assertSays("No story here has \u201cvolcano\u201d in it.")
    }

    private fun feed(
        name: String,
        dark: Boolean = false,
        appearance: GlobalAppearance = GlobalAppearance(),
    ) {
        picture(name, dark, appearance) {
            Page {
                RssDigestBanner(storyCount = 3, readCount = 1, explainsThumbs = false, onPickOthers = {}, modifier = SIDES)
                Story(NEW, isPick = true, reason = "Matches your interest in maps, rivers", reaction = RssSignalType.MORE_LIKE_THIS)
                Story(OLD, isPick = true, reason = "Long read", isSaved = true)
                RssFeedEndNote(FeedEnd.SomeRead(read = 1, shown = 3), isDigest = true, onShowAll = {})
            }
        }
        assertSays(R.string.feed_digest_title)
        assertSays("Matches your interest in maps, rivers")
    }

    private fun stories(name: String) {
        picture(name) { Page { ListStories() } }
        listOf(NEW, OLD, LONG).forEach { assertSays(it.title) }
    }

    @Composable
    private fun ListStories() {
        Story(NEW)
        Story(OLD)
        Story(LONG)
        RssFeedEndNote(FeedEnd.AllRead(9), isDigest = false)
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) =
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { PageContent(content) }

    @Composable
    private fun PageContent(content: @Composable () -> Unit) {
        Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RssSearchRow(query = "", onQueryChange = {}, menu = listOf(FeedMenuEntry("Subscriptions") {}), onAddFeed = {})
            RssViewChips(
                view = RssFeedView.Digest,
                onView = {},
                unreadCount = 12,
                offersDigest = true,
                feedFilter = { FeedFilterChip(feedTitle = null, onClick = {}) },
            )
            content()
        }
    }

    @Composable
    private fun Story(
        article: RssArticle,
        isPick: Boolean = false,
        reason: String? = null,
        reaction: RssSignalType? = null,
        isSaved: Boolean = false,
    ) = RssStoryCard(
        story = StoryCardState(article, isSaved = isSaved, reaction = reaction, isPick = isPick, reason = reason),
        onClick = {},
        actions = StoryCardActions({}, {}, {}, {}, {}),
        modifier = SIDES,
    )

    private companion object {
        val SIDES = Modifier.padding(horizontal = 16.dp)
        const val SNIPPET = "A short sample summary, long enough to show how two lines of text sit under a title in the list."
        val NEW =
            RssArticle(
                id = "new",
                feedId = 1,
                feedTitle = "Field Notes",
                feedIconUrl = null,
                feedDisplayMode = RssFeedDisplayMode.FULL_CONTENT,
                title = "How rivers remember their old paths",
                link = "https://example.org/new",
                snippet = SNIPPET,
                publishedAt = System.currentTimeMillis() - 3_600_000L,
                wordCount = 1_200,
            )
        val OLD = NEW.copy(id = "old", title = "Letters from a lighthouse keeper", isRead = true, cachedFullHtml = "<p>Kept</p>")
        val LONG =
            NEW.copy(
                id = "long",
                title = "A rather long headline about a rather small thing that goes on for quite a while and then a little longer",
                feedTitle = "The Quarterly Review of Unusually Long Publication Names",
                imageUrl = "https://example.org/picture.jpg",
            )
        val FEEDS =
            listOf("Field Notes" to 3, "The Long Read" to 0, "Plain Engineering" to 12).mapIndexed { index, (title, unread) ->
                RssFeed(id = index + 1L, url = "https://example.org/$index.xml", title = title, unreadCount = unread)
            }
    }
}
