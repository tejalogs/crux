package org.crux.data.ai.scribe

/** Made-up articles for the writer's tests. */
internal object PostTestArticles {
    /** Neutral sentences that never score well, to give a test article a real article's size. */
    private fun filler(paragraphs: Int): List<String> =
        (1..paragraphs).map { at ->
            "They walked along the bank for a while and talked about supper number $at. " +
                "It was a slow afternoon, and nobody was in a hurry to go back inside. " +
                "Then somebody brought out tea, and that was the end of the talking for a time."
        }

    private val riverBody =
        listOf(
            "The River Alder lost 40 percent of its salmon after the Holt dam was built in 1962.",
            "Biologists at Alder College found that young salmon die in the warm water behind the dam, because it holds too little oxygen.",
            "“We counted fish every morning for nine years, and the numbers never came back,” said Mara Lindqvist, who led the survey.",
            "But this was not the whole story.",
        ) + filler(4) +
            listOf(
                "Removing the Holt dam would cost about 30 million dollars, according to the county.",
                "Farmers near the dam say the river may flood their fields without it.",
            ) + filler(4) +
            listOf("A smaller dam upstream was removed in 2009, and salmon returned to that stretch within four years.")

    val river: PostSource =
        PostSource(
            title = "Why the River Alder lost its salmon",
            text = riverBody.joinToString("\n\n"),
            html =
                "<div><p class=\"byline\">By Jonas Feld</p>" + riverBody.joinToString("") { "<p>$it</p>" } +
                    "<figure><img src=\"a.jpg\"><figcaption>The Holt dam in spring.</figcaption></figure>" +
                    "<h3>About the author</h3><p>Jonas Feld found that rivers and salmon make good company in 1999.</p>" +
                    "<p>The post Why the River Alder lost its salmon appeared first on River Notes.</p></div>",
            author = "Jonas Feld",
            siteName = "River Notes",
            url = "https://rivernotes.example/articles/2026/12/why-the-river-alder-lost-its-salmon-and-what-could-bring-them-back",
        )

    /** An article by Jonas Feld that holds [paragraphs] and otherwise nothing worth a line. */
    fun valley(vararg paragraphs: String): PostSource =
        PostSource(
            title = "Living beside the valley",
            text = (paragraphs.toList() + filler(6)).joinToString("\n\n"),
            author = "Jonas Feld",
            siteName = "River Notes",
            url = "https://rivernotes.example/valley",
        )

    val essay: PostSource =
        PostSource(
            title = "On keeping a notebook",
            text =
                (
                    listOf(
                        "I started keeping a notebook because my memory kept only the loud parts of a day.",
                        "My notebook taught me that small things stay with me only when I write them down.",
                    ) + filler(6)
                ).joinToString("\n\n"),
            author = "Ines Moreau",
            siteName = "Slow Pages",
            url = "https://slowpages.example/notebook",
        )

    val teaser: PostSource =
        PostSource(
            title = "The hidden life of moss",
            text =
                "Moss can survive a century of drought and turn green within minutes of rain.\n\n - by Teo Brandt\n\nRead on Garden Quarterly",
            siteName = "Garden Quarterly",
            url = "https://garden.example/moss",
        )

    val socialPost: PostSource =
        PostSource(
            title = "",
            text =
                "I spent ten years fixing other people's bicycles. Most of them only needed air in the tyres. " +
                    "Check the simple thing first. #bikes https://bikes.example/shop",
            author = "Rosa Keller",
            siteName = "Mastodon",
            url = "https://social.example/@rosa/1",
        )

    const val HINDI: String =
        "नदी का पानी पिछले बीस वर्षों में बहुत कम हो गया है। वैज्ञानिकों ने पाया कि बाँध के कारण मछलियाँ मर रही हैं। " +
            "गाँव के लोग अब कुओं से पानी लाते हैं और खेतों में कम फसल उगाते हैं।"

    const val GERMAN: String =
        "Am 3. Oktober wurde die alte Brücke über den Fluss nach zwölf Jahren wieder geöffnet. " +
            "Dr. Weber und die Stadt haben den Umbau der Brücke gemeinsam geplant. " +
            "Viele Bewohner nutzen die Brücke z.B. für den Weg zur Arbeit oder zur Schule."

    const val JAPANESE: String =
        "古い橋が十二年ぶりに開通し、町の人々が川を渡れるようになった。市は橋の修理に三億円を使ったと発表した。" +
            "川の水は毎年春になると増えるため、新しい橋は前より高く作られた。"
}
