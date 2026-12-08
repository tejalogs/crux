package org.crux.rss

import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/**
 * Pure scoring helpers that let the Daily Digest favour depth (long reads and well-discussed
 * stories) over churn. See [RssDigestRanker.buildDailyDigest] for how they combine:
 * `score = 0.70*p + recencyBoost + depthPrior + jitter`.
 */
internal object DigestDepthScoring {
    const val MODEL_WEIGHT = 0.70
    const val RECENCY_WEIGHT = 0.16
    const val DEPTH_WEIGHT = 0.20
    const val JITTER_RANGE = 0.06
    const val FAST_TAU_HOURS = 36.0
    const val SLOW_TAU_HOURS = 120.0
    const val FAST_WINDOW_HOURS = 72L
    const val SLOW_WINDOW_HOURS = 168L

    /** Below this many words a piece earns no length credit. */
    const val MIN_LENGTH_WORDS = 400
    const val SATURATED_LENGTH_WORDS = 4_000
    const val UNKNOWN_WORDS_LONG_FORM_SCORE = 0.6
    const val UNKNOWN_COUNTS_CURATED_SCORE = 0.5
    const val COMMENT_SHARE = 0.7
    const val SCORE_SHARE = 0.3

    const val HN_COMMENTS_SATURATION = 300
    const val HN_SCORE_SATURATION = 1000
    const val LOBSTERS_COMMENTS_SATURATION = 60
    const val LOBSTERS_SCORE_SATURATION = 100

    /** A feed is inferred long-form when its known median word count reaches this. */
    const val INFERRED_LONG_FORM_MEDIAN_WORDS = 1_500
    const val INFERRED_LONG_FORM_MIN_SAMPLES = 3

    /** 0 below 400 words, then a log ramp reaching 1 at 4000 words. Unknown words: 0.6 for long-form feeds. */
    fun lengthScore(
        words: Int?,
        isLongFormFeed: Boolean,
    ): Double {
        if (words == null) return if (isLongFormFeed) UNKNOWN_WORDS_LONG_FORM_SCORE else 0.0
        if (words < MIN_LENGTH_WORDS) return 0.0
        val ramp = ln(words.toDouble() / MIN_LENGTH_WORDS) / ln(SATURATED_LENGTH_WORDS.toDouble() / MIN_LENGTH_WORDS)
        return ramp.coerceIn(0.0, 1.0)
    }

    /** Saturating log curve: 0 at n = 0, 1 at n >= [saturation]. */
    fun saturate(
        n: Int,
        saturation: Int,
    ): Double {
        if (n <= 0 || saturation <= 0) return 0.0
        return min(1.0, ln(1.0 + n) / ln(1.0 + saturation))
    }

    /** Discussion strength from comments and points on a known discussion site; 0 when the site is unknown. */
    fun discussionScore(
        commentsUrl: String?,
        commentCount: Int?,
        score: Int?,
        isCuratedDiscussionFeed: Boolean,
    ): Double {
        val site = discussionSiteOf(commentsUrl) ?: return 0.0
        if (commentCount == null && score == null) {
            return if (isCuratedDiscussionFeed) UNKNOWN_COUNTS_CURATED_SCORE else 0.0
        }
        val (commentsSat, scoreSat) =
            when (site) {
                DiscussionSite.HACKER_NEWS -> HN_COMMENTS_SATURATION to HN_SCORE_SATURATION
                DiscussionSite.LOBSTERS -> LOBSTERS_COMMENTS_SATURATION to LOBSTERS_SCORE_SATURATION
            }
        return COMMENT_SHARE * saturate(commentCount ?: 0, commentsSat) +
            SCORE_SHARE * saturate(score ?: 0, scoreSat)
    }

    /** Either depth signal counts; both counts a little more. */
    fun depthPrior(
        length: Double,
        discussion: Double,
    ): Double = DEPTH_WEIGHT * (1.0 - (1.0 - length) * (1.0 - discussion))

    fun recencyBoost(
        ageHours: Double,
        isSlowFeed: Boolean,
    ): Double {
        val tau = if (isSlowFeed) SLOW_TAU_HOURS else FAST_TAU_HOURS
        return RECENCY_WEIGHT * exp(-ageHours.coerceAtLeast(0.0) / tau)
    }

    fun poolWindowMs(isSlowFeed: Boolean): Long = (if (isSlowFeed) SLOW_WINDOW_HOURS else FAST_WINDOW_HOURS) * 3_600_000L

    private val SCHEME_REGEX = Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE)
    private val DROPPED_PARAMS = setOf("ref", "source")

    /**
     * Canonical form used to spot the same story in two feeds: scheme dropped (http equals https),
     * host lowercased without `www.`, no fragment, no trailing slash, and no utm_*, ref or source params.
     */
    fun normalizeLink(link: String): String {
        val noFragment = link.trim().substringBefore('#')
        val noScheme = noFragment.replace(SCHEME_REGEX, "")
        val authorityEnd = noScheme.indexOfFirst { it == '/' || it == '?' }.let { if (it < 0) noScheme.length else it }
        val host = noScheme.substring(0, authorityEnd).lowercase(Locale.ROOT).removePrefix("www.")
        val rest = noScheme.substring(authorityEnd)
        val path = rest.substringBefore('?').trimEnd('/')
        val query =
            rest
                .substringAfter('?', "")
                .split('&')
                .filter { it.isNotEmpty() }
                .filterNot { param ->
                    val key = param.substringBefore('=').lowercase(Locale.ROOT)
                    key.startsWith("utm_") || key in DROPPED_PARAMS
                }.joinToString("&")
        return buildString {
            append(host)
            append(path)
            if (query.isNotEmpty()) append('?').append(query)
        }
    }

    /**
     * Collapses articles sharing a [normalizeLink] into one. The winner has the most comments, then a
     * comments URL, then more words, then is newest; it inherits any missing discussion fields from the
     * others. A group where any copy's id is in [dismissedIds] is dropped whole. Order follows the
     * first appearance of each group.
     */
    fun dedupeByLink(
        articles: List<RssArticle>,
        dismissedIds: Set<String> = emptySet(),
    ): List<RssArticle> {
        val groups = LinkedHashMap<String, MutableList<RssArticle>>()
        for (article in articles) {
            groups.getOrPut(normalizeLink(article.link)) { mutableListOf() }.add(article)
        }
        return groups.values
            .filter { group -> group.none { it.id in dismissedIds } }
            .map { mergeGroup(it) }
    }

    private val WINNER_ORDER =
        compareByDescending<RssArticle> { it.commentCount ?: -1 }
            .thenByDescending { if (it.commentsUrl != null) 1 else 0 }
            .thenByDescending { it.wordCount ?: -1 }
            .thenByDescending { it.publishedAt }

    private fun mergeGroup(group: List<RssArticle>): RssArticle {
        if (group.size == 1) return group.first()
        val ranked = group.sortedWith(WINNER_ORDER)
        val winner = ranked.first()
        return winner.copy(
            commentsUrl = winner.commentsUrl ?: ranked.firstNotNullOfOrNull { it.commentsUrl },
            commentCount = winner.commentCount ?: ranked.firstNotNullOfOrNull { it.commentCount },
            score = winner.score ?: ranked.firstNotNullOfOrNull { it.score },
            isRead = group.any { it.isRead },
        )
    }

    /** Feed ids whose known articles have a median word count of at least 1500 (needs 3+ known counts). */
    fun inferLongFormFeeds(articles: List<RssArticle>): Set<Long> =
        articles
            .groupBy { it.feedId }
            .filter { (_, items) -> isInferredLongForm(items.mapNotNull { it.wordCount }) }
            .keys

    private fun isInferredLongForm(counts: List<Int>): Boolean {
        if (counts.size < INFERRED_LONG_FORM_MIN_SAMPLES) return false
        val sorted = counts.sorted()
        val mid = sorted.size / 2
        val median = if (sorted.size % 2 == 1) sorted[mid].toDouble() else (sorted[mid - 1] + sorted[mid]) / 2.0
        return median >= INFERRED_LONG_FORM_MEDIAN_WORDS
    }
}
