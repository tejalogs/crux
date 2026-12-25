package org.crux.rss

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Only a label the publisher itself put there counts. Everything that is merely about adverts stays. */
@RunWith(RobolectricTestRunner::class)
class SponsoredItemsTest {
    private fun sponsored(
        title: String,
        link: String = "https://blog.example/2026/12/post",
        categories: List<String> = emptyList(),
    ) = SponsoredItems.isSponsored(title, link, categories)

    @Test
    fun aLabelInTheTitleMarksAnAdvert() {
        listOf(
            "[Sponsor] Ledger: accounts for small shops",
            "(Sponsor) A better window manager",
            "Tidy Mail: an inbox that ends [Sponsor]",
            "Learn Rust in a weekend (Sponsored)",
            "Sponsored: five tools for your garden",
            "SPONSORED | How Acme ships faster",
            "Sponsored post – Why teams pick Acme",
            "Advertorial: The kitchen of tomorrow",
            "Partner content: Saving for school",
            "[Anzeige] Jetzt Ökostrom testen",
            "Anzeige: Das neue Rad im Test",
            "Contenu sponsorisé : un hiver au chaud",
            "【PR】新しいノートの紹介",
            "[Advertisement] Winter sale",
        ).forEach { assertEquals(it, true, sponsored(it)) }
    }

    @Test
    fun anArticleAboutAdvertsStays() {
        listOf(
            "How sponsored posts took over podcasts",
            "The sponsor who left Formula 1",
            "Sponsor: we did not know about the case",
            "Werbung: Neue Regeln ab Januar",
            "1984 (advertisement)",
            "New insights into Alzheimer's disease (AD)",
            "[PR] Fix the parser",
            "Leeds United (promoted)",
            "Sponsored research at universities is down",
            "Anzeigen: so finden Sie eine Wohnung",
            "Ad blockers in 2026",
            "[Sponsorship] is a hard word",
            "",
        ).forEach { assertEquals(it, false, sponsored(it)) }
    }

    @Test
    fun aCategoryMarksAnAdvertOnlyWhenItSaysExactlyThat() {
        assertEquals(true, sponsored("Five tools", categories = listOf("Tools", " Sponsored ")))
        assertEquals(true, sponsored("Five tools", categories = listOf("sponsored-content")))
        assertEquals(true, sponsored("Five tools", categories = listOf("Advertorials")))
        assertEquals(false, sponsored("Five tools", categories = listOf("Advertising", "Marketing", "Sponsorship", "Werbung", "")))
    }

    @Test
    fun anAddressMarksAnAdvertOnlyAsAWholePart() {
        assertEquals(true, sponsored("Five tools", link = "https://news.example/sponsored/five-tools"))
        assertEquals(true, sponsored("Five tools", link = "https://news.example/life/Partner-Content/five-tools?x=1"))
        assertEquals(true, sponsored("Five tools", link = "https://news.example/brand-stories/five-tools-117.html"))
        assertEquals(false, sponsored("Five tools", link = "https://news.example/sponsored-research-falls"))
        assertEquals(false, sponsored("Five tools", link = "https://news.example/a?from=/sponsored/"))
        assertEquals(false, sponsored("Five tools", link = "https://sponsored.example/"))
        assertEquals(false, sponsored("Five tools", link = "not an address"))
    }

    @Test
    fun feedsOfAllThreeKindsPassTheirCategoriesOn() {
        val rss =
            """
            <rss version="2.0"><channel><title>News</title><link>https://news.example/</link>
              <item><title>Rain tomorrow</title><link>https://news.example/rain</link><category>Weather</category></item>
              <item><title>Five tools</title><link>https://news.example/tools</link>
                <category domain="x">Life</category><category><![CDATA[Sponsored]]></category></item>
            </channel></rss>
            """.trimIndent()
        val atom =
            """
            <feed xmlns="http://www.w3.org/2005/Atom"><title>News</title>
              <entry><id>1</id><title>Rain tomorrow</title><link href="https://news.example/rain"/><category term="weather"/></entry>
              <entry><id>2</id><title>Five tools</title><link href="https://news.example/tools"/><category term="c7" label="Sponsored"/></entry>
            </feed>
            """.trimIndent()
        val json =
            """
            {"version":"https://jsonfeed.org/version/1.1","title":"News","items":[
              {"id":"1","url":"https://news.example/rain","title":"Rain tomorrow","tags":["weather"]},
              {"id":"2","url":"https://news.example/tools","title":"Five tools","tags":["life","sponsored"]}]}
            """.trimIndent()
        listOf(rss, atom, json).forEach { body ->
            val articles = RssFeedParser.parse(body, "https://news.example/feed").articles
            assertEquals(listOf("Rain tomorrow", "Five tools"), articles.map { it.title })
            assertEquals(listOf("Rain tomorrow"), SponsoredItems.withoutSponsored(articles).map { it.title })
        }
    }
}
