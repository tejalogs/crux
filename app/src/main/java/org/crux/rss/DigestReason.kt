package org.crux.rss

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Why the Digest offers a story. Facts only; the words for them are made where they are shown. */
@Serializable
internal enum class DigestReasonKind {
    /** Nothing to say that the card does not say already. */
    NONE,
    ALSO_IN,
    YOUR_TOPICS,
    READ_FROM_FEED,
    LIKED_FROM_FEED,
    MUCH_DISCUSSED,
    TOP_OF_SITE,
    LONG_AND_RARE,
    LONG,
    RARE,
    LONG_FORM_FEED,
    SHORT,
    NEWEST,
    UNREAD_FEED,
}

/**
 * One reason with what it needs to be said: [names] are feeds, words or a site, [count] is a number of
 * stories or of days between posts. A kind written by a newer version reads as [DigestReasonKind.NONE].
 */
@Serializable
internal data class DigestReason(
    val kind: DigestReasonKind = DigestReasonKind.NONE,
    val names: List<String> = emptyList(),
    val count: Int = 0,
)

/** What is known about a pick when its reason is looked for. */
internal data class PickFacts(
    val alsoIn: List<String>,
    val topics: List<String>,
    val feedTaste: FeedTaste?,
    val site: DiscussionSite?,
    val hasCounts: Boolean,
    val discussion: Double,
    val profile: FeedDepthProfile,
    /** Words of the whole piece, or null when only a teaser was seen. */
    val words: Int?,
    val gapDays: Double?,
    val isNewestOfFeed: Boolean,
    /** False while [words] may be those of an extract. */
    val isWholeText: Boolean = false,
)

private const val LONG_READ_WORDS = 1_500
private const val RARE_GAP_DAYS = 5.0
private const val WELL_DISCUSSED = 0.6
private const val MIN_TIMES_FOR_HABIT = 2

/** The most telling true thing about a pick: what was left out for it first, then the reader's own habits, then the piece. */
internal fun reasonFor(facts: PickFacts): DigestReason =
    when {
        facts.alsoIn.isNotEmpty() -> DigestReason(DigestReasonKind.ALSO_IN, names = facts.alsoIn)
        facts.topics.isNotEmpty() -> DigestReason(DigestReasonKind.YOUR_TOPICS, names = facts.topics)
        else -> habitReason(facts.feedTaste) ?: discussionReason(facts) ?: pieceReason(facts)
    }

private fun habitReason(taste: FeedTaste?): DigestReason? =
    when {
        taste == null -> null
        taste.thumbsUp >= MIN_TIMES_FOR_HABIT -> DigestReason(DigestReasonKind.LIKED_FROM_FEED, count = taste.thumbsUp)
        taste.readLately >= MIN_TIMES_FOR_HABIT -> DigestReason(DigestReasonKind.READ_FROM_FEED, count = taste.readLately)
        else -> null
    }

private fun discussionReason(facts: PickFacts): DigestReason? =
    when {
        facts.site == null -> null
        facts.hasCounts && facts.discussion >= WELL_DISCUSSED -> DigestReason(DigestReasonKind.MUCH_DISCUSSED, listOf(facts.site.displayName))
        facts.profile.isCuratedDiscussion -> DigestReason(DigestReasonKind.TOP_OF_SITE, listOf(facts.site.displayName))
        else -> null
    }

private fun pieceReason(facts: PickFacts): DigestReason {
    val isLong = (facts.words ?: 0) >= LONG_READ_WORDS
    val rareGap = facts.gapDays?.takeIf { it >= RARE_GAP_DAYS }?.roundToInt()
    return when {
        isLong && rareGap != null -> DigestReason(DigestReasonKind.LONG_AND_RARE, count = rareGap)
        isLong -> DigestReason(DigestReasonKind.LONG)
        rareGap != null -> DigestReason(DigestReasonKind.RARE, count = rareGap)
        facts.words == null && facts.profile.isLongForm -> DigestReason(DigestReasonKind.LONG_FORM_FEED)
        facts.isWholeText && facts.words != null && facts.words < FULL_BODY_MIN_WORDS -> DigestReason(DigestReasonKind.SHORT)
        facts.isNewestOfFeed -> DigestReason(DigestReasonKind.NEWEST)
        else -> DigestReason()
    }
}
