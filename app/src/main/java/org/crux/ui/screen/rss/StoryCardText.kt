package org.crux.ui.screen.rss

private const val BETWEEN = " \u00b7 "
private val MINUTES = Regex("\\d+ min")

/** Reasons that say no more than the card's own line of source and time. */
private val SAYS_NOTHING_NEW = setOf("Fresh today", "Balanced pick", "Explore")

/**
 * What is worth saying of a reason that an earlier version of the app saved as finished words, or null.
 * Those end in the source and carry the reading time; the card shows both already. New picks carry a
 * [org.crux.rss.DigestReason] instead, which [words] puts into words.
 */
internal fun reasonWorthSaying(
    reason: String?,
    feedTitle: String,
): String? {
    val withoutSource = reason.orEmpty().trim().removeSuffix(BETWEEN + feedTitle)
    return withoutSource
        .split(BETWEEN)
        .filterNot { it.isBlank() || MINUTES.matches(it) || it in SAYS_NOTHING_NEW }
        .joinToString(BETWEEN)
        .ifEmpty { null }
}

private const val MAX_SOURCE_LENGTH = 32

/**
 * Source, age and reading time as one line. A very long name is shortened, or it would push the rest
 * out, and "6 min" never breaks in two.
 */
internal fun sourceLine(
    feedTitle: String,
    vararg facts: String?,
): String {
    val name = feedTitle.trim()
    val source = if (name.length > MAX_SOURCE_LENGTH) name.take(MAX_SOURCE_LENGTH - 1).trimEnd() + "\u2026" else name
    val unbroken = facts.filterNot { it.isNullOrBlank() }.map { it.orEmpty().replace(' ', '\u00a0') }
    return (listOf(source) + unbroken).filter { it.isNotEmpty() }.joinToString(BETWEEN)
}

/** What stands under the last story, so that a list visibly ends. */
internal sealed interface FeedEnd {
    data class AllRead(
        val count: Int,
    ) : FeedEnd

    data class SomeRead(
        val read: Int,
        val shown: Int,
    ) : FeedEnd

    data object NoneRead : FeedEnd
}

/** Null when the list shows nothing: an empty list has its own words. */
internal fun feedEnd(
    shown: Int,
    read: Int,
): FeedEnd? =
    when {
        shown <= 0 -> null
        read >= shown -> FeedEnd.AllRead(shown)
        read > 0 -> FeedEnd.SomeRead(read = read, shown = shown)
        else -> FeedEnd.NoneRead
    }
