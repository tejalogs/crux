package org.crux.ui.screen.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.crux.data.adblock.BrowserList
import org.crux.R
import org.crux.ui.lock.AppLock
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.picture.savePicture
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Crux's browser as it looks, without a WebView: an invented article stands in for the page. */
class BrowserPicturesTest : ScreenPictureTest() {
    private val story =
        BrowserState(
            pane = BrowserPane.Page,
            address = "https://www.morningpost.example/science/2026/tides",
            title = "Why the tide pools are filling up again",
            visible = true,
        )

    /** 24 December 2026, noon in India. */
    private val listsFrom = 1_798_093_800_000L
    private val lists get() = BrowserList.entries.map { RuntimeEnvironment.getApplication().getString(it.title) }
    private val shield
        get() = ShieldFacts("morningpost.example", Blocking.On, stopped = 23, blocker = BlockerLine.Brave, listsFrom = listsFrom, lists = lists)

    /** Menus and sheets stay shut while the app is locked, which it is until something opens it. */
    @Before
    fun unlock() = AppLock.markUnlockedWithoutPrompt()

    @Composable
    private fun Frame(
        state: BrowserState = story,
        stopped: Int = 23,
    ) = BrowserFrame(state, { stopped }, BrowserBarActions(onReader = {}), onOpenTyped = {}) { Article() }

    @Composable
    private fun WithLargeText(content: @Composable () -> Unit) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f), content = content)
    }

    @Test
    fun page() {
        picture("browser-page") { Frame() }
        assertSays(story.title)
    }

    @Test
    fun pageDark() {
        picture("browser-page-dark", dark = true) { Frame() }
        assertSays(story.title)
    }

    @Test
    fun pageLoading() {
        picture("browser-page-loading") { Frame(story.copy(progress = 35, visible = false), stopped = 0) }
        assertSays(R.string.ux_browser_loading)
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun pageOnASmallPhoneWithLargeText() {
        picture("browser-page-small-large") {
            WithLargeText { Frame(story.copy(address = "https://a-very-long-name.of-a-newspaper.example/x", looksLikeSignIn = true), stopped = 999) }
        }
        assertSays(R.string.ux_browser_sign_in_note)
    }

    @Test
    fun menu() {
        picture("browser-menu") { Frame() }
        rule.onNodeWithContentDescription("More options").performClick()
        assertSays(R.string.ux_browser_reader)
        rule.savePicture("browser-menu")
    }

    @Test
    fun signIn() {
        picture("browser-sign-in") { Frame(story.copy(looksLikeSignIn = true), stopped = 2) }
        assertSays(R.string.ux_browser_sign_in_note)
    }

    @Test
    fun start() {
        picture("browser-start") { Frame(BrowserState()) }
        assertSays(R.string.ux_browser_start_title)
    }

    @Test
    fun startDark() {
        picture("browser-start-dark", dark = true) { Frame(BrowserState()) }
        assertSays(R.string.ux_browser_start_title)
    }

    @Test
    fun startRefused() {
        picture("browser-start-refused") { Frame(BrowserState()) }
        rule.onNodeWithText("Web address").performTextInput("best pasta near me")
        rule.onNodeWithText("Open").performClick()
        assertSays(R.string.ux_browser_start_invalid)
        rule.savePicture("browser-start-refused")
    }

    @Test
    fun notEncrypted() {
        picture("browser-not-encrypted") {
            Frame(story.copy(pane = BrowserPane.NotEncrypted, address = "http://old.example.net/a", link = "http://old.example.net/a"))
        }
        assertSays(R.string.ux_browser_not_encrypted_title, "old.example.net")
    }

    @Test
    fun badCertificateDark() {
        picture("browser-certificate-dark", dark = true) { Frame(story.copy(pane = BrowserPane.BadCertificate, link = story.address)) }
        assertSays(R.string.ux_browser_certificate_title, "morningpost.example")
    }

    @Test
    fun noAnswer() {
        picture("browser-no-answer") { Frame(story.copy(pane = BrowserPane.NoAnswer)) }
        assertSays(R.string.ux_browser_no_answer_title, "morningpost.example")
    }

    @Test
    fun ended() {
        picture("browser-ended") { Frame(story.copy(pane = BrowserPane.Ended)) }
        assertSays(R.string.ux_browser_ended_title)
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun unavailableOnASmallPhoneWithLargeText() {
        picture("browser-unavailable-small-large") { WithLargeText { Frame(story.copy(pane = BrowserPane.Unavailable)) } }
        assertSays(R.string.ux_browser_unavailable_title)
    }

    private fun sheet(
        name: String,
        facts: ShieldFacts,
        dark: Boolean = false,
    ) {
        picture(name, dark) {
            Frame(story.copy(address = "https://${facts.site}/story", blocking = facts.blocking), facts.stopped)
            ShieldSheet(facts, ShieldActions(), onDismiss = {})
        }
        assertSays(facts.site)
        assertSays(
            when (facts.blocking) {
                Blocking.On -> R.string.ux_browser_blocking_on
                Blocking.Off -> R.string.ux_browser_blocking_off
                Blocking.LeftAlone -> R.string.ux_browser_left_alone
            },
        )
    }

    @Test
    fun shieldWithTheFullLists() = sheet("browser-shield-brave", shield)

    @Test
    fun shieldWithTheFullListsDark() = sheet("browser-shield-brave-dark", shield, dark = true)

    @Test
    fun shieldWithTheBuiltInList() = sheet("browser-shield-built-in", shield.copy(stopped = 1, blocker = BlockerLine.BuiltInForNow))

    @Test
    fun shieldWithTheBuiltInListDark() =
        sheet("browser-shield-built-in-dark", shield.copy(stopped = 0, blocker = BlockerLine.BuiltInForNow), dark = true)

    @Test
    fun shieldInABuildWithoutTheEngine() = sheet("browser-shield-no-engine", shield.copy(blocker = BlockerLine.BuiltInForGood))

    @Test
    fun shieldWhileTheListsArrive() = sheet("browser-shield-getting", shield.copy(stopped = 4, blocker = BlockerLine.Getting))

    @Test
    fun shieldTurnedOff() = sheet("browser-shield-off", shield.copy(blocking = Blocking.Off, stopped = 0))

    @Test
    fun shieldOnASiteLeftAlone() = sheet("browser-shield-left-alone", shield.copy(site = "instagram.com", blocking = Blocking.LeftAlone))

    @Test
    fun shieldOnASiteWithALongName() =
        sheet("browser-shield-long-name", shield.copy(site = "a-very-long-name.of-a-newspaper-that-wants-room.example"))

    /** A sheet has a window of its own that does not take the large text over, so its content is drawn alone. */
    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun shieldOnASmallPhoneWithLargeText() {
        picture("browser-shield-small-large") {
            WithLargeText {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxSize()) {
                    ShieldSheetPage(shield.copy(blocker = BlockerLine.BuiltInForNow), ShieldActions(), Modifier.padding(top = 24.dp))
                }
            }
        }
        assertSays(R.string.ux_browser_blocker_built_in)
    }
}

/** A made-up page in a newspaper's own look, which is not Crux's. */
@Composable
private fun Article() {
    val dark = MaterialTheme.colorScheme.background.let { it.red + it.green + it.blue < 1.5f }
    val ink = if (dark) Color(0xFFE8E4DC) else Color(0xFF22201C)
    val paper = if (dark) Color(0xFF16150F) else Color(0xFFFBF8F1)
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().background(paper).padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Text("THE MORNING POST", color = ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 2.sp)
        Text(
            "Why the tide pools are filling up again",
            color = ink,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 29.sp,
            lineHeight = 34.sp,
        )
        Text("By Ada Merrow, 24 December 2026", color = ink.copy(alpha = 0.7f), fontSize = 14.sp)
        Box(
            Modifier
                .fillMaxWidth()
                .height(190.dp)
                .background(Brush.linearGradient(listOf(Color(0xFF2E6F8E), Color(0xFF8FC7B5), Color(0xFFE9D8A6))), RoundedCornerShape(4.dp)),
        )
        listOf(
            "For the first time in nine years, the rocks below the old lighthouse are crowded at low water. Starfish, anemones and small crabs have come back.",
            "Nobody planned it. The harbour moved its gravel barge two bays north, and the water cleared within a season.",
            "\"We counted eleven kinds in one pool,\" says the warden, who has kept a notebook on the shore since she was a girl.",
        ).forEach { Text(it, color = ink, fontFamily = FontFamily.Serif, fontSize = 18.sp, lineHeight = 27.sp) }
    }
}
