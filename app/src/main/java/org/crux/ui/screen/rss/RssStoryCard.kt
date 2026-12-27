package org.crux.ui.screen.rss

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.SquareRss
import org.crux.R
import org.crux.rss.RssArticle
import org.crux.rss.RssSignalType
import org.crux.ui.component.FAIcon
import org.crux.ui.component.NetworkImage
import org.crux.ui.component.rememberImagesEnabled

/** One story as the list shows it. */
@Immutable
internal data class StoryCardState(
    val article: RssArticle,
    val isSaved: Boolean = false,
    val reaction: RssSignalType? = null,
    /** Set for a pick of the digest: it says why it was picked and asks for a thumb up or down. */
    val isPick: Boolean = false,
    val reason: String? = null,
)

/** The title comes first; where it is from and how long it takes stand on one quiet line. */
@Composable
internal fun RssStoryCard(
    story: StoryCardState,
    onClick: () -> Unit,
    actions: StoryCardActions,
    modifier: Modifier = Modifier,
) {
    val article = story.article
    val colors = MaterialTheme.colorScheme
    val readState = stringResource(if (article.isRead) R.string.rss_article_state_read else R.string.rss_article_state_unread)
    val meta = remember(article) { cardDepthMeta(article) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        // A read story steps back into the page; a new one lies on top of it.
        color = if (article.isRead) Color.Transparent else colors.surface,
        contentColor = if (article.isRead) colors.onSurfaceVariant else colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier.fillMaxWidth().semantics { stateDescription = readState },
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp)) {
            StoryHeadline(article, modifier = Modifier.padding(end = 16.dp))
            val reasonStandsAlone = LocalDensity.current.fontScale > LARGE_TEXT
            // With nothing to say beside the buttons, the source goes there instead of leaving a hole.
            val sourceBesideButtons = !story.isPick || (story.reason == null && !reasonStandsAlone)
            if (!sourceBesideButtons) {
                StorySource(article, meta, modifier = Modifier.padding(top = 8.dp, end = 16.dp))
            }
            // Beside four buttons there is no room for large text, so then the reason gets its own line.
            if (reasonStandsAlone) StoryReason(story, modifier = Modifier.padding(top = 4.dp, end = 16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    when {
                        sourceBesideButtons -> StorySource(article, meta)
                        !reasonStandsAlone -> StoryReason(story)
                    }
                }
                StoryActions(story = story, meta = meta, actions = actions)
            }
        }
    }
}

@Composable
private fun StoryHeadline(
    article: RssArticle,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = article.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (article.isRead) FontWeight.Normal else FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (article.snippet.isNotBlank()) {
                Text(
                    text = article.snippet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // With pictures switched off to save data there is no empty box in their place.
        if (!article.imageUrl.isNullOrBlank() && rememberImagesEnabled()) {
            NetworkImage(
                model = article.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (article.isRead) READ_PICTURE_ALPHA else 1f,
                modifier = Modifier.size(80.dp).clip(RoundedCornerShape(12.dp)),
            )
        }
    }
}

private const val READ_PICTURE_ALPHA = 0.6f
private const val LARGE_TEXT = 1.3f

/** Source, "Read", age and reading time as one text, so it wraps instead of being cut off. */
@Composable
private fun StorySource(
    article: RssArticle,
    meta: CardDepthMeta,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val age = remember(article.publishedAt) { formatRelativeTime(article.publishedAt) }
    val line =
        sourceLine(
            article.feedTitle,
            stringResource(R.string.rss_article_state_read).takeIf { article.isRead },
            age,
            meta.readingMinutes?.let { stringResource(R.string.reader_minutes, it) },
            meta.commentCount?.let { pluralStringResource(R.plurals.rss_comment_count, it, it) },
        )
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!article.isRead) Box(Modifier.size(8.dp).clip(CircleShape).background(colors.primary))
        RssFeedFavicon(iconUrl = article.feedIconUrl, size = 18.dp)
        Text(
            text = line,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (!article.cachedFullHtml.isNullOrBlank()) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.Download,
                contentDescription = stringResource(R.string.feed_story_offline),
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun StoryReason(
    story: StoryCardState,
    modifier: Modifier = Modifier,
) {
    val reason = story.reason ?: return
    val colors = MaterialTheme.colorScheme
    Text(
        text = reason,
        style = MaterialTheme.typography.labelMedium,
        color = if (story.article.isRead) colors.onSurfaceVariant else colors.primary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
internal fun RssFeedFavicon(
    iconUrl: String?,
    size: Dp = 20.dp,
) {
    val hasIcon = !iconUrl.isNullOrBlank()
    Box(
        modifier =
            Modifier
                .size(size)
                .clip(RoundedCornerShape(4.dp))
                .background(if (hasIcon) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        FAIcon(
            imageVector = FontAwesomeIcons.Solid.SquareRss,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size * 0.8f),
        )
        if (hasIcon) {
            AsyncImage(
                model = iconUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
