package org.crux.ui.screen.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdvancedSectionsTest {
    private val now = 1_800_000_000_000L

    @Test
    fun cacheSizeLabel_belowOneGigabyteUsesMegabytes() {
        assertEquals("512 MB", cacheSizeLabel(512))
    }

    @Test
    fun cacheSizeLabel_atOrAboveOneGigabyteUsesGigabytes() {
        assertEquals("1 GB", cacheSizeLabel(1024))
        assertEquals("2 GB", cacheSizeLabel(2048))
    }

    @Test
    fun hoursSincePrune_neverRanIsNull() {
        assertNull(hoursSincePrune(0L, now))
        assertNull(hoursSincePrune(-1L, now))
    }

    @Test
    fun hoursSincePrune_underAnHourIsZero() {
        assertEquals(0L, hoursSincePrune(now - 30 * 60_000L, now))
    }

    @Test
    fun hoursSincePrune_countsWholeHours() {
        assertEquals(5L, hoursSincePrune(now - 5 * 3_600_000L, now))
    }

    @Test
    fun simulatedUpdateInfo_isTheNinesPreviewWithoutApk() {
        val info = simulatedUpdateInfo()
        assertEquals("v9.9.9", info.tagName)
        assertNull(info.apkUrl)
    }
}
