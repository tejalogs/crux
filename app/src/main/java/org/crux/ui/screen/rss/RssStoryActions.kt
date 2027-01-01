package org.crux.ui.screen.rss

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.Bookmark
import compose.icons.fontawesomeicons.regular.ThumbsDown
import compose.icons.fontawesomeicons.regular.ThumbsUp
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.EllipsisVertical
import compose.icons.fontawesomeicons.solid.ThumbsDown
import compose.icons.fontawesomeicons.solid.ThumbsUp
import org.crux.R
import org.crux.rss.RssSignalType
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.FAIcon
import org.crux.ui.theme.quietAccent

/** What can be done with a story besides opening it. */
@Immutable
internal data class StoryCardActions(
    val onToggleRead: () -> Unit,
    val onMoreLikeThis: () -> Unit,
    val onLessLikeThis: () -> Unit,
    val onBookmark: () -> Unit,
    val onOpenDiscussion: (String) -> Unit,
)

/**
 * A pick of the digest shows its thumbs, because they decide what is picked tomorrow. Everywhere else
 * a story shows only the bookmark, and the rest waits in the menu.
 */
@Composable
internal fun StoryActions(
    story: StoryCardState,
    meta: CardDepthMeta,
    actions: StoryCardActions,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (story.isPick) {
            StoryAction(
                icon = FontAwesomeIcons.Regular.ThumbsUp,
                activeIcon = FontAwesomeIcons.Solid.ThumbsUp,
                label = stringResource(R.string.feed_story_more_like),
                isActive = story.reaction == RssSignalType.MORE_LIKE_THIS,
                isToggle = true,
                onClick = actions.onMoreLikeThis,
            )
            StoryAction(
                icon = FontAwesomeIcons.Regular.ThumbsDown,
                activeIcon = FontAwesomeIcons.Solid.ThumbsDown,
                label = stringResource(R.string.feed_story_less_like),
                isActive = story.reaction == RssSignalType.LESS_LIKE_THIS,
                isToggle = true,
                onClick = actions.onLessLikeThis,
            )
        }
        StoryAction(
            icon = FontAwesomeIcons.Regular.Bookmark,
            activeIcon = FontAwesomeIcons.Solid.Bookmark,
            label = stringResource(if (story.isSaved) R.string.rss_card_bookmark_edit else R.string.rss_card_bookmark_save),
            isActive = story.isSaved,
            activeState = stringResource(R.string.bookmark_state_saved),
            onClick = actions.onBookmark,
        )
        StoryMenu(story = story, meta = meta, actions = actions)
    }
}

@Composable
private fun StoryMenu(
    story: StoryCardState,
    meta: CardDepthMeta,
    actions: StoryCardActions,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        StoryAction(
            icon = FontAwesomeIcons.Solid.EllipsisVertical,
            label = stringResource(R.string.feed_story_more_actions, story.article.title),
            onClick = { expanded = true },
        )
        // Built only once it is opened: a list of stories should not carry a menu for each of them.
        if (expanded) {
            StoryMenuItems(story = story, meta = meta, actions = actions, onDismiss = { expanded = false })
        }
    }
}

@Composable
private fun StoryMenuItems(
    story: StoryCardState,
    meta: CardDepthMeta,
    actions: StoryCardActions,
    onDismiss: () -> Unit,
) {
    @Composable
    fun item(
        label: Int,
        icon: ImageVector? = null,
        onClick: () -> Unit,
    ) = DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = icon?.let { { FAIcon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
        onClick = {
            onDismiss()
            onClick()
        },
    )

    CruxDropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        item(if (story.article.isRead) R.string.feed_story_mark_unread else R.string.feed_story_mark_read, onClick = actions.onToggleRead)
        if (!story.isPick) {
            val likes = story.reaction == RssSignalType.MORE_LIKE_THIS
            val dislikes = story.reaction == RssSignalType.LESS_LIKE_THIS
            item(
                label = R.string.feed_story_more_like,
                icon = if (likes) FontAwesomeIcons.Solid.ThumbsUp else FontAwesomeIcons.Regular.ThumbsUp,
                onClick = actions.onMoreLikeThis,
            )
            item(
                label = R.string.feed_story_less_like,
                icon = if (dislikes) FontAwesomeIcons.Solid.ThumbsDown else FontAwesomeIcons.Regular.ThumbsDown,
                onClick = actions.onLessLikeThis,
            )
        }
        meta.discussionUrl?.let { url -> item(R.string.rss_discussion_open, onClick = { actions.onOpenDiscussion(url) }) }
    }
}

/**
 * A 48 dp target with a quiet outline icon at full strength. When active the icon is filled and lies on
 * a tinted disc, so the state does not hang on colour alone. A toggle announces itself as one.
 */
@Composable
private fun StoryAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    activeIcon: ImageVector = icon,
    isActive: Boolean = false,
    isToggle: Boolean = false,
    activeState: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val tap =
        if (isToggle) {
            Modifier.toggleable(value = isActive, role = Role.Checkbox, onValueChange = { onClick() })
        } else {
            Modifier.clickable(role = Role.Button, onClick = onClick)
        }
    val state = if (isActive && activeState != null) Modifier.semantics { stateDescription = activeState } else Modifier
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(48.dp).clip(CircleShape).then(tap).then(state),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).clip(CircleShape).background(if (isActive) colors.quietAccent else Color.Transparent),
        ) {
            FAIcon(
                imageVector = if (isActive) activeIcon else icon,
                contentDescription = label,
                tint = if (isActive) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
