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
    private const val RECENT_WINDOW_MS = 72L * 60 * 60 * 1000L
    private const val FRESH_WINDOW_MS = 24L * 60 * 60 * 1000L
    private const val MAX_VOCAB_SIZE = 2000
    private const val EPOCHS = 40
    private const val LEARNING_RATE = 0.35
    private const val L2_LAMBDA = 0.01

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
        val weights = HashMap<String, Double>()
        var bias = 0.0

        if (samples.isEmpty()) {
            return TrainedModel(weights, bias, idf, posCount, negCount)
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
        return TrainedModel(weights, bias, idf, posCount, negCount)
    }

    /**
     * Builds a calm, topic-balanced Daily Digest from [articles] using local [signals].
     *
     * @param daySeed Deterministic seed for the day (defaults to YYYYMMDD) so the digest stays
     *   stable throughout the day and refreshes cleanly each morning.
     */
    internal fun buildDailyDigest(
        articles: List<RssArticle>,
        signals: List<RssArticleSignal>,
        nowMs: Long = System.currentTimeMillis(),
        maxItems: Int = DEFAULT_DIGEST_SIZE,
        maxPerFeed: Int = MAX_PER_FEED,
        daySeed: Long = currentDaySeed(nowMs),
    ): List<RssDigestEntry> {
        if (articles.isEmpty() || maxItems <= 0) return emptyList()

        val (vectors, idf) = buildTfIdfVectors(articles)
        val model = trainModel(vectors, idf, signals)
        val signalMap = signals.groupBy { it.articleId }

        // Exclude articles explicitly marked "Less like this" from today's digest.
        val nonDismissed =
            articles.filter { article ->
                val sigs = signalMap[article.id].orEmpty()
                sigs.none { it.type == RssSignalType.LESS_LIKE_THIS }
            }
        if (nonDismissed.isEmpty()) return emptyList()

        // Prefer unread articles from the last 72h; widen gracefully when few unread exist.
        val recentUnread =
            nonDismissed.filter { !it.isRead && (nowMs - it.publishedAt) <= RECENT_WINDOW_MS }
        val pool =
            when {
                recentUnread.size >= min(maxItems, 6) -> recentUnread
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
                val ageHours = ((nowMs - article.publishedAt).coerceAtLeast(0L)).toDouble() / 3_600_000.0
                val recencyBoost = exp(-ageHours / 36.0) * 0.22
                // Mild deterministic daily jitter so the digest doesn't lock onto one narrow groove.
                val jitter = (rng.nextDouble() - 0.5) * 0.08
                val finalScore = (modelProb * 0.78 + recencyBoost + jitter).coerceIn(0.0, 1.0)
                val reason = explainPick(article, vec, model, nowMs)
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
            }
        }

        // If feed caps left room and pool still has items, fill remaining slots cleanly.
        if (selected.size < maxItems) {
            for (candidate in scored) {
                if (selected.size >= maxItems) break
                if (candidate.article.id in selectedIds) continue
                selected +=
                    RssDigestEntry(
                        article = candidate.article,
                        score = candidate.score,
                        reason = candidate.reason,
                        isExplore = false,
                    )
                selectedIds += candidate.article.id
            }
        }

        return selected
    }

    private fun explainPick(
        article: RssArticle,
        vec: Map<String, Double>,
        model: TrainedModel,
        nowMs: Long,
    ): String {
        if (model.weights.isNotEmpty()) {
            val contributions =
                vec.entries
                    .filter { !it.key.startsWith("__feed:") }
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
        return if (nowMs - article.publishedAt <= FRESH_WINDOW_MS) {
            "Fresh today · ${article.feedTitle}"
        } else {
            "Balanced pick · ${article.feedTitle}"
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

    private data class ScoredCandidate(
        val article: RssArticle,
        val score: Double,
        val modelProb: Double,
        val reason: String,
    )
}
