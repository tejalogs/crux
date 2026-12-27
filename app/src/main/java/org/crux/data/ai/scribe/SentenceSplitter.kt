package org.crux.data.ai.scribe

private const val TERMINATORS = ".!?…。！？।॥"
private const val UNSPACED_TERMINATORS = "。！？"
private const val CLOSERS = "\"'”’“»)]」』）"
private const val OPENERS = "\"'“‘„«([「『（¿¡"

/** A full stop after one of these does not end a sentence. */
private val Titles =
    setOf(
        "mr", "mrs", "ms", "dr", "prof", "st", "v", "vs", "e.g", "i.e", "fig", "gen", "sen", "rep", "gov", "lt", "col",
        "sgt", "capt", "rev", "hon", "mt", "cf", "approx", "z.b", "d.h", "u.a", "bzw", "ca", "nr", "mme", "mlle",
    )

/** These end no sentence when a number follows ("No. 5", "Jan. 3"). */
private val BeforeNumbers =
    setOf(
        "no", "nos", "vol", "pp", "p", "ch", "sec", "art", "jan", "feb", "mar", "apr", "jun", "jul", "aug", "sep",
        "sept", "oct", "nov", "dec",
    )

/** These may or may not end a sentence; the next word decides. */
private val Unsure = setOf("inc", "ltd", "co", "corp", "etc", "jr", "sr", "ph.d", "al", "est", "a.m", "p.m", "bros")

/** Words that seldom follow an abbreviation unless a new sentence starts with them. */
private val Starters =
    (
        "the in it he she they we but and a an this that these those for as at when if so his her its their there " +
            "after on by to with while however both some many most you i what how why"
    ).split(' ').toSet()

private val Initials = Regex("\\p{Lu}(?:\\.\\p{Lu})*")
private val FootnoteNumber = Regex("(?:\\[\\d{1,3}])+")

/** Splits [text] into its sentences. Each is a piece of [text], unchanged. */
internal fun splitSentences(
    text: String,
    isEnglish: Boolean = true,
): List<String> {
    val sentences = mutableListOf<String>()
    var start = 0
    var at = 0
    while (at < text.length) {
        if (text[at] !in TERMINATORS) {
            at++
            continue
        }
        var end = at + 1
        while (end < text.length && text[end] in TERMINATORS) end++
        while (end < text.length && text[end] in CLOSERS) end++
        // "found.[12] The next" ends at the full stop; the number belongs to no sentence.
        val next = if (text.getOrNull(end) == '[') FootnoteNumber.matchAt(text, end)?.range?.last?.plus(1) ?: end else end
        if (endsSentence(text, start, at, next, isEnglish)) {
            sentences += text.substring(start, end).trim()
            start = next
        }
        at = next
    }
    sentences += text.substring(start).trim()
    return sentences.filter { it.isNotEmpty() }
}

private fun endsSentence(
    text: String,
    start: Int,
    mark: Int,
    end: Int,
    isEnglish: Boolean,
): Boolean {
    if (text[mark] in UNSPACED_TERMINATORS || end >= text.length) return true
    if (!text[end].isWhitespace()) return false
    var next = end
    while (next < text.length && (text[next].isWhitespace() || text[next] in OPENERS)) next++
    val first = text.getOrNull(next) ?: return true
    if (!startsSentence(first)) return false
    val isSingleStop = text[mark] == '.' && text.getOrNull(mark + 1) != '.' && text.getOrNull(mark - 1) != '.'
    return !isSingleStop || !isAbbreviation(text, start, mark, next, isEnglish)
}

/** A capital, a digit, a sum of money, or a letter of a script that has no capitals. */
private fun startsSentence(char: Char): Boolean = char.isDigit() || char in "$£€₹@" || char.isLetter() && !char.isLowerCase()

private fun isAbbreviation(
    text: String,
    start: Int,
    stop: Int,
    next: Int,
    isEnglish: Boolean,
): Boolean {
    var from = stop
    while (from > start && !text[from - 1].isWhitespace() && text[from - 1] !in OPENERS) from--
    val word = text.substring(from, stop)
    val lower = word.lowercase()
    val isNumber = word.isNotEmpty() && word.length <= 2 && word.all(Char::isDigit)
    val following = text.substring(next, minOf(next + 12, text.length)).takeWhile(Char::isLetter).lowercase()
    return when {
        // "1. Do this" is a numbered line, and "3. Oktober" a date.
        isNumber -> !isEnglish || text.substring(start, from).isBlank()
        lower in Titles -> true
        lower in BeforeNumbers -> text[next].isDigit()
        lower in Unsure || word != "I" && Initials.matches(word) -> following !in Starters
        else -> false
    }
}
