package org.crux.data.ai.scribe

import kotlin.math.max

/** What a reworded line did wrong. */
internal enum class PostFault { Number, Name, Negation, Hedge, Words, QuotationMark, StockPhrase, Length, LinkOrTag }

/**
 * Checks a reworded line against the one sentence it came from (the title may lend a name). Small
 * models change numbers, swap names and drop a "not", so a line that fails any check is not used.
 * They can still miss a line that says something else with the same words.
 */
internal object PostChecks {
    const val SHORTEST: Int = 16
    const val LONGEST: Int = 101
    private const val MOST_WORDS = 18
    private const val SHARED_WORDS = 0.6

    private val SmallNumbers =
        "zero one two three four five six seven eight nine ten eleven twelve"
            .split(' ')
            .withIndex()
            .associate { (value, word) -> word to value.toString() }

    /** Other words that count or compare amounts; a line may only use one its sentence has. */
    private val AmountWords =
        (
            "thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty thirty forty fifty sixty seventy eighty " +
                "ninety hundred hundreds thousand thousands million millions billion billions trillion dozen dozens half " +
                "third quarter twice double doubled triple tripled halved first last most all every none only"
        ).split(' ').toSet()

    private val Figure =
        Regex(
            "([$£€₹¥]?)\\s?(\\d[\\d,]*(?:\\.\\d+)?)(?:\\s?(%|percent\\b|per cent\\b)|" +
                "[\\s-]?(hundred|thousand|million|billion|trillion|bn|m|k)\\b)?",
            RegexOption.IGNORE_CASE,
        )
    private val Word = Regex("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}'’]*")
    private val Negation =
        Regex(
            "\\b(?:not|no|never|none|nor|neither|nobody|nothing|without|cannot|\\p{L}+n[’']t)\\b",
            RegexOption.IGNORE_CASE,
        )

    /**
     * Words that keep a claim as small as its writer made it, by kind. A line needs one of every kind its
     * sentence has: "salmon would return if the dam went" is neither "will return" nor "would return".
     */
    private val Limits =
        listOf(
            "may|might|could|maybe|perhaps|possibly|possible",
            "would|should|ought to",
            "can|cannot|able to",
            "suggest(?:s|ed)?|appear(?:s|ed)?|appears to|seem(?:s|ed)?",
            "likely|unlikely|probably|expect(?:s|ed)?|forecast|predict(?:s|ed)?",
            "arguably|supposedly|allegedly|alleged|reportedly|purport(?:s|ed(?:ly)?)?|in principle|in theory",
            "plan(?:s|ned)?|proposed|proposes|intends?|aims?",
            "often|sometimes|usually|mostly|typically|generally|tends? to|rarely|seldom",
            "about(?= (?:[\\p{Sc}\\p{N}]|half|an?|one|two|three|four|five|six|seven|eight|nine|ten))|almost|nearly|roughly|" +
            "around(?= [\\p{Sc}\\p{N}])|" +
                "estimated|up to|at least|at most|more than|less than|fewer than",
            "if|unless|when|whenever|until|as long as|only|provided|except",
            "some|many|most|few|several|half|in one (?:study|case|survey)",
            // Without its source, a claim somebody made would read as a fact.
            "said|says?|told|according to|argue[sd]?|claim(?:s|ed)?|believe[sd]?|wrote|writes|thinks?|calculate[sd]?|estimates?|" +
                "found|finds?|reports?|reported|warn(?:s|ed)?|seen as|supposed to",
        ).map { Regex("\\b(?:$it)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE) }
    private val QuotationMark = Regex("[\"“”„«»「」]|(?:^|\\s)['‘]\\p{L}")
    private val LinkOrTag =
        Regex(
            "https?:|www\\.|\\w\\.(?:com|org|net)\\b|[#@]\\w|[\\x{1F000}-\\x{1FAFF}\\u2600-\\u27BF]",
            RegexOption.IGNORE_CASE,
        )
    private val EndMark = Regex("[.!?]$")
    private val DanglingEnd =
        Regex(
            "\\b(?:a|an|the|and|or|but|of|to|in|on|at|by|for|with|from|as|is|are|was|were|that|which|who|its|their)[.,]?$",
            RegexOption.IGNORE_CASE,
        )

    private val StockPhrases =
        listOf(
            "game changer", "game-changer", "game changing", "game-changing", "deep dive", "dive into", "delve", "unlock",
            "unleash", "harness", "in today's", "ever-evolving", "ever-changing", "fast-paced", "landscape", "tapestry",
            "testament to", "it's not just", "not just about", "more than just", "takeaway", "here's why", "here's how",
            "the truth is", "the future of", "revolutionize", "revolutionary", "cutting-edge", "groundbreaking", "paradigm",
            "seamless", "leverage", "empower", "transformative", "elevate", "embark", "crucial", "pivotal", "vital role",
            "sheds light", "underscores", "highlights the importance", "a must-read", "must read", "think about it",
            "let that sink in", "buckle up", "stay tuned", "food for thought",
        )

    /** Everything wrong with [line]; empty when it may stand in for [sentence]. */
    fun faults(
        line: String,
        sentence: String,
        title: String = "",
    ): Set<PostFault> {
        val context = "$sentence $title"
        return buildSet {
            if (!numbersMatch(line, sentence)) add(PostFault.Number)
            if (!namesMatch(line, context)) add(PostFault.Name)
            if (Negation.findAll(line).count() != Negation.findAll(sentence).count()) add(PostFault.Negation)
            if (losesDoubt(line, sentence)) add(PostFault.Hedge)
            if (sharedWords(line, context) < SHARED_WORDS) add(PostFault.Words)
            if (QuotationMark.containsMatchIn(line)) add(PostFault.QuotationMark)
            if (hasStockPhrase(line, context)) add(PostFault.StockPhrase)
            if (!hasGoodLength(line, sentence)) add(PostFault.Length)
            if (LinkOrTag.containsMatchIn(line)) add(PostFault.LinkOrTag)
        }
    }

    /** Sign, amount and unit together: "$5 million" is not "5 million", and neither is "$5". */
    private fun numbersMatch(
        line: String,
        sentence: String,
    ): Boolean {
        val allowedWords = lowerWords(sentence)
        val newAmount = lowerWords(line).any { it in AmountWords && it !in allowedWords }
        return !newAmount && figures(sentence).containsAll(figures(line))
    }

    private fun figures(text: String): Set<String> {
        val digits = Word.replace(text) { SmallNumbers[it.value.lowercase()]?.takeIf { value -> value != "1" } ?: it.value }
        return Figure
            .findAll(digits)
            .map { match ->
                val (sign, amount, percent, scale) = match.destructured
                sign + amount.replace(",", "").trimEnd('.') + (if (percent.isEmpty()) "" else "%") + scaleName(scale)
            }.toSet()
    }

    private fun scaleName(scale: String): String =
        when (scale.lowercase()) {
            "bn" -> "billion"
            "m" -> "million"
            "k" -> "thousand"
            else -> scale.lowercase()
        }

    /** Every word with a capital, the first one too: a model that opens with a new name must be caught. */
    private fun namesMatch(
        line: String,
        context: String,
    ): Boolean {
        val known = lowerWords(context)
        return Word
            .findAll(line)
            .map { it.value }
            .filter { it.first().isUpperCase() && !isStopWord(it) }
            .all { plain(it) in known }
    }

    private fun lowerWords(text: String): Set<String> = Word.findAll(text).map { plain(it.value) }.toSet()

    private fun plain(word: String): String = word.lowercase().replace('’', '\'').removeSuffix("'s").trimEnd('\'')

    private fun losesDoubt(
        line: String,
        sentence: String,
    ): Boolean = Limits.any { it.containsMatchIn(sentence) && !it.containsMatchIn(line) }

    private fun sharedWords(
        line: String,
        context: String,
    ): Double {
        val words = contentWords(line).toSet()
        return words.intersect(contentWords(context).toSet()).size.toDouble() / max(1, words.size)
    }

    private fun hasStockPhrase(
        line: String,
        context: String,
    ): Boolean {
        val lineText = line.lowercase().replace('’', '\'')
        val sourceText = context.lowercase().replace('’', '\'')
        return StockPhrases.any { it in lineText && it !in sourceText }
    }

    /** Shorter than the sentence, and not cut off where the model ran out of room. */
    private fun hasGoodLength(
        line: String,
        sentence: String,
    ): Boolean =
        line.length in SHORTEST..LONGEST && line.length < sentence.length && wordCount(line) <= MOST_WORDS &&
            EndMark.containsMatchIn(line) && !DanglingEnd.containsMatchIn(line)
}
