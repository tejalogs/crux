package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveWebSharedStoreNoticeTest {
    private fun show(
        supported: Boolean = false,
        seen: Boolean = false,
        visible: Boolean = true,
        unlocked: Boolean = true,
        covered: Boolean = false,
    ) = shouldShowSharedStoreNotice(supported, seen, visible, unlocked, covered)

    @Test
    fun supportedWebViewNeverShows() {
        assertFalse(show(supported = true))
    }

    @Test
    fun unsupportedUnseenVisibleUnlockedUncoveredShows() {
        assertTrue(show())
    }

    @Test
    fun seenNeverShows() {
        assertFalse(show(seen = true))
    }

    @Test
    fun hiddenLockedOrCoveredDoesNotShow() {
        assertFalse(show(visible = false))
        assertFalse(show(unlocked = false))
        assertFalse(show(covered = true))
    }

    @Test
    fun updatePackageFallsBackWhenMissing() {
        assertEquals(DEFAULT_WEBVIEW_PACKAGE, webViewUpdatePackage(null))
        assertEquals(DEFAULT_WEBVIEW_PACKAGE, webViewUpdatePackage(""))
        assertEquals(DEFAULT_WEBVIEW_PACKAGE, webViewUpdatePackage("   "))
        assertEquals("com.android.chrome", webViewUpdatePackage("com.android.chrome"))
        assertEquals("com.android.chrome", webViewUpdatePackage(" com.android.chrome "))
    }

    @Test
    fun storeUrisListMarketFirstThenWeb() {
        val uris = webViewStoreUris("com.android.chrome")
        assertEquals("market://details?id=com.android.chrome", uris[0])
        assertEquals("https://play.google.com/store/apps/details?id=com.android.chrome", uris[1])
        assertEquals(2, uris.size)
    }
}
