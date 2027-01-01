package org.crux.ui.screen.readinglist

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bookmark
import org.crux.R
import org.crux.data.readinglist.BookmarkFolder
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.home.folderIconForName

private class EmptyWords(
    @param:StringRes val title: Int,
    @param:StringRes val hint: Int? = null,
    @param:StringRes val action: Int? = null,
)

private fun wordsFor(state: ReadingListEmptyState): EmptyWords =
    when (state) {
        ReadingListEmptyState.NothingSaved ->
            EmptyWords(R.string.bookmarks_empty, R.string.reading_list_empty_hint)
        ReadingListEmptyState.EmptyFolder ->
            EmptyWords(R.string.bookmarks_empty_folder, R.string.bookmarks_empty_folder_hint, R.string.bookmarks_show_all)
        ReadingListEmptyState.NoSearchMatch ->
            EmptyWords(R.string.bookmarks_no_match, R.string.reading_list_ux_no_match_hint, R.string.reading_list_ux_clear_search)
        ReadingListEmptyState.NoFilterMatch ->
            EmptyWords(R.string.reading_list_ux_empty_filtered, action = R.string.bookmarks_show_all)
    }

/** Why there is nothing to see, and the one thing to do about it. */
@Composable
internal fun BookmarksEmpty(
    state: ReadingListEmptyState,
    folder: BookmarkFolder?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val words = wordsFor(state)
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                FAIcon(
                    imageVector = folder?.let { folderIconForName(it.iconName) } ?: FontAwesomeIcons.Solid.Bookmark,
                    contentDescription = null,
                    tint = folder?.let { Color(it.colorHex) } ?: MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(text = stringResource(words.title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            words.hint?.let { hint ->
                Text(
                    text = stringResource(hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            words.action?.let { action -> TextButton(onClick = onAction) { Text(stringResource(action)) } }
        }
    }
}
