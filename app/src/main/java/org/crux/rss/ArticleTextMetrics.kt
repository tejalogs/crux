package org.crux.rss

import kotlin.math.ceil

/** Words per minute, kept equal to `ReaderSettings.WORDS_PER_MINUTE`. */
internal const val READING_WORDS_PER_MINUTE = 220

/** A feed body with at least this many words is treated as the complete article. */
internal const val FULL_BODY_MIN_WORDS = 600

/** Cheap text statistics for feed bodies. Pure and regex-based so 255-item feeds stay fast. */
internal object ArticleTextMetrics {
    private val NON_TEXT_BLOCKS =
        Regex("<(script|style|noscript)\\b[^>]*>.*?</\\1\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TAGS = Regex("<[^>]*>")
    private val ENTITIES = Regex("&(?:#\\d+|#x[0-9a-fA-F]+|[a-zA-Z]{2,8});")
    private val WHITESPACE = Regex("\\s+")

    /** Number of whitespace-separated words in plain [text]. */
    fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(WHITESPACE).count { it.isNotEmpty() }
    }

    /** Words in the visible text of [html], or null when [html] is null or blank. */
    fun countWordsInHtml(html: String?): Int? {
        if (html.isNullOrBlank()) return null
        val visible =
            html
                .replace(NON_TEXT_BLOCKS, " ")
                .replace(TAGS, " ")
                .replace(ENTITIES, " ")
        return countWords(visible)
    }

    /** `ceil(words / 220)`, never below 1. */
    fun readingMinutes(words: Int): Int = maxOf(1, ceil(words.coerceAtLeast(0) / READING_WORDS_PER_MINUTE.toDouble()).toInt())

    /** True for the placeholder description that HN and Lobsters feeds carry ("Comments"). */
    fun isCommentsBoilerplate(text: String?): Boolean = text?.trim().equals("Comments", ignoreCase = true)
}

internal fun countWords(text: String): Int = ArticleTextMetrics.countWords(text)

internal fun countWordsInHtml(html: String?): Int? = ArticleTextMetrics.countWordsInHtml(html)

internal fun readingMinutes(words: Int): Int = ArticleTextMetrics.readingMinutes(words)

internal fun isCommentsBoilerplate(text: String?): Boolean = ArticleTextMetrics.isCommentsBoilerplate(text)
