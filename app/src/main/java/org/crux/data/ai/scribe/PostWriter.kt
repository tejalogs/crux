package org.crux.data.ai.scribe

/** Finds what matters in a source and writes a post from it, by rules alone. */
public object PostWriter {
    public fun brief(source: PostSource): PostBrief = PostBrief(source, emptyList())

    /** [ownView] is what the person thinks; it goes first, and nothing is added when it is empty. */
    public fun write(
        brief: PostBrief,
        kind: PostKind,
        length: PostLength,
        ownView: String = "",
    ): String = listOf(ownView, brief.source.title, brief.source.url).filter { it.isNotBlank() }.joinToString("\n\n")
}
