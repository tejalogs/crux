package org.crux.ui.screen.status.action

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.text.LineBreakConfig
import android.graphics.Rect
import android.os.Build
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import java.util.Locale
import kotlin.math.roundToInt

/** One kind of text on a slide: it starts at [size] and may shrink to [minSize], never below by design. */
internal data class SlideTextStyle(
    val typeface: Typeface,
    val color: Int,
    val size: Int,
    val minSize: Int,
    /** Distance between baselines as a share of the size. */
    val lineHeight: Float,
)

internal data class FittedText(
    val layout: StaticLayout,
    val size: Int,
    /** False when the words were too many for the smallest size, so they had to be set smaller still. */
    val fits: Boolean,
    /** How far the opening quotation mark stands out to the left, so that the letters below each other line up. */
    val hang: Int = 0,
    /** Empty rows above and below the letters that do not count as height. */
    val emptyAbove: Int = 0,
    val emptyBelow: Int = 0,
) {
    val height: Int get() = layout.height - emptyAbove - emptyBelow
    val isRightToLeft: Boolean get() = layout.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
}

private const val STEP = 4

/** 40 px is 13 dp on a narrow phone, the least that is easy to read. One very long word may go down to it. */
private const val LONG_WORD_SIZE = 40
private const val SMALLEST = 12

/**
 * Sets [text] as large as the box allows. Nothing is ever cut: when it does not fit at the smallest
 * size it is drawn smaller, and [FittedText.fits] is false so that the caller can say so.
 */
internal fun fitText(
    text: String,
    style: SlideTextStyle,
    width: Int,
    height: Int,
): FittedText {
    fun at(size: Int) = textLayout(text, style, size, width)

    fun StaticLayout.isInside() = this.height <= height

    fun fitted(
        size: Int,
        layout: StaticLayout,
        fits: Boolean,
    ) = FittedText(layout, size, fits, hang = hangOf(text, slidePaint(style.typeface, style.color, size, text)))

    val planned = (style.size downTo style.minSize step STEP).asSequence().map { it to at(it) }
    planned.firstOrNull { (_, layout) -> layout.isInside() && !layout.breaksAWord() }?.let { (size, layout) ->
        return fitted(size, layout, fits = true)
    }
    val atMinimum = at(style.minSize)
    val smaller = (style.minSize - STEP downTo SMALLEST step STEP).asSequence().map { it to at(it) }
    if (atMinimum.isInside()) {
        // Only one word is too wide, such as a long German one. Smaller reads better than broken in two.
        val whole = smaller.takeWhile { (size, _) -> size >= LONG_WORD_SIZE }.firstOrNull { (_, layout) -> !layout.breaksAWord() }
        return whole?.let { (size, layout) -> fitted(size, layout, fits = true) } ?: fitted(style.minSize, atMinimum, fits = false)
    }
    val (size, layout) = smaller.firstOrNull { (_, layout) -> layout.isInside() } ?: (SMALLEST to at(SMALLEST))
    return fitted(size, layout, fits = false)
}

/** One line measured by its letters alone. A very large figure would otherwise bring very large gaps with it. */
internal fun FittedText.withoutEmptyRows(): FittedText {
    val shape = Rect()
    val text = layout.text.toString()
    layout.paint.getTextBounds(text, 0, text.length, shape)
    val baseline = layout.getLineBaseline(0)
    return copy(emptyAbove = baseline + shape.top, emptyBelow = layout.height - baseline - shape.bottom)
}

/** The size at which [text] stays on one line of [width], or null when even [SlideTextStyle.minSize] is too wide. */
internal fun oneLineSize(
    text: String,
    style: SlideTextStyle,
    width: Int,
): Int? =
    (style.size downTo style.minSize step STEP).firstOrNull { size ->
        slidePaint(style.typeface, style.color, size, text).measureText(text) <= width
    }

internal fun slidePaint(
    typeface: Typeface,
    color: Int,
    size: Int,
    text: String,
): TextPaint =
    // Linear and subpixel: the small preview must break its lines where the full picture does.
    TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        this.typeface = typeface
        this.color = color
        textSize = size.toFloat()
        textLocale = localeOf(text)
    }

private fun textLayout(
    text: String,
    style: SlideTextStyle,
    size: Int,
    width: Int,
): StaticLayout {
    val paint = slidePaint(style.typeface, style.color, size, text)
    val metrics = paint.fontMetrics
    val natural = metrics.descent - metrics.ascent
    val wanted = style.lineHeight * size / natural
    val hang = hangOf(text, paint)
    val hung = SpannableString(text)
    if (hang > 0) hung.setSpan(LeadingMarginSpan.Standard(0, hang), 0, text.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    val builder =
        StaticLayout.Builder
            .obtain(hung, 0, text.length, paint, width + hang)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            // Even lines, so a headline does not end on one lonely word.
            .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            // Scripts with signs above and below the letters keep the room their font asks for.
            .setLineSpacing(0f, if (text.any(::isTallLetter)) maxOf(1f, wanted) else wanted)
            .setIncludePad(true)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) builder.setUseLineSpacingFromFallbacks(true)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && text.any(::isKana)) {
        // Japanese has no spaces; this keeps a word and its ending on one line.
        builder.setLineBreakConfig(LineBreakConfig.Builder().setLineBreakWordStyle(LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE).build())
    }
    return builder.build()
}

/** The width of an opening quotation mark, which hangs in the margin as in a well set book. */
private fun hangOf(
    text: String,
    paint: TextPaint,
): Int {
    val isMarked = text.firstOrNull() in OPENING_MARKS
    if (!isMarked || TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(text, 0, text.length)) return 0
    return paint.measureText(text, 0, 1).roundToInt()
}

private val OPENING_MARKS = setOf('“', '„', '"', '«', '「', '『')

/** True when a line ends in the middle of a word because the word is wider than the line. */
private fun StaticLayout.breaksAWord(): Boolean =
    (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        text[end - 1].isPartOfASpacedWord() && text[end].isPartOfASpacedWord()
    }

/** Letters of scripts that put spaces between words. Elsewhere a line may end after almost any letter. */
private fun Char.isPartOfASpacedWord(): Boolean =
    (isLetterOrDigit() || Character.getType(this) in COMBINING) &&
        when (Character.UnicodeScript.of(code)) {
            Character.UnicodeScript.HAN,
            Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.HANGUL,
            Character.UnicodeScript.THAI,
            Character.UnicodeScript.LAO,
            Character.UnicodeScript.KHMER,
            Character.UnicodeScript.MYANMAR,
            -> false

            else -> true
        }

private val COMBINING = setOf(Character.NON_SPACING_MARK.toInt(), Character.COMBINING_SPACING_MARK.toInt())

internal fun isKana(letter: Char): Boolean = letter in '\u3040'..'\u30FF'

private fun isHangul(letter: Char): Boolean = letter in '\uAC00'..'\uD7AF'

/** Arabic, the scripts of India, Thai and their neighbours. */
private fun isTallLetter(letter: Char): Boolean = letter in '\u0600'..'\u109F' || letter in '\u1780'..'\u17FF'

/** The same character is drawn differently in Japanese and Chinese, so the text decides, not the phone. */
private fun localeOf(text: String): Locale =
    when {
        text.any(::isKana) -> Locale.JAPANESE
        text.any(::isHangul) -> Locale.KOREAN
        else -> Locale.getDefault()
    }
