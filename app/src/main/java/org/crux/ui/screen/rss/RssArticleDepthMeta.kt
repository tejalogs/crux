package org.crux.ui.screen.rss

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Comments
import org.crux.R
import org.crux.ui.component.FAIcon

/** "N min read" and "N comments" under the card's meta row. Draws nothing when neither is known. */
@Composable
internal fun RssArticleDepthLine(
    meta: CardDepthMeta,
    onOpenDiscussion: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (meta.isEmpty) return
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        meta.readingMinutes?.let { minutes ->
            Text(
                text = stringResource(R.string.reader_minutes, minutes),
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1,
            )
        }
        val count = meta.commentCount
        if (count != null) {
            Text(
                text = pluralStringResource(R.plurals.rss_comment_count, count, count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                modifier = Modifier.clickable(role = Role.Button, onClick = onOpenDiscussion),
            )
        }
    }
}

/** Action-row button that opens the story's Hacker News or Lobsters discussion inside Crux. */
@Composable
internal fun RssDiscussionAction(
    articleTitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        FAIcon(
            imageVector = FontAwesomeIcons.Solid.Comments,
            contentDescription = stringResource(R.string.rss_discussion_action_cd, articleTitle),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.size(20.dp),
        )
    }
}
