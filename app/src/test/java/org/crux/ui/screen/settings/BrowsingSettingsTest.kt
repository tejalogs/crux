package org.crux.ui.screen.settings

import org.crux.R
import org.crux.ui.screen.home.NativeBookmarkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowsingSettingsTest {
    @Test
    fun bookmarkModesMapToTheirLabels() {
        assertEquals(R.string.web_native_bookmark_ask, nativeBookmarkModeLabelRes(NativeBookmarkMode.Ask))
        assertEquals(R.string.web_native_bookmark_always, nativeBookmarkModeLabelRes(NativeBookmarkMode.Always))
        assertEquals(R.string.web_native_bookmark_off, nativeBookmarkModeLabelRes(NativeBookmarkMode.Off))
    }

    @Test
    fun everyBookmarkModeHasADistinctLabel() {
        val labels = NativeBookmarkMode.entries.map(::nativeBookmarkModeLabelRes)
        assertEquals(3, NativeBookmarkMode.entries.size)
        assertEquals(labels.size, labels.toSet().size)
        assertTrue(labels.all { it != 0 })
    }

    @Test
    fun appearanceTabsAreThemeLayoutMediaReader() {
        assertEquals(
            listOf(
                AppearanceStudioTab.Theme,
                AppearanceStudioTab.Layout,
                AppearanceStudioTab.Media,
                AppearanceStudioTab.Reader,
            ),
            AppearanceStudioTab.entries,
        )
    }

    @Test
    fun layoutTabUsesLayoutAndFeedLabel() {
        assertEquals(R.string.appearance_tab_layout_feed, AppearanceStudioTab.Layout.labelRes)
    }
}
