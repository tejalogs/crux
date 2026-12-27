package org.crux.ui.screen.home

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.crux.ui.screen.browser.linkToShare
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

    /** What the share buttons of the reader and of Crux's browser hand on. */
    @Test
    fun aLinkPeopleShareIsCleanedUnlessTheyTurnedThatOff() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val store = LiveWebPrivacyStore.get(app)
        val article = "https://news.example/a?utm_source=rss&id=7"
        store.update { it.copy(cleanOutgoingLinks = true) }
        assertEquals("https://news.example/a?id=7", linkToShare(app, article))
        store.update { it.copy(cleanOutgoingLinks = false) }
        assertEquals(article, linkToShare(app, article))
        store.update { it.copy(cleanOutgoingLinks = true) }
    }
}
