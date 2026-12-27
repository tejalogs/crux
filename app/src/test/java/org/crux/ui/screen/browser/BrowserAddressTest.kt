package org.crux.ui.screen.browser

import org.crux.ui.screen.home.LinkTarget
import org.crux.ui.screen.home.resolveLinkTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** With Robolectric, because the names of other scripts are turned into ASCII by Android's own ICU. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class BrowserAddressTest {
    @Test
    fun onePageIsRecognisedHoweverItsAddressIsWritten() {
        listOf(
            "http://example.com" to "https://example.com/",
            "https://Example.com/caf\u00e9?a=b c#top" to "https://example.com/caf%C3%A9?a=b%20c",
            "https://example.com:443/a" to "https://example.com/a",
            "https://example.com/100%" to "https://example.com/100%",
        ).forEach { (one, other) -> assertTrue("$one $other", samePage(one, other)) }
        listOf(
            "https://example.com/a" to "https://example.com/b",
            "https://example.com/a" to "https://www.example.com/a",
            "https://example.com/a?x=1" to "https://example.com/a?x=2",
            "https://example.com:8443/" to "https://example.com/",
            null to "https://example.com/",
            "about:blank" to "about:blank",
        ).forEach { (one, other) -> assertFalse("$one $other", samePage(one, other)) }
    }

    @Test
    fun signInPagesAreKnownByTheirAddress() {
        listOf(
            "https://example.com/login",
            "https://example.com/en/Sign-In?next=/a",
            "https://login.example.com/",
            "https://example.com/login.php#x",
            "https://example.com/oauth2/authorize?client=1",
        ).forEach { assertTrue(it, isSignInAddress(it)) }
        listOf(
            null,
            "https://example.com/",
            "https://example.com/blog/how-to-login-safely",
            "https://example.com/challenge/2026",
            "https://example.com/article?next=/login",
        ).forEach { assertFalse("$it", isSignInAddress(it)) }
    }

    @Test
    fun anUnencryptedLinkIsTriedOverHttps() {
        assertEquals("https://example.com/path?a=1#b", secureAddress("http://example.com/path?a=1#b"))
        assertEquals("https://example.com/path", secureAddress("HTTP://Example.com:80/path"))
        assertEquals("https://example.com/path", secureAddress("https://example.com:443/path"))
    }

    @Test
    fun aPortThatIsNotTheUsualOneStays() {
        assertEquals("https://example.com:8443/x", secureAddress("https://example.com:8443/x"))
        assertEquals("https://example.com:8080/x", secureAddress("http://example.com:8080/x"))
    }

    @Test
    fun charactersFeedsForgetToEscapeAreEscaped() {
        assertEquals("https://example.com/a%20b%7Cc?q=%22x%22", secureAddress("https://example.com/a b|c?q=\"x\""))
        assertEquals("already escaped text is left alone", "https://example.com/a%20b", secureAddress("https://example.com/a%20b"))
    }

    @Test
    fun aHostInAnotherScriptIsWrittenTheWayTheNetworkKnowsIt() {
        assertEquals("https://xn--mnchen-3ya.example/a", secureAddress("https://münchen.example/a"))
    }

    /** The rules of 2003 turned these letters into others, and so into somebody else's site. */
    @Test
    fun lettersOnlyTheNewerRulesKeepNameTheSameSiteAsInEveryBrowser() {
        assertEquals("https://xn--fa-hia.de/", secureAddress("https://faß.de/"))
        assertEquals("https://xn--strae-oqa.de/", secureAddress("https://straße.de/"))
        assertEquals("https://xn--nxasmm1c.gr/", secureAddress("https://βόλος.gr/"))
        assertEquals("https://xn--fa-hia.de", typedAddress("faß.de"))
        assertEquals("what a site is called on the list of exceptions", "xn--fa-hia.de", siteName(typedAddress("www.FAß.de")))
        assertEquals("a full stop of another script", "https://example.com/", secureAddress("https://ｅxample。com/"))
    }

    @Test
    fun aNameTheRulesForbidIsRefused() {
        listOf("https://a\u200db.example/", "https://\u05d0a.example/", "https://bank.example\uff0f.evil.example/", "https://\u0301a.example/")
            .forEach { assertNull(it, secureAddress(it)) }
    }

    @Test
    fun hostsWithAnUnderscoreAndPlainNumbersWork() {
        assertEquals("https://my_blog.example.com/1", secureAddress("https://my_blog.example.com/1"))
        assertEquals("https://192.0.2.7/x", secureAddress("https://192.0.2.7/x"))
        assertEquals("https://[2001:db8::1]/x", secureAddress("https://[2001:db8::1]/x"))
    }

    @Test
    fun aNameAndPasswordInFrontOfTheHostAreDropped() {
        // "https://bank.example@evil.example" is evil.example: say so, and send no one's password.
        assertEquals("https://evil.example/x", secureAddress("https://bank.example@evil.example/x"))
        assertEquals("evil.example", siteName(secureAddress("https://bank.example@evil.example/x")))
    }

    @Test
    fun anythingButAWebAddressWithAHostIsRefused() {
        listOf(
            "",
            "example.com",
            "https://",
            "https:///path",
            "https://?x=1",
            "https://exa mple.com/",
            "https://a..b/",
            "https://bank.example\\@evil.example/",
            "https://ex%61mple.com/",
            "https://example.com/line\nbreak",
            "https://example.com:notaport/",
            "ftp://example.com/x",
            "file:///data/local/tmp",
            "javascript:alert(1)",
            "javascript://alert(1)",
            "intent://example.com#Intent;scheme=https;end",
            "crux://abcdef",
            "data:text/html,hello",
            "about:blank",
        ).forEach { assertNull(it, secureAddress(it)) }
    }

    @Test
    fun aTypedAddressNeedsNoHttps() {
        assertEquals("https://example.com", typedAddress(" example.com "))
        assertEquals("https://example.com/path", typedAddress("http://example.com/path"))
        assertEquals("https://example.com:8443/a@b", typedAddress("example.com:8443/a@b"))
    }

    @Test
    fun wordsAndMailAddressesAreNotWebAddresses() {
        listOf("weather today", "weather", "someone@example.com", "mailto:someone@example.com", "file:///x", "crux://ab", "")
            .forEach { assertNull(it, typedAddress(it)) }
    }

    @Test
    fun theSiteNameIsTheHostWithoutWww() {
        assertEquals("example.com", siteName("https://www.example.com/a"))
        assertEquals("news.example.co.uk", siteName("https://news.example.co.uk./a"))
        assertEquals("", siteName("about:blank"))
        assertEquals("", siteName(null))
    }

    @Test
    fun pagesOfOneSiteBelongTogether() {
        assertTrue(sameSite("https://www.example.com/a", "https://shop.example.com/b"))
        assertTrue(sameSite("https://a.example.co.uk/", "https://b.example.co.uk/"))
        assertFalse(sameSite("https://a.example.co.uk/", "https://other.co.uk/"))
        assertFalse(sameSite("https://example.com/", "https://example.org/"))
        assertFalse(sameSite(null, null))
        assertFalse(sameSite("https://example.com/", "mailto:a@example.com"))
    }

    @Test
    fun theOriginIsWhatWebViewAsksFor() {
        assertEquals("https://www.example.com", originOf("https://www.example.com/a?b=c"))
        assertEquals("https://example.com:8443", originOf("https://example.com:8443/"))
        assertNull(originOf("about:blank"))
    }

    @Test
    fun aLinkToASiteInAnotherAlphabetIsNotRefused() {
        val link = "https://münchen.example/plan"
        assertEquals(LinkTarget.SystemBrowser(link), resolveLinkTarget(link))
    }
}
