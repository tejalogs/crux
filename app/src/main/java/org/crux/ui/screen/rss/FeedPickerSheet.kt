package org.crux.ui.screen.rss

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Check
import org.crux.R
import org.crux.rss.RssFeed
import org.crux.ui.component.FAIcon

/** All feeds in one list, so that three feeds and three hundred are equally easy to choose from. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedPickerSheet(
    feeds: List<RssFeed>,
    chosenId: Long?,
    onChoose: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        FeedPickerList(feeds = feeds, chosenId = chosenId, onChoose = onChoose)
    }
}

@Composable
internal fun FeedPickerList(
    feeds: List<RssFeed>,
    chosenId: Long?,
    onChoose: (Long?) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.feed_filter_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
            )
        }
        item(key = "all") {
            FeedPickerRow(title = stringResource(R.string.feed_filter_all), isChosen = chosenId == null, onClick = { onChoose(null) })
        }
        items(feeds, key = { it.id }) { feed ->
            FeedPickerRow(
                title = feed.title,
                isChosen = feed.id == chosenId,
                onClick = { onChoose(feed.id) },
                unread = feed.unreadCount,
                icon = { RssFeedFavicon(iconUrl = feed.iconUrl, size = 24.dp) },
            )
        }
    }
}

@Composable
private fun FeedPickerRow(
    title: String,
    isChosen: Boolean,
    onClick: () -> Unit,
    unread: Int = 0,
    icon: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected = isChosen, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        icon?.invoke()
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (unread > 0) {
            Text(
                text = pluralStringResource(R.plurals.feed_filter_unread, unread, unread),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isChosen) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
