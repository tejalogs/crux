package org.crux.ui.screen.settings

import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebSessionsSiteNamesTest {
    @Test
    fun emptyListJoinsToEmptyString() {
        assertEquals("", joinSiteNames(emptyList()))
    }

    @Test
    fun singleNameIsUnchanged() {
        assertEquals("Instagram", joinSiteNames(listOf("Instagram")))
    }

    @Test
    fun twoNamesUseAnd() {
        assertEquals("Instagram and X", joinSiteNames(listOf("Instagram", "X")))
    }

    @Test
    fun manyNamesUseCommasThenAnd() {
        assertEquals("A, B, C and D", joinSiteNames(listOf("A", "B", "C", "D")))
    }

    @Test
    fun clearAllListNamesEverySite() {
        val joined = joinSiteNames(LiveWebSite.entries.map { it.name })
        LiveWebSite.entries.forEach { site -> assertTrue(joined.contains(site.name)) }
        assertTrue(joined.endsWith(" and ${LiveWebSite.entries.last().name}"))
    }
}
