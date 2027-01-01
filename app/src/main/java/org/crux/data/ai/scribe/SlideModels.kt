package org.crux.data.ai.scribe

/** How a slide is laid out. The words decide, not a fixed story shape. */
public enum class SlideLayout { Cover, Statement, BigNumber, Quote, Source }

public data class Slide(
    val layout: SlideLayout,
    /** The main words: the title, the sentence, the quote, or what the number means. */
    val text: String,
    /** Site name on the cover, speaker under a quote, author and site on the last slide. */
    val detail: String = "",
    /** Only for [SlideLayout.BigNumber]: the whole figure with its sign and unit, such as "$2.5 billion". */
    val figure: String = "",
)

public enum class SlideTemplate { Paper, Fog, Clay, Night }

public data class SlideDeck(
    val slides: List<Slide>,
    val template: SlideTemplate = SlideTemplate.Paper,
    /** The person's own name or handle, if they want it on the slides. */
    val byline: String = "",
    val siteName: String = "",
)
