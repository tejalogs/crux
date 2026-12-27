package org.crux.data.ai.scribe

import java.net.URI
import java.net.URISyntaxException

/** Turns a brief into slides. A short source gives a short deck; it is never padded. */
public object SlideDesigner {
    /** With the first and the last slide this makes ten at most, which people still swipe through. */
    private const val MAX_POINTS = 8
    private const val MAX_BIG_NUMBERS = 2

    private const val SHORTEST_QUOTE_WORDS = 6

    /** Below this share the sentence says something of its own beside the quote, and that would be lost. */
    private const val QUOTE_SHARE = 0.6

    public fun deck(
        brief: PostBrief,
        kind: PostKind = PostKind.KeyPoints,
        template: SlideTemplate = SlideTemplate.Paper,
        byline: String = "",
    ): SlideDeck {
        val source = brief.source.tidy()
        val opening = brief.mainPoint ?: brief.points.firstOrNull()
        val untold = brief.points.filterNot { it.shown.sameWordsAs(source.title) || (source.title.isEmpty() && it == opening) }
        val middle =
            when (kind) {
                PostKind.KeyPoints -> pointSlides(keyPoints(untold, brief.mainPoint), brief.quote)
                PostKind.OneIdea -> pointSlides(oneIdea(untold, brief.mainPoint), brief.quote)
                PostKind.Quote -> brief.quote?.let { listOf(quoteSlide(it)) }.orEmpty()
            }
        val deck =
            fitted(
                SlideDeck(
                    slides = listOfNotNull(cover(source, opening)) + middle + listOfNotNull(sourceSlide(source)),
                    template = template,
                    byline = byline.oneLine(),
                    siteName = source.siteName,
                ),
                ::roughlyFits,
            )
        // No quote, or one too long for a slide: one idea is the honest next best.
        val hasNoQuote = kind == PostKind.Quote && deck.slides.none { it.layout == SlideLayout.Quote }
        return if (hasNoQuote) deck(brief, PostKind.OneIdea, template, byline) else deck
    }

    /**
     * Makes every slide of a new deck fit, with [fits] as the judge: a long text is shared out over two
     * slides at a sentence end, or left out as a whole. Nothing is cut inside a sentence.
     *
     * Only for decks fresh from [deck]. The person's own words are theirs to shorten.
     */
    public fun fitted(
        deck: SlideDeck,
        fits: (SlideDeck, Int) -> Boolean,
    ): SlideDeck = deck.copy(slides = deck.slides.flatMap { slide -> pieces(slide) { fits(deck.copy(slides = listOf(it)), 0) } })

    private fun pieces(
        slide: Slide,
        fits: (Slide) -> Boolean,
    ): List<Slide> =
        when {
            fits(slide) -> listOf(slide)
            slide.layout == SlideLayout.BigNumber -> pieces(slide.copy(layout = SlideLayout.Statement, figure = ""), fits)
            slide.layout == SlideLayout.Cover || slide.layout == SlideLayout.Source -> listOf(shortened(slide, fits))
            else -> sharedOut(slide, fits)
        }

    /** A title cannot be left out, so when even its first sentence is too long the renderer sets it smaller. */
    private fun shortened(
        slide: Slide,
        fits: (Slide) -> Boolean,
    ): Slide {
        val sentences = slide.text.sentences()
        return (sentences.size - 1 downTo 1)
            .map { slide.copy(text = sentences.take(it).joinToString(" ")) }
            .firstOrNull(fits) ?: slide
    }

    private fun sharedOut(
        slide: Slide,
        fits: (Slide) -> Boolean,
    ): List<Slide> {
        val bare = slide.text.withoutOwnMarks()
        val isMarked = bare != slide.text

        fun slideOf(words: String) = slide.copy(text = if (isMarked) words.inQuotationMarks() else words)
        val slides =
            bare.sentences().fold(emptyList<String>()) { made, sentence ->
                val together = made.lastOrNull()?.let { "$it $sentence" }
                if (together != null && fits(slideOf(together))) made.dropLast(1) + together else made + sentence
            }
        // All or nothing: with one sentence missing, the others could seem to say something else.
        return slides.map(::slideOf).takeIf { it.all(fits) }.orEmpty()
    }

    private fun keyPoints(
        points: List<KeyPoint>,
        main: KeyPoint?,
    ): List<KeyPoint> {
        if (points.size <= MAX_POINTS) return points
        val first = points.take(MAX_POINTS)
        return if (main == null || main in first || main !in points) first else first.dropLast(1) + main
    }

    private fun oneIdea(
        points: List<KeyPoint>,
        main: KeyPoint?,
    ): List<KeyPoint> {
        val idea = points.firstOrNull { it == main }
        // The main point is on the cover when there is no title; then one support is enough.
        if (idea == null && main != null) return points.take(1)
        val start = idea ?: points.firstOrNull() ?: return emptyList()
        val support = points.drop(points.indexOf(start) + 1).firstOrNull() ?: points.firstOrNull { it != start }
        return listOfNotNull(start, support)
    }

    private fun pointSlides(
        points: List<KeyPoint>,
        quote: PostQuote?,
    ): List<Slide> =
        points.fold(emptyList()) { made, point ->
            made + pointSlide(point, quote, mayBeNumber = made.count { it.layout == SlideLayout.BigNumber } < MAX_BIG_NUMBERS)
        }

    private fun pointSlide(
        point: KeyPoint,
        quote: PostQuote?,
        mayBeNumber: Boolean,
    ): Slide {
        val figure = if (mayBeNumber) SlideFigures.find(point.shown) else null
        return when {
            quote != null && point.isMostly(quote) -> quoteSlide(quote)
            figure != null -> Slide(SlideLayout.BigNumber, point.onSlide(), figure = figure)
            else -> Slide(SlideLayout.Statement, point.onSlide())
        }
    }

    private fun KeyPoint.isMostly(quote: PostQuote): Boolean {
        val said = quote.text.withoutMarks()
        val isLongEnough = said.split(' ').size >= SHORTEST_QUOTE_WORDS
        return isVerbatim &&
            quote.speaker.isNotBlank() &&
            isLongEnough &&
            said in sentence.oneLine() &&
            sentence.any { it in MARKS } &&
            said.length >= sentence.length * QUOTE_SHARE
    }

    private fun quoteSlide(quote: PostQuote): Slide = Slide(SlideLayout.Quote, quote.text.withoutMarks(), detail = quote.speaker.oneLine())

    /** Sentences taken over word for word are the article's, and the marks say so. */
    private fun KeyPoint.onSlide(): String = shown.oneLine().let { if (isVerbatim) it.inQuotationMarks() else it }

    private fun cover(
        source: PostSource,
        opening: KeyPoint?,
    ): Slide? =
        source.title
            .ifEmpty { opening?.onSlide().orEmpty() }
            .takeIf { it.isNotEmpty() }
            ?.let { Slide(SlideLayout.Cover, it, detail = source.siteName) }

    private fun sourceSlide(source: PostSource): Slide? {
        val credits = listOf(source.title, source.author, source.siteName).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        if (credits.isEmpty()) return null
        return Slide(SlideLayout.Source, credits.first(), detail = credits.drop(1).joinToString("\n"))
    }

    private fun PostSource.tidy(): PostSource =
        copy(title = title.oneLine(), author = author.oneLine(), siteName = siteName.oneLine().ifEmpty { siteOf(url) })
}

/** What each slide says, for people who cannot see the pictures. Numbered, so each text finds its picture. */
public fun imageDescriptions(deck: SlideDeck): String =
    deck.slides.withIndex().joinToString("\n\n") { (index, slide) -> "${index + 1}. ${imageDescription(slide)}" }

/** All words of one slide in reading order. The figure is left out: its sentence, which has it too, follows. */
public fun imageDescription(slide: Slide): String {
    val text = if (slide.layout == SlideLayout.Quote) slide.text.inQuotationMarks() else slide.text
    val figure = slide.figure.takeUnless { it in text }.orEmpty()
    return (listOf(figure, text) + slide.detail.lines())
        .filter { it.isNotBlank() }
        .joinToString(" ") { part -> if (part.last().isLetterOrDigit()) "$part." else part }
}

/**
 * About how many letters each layout holds at its smallest size. The renderer measures exactly; this
 * keeps a deck sound before anything is drawn, and stays on the careful side.
 */
private fun roughlyFits(
    deck: SlideDeck,
    index: Int,
): Boolean {
    val slide = deck.slides[index]
    val room =
        when (slide.layout) {
            SlideLayout.Cover -> 170
            SlideLayout.Statement -> 300
            SlideLayout.BigNumber -> 240
            SlideLayout.Quote -> 300
            SlideLayout.Source -> 240
        }
    // Japanese and Chinese letters are about twice as wide.
    return slide.text.length + slide.text.count { it.isWrittenWithoutSpaces() } <= room
}

private const val MARKS = "\"“”„«»「」『』"

private fun String.oneLine(): String = trim().replace(Regex("""\s+"""), " ")

private fun String.sameWordsAs(other: String): Boolean {
    fun String.bare() = lowercase().filter { it.isLetterOrDigit() }
    return bare() == other.bare()
}

/** Text that already has quotation marks keeps them: a second pair around it would only confuse. */
private fun String.inQuotationMarks(): String =
    when {
        isEmpty() || any { it in MARKS } -> this
        any { it in '\u3040'..'\u30FF' } -> "「$this」"
        else -> "“$this”"
    }

/** Takes off only a pair that goes around the whole text. */
private fun String.withoutOwnMarks(): String {
    val inner = drop(1).dropLast(1)
    val isWrapped = (startsWith('“') && endsWith('”')) || (startsWith('「') && endsWith('」'))
    return if (isWrapped && inner.none { it in MARKS }) inner else this
}

/** The quote slide has its own large mark. The comma before "she said" belongs to the sentence around the quote. */
private fun String.withoutMarks(): String {
    val line = oneLine()
    val inner = line.drop(1).dropLast(1)
    val isWrapped = line.length > 2 && line.first() in MARKS && line.last() in MARKS && inner.none { it in MARKS }
    return (if (isWrapped) inner else line).trim().removeSuffix(",")
}

private val sentenceEnd =
    Regex("""(?<=[.!?…])\s+(?=[\p{Lu}\p{Lo}\p{Nd}“"„«¿¡])|(?<=[.!?…][”"’»)])\s+(?=[\p{Lu}\p{Lo}\p{Nd}“"„«¿¡])|(?<=[。！？।])\s*(?=[^\s」』”])""")

/** A full stop after one of these does not end a sentence. */
private val abbreviation =
    Regex(
        """(?:^|[\s(“"])(?:Mr|Mrs|Ms|Dr|Prof|St|Sen|Gen|Gov|vs|No|Nr|Inc|Ltd|Jr|Sr|e\.g|i\.e|z\.B|(?:\p{Lu}\.)*\p{Lu})\.$""",
    )

private fun String.sentences(): List<String> =
    split(sentenceEnd).filter { it.isNotBlank() }.fold(emptyList()) { made, part ->
        val last = made.lastOrNull()
        if (last != null && abbreviation.containsMatchIn(last)) made.dropLast(1) + "$last $part" else made + part.trim()
    }

/** "example.org" for a link when the feed gives no name: the credit must not go missing. */
private fun siteOf(url: String): String =
    try {
        URI(url.trim()).host.orEmpty().removePrefix("www.")
    } catch (_: URISyntaxException) {
        // A broken link has no site to name; the slides then show the title and author alone.
        ""
    }
