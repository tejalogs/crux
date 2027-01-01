package org.crux.ui.screen.rss

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import org.crux.rss.RssArticle
import org.crux.rss.RssRepository

/** Long enough that typing a word asks the phone's storage once and not once per letter. */
private const val TYPING_PAUSE_MS = 250L

/** Rows read from storage, with what they were read for: an answer to an earlier question is not shown. */
private data class RowsFor<T>(
    val question: T,
    val articles: List<RssArticle>,
)

/** What a search shows. While [isSearching], these are the hits among the newest stories only. */
internal data class FoundRows(
    val articles: List<RssArticle>,
    val isSearching: Boolean = false,
)

/**
 * The stories of [feedId], or [newest] for all feeds. [newest] has the newest of all feeds together, so of a
 * rare feed it may hold nothing: it only stands in until that feed's own stories are read.
 */
@Composable
internal fun rememberFeedRows(
    repo: RssRepository,
    newest: List<RssArticle>,
    feedId: Long?,
    revision: Long,
): List<RssArticle> {
    val stored by produceState<RowsFor<Long>?>(initialValue = null, repo, feedId, revision) {
        value = feedId?.let { RowsFor(it, repo.articlesOf(it)) }
    }
    val rows = stored
    return remember(rows, newest, feedId) {
        when {
            feedId == null -> newest
            rows?.question == feedId -> rows.articles
            else -> newest.filter { it.feedId == feedId }
        }
    }
}

/** The stories with [query] in them, out of all that are stored; without a query, [listed] as it is. */
@Composable
internal fun rememberFoundRows(
    repo: RssRepository,
    listed: List<RssArticle>,
    query: String,
    feedId: Long?,
    revision: Long,
): FoundRows {
    val question = query.trim() to feedId
    val stored by produceState<RowsFor<Pair<String, Long?>>?>(initialValue = null, repo, question, revision) {
        if (question.first.isEmpty()) {
            value = null
        } else {
            if (value?.question != question) delay(TYPING_PAUSE_MS)
            value = RowsFor(question, repo.search(question.first, feedId))
        }
    }
    val rows = stored
    return remember(rows, listed, question) {
        when {
            question.first.isEmpty() -> FoundRows(listed)
            rows?.question == question -> FoundRows(rows.articles)
            else -> FoundRows(listed.filter { it.matches(query) }, isSearching = true)
        }
    }
}
