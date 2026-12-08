package org.crux.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A new install makes no update check of its own until the person turns it on. */
class AppUpdateDefaultTest {
    @Test
    fun aNewInstallStartsWithUpdateChecksOff() {
        assertFalse(defaultAutoCheckEnabled(hasCheckedBefore = false))
        assertFalse(shouldRunAutoUpdateCheck(autoCheckEnabled = defaultAutoCheckEnabled(false), lastCheckAtMs = 0L, nowMs = 1_000L))
    }

    @Test
    fun anInstallThatAlreadyCheckedKeepsChecking() {
        assertTrue(defaultAutoCheckEnabled(hasCheckedBefore = true))
    }
}
