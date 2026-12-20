package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the app keeps from the 20 Dec 2026 list mirror (src/test/resources/rules/list-lines-snapshot.txt).
 * When the mirror is refreshed and a count or a key rule changes, this is where it shows.
 */
class CommunityRulesSnapshotTest {
    private fun rules(site: LiveWebSite): CommunityRules = ListSnapshot.communityRules(site)

    private fun accepted(site: LiveWebSite): Int = rules(site).let { it.css.size + it.procedural.size }

    @Test
    fun theSnapshotIsTheMirrorAndNotEmpty() {
        assertTrue(ListSnapshot.lines.any { it.startsWith("! Crux list mirror") })
        assertTrue("snapshot looks cut short", ListSnapshot.lines.size >= MIN_SNAPSHOT_LINES)
    }

    @Test
    fun everySiteWithListLinesKeepsAtLeastItsFloor() {
        // Floors sit below today's counts on purpose: a parser change that drops a site's rules fails
        // here, but the mirror may still lose a line or two. Mastodon has no lines in the lists.
        val floors =
            mapOf(
                LiveWebSite.X to 3,
                LiveWebSite.Reddit to 3,
                LiveWebSite.LinkedIn to 3,
                LiveWebSite.Instagram to 1,
            )
        floors.forEach { (site, floor) ->
            assertTrue("$site keeps ${accepted(site)} rules, expected at least $floor", accepted(site) >= floor)
        }
        assertEquals(0, accepted(LiveWebSite.Mastodon))
    }

    @Test
    fun instagramKeepsTheUblockSponsoredTextRule() {
        val sponsored =
            rules(LiveWebSite.Instagram).procedural.filter { rule ->
                rule.toString().let { it.contains("article") && it.contains("Sponsored") }
            }
        assertTrue("the uBlock Origin Instagram Sponsored :has-text rule was dropped", sponsored.isNotEmpty())
    }

    @Test
    fun redditKeepsEasyListsPromotedRules() {
        val css = rules(LiveWebSite.Reddit).css
        assertTrue(".promotedlink" in css)
        assertTrue("shreddit-ad-post" in css)
    }

    @Test
    fun linkedInKeepsTheSponsoredContentComponentKeyRule() {
        assertTrue("[componentkey*=\"urn:li:sponsoredContentV2\"]" in rules(LiveWebSite.LinkedIn).css)
    }

    @Test
    fun xKeepsItsPromotedClassRules() {
        val css = rules(LiveWebSite.X).css
        assertTrue(".promoted-account" in css)
        assertTrue("a[href*=\"src=promoted_trend_click\"]" in css)
    }

    @Test
    fun noRuleOnAnySiteIsAnImpressionPixelOrAnIdentifiedAriaPromo() {
        // The two vetoes in CommunityRules: they hid organic content before.
        LiveWebSite.entries.forEach { site ->
            val all = rules(site).css + rules(site).procedural.map { it.toString() }
            assertFalse("$site", all.any { it.contains("impression-pixel") })
            assertFalse("$site", all.any { it.contains("aria-label*=\"Promo\"]") })
        }
    }

    @Test
    fun everyScriptletTheListsAskForResolvesInTheShippedCatalog() {
        // scriptletCallOf returns null for a name the bundle lacks, and the line is dropped without a sound.
        val catalog = ListScriptletsTest.shippedCatalog()
        val unresolved =
            ListSnapshot.lines.mapNotNull { raw ->
                val match = SCRIPTLET_LINE.matchEntire(raw.trim()) ?: return@mapNotNull null
                val (domains, _, body) = match.destructured
                if (LiveWebSite.entries.none { namesSite(domains, it) }) return@mapNotNull null
                parseScriptletArgs(body).firstOrNull()?.takeIf { catalog.resolve(it) == null }
            }
        assertTrue("scriptlets the pinned uBlock Origin bundle cannot resolve: $unresolved", unresolved.isEmpty())
    }

    @Test
    fun xKeepsItsAdDataScriptletsFromTheSnapshot() {
        val calls =
            parseListScriptlets(
                sources = listOf(ListLines(ListSnapshot.lines, trusted = true)),
                site = LiveWebSite.X,
                catalog = ListScriptletsTest.shippedCatalog(),
            )
        assertTrue("no X scriptlet survived", calls.isNotEmpty())
    }

    private companion object {
        const val MIN_SNAPSHOT_LINES = 100
        val SCRIPTLET_LINE = Regex("^([^#\\s]*)#(@?)#\\+js\\((.*)\\)$")
    }
}
