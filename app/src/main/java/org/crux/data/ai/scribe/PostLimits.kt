package org.crux.data.ai.scribe

import java.text.Normalizer
import kotlin.math.ceil

/** How long a post may be, and how much of somebody else's text it may carry. */
internal object PostLimits {
    const val SHORT: Int = 280
    const val LONG: Int = 3000

    /** The most words one quotation may have. */
    const val QUOTE_WORDS: Int = 40

    private const val COPIED_WORDS = 90
    private const val COPIED_SHARE = 10
    private const val SHORT_ARTICLE_WORDS = 300
    private const val SHORT_ARTICLE_COPIED_WORDS = 25

    /**
     * The most words a post may take from a text of [words] words: a tenth, never above 90, and one
     * modest sentence when the text is short. A cautious choice of ours, not a legal limit.
     */
    fun copiedWords(words: Int): Int =
        if (isShortArticle(words)) SHORT_ARTICLE_COPIED_WORDS else minOf(COPIED_WORDS, words / COPIED_SHARE)

    /** A social post is small by nature, so a tenth of it says nothing; it gets one quotation's worth. */
    fun copiedWordsOfSocialPost(words: Int): Int = maxOf(QUOTE_WORDS, minOf(COPIED_WORDS, words / COPIED_SHARE))

    fun isShortArticle(words: Int): Boolean = words < SHORT_ARTICLE_WORDS
}

private const val LINK_WEIGHT = 23
private const val EMOJI_WEIGHT = 2
private const val ZERO_WIDTH_JOINER = 0x200D
private const val EMOJI_STYLE = 0xFE0F
private const val KEYCAP = 0x20E3
private val SkinTones = 0x1F3FB..0x1F3FF
private val FlagLetters = 0x1F1E6..0x1F1FF

/** Code points X counts as one; everything else counts as two (twitter-text, version 3 settings). */
private val SingleWeight = listOf(0..4351, 8192..8205, 8208..8223, 8242..8247)

private val EmojiRanges = listOf(0x1F000..0x1FAFF, 0x2600..0x27BF, 0x2B00..0x2BFF, 0x2300..0x23FF)

private val WebLink = Regex("https?://[^\\s<>\"“”]+", RegexOption.IGNORE_CASE)

// X also shortens a bare address such as "example.com", so a site named like one costs a link.
private val BareAddress =
    Regex(
        "(?<![\\p{L}\\p{N}@._/-])(?:[\\p{L}\\p{N}][\\p{L}\\p{N}-]{0,62}\\.)+" +
            "(?:com|org|net|edu|gov|io|co|ai|dev|app|blog|news|info|uk|de|fr|in|eu|us|tv|me|xyz|jp|ca|au|ch|nl|se|it|es|br)" +
            "(?![\\p{L}\\p{N}])(?:/[^\\s<>\"“”]*)?",
        RegexOption.IGNORE_CASE,
    )

/** The length X gives [text]: any link is 23, an emoji 2, and most scripts outside Latin 2 a letter. */
public fun weightedLength(text: String): Int {
    val composed = Normalizer.normalize(text, Normalizer.Form.NFC)
    var links = 0
    val withoutLinks =
        listOf(WebLink, BareAddress).fold(composed) { rest, link ->
            link.replace(rest) { match ->
                val address = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', '\'', '’')
                links++
                match.value.substring(address.length)
            }
        }
    return links * LINK_WEIGHT + weightOfWords(withoutLinks.codePoints().toArray())
}

private fun weightOfWords(points: IntArray): Int {
    var weight = 0
    var at = 0
    while (at < points.size) {
        val end = emojiEnd(points, at)
        if (end > at) {
            weight += EMOJI_WEIGHT
            at = end
        } else {
            weight += if (SingleWeight.any { points[at] in it }) 1 else 2
            at++
        }
    }
    return weight
}

/** Where the emoji starting at [start] ends, joined ones and flags as one; [start] when it is none. */
private fun emojiEnd(
    points: IntArray,
    start: Int,
): Int {
    val next = points.getOrNull(start + 1)
    if (points[start] in FlagLetters && next != null && next in FlagLetters) return start + 2
    if (next == EMOJI_STYLE && points.getOrNull(start + 2) == KEYCAP) return start + 3
    if (EmojiRanges.none { points[start] in it }) return start
    var end = start + 1
    while (end < points.size) {
        end +=
            when {
                points[end] == EMOJI_STYLE || points[end] in SkinTones -> 1
                points[end] == ZERO_WIDTH_JOINER && end + 1 < points.size -> 2
                else -> return end
            }
    }
    return end
}

/** Words, for the copy limits. Scripts written without spaces count two characters as a word. */
internal fun wordCount(text: String): Int {
    val unspaced = text.count(::isUnspacedScript)
    val spaced =
        if (unspaced == 0) text else text.map { if (isUnspacedScript(it)) ' ' else it }.joinToString("")
    return Spaces.split(spaced).count { word -> word.any(Char::isLetterOrDigit) } + ceil(unspaced / 2.0).toInt()
}

private val Spaces = Regex("\\s+")

/** Chinese, Japanese and Thai letters: words are not set apart by spaces. */
internal fun isUnspacedScript(char: Char): Boolean =
    char in '\u3041'..'\u30FF' || char in '\u3400'..'\u9FFF' || char in '\uF900'..'\uFAFF' || char in '\u0E01'..'\u0E5B'
