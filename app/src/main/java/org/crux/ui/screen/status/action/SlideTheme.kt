package org.crux.ui.screen.status.action

import android.content.Context
import android.graphics.Typeface
import org.crux.R
import org.crux.data.ai.scribe.SlideTemplate

/** Every text colour has a contrast of at least 4.5:1 on [background]. [line] is decoration only. */
internal data class SlideColors(
    val background: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val line: Int,
)

internal data class SlideTheme(
    val colors: SlideColors,
    val headline: Typeface,
)

internal fun slideColors(template: SlideTemplate): SlideColors =
    when (template) {
        SlideTemplate.Paper -> slideColors(0xFAF7F0, text = 0x1F2421, muted = 0x5A615C, accent = 0x2F5D50, line = 0xD9D4C7)
        SlideTemplate.Fog -> slideColors(0xE9EEF2, text = 0x16232E, muted = 0x4A5966, accent = 0x1F5A82, line = 0xC9D3DB)
        SlideTemplate.Clay -> slideColors(0xF3E4DA, text = 0x33201A, muted = 0x6B5046, accent = 0x9A3F24, line = 0xDFC9BB)
        SlideTemplate.Night -> slideColors(0x1C2733, text = 0xF2EFE8, muted = 0xA9B4BE, accent = 0x9CC5B4, line = 0x34424F)
    }

/** The system's own fonts: they cover most scripts and cost no room in the app. */
internal fun slideTheme(template: SlideTemplate): SlideTheme =
    SlideTheme(
        colors = slideColors(template),
        headline =
            when (template) {
                SlideTemplate.Paper, SlideTemplate.Clay -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                SlideTemplate.Fog, SlideTemplate.Night -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            },
    )

private const val OPAQUE = 0xFF000000.toInt()

private fun slideColors(
    background: Int,
    text: Int,
    muted: Int,
    accent: Int,
    line: Int,
) = SlideColors(OPAQUE or background, OPAQUE or text, OPAQUE or muted, OPAQUE or accent, OPAQUE or line)

/** Places and sizes on the 1080 by 1350 slide. On a phone 360 dp wide, 3 px here are 1 dp. */
internal object SlideFrame {
    const val MARGIN = 96f
    const val TEXT_WIDTH = 888

    /** Words stay above this line; below it is only the footer. */
    const val CONTENT_BOTTOM = 1150f
    const val FOOTER_LINE = 1192f
    const val FOOTER_BASELINE = 1254f
    const val FOOTER_SIZE = 32f

    /** A very long site name may go down to this, and is left out if it still does not fit. */
    const val FOOTER_SIZE_MIN = 26f
    const val FOOTER_GAP = 40f

    const val BAR_WIDTH = 96f
    const val BAR_HEIGHT = 8f
}

/** The few words the slides carry that are neither the article's nor the person's. */
internal data class SlideWords(
    val readFullArticle: String,
    /** "3 of 7", from the slide's number and the number of slides. */
    val position: (Int, Int) -> String,
) {
    companion object {
        /** No words at all, for places without resources. Pictures that leave the app use [from]. */
        val Plain = SlideWords(readFullArticle = "", position = { number, total -> "$number / $total" })

        fun from(context: Context): SlideWords =
            SlideWords(
                readFullArticle = context.getString(R.string.slide_read_full_article),
                position = { number, total -> context.getString(R.string.slide_position, number, total) },
            )
    }
}
