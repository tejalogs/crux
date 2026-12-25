package org.crux.ui.screen.home

import android.content.Context
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.component.BottomBarAccessory
import org.crux.ui.component.LocalBottomBarAccessory
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.theme.CruxTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val INSTAGRAM_TAB = 2

/** What the dock offers on which tab, and that a finger can hit all of it on the narrowest phone. */
@Config(qualifiers = PICTURE_SMALL_PHONE)
class SiteSheetDockScreenTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var tab by mutableIntStateOf(INSTAGRAM_TAB)
    private var ads by mutableIntStateOf(0)
    private var pageIsThere by mutableStateOf(true)
    private var smartReply: (() -> Unit)? by mutableStateOf(null)
    private val taps = mutableListOf<String>()

    @Before
    fun freshSession() {
        ShowForNow.reset()
        forgetInstagramCare(context)
    }

    @After
    fun leaveNothingBehind() = freshSession()

    private fun showDock() {
        rule.setContent {
            CruxTheme(darkTheme = false, dynamicColor = false) {
                DockInItsBar(
                    tabs = sevenDockTabs,
                    selected = tab,
                    onTabSelected = { tab = it },
                    onEditTabs = { taps += "edit" },
                    onOpenSiteSheet = { taps += "sheet"; Unit }.takeIf { pageIsThere },
                    siteAdCount = { ads },
                    onSmartReply = smartReply,
                )
            }
        }
        rule.waitForIdle()
    }

    private fun described(text: String) = rule.onNode(hasContentDescription(text) and hasClickAction())

    private fun described(text: Int) = described(context.getString(text))

    private fun shield(): String =
        rule
            .onNode(hasContentDescription("Instagram", substring = true) and hasClickAction() and hasRole(Role.Button))
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
            .single()

    private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    @Test
    fun onASiteTheShieldStandsInForEditTabs() {
        showDock()
        described(R.string.edit_tab_title).assertDoesNotExist()
        described(context.getString(R.string.site_shield, "Instagram")).performClick()
        assertEquals(listOf("sheet"), taps)
    }

    @Test
    fun whereThereIsNoSiteEditTabsStays() {
        tab = 0
        showDock()
        described(R.string.edit_tab_title).performClick()
        assertEquals(listOf("edit"), taps)
    }

    @Test
    fun withoutAPageThereIsNothingToOpen() {
        pageIsThere = false
        showDock()
        described(R.string.edit_tab_title).assertExists()
        pageIsThere = true
        rule.waitForIdle()
        described(R.string.edit_tab_title).assertDoesNotExist()
    }

    @Test
    fun theWandComesInAddition() {
        smartReply = { taps += "wand" }
        showDock()
        described(R.string.live_web_smart_reply).performClick()
        described(R.string.live_web_open_reading_list).assertExists()
        described(context.getString(R.string.site_shield, "Instagram")).performClick()
        assertEquals(listOf("wand", "sheet"), taps)
    }

    @Test
    fun theShieldSaysWhatHappened() {
        showDock()
        assertEquals("What Crux hid on Instagram", shield())
        ads = 1
        rule.waitForIdle()
        assertEquals("What Crux hid on Instagram, 1 ad", shield())
        ads = 240
        rule.waitForIdle()
        assertEquals("the number drawn stops at 99+, the one spoken does not", "What Crux hid on Instagram, 240 ads", shield())

        ShowForNow.start(LiveWebSite.Instagram, SystemClock.elapsedRealtime())
        rule.waitForIdle()
        assertEquals(context.getString(R.string.site_shield_shown, "Instagram"), shield())
        InstagramCareStore.get(context).onPage("https://www.instagram.com/challenge/", signedIn = true)
        rule.waitForIdle()
        assertEquals(context.getString(R.string.site_shield_stepped_back, "Instagram"), shield())
        LiveWebPrivacyStore.get(context).update { all -> all.updateSite(LiveWebSite.Instagram) { it.withHiding(false) } }
        rule.waitForIdle()
        assertEquals(context.getString(R.string.site_shield_off, "Instagram"), shield())
    }

    @Test
    fun everyTabAndButtonIsLargeEnoughOnANarrowPhone() = checkEveryTab()

    @Test
    fun largeTextTakesNoRoomFromTheFinger() {
        RuntimeEnvironment.setFontScale(2f)
        checkEveryTab()
    }

    private fun checkEveryTab() {
        smartReply = {}
        ads = 120
        showDock()
        sevenDockTabs.indices.forEach { index ->
            tab = index
            rule.waitForIdle()
            assertLargeEnough(rule.onNode(isSelected()).fetchSemanticsNode())
            rule.onAllNodes(hasClickAction() and hasRole(Role.Button)).fetchSemanticsNodes().forEach(::assertLargeEnough)
        }
    }

    /** [node] is wholly in view and at least 48 dp to the finger, whatever is drawn of it. */
    private fun assertLargeEnough(node: SemanticsNode) {
        val least = with(rule.density) { DOCK_TOUCH_SIZE.toPx() } - 1f
        val touch = node.touchBoundsInRoot
        val what = node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
        assertTrue("$what is $touch", touch.width >= least && touch.height >= least)
        val seen = node.boundsInRoot
        assertTrue("$what is cut off: $seen of ${node.size}", seen.width >= node.size.width - 1f && seen.right <= rule.onRoot().fetchSemanticsNode().size.width)
    }

    @Test
    fun theNeighboursOfTheSelectedTabStayInReach() {
        smartReply = {}
        showDock()
        sevenDockTabs.indices.forEach { index ->
            tab = index
            rule.waitForIdle()
            val pills = rule.onAllNodes(hasRole(Role.Tab)).fetchSemanticsNodes()
            val at = pills.indexOfFirst { it.config.getOrElse(SemanticsProperties.Selected) { false } }
            val expected = listOf(index > 0, index < sevenDockTabs.lastIndex)
            val seen = listOf(pills.getOrNull(at - 1), pills.getOrNull(at + 1)).map { (it?.boundsInRoot?.width ?: 0f) > with(rule.density) { 40.dp.toPx() } }
            assertEquals("tab $index", expected, seen)
        }
    }

    @Test
    fun theTabInFrontIsTheOneTheShieldSpeaksFor() {
        val accessory = BottomBarAccessory()
        var front by mutableStateOf<LiveWebSite?>(LiveWebSite.X)
        var xAds by mutableIntStateOf(3)
        rule.setContent {
            CompositionLocalProvider(LocalBottomBarAccessory provides accessory) {
                // Both tabs stay composed, as in the home pager.
                SiteSheetDockReporter(isVisible = front == LiveWebSite.X, adCount = xAds) { taps += "X" }
                SiteSheetDockReporter(isVisible = front == LiveWebSite.Instagram, adCount = 7) { taps += "Instagram" }
            }
        }
        rule.waitForIdle()
        accessory.openSiteSheet?.invoke()
        assertEquals(3, accessory.siteAdCount)
        xAds = 4
        rule.waitForIdle()
        assertEquals(4, accessory.siteAdCount)

        front = LiveWebSite.Instagram
        rule.waitForIdle()
        accessory.openSiteSheet?.invoke()
        assertEquals(7, accessory.siteAdCount)
        front = LiveWebSite.X
        rule.waitForIdle()
        accessory.openSiteSheet?.invoke()
        assertEquals(4, accessory.siteAdCount)
        assertEquals(listOf("X", "Instagram", "X"), taps)

        front = null
        rule.waitForIdle()
        assertNull("a feed's tab has no sheet", accessory.openSiteSheet)
        assertEquals(0, accessory.siteAdCount)
    }

    private var revealed = 0

    private fun showHandle(
        navigationBar: Int,
        tappable: Int,
        overPage: Boolean,
    ) {
        rule.setContent {
            CruxTheme(darkTheme = false, dynamicColor = false) {
                val bar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(Modifier.fillMaxSize()) {
                    ImmersiveDockHandle(
                        onReveal = { revealed++ },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bar),
                        overPage = overPage,
                    )
                }
            }
        }
        val px = with(rule.density) { 1.dp.toPx() }.toInt()
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigationBar * px))
                .setInsets(WindowInsetsCompat.Type.tappableElement(), Insets.of(0, 0, 0, tappable * px))
                .build()
        rule.runOnUiThread {
            val composeView = rule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            ViewCompat.dispatchApplyWindowInsets(composeView, insets)
        }
        rule.waitForIdle()
    }

    private fun handle() = rule.onNodeWithContentDescription(context.getString(R.string.live_web_show_dock))

    /** Taps [aboveBottom] dp above the screen's lower edge, in its middle; true when the handle took it. */
    private fun tapTakenByHandle(aboveBottom: Int): Boolean {
        val before = revealed
        rule.onRoot().performTouchInput { click(Offset(centerX, height - aboveBottom.dp.toPx())) }
        rule.waitForIdle()
        return revealed > before
    }

    @Test
    fun withGesturesTheHandleReachesIntoTheSystemsStrip() {
        showHandle(navigationBar = 24, tappable = 0, overPage = false)
        val size = handle().fetchSemanticsNode().touchBoundsInRoot
        assertTrue("$size", size.height >= with(rule.density) { DOCK_TOUCH_SIZE.toPx() })
        assertTrue("on the handle", tapTakenByHandle(aboveBottom = 36))
        assertTrue("just under it", tapTakenByHandle(aboveBottom = 4))
        assertEquals("the page above it is the page's", false, tapTakenByHandle(aboveBottom = 60))
    }

    @Test
    fun withThreeButtonsTheHandleStaysAboveThem() {
        showHandle(navigationBar = 48, tappable = 48, overPage = false)
        val size = handle().fetchSemanticsNode().touchBoundsInRoot
        assertTrue("$size", size.height >= with(rule.density) { DOCK_TOUCH_SIZE.toPx() })
        assertTrue(tapTakenByHandle(aboveBottom = 52))
        assertTrue(tapTakenByHandle(aboveBottom = 92))
        assertEquals(false, tapTakenByHandle(aboveBottom = 20))
    }

    @Test
    fun overAPageTheHandleLeavesTheSitesOwnBarAlone() {
        showHandle(navigationBar = 24, tappable = 0, overPage = true)
        assertTrue(tapTakenByHandle(aboveBottom = 30))
        assertEquals(false, tapTakenByHandle(aboveBottom = 56))
    }

    @Test
    fun anUpwardSwipeOnTheHandleWorksToo() {
        showHandle(navigationBar = 24, tappable = 0, overPage = false)
        handle().performTouchInput { swipe(start = bottomCenter - Offset(0f, 4f), end = topCenter - Offset(0f, 60f)) }
        rule.waitForIdle()
        assertEquals(1, revealed)
    }
}
