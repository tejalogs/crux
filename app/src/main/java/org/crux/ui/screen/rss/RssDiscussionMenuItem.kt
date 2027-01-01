package org.crux.ui.screen.rss

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.crux.R
import org.crux.rss.RssRepository
import org.crux.rss.discussionSiteOf

/**
 * The discussion page to offer from the reader of [currentUrl]: [commentsUrl] when it is a Hacker
 * News or Lobsters thread and is not the page being read.
 */
internal fun discussionUrlToOffer(
    commentsUrl: String?,
    currentUrl: String,
): String? = commentsUrl?.takeIf { discussionSiteOf(it) != null && it != currentUrl }

/** The comments URL of the feed article whose link is [url], kept current as the feed syncs. */
@Composable
internal fun rememberArticleCommentsUrl(
    repository: RssRepository,
    url: String,
): String? {
    val flow =
        remember(repository, url) {
            combine(repository.articles, repository.digestArticles) { newest, digest -> newest + digest }
                .map { list -> list.firstOrNull { it.link == url }?.commentsUrl }
                .distinctUntilChanged()
        }
    val commentsUrl by flow.collectAsState(initial = null)
    return commentsUrl
}

/** An "Open discussion" overflow item; draws nothing when there is no discussion to open. */
@Composable
internal fun RssDiscussionMenuItem(
    commentsUrl: String?,
    currentUrl: String,
    onOpen: (discussionUrl: String) -> Unit,
) {
    val target = discussionUrlToOffer(commentsUrl, currentUrl) ?: return
    DropdownMenuItem(
        text = { Text(stringResource(R.string.rss_discussion_open)) },
        onClick = { onOpen(target) },
    )
}
