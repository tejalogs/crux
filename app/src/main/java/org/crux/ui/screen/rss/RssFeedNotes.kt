package org.crux.ui.screen.rss

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CircleCheck
import compose.icons.fontawesomeicons.solid.Shuffle
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.theme.quietAccent

/** What an empty list says: one sentence and at most one thing to do. */
@Composable
internal fun RssEmptyNote(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        FAIcon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(32.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        if (actionLabel != null) {
            Button(onClick = onAction, modifier = Modifier.padding(top = 4.dp)) { Text(actionLabel) }
        }
    }
}

/** Stands under the last story: this list ends, and here is where. */
@Composable
internal fun RssFeedEndNote(
    end: FeedEnd,
    isDigest: Boolean,
    modifier: Modifier = Modifier,
    onShowAll: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FAIcon(
            imageVector = FontAwesomeIcons.Solid.CircleCheck,
            contentDescription = null,
            tint = if (end is FeedEnd.AllRead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text =
                stringResource(
                    when {
                        end is FeedEnd.AllRead -> R.string.feed_end_up_to_date
                        isDigest -> R.string.feed_end_digest
                        else -> R.string.feed_end_list
                    },
                ),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        end.details()?.let { details ->
            Text(
                text = details,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (onShowAll != null) {
            TextButton(onClick = onShowAll) { Text(stringResource(R.string.feed_end_show_all)) }
        }
    }
}

@Composable
private fun FeedEnd.details(): String? =
    when (this) {
        is FeedEnd.AllRead -> pluralStringResource(R.plurals.feed_end_read_all, count, count)
        is FeedEnd.SomeRead -> stringResource(R.string.feed_end_read_some, read, shown)
        FeedEnd.NoneRead -> null
    }

/** Says what the digest is and how far along it is. */
@Composable
internal fun RssDigestBanner(
    storyCount: Int,
    readCount: Int,
    explainsThumbs: Boolean,
    onPickOthers: () -> Unit,
    modifier: Modifier = Modifier,
    hasNoOthers: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.quietAccent,
        contentColor = colors.onSurface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.feed_digest_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text =
                        if (readCount > 0) {
                            stringResource(R.string.feed_digest_read_of, readCount, storyCount)
                        } else {
                            pluralStringResource(R.plurals.feed_digest_stories, storyCount, storyCount)
                        },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                if (explainsThumbs) {
                    Text(
                        text = stringResource(R.string.feed_digest_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (hasNoOthers) {
                    // Read out when it appears: it is the only answer to a tap that changes nothing else.
                    Text(
                        text = stringResource(R.string.feed_digest_no_others),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            IconButton(onClick = onPickOthers) {
                FAIcon(
                    imageVector = FontAwesomeIcons.Solid.Shuffle,
                    contentDescription = stringResource(R.string.feed_digest_others),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Stands above the list of all stories on a day without picks, which would otherwise look like a digest of everything. */
@Composable
internal fun RssNoDigestNote(modifier: Modifier = Modifier) =
    Text(
        text = stringResource(R.string.feed_digest_none),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
