package org.crux.ui.screen.readinglist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.MagnifyingGlass
import compose.icons.fontawesomeicons.solid.Xmark
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.common.OfflineMediaPrefetcher
import org.crux.data.readinglist.DEFAULT_BOOKMARK_FOLDER_ID
import org.crux.data.readinglist.ReadingListItem
import org.crux.data.readinglist.ReadingListRepository
import org.crux.di.koinInject
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.FAIcon
import org.crux.ui.route.Route

/** Everything saved, by folder, with a search and a few filters. */
@Composable
internal fun ReadingListScreen(
    onBack: () -> Unit,
    toStorageSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigate: (Route) -> Unit = {},
) {
    val context = LocalContext.current
    val repository by koinInject<ReadingListRepository>()
    val prefetcher = remember { OfflineMediaPrefetcher(context) }
    val scope = rememberCoroutineScope()
    val items by repository.items.collectAsState()
    val folders by repository.folders.collectAsState()
    val download by prefetcher.status.collectAsState()

    var search by rememberSaveable { mutableStateOf("") }
    var chosenFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf(BookmarkFilter.All) }
    var openItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<BookmarksDialog?>(null) }

    val foldersById = remember(folders) { folders.associateBy { it.id } }
    val folder = chosenFolderId?.let { foldersById[it] }
    val inFolder = remember(items, folder?.id) { items.inFolder(folder?.id) }
    val shown = remember(inFolder, search, filter) { inFolder.filter { it.matchesSearch(search) && filter.matches(it) } }

    val snackbar = remember { SnackbarHostState() }
    val removedMessage = stringResource(R.string.reading_list_ux_removed)
    val undoLabel = stringResource(R.string.reading_list_ux_undo)
    val needsWifi = stringResource(R.string.bookmarks_pictures_need_wifi)

    fun removeWithUndo(id: String) {
        scope.launch {
            val removed = repository.remove(id) ?: return@launch
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message = removedMessage, actionLabel = undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) repository.restoreRemoved(removed)
        }
    }

    fun open(item: ReadingListItem) = openBookmarkSource(context, item.sourceUrl, item.platformId, onNavigate, item.title)

    BookmarksLoadProblem(repository)
    BookmarksDialogs(dialog, repository, onFolderCreated = { chosenFolderId = it }, onDone = { dialog = null })
    openItemId?.let { id -> items.firstOrNull { it.id == id } }?.let { item ->
        BookmarkDetailSheet(
            item = item,
            folders = folders,
            onDismiss = { openItemId = null },
            onMoveFolder = { folderId -> scope.launch { repository.moveToFolder(item.id, folderId) } },
            onUpdateNote = { itemId, note ->
                // Undispatched: the save starts at once, so a save from the sheet's onDispose still
                // runs when the whole screen (and this scope) is leaving at the same moment.
                scope.launch(start = CoroutineStart.UNDISPATCHED) { repository.updateNote(itemId, note) }
            },
            onToggleRead = { scope.launch { repository.markAsRead(item.id, !item.isRead) } },
            onDelete = {
                removeWithUndo(item.id)
                openItemId = null
            },
            onOpenSource = {
                openItemId = null
                open(item)
            },
        )
    }

    CruxScaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbar) },
        topBar = {
            BookmarksTopBar(
                hasItems = items.isNotEmpty(),
                download = download,
                menu =
                    BookmarksMenuActions(
                        onKeepPictures = {
                            if (!prefetcher.prefetchAll(items)) scope.launch { snackbar.showSnackbar(needsWifi) }
                        },
                        onStorageSettings = toStorageSettings,
                        onDeleteAll = { dialog = BookmarksDialog.DeleteAll },
                    ),
                onBack = onBack,
            )
        },
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            BookmarkFolderStrip(
                folders = folders,
                totalCount = items.size,
                countIn = { id -> items.count { it.folderId == id } },
                selectedId = folder?.id,
                actions =
                    BookmarkFolderActions(
                        onSelect = { chosenFolderId = it },
                        onEdit = { dialog = BookmarksDialog.EditFolder(it) },
                        onDelete = { dialog = BookmarksDialog.DeleteFolder(it) },
                        onNew = { dialog = BookmarksDialog.NewFolder },
                    ),
            )
            if (items.isNotEmpty()) {
                BookmarkSearch(search, onChange = { search = it })
                BookmarkFilterChips(bookmarkFiltersFor(inFolder, filter), selected = filter, onSelect = { filter = it })
            }
            if (shown.isEmpty()) {
                val state = readingListEmptyState(items.size, search, itemsInFolder = inFolder.size)
                BookmarksEmpty(
                    state = state,
                    folder = folder,
                    onAction = {
                        search = ""
                        if (state != ReadingListEmptyState.NoSearchMatch) {
                            chosenFolderId = null
                            filter = BookmarkFilter.All
                        }
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(shown, key = { it.id }) { item ->
                        BookmarkCard(
                            item = item,
                            folder = foldersById[item.folderId] ?: foldersById[DEFAULT_BOOKMARK_FOLDER_ID],
                            allFolders = folders,
                            onClick = { openItemId = item.id },
                            onOpenSource = { open(item) },
                            onMoveFolder = { folderId -> scope.launch { repository.moveToFolder(item.id, folderId) } },
                            onToggleRead = { scope.launch { repository.markAsRead(item.id, !item.isRead) } },
                            onDelete = { removeWithUndo(item.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkSearch(
    text: String,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value = text,
    onValueChange = onChange,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    placeholder = { Text(stringResource(R.string.bookmarks_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingIcon = {
        FAIcon(imageVector = FontAwesomeIcons.Solid.MagnifyingGlass, contentDescription = null, modifier = Modifier.size(18.dp))
    },
    trailingIcon =
        if (text.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onChange("") }) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.Xmark,
                        contentDescription = stringResource(R.string.reading_list_ux_clear_search),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
    singleLine = true,
    shape = RoundedCornerShape(24.dp),
)

@Composable
private fun BookmarkFilterChips(
    filters: List<BookmarkFilter>,
    selected: BookmarkFilter,
    onSelect: (BookmarkFilter) -> Unit,
) = LazyRow(
    modifier = Modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    items(filters, key = { it.name }) { filter ->
        FilterChip(selected = filter == selected, onClick = { onSelect(filter) }, label = { Text(filter.label) })
    }
}
