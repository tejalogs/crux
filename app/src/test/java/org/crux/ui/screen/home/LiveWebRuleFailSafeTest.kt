package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveWebRuleFailSafeTest {
    private fun script(
        site: LiveWebSite,
        overlay: SiteRulesOverlay = SiteRulesOverlay.Empty,
    ): String = requireNotNull(buildSiteScript(site, SiteTweak.forSite(site).toSet(), bridgeToken = "t", overlay = overlay))

    @Test
    fun everySwitchScriptRunsOnItsOwn() {
        LiveWebSite.entries.forEach { site ->
            val js = script(site)
            val withJs = SiteTweak.forSite(site).count { it.rule.js.isNotBlank() }
            assertEquals("$site: one isolated block per switch script", withJs, Regex("""catch\(e\)\{ruleFail\(\d+\)\}""").findAll(js).count())
            assertTrue("$site: the over-match guard runs in scans", js.contains("guardRules(immersive)"))
        }
    }

    @Test
    fun ruleIdsAreOrdinalsNeverNames() {
        val js = script(LiveWebSite.X)
        val ids = SiteTweak.forSite(LiveWebSite.X).joinToString(",", "[", "]") { it.ordinal.toString() }
        assertTrue(js.contains("ruleIds=$ids"))
        SiteTweak.forSite(LiveWebSite.X).forEach { assertFalse("${it.name} leaks into the page", js.contains(it.name)) }
    }

    @Test
    fun broadSwitchesOnlyGetTheStructuralCheck() {
        val js = script(LiveWebSite.X)
        val lenient = SiteTweak.forSite(LiveWebSite.X).joinToString(",", "[", "]") { if (it in RULE_GUARD_LENIENT) "1" else "0" }
        assertTrue(js.contains("ruleLenient=$lenient"))
    }

    @Test
    fun pausedMessageRoundTripsOnlyForItsOwnSiteAndToken() {
        val msg = bridgeRulePausedPrefix("t") + ":" + SiteTweak.XTrends.ordinal
        assertEquals(SiteTweak.XTrends, parseRulePausedMessage(msg, "t", LiveWebSite.X))
        assertNull("another site's switch is ignored", parseRulePausedMessage(msg, "t", LiveWebSite.Reddit))
        assertNull("another token is ignored", parseRulePausedMessage(msg, "u", LiveWebSite.X))
        assertNull(parseRulePausedMessage(bridgeRulePausedPrefix("t") + ":999", "t", LiveWebSite.X))
        assertNull(parseRulePausedMessage(bridgeRulePausedPrefix("t") + ":x", "t", LiveWebSite.X))
        assertNull(parseRulePausedMessage(null, "t", LiveWebSite.X))
    }

    @Test
    fun overlayCanDisableASwitchAndAddLabels() {
        val overlay =
            SiteRulesOverlay(
                version = "test",
                patches =
                    mapOf(
                        SiteTweak.XWhoToFollow to TweakPatch(disable = true),
                        SiteTweak.XPromoted to TweakPatch(addPostLabels = listOf("Werbung"), addCss = listOf("div[data-testid=\"newAdSlot\"]")),
                    ),
            )
        val js = script(LiveWebSite.X, overlay)
        assertFalse("a disabled switch's labels are gone", js.contains("Who to follow"))
        assertTrue(js.contains("Werbung"))
        assertTrue(js.contains("newAdSlot"))
        assertFalse(js.contains("ruleIds=[" + SiteTweak.forSite(LiveWebSite.X).joinToString(",") { it.ordinal.toString() } + "]"))
    }

    @Test
    fun healthRecordsPausedSwitchesPerSite() {
        SiteRuleHealth.reset()
        SiteRuleHealth.reportPaused(SiteTweak.XTrends)
        SiteRuleHealth.reportPaused(SiteTweak.XTrends)
        SiteRuleHealth.reportPaused(SiteTweak.RedditAi)
        assertEquals(setOf(SiteTweak.XTrends), SiteRuleHealth.paused.value[LiveWebSite.X])
        assertEquals(setOf(SiteTweak.RedditAi), SiteRuleHealth.paused.value[LiveWebSite.Reddit])
        SiteRuleHealth.reset()
    }
}
