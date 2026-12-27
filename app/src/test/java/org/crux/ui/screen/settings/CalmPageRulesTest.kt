package org.crux.ui.screen.settings

import kotlinx.serialization.json.Json
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.TweakGroup
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.group
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the Calm page's rules stand for, and what its switches, chips and two big buttons change. */
class CalmPageRulesTest {
    private val fresh = WebPrivacySettings.Default

    private fun page(
        web: WebPrivacySettings = fresh,
        calm: CalmSettings = CalmSettings(),
        grayscale: Boolean = false,
        paperTint: Boolean = false,
    ) = CalmPageState.of(web, calm, grayscale, paperTint)

    private fun WebPrivacySettings.isOn(tweak: SiteTweak) = site(tweak.site).isOn(tweak)

    @Test
    fun aFreshInstallHasEveryRuleOnButTheTwoThatAreATasteOfOnesOwn() {
        val off = CalmSiteRule.entries.filter { it.stateIn(fresh) == RuleState.Off }
        assertEquals(listOf(CalmSiteRule.HideVideos, CalmSiteRule.Stories), off)
        assertEquals(CalmSiteRule.entries - off.toSet(), CalmSiteRule.entries.filter { it.stateIn(fresh) == RuleState.On })
    }

    @Test
    fun noSwitchBelongsToTwoRules() {
        val all = CalmSiteRule.entries.flatMap { it.tweaks }
        assertEquals(all.distinct(), all)
        assertEquals("one rule stands for \"Videos wait for a tap\"", 1, CalmSiteRule.entries.count { it.isTapToPlay })
        assertTrue(CalmSiteRule.entries.all { it.isTapToPlay == it.tweaks.isEmpty() })
    }

    /** A new switch about video or suggestions belongs on this page too, unless someone says here why not. */
    @Test
    fun everySwitchAboutVideoAndSuggestionsIsOnThePage() {
        val elsewhere = setOf(SiteTweak.XSpaces) // Live talk, not a feed: it stays with the site's own switches.
        val expected = SiteTweak.entries.filter { it.group == TweakGroup.ShortVideo || it.group == TweakGroup.Suggestions } - elsewhere
        assertEquals(emptyList<SiteTweak>(), expected - CalmSiteRule.entries.flatMap { it.tweaks }.toSet())
    }

    @Test
    fun noRuleHidesAds() {
        assertTrue(CalmSiteRule.entries.flatMap { it.tweaks }.none { it.group == TweakGroup.Ads })
    }

    @Test
    fun aRuleNamesItsSitesInTheOrderTheAppUses() {
        assertEquals(listOf(LiveWebSite.Instagram), CalmSiteRule.Reels.sites)
        assertEquals(listOf(LiveWebSite.X, LiveWebSite.Instagram), CalmSiteRule.Following.sites)
        assertEquals(
            listOf(LiveWebSite.X, LiveWebSite.Instagram, LiveWebSite.LinkedIn, LiveWebSite.Reddit, LiveWebSite.Mastodon),
            CalmSiteRule.TapToPlay.sites,
        )
    }

    @Test
    fun aTapOnARuleTurnsItOffEverywhereAndOnAgain() {
        CalmSiteRule.entries.forEach { rule ->
            val before = rule.stateIn(fresh)
            val turned = fresh.withCalmRule(rule, on = before == RuleState.Off)
            assertEquals("$rule", if (before == RuleState.Off) RuleState.On else RuleState.Off, rule.stateIn(turned))
            assertEquals("$rule comes back as it was", fresh, turned.withCalmRule(rule, on = before == RuleState.On))
        }
    }

    @Test
    fun aChipChangesOnlyItsOwnSite() {
        val changed = fresh.withCalmRule(CalmSiteRule.Suggested, on = false, sites = listOf(LiveWebSite.X))
        assertFalse(changed.isOn(SiteTweak.XWhoToFollow))
        assertFalse(changed.isOn(SiteTweak.XDiscoverMore))
        assertTrue("another rule of the same site", changed.isOn(SiteTweak.XTrends))
        (LiveWebSite.entries - LiveWebSite.X).forEach { assertEquals(fresh.site(it), changed.site(it)) }
        assertEquals(RuleState.Partly, CalmSiteRule.Suggested.stateIn(changed))
        assertEquals(RuleState.Off, CalmSiteRule.Suggested.stateOn(LiveWebSite.X, changed))
        assertEquals(RuleState.On, CalmSiteRule.Suggested.stateOn(LiveWebSite.Reddit, changed))
        assertEquals(3, CalmSiteRule.Suggested.sitesOnIn(changed))
    }

    @Test
    fun oneOfTwoSwitchesOnASiteIsPartly() {
        val changed = fresh.updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XDiscoverMore, false) }
        assertEquals(RuleState.Partly, CalmSiteRule.Suggested.stateOn(LiveWebSite.X, changed))
        assertEquals("something is still hidden there", 4, CalmSiteRule.Suggested.sitesOnIn(changed))
    }

    @Test
    fun videosWaitForATapIsTheSitesOwnSetting() {
        val changed = fresh.withCalmRule(CalmSiteRule.TapToPlay, on = false, sites = listOf(LiveWebSite.Reddit))
        assertFalse(changed.site(LiveWebSite.Reddit).blockAutoplay)
        assertEquals(fresh.site(LiveWebSite.Reddit).tweaks, changed.site(LiveWebSite.Reddit).tweaks)
        assertEquals(4, CalmSiteRule.TapToPlay.sitesOnIn(changed))
    }

    @Test
    fun aRuleNeverTouchesTheWholeSiteSwitchOrTheProtection() {
        val own = fresh.updateSite(LiveWebSite.Instagram) { it.withHiding(false).withProtection(ProtectionLevel.Strict) }
        val changed = page(own).allOff().applyTo(own.withCalmRule(CalmSiteRule.Reels, on = false))
        assertFalse(changed.site(LiveWebSite.Instagram).hiding)
        assertEquals(ProtectionLevel.Strict, changed.site(LiveWebSite.Instagram).protection)
    }

    @Test
    fun everyChoiceIsReadAndWrittenByItsOwnRule() {
        CalmChoiceRule.entries.forEach { rule ->
            rule.choices.forEach { choice ->
                val written = rule.write(CalmSettings(), choice)
                assertEquals("$rule $choice", choice, rule.read(written))
                (CalmChoiceRule.entries - rule).forEach { assertEquals("$rule leaves $it alone", it.read(CalmSettings()), it.read(written)) }
            }
            assertEquals("$rule can be turned off", 0, rule.choices.first())
        }
    }

    @Test
    fun aFreshInstallHasTheRecommendedSettings() {
        assertTrue(page().isRecommended)
        assertFalse(page().isAllOff)
    }

    @Test
    fun recommendedPutsBackWhatWasLoosened() {
        val loose =
            page(
                web =
                    CalmSiteRule.entries
                        .fold(fresh) { web, rule -> web.withCalmRule(rule, on = false) }
                        .copy(hideEngagementCounts = true),
                calm = CalmSettings().off(),
            )
        val recommended = loose.recommended()
        assertTrue(recommended.isRecommended)
        assertEquals(fresh.sites, recommended.applyTo(fresh).sites)
        assertEquals(CalmSettings(), recommended.calm)
        assertTrue("the look is the person's own", recommended.hideCounts)
    }

    @Test
    fun recommendedLeavesThePersonsOwnLimitsAlone() {
        val strict =
            page(
                web =
                    fresh
                        .withCalmRule(CalmSiteRule.HideVideos, on = true)
                        .withCalmRule(CalmSiteRule.Stories, on = true)
                        .withCalmRule(CalmSiteRule.Reels, on = false),
                calm = CalmSettings(pauseSeconds = 0, dailyMinutes = 30, nightPause = true, nightStartMinute = 22 * 60),
                grayscale = true,
                paperTint = true,
            )
        assertFalse(strict.isRecommended)
        val after = strict.recommended()
        assertEquals(strict.calm.copy(pauseSeconds = 6), after.calm)
        assertEquals(strict.tweaks + SiteTweak.InstagramReels, after.tweaks)
        assertTrue(after.grayscale && after.paperTint)
    }

    @Test
    fun allOffTurnsOffEveryRuleOfThePageAndNoAdSwitch() {
        val off = page(grayscale = true, paperTint = true, calm = CalmSettings(dailyMinutes = 60, nightPause = true)).allOff()
        assertTrue(off.isAllOff)
        val web = off.applyTo(fresh.copy(hideEngagementCounts = true))
        assertTrue(CalmSiteRule.entries.all { it.stateIn(web) == RuleState.Off })
        assertTrue(CalmChoiceRule.entries.all { it.read(off.calm) == 0 })
        assertFalse(off.calm.nightPause || off.grayscale || off.paperTint || web.hideEngagementCounts)
        val others = SiteTweak.entries.filter { tweak -> CalmSiteRule.entries.none { tweak in it.tweaks } }
        others.forEach { assertEquals("$it", fresh.isOn(it), web.isOn(it)) }
    }

    @Test
    fun undoRestoresThePageAndNothingElse() {
        val own = fresh.withCalmRule(CalmSiteRule.Trends, on = false, sites = listOf(LiveWebSite.X))
        val before = page(own, CalmSettings(pauseSeconds = 10, dailyMinutes = 120))
        // Meanwhile something that is not on this page changed on the site's own card.
        val meanwhile = before.allOff().applyTo(own).updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XPromoted, false) }
        val restored = before.applyTo(meanwhile)
        assertEquals(before, page(restored, before.calm))
        assertFalse("kept", restored.isOn(SiteTweak.XPromoted))
    }

    @Test
    fun whatThePersonHasBeenToldIsNoPartOfThePage() {
        assertEquals(page(calm = CalmSettings(introSeen = 0)), page(calm = CalmSettings(introSeen = 7)))
        assertEquals(7, page().allOff().applyTo(CalmSettings(introSeen = 7)).introSeen)
    }

    @Test
    fun undoSurvivesATurnOfThePhone() {
        val change = CalmPageChange(page(), page().allOff(), CalmPageButton.AllOff)
        assertEquals(change, Json.decodeFromString<CalmPageChange>(Json.encodeToString(change)))
        assertNotEquals(change.before, change.after)
    }

    @Test
    fun undoIsOfferedOnlyWhileNothingElseWasChanged() {
        val change = CalmPageChange(page(), page().allOff(), CalmPageButton.AllOff)
        assertTrue(change.canBeUndoneFrom(page().allOff()))
        assertFalse(change.canBeUndoneFrom(page().allOff().copy(grayscale = true)))
    }
}
