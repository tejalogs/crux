package org.crux.ui.route

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test

private const val POST = "https://www.reddit.com/r/pottery/comments/1abc2de/first_bowls/"

/** Each opening of a site link is a visit of its own, though the link is the same. */
class SiteVisitTest {
    private val link = Route.LiveWeb("Reddit", POST)

    @Test
    fun theSameLinkOpenedFromAScreenAboveItIsAnotherVisit() {
        listOf(link, Route.InstagramWeb(POST), Route.LinkedInWeb(POST)).forEach { asked ->
            val first = asked.asNewVisit(current = Route.Home)
            val second = asked.asNewVisit(current = Route.Browser("https://example.org/"))
            // Navigation keeps what belongs to a screen under its route's text.
            assertNotEquals(first.toString(), second.toString())
            assertEquals(asked, (second as Route.SiteScreen).withVisit(null))
        }
    }

    @Test
    fun aSecondTapOnTheSameLinkOpensNothingNew() {
        val first = link.asNewVisit(current = Route.Home)
        assertSame(first, link.asNewVisit(current = first))
        assertNotEquals(first, link.copy(initialUrl = "${POST}?sort=new").asNewVisit(current = first))
    }

    @Test
    fun otherRoutesStayAsTheyAre() {
        val browser = Route.Browser("https://example.org/")
        assertSame(browser, browser.asNewVisit(current = Route.Home))
    }

    @Test
    fun aRouteSavedByAnOlderVersionCanStillBeRead() {
        assertEquals(link, Json.decodeFromString<Route.LiveWeb>("""{"site":"Reddit","initialUrl":"$POST"}"""))
        assertEquals(Route.InstagramWeb(forSignIn = true), Json.decodeFromString<Route.InstagramWeb>("""{"forSignIn":true}"""))
        assertEquals(Route.LinkedInWeb(), Json.decodeFromString<Route.LinkedInWeb>("{}"))
        val visit = link.asNewVisit(current = null) as Route.LiveWeb
        assertNotNull(visit.visit)
        assertEquals("a restored entry is the same visit", visit, Json.decodeFromString<Route.LiveWeb>(Json.encodeToString(visit)))
    }
}
