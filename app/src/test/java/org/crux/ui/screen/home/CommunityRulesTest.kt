package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lines in the shapes EasyList, uBlock Origin and AdGuard really use for the five sites. */
class CommunityRulesTest {
    private fun parse(
        site: LiveWebSite,
        vararg lines: String,
    ): CommunityRules = parseCommunityRules(lines.asSequence(), site)

    @Test
    fun onlyRulesNamingTheSiteAreKept() {
        val rules =
            parse(
                LiveWebSite.X,
                "! a comment",
                "[Adblock Plus 2.0]",
                "x.com##div[data-testid=\"super-upsell-UpsellCardRenderProperties\"]",
                "twitter.com,x.com##.promoted-account",
                "##.ad-banner",
                "~x.com,~twitter.com##a[href^=\"https://x.com/share\"]",
                "reddit.com##shreddit-ad-post",
                "||ads.example.com^",
            )
        assertEquals(
            listOf("div[data-testid=\"super-upsell-UpsellCardRenderProperties\"]", ".promoted-account"),
            rules.css,
        )
    }

    @Test
    fun aParentDomainCoversTheSiteAndAnotherSiteDoesNot() {
        assertEquals(listOf("shreddit-ad-post"), parse(LiveWebSite.Reddit, "reddit.com##shreddit-ad-post").css)
        assertTrue(parse(LiveWebSite.LinkedIn, "reddit.com##shreddit-ad-post").isEmpty)
        assertEquals(listOf("#qr"), parse(LiveWebSite.Reddit, "www.reddit.com###qr").css)
    }

    @Test
    fun exceptionsRemoveTheRuleTheyName() {
        val rules = parse(LiveWebSite.Reddit, "reddit.com##.a", "reddit.com##.b", "reddit.com#@#.a")
        assertEquals(listOf(".b"), rules.css)
    }

    @Test
    fun scriptletsStyleRewritesAndUnsafeSelectorsAreDropped() {
        val rules =
            parse(
                LiveWebSite.Reddit,
                "reddit.com##+js(remove-class, m-blurred, .m-blurred)",
                "reddit.com##^script:has-text(ad)",
                "reddit.com##body:style(overflow: auto !important;)",
                "reddit.com##.x:remove-class(y)",
                "reddit.com##.x:remove-attr(y)",
                "reddit.com##div:xpath(//a)",
                "reddit.com##a{display:block}",
                "reddit.com##body",
                "reddit.com##div, main",
                "reddit.com##*",
                "reddit.com##div[data-x=\"url(\"]",
                "reddit.com##.ok",
            )
        assertEquals(listOf(".ok"), rules.css)
        assertTrue(rules.procedural.isEmpty())
    }

    @Test
    fun plainHasStaysAStylesheetSelector() {
        val rules = parse(LiveWebSite.X, "x.com##div[data-testid=\"BottomBar\"] > div:has(> div + div > button)")
        assertEquals(1, rules.css.size)
        assertTrue(rules.procedural.isEmpty())
    }

    @Test
    fun hasTextAndUpwardBecomeProceduralSteps() {
        val rule =
            parse(
                LiveWebSite.X,
                "x.com##div[style^=\"transform\"] h2 > span:has-text(/^(?:Promoted Post|Promowany Post)\$/):upward(3)",
            ).procedural.single()
        assertEquals("div[style^=\"transform\"] h2 > span", rule.base)
        assertEquals(
            listOf(ProceduralOp.HasText("^(?:Promoted Post|Promowany Post)\$", ""), ProceduralOp.Up(3)),
            rule.ops,
        )
    }

    @Test
    fun textRulesNestedInHasAreRead() {
        val rule =
            parse(
                LiveWebSite.LinkedIn,
                "linkedin.com#?#div.feed-shared-update-v2:has(span.update-components-actor__description:has-text(/Promoted/i))",
            ).procedural.single()
        assertEquals("div.feed-shared-update-v2", rule.base)
        val has = rule.ops.single() as ProceduralOp.Has
        assertEquals("span.update-components-actor__description", has.inner.base)
        assertEquals(ProceduralOp.HasText("Promoted", "i"), has.inner.ops.single())
    }

    @Test
    fun aPlainTextArgumentIsMatchedLiterally() {
        val rule = parse(LiveWebSite.Instagram, "instagram.com##.xZ2Xk:contains(Get the app (now))").procedural.single()
        assertEquals(ProceduralOp.HasText("Get the app \\(now\\)", ""), rule.ops.single())
    }

    @Test
    fun upwardMayClimbToASelector() {
        val rule =
            parse(LiveWebSite.Reddit, "reddit.com##a[href\$=\"/cookie-notice\"]:upward(section > div[style^=\"opacity\"])")
                .procedural
                .single()
        assertEquals(ProceduralOp.UpTo("section > div[style^=\"opacity\"]"), rule.ops.single())
    }

    @Test
    fun anythingElseAfterAnOperatorDropsTheWholeRule() {
        assertNull(parseProcedural("div:has-text(a) > span", 0))
        assertNull(parseProcedural("div:has-text(a", 0))
        assertNull(parseProcedural("div:upward(99)", 0))
        assertNull(parseProcedural(":has-text(a)", 0))
        assertTrue(parse(LiveWebSite.X, "x.com##div:not(:has-text(a))").isEmpty)
    }

    @Test
    fun theScriptCarriesTheCodeOnlyWhenThereIsAProceduralRule() {
        val community = parse(LiveWebSite.X, "x.com##span.ad-label:has-text(Ad):upward(2)", "x.com##.ad-card")
        val withRules = requireNotNull(buildSiteScript(LiveWebSite.X, emptySet(), bridgeToken = "t", community = community))
        assertTrue(withRules.contains("scanProc"))
        assertTrue(withRules.contains(".ad-card"))
        assertTrue(withRules.contains("\"b\":\"span.ad-label\""))
        assertFalse(withRules.contains("__PROCEDURAL"))
        val cssOnly = requireNotNull(buildSiteScript(LiveWebSite.X, emptySet(), community = CommunityRules(css = listOf(".ad-card"))))
        assertFalse(cssOnly.contains("var procRules"))
        assertNull(buildSiteScript(LiveWebSite.X, emptySet(), community = CommunityRules.Empty))
    }

    @Test
    fun onlyLinesForTheFiveSitesAreKept() {
        assertTrue(isForOurSites("x.com##.promoted-account"))
        assertTrue(isForOurSites("a.com,www.reddit.com##.x"))
        assertTrue(isForOurSites("reddit.com#@#.a"))
        assertFalse(isForOurSites("##.ad-banner"))
        assertFalse(isForOurSites("~x.com##.a"))
        assertFalse(isForOurSites("||x.com/ads^"))
        assertFalse(isForOurSites("example.com##.a"))
    }

    @Test
    fun aDownloadThatIsNotAFilterListIsRefused() {
        val list = (1..600).map { "! line $it" } + "x.com##.a"
        assertEquals(listOf("x.com##.a"), CommunityListsUpdater.keptLines(list.asSequence()))
        val page = sequenceOf("<html>", "x.com##.a", "</html>")
        assertTrue(runCatching { CommunityListsUpdater.keptLines(page) }.isFailure)
    }

    @Test
    fun listsAreLookedAtEveryTwoHoursAndOnlyWhenTurnedOn() {
        val every = CommunityListsUpdater.CHECK_INTERVAL_MS
        assertEquals(2L * 60 * 60 * 1000, every)
        assertFalse(CommunityListsUpdater.shouldCheck(enabled = false, lastCheckedAtMs = 0, nowMs = every, force = true))
        assertTrue(CommunityListsUpdater.shouldCheck(enabled = true, lastCheckedAtMs = 0, nowMs = 5, force = false))
        assertFalse(CommunityListsUpdater.shouldCheck(enabled = true, lastCheckedAtMs = 5, nowMs = every, force = false))
        assertTrue(CommunityListsUpdater.shouldCheck(enabled = true, lastCheckedAtMs = 5, nowMs = every + 5, force = false))
    }

    @Test
    fun eachListWaitsItsOwnTimeAndLargeOnesWaitForWifi() {
        val hour = 60L * 60 * 1000
        val now = 1_000 * hour
        val quick = CommunityList.UboQuickFixes
        val easylist = CommunityList.EasyList
        assertFalse(quick.wifiOnly)
        assertTrue(easylist.wifiOnly)
        assertFalse(isListDue(quick, now - 11 * hour, now, metered = true, force = false))
        assertTrue(isListDue(quick, now - 12 * hour, now, metered = true, force = false))
        assertFalse(isListDue(easylist, now - 200 * hour, now, metered = true, force = false))
        assertFalse("never fetched, still waits for Wi-Fi", isListDue(easylist, 0, now, metered = true, force = false))
        assertFalse(isListDue(easylist, now - 71 * hour, now, metered = false, force = false))
        assertTrue(isListDue(easylist, now - 72 * hour, now, metered = false, force = false))
        assertTrue("turning the switch on fetches everything", isListDue(easylist, now, now, metered = true, force = true))
        assertTrue("a clock set back fetches again", isListDue(quick, now + hour, now, metered = false, force = false))
    }

    @Test
    fun everyListComesFromItsPublisherOverHttps() {
        val hosts = setOf("ublockorigin.github.io", "raw.githubusercontent.com")
        CommunityList.entries.forEach { list ->
            val url = java.net.URI(list.url)
            assertEquals(list.id, "https", url.scheme)
            assertTrue(list.id, url.host in hosts)
            if (url.host == "raw.githubusercontent.com") assertTrue(list.id, url.path.startsWith("/brave/adblock-lists/"))
            // Only uBlock Origin's own lists may use the scriptlets it keeps for trusted lists.
            assertEquals(list.id, url.host == "ublockorigin.github.io" && "/filters/" in url.path, list.trusted)
        }
        assertEquals(CommunityList.entries.size, CommunityList.entries.map { it.id }.toSet().size)
    }

    @Test
    fun onlyTheListsBraveAndUblockOriginTurnOnByDefault() {
        assertEquals(
            listOf("ubo-quick-fixes", "ubo-filters", "brave-firstparty", "easylist"),
            CommunityList.entries.map { it.id },
        )
    }

    @Test
    fun aSiteWithEverySwitchOffTakesNoListRules() {
        val rules = CommunityRules(css = listOf(".ad-card"))
        val off = WebPrivacySettings.Default.updateSite(LiveWebSite.X) { it.copy(tweaks = emptySet()) }
        assertTrue(off.configFor(LiveWebSite.X, SiteRulesOverlay.Empty, rules).communityRules.isEmpty)
        assertEquals(rules, WebPrivacySettings.Default.configFor(LiveWebSite.X, SiteRulesOverlay.Empty, rules).communityRules)
    }

    @Test
    fun aRuleForADescendantIsNeverWidenedToTheContainer() {
        assertTrue(parse(LiveWebSite.Reddit, "reddit.com##.sidebar-grid :has-text(Advertise)").isEmpty)
        assertTrue(parse(LiveWebSite.Reddit, "reddit.com##div.card > :has-text(Ad)").isEmpty)
        assertEquals(1, parse(LiveWebSite.Reddit, "reddit.com##.sidebar-grid span:has-text(Advertise)").procedural.size)
    }

    @Test
    fun xFeedRulesGoThroughTheEnginesHideAndOtherSitesKeepCss() {
        val x = parse(LiveWebSite.X, "x.com##div[data-testid=\"cellInnerDiv\"] a.promo", "x.com##article:has(.promo)", "x.com##.upsell")
        assertEquals(listOf(".upsell"), x.css)
        assertEquals(2, x.procedural.size)
        assertTrue(x.procedural.all { it.ops.isEmpty() })
        assertEquals(1, parse(LiveWebSite.LinkedIn, "linkedin.com##article[data-is-sponsored]").css.size)
    }

    @Test
    fun aLargeListLeftForWifiIsCheckedAgainSoon() {
        val now = 10L * 24 * 60 * 60 * 1000
        assertTrue(listsWaitingForWifi(metered = true, nowMs = now) { 0L })
        assertFalse(listsWaitingForWifi(metered = false, nowMs = now) { 0L })
        // Fetched recently: nothing is waiting.
        assertFalse(listsWaitingForWifi(metered = true, nowMs = now) { now - 60_000L })
    }
}
