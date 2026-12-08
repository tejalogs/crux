package org.crux.ui.screen.rss

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.data.readinglist.ReadingListItem
import org.crux.rss.RssDocument
import org.crux.rss.RssDocumentSource

/** Platform id the reader stores on reading-list items it saved. */
private const val RSS_PLATFORM_ID = "rss"

/**
 * The saved copy of an article as a reader document, or null when [item] is missing, did not come
 * from the reader, or has no saved HTML.
 */
internal fun savedCopyDocument(item: ReadingListItem?): RssDocument? {
    if (item == null || item.platformId != RSS_PLATFORM_ID) return null
    val html = item.contentHtml?.takeIf { it.isNotBlank() } ?: return null
    return RssDocument(
        title = item.title,
        contentHtml = html,
        textContent = item.contentText,
        byline = item.authorName.takeIf { it.isNotBlank() },
        siteName = null,
        publishedAt = null,
        source = RssDocumentSource.OfflineCache,
    )
}

/** Tells the reader that the page shown is the copy saved with the bookmark. */
@Composable
internal fun RssSavedCopyBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = stringResource(R.string.rss_reader_saved_copy),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
