package org.crux.ui.screen.crux

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.route.Route
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.calm.CALM_INTRO_VERSION
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.theme.CruxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** "What changed" comes up by itself once, at the right moment, and any way of closing it counts as seen. */
class WhatChangedSheetTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val calm get() = CalmSettingsStore.get(context).settings.value
    private val opened = mutableListOf<Route>()
    private var onSite by mutableStateOf(false)

    @Before
    fun unlock() = AppLock.markUnlockedWithoutPrompt()

    @Test
    fun keepingChangesNothingButIsRemembered() {
        home()
        tap(R.string.what_changed_keep)
        assertClosedAndSeen()
        assertTrue(opened.isEmpty())
    }

    @Test
    fun choosingOpensTheCalmSettings() {
        home()
        tap(R.string.what_changed_choose)
        assertClosedAndSeen()
        assertEquals(listOf<Route>(Route.Settings.Calm), opened)
    }

    @Test
    fun pushingItAwayCountsAsSeen() {
        home()
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performSemanticsAction(SemanticsActions.Dismiss)
        rule.waitForIdle()
        assertClosedAndSeen()
        assertTrue(opened.isEmpty())
    }

    @Test
    fun theLinkChoiceIsRightThere() {
        home()
        rule.onNode(hasText(text(R.string.crux_onboarding_rule_links)) and isToggleable()).performScrollTo().performClick()
        assertFalse(LiveWebPrivacyStore.get(context).settings.value.openLinksInCrux)
        assertEquals(0, calm.introSeen)
    }

    @Test
    fun itWaitsWhileASiteIsInFront() {
        onSite = true
        home()
        assertShown(0)
        onSite = false
        rule.waitForIdle()
        assertShown(1)
    }

    @Test
    fun aNewPersonNeverSeesIt() {
        CalmSettingsStore.get(context).update { it.copy(introSeen = CALM_INTRO_VERSION) }
        home()
        assertShown(0)
    }

    @Test
    fun itWaitsForTheUpdateSheetAndFollowsIt() {
        var updateOpen by mutableStateOf(true)
        rule.setContent {
            if (rememberItsTurn(SelfOpeningSheet.AppUpdate, updateOpen)) Text("the update sheet")
            HomeWithSites()
        }
        rule.waitForIdle()
        rule.onNodeWithText("the update sheet").assertExists()
        assertShown(0)
        updateOpen = false
        rule.waitForIdle()
        assertShown(1)
    }

    @Composable
    private fun HomeWithSites() =
        CruxTheme(darkTheme = false, dynamicColor = false) {
            CompositionLocalProvider(LocalCruxConnections provides sampleConnections(CruxPlatform.entries)) {
                WhatChangedOnHome(onSite = onSite, onOpenRoute = { opened += it }, linksPossible = true)
            }
        }

    private fun home() {
        rule.setContent { HomeWithSites() }
        rule.waitForIdle()
    }

    private fun tap(id: Int) {
        rule.onNode(hasText(text(id)) and hasClickAction()).performClick()
        rule.waitForIdle()
    }

    private fun assertShown(times: Int) = rule.onAllNodesWithText(text(R.string.what_changed_title)).assertCountEquals(times)

    private fun assertClosedAndSeen() {
        assertShown(0)
        assertEquals(CalmSettings().copy(introSeen = CALM_INTRO_VERSION), calm)
    }

    private fun text(id: Int) = context.getString(id)
}
