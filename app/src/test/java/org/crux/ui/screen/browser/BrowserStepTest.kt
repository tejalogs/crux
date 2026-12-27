package org.crux.ui.screen.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a page in Crux's browser may go, and what it can never start. */
class BrowserStepTest {
    private val page = "https://news.example.com/story"
    private val choices = LinkChoices(clean = true, inReader = true, inCrux = true)

    private fun step(
        url: String,
        from: String? = page,
        tapped: Boolean = true,
        redirect: Boolean = false,
        mainFrame: Boolean = true,
        openedByLink: Boolean = true,
        tried: Set<String> = emptySet(),
        choices: LinkChoices = this.choices,
    ) = browserStep(PageMove(url, from, tapped, redirect, mainFrame, openedByLink, tried), choices)

    @Test
    fun linksOnTheSameSiteStayHere() {
        assertEquals(BrowserStep.Stay, step("https://news.example.com/other"))
        assertEquals(BrowserStep.Stay, step("https://shop.example.com/"))
        assertEquals("not even with a rule for that site", BrowserStep.Stay, step(page + "?b", choices = choices.copy(phoneSites = setOf("example.com"))))
    }

    @Test
    fun aTapToAnotherSiteAsksForItsAppFirstAndNeverHopsIntoReader() {
        val article = "https://other.org/2026/12/24/a-long-story"
        assertEquals(BrowserStep.Leave(listOf(LinkWay.ClaimingApp(article))), step(article))
    }

    @Test
    fun aTapToASiteCruxShowsItselfOpensThere() {
        val post = "https://x.com/someone/status/1"
        assertEquals(BrowserStep.Leave(listOf(LinkWay.SiteScreen(post))), step(post))
    }

    @Test
    fun aTapToASiteKeptForThePhonesBrowserGoesThere() {
        val bank = "https://bank.example.org/login"
        assertEquals(BrowserStep.Leave(listOf(LinkWay.Phone(bank))), step(bank, choices = choices.copy(phoneSites = setOf("example.org"))))
    }

    @Test
    fun aPageThatMovesOnByItselfStaysHereAndStartsNothing() {
        assertEquals(BrowserStep.Stay, step("https://x.com/someone", tapped = false))
        assertEquals(BrowserStep.Stay, step("https://www.youtube.com/watch?v=a", tapped = false, redirect = true))
        listOf("mailto:a@example.com", "tel:+431", "intent://x#Intent;scheme=x;end", "market://details?id=a", "someapp://open")
            .forEach { assertEquals(it, BrowserStep.Ignore, step(it, tapped = false)) }
    }

    @Test
    fun aFeedsTapStillReachesTheRightAppThroughAShortener() {
        val video = "https://www.youtube.com/watch?v=a"
        assertEquals(BrowserStep.Leave(listOf(LinkWay.ClaimingApp(video))), step(video, from = null, tapped = false, redirect = true))
        assertEquals("a typed address stays here", BrowserStep.Stay, step(video, from = null, tapped = false, redirect = true, openedByLink = false))
        assertEquals("a script on the way is no redirect", BrowserStep.Stay, step(video, from = null, tapped = false))
        val map = "intent://maps.example.com/x#Intent;scheme=https;package=org.maps;end"
        assertEquals("a short link to a map", BrowserStep.OtherApp(map), step(map, from = null, tapped = false, redirect = true))
        assertEquals(BrowserStep.Ignore, step("crux://0a0b", from = null, tapped = false, redirect = true))
    }

    @Test
    fun httpBecomesHttpsAndASiteThatInsistsOnHttpIsSaidSo() {
        val link = "http://old.example.net/a?b=c"
        val secure = "https://old.example.net/a?b=c"
        assertEquals(BrowserStep.Load(secure), step(link))
        assertEquals(BrowserStep.Load(secure), step(link, tapped = false, redirect = true))
        assertEquals(BrowserStep.OnlyUnencrypted(link), step(link, tapped = false, redirect = true, tried = setOf(secure)))
    }

    @Test
    fun mailTelephoneAndOtherAppsNeedATap() {
        listOf("mailto:a@example.com", "tel:+431", "sms:+431", "intent://x#Intent;scheme=x;end", "market://details?id=a", "SomeApp://open", "geo:0,0?q=x")
            .forEach { assertEquals(it, BrowserStep.OtherApp(it), step(it)) }
    }

    @Test
    fun cruxsOwnLinksFilesAndCodeNeverLeaveThePage() {
        listOf(
            "crux://0a0b", " CRUX://0a0b", "flare-event://0a", "file:///sdcard/x", "content://org.crux/x", "javascript:alert(1)",
            "data:text/html,x", "blob:https://news.example.com/1", "about:blank", "view-source:https://news.example.com", "", "no address",
        ).forEach { assertEquals(it, BrowserStep.Ignore, step(it)) }
    }

    @Test
    fun framesShowTheirOwnContentAndStartNothing() {
        listOf("https://frame.example.org/", "http://frame.example.org/", "about:srcdoc", "data:text/html,x", "blob:https://news.example.com/1")
            .forEach { assertEquals(it, BrowserStep.Stay, step(it, tapped = false, mainFrame = false)) }
        assertEquals(BrowserStep.Ignore, step("intent://x#Intent;scheme=x;end", tapped = false, mainFrame = false))
        assertEquals(BrowserStep.OtherApp("mailto:a@example.com"), step("mailto:a@example.com", mainFrame = false))
    }

    @Test
    fun onlyAnAppsOwnSchemeCountsAsOne() {
        listOf("mailto", "tel", "market", "SomeApp", "intent").forEach { assertTrue(it, isAppScheme(it)) }
        listOf(null, "", "https", "HTTP", "Crux", "flare-event", "file", "content", "javascript", "data").forEach { assertFalse("$it", isAppScheme(it)) }
    }
}
