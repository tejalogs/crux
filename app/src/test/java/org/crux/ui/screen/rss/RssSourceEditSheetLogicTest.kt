package org.crux.ui.screen.rss

import org.crux.rss.RssSyncError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RssSourceEditSheetLogicTest {
    @Test
    fun intentUrlIsNotAutoDiscoveredUntilConfirmed() {
        val url = "https://attacker.example/x"
        assertTrue(shouldSkipAutoDiscovery(url, url, autoDiscoverInitial = false, confirmedUrl = null))
        assertFalse(shouldSkipAutoDiscovery(url, url, autoDiscoverInitial = false, confirmedUrl = url))
    }

    @Test
    fun editedOrTrustedOrAbsentInitialUrlDiscoversNormally() {
        val url = "https://example.com"
        assertFalse(shouldSkipAutoDiscovery("$url/feed", url, false, null))
        assertFalse(shouldSkipAutoDiscovery(url, url, true, null))
        assertFalse(shouldSkipAutoDiscovery("example.com", null, false, null))
        assertFalse(shouldSkipAutoDiscovery("example.com", "", false, null))
    }

    @Test
    fun okIsBlockedUntilDiscoveryFinishesOrFindsNoFeed() {
        assertFalse(canSaveNewSource(FeedDiscoveryState.Idle, true, 0))
        assertFalse(canSaveNewSource(FeedDiscoveryState.Checking, true, 0))
        assertFalse(canSaveNewSource(FeedDiscoveryState.NoFeed, true, 0))
    }

    @Test
    fun networkFailureAllowsAddAnywayOnlyForValidUrl() {
        assertTrue(canSaveNewSource(FeedDiscoveryState.Failed(RssSyncError.Unreachable), true, 0))
        assertFalse(canSaveNewSource(FeedDiscoveryState.Failed(RssSyncError.Unreachable), false, 0))
    }

    @Test
    fun foundWithNoFeedsListFollowsUrlValidity() {
        assertEquals(true, canSaveNewSource(FeedDiscoveryState.Found(emptyList()), true, 0))
    }
}

class RssSourceEditSheetCheckingLabelTest {
    @Test
    fun checkingShownWhileValidUrlHasNoResultYet() {
        assertTrue(isCheckingNewSource(FeedDiscoveryState.Idle, urlLooksValid = true))
        assertTrue(isCheckingNewSource(FeedDiscoveryState.Checking, urlLooksValid = true))
    }

    @Test
    fun checkingNotShownForInvalidUrlOrFinishedStates() {
        assertFalse(isCheckingNewSource(FeedDiscoveryState.Idle, urlLooksValid = false))
        assertFalse(isCheckingNewSource(FeedDiscoveryState.NoFeed, urlLooksValid = true))
        assertFalse(isCheckingNewSource(FeedDiscoveryState.Failed(RssSyncError.Unreachable), urlLooksValid = true))
    }

    @Test
    fun resetToIdleBlocksOkForUncheckedUrl() {
        // The effect resets to Idle on every urlText change; Idle must never allow saving.
        assertFalse(canSaveNewSource(FeedDiscoveryState.Idle, true, 1))
    }
}
