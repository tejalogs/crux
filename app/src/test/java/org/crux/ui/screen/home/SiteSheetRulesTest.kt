package org.crux.ui.screen.home

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HOUR = 60L * 60L * 1000L
private const val NOW = 1_800_000_000_000L

class SiteSheetRulesTest {
    /** Rules of 17 December, checked today, read as a check that changed nothing unless both days are said. */
    @Test
    fun theDayOfTheLastGoodCheckIsKeptBesideTheDayOfTheRules() {
        val zone = ZoneId.of("Asia/Kolkata")
        val checkedAt = LocalDateTime.of(2026, 12, 31, 0, 30).atZone(zone).toInstant().toEpochMilli()

        val rules = sheetRules(true, "2026-12-17.1", checkedAt, lastError = null, zone = zone)

        assertEquals(SheetRules.Updated("2026-12-17.1", LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 31)), rules)
    }

    @Test
    fun aCheckThatFailedOrNeverRanIsNotClaimed() {
        val without = SheetRules.Updated("2026-12-17.1", LocalDate.of(2026, 12, 17))

        assertEquals(without, sheetRules(true, "2026-12-17.1", lastCheckedAtMs = 1_800_000_000_000L, lastError = "no connection"))
        assertEquals(without, sheetRules(true, "2026-12-17.1", lastCheckedAtMs = 0L))
    }

    @Test
    fun theVersionTellsTheDate() {
        assertEquals(SheetRules.Updated("2026-12-16.1", LocalDate.of(2026, 12, 16)), sheetRules(true, "2026-12-16.1"))
        assertEquals(SheetRules.Updated("2026-12-16", LocalDate.of(2026, 12, 16)), sheetRules(true, "2026-12-16"))
    }

    @Test
    fun aVersionWithoutADateIsNotGivenOne() {
        for (version in listOf("7", "test-3", "2026-13-45.1", "2026-12-161", "v2026-12-16")) {
            assertEquals(version, SheetRules.Updated(version, null), sheetRules(true, version))
        }
    }

    @Test
    fun offAndNothingYetAreSaidAsTheyAre() {
        assertEquals(SheetRules.BuiltIn, sheetRules(fixesOn = true, version = ""))
        assertEquals(SheetRules.FixesOff, sheetRules(fixesOn = false, version = "2026-12-16.1"))
    }

    private val before = RulesInForce("2026-12-16.1", CommunityRules(css = listOf(".made-up-ad")))
    private val own = RefreshResult.Updated("2026-12-16.1")
    private val lists = RefreshResult.Updated("4")

    @Test
    fun aCheckSaysNewestOnlyWhenNothingNewCameForThisSite() {
        assertEquals(RulesCheck.Newest, rulesCheckResult(before, before, listOf(own, lists)))
        assertEquals(RulesCheck.Newest, rulesCheckResult(before, before, listOf(RefreshResult.NotModified, lists)))
        val newVersion = before.copy(version = "2026-12-20.1")
        assertEquals(RulesCheck.NewOnes, rulesCheckResult(before, newVersion, listOf(RefreshResult.Updated("2026-12-20.1"), lists)))
        val newLines = before.copy(lists = CommunityRules(css = listOf(".made-up-ad", ".another")))
        assertEquals(RulesCheck.NewOnes, rulesCheckResult(before, newLines, listOf(RefreshResult.NotModified, lists)))
    }

    @Test
    fun aCheckThatOnlyHalfWorkedNeverClaimsTheNewestRules() {
        val failed = RefreshResult.Failed("Network error")
        assertEquals(RulesCheck.Failed, rulesCheckResult(before, before, listOf(failed, failed)))
        assertEquals(RulesCheck.Failed, rulesCheckResult(before, before, listOf(own, failed)))
        val newVersion = before.copy(version = "2026-12-20.1")
        assertEquals("what did come is said", RulesCheck.NewOnes, rulesCheckResult(before, newVersion, listOf(own, failed)))
        assertEquals("fixes were turned off meanwhile", RulesCheck.Idle, rulesCheckResult(before, before, listOf(RefreshResult.Skipped, RefreshResult.Skipped)))
    }

    @Test
    fun aSwitchRestsWhenThePageEngineOrAPublishedFixSaysSo() {
        val off = TweakPatch(disable = true)
        val fix = SiteRulesOverlay("2026-12-16.1", mapOf(SiteTweak.XTrends to off, SiteTweak.InstagramReels to off, SiteTweak.XSpaces to TweakPatch()))
        assertEquals(setOf(SiteTweak.XPromoted, SiteTweak.XTrends), pausedSwitches(LiveWebSite.X, setOf(SiteTweak.XPromoted), fix))
        assertEquals(emptySet<SiteTweak>(), pausedSwitches(LiveWebSite.Reddit, emptySet(), fix))
    }

    @Test
    fun onlyRulesThatHideMakeAListHideThings() {
        assertTrue(CommunityRules(css = listOf(".made-up-ad")).hideThings)
        assertTrue(CommunityRules(procedural = listOf(ProceduralRule("div", emptyList()))).hideThings)
        assertFalse(CommunityRules.Empty.hideThings)
    }

    @Test
    fun aCheckIsOfferedFirstWhenNewerRulesMayBeOutThere() {
        fun old(
            fixesOn: Boolean = true,
            checked: Long = NOW - HOUR,
            error: String? = null,
        ) = rulesMayBeOld(fixesOn, checked, error, NOW)
        assertFalse(old())
        assertFalse(old(checked = NOW - 24 * HOUR))
        assertTrue(old(checked = NOW - 25 * HOUR))
        assertTrue("never looked", old(checked = 0L))
        assertTrue("the last look failed", old(error = "Network error"))
        assertTrue("the clock was set back", old(checked = NOW + HOUR))
        assertTrue("fixes are off", old(fixesOn = false))
    }
}
