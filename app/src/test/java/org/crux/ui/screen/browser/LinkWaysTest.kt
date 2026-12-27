package org.crux.ui.screen.browser

import org.crux.data.datastore.model.AppSettings
import org.crux.data.datastore.model.LinkOpenDefaultMethod
import org.crux.data.datastore.model.browserHosts
import org.crux.data.datastore.model.remove
import org.crux.data.datastore.model.upsert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The order in which a tapped link's ways are tried, and what turns each of them on. */
class LinkWaysTest {
    private val everythingOn = LinkChoices(clean = true, inReader = true, inCrux = true)

    @Test
    fun aLinkToASiteCruxShowsItselfOpensThereWhateverElseIsSet() {
        val instagram = "https://www.instagram.com/p/abc/"
        val x = "https://x.com/someone/status/1"
        val phoneOnly = everythingOn.copy(phoneSites = setOf("instagram.com", "x.com"))
        assertEquals(listOf(LinkWay.SiteScreen(instagram)), linkWays(instagram, phoneOnly))
        assertEquals(listOf(LinkWay.SiteScreen(x)), linkWays("$x?s=20&utm_source=share", everythingOn))
    }

    @Test
    fun onlySitesWithATabInCruxCountAsSuch() {
        listOf("instagram.com", "x.com", "twitter.com", "linkedin.com", "old.reddit.com", "redd.it", "mastodon.social")
            .forEach { assertTrue(it, opensInItsOwnTab(it)) }
        listOf("help.instagram.com", "help.x.com", "example.com", "notx.com", "").forEach { assertFalse(it, opensInItsOwnTab(it)) }
    }

    @Test
    fun aSiteSetToThePersonsOwnBrowserGoesThereBeforeReaderAndCrux() {
        val article = "https://news.example.com/2026/12/24/a-long-story"
        val choices = everythingOn.copy(phoneSites = setOf("example.com"))
        assertEquals(listOf(LinkWay.Phone(article)), linkWays(article, choices))
        assertEquals("another site is not touched", LinkWay.Reader("https://other.org/news/a-b"), linkWays("https://other.org/news/a-b", choices).first())
    }

    @Test
    fun anArticleOpensInReaderOnlyWhenThatIsOn() {
        val article = "https://example.com/2026/12/24/a-long-story"
        assertEquals(listOf(LinkWay.Reader(article)), linkWays(article, everythingOn))
        assertEquals(
            listOf(LinkWay.ClaimingApp(article), LinkWay.CruxBrowser(article)),
            linkWays(article, everythingOn.copy(inReader = false)),
        )
    }

    @Test
    fun aPageReaderCannotShowStillOpensSomewhere() {
        val shop = "https://example.com/"
        assertEquals(listOf(LinkWay.ClaimingApp(shop), LinkWay.CruxBrowser(shop)), linkWays(shop, everythingOn))
        assertEquals(listOf(LinkWay.Phone(shop)), linkWays(shop, everythingOn.copy(inCrux = false)))
    }

    @Test
    fun anAppThatClaimsTheLinkIsAskedBeforeCruxsOwnBrowser() {
        val video = "https://www.youtube.com/watch?v=abc123"
        assertEquals(listOf(LinkWay.ClaimingApp(video), LinkWay.CruxBrowser(video)), linkWays(video, everythingOn))
    }

    @Test
    fun aPageThatMovesOnByItselfNeverStartsAnotherApp() {
        val video = "https://www.youtube.com/watch?v=abc123"
        assertEquals(listOf(LinkWay.CruxBrowser(video)), linkWays(video, everythingOn, tapped = false))
    }

    @Test
    fun withCruxsBrowserOffThePhoneDecidesAsItAlwaysDid() {
        val video = "https://www.youtube.com/watch?v=abc123"
        val phone = LinkChoices(clean = true, inReader = false, inCrux = false)
        assertEquals(listOf(LinkWay.Phone(video)), linkWays(video, phone))
    }

    @Test
    fun aFileGoesToThePhoneBecauseNoPageCanShowIt() {
        listOf("https://example.com/report.pdf", "https://example.com/get/app.APK?v=2", "https://example.com/a.zip#x")
            .forEach { assertEquals(it, listOf(LinkWay.Phone(it)), linkWays(it, everythingOn)) }
        val page = "https://example.com/pdf"
        assertTrue(LinkWay.CruxBrowser(page) in linkWays(page, everythingOn))
    }

    @Test
    fun mailAndPhoneNumbersKeepTheirPath() {
        listOf("mailto:someone@example.com", "tel:+4312345", "sms:+4312345")
            .forEach { assertEquals(it, listOf(LinkWay.Phone(it)), linkWays(it, everythingOn)) }
    }

    @Test
    fun whatNothingCanOpenHasNoWay() {
        listOf("", "intent://example.com#Intent;end", "javascript:alert(1)", "file:///x", "crux://abcd", "example.com", "https://")
            .forEach { assertEquals(it, emptyList<LinkWay>(), linkWays(it, everythingOn)) }
    }

    /** Android ends an app that has too much to remember while it is in the background. */
    @Test
    fun aLinkLongerThanAnyRealOneHasNoWay() {
        fun link(length: Int) = "https://example.com/?q=".let { it + "a".repeat(length - it.length) }
        assertEquals(LinkWay.CruxBrowser(link(32_000)), linkWays(link(32_000), everythingOn).last())
        assertEquals(emptyList<LinkWay>(), linkWays(link(32_001), everythingOn))
        assertEquals("nor to a site's own screen", emptyList<LinkWay>(), linkWays("https://x.com/a?q=" + "a".repeat(32_000), everythingOn))
    }

    @Test
    fun trackingIsRemovedOnlyWhenLinkCleaningIsOn() {
        val tracked = "https://example.com/?utm_source=feed"
        assertEquals(LinkWay.CruxBrowser("https://example.com/"), linkWays(tracked, everythingOn).last())
        assertEquals(LinkWay.CruxBrowser(tracked), linkWays(tracked, everythingOn.copy(clean = false)).last())
    }

    @Test
    fun anUnescapedLinkFromAFeedOpensToo() {
        val link = "https://example.com/a b|c"
        assertEquals(LinkWay.CruxBrowser(link), linkWays(link, everythingOn).last())
    }

    @Test
    fun theSitesSetToThePhoneCoverTheirOwnPagesOnly() {
        val saved =
            AppSettings
                .LinkOpenDefaults()
                .upsert("example.com", LinkOpenDefaultMethod.Browser)
                .upsert("shop.example.org", LinkOpenDefaultMethod.Browser)
        assertEquals(setOf("example.com", "shop.example.org"), saved.browserHosts())
        val choices = everythingOn.copy(inReader = false, phoneSites = saved.browserHosts())
        fun goesToPhone(url: String) = linkWays(url, choices) == listOf(LinkWay.Phone(url))
        assertTrue(goesToPhone("https://www.example.com/a"))
        assertTrue(goesToPhone("https://help.example.com/a"))
        assertTrue(goesToPhone("https://shop.example.org/a"))
        assertTrue(!goesToPhone("https://example.org/a"))
        assertTrue(!goesToPhone("https://notexample.com/a"))
        assertEquals(setOf("shop.example.org"), saved.remove("example.com").browserHosts())
    }
}
