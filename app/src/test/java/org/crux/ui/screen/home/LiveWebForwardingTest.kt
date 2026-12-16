package org.crux.ui.screen.home

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveWebForwardingTest {
    private val vanity = "https://tryvolume.app/what-went-viral-today?utm_source=whatwentviraltoday.com&utm_medium=domain&utm_campaign=vanity"

    /** Answers like the real forwarding address did on 16 Dec 2026: http to https, then 307 to tryvolume.app. */
    private class FakeFetcher(
        private val answers: Map<String, ShortLinkHop>,
    ) : ShortLinkFetcher {
        val asked = mutableListOf<String>()

        override suspend fun fetch(
            url: String,
            head: Boolean,
            readPage: Boolean,
        ): ShortLinkHop? {
            asked += url
            return answers[url] ?: ShortLinkHop(200, null)
        }
    }

    private fun resolve(
        url: String,
        fetcher: ShortLinkFetcher,
        isSafe: (String) -> Boolean = { true },
    ) = runBlocking { resolveForwardingAddress(url, fetcher, isSafe) }

    @Test
    fun onlyBareDomainsOfOtherSitesAreChecked() {
        assertTrue(isBareDomainLink("https://whatwentviraltoday.com"))
        assertTrue(isBareDomainLink("https://whatwentviraltoday.com/"))
        assertTrue(isBareDomainLink("http://www.whatwentviraltoday.com/?ref=x"))
        assertFalse(isBareDomainLink("https://example.com/news/story"))
        assertFalse(isBareDomainLink("https://t.co/abc"))
        assertFalse(isBareDomainLink("https://x.com/"))
        assertFalse(isBareDomainLink("https://www.instagram.com/"))
        assertFalse(isBareDomainLink("https://192.168.1.1/"))
        assertFalse(isBareDomainLink("https://localhost/"))
        assertFalse(isBareDomainLink("ftp://example.com/"))
        assertFalse(isBareDomainLink("https://user@example.com/"))
    }

    @Test
    fun aForwardToAnotherSiteIsFoundAcrossSameSiteHops() {
        val fetcher =
            FakeFetcher(
                mapOf(
                    "http://whatwentviraltoday.com/" to ShortLinkHop(308, "https://whatwentviraltoday.com/"),
                    "https://whatwentviraltoday.com/" to ShortLinkHop(307, vanity),
                ),
            )
        val forward = requireNotNull(resolve("http://whatwentviraltoday.com/", fetcher))
        assertEquals(vanity, forward.target)
        assertEquals(ForwardNotice("whatwentviraltoday.com", "tryvolume.app"), forward.notice)
        // Only the tapped site was asked, never the target.
        assertTrue(fetcher.asked.none { it.contains("tryvolume") })
    }

    @Test
    fun aSiteOfItsOwnOrARedirectThatStaysOnItGivesNothing() {
        assertNull(resolve("https://example.com/", FakeFetcher(emptyMap())))
        assertNull(resolve("https://example.com/", FakeFetcher(mapOf("https://example.com/" to ShortLinkHop(301, "https://www.example.com/")))))
        assertNull(resolve("https://example.com/news", FakeFetcher(mapOf("https://example.com/news" to ShortLinkHop(301, vanity)))))
    }

    @Test
    fun aForwardIntoThePrivateNetworkIsRefused() {
        val fetcher = FakeFetcher(mapOf("https://evil.example/" to ShortLinkHop(302, "http://router.lan/admin?utm_campaign=vanity")))
        assertNull(resolve("https://evil.example/", fetcher, isSafe = { !it.contains(".lan") }))
    }

    @Test
    fun signInAndConsentRedirectsAreLeftToTheBrowser() {
        val sso = FakeFetcher(mapOf("https://teams.microsoft.com/" to ShortLinkHop(302, "https://login.microsoftonline.com/common/oauth2?state=X&nonce=Y")))
        assertNull(resolve("https://teams.microsoft.com/", sso))
        val rebrand = FakeFetcher(mapOf("https://oldbrand.com/" to ShortLinkHop(301, "https://newbrand.com/?utm_source=oldbrand.com")))
        assertNull(resolve("https://oldbrand.com/", rebrand))
    }

    @Test
    fun aKnownForwardingDomainCountsWithoutTags() {
        val fetcher = FakeFetcher(mapOf("https://outlierposts.com/" to ShortLinkHop(307, "https://tryvolume.app/outlier-posts")))
        val notice = runBlocking { resolveForwardingAddress("https://outlierposts.com/", fetcher, { true }) }?.notice
        assertEquals(ForwardNotice("outlierposts.com", "tryvolume.app"), notice)
    }

    @Test
    fun onlyOneHeadRequestPerHopIsSent() {
        val fetcher = FakeFetcher(emptyMap())
        resolve("https://example.com/", fetcher)
        assertEquals(listOf("https://example.com/"), fetcher.asked)
    }

    @Test
    fun metaAndLinkedInAddressesAreNeverChecked() {
        assertFalse(isBareDomainLink("https://instagr.am/"))
        assertFalse(isBareDomainLink("https://www.threads.net/"))
        assertFalse(isBareDomainLink("https://fb.me/"))
    }

    @Test
    fun theWholeLookupStaysWithinOneBudget() {
        var clock = 0L
        var forwardAsked = false
        val slowShort =
            runBlocking {
                lookupOutboundLink(
                    "https://t.co/x",
                    clean = true,
                    resolveShort = { clock = 2_900; "https://whatwentviraltoday.com/" },
                    resolveForward = { _, _ -> forwardAsked = true; null },
                    now = { clock },
                )
            }
        assertFalse(forwardAsked)
        assertEquals("https://whatwentviraltoday.com/", slowShort.url)
        var given = 0L
        runBlocking {
            clock = 0
            lookupOutboundLink("https://t.co/x", true, resolveShort = { clock = 1_000; "https://whatwentviraltoday.com/" }, resolveForward = { _, b -> given = b; null }, now = { clock })
        }
        assertEquals(2_000L, given)
    }

    @Test
    fun adTagsAreRecognised() {
        assertFalse(isAdForward("https://b.com/?utm_source=www.a.com"))
        assertTrue(isAdForward("https://b.com/?utm_medium=Domain"))
        assertFalse(isAdForward("https://b.com/?utm_source=newsletter"))
    }

    @Test
    fun aTappedShortLinkToAForwardingAddressOpensTheCleanTarget() {
        val result =
            runBlocking {
                lookupOutboundLink(
                    "https://t.co/abc",
                    clean = true,
                    resolveShort = { "https://whatwentviraltoday.com/" },
                    resolveForward = { _, _ -> Forward(vanity, ForwardNotice("whatwentviraltoday.com", "tryvolume.app")) },
                )
            }
        assertEquals("https://tryvolume.app/what-went-viral-today", result.url)
        assertEquals("tryvolume.app", result.notice?.to)
    }

    @Test
    fun failuresOpenTheOriginalLink() {
        val tapped = "https://whatwentviraltoday.com/"
        assertEquals(OutboundLookup(tapped), runBlocking { lookupOutboundLink(tapped, true, resolveForward = { _, _ -> null }) })
        assertEquals(OutboundLookup(tapped), runBlocking { lookupOutboundLink(tapped, true, resolveForward = { _, _ -> error("network") }) })
        assertEquals(OutboundLookup("https://t.co/x"), runBlocking { lookupOutboundLink("https://t.co/x", true, resolveShort = { null }) })
        // An ordinary short link still opens cleaned, with no notice.
        val plain = runBlocking { lookupOutboundLink("https://t.co/x", true, resolveShort = { "https://example.com/a-story?utm_source=x" }) }
        assertEquals(OutboundLookup("https://example.com/a-story"), plain)
    }

    @Test
    fun bareDomainLinksWaitForTheCheckOnlyOnATapWithCleaningOn() {
        val bare = "https://whatwentviraltoday.com/"
        assertEquals(OutboundOpen.AfterLookup(bare), planOutboundOpen(bare, true, null, checkForwarding = true))
        assertEquals(OutboundOpen.Now(bare, bare), planOutboundOpen(bare, true, null, checkForwarding = false))
        assertEquals(OutboundOpen.Now(bare, bare), planOutboundOpen(bare, false, null, checkForwarding = true))
        val story = "https://example.com/a-story"
        assertEquals(OutboundOpen.Now(story, story), planOutboundOpen(story, true, null, checkForwarding = true))
        // A shortener whose anchor text names a bare domain is still looked up, not opened at once.
        assertEquals(OutboundOpen.AfterLookup("https://t.co/x"), planOutboundOpen("https://t.co/x", true, null, checkForwarding = true))
        // When X's anchor text already gives the target, the tapped t.co link is still what is counted.
        val fromAnchor = planOutboundOpen("https://t.co/x", true, "https://whatwentviraltoday.com", checkForwarding = true)
        if (fromAnchor is OutboundOpen.AfterLookup) assertEquals("https://t.co/x", fromAnchor.countedFrom)
    }

    @Test
    fun aNavigationWithoutATapIsMarkedSo() {
        val action = decideMainFrameUrlAction("https://whatwentviraltoday.com/", LiveWebSite.X, cleanLinks = true, hasGesture = false, isForMainFrame = true)
        assertEquals(MainFrameUrlAction.OpenOutside("https://whatwentviraltoday.com/", hasGesture = false), action)
    }
}
