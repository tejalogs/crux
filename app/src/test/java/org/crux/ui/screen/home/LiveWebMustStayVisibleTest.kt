package org.crux.ui.screen.home

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.IdentityHashMap

/**
 * Every control Crux has hidden by mistake before must stay on screen. Each page skeleton under
 * src/test/resources/skeletons marks what must stay with `data-keep` and what must go with `data-ad`;
 * the test hides with the real stylesheet selectors (every switch that is on by default, calm
 * counts, and the 20 Dec list snapshot) and checks neither list is wrong.
 *
 * What it cannot see: rules that need a script (text labels, climbing to a parent) and Ksoup's
 * missing pseudo-classes. Selectors Ksoup cannot read are counted, with a ceiling, so that gap
 * cannot grow without notice. The script side of each incident has its own node tests.
 * Selectors do not depend on the protection level (Standard and Strict differ only in blocked
 * requests and list scriptlets), so one pass covers both.
 */
class LiveWebMustStayVisibleTest {
    private data class Spec(
        val name: String,
        val site: LiveWebSite,
        /** True when the page is the one the engine flags as Explore, so its flag is set on html. */
        val exploreFlag: Boolean = false,
    )

    private val specs =
        listOf(
            Spec("x-home", LiveWebSite.X),
            Spec("x-explore", LiveWebSite.X, exploreFlag = true),
            Spec("x-loggedout", LiveWebSite.X),
            Spec("reddit-home", LiveWebSite.Reddit),
            Spec("reddit-search", LiveWebSite.Reddit),
            Spec("instagram-search", LiveWebSite.Instagram),
            Spec("linkedin-jobs", LiveWebSite.LinkedIn),
            Spec("linkedin-feed", LiveWebSite.LinkedIn),
            Spec("mastodon-explore", LiveWebSite.Mastodon),
        )

    /** A parsed skeleton and, for each element a hide selector reaches, the first selector that did. */
    private class Page(
        val doc: Document,
        private val hiddenBy: IdentityHashMap<Element, String>,
        val unreadable: List<String>,
    ) {
        /** The selector that hides [el] or one of its ancestors, or null when it stays. */
        fun whyHidden(el: Element): String? {
            var node: Element? = el
            while (node != null) {
                hiddenBy[node]?.let { return it }
                node = node.parent()
            }
            return null
        }

        fun marked(
            attr: String,
            label: String,
        ): Element = requireNotNull(doc.selectFirst("[$attr=\"$label\"]")) { "no [$attr=$label] in the skeleton" }

        fun all(attr: String): List<Element> = doc.select("[$attr]").toList()
    }

    private fun selectorsFor(site: LiveWebSite): List<String> =
        siteHideSelectors(
            site = site,
            // Opt-in switches hide posts on purpose, so only what is on out of the box is checked.
            enabled = SiteTweak.forSite(site).filter { it.defaultOn }.toSet(),
            hideEngagementCounts = true,
            community = ListSnapshot.communityRules(site),
        )

    private fun load(spec: Spec): Page {
        val doc = Ksoup.parse(readTestResource("skeletons/${spec.name}.html"))
        if (spec.exploreFlag) requireNotNull(doc.selectFirst("html")).attr(EngineMarks.explore, "1")
        val hiddenBy = IdentityHashMap<Element, String>()
        val unreadable = mutableListOf<String>()
        selectorsFor(spec.site).forEach { selector ->
            try {
                doc.select(selector).forEach { if (!hiddenBy.containsKey(it)) hiddenBy[it] = selector }
            } catch (e: Exception) {
                // Ksoup throws more than one kind of exception for a selector it cannot read.
                unreadable += selector
            }
        }
        return Page(doc, hiddenBy, unreadable)
    }

    private fun page(name: String): Page = load(specs.first { it.name == name })

    private fun assertStays(
        page: Page,
        vararg labels: String,
    ) = labels.forEach { label ->
        val why = page.whyHidden(page.marked("data-keep", label))
        assertNull("$label must stay visible but is hidden by: $why", why)
    }

    private fun assertGoes(
        page: Page,
        vararg labels: String,
    ) = labels.forEach { label ->
        assertNotNull("$label should be hidden but no selector reaches it", page.whyHidden(page.marked("data-ad", label)))
    }

    @Test
    fun noMarkedControlOnAnySkeletonIsHidden() {
        val wrong =
            specs.flatMap { spec ->
                val page = load(spec)
                page.all("data-keep").mapNotNull { el ->
                    page.whyHidden(el)?.let { "${spec.name}: ${el.attr("data-keep")} <- $it" }
                }
            }
        assertTrue("controls hidden by a selector:\n${wrong.joinToString("\n")}", wrong.isEmpty())
    }

    @Test
    fun everyMarkedAdOnEverySkeletonIsHidden() {
        val missed =
            specs.flatMap { spec ->
                val page = load(spec)
                page.all("data-ad").filter { page.whyHidden(it) == null }.map { "${spec.name}: ${it.attr("data-ad")}" }
            }
        assertTrue("ads no selector reaches:\n${missed.joinToString("\n")}", missed.isEmpty())
    }

    @Test
    fun everySkeletonHoldsBothKindsOfMarks() {
        specs.forEach { spec ->
            val page = load(spec)
            assertTrue("${spec.name} has no data-keep", page.all("data-keep").isNotEmpty())
            assertTrue("${spec.name} has no data-ad", page.all("data-ad").isNotEmpty() || spec.name == "x-explore")
        }
    }

    @Test
    fun selectorsKsoupCannotReadStayUnderTheCeiling() {
        val unreadable = specs.flatMap { load(it).unreadable }.distinct()
        assertTrue(
            "${unreadable.size} selectors Ksoup cannot read (ceiling $MAX_UNREADABLE_SELECTORS), so no skeleton checks them:\n" +
                unreadable.joinToString("\n"),
            unreadable.size <= MAX_UNREADABLE_SELECTORS,
        )
    }

    // 729efa65b: X's Log in and Sign up buttons were hidden with the app-prompt bar and sheet.
    @Test
    fun xLogInAndSignUpStayVisible_729efa65b() {
        val page = page("x-loggedout")
        assertStays(
            page,
            "bottom-bar",
            "bottom-bar-tagline",
            "login-button",
            "signup-button",
            "login-sheet",
            "login-form",
            "login-layer",
            "sheet-store-link",
        )
        assertGoes(page, "app-banner-layer", "app-sheet")
    }

    // f8337b123: organic and video posts on X were hidden because X also wraps players in placementTracking.
    @Test
    fun xOrganicAndVideoPostsStayVisible_f8337b123() {
        val page = page("x-home")
        assertStays(page, "organic-text-cell", "organic-video-cell", "video-player-wrapper", "opened-post-cell", "likes-tab")
        assertGoes(page, "promoted-post-cell")
    }

    // f8337b123: the Meta AI rule also hid Instagram's "Ask Meta AI or Search" field.
    @Test
    fun instagramSearchFieldStaysVisible_f8337b123() {
        val page = page("instagram-search")
        assertStays(
            page,
            "search-panel",
            "search-wrapper",
            "search-input",
            "search-form",
            "meta-ai-message-composer",
            "feed-post",
            "side-nav",
        )
        assertGoes(page, "sponsored-post", "meta-ai-link", "meta-ai-button")
    }

    // fcce8933b: with X's trends hidden everywhere, the Explore page went blank.
    @Test
    fun xTrendsStayOnExploreAndGoEverywhereElse_fcce8933b() {
        val explore = page("x-explore")
        assertStays(explore, "trending-timeline", "trend-cell", "trend-row", "trend-row-2", "explore-search", "explore-tabs")
        assertGoes(page("x-home"), "trends-box-off-explore")
    }

    // 4535c2d59: Reddit's header, menu and search were hidden along with the "Open App" button.
    @Test
    fun redditHeaderMenuAndSearchStayVisible_4535c2d59() {
        val home = page("reddit-home")
        assertStays(home, "site-header", "menu-button", "home-link", "search-input")
        val search = page("reddit-search")
        assertStays(search, "site-header", "menu-button", "search-form", "search-field")
        assertGoes(home, "ad-post", "recommended-post", "app-bar", "app-banner")
    }

    // 123d3cc50: Reddit's Join button was treated as an app prompt.
    @Test
    fun redditJoinButtonStaysVisible_123d3cc50() {
        assertStays(page("reddit-home"), "community-header", "join-button", "join-text-button")
    }

    // 9aff8de65: one "Promoted" line blanked LinkedIn job lists and Reddit search results.
    @Test
    fun aPromotedWordNeverBlanksJobListsOrSearchResults_9aff8de65() {
        val jobs = page("linkedin-jobs")
        assertStays(jobs, "jobs-list-pane", "jobs-list", "job-card-1", "job-card-2", "job-card-3", "job-details", "job-search-input", "feed-post")
        assertGoes(jobs, "sponsored-job", "sponsored-feed-ad", "banner-ad")
        assertStays(page("reddit-search"), "results-list", "result-1", "result-2", "search-tabs")
        assertGoes(page("reddit-search"), "comments-ad", "search-ad")
    }

    @Test
    fun mastodonKeepsPostsAndSearchAndLosesTrending() {
        val page = page("mastodon-explore")
        assertStays(page, "explore-header", "search", "status", "boost-button", "likes-tab", "home-link", "explore-link")
        assertGoes(page, "explore-links", "tags-tab", "links-tab", "trends-box", "boost-count")
    }

    @Test
    fun theSelectorListForASiteIsNotEmptyAndHasNoDuplicates() {
        LiveWebSite.entries.forEach { site ->
            val selectors = selectorsFor(site)
            assertTrue("$site has no hide selectors", selectors.isNotEmpty())
            assertEquals(site.name, selectors.distinct().size, selectors.size)
        }
    }

    private companion object {
        /** The most selectors Ksoup may fail to read across all skeleton sites; lower it when the count drops. */
        const val MAX_UNREADABLE_SELECTORS = 12
    }
}
