package org.crux.rss

import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Implicit and explicit on-device reading signals (Aftergleam-inspired weights).
 * Scroll-past is intentionally never recorded so noise never swamps the local model.
 */
internal enum class RssSignalType(
    val weight: Double,
) {
    MORE_LIKE_THIS(0.95),
    READ_DEEPLY(0.90),
    SHARED(0.85),
    SAVED(0.60),
    OPENED(0.25),
    LESS_LIKE_THIS(-1.00),
    ;

    companion object {
        fun fromStored(raw: String?): RssSignalType? = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

internal data class RssArticleSignal(
    val articleId: String,
    val type: RssSignalType,
    val createdAt: Long,
)

internal data class RssDigestEntry(
    val article: RssArticle,
    val score: Double,
    val reason: String,
    val isExplore: Boolean = false,
)

/**
 * Fully on-device, zero-cloud RSS ranker and calm Daily Digest builder.
 *
 * Vectorizes article titles, snippets, and feed titles with TF-IDF, trains a lightweight
 * L2-regularized logistic regression model from local reading reactions, explains why each
 * article was picked, and builds a topic-balanced sampled Daily Digest so one noisy feed
 * never dominates.
 */
internal object RssDigestRanker {
    private const val DEFAULT_DIGEST_SIZE = 12
    private const val MAX_PER_FEED = 2
    private const val MIN_DIGEST_FLOOR = 6
    private const val DEPTH_REASON_THRESHOLD = 0.10
    private const val FRESH_WINDOW_MS = 24L * 60 * 60 * 1000L
    private const val MAX_VOCAB_SIZE = 2000
    private const val EPOCHS = 40
    private const val LEARNING_RATE = 0.35
    private const val L2_LAMBDA = 0.01
    private const val MIN_REASON_SUPPORT = 2

    private val STOPWORDS =
        setOf(
            "the", "and", "for", "that", "with", "this", "from", "your", "have", "are", "was", "were",
            "been", "will", "would", "could", "should", "about", "into", "over", "after", "before",
            "than", "then", "them", "they", "their", "there", "here", "when", "where", "what", "which",
            "who", "whom", "whose", "why", "how", "all", "any", "both", "each", "more", "most", "other",
            "some", "such", "only", "own", "same", "too", "very", "can", "just", "don", "now", "not",
            "but", "out", "new", "one", "two", "also", "its", "our", "you", "has", "had", "did", "does",
            "may", "might", "use", "using", "used", "via", "http", "https", "www", "com", "org", "net",
            "rss", "feed", "post", "article", "read", "blog", "news",
            // Pronouns and filler: they made reasons like "Matches your interest in his".
            "his", "her", "hers", "him", "she", "himself", "herself", "itself", "ours", "yours", "mine",
            "these", "those", "being", "because", "while", "still", "even", "much", "many", "yet", "get",
            "gets", "got", "say", "says", "said", "make", "makes", "made", "like", "way", "off", "let",
            "really", "back", "down", "again", "ever", "never", "every", "per", "upon", "within", "without",
            // Dates: deal and round-up titles carry them, and "december" is not an interest.
            "january", "february", "march", "april", "june", "july", "august", "september", "october",
            "november", "december", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday",
            "sunday", "today", "week", "month", "year",
        )

    private val TOKEN_REGEX = Regex("[\\p{L}\\p{N}]+")

    /**
     * Combines multiple signals for one article: an explicit [RssSignalType.LESS_LIKE_THIS] wins;
     * otherwise the strongest signal counts fully and additional same-sign signals add 15% each.
     */
    internal fun combinedLabel(signals: List<RssSignalType>): Double {
        if (signals.isEmpty()) return 0.0
        if (RssSignalType.LESS_LIKE_THIS in signals) return RssSignalType.LESS_LIKE_THIS.weight
        val sorted = signals.distinct().sortedByDescending { abs(it.weight) }
        val strongest = sorted.first().weight
        val extras = sorted.drop(1).filter { (it.weight > 0) == (strongest > 0) }.sumOf { it.weight * 0.15 }
        return (strongest + extras).coerceIn(-1.0, 1.0)
    }

    internal fun tokenizeArticle(article: RssArticle): Map<String, Double> {
        val counts = HashMap<String, Double>()
        fun addTokens(
            text: String,
            weight: Double,
            includeBigrams: Boolean,
        ) {
            val words =
                TOKEN_REGEX
                    .findAll(text.lowercase(Locale.ROOT))
                    .map { it.value }
                    .filter { it.length >= 3 && it !in STOPWORDS && !it.all(Char::isDigit) }
                    .toList()
            for (w in words) {
                counts[w] = (counts[w] ?: 0.0) + weight
            }
            if (includeBigrams && words.size >= 2) {
                for (i in 0 until words.lastIndex) {
                    val bg = "${words[i]} ${words[i + 1]}"
                    counts[bg] = (counts[bg] ?: 0.0) + weight * 0.65
                }
            }
        }
        addTokens(article.title, weight = 2.0, includeBigrams = true)
        addTokens(article.snippet, weight = 1.0, includeBigrams = false)
        // Soft feed affinity token so liked/disliked publications gently influence ranking.
        val feedKey =
            article.feedTitle
                .lowercase(Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{N}]+"), "_")
                .trim('_')
        if (feedKey.isNotEmpty()) {
            counts["__feed:$feedKey"] = 0.75
        }
        return counts
    }

    internal data class TrainedModel(
        val weights: Map<String, Double>,
        val bias: Double,
        val idf: Map<String, Double>,
        val positiveCount: Int,
        val negativeCount: Int,
        /** Terms in at least [MIN_REASON_SUPPORT] liked or read articles: the only ones a reason names. */
        val reasonTerms: Set<String> = emptySet(),
    )

    internal fun buildTfIdfVectors(articles: List<RssArticle>): Pair<Map<String, Map<String, Double>>, Map<String, Double>> {
        if (articles.isEmpty()) return emptyMap<String, Map<String, Double>>() to emptyMap()
        val rawTerms = articles.associate { it.id to tokenizeArticle(it) }
        val df = HashMap<String, Int>()
        rawTerms.values.forEach { termMap ->
            termMap.keys.forEach { term -> df[term] = (df[term] ?: 0) + 1 }
        }
        // Keep the most informative terms bounded to MAX_VOCAB_SIZE for fast mobile training.
        val keptTerms =
            if (df.size <= MAX_VOCAB_SIZE) {
                df.keys
            } else {
                df.entries
                    .sortedByDescending { it.value }
                    .take(MAX_VOCAB_SIZE)
                    .mapTo(HashSet()) { it.key }
            }
        val n = articles.size.toDouble()
        val idf = HashMap<String, Double>(keptTerms.size)
        keptTerms.forEach { term ->
            val docFreq = df[term] ?: 1
            idf[term] = ln((n + 1.0) / (docFreq + 1.0)) + 1.0
        }
        val vectors = HashMap<String, Map<String, Double>>(articles.size)
        rawTerms.forEach { (id, tfMap) ->
            val weighted = HashMap<String, Double>()
            var normSq = 0.0
            tfMap.forEach { (term, tf) ->
                val termIdf = idf[term] ?: return@forEach
                val v = (1.0 + ln(tf)) * termIdf
                weighted[term] = v
                normSq += v * v
            }
            val norm = sqrt(normSq)
            if (norm > 0.0) {
                val normalized = HashMap<String, Double>(weighted.size)
                weighted.forEach { (k, v) -> normalized[k] = v / norm }
                vectors[id] = normalized
            } else {
                vectors[id] = emptyMap()
            }
        }
        return vectors to idf
    }

    internal fun trainModel(
        vectors: Map<String, Map<String, Double>>,
        idf: Map<String, Double>,
        signals: List<RssArticleSignal>,
    ): TrainedModel {
        val byArticle = signals.groupBy { it.articleId }
        val samples =
            byArticle.mapNotNull { (articleId, list) ->
                val vec = vectors[articleId] ?: return@mapNotNull null
                if (vec.isEmpty()) return@mapNotNull null
                val label = combinedLabel(list.map { it.type })
                if (abs(label) < 0.05) return@mapNotNull null
                Triple(vec, if (label > 0.0) 1.0 else 0.0, abs(label))
            }
        val posCount = samples.count { it.second > 0.5 }
        val negCount = samples.count { it.second <= 0.5 }
        // One read article shares plenty of everyday words with others; naming them reads as nonsense
        // ("Matches your interest in last, asked"). A term must recur across liked articles first.
        val reasonTerms =
            samples
                .filter { it.second > 0.5 }
                .flatMap { it.first.keys }
                .filter { !it.startsWith("__feed:") }
                .groupingBy { it }
                .eachCount()
                .filterValues { it >= MIN_REASON_SUPPORT }
                .keys
        val weights = HashMap<String, Double>()
        var bias = 0.0

        if (samples.isEmpty()) {
            return TrainedModel(weights, bias, idf, posCount, negCount, reasonTerms)
        }

        if (posCount > 0 && negCount > 0) {
            // Full L2-regularized logistic regression trained on device.
            for (epoch in 0 until EPOCHS) {
                val lr = LEARNING_RATE / (1.0 + epoch * 0.05)
                val grads = HashMap<String, Double>()
                var biasGrad = 0.0
                var totalWeight = 0.0
                for ((vec, target, sampleWeight) in samples) {
                    val logit = dot(weights, vec) + bias
                    val pred = sigmoid(logit)
                    val err = (pred - target) * sampleWeight
                    biasGrad += err
                    vec.forEach { (term, value) ->
                        grads[term] = (grads[term] ?: 0.0) + err * value
                    }
                    totalWeight += sampleWeight
                }
                val invN = 1.0 / totalWeight.coerceAtLeast(1.0)
                bias -= lr * (biasGrad * invN)
                val allKeys = HashSet<String>(weights.keys).apply { addAll(grads.keys) }
                for (k in allKeys) {
                    val w = weights[k] ?: 0.0
                    val g = (grads[k] ?: 0.0) * invN + L2_LAMBDA * w
                    val next = w - lr * g
                    if (abs(next) < 1e-6) weights.remove(k) else weights[k] = next
                }
            }
        } else {
            // One-sided feedback (e.g., user has only liked/saved so far, or only disliked):
            // build a normalized prototype weight vector so ranking works from the very first reaction.
            var totalWeight = 0.0
            for ((vec, target, sampleWeight) in samples) {
                val sign = if (target > 0.5) 1.0 else -1.0
                vec.forEach { (term, value) ->
                    weights[term] = (weights[term] ?: 0.0) + sign * sampleWeight * value
                }
                totalWeight += sampleWeight
            }
            if (totalWeight > 0.0) {
                weights.keys.toList().forEach { k ->
                    weights[k] = (weights[k] ?: 0.0) / totalWeight * 4.0
                }
            }
        }
        return TrainedModel(weights, bias, idf, posCount, negCount, reasonTerms)
    }

    /**
     * Builds a calm, topic-balanced Daily Digest from [articles] using local [signals].
     *
     * @param daySeed Deterministic seed for the day (defaults to YYYYMMDD) so the digest stays
     *   stable throughout the day and refreshes cleanly each morning.
     * @param feedProfiles Depth hints per feed id (long-form, curated discussion). Feeds without an
     *   entry get a profile inferred from their known word counts; with no depth data at all the
     *   ranking reduces to taste plus recency.
     */
    internal fun buildDailyDigest(
        articles: List<RssArticle>,
        signals: List<RssArticleSignal>,
        nowMs: Long = System.currentTimeMillis(),
        maxItems: Int = DEFAULT_DIGEST_SIZE,
        maxPerFeed: Int = MAX_PER_FEED,
        daySeed: Long = currentDaySeed(nowMs),
        feedProfiles: Map<Long, FeedDepthProfile> = emptyMap(),
    ): List<RssDigestEntry> {
        if (articles.isEmpty() || maxItems <= 0) return emptyList()

        val (vectors, idf) = buildTfIdfVectors(articles)
        val model = trainModel(vectors, idf, signals)
        val signalMap = signals.groupBy { it.articleId }

        // "Less like this" on any copy of a story drops every copy; remaining copies merge into one.
        val dismissedIds =
            signalMap.filterValues { sigs -> sigs.any { it.type == RssSignalType.LESS_LIKE_THIS } }.keys
        val nonDismissed = DigestDepthScoring.dedupeByLink(articles, dismissedIds)
        if (nonDismissed.isEmpty()) return emptyList()

        val inferredLongForm = DigestDepthScoring.inferLongFormFeeds(articles)
        fun profileOf(article: RssArticle): FeedDepthProfile =
            feedProfiles[article.feedId] ?: FeedDepthProfile(isLongForm = article.feedId in inferredLongForm)

        // Prefer unread articles inside their feed's window (72h, or 168h for slow feeds); widen gracefully.
        val recentUnread =
            nonDismissed.filter {
                !it.isRead && (nowMs - it.publishedAt) <= DigestDepthScoring.poolWindowMs(profileOf(it).isSlow)
            }
        val pool =
            when {
                recentUnread.size >= min(maxItems, MIN_DIGEST_FLOOR) -> recentUnread
                nonDismissed.count { !it.isRead } >= 3 -> nonDismissed.filter { !it.isRead }
                else -> nonDismissed
            }

        val rng = Random(daySeed)
        val scored =
            pool.map { article ->
                val vec = vectors[article.id].orEmpty()
                val rawLogit = dot(model.weights, vec) + model.bias
                val modelProb =
                    if (model.weights.isEmpty()) {
                        0.5
                    } else {
                        sigmoid(rawLogit)
                    }
                val profile = profileOf(article)
                val ageHours = ((nowMs - article.publishedAt).coerceAtLeast(0L)).toDouble() / 3_600_000.0
                val depth = depthSignalsOf(article, profile)
                // Mild deterministic daily jitter so the digest doesn't lock onto one narrow groove.
                val jitter = (rng.nextDouble() - 0.5) * DigestDepthScoring.JITTER_RANGE
                val finalScore =
                    (
                        modelProb * DigestDepthScoring.MODEL_WEIGHT +
                            DigestDepthScoring.recencyBoost(ageHours, profile.isSlow) +
                            depth.prior + jitter
                    ).coerceIn(0.0, 1.0)
                val reason = explainPick(article, vec, model, nowMs, depth)
                ScoredCandidate(article = article, score = finalScore, modelProb = modelProb, reason = reason)
            }.sortedByDescending { it.score }

        // Topic/feed balancing: cap each feed so one high-volume feed never dominates the digest.
        val selected = mutableListOf<RssDigestEntry>()
        val feedCounts = HashMap<Long, Int>()
        val selectedIds = HashSet<String>()

        val reserveExplore = scored.size >= 6 && maxItems >= 5 && model.weights.isNotEmpty()
        val mainSlots = if (reserveExplore) maxItems - 1 else maxItems

        for (candidate in scored) {
            if (selected.size >= mainSlots) break
            val count = feedCounts[candidate.article.feedId] ?: 0
            if (count >= maxPerFeed) continue
            selected +=
                RssDigestEntry(
                    article = candidate.article,
                    score = candidate.score,
                    reason = candidate.reason,
                    isExplore = false,
                )
            feedCounts[candidate.article.feedId] = count + 1
            selectedIds += candidate.article.id
        }

        // Reserve 1 calm "Explore" slot from an underrepresented feed so discovery stays fresh.
        if (reserveExplore && selected.size < maxItems) {
            val exploreCandidate =
                scored
                    .filter { it.article.id !in selectedIds }
                    .sortedWith(
                        compareBy<ScoredCandidate> { feedCounts[it.article.feedId] ?: 0 }
                            .thenByDescending { it.article.publishedAt },
                    ).firstOrNull()
            if (exploreCandidate != null) {
                selected +=
                    RssDigestEntry(
                        article = exploreCandidate.article,
                        score = exploreCandidate.score,
                        reason = "Explore · ${exploreCandidate.article.feedTitle}",
                        isExplore = true,
                    )
                selectedIds += exploreCandidate.article.id
                feedCounts[exploreCandidate.article.feedId] = (feedCounts[exploreCandidate.article.feedId] ?: 0) + 1
            }
        }

        // Fill pass: remaining slots still respect the per-feed cap.
        fun fillRemaining(
            capped: Boolean,
            limit: Int,
        ) {
            for (candidate in scored) {
                if (selected.size >= limit) break
                if (candidate.article.id in selectedIds) continue
                val count = feedCounts[candidate.article.feedId] ?: 0
                if (capped && count >= maxPerFeed) continue
                selected +=
                    RssDigestEntry(
                        article = candidate.article,
                        score = candidate.score,
                        reason = candidate.reason,
                        isExplore = false,
                    )
                selectedIds += candidate.article.id
                feedCounts[candidate.article.feedId] = count + 1
            }
        }
        fillRemaining(capped = true, limit = maxItems)
        // Overflow pass ignores the cap only when the digest would otherwise be thinner than the floor.
        fillRemaining(capped = false, limit = min(maxItems, MIN_DIGEST_FLOOR))

        return selected
    }

    private fun explainPick(
        article: RssArticle,
        vec: Map<String, Double>,
        model: TrainedModel,
        nowMs: Long,
        depth: DepthSignals,
    ): String {
        if (model.weights.isNotEmpty()) {
            val contributions =
                vec.entries
                    .filter { !it.key.startsWith("__feed:") && it.key in model.reasonTerms }
                    .mapNotNull { (term, tfidf) ->
                        val w = model.weights[term] ?: return@mapNotNull null
                        val contrib = w * tfidf
                        if (contrib > 0.04) term to contrib else null
                    }.sortedByDescending { it.second }
                    .map { it.first }
                    .distinct()
                    .take(2)
            if (contributions.isNotEmpty()) {
                return "Matches your interest in ${contributions.joinToString(", ")}"
            }
            val feedKey =
                article.feedTitle
                    .lowercase(Locale.ROOT)
                    .replace(Regex("[^\\p{L}\\p{N}]+"), "_")
                    .trim('_')
            val feedWeight = model.weights["__feed:$feedKey"] ?: 0.0
            if (feedWeight > 0.15) {
                return "Because you read ${article.feedTitle}"
            }
        }
        depthReason(article, depth)?.let { return it }
        return if (nowMs - article.publishedAt <= FRESH_WINDOW_MS) {
            "Fresh today · ${article.feedTitle}"
        } else {
            "Balanced pick · ${article.feedTitle}"
        }
    }

    private fun depthSignalsOf(
        article: RssArticle,
        profile: FeedDepthProfile,
    ): DepthSignals {
        val length = DigestDepthScoring.lengthScore(article.wordCount, profile.isLongForm)
        val discussion =
            DigestDepthScoring.discussionScore(
                article.commentsUrl,
                article.commentCount,
                article.score,
                profile.isCuratedDiscussion,
            )
        return DepthSignals(length, discussion, DigestDepthScoring.depthPrior(length, discussion), profile)
    }

    private fun depthReason(
        article: RssArticle,
        depth: DepthSignals,
    ): String? {
        if (depth.prior < DEPTH_REASON_THRESHOLD) return null
        val site = discussionSiteOf(article.commentsUrl)
        val countsKnown = article.commentCount != null || article.score != null
        return if (depth.discussion >= depth.length) {
            when {
                site != null && countsKnown -> {
                    val figure =
                        article.commentCount?.let { "$it comments" } ?: "${article.score} points"
                    "Well discussed · $figure on ${site.displayName}"
                }
                depth.profile.isCuratedDiscussion && site == DiscussionSite.LOBSTERS -> "Top this week on Lobsters"
                depth.profile.isCuratedDiscussion -> "Best of Hacker News"
                else -> null
            }
        } else {
            val words = article.wordCount
            when {
                words != null -> "Long read · ${ArticleTextMetrics.readingMinutes(words)} min · ${article.feedTitle}"
                depth.profile.isLongForm -> "Long-form · ${article.feedTitle}"
                else -> null
            }
        }
    }

    internal fun currentDaySeed(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return cal.get(Calendar.YEAR) * 10000L + (cal.get(Calendar.MONTH) + 1) * 100L + cal.get(Calendar.DAY_OF_MONTH)
    }

    private fun dot(
        weights: Map<String, Double>,
        vec: Map<String, Double>,
    ): Double {
        var sum = 0.0
        for ((k, v) in vec) {
            val w = weights[k] ?: continue
            sum += w * v
        }
        return sum
    }

    private fun sigmoid(x: Double): Double = 1.0 / (1.0 + exp(-x.coerceIn(-20.0, 20.0)))

    private data class DepthSignals(
        val length: Double,
        val discussion: Double,
        val prior: Double,
        val profile: FeedDepthProfile,
    )

    private data class ScoredCandidate(
        val article: RssArticle,
        val score: Double,
        val modelProb: Double,
        val reason: String,
    )
}
