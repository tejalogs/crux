package org.crux.ui.screen.home

import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The shipped rules reach the two public functions once the app has started. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LinkCleaningStoreTest {
    @Before
    fun start() {
        LinkCleaningStore.set(null)
        LinkCleaningStore.init(ApplicationProvider.getApplicationContext())
    }

    @After
    fun forget() = LinkCleaningStore.set(LinkCleaningRules.None)

    @Test
    fun anOpenedLinkAndASharedOneAreCleanedFromTheAsset() {
        val link = "https://shop.example/item?id=7&srsltid=c"
        assertEquals("https://shop.example/item?id=7", cleanOutgoingLink(link))
        val article = "https://www.theguardian.com/world/a?CMP=Share_AndroidApp_Other"
        assertEquals(article, cleanOutgoingLink(article))
        assertEquals("https://www.theguardian.com/world/a", cleanLinkToShare(article))
    }
}
