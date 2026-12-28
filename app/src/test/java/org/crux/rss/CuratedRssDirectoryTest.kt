package org.crux.rss

import org.crux.ui.screen.crux.starterFeedPicks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CuratedRssDirectoryTest {
    private val allFeeds = CuratedRssDirectory.allFeeds
    private val bestReadsUrls: List<String> = BestReadsDirectory.category.feeds.map { it.url }

    private fun feed(url: String) = allFeeds.single { it.url == url }

    private fun topic(name: String) = CuratedRssDirectory.categories.single { it.name == name }

    @Test
    fun everyUrlIsUniqueAndHttps() {
        val keys = allFeeds.map { feedUrlKey(it.url) }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(allFeeds.all { it.url.startsWith("https://") })
        assertEquals("no source is listed under two topics", allFeeds.size, allFeeds.map { it.title }.toSet().size)
    }

    @Test
    fun everyTopicHasThreeToTwelveFeedsThatKnowTheirTopic() {
        val names = CuratedRssDirectory.categories.map { it.name }
        assertEquals(names.size, names.toSet().size)
        CuratedRssDirectory.categories.forEach { topic ->
            assertTrue(topic.name, topic.feeds.size in 3..12)
            assertTrue(topic.name, topic.description.isNotBlank())
            assertTrue(topic.name, topic.feeds.all { it.category == topic.name })
        }
    }

    @Test
    fun descriptionsAreShortAndCalm() {
        val tooLong = allFeeds.filter { it.description.isBlank() || it.description.length >= 80 }
        assertEquals(emptyList<String>(), tooLong.map { "${it.title}: ${it.description.length}" })
        val shouted = allFeeds.filter { '!' in it.description }
        assertEquals(emptyList<String>(), shouted.map { it.title })
    }

    @Test
    fun theLifeAndWorldTopicsKeepTheirSize() {
        val sizes =
            mapOf(
                "History" to 3,
                "Economics and money" to 4,
                "World and society" to 6,
                "Health and psychology" to 4,
                "India and South Asia" to 7,
                "Africa, Latin America and Asia" to 4,
                "Nature and environment" to 4,
                "Books, art and culture" to 5,
                "Craft, design and work" to 4,
                "Phones and computers" to 5,
            )
        assertEquals(sizes, sizes.mapValues { (name, _) -> topic(name).feeds.size })
    }

    @Test
    fun brokenAndStaleFeedsAreNoLongerSuggested() {
        val gone =
            listOf(
                "prekshaa.in",
                "indiaspirituality.blogspot.com",
                "vedanta.org",
                "arshabodha.org",
                "privacyguides.org",
                "blog.torproject.org",
            )
        val still = allFeeds.map { it.url }.filter { url -> gone.any { it in url } }
        assertEquals(emptyList<String>(), still)
    }

    @Test
    fun noThirdPartyProxiesOrPaywalledSources() {
        val urls = allFeeds.map { it.url.lowercase() }
        assertFalse(urls.any { "hnrss.org" in it })
        assertFalse(urls.any { "rsshub" in it })
        assertFalse(urls.any { "thebrowser" in it })
    }

    @Test
    fun sourcesThatPostALotSaySo() {
        listOf(
            "https://openai.com/news/rss.xml",
            "https://www.latent.space/feed",
            "https://news.ycombinator.com/rss",
            "https://feeds.arstechnica.com/arstechnica/index",
            "https://www.theverge.com/rss/index.xml",
            "https://lwn.net/headlines/rss",
            "https://engelsbergideas.com/feed/",
            "https://newlinesmag.com/feed/",
            "https://lawliberty.org/feed/",
            "https://www.theregister.com/feed/",
            "https://itsfoss.com/rss/",
            "https://www.ghacks.net/feed/",
            "https://feeds.macrumors.com/MacRumors-All",
            "https://www.marketingdive.com/feeds/news/",
            "https://www.pewresearch.org/feed/",
        ).forEach { assertTrue(it, "Posts often" in feed(it).description) }
        assertTrue("Posts rarely" in feed("https://www.ben-evans.com/benedictevans?format=rss").description)
    }

    @Test
    fun partlyPaidSourcesSaySo() {
        listOf(
            "https://stratechery.com/feed/",
            "https://www.404media.co/rss/",
            "https://www.technologyreview.com/topic/artificial-intelligence/feed",
            "https://longreads.com/feed/",
            "https://www.psychiatrymargins.com/feed",
            "https://yourlocalepidemiologist.substack.com/feed",
            "https://www.construction-physics.com/feed",
            "https://commoncog.com/rss/",
            "https://www.aiweirdness.com/rss/",
        ).forEach { assertTrue(it, "paid" in feed(it).description) }
    }

    @Test
    fun sourcesWithAViewpointNameIt() {
        assertTrue("Conservative" in feed("https://lawliberty.org/feed/").description)
        assertTrue("democratic left" in feed("https://dissentmagazine.org/feed/").description)
        assertTrue("from the left" in feed("https://africasacountry.com/feed").description)
        assertTrue("from a Hindu view" in feed("https://www.dharmadispatch.in/rss/").description)
        assertTrue("from a Hindu view" in feed("https://pingaligopi.in/feed/").description)
        assertTrue("from an Indian view" in feed("https://harithateegela.blogspot.com/feeds/posts/default").description)
    }

    @Test
    fun sourcesThatAreNotWhatTheirNameSuggestsSaySo() {
        assertTrue("for men" in feed("https://lifemathmoney.com/feed/").description)
        assertTrue("promotions" in feed("https://lifemathmoney.com/feed/").description)
        assertTrue("not on crypto" in feed("https://cryptodemedici.medium.com/feed/").description)
    }

    @Test
    fun sourcesThatMixInShoppingDealsSaySo() {
        listOf(
            "https://feeds.macrumors.com/MacRumors-All",
            "https://www.imore.com/feeds.xml",
        ).forEach { assertTrue(it, "shopping deals" in feed(it).description) }
    }

    @Test
    fun starterFeedsAreUnchangedAndListedInAllFeeds() {
        assertEquals(
            listOf(
                "https://feeds.arstechnica.com/arstechnica/index",
                "https://news.ycombinator.com/rss",
                "https://www.eff.org/rss/updates.xml",
                "https://simonwillison.net/atom/entries/",
            ),
            CuratedRssDirectory.starterFeeds.map { it.url },
        )
        val all = allFeeds.map { it.url }.toSet()
        assertTrue(CuratedRssDirectory.starterFeeds.all { it.url in all })
    }

    @Test
    fun setupPicksOneSourceForEachKindOfReading() {
        val picks = starterFeedPicks()
        assertEquals(
            listOf(
                "Aeon Essays",
                "Quanta Magazine",
                "JSTOR Daily",
                "Our World in Data",
                "The Dial",
                "Greater Good Magazine",
                "India Development Review",
                "Rest of World",
                "bioGraphic",
                "The Creative Independent",
                "Madras Heritage and Carnatic Music",
            ),
            picks.map { it.title },
        )
        val others = picks.map { it.category }.filter { it != BestReadsDirectory.CATEGORY_NAME }
        assertEquals("one for each topic", others.size, others.toSet().size)
    }

    /** The privacy page says Hacker News Best is off until someone adds it. */
    @Test
    fun setupPicksNothingBusyPaidOrFromHackerNews() {
        val picks = starterFeedPicks()
        assertFalse(picks.any { it.url == BestReadsDirectory.HACKER_NEWS_BEST_URL || "ycombinator" in it.url })
        assertFalse(picks.any { "Posts often" in it.description || "paid" in it.description })
    }

    @Test
    fun bestReadsIsFirstWithAeonAndQuantaLeading() {
        val first = CuratedRssDirectory.categories.first()
        assertEquals("Best reads", first.name)
        assertEquals(
            listOf("https://aeon.co/essays/feed.rss", "https://www.quantamagazine.org/feed/"),
            first.feeds.take(2).map { it.url },
        )
        assertEquals(12, first.feeds.size)
    }

    @Test
    fun everyBestReadHasAProfile() {
        bestReadsUrls.forEach { assertNotNull(it, BestReadsDirectory.profileFor(it)) }
        assertNull(BestReadsDirectory.profileFor("https://example.org/feed"))
    }

    /**
     * These feeds send a line or two in place of the article, so the app cannot tell from the words it
     * gets that the pieces behind them are long. The list has to say it.
     */
    @Test
    fun essaysBehindShortSummariesCountAsLongForm() {
        listOf(
            "https://ourworldindata.org/atom.xml",
            "https://dissentmagazine.org/feed/",
            "https://www.clearerthinking.org/blog-feed.xml",
            "https://edgeeffects.net/feed/",
            "https://thepointmag.com/feed/",
            "https://www.hinduismtoday.com/feed/",
        ).forEach { assertTrue(it, BestReadsDirectory.profileFor(it)!!.isLongForm) }
    }

    @Test
    fun shorterPiecesStayLongerWithoutClaimingToBeLong() {
        listOf(
            "https://restofworld.org/feed/latest/",
            "https://publicdomainreview.org/rss.xml",
            "https://biographic.com/feed/",
            "https://sriramv.com/feed/",
        ).forEach {
            val profile = BestReadsDirectory.profileFor(it)!!
            assertFalse(it, profile.isLongForm)
            assertTrue(it, profile.isSlow)
        }
    }

    @Test
    fun briskFeedsAreJudgedByTheirArticles() {
        listOf(
            "https://e360.yale.edu/feed.xml",
            "https://voxdev.org/rss.xml",
            "https://feeds.arstechnica.com/arstechnica/index",
        ).forEach { assertNull(it, BestReadsDirectory.profileFor(it)) }
    }

    @Test
    fun profileForIgnoresWhitespaceAndTrailingSlash() {
        assertNotNull(BestReadsDirectory.profileFor("  https://www.quantamagazine.org/feed  "))
        assertNotNull(BestReadsDirectory.profileFor("https://aeon.co/essays/feed.rss/"))
    }

    @Test
    fun profilesMatchTheirRole() {
        val hn = BestReadsDirectory.profileFor(BestReadsDirectory.HACKER_NEWS_BEST_URL)!!
        assertTrue(hn.isCuratedDiscussion)
        assertFalse(hn.isLongForm)
        assertEquals(30L * 60L * 1000L, hn.minRefreshMs)
        val lobsters = BestReadsDirectory.profileFor(BestReadsDirectory.LOBSTERS_TOP_URL)!!
        assertTrue(lobsters.isCuratedDiscussion)
        assertEquals(0L, lobsters.minRefreshMs)
        val aeon = BestReadsDirectory.profileFor("https://aeon.co/essays/feed.rss")!!
        assertTrue(aeon.isLongForm)
        assertTrue(aeon.isSlow)
        assertFalse(FeedDepthProfile().isSlow)
    }
}
