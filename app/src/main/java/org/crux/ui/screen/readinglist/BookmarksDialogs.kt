package org.crux.ui.screen.readinglist

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.data.readinglist.BookmarkFolder
import org.crux.data.readinglist.DEFAULT_BOOKMARK_FOLDER_ID
import org.crux.data.readinglist.ReadingListLoadProblem
import org.crux.data.readinglist.ReadingListRepository
import org.crux.ui.screen.home.CreateBookmarkFolderDialog

/** The questions this screen asks, one at a time. */
internal sealed interface BookmarksDialog {
    data object NewFolder : BookmarksDialog

    data class EditFolder(
        val folder: BookmarkFolder,
    ) : BookmarksDialog

    data class DeleteFolder(
        val folder: BookmarkFolder,
    ) : BookmarksDialog

    data object DeleteAll : BookmarksDialog
}

@Composable
internal fun BookmarksDialogs(
    dialog: BookmarksDialog?,
    repository: ReadingListRepository,
    onFolderCreated: (folderId: String) -> Unit,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    when (dialog) {
        null -> Unit
        BookmarksDialog.NewFolder -> NewFolderDialog(repository, onFolderCreated, onDone)
        is BookmarksDialog.EditFolder ->
            CreateBookmarkFolderDialog(
                initialName = dialog.folder.name,
                initialIcon = dialog.folder.iconName,
                initialColor = dialog.folder.colorHex,
                isEditing = true,
                onDismiss = onDone,
                onCreate = { name, iconName, colorHex ->
                    scope.launch { repository.updateFolder(dialog.folder.id, name, iconName, colorHex) }
                    onDone()
                },
            )
        is BookmarksDialog.DeleteFolder -> {
            val folders by repository.folders.collectAsState()
            val goesTo = folders.firstOrNull { it.id == DEFAULT_BOOKMARK_FOLDER_ID }?.name.orEmpty()
            DeleteDialog(
                title = stringResource(R.string.bookmarks_folder_delete_title, dialog.folder.name),
                text = stringResource(R.string.bookmarks_folder_delete_text, goesTo),
                confirm = stringResource(R.string.bookmarks_folder_delete),
                onDismiss = onDone,
            ) {
                scope.launch { repository.deleteFolder(dialog.folder.id) }
                onDone()
            }
        }
        BookmarksDialog.DeleteAll ->
            DeleteDialog(
                title = stringResource(R.string.bookmarks_delete_all_title),
                text = stringResource(R.string.bookmarks_delete_all_text),
                confirm = stringResource(R.string.bookmarks_delete_all_confirm),
                onDismiss = onDone,
            ) {
                scope.launch { repository.clearAll() }
                onDone()
            }
    }
}

/** Stays open when the folder could not be saved, so the name is not lost. */
@Composable
private fun NewFolderDialog(
    repository: ReadingListRepository,
    onCreated: (folderId: String) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    CreateBookmarkFolderDialog(
        onDismiss = onDone,
        onCreate = { name, iconName, colorHex ->
            scope.launch {
                val folder = repository.createFolder(name, iconName, colorHex, createdAtTimestamp = System.currentTimeMillis())
                if (folder == null) {
                    val blocked = repository.foldersLoadProblem.value == ReadingListLoadProblem.Blocked
                    val message = if (blocked) R.string.reading_list_load_blocked else R.string.reading_list_folder_create_failed
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                } else {
                    onCreated(folder.id)
                    onDone()
                }
            }
        },
    )
}

@Composable
private fun DeleteDialog(
    title: String,
    text: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
)

/** Says once when a saved file could not be read. */
@Composable
internal fun BookmarksLoadProblem(repository: ReadingListRepository) {
    val itemsProblem by repository.itemsLoadProblem.collectAsState()
    val foldersProblem by repository.foldersLoadProblem.collectAsState()
    var message by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(itemsProblem, foldersProblem) {
        val found = loadProblemText(itemsProblem, foldersProblem)
        if (found != null && !repository.loadProblemNoticeShown.value) {
            message = found
            repository.markLoadProblemNoticeShown()
        }
    }
    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(stringResource(text)) },
            confirmButton = { TextButton(onClick = { message = null }) { Text(stringResource(android.R.string.ok)) } },
        )
    }
}

private fun loadProblemText(
    items: ReadingListLoadProblem?,
    folders: ReadingListLoadProblem?,
): Int? =
    when {
        items == ReadingListLoadProblem.Blocked || folders == ReadingListLoadProblem.Blocked -> R.string.reading_list_load_blocked
        items == ReadingListLoadProblem.MovedAside -> R.string.reading_list_load_problem
        folders == ReadingListLoadProblem.MovedAside -> R.string.reading_list_folders_reset
        else -> null
    }
