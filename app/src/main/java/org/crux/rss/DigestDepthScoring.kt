package org.crux.rss

import java.util.Locale
import kotlin.math.ln
import kotlin.math.min

/**
 * Pure scoring helpers that let the Daily Digest favour depth (whole articles and well-discussed
 * stories) over churn. [storyScore] is the part of the score that is the same for every reader; see
 * [RssDigestRanker.buildDailyDigest] for what the reader's own taste adds.
 */
internal object DigestDepthScoring {
    private const val START_SHARE = 0.35
    private const val DEPTH_SHARE = 0.30
    private const val RARE_FEED_SHARE = 0.15
    private const val FRESHNESS_SHARE = 0.20

    /** Length score by words, straight lines in between: a stub, a short piece, a full one, a transcript. */
    private val LENGTH_ANCHORS = listOf(150 to 0.1, 600 to 0.7, 1_000 to 1.0, 4_000 to 1.0, 12_000 to 0.5)
    const val UNKNOWN_WORDS_SCORE = 0.5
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

    /** A feed whose texts are nearly all shorter than this carries teasers, not articles. */
    const val TEASER_WORDS = 150
    private const val TEASER_SHARE = 0.8

    /**
     * Longer is better only up to a point: a 16,000-word transcript is not a better read than an essay.
     * Unknown length (null) is neutral, or a little better in a feed known for long pieces.
     */
    fun lengthScore(
        words: Int?,
        isLongFormFeed: Boolean,
    ): Double {
        if (words == null) return if (isLongFormFeed) UNKNOWN_WORDS_LONG_FORM_SCORE else UNKNOWN_WORDS_SCORE
        val next = LENGTH_ANCHORS.indexOfFirst { words <= it.first }
        if (next == 0) return LENGTH_ANCHORS.first().second
        if (next < 0) return LENGTH_ANCHORS.last().second
        val (fromWords, from) = LENGTH_ANCHORS[next - 1]
        val (toWords, to) = LENGTH_ANCHORS[next]
        return from + (to - from) * (words - fromWords) / (toWords - fromWords)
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

    /** Either depth signal counts; both count a little more. */
    fun depth(
        length: Double,
        discussion: Double,
    ): Double = 1.0 - (1.0 - length) * (1.0 - discussion)

    /** How good an offer a story is for anyone, from 0 to 1. The kind of piece lowers everything else with it. */
    fun storyScore(
        type: ArticleType,
        depth: Double,
        rhythm: FeedRhythm,
        ageDays: Double,
        freshness: Double = rhythm.freshness(ageDays),
    ): Double =
        type.factor *
            (START_SHARE + DEPTH_SHARE * depth + RARE_FEED_SHARE * rhythm.rareness + FRESHNESS_SHARE * freshness)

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
            .filterValues { items ->
                val counts = items.mapNotNull { it.wordCount?.toDouble() }
                counts.size >= INFERRED_LONG_FORM_MIN_SAMPLES && counts.median() >= INFERRED_LONG_FORM_MEDIAN_WORDS
            }.keys

    /**
     * Feeds that carry a line or two of each article. Counts of pages read in full are left out: they say
     * nothing about the feed. A blog of short notes has a longer post now and then, so nearly all have to be short.
     * With one or two short texts nothing shows yet that the feed carries whole articles, so it counts too.
     */
    fun teaserFeeds(articles: List<RssArticle>): Set<Long> =
        articles
            .groupBy { it.feedId }
            .filterValues { items -> isTeaserFeed(items.filter { it.cachedFullHtml == null }.mapNotNull { it.wordCount }) }
            .keys

    fun isTeaserFeed(wordCounts: List<Int>): Boolean =
        wordCounts.isNotEmpty() && wordCounts.count { it < TEASER_WORDS } >= wordCounts.size * TEASER_SHARE

    /** Feeds that have carried at least one whole article, so that a short text in them is a short piece and no extract. */
    fun feedsWithWholeTexts(articles: List<RssArticle>): Set<Long> =
        articles.filter { it.cachedFullHtml == null && (it.wordCount ?: 0) >= FULL_BODY_MIN_WORDS }.mapTo(HashSet()) { it.feedId }

    /** Words of the whole article, or null when only its teaser was counted. */
    fun wordsOfWholePiece(
        article: RssArticle,
        isTeaserFeed: Boolean,
    ): Int? = article.wordCount?.takeIf { !isTeaserFeed || article.cachedFullHtml != null || it >= FULL_BODY_MIN_WORDS }
}
