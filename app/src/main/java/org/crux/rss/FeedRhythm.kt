package org.crux.rss

import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow

/**
 * How often a feed posts, and what follows from it: an essay from a monthly magazine is still news after
 * ten days, a headline from a busy site is not after four.
 *
 * @param gapDays the usual number of days between two posts, or null when too few are known.
 */
internal data class FeedRhythm(
    val gapDays: Double? = null,
) {
    /** How old a post of this feed may be and still be offered. */
    val windowDays: Double get() = gapDays?.let { (WINDOW_GAPS * it).coerceIn(MIN_WINDOW_DAYS, MAX_WINDOW_DAYS) } ?: UNKNOWN_WINDOW_DAYS

    /** 0 for a feed that posts all day, 1 for one that posts once a week or less. */
    val rareness: Double get() = gapDays?.let { min(1.0, ln(1.0 + it) / ln(1.0 + DAYS_PER_WEEK)) } ?: 0.0

    /** 1 for a post of this minute, halved after a time that fits the feed. */
    fun freshness(ageDays: Double): Double {
        val halfLife = gapDays?.let { (HALF_LIFE_GAPS * it).coerceIn(MIN_HALF_LIFE_DAYS, MAX_HALF_LIFE_DAYS) } ?: UNKNOWN_HALF_LIFE_DAYS
        return 0.5.pow(ageDays.coerceAtLeast(0.0) / halfLife)
    }

    companion object {
        const val MIN_WINDOW_DAYS = 3.0
        const val MAX_WINDOW_DAYS = 21.0
        const val UNKNOWN_WINDOW_DAYS = 7.0
        private const val WINDOW_GAPS = 3.0
        private const val DAYS_PER_WEEK = 7.0
        private const val HALF_LIFE_GAPS = 1.5
        private const val MIN_HALF_LIFE_DAYS = 1.0
        private const val MAX_HALF_LIFE_DAYS = 7.0
        private const val UNKNOWN_HALF_LIFE_DAYS = 2.0
    }
}

/** With fewer posts than this, one odd date would decide everything. */
private const val MIN_POSTS_FOR_RHYTHM = 3

/** Three gaps at least, so that a busy site with one old item is not taken for a magazine with issues. */
private const val MIN_ISSUES_FOR_RHYTHM = 4

/** From this many days between posting days, posts that came out together count as one issue. */
private const val ISSUE_GAP_DAYS = 4.0
internal const val MS_PER_DAY = 86_400_000.0

/**
 * The middle gap between posts, not the whole span: one very old item would make a busy site look slow.
 * A magazine that puts a whole issue online in one day is as slow as its issues.
 */
internal fun feedRhythmOf(publishedAt: List<Long>): FeedRhythm {
    val dates = publishedAt.filter { it > 0L }.sortedDescending()
    if (dates.size < MIN_POSTS_FOR_RHYTHM) return FeedRhythm()
    val betweenPosts = medianGapDays(dates)
    val days = dates.distinctBy { (it / MS_PER_DAY).toLong() }
    val betweenIssues = if (days.size >= MIN_ISSUES_FOR_RHYTHM) medianGapDays(days) else 0.0
    return FeedRhythm(if (betweenIssues >= ISSUE_GAP_DAYS) maxOf(betweenPosts, betweenIssues) else betweenPosts)
}

/**
 * Stories whose feed gives no dates, each with its place in the feed. All that were there at the first look
 * got the time of that look, equal to the millisecond, while real dates come in whole seconds. A post that
 * joins later stands alone with its time, and that one is right.
 */
internal fun placesOfUndated(articles: List<RssArticle>): Map<String, Int> =
    articles
        .filter { it.publishedAt % MS_PER_SECOND != 0L }
        .groupBy { it.feedId to it.publishedAt }
        .values
        .filter { it.size > 1 }
        .flatMap { together -> together.mapIndexed { place, story -> story.id to place } }
        .toMap()

/** Freshness of a story of unknown age: little, and less for each one its feed lists before it. */
internal fun freshnessWithoutDate(place: Int): Double = UNDATED_FRESHNESS * 0.5.pow(place)

private const val MS_PER_SECOND = 1_000L
private const val UNDATED_FRESHNESS = 0.25

private fun medianGapDays(newestFirst: List<Long>): Double = newestFirst.zipWithNext { newer, older -> (newer - older) / MS_PER_DAY }.median()

/** The middle value; 0 for an empty list. */
internal fun List<Double>.median(): Double {
    if (isEmpty()) return 0.0
    val sorted = sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
}
