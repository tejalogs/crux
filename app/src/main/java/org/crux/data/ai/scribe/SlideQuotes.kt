package org.crux.data.ai.scribe

/*
 * One rule for every slide, the same as for the post: words taken over as they are stand in double
 * marks, and marks already inside them become single ones, as print does it.
 */

private const val MARKS = "\"“”„«»「」『』"

internal fun Char.isQuotationMark(): Boolean = this in MARKS

private fun String.isJapanese(): Boolean = any { it in '\u3040'..'\u30FF' }

/** This text as somebody's own words, with one pair of marks around it. */
internal fun String.inQuotationMarks(): String =
    when {
        isEmpty() -> this
        isJapanese() -> "「${withoutOwnMarks().withSingleMarks()}」"
        else -> quoted(replace('„', '‚'))
    }

/** For words that have a mark of their own around them already, or a large one above them. */
internal fun String.withSingleMarks(): String =
    if (isJapanese()) {
        replace('「', '『').replace('」', '』')
    } else {
        quoted(replace('„', '‚')).drop(1).dropLast(1)
    }

/** Takes off only a pair that goes around the whole text. */
internal fun String.withoutOwnMarks(): String {
    val inner = drop(1).dropLast(1)
    val isWrapped =
        (startsWith('“') && endsWith('”') && inner.none { it in "“”" }) ||
            (startsWith('「') && endsWith('」') && inner.none { it in "「」" })
    return if (isWrapped) inner else this
}
