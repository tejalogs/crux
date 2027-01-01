package org.crux.ui.screen.status.action

import org.crux.data.ai.scribe.PostBrief
import org.crux.data.ai.scribe.PostKind
import org.crux.data.ai.scribe.PostLength
import org.crux.data.ai.scribe.PostWriter
import org.crux.data.ai.scribe.Slide
import org.crux.data.ai.scribe.SlideDeck
import org.crux.data.ai.scribe.SlideFigures
import org.crux.data.ai.scribe.SlideLayout
import org.crux.data.ai.scribe.SlideTemplate
import org.crux.data.ai.scribe.quoted
import org.crux.ui.screen.home.LiveWebSite

/** One of the up to six forms of a post. Each keeps what the person changed in it. */
internal data class PostForm(
    val kind: PostKind,
    val length: PostLength,
)

/** Everything the person chose or typed in the post sheet, and nothing that can be worked out again. */
internal data class PostDraft(
    /** Null until they choose; the kind that suits the source best shows until then. */
    val chosenKind: PostKind? = null,
    val length: PostLength = PostLength.Short,
    val ownView: String = "",
    val editedTexts: Map<PostForm, String> = emptyMap(),
    val editedSlides: Map<PostKind, List<Slide>> = emptyMap(),
    val template: SlideTemplate = SlideTemplate.Paper,
    /** Lines the on-device model made shorter, by the source's own sentence. */
    val shorterLines: Map<String, String> = emptyMap(),
    val withPictures: Boolean = true,
    val sites: Set<LiveWebSite> = emptySet(),
) {
    /** Closing the sheet would lose something they made. */
    val hasOwnWork: Boolean get() = ownView.isNotBlank() || editedTexts.isNotEmpty() || editedSlides.isNotEmpty()
}

/** Far more than any site takes. It keeps a pasted book out of the saved state, which has little room. */
internal const val MOST_TYPED = 10_000

/** A source and what the person made of it so far. Every change gives a new [PostDraft]. */
internal class PostInProgress(
    brief: PostBrief,
    val draft: PostDraft,
) {
    val brief: PostBrief = brief.withShorterLines(draft.shorterLines)
    val kind: PostKind = draft.chosenKind?.takeIf { it in brief.kinds } ?: brief.kinds.first()
    private val form = PostForm(kind, draft.length)
    private val written: String by lazy { PostWriter.write(this.brief, kind, draft.length, draft.ownView) }

    /** The post as it stands: what the person typed, else what Crux wrote. */
    val text: String get() = draft.editedTexts[form] ?: written
    val isTextEdited: Boolean get() = form in draft.editedTexts

    /**
     * For sites that ask for a title. Crux's first line only names the source, so the article's title is
     * better, or the first point where there is none. Empty when the person wrote the first line themselves.
     */
    val headline: String
        get() {
            val withoutTheirs = PostWriter.write(brief, kind, draft.length, ownView = "")
            val isOurs = text.trim().lineSequence().first() == withoutTheirs.trim().lineSequence().first()
            val point = brief.mainPoint ?: brief.points.firstOrNull()
            return when {
                !isOurs -> ""
                brief.source.title.isNotBlank() -> brief.source.title
                point == null -> ""
                else -> if (point.isVerbatim) quoted(point.sentence) else point.shown
            }
        }

    /** They changed the start of the post by hand, so their view could not be put there. */
    val isOwnViewLeftOut: Boolean
        get() = isTextEdited && draft.ownView.isNotBlank() && !text.startsWith(draft.ownView.trim())

    fun withText(typed: String): PostDraft =
        if (typed == written) withoutTextEdits() else draft.copy(editedTexts = draft.editedTexts + (form to typed.take(MOST_TYPED)))

    fun withoutTextEdits(): PostDraft = draft.copy(editedTexts = draft.editedTexts - form)

    /** Their view goes first in the texts they edited too, in place of what they had written there before. */
    fun withOwnView(typed: String): PostDraft {
        val before = draft.ownView.trim()
        val after = typed.take(MOST_TYPED).trim()
        return draft.copy(
            ownView = typed.take(MOST_TYPED),
            editedTexts = draft.editedTexts.mapValues { (_, text) -> text.withViewReplaced(before, after) },
        )
    }

    /** [fresh] is the deck Crux made; the person's own slides, if they changed any, take the place of its slides. */
    fun deck(
        fresh: SlideDeck,
        byline: String,
    ): SlideDeck = fresh.copy(slides = slidesOf(fresh).map { it.withoutEmptyFigure() }, template = draft.template, byline = byline.trim())

    val areSlidesEdited: Boolean get() = kind in draft.editedSlides

    fun withSlideText(
        fresh: SlideDeck,
        index: Int,
        text: String,
    ): PostDraft =
        changeSlides(fresh) { slides ->
            slides.replaced(index) { slide ->
                val isNumber = slide.layout == SlideLayout.BigNumber
                // The large number must be the one in the sentence below it, also while that is being typed.
                slide.copy(text = text.take(MOST_TYPED), figure = if (isNumber) figureIn(text) else slide.figure)
            }
        }

    fun withSlideDetail(
        fresh: SlideDeck,
        index: Int,
        detail: String,
    ): PostDraft = changeSlides(fresh) { slides -> slides.replaced(index) { it.copy(detail = detail.take(MOST_TYPED)) } }

    fun withoutSlide(
        fresh: SlideDeck,
        index: Int,
    ): PostDraft = changeSlides(fresh) { slides -> slides.filterIndexed { at, _ -> at != index } }

    /** Several slides in place of one that was too full. */
    fun withSlideSharedOut(
        fresh: SlideDeck,
        index: Int,
        parts: List<Slide>,
    ): PostDraft = changeSlides(fresh) { slides -> slides.take(index) + parts + slides.drop(index + 1) }

    fun withoutSlideEdits(): PostDraft = draft.copy(editedSlides = draft.editedSlides - kind)

    private fun slidesOf(fresh: SlideDeck): List<Slide> = draft.editedSlides[kind] ?: fresh.slides

    private fun changeSlides(
        fresh: SlideDeck,
        change: (List<Slide>) -> List<Slide>,
    ): PostDraft {
        val slides = change(slidesOf(fresh))
        val others = draft.editedSlides - kind
        return draft.copy(editedSlides = if (slides == fresh.slides) others else others + (kind to slides))
    }
}

/** The lines the model made shorter in [this], by the sentence each came from. */
internal fun PostBrief.shorterLines(): Map<String, String> = points.filterNot { it.isVerbatim }.associate { it.sentence to it.shown }

private fun PostBrief.withShorterLines(lines: Map<String, String>): PostBrief =
    if (lines.isEmpty()) {
        this
    } else {
        copy(
            points = points.map { point -> lines[point.sentence]?.let { point.copy(shown = it) } ?: point },
            mainPoint = mainPoint?.let { point -> lines[point.sentence]?.let { point.copy(shown = it) } ?: point },
        )
    }

private fun String.withViewReplaced(
    before: String,
    after: String,
): String {
    val isAtTheStart = before.isNotEmpty() && (this == before || startsWith("$before\n"))
    return when {
        isAtTheStart -> listOf(after, removePrefix(before).trimStart('\n')).filter { it.isNotEmpty() }.joinToString("\n\n")
        before.isEmpty() && after.isNotEmpty() -> "$after\n\n$this"
        // Their own change to the start stands; a second copy of the view would be worse than none.
        else -> this
    }
}

private fun figureIn(text: String): String = SlideFigures.find(text.trim().removeSurrounding("“", "”")).orEmpty()

/** Without its number a number slide is a plain sentence. The next number typed makes it one again. */
private fun Slide.withoutEmptyFigure(): Slide =
    if (layout == SlideLayout.BigNumber && figure.isBlank()) copy(layout = SlideLayout.Statement) else this

private fun List<Slide>.replaced(
    index: Int,
    change: (Slide) -> Slide,
): List<Slide> = mapIndexed { at, slide -> if (at == index) change(slide) else slide }
