package org.crux.ui.screen.home

import android.content.Intent
import org.crux.ui.route.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenLinkPlanTest {
    private fun view(url: String?) = planOpenLink(Intent.ACTION_VIEW, url, null)

    private fun send(text: String?) = planOpenLink(Intent.ACTION_SEND, null, text)

    @Test
    fun allFiveSitesAndTheirSubdomainsOpenInCrux() {
        listOf(
            "https://x.com/a/status/1",
            "https://www.x.com/a/status/1",
            "https://mobile.twitter.com/a",
            "https://twitter.com/a",
            "https://www.reddit.com/r/android",
            "https://reddit.com/r/android",
            "https://www.instagram.com/p/abc/",
            "https://instagram.com/natgeo",
            "https://www.linkedin.com/posts/x_1",
            "https://linkedin.com/in/someone",
            "https://mastodon.social/@user",
        ).forEach { url -> assertEquals(url, OpenLinkPlan.OpenInCrux(url), view(url)) }
    }

    @Test
    fun trackingParametersAreRemovedBeforeOpening() {
        val plan = view("https://x.com/a/status/1?utm_source=share&s=20")
        val link = (plan as OpenLinkPlan.OpenInCrux).link
        assertEquals(false, link.contains("utm_source"))
    }

    @Test
    fun otherHostsGoToTheBrowser() {
        assertEquals(
            OpenLinkPlan.OpenInBrowser("https://example.com/page"),
            view("https://example.com/page"),
        )
    }

    @Test
    fun badSchemesAreRejected() {
        listOf(
            "javascript:alert(1)",
            "intent://x.com#Intent;scheme=https;end",
            "file:///sdcard/a.html",
            "content://media/1",
            "crux://abc",
            "ftp://x.com/a",
            "",
        ).forEach { url -> assertEquals(url, OpenLinkPlan.Rejected, view(url)) }
        assertEquals(OpenLinkPlan.Rejected, view(null))
    }

    @Test
    fun overlongLinksAreRejected() {
        val long = "https://example.com/" + "a".repeat(MAX_INCOMING_LINK_LENGTH)
        assertEquals(OpenLinkPlan.Rejected, view(long))
    }

    @Test
    fun sharedTextWithSeveralLinksPicksTheFirstWebLink() {
        val text = "Look at this ftp://nope.example and https://example.com/one then https://x.com/two"
        assertEquals("https://example.com/one", extractIncomingLink(Intent.ACTION_SEND, null, text))
        assertEquals(OpenLinkPlan.OpenInBrowser("https://example.com/one"), send(text))
    }

    @Test
    fun trailingPunctuationIsNotPartOfTheSharedLink() {
        assertEquals(
            "https://x.com/a/status/1",
            extractIncomingLink(Intent.ACTION_SEND, null, "(see https://x.com/a/status/1)."),
        )
    }

    @Test
    fun sharedTextWithoutALinkIsRejected() {
        assertEquals(OpenLinkPlan.Rejected, send("no links here"))
        assertEquals(OpenLinkPlan.Rejected, send(null))
        assertNull(extractIncomingLink(Intent.ACTION_SEND, null, "javascript:alert(1)"))
    }

    @Test
    fun unknownActionsAreIgnored() {
        assertNull(extractIncomingLink(Intent.ACTION_MAIN, "https://x.com/a", "https://x.com/a"))
    }

    @Test
    fun siteLinkRouteIsTheMatchingTab() {
        val route = liveWebLinkRoute("https://www.instagram.com/p/abc/")
        assertEquals(Route.InstagramWeb(initialUrl = "https://www.instagram.com/p/abc/"), route)
    }
}
