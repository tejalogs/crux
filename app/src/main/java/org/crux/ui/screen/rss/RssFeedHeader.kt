package org.crux.ui.screen.rss

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CaretDown
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.EllipsisVertical
import compose.icons.fontawesomeicons.solid.MagnifyingGlass
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.WandMagicSparkles
import compose.icons.fontawesomeicons.solid.Xmark
import org.crux.R
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.FAIcon
import org.crux.ui.theme.quietAccent
import org.crux.ui.theme.screenHorizontalPadding

/** Which stories the list shows. */
internal enum class RssFeedView { Digest, All, Unread }

/** One line of the menu beside the search field. */
internal data class FeedMenuEntry(
    val label: String,
    val onClick: () -> Unit,
)

/** The one place to search and to add; what is needed less often is in the menu. */
@Composable
internal fun RssSearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    menu: List<FeedMenuEntry>,
    modifier: Modifier = Modifier,
    onAddFeed: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = screenHorizontalPadding, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RssSearchField(query = query, onQueryChange = onQueryChange, modifier = Modifier.weight(1f))
        if (onAddFeed != null) {
            IconButton(onClick = onAddFeed) {
                FAIcon(
                    imageVector = FontAwesomeIcons.Solid.Plus,
                    contentDescription = stringResource(R.string.add_rss_source),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (menu.isNotEmpty()) RssHeaderMenu(menu)
    }
}

@Composable
private fun RssHeaderMenu(entries: List<FeedMenuEntry>) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.EllipsisVertical,
                contentDescription = stringResource(R.string.more),
                modifier = Modifier.size(18.dp),
            )
        }
        CruxDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            entries.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(entry.label) },
                    onClick = {
                        expanded = false
                        entry.onClick()
                    },
                )
            }
        }
    }
}

@Composable
private fun RssSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    val container = MaterialTheme.colorScheme.surfaceContainerHighest
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.feed_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { FAIcon(FontAwesomeIcons.Solid.MagnifyingGlass, contentDescription = null, modifier = Modifier.size(16.dp)) },
        trailingIcon =
            if (query.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        FAIcon(
                            FontAwesomeIcons.Solid.Xmark,
                            contentDescription = stringResource(R.string.feed_search_clear),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            },
        singleLine = true,
        shape = CircleShape,
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = container,
                unfocusedContainerColor = container,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        modifier = modifier,
    )
}

/** Digest, All or Unread, and which feed. On a narrow phone or with large text the row scrolls. */
@Composable
internal fun RssViewChips(
    view: RssFeedView,
    onView: (RssFeedView) -> Unit,
    unreadCount: Int,
    offersDigest: Boolean,
    feedFilter: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = screenHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (offersDigest) {
            FeedChip(
                label = stringResource(R.string.feed_view_digest),
                selected = view == RssFeedView.Digest,
                onClick = { onView(RssFeedView.Digest) },
                icon = FontAwesomeIcons.Solid.WandMagicSparkles,
            )
        }
        FeedChip(
            label = stringResource(R.string.feed_view_all),
            selected = view == RssFeedView.All,
            onClick = { onView(RssFeedView.All) },
        )
        FeedChip(
            label =
                if (unreadCount > 0) {
                    stringResource(R.string.feed_view_unread_count, unreadCount)
                } else {
                    stringResource(R.string.feed_view_unread)
                },
            selected = view == RssFeedView.Unread,
            onClick = { onView(RssFeedView.Unread) },
        )
        feedFilter?.invoke()
    }
}

/** Opens the list of feeds; [feedTitle] is the chosen one, or null for all of them. */
@Composable
internal fun FeedFilterChip(
    feedTitle: String?,
    onClick: () -> Unit,
) {
    FeedChip(
        label = feedTitle ?: stringResource(R.string.feed_filter_all),
        selected = feedTitle != null,
        onClick = onClick,
        trailingIcon = FontAwesomeIcons.Solid.CaretDown,
    )
}

@Composable
private fun FeedChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    val colors = MaterialTheme.colorScheme
    // The tick says what is chosen without relying on colour.
    val leading = if (selected) FontAwesomeIcons.Solid.Check else icon
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)) },
        leadingIcon = leading?.let { { FAIcon(it, contentDescription = null, modifier = Modifier.size(12.dp)) } },
        trailingIcon = trailingIcon?.let { { FAIcon(it, contentDescription = null, modifier = Modifier.size(10.dp)) } },
        colors =
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = colors.quietAccent,
                selectedLabelColor = colors.onSurface,
                selectedLeadingIconColor = colors.primary,
                selectedTrailingIconColor = colors.onSurface,
            ),
        border =
            FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = colors.outline,
                selectedBorderColor = colors.primary,
                selectedBorderWidth = 1.dp,
            ),
    )
}
