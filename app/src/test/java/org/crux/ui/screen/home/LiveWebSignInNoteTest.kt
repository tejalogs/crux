package org.crux.ui.screen.home

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.component.BottomBarAccessory
import org.crux.ui.component.LocalBottomBarAccessory
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.picture.savePicture
import org.crux.ui.screen.home.calm.CALM_INTRO_VERSION
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.theme.CruxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Mastodon hides "Log in" in a menu and asks for a server on reply or boost, so Crux offers the way in. */
@Config(qualifiers = PICTURE_SMALL_PHONE, shadows = [AnsweringWebView::class])
class LiveWebSignInNoteTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val over = SiteOverPage()

    @Before
    fun start() {
        AppLock.markUnlockedWithoutPrompt()
        CalmSettingsStore.get(context).update { it.copy(introSeen = CALM_INTRO_VERSION, pauseSeconds = 0) }
    }

    private fun showTab(site: LiveWebSite) {
        val exits = SiteExits(leave = { true }, openRoute = {})
        rule.setContent {
            CompositionLocalProvider(LocalLiveWebPages provides LiveWebPages(), LocalBottomBarAccessory provides BottomBarAccessory()) {
                CruxTheme(darkTheme = false, dynamicColor = false) {
                    LiveWebTab(site, isCurrentlyVisible = true, contentPadding = PaddingValues(), exits = exits, over = over)
                }
            }
        }
        rule.waitForIdle()
    }

    private val note get() = context.getString(R.string.live_web_mastodon_signed_out)

    @Test
    fun aSignedOutMastodonTabGoesToSignInWithOneTap() {
        showTab(LiveWebSite.Mastodon)
        rule.onNodeWithText(note).assertIsDisplayed()
        rule.savePicture("site-mastodon-sign-in")

        rule.onNodeWithText(context.getString(R.string.crux_action_sign_in)).performClick()
        rule.waitForIdle()

        assertEquals(LiveWebSite.Mastodon.loginUrl, shadowOf(checkNotNull(over.page).webView).lastLoadedUrl)
    }

    @Test
    fun notNowPutsTheNoteAway() {
        showTab(LiveWebSite.Mastodon)

        rule.onNodeWithText(context.getString(R.string.calm_not_now)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText(note).assertDoesNotExist()
    }

    @Test
    fun theNoteStaysAwayWhileAPauseLiesOverThePage() {
        CalmSettingsStore.get(context).update { it.copy(pauseSeconds = 6) }

        showTab(LiveWebSite.Mastodon)

        rule.onNodeWithText(note).assertDoesNotExist()
    }

    @Test
    fun otherSitesHaveNoNote() {
        showTab(LiveWebSite.Reddit)

        rule.onNodeWithText(note).assertDoesNotExist()
    }

    @Test
    fun theNoteIsOnlyForSignedOutMastodonPages() {
        val explore = "https://mastodon.social/explore"
        assertTrue(showsSignInNote(LiveWebSite.Mastodon, signedIn = false, url = explore))
        assertTrue(showsSignInNote(LiveWebSite.Mastodon, signedIn = false, url = "https://mastodon.social/@Gargron"))
        assertFalse(showsSignInNote(LiveWebSite.Mastodon, signedIn = true, url = explore))
        assertFalse(showsSignInNote(LiveWebSite.Reddit, signedIn = false, url = "https://www.reddit.com/"))
        listOf(
            "https://mastodon.social/auth/sign_in",
            "https://mastodon.social/auth/sign_up",
            "https://mastodon.social/auth/password/new",
            "https://elsewhere.example/",
            "about:blank",
            "not an address",
        ).forEach { assertFalse(it, showsSignInNote(LiveWebSite.Mastodon, signedIn = false, url = it)) }
        assertFalse(showsSignInNote(LiveWebSite.Mastodon, signedIn = false, url = null))
    }
}
