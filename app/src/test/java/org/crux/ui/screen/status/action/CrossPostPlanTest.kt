package org.crux.ui.screen.status.action

import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.shareClipboard
import org.crux.ui.screen.home.shareUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class CrossPostPlanTest {
    private val link = "https://coast.example/harbour"
    private val short = "“The boats never came back.”\n\nFrom Coast Letters\n$link"
    private val long = "“The boats never came back.”\n\nFull article: $link"

    @Test
    fun theLinkIsNotThereTwice() {
        val sites = listOf(LiveWebSite.X, LiveWebSite.LinkedIn, LiveWebSite.Mastodon)
        listOf(short, long).forEach { text ->
            val plan = CrossPostPlan.of(sites.toSet(), text, link)
            sites.forEach { site ->
                val filledIn = URLDecoder.decode(site.shareUrl(plan.text, plan.link)!!, "UTF-8")
                assertEquals("$site gets one link", 2, filledIn.split(link).size)
            }
        }
    }

    @Test
    fun theLinkIsTakenOffOnlyWhenItStandsAlone() {
        val sites = setOf(LiveWebSite.X)
        assertEquals("“The boats never came back.”\n\nFrom Coast Letters" to link, CrossPostPlan.of(sites, short, link).let { it.text to it.link })
        assertEquals(long to "", CrossPostPlan.of(sites, long, link).let { it.text to it.link })
    }

    @Test
    fun instagramGetsTheWholeText() {
        val plan = CrossPostPlan.of(setOf(LiveWebSite.Instagram, LiveWebSite.X), short, link)
        assertEquals(short to "", plan.text to plan.link)
    }

    @Test
    fun redditAloneGetsALinkPost() {
        val plan = CrossPostPlan.of(setOf(LiveWebSite.Reddit), long, link)
        assertEquals(long to link, plan.text to plan.link)
    }

    @Test
    fun redditGetsTheTitleAndTheWholePostForTheFirstComment() {
        val text = "Key lines from Coast Letters:\n\n- The boats never came back.\n\n$link"
        val plan = CrossPostPlan.of(setOf(LiveWebSite.Reddit), text, link, title = "The quiet\nharbour")
        assertTrue(LiveWebSite.Reddit.shareUrl(plan.text, plan.link)!!.contains("title=The%20quiet%20harbour&"))
        assertEquals(text, LiveWebSite.Reddit.shareClipboard(plan.text, plan.link)!!.text)
        val titled = "The quiet harbour\n\n$text"
        assertEquals("not twice", titled, CrossPostPlan.of(setOf(LiveWebSite.Reddit), titled, link, title = "The quiet harbour").text)
        assertEquals("other sites have no title", text.removeSuffix(link).trim(), CrossPostPlan.of(setOf(LiveWebSite.X), text, link, title = "T").text)
    }

    @Test
    fun aSiteThatCannotTakeTheLengthIsNamed() {
        val sites = LiveWebSite.entries.toSet()
        fun named(text: String) = sitesTooShortFor(text, sites).map { it.site }
        assertEquals(emptyList<LiveWebSite>(), named("a".repeat(280)))
        assertEquals(listOf(LiveWebSite.X), named("a".repeat(281)))
        assertEquals(listOf(SiteTooShort(LiveWebSite.X, 501, 280), SiteTooShort(LiveWebSite.Mastodon, 501, 500)), sitesTooShortFor("a".repeat(501), sites))
        assertEquals("a long link counts little", listOf(LiveWebSite.X), named("a".repeat(400) + " https://coast.example/" + "b".repeat(300)))
        assertEquals("nobody chose X", emptyList<SiteTooShort>(), sitesTooShortFor("a".repeat(281), setOf(LiveWebSite.LinkedIn)))
    }

    @Test
    fun aLinkThePersonTookOutStaysOut() {
        LiveWebSite.entries.forEach { site ->
            assertEquals("", CrossPostPlan.of(setOf(site), "Just my words", link).link)
        }
    }

    @Test
    fun sitesComeInTheirUsualOrder() {
        val plan = CrossPostPlan.of(linkedSetOf(LiveWebSite.Reddit, LiveWebSite.X), short, link)
        assertEquals(listOf(LiveWebSite.X, LiveWebSite.Reddit), plan.sites)
    }
}
