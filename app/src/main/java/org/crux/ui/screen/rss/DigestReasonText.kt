package org.crux.ui.screen.rss

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.crux.R
import org.crux.rss.DigestReason
import org.crux.rss.DigestReasonKind

/** Why the digest offers a story, in words, or null when there is nothing the card does not say already. */
@Composable
internal fun DigestStory.reasonText(): String? = why?.words() ?: reasonWorthSaying(reason, article.feedTitle).takeIf { why == null }

@Composable
internal fun DigestReason.words(): String? =
    when (kind) {
        DigestReasonKind.NONE -> null
        DigestReasonKind.ALSO_IN -> alsoIn(names)
        DigestReasonKind.YOUR_TOPICS -> names.ifEmpty { null }?.let { stringResource(R.string.feed_why_topics, it.joinToString(", ")) }
        DigestReasonKind.READ_FROM_FEED -> pluralStringResource(R.plurals.feed_why_read_feed, count, count)
        DigestReasonKind.LIKED_FROM_FEED -> pluralStringResource(R.plurals.feed_why_liked_feed, count, count)
        DigestReasonKind.MUCH_DISCUSSED -> names.firstOrNull()?.let { stringResource(R.string.feed_why_discussed, it) }
        DigestReasonKind.TOP_OF_SITE -> names.firstOrNull()?.let { stringResource(R.string.feed_why_top_of_site, it) }
        DigestReasonKind.LONG_AND_RARE -> stringResource(PostsAbout.every(count).longRead)
        DigestReasonKind.LONG -> stringResource(R.string.feed_why_long)
        DigestReasonKind.RARE -> stringResource(PostsAbout.every(count).alone)
        DigestReasonKind.LONG_FORM_FEED -> stringResource(R.string.feed_why_long_form_feed)
        DigestReasonKind.SHORT -> stringResource(R.string.feed_why_short)
        DigestReasonKind.NEWEST -> stringResource(R.string.feed_why_newest)
        DigestReasonKind.UNREAD_FEED -> stringResource(R.string.feed_why_unread_feed)
    }

private const val MAX_FEEDS_NAMED = 2

@Composable
private fun alsoIn(feeds: List<String>): String? {
    if (feeds.isEmpty()) return null
    val named = feeds.take(MAX_FEEDS_NAMED).joinToString(", ")
    val more = feeds.size - MAX_FEEDS_NAMED
    return if (more > 0) stringResource(R.string.feed_why_also_in_more, named, more) else stringResource(R.string.feed_why_also_in, named)
}

/** How often a feed posts, in words a person would use. */
internal enum class PostsAbout(
    val alone: Int,
    val longRead: Int,
) {
    WEEKLY(R.string.feed_why_weekly, R.string.feed_why_long_weekly),
    EVERY_TWO_WEEKS(R.string.feed_why_two_weeks, R.string.feed_why_long_two_weeks),
    MONTHLY(R.string.feed_why_monthly, R.string.feed_why_long_monthly),
    A_FEW_TIMES_A_YEAR(R.string.feed_why_yearly, R.string.feed_why_long_yearly),
    ;

    companion object {
        /** [days] is the usual number of days between two posts. */
        fun every(days: Int): PostsAbout =
            when {
                days <= 10 -> WEEKLY
                days <= 20 -> EVERY_TWO_WEEKS
                days <= 45 -> MONTHLY
                else -> A_FEW_TIMES_A_YEAR
            }
    }
}
