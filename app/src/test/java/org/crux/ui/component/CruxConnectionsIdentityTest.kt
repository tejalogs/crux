package org.crux.ui.component

import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.StoredConnections
import org.crux.ui.screen.crux.enabledCruxPlatforms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * The home screen's connections state is shared through a static CompositionLocal, so it is kept as
 * one object while its remember keys compare equal. These keys must compare by value: an identity
 * compare would rebuild it on every AppSettings change and recompose the whole home tree.
 */
class CruxConnectionsIdentityTest {
    private fun stored(platforms: List<String>) = StoredConnections(loaded = true, onboardingCompleted = true, platforms = platforms)

    @Test
    fun theSameStoredChoicesReEmittedCompareEqual() {
        assertEquals(stored(listOf("Rss", "X")), stored(listOf("Rss", "X")))
        assertEquals(stored(listOf("Rss", "X")).hashCode(), stored(listOf("Rss", "X")).hashCode())
    }

    @Test
    fun aRealChangeToTheStoredChoicesComparesDifferent() {
        val before = stored(listOf("Rss", "X"))
        assertNotEquals(before, before.copy(platforms = listOf("Rss")))
        assertNotEquals(before, before.copy(onboardingCompleted = false))
        assertNotEquals(before, before.copy(loaded = false))
    }

    @Test
    fun enabledPlatformsFollowTheAppOrderNotTheStoredOrder() {
        assertEquals(listOf(CruxPlatform.X, CruxPlatform.Reddit), enabledCruxPlatforms(listOf("Reddit", "X")))
    }

    @Test
    fun storedNamesNoPlatformHasAreDropped() {
        assertEquals(listOf(CruxPlatform.Rss), enabledCruxPlatforms(listOf("Rss", "NotAPlatform")))
    }
}
