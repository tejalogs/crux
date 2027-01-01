package org.crux.data.ai.scribe

/** A line for the post, and where it stands in the source. */
internal data class PickedLine(
    val place: Int,
    val text: String,
)

/**
 * Takes a social post as its writer meant it: a short one whole, a longer one in unbroken passages.
 * One sentence out of five would often be what the writer is arguing with.
 */
internal object SocialPassages {
    private const val MOST = 3

    /** With the marks, the writer's name, the site and the link, more than this is no short post. */
    private const val COMFORTABLE_WEIGHT = 200

    private val NotForQuoting = Regex("https?://|www\\.|(?:^|\\s)#\\p{L}|^@|^(?:RT|via)\\b|\\bthread\\b|[\\u2190-\\u21FF\\u25B6-\\u25FF]")

    private data class Passage(
        val places: IntRange,
        val text: String,
        val worth: Double,
    )

    /** The best passage first. */
    fun pick(
        article: Article,
        ranked: List<RankedSentence>,
    ): List<PickedLine> {
        val all = ranked.indices
        return listOf(COMFORTABLE_WEIGHT, Int.MAX_VALUE)
            .firstNotNullOfOrNull { room ->
                (passage(article, ranked, all, room)?.let(::listOf) ?: passages(article, ranked, room)).takeIf { it.isNotEmpty() }
            }.orEmpty()
            .sortedByDescending { it.worth }
            .fold(emptyList<Passage>()) { taken, next ->
                val isNew = taken.none { next.places.first in it.places || it.places.first in next.places }
                val words = taken.sumOf { wordCount(it.text) } + wordCount(next.text)
                if (isNew && taken.size < MOST && words <= article.copiedWordLimit) taken + next else taken
            }.map { PickedLine(it.places.first, it.text) }
    }

    /** From each sentence that can begin one, as far as it goes on being sound and short enough. */
    private fun passages(
        article: Article,
        ranked: List<RankedSentence>,
        room: Int,
    ): List<Passage> =
        ranked.indices.filter { it == 0 || !leans(article, ranked[it].sentence.text) }.mapNotNull { start ->
            (start..ranked.lastIndex)
                .takeWhile { end -> ranked.subList(start, end + 1).sumOf { it.words } <= PostLimits.QUOTE_WORDS }
                .mapNotNull { end -> passage(article, ranked, start..end, room) }
                .lastOrNull()
        }

    private fun leans(
        article: Article,
        text: String,
    ): Boolean = if (article.isEnglish) SentencePenalties.opensLeaning(text) else Turns.answers(text, isEnglish = false)

    /** Null when it is too long, or would leave out what the writer answers or whose words they are. */
    private fun passage(
        article: Article,
        ranked: List<RankedSentence>,
        places: IntRange,
        room: Int,
    ): Passage? {
        if (places.isEmpty()) return null
        val sentences = ranked.slice(places)
        val isAnswerLeftOut = places.any { place -> article.answers[place]?.let { it !in places } == true }
        val text = unbroken(article, sentences.map { it.sentence })
        val isSound =
            !isAnswerLeftOut && sentences.none { NotForQuoting.containsMatchIn(it.sentence.text) } && text.any(Char::isLetter) &&
                ArticleBlocks.UNREADABLE !in text && SentencePenalties.areMarksPaired(text) && !SentencePenalties.isAllQuoted(text)
        val fits = wordCount(text) <= PostLimits.QUOTE_WORDS && weightedLength(text) <= room
        return if (isSound && fits) Passage(places, text, sentences.maxOf { it.worth }) else null
    }

    /** Straight out of the source; lines that the writer set apart stay apart. */
    private fun unbroken(
        article: Article,
        sentences: List<ArticleSentence>,
    ): String =
        sentences.groupBy { it.block }.entries.joinToString("\n") { (block, line) ->
            article.blocks[block].text.substring(line.first().start, line.last().start + line.last().text.length)
        }
}
