package org.crux.data.ai.scribe

/** Turns a brief into slides. A short source gives a short deck; it is never padded. */
public object SlideDesigner {
    public fun deck(
        brief: PostBrief,
        kind: PostKind = PostKind.KeyPoints,
        template: SlideTemplate = SlideTemplate.Paper,
        byline: String = "",
    ): SlideDeck =
        SlideDeck(
            slides =
                listOf(
                    Slide(SlideLayout.Cover, brief.source.title, detail = brief.source.siteName),
                    Slide(SlideLayout.Source, brief.source.title, detail = brief.source.siteName),
                ),
            template = template,
            byline = byline,
            siteName = brief.source.siteName,
        )
}
