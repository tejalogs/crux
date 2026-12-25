package org.crux.ui.screen.home

import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteReportTest {
    private fun info(
        site: LiveWebSite = LiveWebSite.Instagram,
        spot: AdSpot? = AdSpot.Between,
        place: SitePlace? = SitePlace.Stories,
        paused: Set<SiteTweak> = emptySet(),
    ) = SiteReportInfo(
        site = site,
        appVersion = "2.4.0",
        appVersionCode = 240,
        androidSdk = 35,
        protection = ProtectionLevel.Standard,
        switchesOn = SiteTweak.forSite(site),
        siteFixesOn = true,
        siteFixesVersion = "2026-12-16.1",
        leaksThisSession = 0,
        spot = spot,
        place = place,
        counts = PageReport(adsRemoved = 12, adsHidden = 1, extrasHidden = 9, postsSeen = 77, requestsStopped = 0),
        paused = paused,
        listRules = 41,
    )

    @Test
    fun eachKindOfPageIsRecognisedWithoutKeepingItsAddress() {
        val pages =
            mapOf(
                LiveWebSite.Instagram to
                    listOf(
                        "https://www.instagram.com/" to SitePlace.Feed,
                        "https://www.instagram.com/?variant=following" to SitePlace.Feed,
                        "https://www.instagram.com/stories/made_up_name/123/" to SitePlace.Stories,
                        "https://www.instagram.com/reels/Cabc123/" to SitePlace.Video,
                        "https://www.instagram.com/reel/Cabc123/" to SitePlace.Video,
                        "https://www.instagram.com/made_up_name/reel/Cabc123/" to SitePlace.Video,
                        "https://www.instagram.com/p/Cabc123/" to SitePlace.Post,
                        "https://www.instagram.com/made_up_name/p/Cabc123/" to SitePlace.Post,
                        "https://www.instagram.com/explore/tags/tea/" to SitePlace.Explore,
                        "https://www.instagram.com/direct/t/1/" to SitePlace.Messages,
                        "https://www.instagram.com/made_up_name/" to SitePlace.Profile,
                        "https://www.instagram.com/accounts/login/" to SitePlace.Other,
                        "https://www.instagram.com/challenge/" to SitePlace.Other,
                    ),
                LiveWebSite.X to
                    listOf(
                        "https://x.com/home" to SitePlace.Feed,
                        "https://x.com/made_up/status/1" to SitePlace.Post,
                        "https://x.com/made_up/status/1/video/1" to SitePlace.Video,
                        "https://x.com/i/mediaviewer/made_up/1" to SitePlace.Video,
                        "https://x.com/made_up/status/1/mediaviewer" to SitePlace.Video,
                        "https://x.com/i/status/1" to SitePlace.Post,
                        "https://x.com/search?q=tea" to SitePlace.Explore,
                        "https://x.com/i/lists/1" to SitePlace.Community,
                        "https://x.com/messages/1-2" to SitePlace.Messages,
                        "https://x.com/i/chat/1" to SitePlace.Messages,
                        "https://x.com/notifications" to SitePlace.Other,
                        "https://x.com/made_up" to SitePlace.Profile,
                    ),
                LiveWebSite.LinkedIn to
                    listOf(
                        "https://www.linkedin.com/feed/" to SitePlace.Feed,
                        "https://www.linkedin.com/feed/update/urn:li:activity:1/" to SitePlace.Post,
                        "https://www.linkedin.com/posts/made-up_1" to SitePlace.Post,
                        "https://www.linkedin.com/in/made-up/" to SitePlace.Profile,
                        "https://www.linkedin.com/messaging/thread/1/" to SitePlace.Messages,
                        "https://www.linkedin.com/jobs/" to SitePlace.Other,
                    ),
                LiveWebSite.Reddit to
                    listOf(
                        "https://www.reddit.com/new/" to SitePlace.Feed,
                        "https://www.reddit.com/r/popular/" to SitePlace.Feed,
                        "https://www.reddit.com/r/tea/" to SitePlace.Community,
                        "https://www.reddit.com/r/tea/comments/1/made_up/" to SitePlace.Post,
                        "https://chat.reddit.com/room/1" to SitePlace.Messages,
                        "https://www.reddit.com/user/made_up/" to SitePlace.Profile,
                    ),
                LiveWebSite.Mastodon to
                    listOf(
                        "https://mastodon.social/" to SitePlace.Feed,
                        "https://mastodon.social/home" to SitePlace.Feed,
                        "https://mastodon.social/@made_up" to SitePlace.Profile,
                        "https://mastodon.social/@made_up/1234" to SitePlace.Post,
                        "https://mastodon.social/explore" to SitePlace.Explore,
                    ),
            )
        for ((site, cases) in pages) for ((url, place) in cases) assertEquals(url, place, sitePlace(site, url))
    }

    @Test
    fun anythingElseIsAnotherPageAndNeverAGuess() {
        for (url in listOf(null, "", "about:blank", "not a url at all", "https://accounts.google.com/", "https://evilinstagram.com/")) {
            assertEquals(SitePlace.Other, sitePlace(LiveWebSite.Instagram, url))
        }
    }

    @Test
    fun onlyInstagramIsAskedAboutStoriesAndReels() {
        assertTrue(AdSpot.Between in AdSpot.forSite(LiveWebSite.Instagram))
        for (site in LiveWebSite.entries - LiveWebSite.Instagram) assertFalse(AdSpot.Between in AdSpot.forSite(site))
        for (site in LiveWebSite.entries) {
            for (place in SitePlace.entries) assertTrue(likelyAdSpot(site, place) in AdSpot.forSite(site))
        }
    }

    @Test
    fun theAnswerPickedFirstFitsThePage() {
        assertEquals(AdSpot.Between, likelyAdSpot(LiveWebSite.Instagram, SitePlace.Stories))
        assertEquals(AdSpot.Post, likelyAdSpot(LiveWebSite.Instagram, SitePlace.Feed))
        assertEquals(AdSpot.Replies, likelyAdSpot(LiveWebSite.X, SitePlace.Post))
        assertEquals(AdSpot.Other, likelyAdSpot(LiveWebSite.X, SitePlace.Other))
    }

    @Test
    fun theReportSaysWhatTheSheetShowed() {
        val text = siteReportText(info())
        assertEquals("Instagram: I still see ads (Crux 2.4.0)", text.title)
        val lines = text.body.lines()
        assertEquals("What I saw: an ad between stories or Reels", lines.first())
        assertTrue("- Page: stories" in lines)
        assertTrue("- On this page so far: 12 ads removed, 1 ads hidden, 9 other things hidden, 0 requests stopped" in lines)
        assertTrue("- Get site fixes: on, 2026-12-16.1" in lines)
        assertTrue("- Rules from public lists: 41" in lines)
        assertFalse(text.body.contains("Paused"))
        assertTrue(siteReportText(info(paused = setOf(SiteTweak.InstagramReels))).body.contains("- Paused switches: InstagramReels"))
        assertEquals("X: something still shows (Crux 2.4.0)", siteReportText(info(LiveWebSite.X, AdSpot.Prompt)).title)
    }

    @Test
    fun theAddressGitHubOpensHoldsExactlyTheTextThatWasShown() {
        for (site in LiveWebSite.entries) {
            val info = info(site, AdSpot.Post, SitePlace.Profile, paused = SiteTweak.forSite(site).toSet())
            val text = siteReportText(info)
            val url = siteReportUrl(info)
            assertTrue(url.startsWith("$SITE_REPORT_ISSUE_URL?title="))
            assertFalse("a plus would arrive as a plus", url.contains('+'))
            assertEquals(text.title, URLDecoder.decode(url.substringAfter("?title=").substringBefore("&body="), "UTF-8"))
            assertEquals(text.body, URLDecoder.decode(url.substringAfter("&body="), "UTF-8"))
            assertTrue("${site.name}: ${url.length}", url.length < 4_000)
        }
    }

    @Test
    fun aReportFromSettingsStaysTheOldOne() {
        val text = siteReportText(info(spot = null, place = null).copy(counts = null, listRules = null))
        assertTrue(text.body.startsWith("**What I saw** (please don't paste names or private posts):"))
        assertFalse(text.body.contains("- Page:"))
        assertFalse(text.body.contains("On this page"))
    }
}
