package org.crux.ui.screen.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NativeBookmarkReactionForTest {
    @Test
    fun settingAppliesToXAndRedditOnly() {
        assertEquals(NativeBookmarkReaction.Ignore, nativeBookmarkReactionFor(LiveWebSite.X, NativeBookmarkMode.Off))
        assertEquals(NativeBookmarkReaction.SaveSilently, nativeBookmarkReactionFor(LiveWebSite.Reddit, NativeBookmarkMode.Always))
        assertEquals(NativeBookmarkReaction.OfferSnackbar, nativeBookmarkReactionFor(LiveWebSite.X, NativeBookmarkMode.Ask))
    }

    @Test
    fun otherSitesNeverSaveSilently() {
        assertNull(nativeBookmarkReactionFor(LiveWebSite.Instagram, NativeBookmarkMode.Always))
        assertNull(nativeBookmarkReactionFor(LiveWebSite.Mastodon, NativeBookmarkMode.Off))
    }
}
