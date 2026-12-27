package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Crux's rules for Instagram may never do, and how they take a post away. */
class LiveWebInstagramRulesTest {
    private val everySwitch = SiteTweak.forSite(LiveWebSite.Instagram).toSet()
    private val usual = LiveWebConfig.defaultsFor(LiveWebSite.Instagram).tweaks

    private fun script(tweaks: Set<SiteTweak>): String =
        requireNotNull(buildSiteScript(LiveWebSite.Instagram, tweaks, hideEngagementCounts = true, bridgeToken = "t"))

    @Test
    fun theScriptLooksAndHidesAndNeverActs() {
        val acts =
            Regex(
                """\.click\(|dispatchEvent|\.focus\(|\.blur\(|\.submit\(|scrollIntoView|scrollBy\(|scrollTop\s*[-+]?=[^=]|""" +
                    """\bfetch\(|XMLHttpRequest|sendBeacon|WebSocket|EventSource|new Image\b|history\.|""" +
                    """location\s*=[^=]|location\.(?:href|hash|search|pathname)\s*=[^=]|location\.(?:assign|replace|reload)\(""",
            )
        listOf(everySwitch, usual, setOf(SiteTweak.InstagramReels), setOf(SiteTweak.InstagramSuggested)).forEach { on ->
            assertNull("found ${acts.find(script(on))?.value}", acts.find(script(on)))
        }
        // The one thing it may move is a Reel's page that slipped sideways, and never up or down.
        val moves = Regex("""scrollTo\([^;]*;""").findAll(script(everySwitch)).map { it.value }.toList()
        assertEquals(listOf("scrollTo(0,window.scrollY||0);"), moves)
    }

    @Test
    fun aRuleForWholePostsFoldsThemInTheirPlace() {
        val js = script(usual)
        SiteTweak.InstagramAds.rule.css.forEach { rule ->
            assertTrue(rule, picksInstagramPosts(rule))
            val written = rule.replace("\"", "\\\"")
            assertTrue("$rule folds", js.contains("$written{height:1px!important"))
            assertFalse("$rule leaves the page", js.contains("$written{display:none"))
        }
    }

    @Test
    fun onlyThePostItselfCountsAsAPost() {
        listOf(
            "article",
            "main article:not(:has(h1, h2 > a))",
            "div[data-x=\"a b\"] > article:has(a[href*=\"/ads/\"])",
            "article[role=\"presentation\"]",
        ).forEach { assertTrue(it, picksInstagramPosts(it)) }
        listOf(
            "article a[href*=\"/ads/\"]",
            "article > div",
            "aside:has(article)",
            "div:has(> article)",
            "article-list",
            "a[title=\"article\"]",
        ).forEach { assertFalse(it, picksInstagramPosts(it)) }
    }

    @Test
    fun aFollowButtonIsNeverTheOneThatSaysThePersonAlreadyDoes() {
        val follow = Regex(labelPattern(IG_FOLLOW_LABELS), RegexOption.IGNORE_CASE)
        listOf("Follow", "Follow back", "Folgen", "Suivre", "フォローする").forEach { assertTrue(it, follow.containsMatchIn(it)) }
        listOf("Following", "Requested", "Follows you", "Followed by ann", "Gefolgt", "Abonné(e)", "Siguiendo", "Seguindo", "Seguiti", "フォロー中")
            .forEach { assertFalse(it, follow.containsMatchIn(it)) }
    }

    @Test
    fun aSuggestionIsNotAnAdvert() {
        val advert = Regex(labelPattern(SiteTweak.InstagramAds.rule.postLabels), RegexOption.IGNORE_CASE)
        IG_SUGGESTED_LABELS.forEach { assertFalse(it, advert.containsMatchIn(it)) }
    }
}
