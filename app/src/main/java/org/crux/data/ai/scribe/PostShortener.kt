package org.crux.data.ai.scribe

import kotlinx.coroutines.CancellationException
import org.crux.common.OnDeviceAI
import org.crux.common.StructuredFormat
import org.crux.data.repository.DebugRepository

/**
 * Lets the on-device model tighten a brief's sentences. It never picks, adds or explains anything:
 * a line that fails one of [PostChecks] keeps the source's own words. The rules' post is shown
 * first, so nobody waits for this.
 */
public class PostShortener(
    private val onDeviceAI: OnDeviceAI,
) {
    /** [brief] with shorter lines; null when there is no model, nothing to shorten or nothing passed. */
    public suspend fun shorten(brief: PostBrief): PostBrief? {
        val sentences = sentencesToShorten(brief)
        if (sentences.isEmpty() || !hasModel()) return null
        val answer = ask(brief.source.title, sentences) ?: return null
        val shorter = acceptedLines(answer, sentences, brief.source.title)
        if (shorter.isEmpty()) return null
        return brief.copy(
            points = brief.points.map { it.reworded(shorter) },
            mainPoint = brief.mainPoint?.reworded(shorter),
        )
    }

    private fun KeyPoint.reworded(shorter: Map<String, String>): KeyPoint = shorter[sentence]?.let { copy(shown = it) } ?: this

    /** The main point and the next ones, in the source's order. A quotation is never reworded. */
    private fun sentencesToShorten(brief: PostBrief): List<String> {
        val isEnglish = isEnglish(brief.source.text.ifBlank { brief.points.joinToString(" ") { it.sentence } })
        val isSocialPost = brief.source.title.isBlank()
        if (!isEnglish || isSocialPost) return emptyList()
        val canShorten = brief.points.filter { it.isVerbatim && isWorthShortening(it.sentence) }
        val main = canShorten.filter { it.sentence == brief.mainPoint?.sentence }
        val chosen = (main + (canShorten - main.toSet())).take(MOST_LINES)
        return canShorten.filter { it in chosen }.map { it.sentence }
    }

    /** Words said as "I" stay the author's own, since a reworded line loses its quotation marks. */
    private fun isWorthShortening(sentence: String): Boolean =
        wordCount(sentence) > SHORT_ENOUGH && sentence.none { it in "\"“”„«»" } &&
            SentencePenalties.voice(sentence) < SentencePenalties.EXCLUDED

    private suspend fun hasModel(): Boolean = attempt { onDeviceAI.isAvailable() && onDeviceAI.hasDownloadedModel() } == true

    private suspend fun ask(
        title: String,
        sentences: List<String>,
    ): String? =
        attempt {
            onDeviceAI.generateStructured(
                prompt = prompt(title, sentences),
                systemPrompt = SYSTEM_PROMPT,
                format = StructuredFormat.Pattern(pattern(sentences.size)),
                maxOutputTokens = TOKENS_PER_LINE * sentences.size,
            )
        }

    /** The rules' post stands without the model, so a failure is noted and otherwise costs nothing. */
    private suspend fun <T> attempt(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DebugRepository.error(e)
            null
        }

    internal companion object {
        private const val MOST_LINES = 3
        private const val SHORT_ENOUGH = 14
        private const val TOKENS_PER_LINE = 40
        private const val SYSTEM_PROMPT = "You shorten sentences from an article. You never add facts, opinions or advice."

        private val NumberedLine = Regex("^\\s*(\\d)[.)]\\s+(.+?)\\s*$")

        /** No example in it: small models copy one word for word. */
        fun prompt(
            title: String,
            sentences: List<String>,
        ): String {
            val numbered = sentences.mapIndexed { at, sentence -> "${at + 1}. $sentence" }.joinToString("\n")
            val (each, lines) =
                if (sentences.size == 1) {
                    "Shorten the sentence" to "1 line, numbered 1"
                } else {
                    "Shorten each sentence" to "${sentences.size} lines, numbered 1 to ${sentences.size}"
                }
            return "Article title: $title\n\n$each to under 14 words. Keep its names, numbers and meaning. " +
                "Use words from the sentence.\n\n$numbered\n\nWrite $lines."
        }

        fun pattern(lines: Int): String =
            (1..lines).joinToString("\\n") { "$it\\. [A-Z0-9][^\\n\"“”#@]{15,100}" }

        /** The lines that passed, by the sentence each came from. An answer in another shape gives none. */
        fun acceptedLines(
            answer: String,
            sentences: List<String>,
            title: String,
        ): Map<String, String> =
            answer
                .lineSequence()
                .mapNotNull { NumberedLine.matchEntire(it) }
                .mapNotNull { match ->
                    val sentence = sentences.getOrNull(match.groupValues[1].toInt() - 1) ?: return@mapNotNull null
                    val line = withFullStop(match.groupValues[2])
                    if (PostChecks.faults(line, sentence, title).isEmpty()) sentence to line else null
                }.distinctBy { it.first }
                .toMap()

        /** Models often leave the stop off. A line that used all its room was cut and stays without. */
        private fun withFullStop(line: String): String =
            if (line.last().isLetterOrDigit() && line.length < PostChecks.LONGEST - 5) "$line." else line
    }
}
