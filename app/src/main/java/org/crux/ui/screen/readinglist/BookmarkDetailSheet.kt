package org.crux.ui.screen.readinglist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowUpRightFromSquare
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.PenToSquare
import compose.icons.fontawesomeicons.solid.TrashCan
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.data.readinglist.BookmarkFolder
import org.crux.data.readinglist.ReadingListItem
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.browser.linkToShare
import org.crux.ui.screen.home.SocialPlatformBadge
import org.crux.ui.screen.home.folderIconForName
import org.crux.ui.screen.home.platformDisplayName
import org.crux.ui.screen.status.action.openPostSheet
import org.crux.ui.screen.status.action.postRequestFor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Suppress("DEPRECATION")
@Composable
internal fun BookmarkDetailSheet(
    item: ReadingListItem,
    folders: List<BookmarkFolder>,
    onDismiss: () -> Unit,
    onMoveFolder: (String) -> Unit,
    onUpdateNote: (itemId: String, note: String) -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
    onOpenSource: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val noteRequester = remember { BringIntoViewRequester() }
    var isNoteFocused by remember { mutableStateOf(false) }
    val isImeVisible = WindowInsets.isImeVisible
    // Keyed on the id only: a saved note coming back must never replace newer typing.
    var noteDraft by remember(item.id) { mutableStateOf(item.note) }
    var lastSentNote by remember(item.id) { mutableStateOf(item.note) }
    val currentOnUpdateNote by rememberUpdatedState(onUpdateNote)
    val itemId = item.id

    fun saveNoteIfChanged() {
        val trimmed = noteDraft.trim()
        if (trimmed != lastSentNote) {
            lastSentNote = trimmed
            currentOnUpdateNote(itemId, trimmed)
        }
    }

    // Save shortly after typing stops, and once more when the sheet goes away.
    LaunchedEffect(itemId, noteDraft) {
        delay(NOTE_SAVE_DELAY_MS)
        saveNoteIfChanged()
    }
    DisposableEffect(itemId) {
        onDispose { saveNoteIfChanged() }
    }

    LaunchedEffect(isNoteFocused, isImeVisible, scrollState.maxValue, noteDraft.length) {
        if (isNoteFocused && isImeVisible) {
            noteRequester.bringIntoView()
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            saveNoteIfChanged()
            onDismiss()
        },
        sheetState = sheetState,
        contentWindowInsets = { BottomSheetDefaults.modalWindowInsets.union(WindowInsets.ime) },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SocialPlatformBadge(platformId = item.platformId, size = 32.dp)

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.authorName.takeIf { it.isNotBlank() } ?: platformDisplayName(item.platformId),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (item.authorHandle.isNotBlank()) {
                        Text(
                            text = item.authorHandle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                TextButton(
                    onClick = {
                        onOpenSource()
                        onDismiss()
                    },
                ) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.ArrowUpRightFromSquare,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(openLabel(item))
                }
            }

            // Folder selector strip
            Text(
                text = stringResource(R.string.bookmarks_folder),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(folders, key = { it.id }) { folder ->
                    val isSelected = item.folderId == folder.id
                    val accent = Color(folder.colorHex)
                    FilterChip(
                        selected = isSelected,
                        onClick = { onMoveFolder(folder.id) },
                        label = { Text(folder.name) },
                        leadingIcon = {
                            FAIcon(
                                imageVector = folderIconForName(folder.iconName),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(12.dp),
                            )
                        },
                    )
                }
            }

            // Title
            if (item.title.isNotBlank() && item.title != item.contentText) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Body Content
            Text(
                text = item.contentText,
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = 22.sp,
            )

            // Media Photos in Grid / Flow
            if (item.mediaUrls.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item.mediaUrls.forEach { mediaUrl ->
                        AsyncImage(
                            model = mediaUrl,
                            contentDescription = stringResource(id = R.string.reading_list_full_photo),
                            modifier =
                                Modifier
                                    .size(140.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }

            // Personal Note Editor
            OutlinedTextField(
                value = noteDraft,
                onValueChange = { noteDraft = it },
                label = { Text(stringResource(R.string.bookmarks_note)) },
                placeholder = { Text(stringResource(R.string.bookmarks_note_hint)) },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(noteRequester)
                        .onFocusChanged { focusState ->
                            isNoteFocused = focusState.isFocused
                            if (focusState.isFocused) {
                                scope.launch { noteRequester.bringIntoView() }
                            }
                        },
                shape = RoundedCornerShape(12.dp),
            )

            Button(
                onClick = {
                    uriHandler.openPostSheet(postRequestFor(item, shownLink = linkToShare(context, item.sourceUrl)))
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                FAIcon(
                    imageVector = FontAwesomeIcons.Solid.PenToSquare,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(id = R.string.reading_list_create_post_long), fontWeight = FontWeight.Bold)
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        // Save the note first, so Undo brings back the latest text.
                        saveNoteIfChanged()
                        onDelete()
                    },
                ) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.TrashCan,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(id = R.string.reading_list_delete), color = MaterialTheme.colorScheme.error)
                }

                TextButton(onClick = onToggleRead) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.Check,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(id = if (item.isRead) R.string.reading_list_mark_as_unread else R.string.reading_list_mark_as_read))
                }
            }
        }
    }
}

private const val NOTE_SAVE_DELAY_MS = 500L
