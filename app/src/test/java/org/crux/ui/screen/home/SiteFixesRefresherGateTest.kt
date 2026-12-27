package org.crux.ui.screen.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteFixesRefresherGateTest {
    @Test
    fun freshInstallDoesNotLookForFixesBeforeOnboardingIsDone() {
        assertFalse(SiteFixesRefresher.mayStart(onboardingCompleted = false, liveWebTabsMigrated = false))
    }

    @Test
    fun finishedOrReplayedOnboardingMayLookForFixes() {
        assertTrue(SiteFixesRefresher.mayStart(onboardingCompleted = true, liveWebTabsMigrated = false))
        assertTrue(SiteFixesRefresher.mayStart(onboardingCompleted = true, liveWebTabsMigrated = true))
        // Replay welcome clears only onboardingCompleted; this person finished the tour before.
        assertTrue(SiteFixesRefresher.mayStart(onboardingCompleted = false, liveWebTabsMigrated = true))
    }
}
