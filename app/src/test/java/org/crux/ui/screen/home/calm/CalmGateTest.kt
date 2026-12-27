package org.crux.ui.screen.home.calm

import android.app.Application
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.center
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import org.crux.ui.picture.PICTURE_PHONE
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.PageReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

private const val PAGE = "page"

/** The gate over a page that notes every touch it gets, with the seconds passed by hand. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PICTURE_PHONE)
class CalmGateTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val phone = CalmPhone()
    private var site by mutableStateOf(LiveWebSite.Instagram)
    private var url by mutableStateOf<String?>("https://www.instagram.com/")
    private var visible by mutableStateOf(true)
    private var signedIn by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var report by mutableStateOf(PageReport())
    private var fromLink = false
    private var onShowSuggestions by mutableStateOf<(() -> Unit)?>(null)
    private val touches = mutableListOf<Int>()
    private val holds = mutableListOf<CalmHold>()
    private var left = 0
    private var hasSomewhereToGo = true
    private var pageBacks = 0
    private var messagesOpened = 0

    private val content: @Composable () -> Unit = {
        MaterialTheme {
            // As in the site tab: the page's own Back is registered before the gate.
            BackHandler { pageBacks++ }
            Box(Modifier.fillMaxSize().testTag(PAGE)) {
                AndroidView(
                    factory = { context ->
                        View(context).apply {
                            setOnTouchListener { _, event ->
                                touches += event.actionMasked
                                true
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                CalmGate(
                    site = site,
                    url = url,
                    visible = visible,
                    signedIn = signedIn,
                    report = report,
                    onLeave = {
                        left++
                        hasSomewhereToGo
                    },
                    onChangeRules = {},
                    fromLink = fromLink,
                    busy = busy,
                    onShowSuggestions = onShowSuggestions,
                    onOpenMessages = { messagesOpened++ },
                    onHold = { holds += it },
                    session = phone.session,
                )
            }
        }
    }

    private fun start() {
        rule.mainClock.autoAdvance = false
        rule.setContent(content)
        frames()
    }

    /** Lets the screen catch up without any real time passing in the rules. */
    private fun frames() =
        repeat(4) {
            // The clock stands still, so nobody else tells the screen what this test has changed.
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeByFrame()
        }

    private fun pass(
        seconds: Int = 0,
        ms: Long = seconds * 1_000L,
    ) {
        frames()
        var leftMs = ms
        while (leftMs > 0) {
            val step = minOf(leftMs, 1_000L)
            if (step == 1_000L) phone.letPass(seconds = 1)
            ShadowSystemClock.advanceBy(Duration.ofMillis(step))
            rule.mainClock.advanceTimeBy(step)
            leftMs -= step
        }
        frames()
    }

    private fun button(text: String) = rule.onNodeWithText(text, useUnmergedTree = false)

    private fun press(text: String) {
        button(text).performClick()
        frames()
        // The way out fades; what is under the finger next is the page or the new cover.
        rule.mainClock.advanceTimeBy(300)
        frames()
    }

    private fun goIn() {
        pass(seconds = 7)
        press("Open ${if (site == LiveWebSite.X) "X" else site.name}")
        touches.clear()
    }

    private fun tapPage() {
        rule.onNodeWithTag(PAGE).performTouchInput {
            down(center)
            up()
        }
        frames()
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        frames()
    }

    private fun keyboard(isOpen: Boolean) {
        val height = if (isOpen) 600 else 0
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                .setVisible(WindowInsetsCompat.Type.ime(), isOpen)
                .build()
        rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(rule.activity.window.decorView, insets) }
        frames()
    }

    private fun seen(posts: Int) {
        report = report.copy(postsSeen = posts)
        frames()
    }

    @Test
    fun theFeedIsCoveredFromTheFirstFrameAndGetsNoTouches() {
        start()
        button("Not now").assertExists()
        button("Open Instagram").assertIsNotEnabled()
        tapPage()
        assertEquals(emptyList<Int>(), touches)
        assertEquals(CalmHold.Quiet, holds.last())
    }

    @Test
    fun openWorksWhenTheSecondsAreOverAndNothingOpensByItself() {
        start()
        pass(seconds = 5)
        button("Open Instagram").assertIsNotEnabled()
        pass(seconds = 2)
        button("Open Instagram").assertIsEnabled()
        pass(seconds = 60)
        button("Open Instagram").assertIsEnabled()
        press("Open Instagram")
        button("Not now").assertDoesNotExist()
        assertEquals(1, phone.days.opens(LiveWebSite.Instagram))
        assertEquals(CalmHold.None, holds.last())
        assertEquals("opening is not leaving", 0, left)
        tapPage()
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), touches)
    }

    @Test
    fun notNowWorksFromTheFirstMomentAndTheSiteRests() {
        start()
        press("Not now")
        assertEquals(1, left)
        assertEquals(0, phone.days.opens(LiveWebSite.Instagram))
        button("Instagram is closed").assertExists()
        assertEquals(CalmHold.Still, holds.last())
        pass(seconds = 1)
        press("Open Instagram")
        button("Open Instagram").assertIsNotEnabled()
        button("Not now").assertExists()
    }

    @Test
    fun theSecondHalfOfADoubleTapDoesNotOpenTheRestingSite() {
        start()
        button("Not now").performClick()
        frames()
        // The pause is still fading out under it, with a button of the same name.
        rule.onAllNodesWithText("Open Instagram").onLast().performClick()
        frames()
        button("Instagram is closed").assertExists()
        pass(ms = 500)
        press("Open Instagram")
        button("Instagram is closed").assertDoesNotExist()
    }

    @Test
    fun systemBackIsTheWayOutAndNeverMovesTheHiddenPage() {
        start()
        back()
        assertEquals(1, left)
        button("Instagram is closed").assertExists()
        back()
        assertEquals("a resting site is left the same way", 2, left)
        assertEquals("the page behind stays where it was", 0, pageBacks)
        assertFalse("there was another tab to go to", shadowOf(rule.activity).isTaskMovedToBack)
    }

    @Test
    fun backFromARestingSiteLeavesTheAppWhenThereIsNoOtherPlace() {
        hasSomewhereToGo = false
        start()
        back()
        button("Instagram is closed").assertExists()
        assertFalse("the first Back closes the site and not the app", shadowOf(rule.activity).isTaskMovedToBack)
        back()
        assertTrue(shadowOf(rule.activity).isTaskMovedToBack)
    }

    @Test
    fun backMeantForThePageDoesNotAnswerAStopThatJustCame() {
        start()
        goIn()
        back()
        assertEquals(1, pageBacks)
        seen(posts = 30)
        button("Show more").assertExists()
        back()
        button("Show more").assertExists()
        assertEquals(0, left)
        pass(ms = 500)
        back()
        assertEquals(1, left)
        button("Instagram is closed").assertExists()
        assertEquals(1, pageBacks)
    }

    @Test
    fun aStopThatFadesOutTakesNoSecondTap() {
        start()
        pass(seconds = 7)
        button("Open Instagram").performClick()
        // Still in view for a moment.
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        button("Not now").performClick()
        rule.mainClock.advanceTimeBy(400)
        assertEquals("the site was opened, so nothing is left", 0, left)
        button("Not now").assertDoesNotExist()
        button("Instagram is closed").assertDoesNotExist()
    }

    @Test
    fun swipesReachThePageWhileNothingIsDue() {
        start()
        goIn()
        rule.onNodeWithTag(PAGE).performTouchInput { swipeUp() }
        frames()
        assertEquals(MotionEvent.ACTION_DOWN, touches.first())
        assertEquals(MotionEvent.ACTION_UP, touches.last())
        assertTrue("$touches", touches.count { it == MotionEvent.ACTION_MOVE } > 3)
    }

    @Test
    fun aFeedEndHoldsThePageUntilThereIsAnAnswer() {
        start()
        goIn()
        seen(posts = 30)
        pass(seconds = 1)
        button("You've seen 30 posts.").assertExists()
        tapPage()
        assertEquals("no touches", emptyList<Int>(), touches)
        assertEquals(CalmHold.Quiet, holds.last())
        press("Show more")
        button("You've seen 30 posts.").assertDoesNotExist()
        tapPage()
        assertEquals(2, touches.size)
        assertEquals(CalmHold.None, holds.last())
    }

    @Test
    fun postsBehindTheCoverWereNotSeen() {
        start()
        seen(posts = 5)
        goIn()
        seen(posts = 34)
        pass(seconds = 1)
        button("Show more").assertDoesNotExist()
        seen(posts = 35)
        button("You've seen 30 posts.").assertExists()
        pass(seconds = 1)
        press("Stop here")
        seen(posts = 40)
        pass(seconds = 1)
        press("Open Instagram")
        goIn()
        seen(posts = 69)
        pass(seconds = 1)
        button("Show more").assertDoesNotExist()
        seen(posts = 70)
        button("You've seen 30 posts.").assertExists()
    }

    @Test
    fun aStopWaitsForTheFingerToLeave() {
        start()
        goIn()
        rule.onNodeWithTag(PAGE).performTouchInput { down(center) }
        frames()
        seen(posts = 30)
        pass(seconds = 3)
        button("Show more").assertDoesNotExist()
        rule.onNodeWithTag(PAGE).performTouchInput { up() }
        frames()
        button("Show more").assertDoesNotExist()
        pass(seconds = 1)
        button("Show more").assertExists()
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), touches)
    }

    @Test
    fun aStopWaitsForAStoryAFullScreenVideoAndASheet() {
        start()
        goIn()
        url = "https://www.instagram.com/stories/some_potter/314159/"
        seen(posts = 30)
        pass(seconds = 2)
        button("Show more").assertDoesNotExist()
        busy = true
        url = "https://www.instagram.com/"
        pass(seconds = 2)
        button("Show more").assertDoesNotExist()
        busy = false
        pass(seconds = 1)
        button("Show more").assertExists()
    }

    @Test
    fun aPageFromALinkOpensAtOnceAndTheFeedAfterItWaits() {
        fromLink = true
        url = "https://www.instagram.com/reel/DAbc123/"
        start()
        button("Not now").assertDoesNotExist()
        url = "https://www.instagram.com/reels/DAbc123/"
        pass(seconds = 1)
        button("Not now").assertDoesNotExist()
        tapPage()
        url = "https://www.instagram.com/"
        frames()
        button("Not now").assertExists()
    }

    @Test
    fun aFeedReachedFromALinkedPostWaitsAtOnce() {
        fromLink = true
        url = "https://www.instagram.com/p/DAbc123/"
        start()
        pass(seconds = 1)
        button("Not now").assertDoesNotExist()
        tapPage()
        url = "https://www.instagram.com/some_potter/"
        frames()
        // The tap that led here is still fresh, and the feed must not show for a moment first.
        button("Not now").assertExists()
    }

    @Test
    fun aShareLinkMayMoveOnToTheReelItStandsFor() {
        fromLink = true
        url = "https://www.instagram.com/share/reel/BAxyz_12/"
        start()
        button("Not now").assertDoesNotExist()
        url = "https://www.instagram.com/reel/DAbc123/?igsh=abc"
        frames()
        button("Not now").assertDoesNotExist()
        pass(seconds = 2)
        tapPage()
        url = "https://www.instagram.com/reels/DNext99/"
        frames()
        button("Not now").assertExists()
    }

    @Test
    fun anImpatientTapDoesNotTurnAShareLinkIntoAFeed() {
        fromLink = true
        url = "https://www.instagram.com/share/BAxyz_12/"
        start()
        tapPage()
        url = "https://www.instagram.com/reel/DAbc123/"
        frames()
        button("Not now").assertDoesNotExist()
    }

    @Test
    fun theVideoOfALinkedPostBelongsToIt() {
        site = LiveWebSite.X
        fromLink = true
        url = "https://x.com/some_potter/status/314159"
        start()
        tapPage()
        url = "https://x.com/some_potter/status/314159/video/1"
        frames()
        button("Not now").assertDoesNotExist()
        url = "https://x.com/home"
        frames()
        button("Open X").assertExists()
    }

    @Test
    fun aLinkThatNeedsSigningInFirstIsStillALink() {
        fromLink = true
        signedIn = false
        url = "https://www.instagram.com/accounts/login/?next=/reel/DAbc123/"
        start()
        tapPage()
        signedIn = true
        url = "https://www.instagram.com/reel/DAbc123/"
        frames()
        button("Not now").assertDoesNotExist()
        tapPage()
        url = "https://www.instagram.com/"
        frames()
        button("Not now").assertExists()
    }

    @Test
    fun aRotationDoesNotTurnTheFeedIntoTheLinkedPage() {
        fromLink = true
        url = "https://www.instagram.com/p/DAbc123/"
        rule.mainClock.autoAdvance = false
        val restoration = StateRestorationTester(rule)
        restoration.setContent(content)
        frames()
        tapPage()
        url = "https://www.instagram.com/"
        frames()
        button("Not now").assertExists()
        restoration.emulateSavedInstanceStateRestore()
        frames()
        button("Not now").assertExists()
    }

    @Test
    fun aStopWaitsWhileThePersonWritesHere() {
        start()
        goIn()
        keyboard(isOpen = true)
        seen(posts = 30)
        pass(seconds = 2)
        button("Show more").assertDoesNotExist()
        keyboard(isOpen = false)
        button("Show more").assertExists()
    }

    @Test
    fun aKeyboardLeftOpenInAnotherTabDoesNotOpenThisOne() {
        visible = false
        start()
        keyboard(isOpen = true)
        button("Not now").assertExists()
        visible = true
        frames()
        button("Not now").assertExists()
        assertEquals(CalmStop.Pause(6), phone.session.showing.value?.stop)
    }

    @Test
    fun aFingerAtTheDoorDoesNotLetTheFeedShow() {
        visible = false
        start()
        // Lands on the next tab while it slides in.
        rule.onNodeWithTag(PAGE).performTouchInput { down(center) }
        frames()
        button("Not now").assertExists()
        visible = true
        frames()
        button("Not now").assertExists()
        rule.onNodeWithTag(PAGE).performTouchInput { up() }
        frames()
        button("Not now").assertExists()
    }

    @Test
    fun signedOutPagesOfAnAccountSiteAreLeftAlone() {
        signedIn = false
        start()
        button("Not now").assertDoesNotExist()
        site = LiveWebSite.Reddit
        url = "https://www.reddit.com/new/"
        frames()
        button("Open Reddit").assertExists()
    }

    @Test
    fun messagesAreNeverCoveredAndOneTapAway() {
        start()
        pass(seconds = 1)
        press("Go to messages")
        assertEquals(1, messagesOpened)
        url = "https://www.instagram.com/direct/inbox/"
        frames()
        rule.mainClock.advanceTimeBy(300)
        frames()
        button("Not now").assertDoesNotExist()
        tapPage()
        assertEquals(2, touches.size)
        assertEquals("reading messages is not an opening", 0, phone.days.opens(LiveWebSite.Instagram))
        url = "https://www.instagram.com/"
        frames()
        button("Not now").assertExists()
    }

    /** Stops the site first, so that only a page that was sent can be open. */
    private fun openAConversation(url: String) {
        start()
        press("Not now")
        button("${site.name} is closed").assertExists()
        this.url = url
        pass(seconds = 1)
        tapPage()
    }

    private fun goTo(url: String) {
        this.url = url
        frames()
        rule.mainClock.advanceTimeBy(300)
        frames()
    }

    @Test
    fun aProfileOpenedFromAConversationOpensAtOnceAndTheNextPageWaits() {
        openAConversation("https://www.instagram.com/direct/t/1789/")
        goTo("https://www.instagram.com/some_potter/")
        button("Instagram is closed").assertDoesNotExist()
        pass(seconds = 2)
        tapPage()
        goTo("https://www.instagram.com/p/DAbc123/")
        goTo("https://www.instagram.com/some_potter/")
        button("Instagram is closed").assertDoesNotExist()
        goTo("https://www.instagram.com/another_potter/")
        button("Instagram is closed").assertExists()
        goTo("https://www.instagram.com/some_potter/")
        button("Instagram is closed").assertExists()
    }

    @Test
    fun aReelFromAConversationOpensAndTheFeedDoesNot() {
        openAConversation("https://www.instagram.com/direct/t/1789/")
        goTo("https://www.instagram.com/reel/DAbc123/")
        button("Instagram is closed").assertDoesNotExist()
        tapPage()
        goTo("https://www.instagram.com/direct/t/1789/")
        listOf("", "?variant=following", "explore/", "reels/").forEach { feed ->
            goTo("https://www.instagram.com/$feed")
            button("Instagram is closed").assertExists()
            goTo("https://www.instagram.com/direct/inbox/")
            button("Instagram is closed").assertDoesNotExist()
        }
    }

    @Test
    fun aLinkInAConversationMayLeadOnToThePageItStandsFor() {
        site = LiveWebSite.Reddit
        url = "https://www.reddit.com/new/"
        openAConversation("https://chat.reddit.com/room/abc")
        goTo("https://www.reddit.com/r/pottery/s/aBcDeF1234")
        goTo("https://www.reddit.com/r/pottery/")
        button("Reddit is closed").assertDoesNotExist()
        goTo("https://www.reddit.com/r/popular/")
        button("Reddit is closed").assertExists()
    }

    @Test
    fun aTabNextToTheOneInViewIsCoveredButDoesNotCount() {
        visible = false
        start()
        button("Not now").assertExists()
        pass(seconds = 20)
        button("Open Instagram").assertIsNotEnabled()
        assertEquals(null, phone.session.showing.value)
        visible = true
        pass(seconds = 7)
        button("Open Instagram").assertIsEnabled()
    }

    @Test
    fun leavingTheAppSavesEverySecond() {
        start()
        goIn()
        pass(seconds = 8)
        assertEquals(0, phone.days.seconds(LiveWebSite.Instagram))
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        assertTrue("${phone.days.seconds(LiveWebSite.Instagram)}", phone.days.seconds(LiveWebSite.Instagram) in 7..9)
    }

    @Test
    fun aRotationKeepsTheStopAndTheSecondsThatPassed() {
        rule.mainClock.autoAdvance = false
        val restoration = StateRestorationTester(rule)
        restoration.setContent(content)
        frames()
        pass(seconds = 4)
        restoration.emulateSavedInstanceStateRestore()
        frames()
        button("Open Instagram").assertIsNotEnabled()
        pass(seconds = 3)
        button("Open Instagram").assertIsEnabled()
    }

    @Test
    fun aPauseLeftForLongStartsOver() {
        start()
        pass(seconds = 7)
        button("Open Instagram").assertIsEnabled()
        visible = false
        frames()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(16))
        phone.letPass(seconds = 16 * 60)
        visible = true
        frames()
        button("Open Instagram").assertIsNotEnabled()
    }

    /** The home screen jumps between tabs: the page is gone at once, and its saved state comes back with it. */
    private fun startInTab(isShown: () -> Boolean) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val tabs = rememberSaveableStateHolder()
            if (isShown()) tabs.SaveableStateProvider("tab") { content() }
        }
        frames()
    }

    @Test
    fun aPauseGoesOnWhereItWasAfterALookAtAnotherTab() {
        var isShown by mutableStateOf(true)
        startInTab { isShown }
        pass(seconds = 4)
        isShown = false
        pass(seconds = 30)
        isShown = true
        frames()
        button("Open Instagram").assertIsNotEnabled()
        pass(seconds = 3)
        button("Open Instagram").assertIsEnabled()
    }

    @Test
    fun aPauseThatWasOverIsNotStillOverHoursLater() {
        var isShown by mutableStateOf(true)
        startInTab { isShown }
        pass(seconds = 7)
        button("Open Instagram").assertIsEnabled()
        isShown = false
        frames()
        ShadowSystemClock.advanceBy(Duration.ofHours(3))
        phone.letPass(seconds = 3 * 3_600)
        isShown = true
        frames()
        button("Open Instagram").assertIsNotEnabled()
        pass(seconds = 7)
        button("Open Instagram").assertIsEnabled()
    }

    @Test
    fun aPauseAnsweredWithNotNowStartsFromZeroNextTime() {
        var isShown by mutableStateOf(true)
        startInTab { isShown }
        pass(seconds = 7)
        // The home screen jumps to another tab at once, while this cover is still fading out.
        button("Not now").performClick()
        isShown = false
        frames()
        pass(seconds = 30)
        isShown = true
        frames()
        button("Instagram is closed").assertExists()
        pass(seconds = 1)
        press("Open Instagram")
        button("Not now").assertExists()
        button("Open Instagram").assertIsNotEnabled()
        pass(seconds = 7)
        button("Open Instagram").assertIsEnabled()
    }

    @Test
    fun anErrorPageIsNotCovered() {
        start()
        button("Not now").assertExists()
        url = null
        pass(seconds = 1)
        button("Not now").assertDoesNotExist()
        tapPage()
        assertEquals("its Try again button can be reached", 2, touches.size)
        url = "https://www.instagram.com/"
        frames()
        button("Not now").assertExists()
    }

    @Test
    fun aScreenReaderStartsAtTheTitleAndHearsNoCountdown() {
        start()
        button("Instagram").assertIsFocused().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        rule
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "A short pause before Instagram opens"))
            .assertExists()
        button("Open Instagram")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ready in a few seconds"))
        val announced = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)
        rule.onNode(announced).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        pass(seconds = 7)
        rule.onNode(announced).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("You can open Instagram now.")),
        )
        button("Open Instagram").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test
    fun suggestionsComeOnlyWithTheirOwnButton() {
        var shown = 0
        onShowSuggestions = { shown++ }
        start()
        goIn()
        report = PageReport(caughtUp = true)
        pass(seconds = 1)
        button("Only suggested posts are left here.").assertExists()
        assertEquals(0, shown)
        press("Show suggested posts")
        assertEquals(1, shown)
        button("Show suggested posts").assertDoesNotExist()
    }

    @Test
    fun theWayOnFromWhatIsHiddenSaysNothingOfLimitsWhenThereAreNone() {
        phone.settings = phone.settings.off()
        onShowSuggestions = {}
        start()
        button("Not now").assertDoesNotExist()
        report = PageReport(caughtUp = true)
        pass(seconds = 1)
        button("Only suggested posts are left here.").assertExists()
        rule.onAllNodesWithText("limit", substring = true, ignoreCase = true).assertCountEquals(0)
        rule.onAllNodesWithText("You've seen", substring = true).assertCountEquals(0)
        press("Stop here")
        assertEquals(1, left)
        pass(seconds = 1)
        press("Open Instagram")
        pass(seconds = 1)
        press("Show suggested posts")
        button("Only suggested posts are left here.").assertDoesNotExist()
    }

    /** Hidden posts stay hidden, and the person can still read and open the last ones that are there. */
    @Test
    fun theWayBackToThePostsShowsNoSuggestions() {
        phone.settings = phone.settings.off()
        var shown = 0
        onShowSuggestions = { shown++ }
        start()
        report = PageReport(postsSeen = 4, caughtUp = true)
        pass(seconds = 1)
        press("Back to the posts")
        button("Only suggested posts are left here.").assertDoesNotExist()
        assertEquals(0, shown)
        assertEquals("the site stays open", 0, left)
        assertEquals(CalmHold.None, holds.last())
        tapPage()
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), touches)
        pass(seconds = 20)
        button("Only suggested posts are left here.").assertDoesNotExist()
        report = PageReport(postsSeen = 6)
        pass(seconds = 1)
        report = PageReport(postsSeen = 6, caughtUp = true)
        pass(seconds = 1)
        button("Only suggested posts are left here.").assertExists()
    }

    @Test
    fun thereIsNoWayBackToPostsThatNeverWere() {
        phone.settings = phone.settings.off()
        onShowSuggestions = {}
        start()
        report = PageReport(caughtUp = true)
        pass(seconds = 1)
        button("Show suggested posts").assertExists()
        button("Back to the posts").assertDoesNotExist()
    }

    /** Without suggestions to show, the big button already says it. */
    @Test
    fun theWayBackIsOfferedOnce() {
        start()
        goIn()
        report = PageReport(postsSeen = 4, caughtUp = true)
        pass(seconds = 1)
        rule.onAllNodesWithText("Back to the posts").assertCountEquals(1)
    }

    /** Showing the posts takes the choice away; the card must not say something else on its way out. */
    @Test
    fun aCardThatFadesOutKeepsItsWords() {
        onShowSuggestions = { onShowSuggestions = null }
        start()
        goIn()
        report = PageReport(caughtUp = true)
        pass(seconds = 1)
        button("Show suggested posts").performClick()
        frames()
        button("Back to the posts").assertDoesNotExist()
        button("Show suggested posts").assertExists()
        rule.mainClock.advanceTimeBy(300)
        frames()
        button("Show suggested posts").assertDoesNotExist()
    }

    @Test
    fun aGateThatGoesAwayLetsGoOfThePage() {
        var isThere by mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent { if (isThere) content() }
        frames()
        assertEquals(CalmHold.Quiet, holds.last())
        isThere = false
        frames()
        assertEquals(CalmHold.None, holds.last())
    }

    @Test
    fun anAnswerInTheTabCountsOnASeparateScreenAndTheOtherWayRound() {
        var isScreenOpen by mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            if (isScreenOpen) Box(Modifier.testTag("screen")) { content() } else Box(Modifier.testTag("tab")) { content() }
        }
        frames()
        goIn()
        isScreenOpen = true
        pass(seconds = 1)
        rule.onNodeWithTag("screen").assertExists()
        button("Not now").assertDoesNotExist()
        seen(posts = 30)
        pass(seconds = 1)
        press("Stop here")
        isScreenOpen = false
        frames()
        rule.onNodeWithTag("tab").assertExists()
        button("Instagram is closed").assertExists()
        assertEquals("it was one opening", 1, phone.days.opens(LiveWebSite.Instagram))
    }
}
