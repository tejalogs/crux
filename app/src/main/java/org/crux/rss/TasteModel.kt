package org.crux.rss

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/** What the reader's signals say about words. Learned and kept on this phone only. */
internal data class Taste(
    val weights: Map<String, Double> = emptyMap(),
    /** How much there is to go by: articles with a real signal, weak and old ones counting less. */
    val evidence: Double = 0.0,
    /** Terms that recur across liked articles and are not everyday words: the only ones a reason names. */
    val interests: Set<String> = emptySet(),
) {
    /** 0 without signals, half of what it can be after ten, near 1 after very many. */
    val confidence: Double get() = evidence / (evidence + HALF_CONFIDENT_AFTER)

    private companion object {
        const val HALF_CONFIDENT_AFTER = 10.0
    }
}

/** What the reader did with the stories of one feed. */
internal data class FeedTaste(
    val liked: Int = 0,
    val disliked: Int = 0,
    val thumbsUp: Int = 0,
    val readLately: Int = 0,
) {
    /** From -0.5 (never liked) over 0 (nothing known) to 0.5; careful while there is little to go by. */
    val lean: Double get() = (liked + 1.0) / (liked + disliked + 2.0) - 0.5
}

private data class TasteSample(
    val articleId: String,
    val vector: Map<String, Double>,
    val isLiked: Boolean,
    val weight: Double,
)

private const val EPOCHS = 40
private const val LEARNING_RATE = 0.35
private const val L2_LAMBDA = 0.01
private const val MIN_LABEL = 0.05
private const val EXTRA_SIGNAL_SHARE = 0.15
private const val TASTE_HALF_LIFE_DAYS = 90.0
internal const val LATELY_DAYS = 30.0
private const val MIN_ARTICLES_PER_INTEREST = 2

/** A word in more than this share of all other stories is an everyday word, not an interest. */
private const val EVERYDAY_SHARE = 0.10
private const val MIN_STORIES_TO_JUDGE_WORDS = 20

/** A named interest has to be a real part of why the story scored. */
private const val MIN_INTEREST_SHARE = 0.10
private const val MAX_NAMED_INTERESTS = 2

/**
 * All signals of one article as one number: a thumb down always wins; otherwise the strongest counts
 * fully and every other one of the same sign adds a little. Opening alone is neither good nor bad.
 */
internal fun combinedLabel(signals: List<RssSignalType>): Double {
    if (RssSignalType.LESS_LIKE_THIS in signals) return RssSignalType.LESS_LIKE_THIS.weight
    val sorted = signals.distinct().sortedByDescending { abs(it.weight) }
    val strongest = sorted.firstOrNull()?.weight ?: return 0.0
    val extras = sorted.drop(1).filter { (it.weight > 0) == (strongest > 0) }.sumOf { it.weight * EXTRA_SIGNAL_SHARE }
    return (strongest + extras).coerceIn(-1.0, 1.0)
}

internal fun learnTaste(
    text: TextVectors,
    signals: List<RssArticleSignal>,
    nowMs: Long,
): Taste {
    val samples = samplesFrom(text, signals, nowMs)
    if (samples.isEmpty()) return Taste()
    val oneSided = samples.all { it.isLiked } || samples.none { it.isLiked }
    return Taste(
        weights = if (oneSided) typicalWeights(samples) else trainedWeights(samples),
        evidence = samples.sumOf { it.weight },
        interests = interestsIn(text, samples),
    )
}

private fun samplesFrom(
    text: TextVectors,
    signals: List<RssArticleSignal>,
    nowMs: Long,
): List<TasteSample> =
    signals.groupBy { it.articleId }.mapNotNull { (articleId, given) ->
        val vector = text.byArticle[articleId]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val label = combinedLabel(given.map { it.type })
        if (abs(label) < MIN_LABEL) return@mapNotNull null
        // Interests change: what was liked three months ago counts half.
        val ageDays = (nowMs - given.maxOf { it.createdAt }).coerceAtLeast(0L) / MS_PER_DAY
        TasteSample(articleId, vector, isLiked = label > 0, weight = abs(label) * 0.5.pow(ageDays / TASTE_HALF_LIFE_DAYS))
    }

/** With likes only, or dislikes only, there is nothing to tell apart: the typical liked article is the model. */
private fun typicalWeights(samples: List<TasteSample>): Map<String, Double> {
    val sign = if (samples.first().isLiked) 1.0 else -1.0
    val total = samples.sumOf { it.weight }
    val sums = HashMap<String, Double>()
    samples.forEach { sample -> sample.vector.forEach { (term, value) -> sums.merge(term, sign * sample.weight * value / total, Double::plus) } }
    return sums
}

/** L2-regularised logistic regression, small enough to run at every change. */
private fun trainedWeights(samples: List<TasteSample>): Map<String, Double> {
    val total = samples.sumOf { it.weight }.coerceAtLeast(Double.MIN_VALUE)
    var weights: Map<String, Double> = emptyMap()
    var bias = 0.0
    repeat(EPOCHS) { epoch ->
        val rate = LEARNING_RATE / (1.0 + epoch * 0.05)
        val pull = HashMap<String, Double>()
        var biasPull = 0.0
        samples.forEach { sample ->
            val predicted = sigmoid(weights.dot(sample.vector) + bias)
            val error = (predicted - if (sample.isLiked) 1.0 else 0.0) * sample.weight / total
            biasPull += error
            sample.vector.forEach { (term, value) -> pull.merge(term, error * value, Double::plus) }
        }
        bias -= rate * biasPull
        weights = (weights.keys + pull.keys).associateWith { term ->
            val weight = weights[term] ?: 0.0
            weight - rate * ((pull[term] ?: 0.0) + L2_LAMBDA * weight)
        }
    }
    return weights
}

/**
 * One read article shares plenty of everyday words with others, and naming them reads as nonsense
 * ("Matches your interest in last, asked"). So a term must name a subject, recur across liked articles,
 * stand in the title of one, and be rare elsewhere.
 */
private fun interestsIn(
    text: TextVectors,
    samples: List<TasteSample>,
): Set<String> {
    val liked = samples.filter { it.isLiked }
    val inTitles = liked.flatMapTo(HashSet()) { text.titleTerms[it.articleId].orEmpty() }
    val recurring =
        liked
            .flatMap { it.vector.keys }
            .filter { it in inTitles && namesASubject(it) }
            .groupingBy { it }
            .eachCount()
            .filterValues { it >= MIN_ARTICLES_PER_INTEREST }
            .keys
    val judged = samples.mapTo(HashSet()) { it.articleId }
    val others = text.byArticle.filterKeys { it !in judged }.values
    if (others.size < MIN_STORIES_TO_JUDGE_WORDS) return recurring
    return recurring.filterTo(HashSet()) { term -> others.count { term in it } <= others.size * EVERYDAY_SHARE }
}

/** The reader's interests that this article has in its title, strongest first; each word is named once. */
internal fun Taste.interestsMetBy(
    vector: Map<String, Double>,
    titleTerms: Set<String>,
): List<String> {
    val gains = vector.mapValues { (term, value) -> value * (weights[term] ?: 0.0) }.filterValues { it > 0.0 }
    val total = gains.values.sum()
    return gains.entries
        .filter { it.key in interests && it.key in titleTerms && it.value >= total * MIN_INTEREST_SHARE }
        .sortedByDescending { it.value }
        .map { it.key }
        .fold(emptyList<String>()) { named, term ->
            val isNamed = named.any { other -> term.split(' ').any { it in other.split(' ') } }
            if (isNamed) named else named + term
        }.take(MAX_NAMED_INTERESTS)
}

/**
 * Each article's place among the others by taste, from 0 (last) to 1 (first); equals share the middle of
 * their places. The bare model output hardly differs between articles, however much has been read.
 */
internal fun Taste.placesOf(vectors: Map<String, Map<String, Double>>): Map<String, Double> {
    if (weights.isEmpty() || vectors.size < 2) return vectors.mapValues { MIDDLE_PLACE }
    val scores = vectors.mapValues { (_, vector) -> weights.dot(vector) }
    val sorted = scores.values.sorted()
    val placeOf =
        sorted.withIndex().groupBy({ it.value }, { it.index }).mapValues { (_, places) ->
            (places.first() + places.last()) / 2.0 / sorted.lastIndex
        }
    return scores.mapValues { (_, score) -> placeOf.getValue(score) }
}

internal const val MIDDLE_PLACE = 0.5

/** Only feeds with a signal have an entry, an opened story included: such a feed is not new to the reader. */
internal fun feedTastesFrom(
    articles: List<RssArticle>,
    signals: List<RssArticleSignal>,
    nowMs: Long,
): Map<Long, FeedTaste> {
    val feedOf = articles.associate { it.id to it.feedId }
    return signals
        .filter { it.articleId in feedOf }
        .groupBy { feedOf.getValue(it.articleId) }
        .mapValues { (_, ofFeed) ->
            val labels = ofFeed.groupBy { it.articleId }.values.map { given -> combinedLabel(given.map { it.type }) }
            FeedTaste(
                liked = labels.count { it > MIN_LABEL },
                disliked = labels.count { it < -MIN_LABEL },
                thumbsUp = ofFeed.count { it.type == RssSignalType.MORE_LIKE_THIS },
                readLately = ofFeed.count { it.type == RssSignalType.READ_DEEPLY && nowMs - it.createdAt <= LATELY_DAYS * MS_PER_DAY },
            )
        }
}

/** Walks the shorter side: [vector] has a few dozen terms, the weights have thousands. */
private fun Map<String, Double>.dot(vector: Map<String, Double>): Double = vector.entries.sumOf { (term, value) -> value * (this[term] ?: 0.0) }

private fun sigmoid(x: Double): Double = 1.0 / (1.0 + exp(-x.coerceIn(-20.0, 20.0)))
