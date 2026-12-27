package org.crux.ui.screen.rss

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.rss.CuratedRssDirectory
import org.crux.rss.RssFeed

/** The chip for every topic at once. Opening on one topic keeps the page short and offers "Follow all". */
private const val ALL_TOPICS = -1

/** The suggested feeds, by topic: one tap follows a whole topic, or feeds can be added one by one. */
@Composable
internal fun RssCuratedSourcesSection(
    feeds: List<RssFeed>,
    onQuickAdd: (CuratedRssDirectory.CuratedFeed) -> Unit,
    onFillUrl: (CuratedRssDirectory.CuratedFeed) -> Unit,
    onFollowTopic: suspend (List<CuratedRssDirectory.CuratedFeed>) -> TopicFollowResult,
) {
    var topicIndex by rememberSaveable { mutableIntStateOf(0) }
    val topic = CuratedRssDirectory.categories.getOrNull(topicIndex)
    val shown = topic?.feeds ?: CuratedRssDirectory.allFeeds
    val notFollowed = remember(feeds, topicIndex) { feedsToFollow(shown, feeds.map { it.url }).toSet() }

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.ux_rss_suggested_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.ux_rss_suggested_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TopicChips(topicIndex, onPick = { topicIndex = it })
        if (topic != null) {
            TopicHeader(topic, notFollowed.size, feeds) { onFollowTopic(topic.feeds) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { feed ->
                SuggestedFeed(
                    feed = feed,
                    isFollowed = feed !in notFollowed,
                    onOpen = { onFillUrl(feed) },
                    onAdd = { onQuickAdd(feed) },
                )
            }
        }
    }
}

@Composable
private fun TopicChips(
    topicIndex: Int,
    onPick: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = topicIndex == ALL_TOPICS,
            onClick = { onPick(ALL_TOPICS) },
            label = { Text(stringResource(R.string.rss_curated_category_all)) },
        )
        CuratedRssDirectory.categories.forEachIndexed { index, category ->
            FilterChip(
                selected = topicIndex == index,
                onClick = { onPick(index) },
                label = { Text(category.name) },
            )
        }
    }
}

/** What the topic is about, the button that follows all of it, and what that did. */
@Composable
private fun TopicHeader(
    topic: CuratedRssDirectory.Category,
    notFollowed: Int,
    feeds: List<RssFeed>,
    onFollowAll: suspend () -> TopicFollowResult,
) {
    val scope = rememberCoroutineScope()
    var isAdding by remember(topic.name) { mutableStateOf(false) }
    var result by remember(topic.name) { mutableStateOf<TopicFollowResult?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = topic.description, style = MaterialTheme.typography.bodyMedium)
        if (notFollowed > 0) {
            Button(
                enabled = !isAdding,
                onClick = {
                    isAdding = true
                    scope.launch {
                        try {
                            result = onFollowAll()
                        } finally {
                            isAdding = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(followAllText(notFollowed, topic.feeds.size)) }
        }
        // Always here, so a screen reader hears the words that appear in it.
        Column(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            val done = result
            if (done != null) TopicResult(done, feeds)
            if (done == null && notFollowed == 0) QuietLine(stringResource(R.string.ux_rss_topic_all_followed, topic.feeds.size))
        }
    }
}

@Composable
private fun followAllText(
    notFollowed: Int,
    topicSize: Int,
): String =
    if (notFollowed == topicSize) {
        stringResource(R.string.ux_rss_topic_follow_all, topicSize)
    } else {
        pluralStringResource(R.plurals.ux_rss_topic_follow_rest, notFollowed, notFollowed)
    }

@Composable
private fun TopicResult(
    result: TopicFollowResult,
    feeds: List<RssFeed>,
) {
    val added = result.addedUrls.size
    if (added > 0) QuietLine(pluralStringResource(R.plurals.ux_rss_topic_added, added, added))
    if (result.failed > 0) {
        ProblemLine(pluralStringResource(R.plurals.ux_rss_topic_not_saved, result.failed, result.failed))
    }
    // The feeds are saved even without a connection; this says why their articles are not here yet.
    val notUpdated = notUpdatedYet(result.addedUrls, feeds)
    when {
        notUpdated == 0 -> Unit
        notUpdated == added -> ProblemLine(stringResource(R.string.ux_rss_topic_no_articles_yet))
        else -> ProblemLine(pluralStringResource(R.plurals.ux_rss_sync_feeds_failed, notUpdated, notUpdated))
    }
}

@Composable
private fun QuietLine(text: String) =
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun ProblemLine(text: String) =
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)

@Composable
private fun SuggestedFeed(
    feed: CuratedRssDirectory.CuratedFeed,
    isFollowed: Boolean,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = feed.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                // Never cut short: this line is where a source says that it is partly paid or takes a side.
                Text(
                    text = feed.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = feed.url.removePrefix("https://").substringBefore("/"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            AddFeedButton(feed.title, isFollowed, onAdd)
        }
    }
}

@Composable
private fun AddFeedButton(
    title: String,
    isFollowed: Boolean,
    onAdd: () -> Unit,
) {
    val spoken = stringResource(if (isFollowed) R.string.ux_rss_feed_added_named else R.string.ux_rss_feed_add_named, title)
    FilledTonalButton(
        enabled = !isFollowed,
        onClick = onAdd,
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken },
    ) {
        Text(stringResource(if (isFollowed) R.string.ux_rss_feed_added else R.string.ux_rss_feed_add))
    }
}
