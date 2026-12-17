package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Crux leans on uBlock Origin's, Brave's and EasyList's rules: more of their real lines are read,
 * the ones that fight Crux's own choices are refused, and the mirror brings them in quickly.
 * The lines are copied from the lists as published on 17 Dec 2026.
 */
class ListRelianceTest {
    private fun parse(
        site: LiveWebSite,
        vararg lines: String,
    ): CommunityRules = parseCommunityRules(lines.asSequence(), site)

    @Test
    fun uBlockOriginsInstagramSponsoredRuleIsReadDespiteTheSemicolonInItsStyle() {
        val line =
            "instagram.com##main > div div[style*=\"flex-direction: column;\"] > article > div:has(span:has-text(/Ad\$|Sponsored|Gesponsert/))"
        val rules = parse(LiveWebSite.Instagram, line)
        assertEquals(1, rules.procedural.size)
        assertEquals("main > div div[style*=\"flex-direction: column;\"] > article > div", rules.procedural.single().base)
    }

    @Test
    fun easyListsInstagramPaidPartnershipRuleIsRead() {
        val rules =
            parse(
                LiveWebSite.Instagram,
                "instagram.com#?#div[style=\"max-height: inherit; max-width: inherit;\"]:has(span:has-text(Paid partnership with ))",
            )
        assertEquals(1, rules.procedural.size)
    }

    @Test
    fun anEscapedQuoteInsideAValueIsRead() {
        val rules = parse(LiveWebSite.Reddit, "reddit.com##[data-faceplate-tracking-context*=\"\\\"promoted\\\":true\"]")
        assertEquals(listOf("[data-faceplate-tracking-context*=\"\\\"promoted\\\":true\"]"), rules.css)
    }

    @Test
    fun outsideQuotesOrWithOtherEscapesTheOldLimitsStay() {
        val rules =
            parse(
                LiveWebSite.Reddit,
                "reddit.com##a;b",
                "reddit.com##a[title=\"x}\"]",
                "reddit.com##a[title=\"\\7d\"]",
                "reddit.com##a[title=\"x\\\"]",
                "reddit.com##a[title=\"<b>\"]",
                "reddit.com##a[title=\"x\"] \\61",
                "reddit.com##a[title=\"unclosed]",
                "reddit.com##a[title=\"ok;\"]",
            )
        assertEquals(listOf("a[title=\"ok;\"]"), rules.css)
        assertFalse(hasNoForbiddenChars("a[title='x\\\"']"))
        assertTrue(hasNoForbiddenChars("a[title='x\\'s']"))
    }

    @Test
    fun aRemoveRuleHidesAndItsExceptionStillApplies() {
        assertEquals(listOf(".promotedlink"), parse(LiveWebSite.Reddit, "reddit.com##.promotedlink:remove()").css)
        assertTrue(
            parse(LiveWebSite.Reddit, "reddit.com##.promotedlink:remove()", "reddit.com#@#.promotedlink:remove()").isEmpty,
        )
        assertTrue(parse(LiveWebSite.Reddit, "reddit.com##.promotedlink:remove()", "reddit.com#@#.promotedlink").isEmpty)
    }

    @Test
    fun xRulesKeyedOnImpressionPixelsAreNeverTaken() {
        val rules =
            parse(
                LiveWebSite.X,
                "x.com##div[data-testid=\"placementTracking\"]:has(div[data-testid\$=\"-impression-pixel\"])",
                "x.com##[data-testid=\"primaryColumn\"] [data-testid=\"cellInnerDiv\"] > div:has([data-testid\$=\"-impression-pixel\"]):remove()",
            )
        assertTrue(rules.isEmpty)
    }

    @Test
    fun xRulesForPeopleTrendsAndEventsStayStylesheetRules() {
        val rules =
            parse(
                LiveWebSite.X,
                "x.com##div[data-testid=\"UserCell\"]:has(path[d\$=\"10H8.996V8h7v7z\"])",
                "x.com##div[data-testid=\"trend\"]:has(path[d\$=\"10H8.996V8h7v7z\"])",
                "x.com##div[data-testid=\"eventHero\"]:has(path[d\$=\"10H8.996V8h7v7z\"])",
                "x.com##.promoted-account",
            )
        assertEquals(4, rules.css.size)
        assertTrue(rules.procedural.isEmpty())
    }

    @Test
    fun theListsNeverDecideRedditsAdultContentGate() {
        val rules =
            parse(
                LiveWebSite.Reddit,
                "reddit.com##.XPromoBlockingModal",
                "reddit.com##xpromo-new-nsfw-blocking-modal",
                "reddit.com##shreddit-ad-post",
            )
        assertEquals(listOf("shreddit-ad-post"), rules.css)
    }

    @Test
    fun linkedInRulesThatHideTooMuchAreRefused() {
        val rules =
            parse(
                LiveWebSite.LinkedIn,
                "linkedin.com##.feed-shared-update-v2:has(a[aria-label*=\"Promo\"])",
                "linkedin.com#?#.msg-overlay-list-bubble__conversations-list:has-text(/Anzeige|Sponsored|Promoted/)",
                "linkedin.com##.feed-shared-update-v2:has(a[aria-label*=\"Promoted\"])",
                "linkedin.com#?#.msg-conversation-listitem__link:has-text(Sponsored)",
            )
        assertEquals(listOf(".feed-shared-update-v2:has(a[aria-label*=\"Promoted\"])"), rules.css)
        assertEquals(1, rules.procedural.size)
    }

    @Test
    fun anEscapedQuoteKeepsBracketsBalanced() {
        assertTrue(isBalanced("[a=\"\\\"]\"]"))
        assertFalse(isBalanced("[a=\"\\\"]"))
    }

    @Test
    fun theMirrorNeedsABuildStampAndEnoughRules() {
        val rules = (1..ListMirror.MIN_LINES).map { "x.com##.r$it" }
        val good = listOf("! Crux list mirror", "! Generated-At: 1797449902") + rules + "##.generic" + "||ads.example^"
        val kept = CommunityListsUpdater.mirrorLines(good.asSequence())
        assertEquals(2 + ListMirror.MIN_LINES, kept.size)
        assertEquals(1_797_449_902_000L, ListMirror.generatedAtMs(kept))
        assertThrows(IllegalArgumentException::class.java) { CommunityListsUpdater.mirrorLines(rules.asSequence()) }
        assertThrows(IllegalArgumentException::class.java) {
            CommunityListsUpdater.mirrorLines((listOf("! Generated-At: 1797449902") + rules.drop(1)).asSequence())
        }
    }

    @Test
    fun theMirrorIsUsedOnlyWhileCurrent() {
        val built = 1_797_449_902_000L
        val hour = 60L * 60 * 1000
        assertTrue(ListMirror.isFresh(built, built + 47 * hour))
        assertFalse(ListMirror.isFresh(built, built + 49 * hour))
        assertTrue(ListMirror.isFresh(built, built - hour / 2))
        assertFalse(ListMirror.isFresh(built, built - 2 * hour))
        assertFalse(ListMirror.isFresh(0L, built))
        assertEquals(0L, ListMirror.generatedAtMs(listOf("! Generated-At: soon")))
    }

    @Test
    fun whileTheMirrorIsCurrentTheFullListsAreAWeeklyBackstop() {
        val day = 24L * 60 * 60 * 1000
        val now = 100 * day
        val list = CommunityList.UboFilters
        assertTrue(isListDue(list, now - 2 * day, now, metered = false, force = false))
        assertFalse(isListDue(list, now - 2 * day, now, metered = false, force = false, mirrorFresh = true))
        assertTrue(isListDue(list, now - 8 * day, now, metered = false, force = false, mirrorFresh = true))
        assertFalse(isListDue(list, now - 8 * day, now, metered = true, force = false, mirrorFresh = true))
        assertTrue(isListDue(list, now - 2 * day, now, metered = true, force = true, mirrorFresh = true))
    }

    @Test
    fun theMirrorRunsOnlyTheScriptletsCruxsOwnFileMay() {
        val catalog = ListScriptletsTest.shippedCatalog()
        val line =
            "twitter.com,x.com,~platform.twitter.com##+js(json-prune-xhr-response, " +
                "data.home.home_timeline_urt.instructions.[].entries.[-].content.itemContent.promotedMetadata, , propsToMatch, url:/Home)"
        val sources = listOf(ListLines(listOf(line, "x.com##+js(set-attr, a, b, c)"), trusted = false, ownFile = true))
        val x = rulesBySite(sources, catalog)[LiveWebSite.X]
        assertNotNull(x)
        assertEquals(listOf("json-prune-xhr-response"), x!!.scriptlets.map { it.name })
    }

    @Test
    fun problemReportsLookForFixesAtMostEveryHalfHour() {
        val minute = 60L * 1000
        assertTrue(SiteFixesRefresher.shouldCheckForProblem(lastProblemAtMs = 0L, nowMs = 5 * minute))
        assertFalse(SiteFixesRefresher.shouldCheckForProblem(lastProblemAtMs = 80 * minute, nowMs = 100 * minute))
        assertTrue(SiteFixesRefresher.shouldCheckForProblem(lastProblemAtMs = 60 * minute, nowMs = 100 * minute))
    }

    @Test
    fun instagramKnowsItsSponsoredLabelInOtherLanguages() {
        val labels = SiteTweak.InstagramAds.rule.postLabels
        assertTrue(labels.containsAll(listOf("Sponsored", "Gesponsert", "Publicidad", "प्रायोजित", "స్పాన్సర్ చేసింది")))
        assertFalse("Ad" in labels)
        assertTrue(labels.none { label -> label.any { it in '\u200B'..'\u200D' || it == '\uFEFF' || it == '\u00A0' } })
    }
}
