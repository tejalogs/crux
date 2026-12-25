package org.crux.ui.screen.browser

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneSitesTest {
    @After
    fun forget() = PhoneSites.update(emptySet())

    @Test
    fun nothingIsSetUntilTheSettingsAreRead() = assertEquals(emptySet<String>(), PhoneSites.hosts)

    @Test
    fun aLaterChangeToTheCallersSetChangesNothingHere() {
        val sites = mutableSetOf("example.com")
        PhoneSites.update(sites)
        sites += "other.org"
        assertEquals(setOf("example.com"), PhoneSites.hosts)
    }

    @Test
    fun aRemovedSiteIsGone() {
        PhoneSites.update(setOf("example.com", "other.org"))
        PhoneSites.update(setOf("other.org"))
        assertEquals(setOf("other.org"), PhoneSites.hosts)
    }
}
