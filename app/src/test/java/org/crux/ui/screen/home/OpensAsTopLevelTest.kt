package org.crux.ui.screen.home

import org.crux.ui.route.Route
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpensAsTopLevelTest {
    private val topLevel: Set<Route> =
        setOf(Route.Settings.Main, Route.Settings.Accounts, Route.Settings.PrivacyTweaks(), Route.ReadingList)

    @Test
    fun fromSettingsASettingsPageOpensOnTopSoBackReturnsToSettings() {
        assertFalse(opensAsTopLevel(Route.Settings.Accounts, Route.Settings.Main, topLevel))
        assertFalse(opensAsTopLevel(Route.Settings.PrivacyTweaks(), Route.Settings.Privacy, topLevel))
    }

    @Test
    fun fromOutsideSettingsSidePanelPagesStayTopLevel() {
        assertTrue(opensAsTopLevel(Route.Settings.Accounts, Route.ReadingList, topLevel))
        assertTrue(opensAsTopLevel(Route.Settings.PrivacyTweaks(), null, topLevel))
    }

    @Test
    fun theSettingsHubAndOtherTopLevelPagesAreUnchanged() {
        assertTrue(opensAsTopLevel(Route.Settings.Main, Route.Settings.Privacy, topLevel))
        assertTrue(opensAsTopLevel(Route.ReadingList, Route.Settings.Main, topLevel))
    }

    @Test
    fun ordinaryPagesNeverStartAStack() {
        assertFalse(opensAsTopLevel(Route.Settings.Behavior, Route.Settings.Main, topLevel))
        assertFalse(opensAsTopLevel(Route.Settings.Accounts, Route.Settings.Main, null))
    }
}
