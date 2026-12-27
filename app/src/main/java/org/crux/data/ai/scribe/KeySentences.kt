package org.crux.data.ai.scribe

import kotlin.math.ln
import kotlin.math.sqrt

/** How often each word stands in a sentence, rare words counting more, for comparing sentences. */
internal class WordVector(
    val weights: Map<String, Double>,
) {
    val size: Double = sqrt(weights.values.sumOf { it * it })

    fun likeness(other: WordVector): Double {
        if (size == 0.0 || other.size == 0.0) return 0.0
        val (small, large) = if (weights.size <= other.weights.size) weights to other.weights else other.weights to weights
        return small.entries.sumOf { (word, weight) -> weight * (large[word] ?: 0.0) } / (size * other.size)
    }
}

internal data class RankedSentence(
    val sentence: ArticleSentence,
    /** Its place among all sentences, to put chosen ones back in the article's order. */
    val place: Int,
    /** How much the rest of the article talks about the same thing, 0 to 1. */
    val centrality: Double,
    /** How good it would be if nothing counted against it, 0 to 1. */
    val worth: Double,
    val penalty: Double,
    val vector: WordVector,
) {
    val score: Double get() = worth - penalty
    val words: Int = wordCount(sentence.text)
}

/** Finds the sentences that say the most on their own. They are picked, never rewritten. */
internal object KeySentences {
    const val MOST: Int = 5
    private const val WORTH_SHOWING = 0.30
    private const val SENTENCES_READ = 300
    private const val TOO_ALIKE = 0.5
    private const val LINKED = 0.1
    private const val DAMPING = 0.85
    private const val ROUNDS = 30
    private const val TITLE_WORDS_NEEDED = 4
    private const val SURNAME_ALONE = 0.15

    // Sums to 1. Where a sentence stands and what the title says matter as much as centrality:
    // for news, centrality alone is hardly better than taking the opening lines.
    private const val CENTRALITY = 0.25
    private const val TITLE = 0.20
    private const val POSITION = 0.20
    private const val OPENS_PARAGRAPH = 0.05
    private const val LENGTH = 0.15
    private const val SUBSTANCE = 0.15

    private val CapitalWord = Regex("\\p{Lu}[\\p{L}’'-]+")
    private val Digit = Regex("\\p{Nd}")
    private val Finding =
        Regex(
            "\\b(?:found|finds?|shows?|showed|shown|suggests?|means?|because|discovered|reveal(?:s|ed)?|concluded|" +
                "the (?:main|key|biggest|real|most) |turns out|results? in|caus(?:e|es|ed)|led to|leads to|important|" +
                "depends? on|requires?|without|rather than|instead of|only when|more than|less than|faster than|better than)\\b",
            RegexOption.IGNORE_CASE,
        )

    /** The first sentences of [article], each with its score. */
    fun rank(article: Article): List<RankedSentence> {
        val sentences = article.sentences.take(SENTENCES_READ)
        val words = sentences.map { contentWords(it.text, article.isEnglish) }
        val vectors = vectors(words)
        val central = centrality(vectors)
        val title = contentWords(article.source.title, article.isEnglish).toSet()
        val positions = positions(article)
        return sentences.mapIndexed { place, sentence ->
            val overlap = titleOverlap(title, words[place])
            val worth =
                CENTRALITY * central[place] + TITLE * overlap + POSITION * (positions[sentence.block] ?: 0.0) +
                    (if (sentence.placeInBlock == 0) OPENS_PARAGRAPH else 0.0) +
                    LENGTH * lengthValue(sentence.text) + SUBSTANCE * substance(sentence.text, article.isEnglish)
            RankedSentence(sentence, place, central[place], worth, penalty(article, sentence), vectors[place])
        }
    }

    /** The best sentences that say different things and fit the copy limit, the best one first. */
    fun pick(
        article: Article,
        ranked: List<RankedSentence>,
    ): List<RankedSentence> {
        val most = if (PostLimits.isShortArticle(article.words) && !article.isSocialPost) 1 else MOST
        val good = ranked.filter { isOffered(article, it) && (article.isSocialPost || it.score >= WORTH_SHOWING) }
        return chooseDifferent(good, most, article.copiedWordLimit).ifEmpty { listOfNotNull(ownVoice(article, ranked)) }
    }

    private fun isOffered(
        article: Article,
        ranked: RankedSentence,
    ): Boolean {
        val isOwnText = isWritersOwn(ranked) || article.isSocialPost
        return isOwnText && ranked.penalty < SentencePenalties.EXCLUDED && ranked.words <= PostLimits.QUOTE_WORDS
    }

    private fun isWritersOwn(ranked: RankedSentence): Boolean =
        ranked.sentence.kind != BlockKind.Quote && ranked.sentence.kind != BlockKind.Speech

    /** A personal essay says everything as "I": then one such line is offered, to be quoted. */
    fun ownVoice(
        article: Article,
        ranked: List<RankedSentence>,
        without: Set<String> = emptySet(),
    ): RankedSentence? {
        if (!article.isEnglish) return null
        val hasWriter = personName(article.source).isNotEmpty()
        val limit = minOf(PostLimits.QUOTE_WORDS, article.copiedWordLimit)
        return ranked
            .filter { isWritersOwn(it) && it.words <= limit && it.sentence.text !in without }
            .filter { (hasWriter || !SentencePenalties.needsItsWriter(it.sentence.text)) && '…' !in it.sentence.text }
            .filter { it.worth >= WORTH_SHOWING && !repeatsTitle(article, it.sentence.text) }
            .filter { SentencePenalties.brokenness(it.sentence.text) + SentencePenalties.contextLoss(it.sentence.text) == 0.0 }
            .maxByOrNull { it.worth + voiceValue(it.sentence.text) }
    }

    /** What makes a line worth quoting is the person in it more than a date or a figure. */
    private fun voiceValue(text: String): Double =
        (if (SentencePenalties.speaksAsSomebody(text)) 0.1 else 0.0) - (if (Digit.containsMatchIn(text)) 0.15 else 0.0)

    /** Each next line has to be good and unlike those already taken (maximal marginal relevance). */
    private tailrec fun chooseDifferent(
        candidates: List<RankedSentence>,
        most: Int,
        wordsLeft: Int,
        chosen: List<RankedSentence> = emptyList(),
    ): List<RankedSentence> {
        if (chosen.size >= most) return chosen
        val next =
            candidates
                .filter { it.words <= wordsLeft }
                .map { it to (chosen.maxOfOrNull { other -> it.vector.likeness(other.vector) } ?: 0.0) }
                .filter { (_, likeness) -> likeness <= TOO_ALIKE }
                .maxByOrNull { (candidate, likeness) -> 0.7 * candidate.score - 0.3 * likeness }
                ?.first ?: return chosen
        return chooseDifferent(candidates - next, most, wordsLeft - next.words, chosen + next)
    }

    private fun penalty(
        article: Article,
        sentence: ArticleSentence,
    ): Double {
        // A teaser's one line often comes without its full stop.
        val text = if (isTeaserLine(article, sentence)) sentence.text + "." else sentence.text
        return when {
            repeatsTitle(article, text) -> 1.0
            article.isSocialPost -> SocialPenalties.of(text)
            speaksOfPublisher(article, sentence) -> SentencePenalties.EXCLUDED
            else -> SentencePenalties.of(text, article.isEnglish) + if (usesSurnameAlone(article, text)) SURNAME_ALONE else 0.0
        }
    }

    private fun isTeaserLine(
        article: Article,
        sentence: ArticleSentence,
    ): Boolean =
        PostLimits.isShortArticle(article.words) && sentence.kind == BlockKind.Paragraph &&
            sentence.text == article.blocks[sentence.block].text && sentence.text.last().isLetterOrDigit()

    /** "Hale found that" tells a reader nothing who has not met Dr. Mira Hale further up. */
    private fun usesSurnameAlone(
        article: Article,
        text: String,
    ): Boolean =
        article.isEnglish &&
            CapitalWord
                .findAll(text)
                .map { it.value.removeSuffix("’s").removeSuffix("'s") }
                .filter { it !in article.source.title }
                .mapNotNull { article.fullNames[it] }
                .any { fullNames -> fullNames.none { it in text } }

    private fun repeatsTitle(
        article: Article,
        text: String,
    ): Boolean = article.source.title.isNotBlank() && letters(text) == letters(article.source.title)

    private fun letters(text: String): String = text.filter(Char::isLetterOrDigit).lowercase()

    /** "Example Institute conducts research for..." near the end is about the site, not the subject. */
    private fun speaksOfPublisher(
        article: Article,
        sentence: ArticleSentence,
    ): Boolean {
        val site = article.source.siteName
        return site.isNotBlank() && sentence.block * 10 > article.blocks.size * 7 &&
            sentence.text.removePrefix("The ").startsWith(site, ignoreCase = true)
    }

    private fun titleOverlap(
        title: Set<String>,
        words: List<String>,
    ): Double {
        if (title.isEmpty()) return 0.0
        return (title.intersect(words.toSet()).size.toDouble() / minOf(title.size, TITLE_WORDS_NEEDED)).coerceAtMost(1.0)
    }

    private fun lengthValue(text: String): Double {
        val lengths = SentenceLengths.of(text)
        return when (text.length) {
            in lengths.goodFrom..lengths.goodTo -> 1.0
            in lengths.shortest..lengths.fairTo -> 0.5
            else -> 0.0
        }
    }

    private fun substance(
        text: String,
        isEnglish: Boolean,
    ): Double =
        (if (Digit.containsMatchIn(text)) 0.5 else 0.0) +
            (if (isEnglish && Finding.containsMatchIn(text)) 0.5 else 0.0)

    /** How much each block's place in the article says for it: openings most, the very end nothing. */
    private fun positions(article: Article): Map<Int, Double> {
        val body = article.blocks.indices.filter { article.blocks[it].kind != BlockKind.Heading }
        return body
            .mapIndexed { index, block ->
                val passed = index.toDouble() / body.size
                block to
                    when {
                        index == 0 -> 1.0
                        index <= 2 -> 0.7
                        passed > 0.95 -> 0.0
                        passed > 0.8 -> 0.3
                        else -> 0.15
                    }
            }.toMap()
    }

    private fun vectors(sentences: List<List<String>>): List<WordVector> {
        val seenIn = sentences.flatMap { it.toSet() }.groupingBy { it }.eachCount()
        return sentences.map { words ->
            WordVector(
                words.groupingBy { it }.eachCount().mapValues { (word, count) ->
                    count * ln((sentences.size + 1) / (seenIn.getValue(word) + 0.5)).coerceAtLeast(0.0)
                },
            )
        }
    }

    /** Which sentences resemble each other, and how much. Only pairs that share a word are compared. */
    private fun links(vectors: List<WordVector>): List<List<Pair<Int, Double>>> {
        val links = List(vectors.size) { mutableListOf<Pair<Int, Double>>() }
        val usedIn = HashMap<String, MutableList<Pair<Int, Double>>>()
        vectors.forEachIndexed { one, vector ->
            val shared = DoubleArray(one)
            vector.weights.forEach { (word, weight) ->
                val uses = usedIn.getOrPut(word) { mutableListOf() }
                uses.forEach { (other, otherWeight) -> shared[other] += weight * otherWeight }
                uses += one to weight
            }
            shared.forEachIndexed { other, product ->
                val likeness = if (product > 0.0) product / (vector.size * vectors[other].size) else 0.0
                if (likeness > LINKED) {
                    links[one] += other to likeness
                    links[other] += one to likeness
                }
            }
        }
        return links
    }

    /** LexRank: a sentence matters when sentences that matter resemble it. Divided by the largest. */
    private fun centrality(vectors: List<WordVector>): List<Double> {
        val count = vectors.size
        if (count == 0) return emptyList()
        val links = links(vectors)
        val totals = links.map { near -> near.sumOf { it.second } }
        val base = (1 - DAMPING) / count
        val start = List(count) { 1.0 / count }
        val ranks =
            (1..ROUNDS).fold(start) { rank, _ ->
                links.map { near -> base + DAMPING * near.sumOf { (other, likeness) -> rank[other] * likeness / totals[other] } }
            }
        val highest = ranks.max()
        return ranks.map { it / highest }
    }
}

/** A social post speaks as "I" and in fragments, and that is how it should be quoted. */
internal object SocialPenalties {
    private val NotForQuoting = Regex("https?://|www\\.|(?:^|\\s)#\\p{L}|^@|^(?:RT|via)\\b|\\bthread\\b|[\\u2190-\\u21FF\\u25B6-\\u25FF]")
    private const val SHORTEST = 15

    fun of(text: String): Double =
        when {
            NotForQuoting.containsMatchIn(text) || text.none(Char::isLetter) -> 1.0
            text.length < SHORTEST && text.none(::isUnspacedScript) -> 1.0
            ArticleBlocks.UNREADABLE in text -> 1.0
            text.any { it.isSurrogate() } -> 0.2
            text.endsWith("?") -> 0.1
            else -> 0.0
        }
}
