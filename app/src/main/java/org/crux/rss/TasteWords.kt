package org.crux.rss

import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

/** Words that say nothing about a story's subject. */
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

/**
 * Words that may well help to rank, but name no subject: "Matches your interest in problem" says nothing.
 */
private val TOO_GENERAL_TO_NAME =
    setOf(
        "life", "lives", "live", "living", "world", "people", "person", "human", "humans", "men", "women", "man", "woman", "child", "children",
        "time", "times", "day", "days", "weeks", "months", "years", "decade", "century", "age", "ago", "now", "future", "past", "history",
        "thing", "things", "problem", "problems", "question", "questions", "answer", "answers", "idea", "ideas", "case", "cases", "fact", "facts",
        "part", "parts", "place", "places", "end", "start", "beginning", "power", "story", "stories", "guide", "lesson", "lessons", "reason", "reasons",
        "know", "knows", "known", "think", "thinks", "thinking", "need", "needs", "want", "wants", "find", "finds", "found", "help", "helps",
        "work", "works", "working", "look", "looks", "looking", "take", "takes", "taking", "come", "comes", "coming", "goes", "going", "keep",
        "give", "gives", "turn", "turns", "show", "shows", "tell", "tells", "call", "calls", "change", "changes", "changed", "changing", "become",
        "becomes", "feel", "learn", "learned", "try", "trying", "bring", "brings", "build", "building", "built", "run", "running", "talk", "move",
        "good", "better", "best", "bad", "worse", "worst", "great", "big", "bigger", "small", "little", "long", "short", "high", "low", "old", "young",
        "first", "second", "third", "last", "next", "early", "late", "latest", "right", "wrong", "real", "true", "full", "free", "open", "easy", "hard",
        "important", "different", "simple", "possible", "modern", "whole", "around", "between", "against", "under", "through", "during", "without",
        "less", "least", "few", "lot", "lots", "almost", "already", "always", "often", "maybe", "perhaps", "another", "something", "nothing",
        "everything", "anything", "everyone", "someone", "must", "shall", "cannot", "isn", "doesn", "didn", "won", "let", "review", "interview", "report",
        "three", "four", "five", "six", "seven", "eight", "nine", "ten", "hundred", "thousand", "million", "billion", "part", "update", "study",
    )

/** True for a word, or a pair with a word, that names a subject. */
internal fun namesASubject(term: String): Boolean = term.split(' ').any { it !in TOO_GENERAL_TO_NAME }

private val TOKEN_REGEX = Regex("[\\p{L}\\p{N}]+")
private val NOT_IN_A_KEY = Regex("[^\\p{L}\\p{N}]+")

/** Marks the term that stands for an article's feed, so that it is never taken for a word. */
internal const val FEED_TERM = "__feed:"

private const val MAX_VOCAB_SIZE = 2000
private const val TITLE_WEIGHT = 2.0
private const val PAIR_WEIGHT = 0.65 * TITLE_WEIGHT
private const val FEED_WEIGHT = 0.75

/** The words of [text] that carry meaning, in lower case and in their order. */
internal fun contentWords(text: String): List<String> =
    TOKEN_REGEX
        .findAll(text.lowercase(Locale.ROOT))
        .map { it.value }
        .filter { it.length >= 3 && it !in STOPWORDS && !it.all(Char::isDigit) }
        .toList()

/** The words of [title] and its pairs of neighbours: what the article says it is about. */
internal fun titleTermsOf(title: String): Set<String> {
    val words = contentWords(title)
    return (words + words.zipWithNext { a, b -> "$a $b" }).toSet()
}

/** Words of the title and summary, pairs of title words, and the feed, each with its weight. */
internal fun tokenizeArticle(article: RssArticle): Map<String, Double> {
    val title = contentWords(article.title)
    // The feed itself is a soft term, so liked and disliked publications gently influence the ranking.
    val feedKey = article.feedTitle.lowercase(Locale.ROOT).replace(NOT_IN_A_KEY, "_").trim('_')
    val weighted =
        title.map { it to TITLE_WEIGHT } +
            title.zipWithNext { a, b -> "$a $b" to PAIR_WEIGHT } +
            contentWords(article.snippet).map { it to 1.0 }
    val words = weighted.groupingBy { it.first }.fold(0.0) { sum, (_, weight) -> sum + weight }
    return if (feedKey.isEmpty()) words else words + (FEED_TERM + feedKey to FEED_WEIGHT)
}

/** Articles as lists of weighted words of equal length, so that they can be compared. */
internal data class TextVectors(
    val byArticle: Map<String, Map<String, Double>>,
    val titleTerms: Map<String, Set<String>> = emptyMap(),
)

internal fun textVectorsOf(articles: List<RssArticle>): TextVectors {
    if (articles.isEmpty()) return TextVectors(emptyMap())
    val terms = articles.associate { it.id to tokenizeArticle(it) }
    val seenIn = terms.values.flatMap { it.keys }.groupingBy { it }.eachCount()
    // Only the most common terms are kept, which bounds the work on a phone.
    val kept = seenIn.entries.sortedByDescending { it.value }.take(MAX_VOCAB_SIZE)
    val rarity = kept.associate { (term, count) -> term to ln((articles.size + 1.0) / (count + 1.0)) + 1.0 }
    return TextVectors(
        byArticle = terms.mapValues { (_, counts) -> unitVector(counts, rarity) },
        titleTerms = articles.associate { it.id to titleTermsOf(it.title) },
    )
}

private fun unitVector(
    counts: Map<String, Double>,
    rarity: Map<String, Double>,
): Map<String, Double> {
    val raw =
        buildMap {
            counts.forEach { (term, count) -> rarity[term]?.let { put(term, (1.0 + ln(count)) * it) } }
        }
    val length = sqrt(raw.values.sumOf { it * it })
    return if (length > 0.0) raw.mapValues { it.value / length } else emptyMap()
}
