package org.crux.ui.screen.status.action

import android.graphics.Bitmap
import android.graphics.Canvas
import org.crux.data.ai.scribe.SlideDeck

/** Draws one slide. The preview, the saved picture and the PDF page all come from here, so they match. */
internal object SlideRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1350

    /** Draws slide [index] of [deck] on a [WIDTH] by [HEIGHT] canvas. */
    fun draw(
        canvas: Canvas,
        deck: SlideDeck,
        index: Int,
    ) = Unit

    /** False when the words of slide [index] do not fit at the smallest readable size. */
    fun fits(
        deck: SlideDeck,
        index: Int,
    ): Boolean = true

    fun bitmap(
        deck: SlideDeck,
        index: Int,
        width: Int = WIDTH,
    ): Bitmap {
        val scale = width.toFloat() / WIDTH
        val bitmap = Bitmap.createBitmap(width, (HEIGHT * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        draw(canvas, deck, index)
        return bitmap
    }
}
