package org.crux.ui.screen.readinglist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.EllipsisVertical
import org.crux.R
import org.crux.common.PrefetchProgress
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.CruxTopAppBar
import org.crux.ui.component.FAIcon

/** What the menu in the bar does. Each of these is rare, so none has a button of its own. */
internal class BookmarksMenuActions(
    val onKeepPictures: () -> Unit,
    val onStorageSettings: () -> Unit,
    val onDeleteAll: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookmarksTopBar(
    hasItems: Boolean,
    download: PrefetchProgress,
    menu: BookmarksMenuActions,
    onBack: () -> Unit,
) {
    Column {
        CruxTopAppBar(
            title = { Text(stringResource(R.string.home_tab_bookmarks_title)) },
            navigationIcon = { BackButton(onBack = onBack) },
            actions = { BookmarksMenu(hasItems, isDownloading = download.isPrefetching, menu) },
            scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(),
        )
        if (download.isPrefetching) {
            LinearProgressIndicator(progress = { download.progress }, modifier = Modifier.fillMaxWidth().height(3.dp))
        }
    }
}

@Composable
private fun BookmarksMenu(
    hasItems: Boolean,
    isDownloading: Boolean,
    menu: BookmarksMenuActions,
) {
    var open by remember { mutableStateOf(false) }

    fun choose(action: () -> Unit) {
        open = false
        action()
    }
    Box {
        IconButton(onClick = { open = true }) {
            FAIcon(
                imageVector = FontAwesomeIcons.Solid.EllipsisVertical,
                contentDescription = stringResource(R.string.web_overflow_menu),
                modifier = Modifier.size(18.dp),
            )
        }
        CruxDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (hasItems) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.bookmarks_keep_pictures)) },
                    enabled = !isDownloading,
                    onClick = { choose(menu.onKeepPictures) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.bookmarks_storage_settings)) },
                onClick = { choose(menu.onStorageSettings) },
            )
            if (hasItems) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.bookmarks_delete_all), color = MaterialTheme.colorScheme.error) },
                    onClick = { choose(menu.onDeleteAll) },
                )
            }
        }
    }
}
