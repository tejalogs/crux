package org.crux.ui.screen.readinglist

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.TrashCan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.crux.R
import org.crux.data.readinglist.BookmarkFolder
import org.crux.data.readinglist.ReadingListItem
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.browser.linkToShare
import org.crux.ui.screen.home.AuthorWithPlatformAvatar
import org.crux.ui.screen.home.folderIconForName
import org.crux.ui.screen.home.platformDisplayName
import org.crux.ui.screen.status.action.openPostSheet
import org.crux.ui.screen.status.action.postRequestFor

@Composable
internal fun BookmarkCard(
    item: ReadingListItem,
    folder: BookmarkFolder?,
    allFolders: List<BookmarkFolder>,
    onClick: () -> Unit,
    onOpenSource: () -> Unit,
    onMoveFolder: (String) -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header Row: Platform badge, author info, folder chip, date
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AuthorWithPlatformAvatar(
                    avatarUrl = item.authorAvatarUrl,
                    platformId = item.platformId,
                    size = 32.dp,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text =
                            item.authorName.takeIf { it.isNotBlank() }
                                ?: item.authorHandle.takeIf { it.isNotBlank() }
                                ?: platformDisplayName(item.platformId),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.authorHandle.isNotBlank() && item.authorHandle != item.authorName) {
                        Text(
                            text = item.authorHandle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (folder != null) FolderChip(folder, allFolders, onMoveFolder)

                Text(
                    text = bookmarkDate(item.savedAtTimestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            // Title if distinct from body
            if (item.title.isNotBlank() && item.title != item.contentText && !item.contentText.startsWith(item.title.removeSuffix("…"))) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Content snippet
            Text(
                text = item.contentText,
                style = MaterialTheme.typography.bodyMedium,
                color =
                    if (item.isRead) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )

            // Personal note if present
            if (item.note.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.bookmarks_note_shown, item.note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Media thumbnails row
            if (item.mediaUrls.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(item.mediaUrls) { mediaUrl ->
                        AsyncImage(
                            model = mediaUrl,
                            contentDescription = stringResource(id = R.string.reading_list_saved_media),
                            modifier =
                                Modifier
                                    .size(80.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }

            BookmarkCardButtons(item, onOpenSource, onToggleRead, onDelete)
        }
    }
}

/** Open, write a post, mark read, delete. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookmarkCardButtons(
    item: ReadingListItem,
    onOpenSource: () -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // With large text these two go below each other, so the 48dp Mark read and Delete targets always fit.
        FlowRow(modifier = Modifier.weight(1f)) {
            // The badge above already shows the site; a screen reader hears where this leads.
            val opens = openLabel(item)
            TextButton(onClick = onOpenSource, modifier = Modifier.semantics { contentDescription = opens }) {
                Text(
                    text = stringResource(R.string.bookmarks_open),
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
            TextButton(
                onClick = { uriHandler.openPostSheet(postRequestFor(item, shownLink = linkToShare(context, item.sourceUrl))) },
            ) {
                Text(text = stringResource(R.string.reading_list_create_post), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onClick = onToggleRead) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.Check,
                contentDescription = stringResource(if (item.isRead) R.string.reading_list_mark_unread else R.string.reading_list_mark_read),
                tint = if (item.isRead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onDelete) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.TrashCan,
                contentDescription = stringResource(R.string.reading_list_delete),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** The folder a bookmark is in; a tap moves it to another one. */
@Composable
private fun FolderChip(
    folder: BookmarkFolder,
    allFolders: List<BookmarkFolder>,
    onMoveFolder: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val accent = Color(folder.colorHex)
    val label = stringResource(R.string.bookmarks_folder_change, folder.name)
    Box {
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(8.dp),
            color = accent.copy(alpha = 0.16f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier.semantics { contentDescription = label },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).clearAndSetSemantics { },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FAIcon(
                    imageVector = folderIconForName(folder.iconName),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 110.dp),
                )
            }
        }
        CruxDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            allFolders.forEach { candidate ->
                FolderMenuItem(candidate, isCurrent = candidate.id == folder.id) {
                    open = false
                    onMoveFolder(candidate.id)
                }
            }
        }
    }
}

@Composable
private fun FolderMenuItem(
    folder: BookmarkFolder,
    isCurrent: Boolean,
    onClick: () -> Unit,
) = DropdownMenuItem(
    text = { Text(folder.name) },
    leadingIcon = {
        FAIcon(
            imageVector = folderIconForName(folder.iconName),
            contentDescription = null,
            tint = Color(folder.colorHex),
            modifier = Modifier.size(16.dp),
        )
    },
    trailingIcon = {
        if (isCurrent) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.Check,
                contentDescription = stringResource(R.string.bookmarks_folder_current),
                modifier = Modifier.size(16.dp),
            )
        }
    },
    onClick = onClick,
)

/** Where "Open" leads: an article opens in Crux's reader, a post on its site, anything else as a page. */
@Composable
internal fun openLabel(item: ReadingListItem): String =
    when {
        item.isArticle -> stringResource(R.string.bookmarks_open_article)
        item.platformId.isBlank() -> stringResource(R.string.bookmarks_open)
        else -> stringResource(R.string.bookmarks_open_in, platformDisplayName(item.platformId))
    }

/** "16 Dec", and the year too once it is another one. */
@Composable
private fun bookmarkDate(savedAtMs: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(savedAtMs, locale) { bookmarkDateText(savedAtMs, LocalDate.now(), locale, ZoneId.systemDefault()) }
}

internal fun bookmarkDateText(
    savedAtMs: Long,
    today: LocalDate,
    locale: Locale,
    zone: ZoneId,
): String {
    val day = Instant.ofEpochMilli(savedAtMs).atZone(zone).toLocalDate()
    val pattern = DateFormat.getBestDateTimePattern(locale, if (day.year == today.year) "dMMM" else "dMMMyyyy")
    return day.format(DateTimeFormatter.ofPattern(pattern, locale))
}
