package org.crux.data.ai.scribe

/**
 * Tells an interview from an article. In "Ana Ruiz: We began in May." the words are hers, so they
 * may be quoted with her name but never passed off as what the page itself says.
 */
internal object Transcript {
    private const val FEWEST_TURNS = 4
    private const val TURNS_OF_ONE = 2
    private const val FEWEST_QUESTIONS = 3
    private const val LONGEST_QUESTION = 60

    private const val NAME = "(\\p{Lu}[\\p{L}.’'-]*(?: \\p{Lu}[\\p{L}.’'-]*){0,2})"
    private const val TIME = "(?:\\s*[(\\[]\\d{1,2}:\\d{2}(?::\\d{2})?[)\\]])"
    private val Label = Regex("^$NAME$TIME?:\\s+(?=\\S)")

    /** The name stands on a line of its own above what the person says. */
    private val NameLine = Regex("^$NAME$TIME?:?$")
    private val AsksSomebody = Regex("\\b(?:you|your|yours|you[’'](?:re|ve|d|ll))\\b[^?]*\\?[\"”’)]*$", RegexOption.IGNORE_CASE)
    private val SpeaksAsI = Regex("\\b(?:I|I[’'](?:m|ve|d|ll)|my|My|we|We|our|Our)\\b")

    private data class Turn(
        val speaker: String,
        /** Where the words begin; the whole block is the name when there are none. */
        val from: Int,
    )

    /** [blocks] with each speaker's turns marked, the label taken off; unchanged when it is no interview. */
    fun marked(
        blocks: List<ArticleBlock>,
        source: PostSource,
    ): List<ArticleBlock> = byLabels(blocks) ?: byNameLines(blocks) ?: byQuestions(blocks, source) ?: blocks

    private fun byLabels(blocks: List<ArticleBlock>): List<ArticleBlock>? {
        val turns =
            blocks.map { block ->
                if (block.kind == BlockKind.Heading) null else Label.find(block.text)?.let { Turn(it.groupValues[1], it.range.last + 1) }
            }
        return spoken(blocks, turns).takeIf { speakersOf(turns).isNotEmpty() }
    }

    /** Lines such as "Pros" and "Cons" repeat too, so two speakers, a full name and an "I" have to be there. */
    private fun byNameLines(blocks: List<ArticleBlock>): List<ArticleBlock>? {
        val turns =
            blocks.map { block ->
                val name = NameLine.find(block.text)?.groupValues?.get(1)?.takeUnless { isStopWord(it.substringBefore(' ')) }
                name?.let { Turn(it, block.text.length) }
            }
        val speakers = speakersOf(turns)
        val answers = turns.indices.filter { turns[it]?.speaker in speakers }.mapNotNull { blocks.getOrNull(it + 1) }
        val isInterview = speakers.size >= 2 && speakers.any { ' ' in it } && speakAsI(answers)
        return if (isInterview) spoken(blocks, turns) else null
    }

    private fun speakersOf(turns: List<Turn?>): Set<String> {
        val speakers = turns.filterNotNull().groupingBy { it.speaker }.eachCount().filterValues { it >= TURNS_OF_ONE }
        return if (speakers.values.sum() < FEWEST_TURNS) emptySet() else speakers.keys
    }

    private fun spoken(
        blocks: List<ArticleBlock>,
        turns: List<Turn?>,
    ): List<ArticleBlock> {
        val speakers = speakersOf(turns)
        val known = turns.map { turn -> turn?.takeIf { it.speaker in speakers } }
        val speakerOf = known.runningFold("") { current, turn -> turn?.speaker ?: current }.drop(1)
        return blocks.indices.mapNotNull { at ->
            val words = known[at]?.let { blocks[at].text.substring(it.from).trim() } ?: blocks[at].text
            when {
                words.isEmpty() -> null
                speakerOf[at].isEmpty() || blocks[at].kind == BlockKind.Heading -> blocks[at]
                else -> ArticleBlock(BlockKind.Speech, words, speakerOf[at])
            }
        }
    }

    /** A bold question and an answer below it, with no names: the answers are not the writer's words. */
    private fun byQuestions(
        blocks: List<ArticleBlock>,
        source: PostSource,
    ): List<ArticleBlock>? {
        val questions = blocks.indices.filter { isQuestion(blocks, it) }
        // "What should you do?" is a heading in many a guide; there the answers do not say "I".
        if (questions.size < FEWEST_QUESTIONS || !speakAsI(questions.map { blocks[it + 1] })) return null
        val first = questions.first()
        val speaker = guestOf(blocks.take(first), source)
        return blocks.mapIndexed { at, block ->
            val isOutside = at < first || block.kind == BlockKind.Quote || at in questions && block.kind == BlockKind.Heading
            if (isOutside) block else ArticleBlock(BlockKind.Speech, block.text, speaker)
        }
    }

    private fun isQuestion(
        blocks: List<ArticleBlock>,
        at: Int,
    ): Boolean {
        val next = blocks.getOrNull(at + 1) ?: return false
        return wordCount(blocks[at].text) <= LONGEST_QUESTION && AsksSomebody.containsMatchIn(blocks[at].text) &&
            next.kind != BlockKind.Heading && !next.text.endsWith("?")
    }

    private fun speakAsI(answers: List<ArticleBlock>): Boolean =
        answers.count { SpeaksAsI.containsMatchIn(it.text) } * 2 >= answers.size && answers.isNotEmpty()

    /** The one person whom both the introduction and the title name; nobody when that is not plain. */
    private fun guestOf(
        introduction: List<ArticleBlock>,
        source: PostSource,
    ): String =
        introduction
            .flatMap { fullNamesIn(it.text) }
            .distinct()
            .filter { SpeakerFinder.isPerson(it) && it.substringAfterLast(' ') in source.title && it != source.author.trim() }
            .singleOrNull()
            .orEmpty()
}
