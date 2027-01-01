package org.crux.ui.screen.readinglist

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.EllipsisVertical
import compose.icons.fontawesomeicons.solid.Plus
import org.crux.R
import org.crux.data.readinglist.BookmarkFolder
import org.crux.data.readinglist.DEFAULT_BOOKMARK_FOLDER_ID
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.home.folderIconForName

/** What a tap in the row of folders does. */
internal class BookmarkFolderActions(
    val onSelect: (folderId: String?) -> Unit,
    val onEdit: (BookmarkFolder) -> Unit,
    val onDelete: (BookmarkFolder) -> Unit,
    val onNew: () -> Unit,
)

/** Everything lands in this folder, and what a deleted folder held goes back to it, so it stays. */
internal val BookmarkFolder.canChange: Boolean get() = id != DEFAULT_BOOKMARK_FOLDER_ID

/** All bookmarks, then each folder, then a way to add one. */
@Composable
internal fun BookmarkFolderStrip(
    folders: List<BookmarkFolder>,
    totalCount: Int,
    countIn: (folderId: String) -> Int,
    selectedId: String?,
    actions: BookmarkFolderActions,
    modifier: Modifier = Modifier,
) {
    val row = rememberLazyListState()
    // An open folder is wider, because of its menu, which would else lie beyond the edge.
    LaunchedEffect(selectedId, folders.size) {
        row.animateScrollToItem(folders.indexOfFirst { it.id == selectedId } + 1)
    }
    LazyRow(
        state = row,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all_bookmarks") {
            FolderTile(
                name = stringResource(R.string.reading_list_filter_all),
                count = totalCount,
                icon = FontAwesomeIcons.Solid.Bookmark,
                accent = MaterialTheme.colorScheme.primary,
                isSelected = selectedId == null,
                onClick = { actions.onSelect(null) },
            )
        }
        items(folders, key = { "folder_${it.id}" }) { folder ->
            val isSelected = folder.id == selectedId
            FolderTile(
                name = folder.name,
                count = countIn(folder.id),
                icon = folderIconForName(folder.iconName),
                accent = Color(folder.colorHex),
                isSelected = isSelected,
                onClick = { actions.onSelect(if (isSelected) null else folder.id) },
                menu = if (isSelected && folder.canChange) ({ FolderMenu(folder, actions) }) else null,
            )
        }
        item(key = "new_folder") { NewFolderTile(actions.onNew) }
    }
}

@Composable
private fun FolderTile(
    name: String,
    count: Int,
    icon: ImageVector,
    accent: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    menu: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = TILE_SHAPE,
        color = if (isSelected) accent.copy(alpha = 0.16f) else colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        border = if (isSelected) BorderStroke(2.dp, accent) else BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Row(
            // The menu button has room inside its own edges.
            modifier =
                Modifier
                    .padding(start = 14.dp, end = if (menu == null) 14.dp else 2.dp, top = 6.dp, bottom = 6.dp)
                    .heightIn(min = TILE_CONTENT_HEIGHT),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TileIcon(icon, tint = accent, background = accent.copy(alpha = 0.2f))
            Column(modifier = Modifier.widthIn(max = 180.dp)) {
                Text(text = name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = stringResource(R.string.bookmarks_count, count),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            menu?.invoke()
        }
    }
}

@Composable
private fun TileIcon(
    icon: ImageVector,
    tint: Color,
    background: Color,
) = Box(
    modifier =
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(background),
    contentAlignment = Alignment.Center,
) {
    FAIcon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
}

/** Words instead of two small icons: a cross beside a pen reads as "close", not as "delete". */
@Composable
private fun FolderMenu(
    folder: BookmarkFolder,
    actions: BookmarkFolderActions,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.EllipsisVertical,
                contentDescription = stringResource(R.string.bookmarks_folder_options, folder.name),
                modifier = Modifier.size(18.dp),
            )
        }
        CruxDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.bookmarks_folder_edit)) },
                onClick = {
                    open = false
                    actions.onEdit(folder)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.bookmarks_folder_delete), color = MaterialTheme.colorScheme.error) },
                onClick = {
                    open = false
                    actions.onDelete(folder)
                },
            )
        }
    }
}

@Composable
private fun NewFolderTile(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = TILE_SHAPE,
        color = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp).heightIn(min = TILE_CONTENT_HEIGHT),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TileIcon(FontAwesomeIcons.Solid.Plus, tint = colors.onSecondaryContainer, background = colors.secondaryContainer)
            Text(text = stringResource(R.string.bookmarks_folder_new), style = MaterialTheme.typography.labelLarge)
        }
    }
}

private val TILE_SHAPE = RoundedCornerShape(18.dp)

/** As high as the menu button, so that the list below stays where it is when a folder opens. */
private val TILE_CONTENT_HEIGHT = 48.dp
