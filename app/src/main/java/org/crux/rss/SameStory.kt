package org.crux.rss

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Finds articles about the same event in different feeds, by the words of their titles and summaries.
 * All three limits have to be met; they were set on real headlines, and any one alone joins strangers.
 */
internal class StoryMatcher(
    articles: List<RssArticle>,
) {
    private class Words(
        val title: Set<String>,
        val weights: Map<String, Double>,
    )

    private val words: Map<String, Words> = wordsOf(articles)

    /** Two feeds reporting one event within three days. Never within one feed: its posts share words anyway. */
    fun isSameEvent(
        a: RssArticle,
        b: RssArticle,
    ): Boolean {
        if (a.feedId == b.feedId || abs(a.publishedAt - b.publishedAt) > EVENT_SPAN_MS) return false
        val first = words[a.id] ?: return false
        val second = words[b.id] ?: return false
        val shared = first.title.count { it in second.title }
        return shared >= MIN_SHARED_WORDS &&
            overlap(shared, first, second) >= MIN_EVENT_OVERLAP &&
            likeness(first.weights, second.weights) >= MIN_EVENT_LIKENESS
    }

    /** Parts of one series in one feed: nearly the same title. */
    fun isSameSeries(
        a: RssArticle,
        b: RssArticle,
    ): Boolean {
        if (a.feedId != b.feedId) return false
        val first = words[a.id] ?: return false
        val second = words[b.id] ?: return false
        val shared = first.title.count { it in second.title }
        return shared >= MIN_SERIES_WORDS && overlap(shared, first, second) >= MIN_SERIES_OVERLAP
    }

    private fun overlap(
        shared: Int,
        a: Words,
        b: Words,
    ): Double = shared.toDouble() / (a.title.size + b.title.size - shared).coerceAtLeast(1)

    private fun likeness(
        a: Map<String, Double>,
        b: Map<String, Double>,
    ): Double = a.entries.sumOf { (word, weight) -> weight * (b[word] ?: 0.0) }

    private fun wordsOf(articles: List<RssArticle>): Map<String, Words> {
        val titles = articles.associate { it.id to stemsOf(it.title) }
        val counts = articles.associate { it.id to (titles.getValue(it.id) + stemsOf(it.snippet)).groupingBy { w -> w }.eachCount() }
        val seenIn = counts.values.flatMap { it.keys }.groupingBy { it }.eachCount()
        return articles.associate { article ->
            val raw =
                counts.getValue(article.id).mapValues { (word, count) ->
                    (1.0 + ln(count.toDouble())) * (ln((counts.size + 1.0) / (seenIn.getValue(word) + 1.0)) + 1.0)
                }
            val length = sqrt(raw.values.sumOf { it * it })
            article.id to Words(titles.getValue(article.id).toSet(), if (length > 0) raw.mapValues { it.value / length } else emptyMap())
        }
    }

    private companion object {
        const val EVENT_SPAN_MS = 72L * 3_600_000L
        const val MIN_SHARED_WORDS = 3
        const val MIN_EVENT_OVERLAP = 0.20
        const val MIN_EVENT_LIKENESS = 0.18
        const val MIN_SERIES_WORDS = 2
        const val MIN_SERIES_OVERLAP = 0.60
    }
}

private fun stemsOf(text: String): List<String> = contentWords(text).map(::stemOf)

/** Cuts common English endings, so that "bans" and "banned" meet. Rough on purpose: it only has to be the same twice. */
internal fun stemOf(word: String): String =
    when {
        word.length > 5 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 6 && word.endsWith("ing") -> word.dropLast(3).withoutDoubledEnd()
        word.length > 5 && word.endsWith("ed") -> word.dropLast(2).withoutDoubledEnd()
        word.length > 4 && ES_ENDINGS.any(word::endsWith) -> word.dropLast(2)
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }

private val ES_ENDINGS = listOf("sses", "xes", "ches", "shes")

private fun String.withoutDoubledEnd(): String =
    if (length > 3 && this[lastIndex] == this[lastIndex - 1] && last() !in "ls") dropLast(1) else this
