package org.crux.ui.screen.status.action

import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import org.crux.data.ai.scribe.Slide
import org.crux.data.ai.scribe.SlideFigures
import org.crux.data.ai.scribe.SlideLayout

/** A text and where its top edge goes. All texts start at the left margin and are as wide as the slide allows. */
internal data class PlacedText(
    val words: FittedText,
    val top: Float,
) {
    val bottom: Float get() = top + words.height
}

/** The large quotation mark. It is placed by its visible shape: a font leaves much empty room below it. */
internal data class PlacedMark(
    val text: String,
    val style: SlideTextStyle,
    val left: Float,
    val baseline: Float,
)

/** Where everything on one slide goes. Made first and drawn after, so that "does it fit" and the drawing agree. */
internal data class SlidePlan(
    val texts: List<PlacedText>,
    val bar: RectF? = null,
    val mark: PlacedMark? = null,
    val fits: Boolean = texts.all { it.words.fits },
)

/** Japanese has its own mark. */
private fun quoteMarkFor(text: String): String = if (text.any(::isKana)) "「" else "“"

private const val TOP = SlideFrame.MARGIN
private const val WIDTH = SlideFrame.TEXT_WIDTH

/** Titles stand on this line on the first and the last slide, so the deck opens and closes alike. */
private const val TITLE_BOTTOM = 1110f
private const val BAR_GAP = 52f

/** Slightly above the middle looks like the middle. */
private const val OPTICAL_MIDDLE = 0.45f

internal fun planSlide(
    slide: Slide,
    theme: SlideTheme,
    words: SlideWords,
): SlidePlan =
    when (slide.layout) {
        SlideLayout.Cover -> planCover(slide, theme)
        SlideLayout.Statement -> planStatement(slide, theme)
        SlideLayout.BigNumber -> planBigNumber(slide, theme)
        SlideLayout.Quote -> planQuote(slide, theme)
        SlideLayout.Source -> planSource(slide, theme, words)
    }

private fun planCover(
    slide: Slide,
    theme: SlideTheme,
): SlidePlan {
    val site = small(slide.detail, theme.colors.accent, height = 130)
    val title = fitText(slide.text, SlideTextStyle(theme.headline, theme.colors.text, 104, 72, 1.10f), WIDTH, 720)
    val titleTop = TITLE_BOTTOM - title.height
    return SlidePlan(
        texts = listOfNotNull(site?.let { PlacedText(it, TOP) }, PlacedText(title, titleTop)),
        bar = barAbove(titleTop, title),
    )
}

private fun planStatement(
    slide: Slide,
    theme: SlideTheme,
): SlidePlan {
    val text = fitText(slide.text, SlideTextStyle(theme.headline, theme.colors.text, 76, 52, 1.18f), WIDTH, 760)
    return SlidePlan(listOf(PlacedText(text, middle(text.height))))
}

private fun planBigNumber(
    slide: Slide,
    theme: SlideTheme,
): SlidePlan {
    val figure = SlideFigures.parts(slide.figure)
    val beside = SlideTextStyle(theme.headline, theme.colors.accent, 60, 48, 1.15f)
    val lead = figure.lead.takeIf { it.isNotEmpty() }?.let { fitText(it, beside, WIDTH, 110) }
    val tail = figure.tail.takeIf { it.isNotEmpty() }?.let { fitText(it, beside, WIDTH, 110) }
    val style = SlideTextStyle(theme.headline, theme.colors.accent, 240, 120, 1f)
    val size = oneLineSize(figure.core, style, WIDTH)
    val core = fitText(figure.core, style.copy(size = size ?: style.minSize), WIDTH, 480).let { it.copy(fits = it.fits && size != null) }
    val meaning = fitText(slide.text, SlideTextStyle(Typeface.SANS_SERIF, theme.colors.text, 52, 44, 1.30f), WIDTH, 480)
    return SlidePlan(stacked(listOf(lead to 0f, core.withoutEmptyRows() to 24f, tail to 28f, meaning to (if (tail == null) 88f else 60f))))
}

private fun planQuote(
    slide: Slide,
    theme: SlideTheme,
): SlidePlan {
    val markStyle = SlideTextStyle(Typeface.create(Typeface.SERIF, Typeface.BOLD), theme.colors.accent, 200, 200, 1f)
    val shape = Rect()
    val mark = quoteMarkFor(slide.text)
    slidePaint(markStyle.typeface, markStyle.color, markStyle.size, mark).getTextBounds(mark, 0, 1, shape)
    val text = fitText(slide.text, SlideTextStyle(Typeface.SERIF, theme.colors.text, 68, 48, 1.28f), WIDTH, 640)
    val speaker = small(slide.detail, theme.colors.muted, height = 120)
    val markRoom = shape.height() + 40f
    val top = middle((markRoom + text.height + (speaker?.let { it.height + 44f } ?: 0f)).toInt())
    val textTop = top + markRoom
    val left = if (text.isRightToLeft) SlideRenderer.WIDTH - TOP - shape.right else TOP - shape.left
    return SlidePlan(
        texts = listOfNotNull(PlacedText(text, textTop), speaker?.let { PlacedText(it, textTop + text.height + 44f) }),
        mark = PlacedMark(mark, markStyle, left = left, baseline = top - shape.top),
    )
}

private fun planSource(
    slide: Slide,
    theme: SlideTheme,
    words: SlideWords,
): SlidePlan {
    val invitation = small(words.readFullArticle, theme.colors.accent, height = 130, size = 44)
    val title = fitText(slide.text, SlideTextStyle(theme.headline, theme.colors.text, 64, 48, 1.18f), WIDTH, 560)
    val credits = small(slide.detail, theme.colors.muted, height = 220)
    val creditsRoom = credits?.let { it.height + 36f } ?: 0f
    val titleTop = TITLE_BOTTOM - creditsRoom - title.height
    return SlidePlan(
        texts =
            listOfNotNull(
                invitation?.let { PlacedText(it, TOP) },
                PlacedText(title, titleTop),
                credits?.let { PlacedText(it, TITLE_BOTTOM - it.height) },
            ),
        bar = barAbove(titleTop, title),
    )
}

/** Names and labels. Null when there is nothing to say, so that no empty room is kept for it. */
private fun small(
    text: String,
    color: Int,
    height: Int,
    size: Int = 40,
): FittedText? =
    text
        .takeIf { it.isNotBlank() }
        ?.let { fitText(it, SlideTextStyle(Typeface.SANS_SERIF, color, size, 32, 1.35f), WIDTH, height) }

private fun barAbove(
    top: Float,
    text: FittedText,
): RectF {
    val left = if (text.isRightToLeft) SlideRenderer.WIDTH - SlideFrame.MARGIN - SlideFrame.BAR_WIDTH else SlideFrame.MARGIN
    val bottom = top - BAR_GAP
    return RectF(left, bottom - SlideFrame.BAR_HEIGHT, left + SlideFrame.BAR_WIDTH, bottom)
}

private fun middle(height: Int): Float = TOP + ((SlideFrame.CONTENT_BOTTOM - TOP - height) * OPTICAL_MIDDLE).coerceAtLeast(0f)

/** One below the other around the middle, each with its own gap above. */
private fun stacked(rows: List<Pair<FittedText?, Float>>): List<PlacedText> {
    val shown = rows.mapNotNull { (text, gap) -> text?.let { it to gap } }
    val top = middle(shown.sumOf { (text, gap) -> (text.height + gap).toDouble() }.toInt())
    return shown.fold(emptyList()) { placed, (text, gap) ->
        placed + PlacedText(text, (placed.lastOrNull()?.bottom ?: top) + gap)
    }
}
