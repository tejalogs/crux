package org.crux.ui.screen.browser

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import kotlinx.collections.immutable.persistentListOf
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.PICTURE_TALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.picture.savePicture
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.settings.BehaviorScreen
import org.crux.ui.screen.settings.LinkExceptionsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Where links open, as people set it under Settings, Browsing: used by hand and drawn. */
@Config(qualifiers = PICTURE_TALL_PHONE)
class LinkSettingsScreenTest : ScreenPictureTest() {
    private val web get() = LiveWebPrivacyStore.get(ApplicationProvider.getApplicationContext<Context>()).settings.value

    private val crux get() = rule.onNodeWithText("Crux, with ads blocked")
    private val phone get() = rule.onNodeWithText("Your browser")
    private val reader get() = rule.onNodeWithText("Reader view when possible")

    @Composable
    private fun Browsing(possible: Boolean = true) = BehaviorScreen(toLinkOpenDefaults = {}, onBack = {}, cruxPossible = possible)

    @Test
    fun oneOfThreeIsChosenAndKept() {
        picture("browser-settings") { Browsing() }
        crux.assertIsSelected()
        phone.performClick()
        phone.assertIsSelected()
        crux.assertIsNotSelected()
        assertFalse(web.openLinksInCrux)
        reader.performClick()
        reader.assertIsSelected()
        assertTrue(web.openLinksInReader)
        rule.onNodeWithText("Articles open as plain text, other links in your browser.").assertIsDisplayed()
        crux.performClick()
        reader.assertIsNotSelected()
        assertTrue(web.openLinksInCrux)
        assertFalse(web.openLinksInReader)
        rule.onNodeWithText("Articles open as plain text, other links in Crux with ads blocked, or in the app they belong to.").assertIsDisplayed()
    }

    @Test
    fun dark() {
        picture("browser-settings-dark", dark = true) { Browsing() }
        crux.assertIsSelected()
    }

    @Test
    fun aPhoneThatCannotSaysWhy() {
        picture("browser-settings-not-possible") { Browsing(possible = false) }
        crux.assertIsNotEnabled()
        phone.assertIsSelected()
    }

    @Test
    fun aSiteIsAddedOnceAndTakenAway() {
        picture("browser-exceptions-none") { StoredExceptions() }
        rule.onNodeWithText("Add a site").performTextInput("best pasta near me")
        rule.onNodeWithText("Add").performClick()
        rule.onNodeWithText("This is not a web address. Try something like example.com.").assertIsDisplayed()
        rule.savePicture("browser-exceptions-refused")

        rule.onNodeWithText("best pasta near me").performTextClearance()
        repeat(2) { add("https://www.morningpost.example/a/page?x=1") }
        waitFor("morningpost.example")
        rule.onNodeWithText("morningpost.example").assertIsDisplayed()
        rule.onNodeWithContentDescription("Remove morningpost.example from the list").performClick()
        waitFor("No sites yet. The menu of a page in Crux's browser can add its site too.")
    }

    @Test
    fun aSiteWithATabInCruxIsNotAddedForNothing() {
        var added = emptyList<String>()
        picture("browser-exceptions-own-tab") {
            LinkExceptionsPage(sites = persistentListOf(), onAdd = { added = added + it }, onRemove = {}, onBack = {})
        }
        add("https://www.reddit.com/r/tidepools")
        rule.onNodeWithText("reddit.com has its own tab in Crux, so its links open there.").assertIsDisplayed()
        rule.savePicture("browser-exceptions-own-tab")
        assertEquals(emptyList<String>(), added)
        rule.onNodeWithText("https://www.reddit.com/r/tidepools").performTextClearance()
        add("help.reddit.com")
        assertEquals("its help pages have no tab", listOf("help.reddit.com"), added)
    }

    /** The list is kept on disk, so what was added shows a moment later. */
    private fun waitFor(text: String) = rule.waitForStored { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun add(address: String) {
        rule.onNodeWithText("Add a site").performTextInput(address)
        rule.onNodeWithText("Add").performClick()
        rule.waitForIdle()
    }

    @Test
    fun theListDark() {
        var removed = emptyList<String>()
        picture("browser-exceptions-dark", dark = true) {
            LinkExceptionsPage(
                sites = persistentListOf("mybank.example", "maps.example.org", "a-very-long-name.of-a-newspaper-that-wants-room.example"),
                onAdd = {},
                onRemove = { removed = removed + it },
                onBack = {},
            )
        }
        rule.onNodeWithContentDescription("Remove maps.example.org from the list").performClick()
        assertEquals(listOf("maps.example.org"), removed)
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun onASmallPhoneWithLargeText() {
        picture("browser-settings-small-large") {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) { Browsing() }
        }
        reader.performScrollTo().assertIsDisplayed()
    }
}
