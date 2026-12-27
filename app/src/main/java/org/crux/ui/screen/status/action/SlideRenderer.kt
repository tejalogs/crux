package org.crux.ui.screen.status.action

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import org.crux.data.ai.scribe.SlideDeck
import org.crux.data.ai.scribe.SlideDesigner
import org.crux.data.ai.scribe.SlideLayout

/** Draws one slide. The preview, the saved picture and the PDF page all come from here, so they match. */
internal object SlideRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1350

    /**
     * Draws slide [index] of [deck] on a [WIDTH] by [HEIGHT] canvas; nothing when there is no such slide.
     * Give the same [words] everywhere, or the preview says something else than the saved picture.
     */
    fun draw(
        canvas: Canvas,
        deck: SlideDeck,
        index: Int,
        words: SlideWords = SlideWords.Plain,
    ) {
        val slide = deck.slides.getOrNull(index) ?: return
        val theme = slideTheme(deck.template)
        val plan = planSlide(slide, theme, words)
        canvas.drawColor(theme.colors.background)
        plan.bar?.let { bar -> canvas.drawRect(bar, Paint().apply { color = theme.colors.accent }) }
        plan.mark?.let { mark ->
            val paint = slidePaint(mark.style.typeface, mark.style.color, mark.style.size, mark.text)
            canvas.drawText(mark.text, mark.left, mark.baseline, paint)
        }
        plan.texts.forEach { text ->
            canvas.save()
            canvas.translate(SlideFrame.MARGIN - text.words.hang, text.top - text.words.emptyAbove)
            text.words.layout.draw(canvas)
            canvas.restore()
        }
        canvas.drawRect(
            SlideFrame.MARGIN,
            SlideFrame.FOOTER_LINE,
            SlideFrame.MARGIN + SlideFrame.TEXT_WIDTH,
            SlideFrame.FOOTER_LINE + 2f,
            Paint().apply { color = theme.colors.line },
        )
        drawFooter(canvas, deck, index, theme.colors.muted, words)
    }

    /** False when the words of slide [index] do not fit at the smallest readable size. */
    fun fits(
        deck: SlideDeck,
        index: Int,
    ): Boolean = deck.slides.getOrNull(index)?.let { planSlide(it, slideTheme(deck.template), SlideWords.Plain).fits } ?: true

    /** A new deck measured with this phone's fonts: long texts are shared out at a sentence end, never cut. */
    fun fitted(deck: SlideDeck): SlideDeck = SlideDesigner.fitted(deck, ::fits)

    fun bitmap(
        deck: SlideDeck,
        index: Int,
        width: Int = WIDTH,
        words: SlideWords = SlideWords.Plain,
    ): Bitmap {
        val scale = width.toFloat() / WIDTH
        val bitmap = Bitmap.createBitmap(width, (HEIGHT * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        draw(canvas, deck, index, words)
        return bitmap
    }

    /**
     * Site name left, the person's name in the middle, position right. The first and the last slide name
     * the site in large letters already, so there the person's name takes the left place.
     */
    private fun drawFooter(
        canvas: Canvas,
        deck: SlideDeck,
        index: Int,
        color: Int,
        words: SlideWords,
    ) {
        val namesTheSite = deck.slides[index].layout in setOf(SlideLayout.Cover, SlideLayout.Source)
        val left = if (namesTheSite) deck.byline else deck.siteName
        val middle = if (namesTheSite) "" else deck.byline
        val end = SlideFrame.MARGIN + SlideFrame.TEXT_WIDTH
        val position = footerText(words.position(index + 1, deck.slides.size), color)
        val positionStart = end - position.width
        canvas.drawText(position.text, positionStart, SlideFrame.FOOTER_BASELINE, position.paint)

        val name = fittedFooter(left, color, room = positionStart - SlideFrame.MARGIN - SlideFrame.FOOTER_GAP)
        name?.let { canvas.drawText(it.text, SlideFrame.MARGIN, SlideFrame.FOOTER_BASELINE, it.paint) }

        val person = fittedFooter(middle, color, room = positionStart - SlideFrame.MARGIN) ?: return
        val start = (WIDTH - person.width) / 2
        val nameEnd = SlideFrame.MARGIN + (name?.width ?: 0f)
        val isClear = start >= nameEnd + SlideFrame.FOOTER_GAP && start + person.width <= positionStart - SlideFrame.FOOTER_GAP
        // Names that would touch are worse than one name less: the first and last slide have it too.
        if (isClear) canvas.drawText(person.text, start, SlideFrame.FOOTER_BASELINE, person.paint)
    }

    private class FooterText(
        val text: String,
        val paint: Paint,
    ) {
        val width: Float = paint.measureText(text)
    }

    private fun footerText(
        text: String,
        color: Int,
        size: Float = SlideFrame.FOOTER_SIZE,
    ) = FooterText(text, slidePaint(Typeface.SANS_SERIF, color, size.toInt(), text))

    /** A long name gets smaller letters; null when it is empty or too long even then. */
    private fun fittedFooter(
        text: String,
        color: Int,
        room: Float,
    ): FooterText? =
        listOf(SlideFrame.FOOTER_SIZE, SlideFrame.FOOTER_SIZE_MIN)
            .filter { text.isNotBlank() }
            .map { footerText(text, color, size = it) }
            .firstOrNull { it.width <= room }
}
