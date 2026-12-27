package org.crux.ui.screen.settings

import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.WebPrivacySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteResetsTest {
    private val changed =
        WebPrivacySettings.Default
            .copy(cleanOutgoingLinks = false, secureWindow = true, blockThirdPartyCookies = false)
            .updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XTrends, false).withProtection(ProtectionLevel.Strict) }
            .updateSite(LiveWebSite.Instagram) { it.withTweak(SiteTweak.InstagramFeedAdData, false) }

    @Test
    fun onlySitesThatDifferAreReset() {
        assertEquals(setOf(LiveWebSite.X, LiveWebSite.Instagram), changed.sitesToReset(LiveWebSite.entries, emptySet()).toSet())
        assertTrue(WebPrivacySettings.Default.sitesToReset(LiveWebSite.entries, emptySet()).isEmpty())
    }

    @Test
    fun aSiteCruxSteppedBackFromIsLeftAlone() {
        val sites = changed.sitesToReset(LiveWebSite.entries, steppedBack = setOf(LiveWebSite.Instagram))
        val after = changed.withSitesReset(sites)
        assertEquals(changed.site(LiveWebSite.Instagram), after.site(LiveWebSite.Instagram))
        assertEquals(SiteWebSettings.defaultsFor(LiveWebSite.X), after.site(LiveWebSite.X))
    }

    @Test
    fun aResetKeepsEverythingThatIsNotAboutASite() {
        val after = changed.withSitesReset(LiveWebSite.entries)
        assertFalse(after.cleanOutgoingLinks)
        assertTrue(after.secureWindow)
        assertFalse(after.blockThirdPartyCookies)
    }

    @Test
    fun undoBringsBackExactlyWhatWasThere() {
        val sites = changed.sitesToReset(LiveWebSite.entries, emptySet())
        val undo = changed.undoFor(sites)
        val after = changed.withSitesReset(sites)
        assertTrue(undo.isPossible(after))
        assertEquals(changed, undo.undo(after))
    }

    @Test
    fun undoEndsWithTheNextChangeOnThoseSites() {
        val undo = changed.undoFor(listOf(LiveWebSite.X))
        val after = changed.withSitesReset(listOf(LiveWebSite.X))
        assertFalse(undo.isPossible(after.updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XTrends, false) }))
        // A change on another site is none of its business.
        assertTrue(undo.isPossible(after.updateSite(LiveWebSite.Reddit) { it.withHiding(false) }))
        assertFalse(SiteResetUndo(emptyMap()).isPossible(after))
    }
}
