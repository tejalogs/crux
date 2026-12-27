package org.crux.data.ai.scribe

/**
 * What a post is made from. Every word Crux puts in a post or on a slide comes from here or from
 * the person: nothing is made up to fill a gap.
 */
public data class PostSource(
    val title: String,
    /** Plain text, paragraphs separated by a blank line. */
    val text: String,
    /** The article's HTML when it is known: it keeps paragraphs, headings and quotes apart. */
    val html: String? = null,
    val author: String = "",
    val siteName: String = "",
    val url: String = "",
)

public enum class PostKind { KeyPoints, OneIdea, Quote }

public enum class PostLength { Short, Long }

/**
 * One sentence worth passing on, or a few unbroken ones of a social post. [sentence] is the source's own; [shown] is
 * shorter when it was reworded.
 */
public data class KeyPoint(
    val sentence: String,
    val shown: String = sentence,
) {
    val isVerbatim: Boolean get() = shown == sentence
}

public data class PostQuote(
    val text: String,
    /** Only when the source names the speaker right beside the quote. */
    val speaker: String = "",
)

/** What was found in the source, in the source's order. Posts and slides are both made from this. */
public data class PostBrief(
    val source: PostSource,
    val points: List<KeyPoint>,
    /** The point that says the most; one of [points]. Null when nothing was good enough. */
    val mainPoint: KeyPoint? = null,
    val quote: PostQuote? = null,
    /** The most words one post or one set of slides may take from the source, unchanged ones counted. */
    val copiedWordLimit: Int = 90,
) {
    /** The kinds this source can fill honestly, best first. Never empty: a title and a link always work. */
    val kinds: List<PostKind>
        get() =
            buildList {
                if (points.size >= 2) add(PostKind.KeyPoints)
                add(PostKind.OneIdea)
                if (quote != null) add(PostKind.Quote)
            }
}
