package org.crux.data.ai.scribe

/**
 * Finds what matters in a source and writes a post from it, by rules alone. Everything about the
 * subject is the source's own words, marked as such; there is no text of ours to fill a gap with.
 */
public object PostWriter {
    public fun brief(source: PostSource): PostBrief {
        val article = Article.of(source)
        val ranked = KeySentences.rank(article)
        val picked =
            if (article.isSocialPost) {
                SocialPassages.pick(article, ranked)
            } else {
                KeySentences.pick(article, ranked).map { PickedLine(it.place, it.sentence.text) }
            }
        return PostBrief(
            source = source,
            points = picked.sortedBy { it.place }.map { KeyPoint(it.text) },
            mainPoint = picked.firstOrNull()?.let { KeyPoint(it.text) },
            quote = ArticleQuotes.best(article, ranked, picked.map { it.text }.toSet()),
            copiedWordLimit = article.copiedWordLimit,
        )
    }

    /**
     * [ownView] is what the person thinks; it goes first, and nothing is added when it is empty.
     * The rest shrinks to fit around it, but their words, the source and the link are never cut.
     */
    public fun write(
        brief: PostBrief,
        kind: PostKind,
        length: PostLength,
        ownView: String = "",
    ): String {
        val view = ownView.trim()
        val shapes =
            PostLayouts(brief)
                .shapes(kind, length)
                .filter { it.isNotBlank() }
                .map { if (view.isEmpty()) it else "$view\n\n$it" }
                .toList()
        return shapes.firstOrNull { fits(it, length) } ?: shapes.lastOrNull() ?: view
    }

    private fun fits(
        text: String,
        length: PostLength,
    ): Boolean =
        when (length) {
            PostLength.Short -> weightedLength(text) <= PostLimits.SHORT
            PostLength.Long -> text.length <= PostLimits.LONG
        }
}
