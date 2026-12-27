package org.crux.ui.screen.settings

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.R
import org.crux.data.model.appearance.AppearancePatch
import org.crux.data.model.appearance.GlobalAppearance
import org.crux.data.model.appearance.toGlobalAppearance
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.model.takeSuccess
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.route.Route
import org.crux.ui.screen.home.InstagramCareStore
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ShowForNow
import org.crux.ui.screen.home.SiteRuleHealth
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.calm.CalmCounts
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.screen.home.calm.DayLog
import org.crux.ui.screen.home.calm.LimitAsk
import org.crux.ui.screen.home.calm.SavedCalmMemory
import org.crux.ui.theme.CruxTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** What taps on the Calm page change, what it reads out, and that every search result finds its row. */
class CalmSettingsScreenTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val webStore get() = LiveWebPrivacyStore.get(context)
    private val calmStore get() = CalmSettingsStore.get(context)
    private val opened = mutableListOf<Route>()
    private var look by mutableStateOf(GlobalAppearance())
    private val restoration by lazy { StateRestorationTester(rule) }

    @Before
    fun freshSession() {
        ShowForNow.reset()
        SiteRuleHealth.reset()
        SettingsSearchFocus.clear()
    }

    @After
    fun leaveNothingBehind() = freshSession()

    /** The page with the look taken from the saved settings, as in the app. */
    private fun show() {
        restoration.setContent {
            val saved by producePresenter { appearancePresenter() }
            look = (saved.appearance.takeSuccess() ?: AppearancePatch.EMPTY).toGlobalAppearance()
            CompositionLocalProvider(LocalGlobalAppearance provides look) {
                CruxTheme(darkTheme = false, dynamicColor = false) { CalmSettingsScreen(onBack = {}, onOpenRoute = { opened += it }) }
            }
        }
        rule.waitForIdle()
    }

    private fun isOn(tweak: SiteTweak) = webStore.settings.value.site(tweak.site).isOn(tweak)

    private fun string(
        id: Int,
        vararg args: Any,
    ) = if (args.isEmpty()) context.getString(id) else context.getString(id, *args)

    /** The rule's own switch: what it reads out starts with its name. */
    private fun switchOf(title: Int): SemanticsNodeInteraction {
        val name = string(title)
        return rule.onNode(
            SemanticsMatcher("switch \"$name\"") { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.Switch &&
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("$name. ") } == true
            },
        )
    }

    private fun chip(
        title: Int,
        choice: String,
    ): SemanticsNodeInteraction = rule.onNode(hasContentDescription(string(R.string.calm_rule_on_site, string(title), choice)) and hasClickAction())

    private fun button(title: Int): SemanticsNodeInteraction = rule.onNode(hasText(string(title)) and hasClickAction())

    private fun SemanticsNodeInteraction.tap() {
        performScrollTo()
        performClick()
        rule.waitForIdle()
    }

    /** For what is saved to a file first: the main thread must run for it to come back. */
    private fun waitFor(condition: () -> Boolean) =
        rule.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            condition()
        }

    private fun SemanticsNodeInteraction.stateText(): String? = fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    /** The row above the rules about a site that hides nothing. */
    private fun noteOf(
        site: String,
        note: Int,
        sentence: String,
    ): SemanticsNodeInteraction = rule.onNode(hasText(site) and hasText(string(note, sentence)) and hasClickAction())

    @Test
    fun aRulesSwitchChangesTheSitesOwnSwitch() {
        show()
        switchOf(R.string.calm_rule_reels).assertIsOn().tap()
        switchOf(R.string.calm_rule_reels).assertIsOff()
        assertFalse(isOn(SiteTweak.InstagramReels))
        switchOf(R.string.calm_rule_reels).tap()
        assertTrue(isOn(SiteTweak.InstagramReels))
    }

    @Test
    fun aChipChangesOneSiteAndTheSwitchSaysOnHowMany() {
        show()
        chip(R.string.calm_rule_trends, "Reddit").assertIsSelected().tap()
        chip(R.string.calm_rule_trends, "Reddit").assertIsNotSelected()
        assertFalse(isOn(SiteTweak.RedditTrending))
        assertTrue(isOn(SiteTweak.XTrends) && isOn(SiteTweak.LinkedInNews) && isOn(SiteTweak.MastodonTrending))
        switchOf(R.string.calm_rule_trends).assertIsOn()
        assertEquals(string(R.string.calm_rule_on_some_sites, 3, 4), switchOf(R.string.calm_rule_trends).stateText())
        chip(R.string.calm_rule_trends, "Reddit").tap()
        assertNull("simply on again", switchOf(R.string.calm_rule_trends).stateText())
    }

    @Test
    fun aSiteWithOneOfTwoSwitchesSaysPartly() {
        webStore.update { all -> all.updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XDiscoverMore, false) } }
        show()
        chip(R.string.web_tweak_instagram_suggested, string(R.string.calm_rule_site_partly, "X")).assertIsSelected()
    }

    @Test
    fun aNumberIsChosenWithOneTap() {
        show()
        chip(R.string.calm_rule_pause, "6 seconds").assertIsSelected()
        chip(R.string.calm_rule_pause, "10 seconds").tap()
        assertEquals(10, calmStore.settings.value.pauseSeconds)
        chip(R.string.calm_rule_pause, "6 seconds").assertIsNotSelected()
        chip(R.string.calm_rule_limit, string(R.string.calm_choice_off)).assertIsSelected()
        chip(R.string.calm_rule_limit, "60 minutes").tap()
        assertEquals(60, calmStore.settings.value.dailyMinutes)
        val role = chip(R.string.calm_rule_limit, "60 minutes").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role)
        assertEquals("one of a few", Role.RadioButton, role)
    }

    @Test
    fun theReasonOpensAndSaysWhoseItIs() {
        show()
        val why = rule.onNode(hasContentDescription(string(R.string.calm_why_spoken, string(R.string.calm_rule_pause))) and hasClickAction())
        val reason = hasText(string(R.string.calm_why_pause))
        rule.onNode(reason).assertDoesNotExist()
        assertEquals(string(R.string.ads_site_is_closed), why.stateText())
        why.tap()
        rule.onNode(reason).assertExists()
        assertEquals(string(R.string.ads_site_is_open), why.stateText())
        assertEquals("the reason is no tap on the rule", 6, calmStore.settings.value.pauseSeconds)
        why.tap()
        rule.onNode(reason).assertDoesNotExist()
    }

    @Test
    fun allOffAndBack() {
        webStore.update { all -> all.updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XTrends, false) } }
        calmStore.update { it.copy(dailyMinutes = 60, introSeen = 1) }
        show()
        switchOf(R.string.crux_grayscale_title).tap()
        waitFor { look.grayscale }
        val web = webStore.settings.value
        val calm = calmStore.settings.value

        button(R.string.calm_page_off).tap()
        waitFor { !look.grayscale }
        assertTrue(calmStore.settings.value.allOff)
        assertFalse(isOn(SiteTweak.InstagramReels))
        assertTrue("ads are not this page's business", isOn(SiteTweak.InstagramAds))
        button(R.string.calm_page_off).assertIsNotEnabled()

        restoration.emulateSavedInstanceStateRestore()
        button(R.string.site_sheet_undo).tap()
        waitFor { look.grayscale }
        assertEquals(web, webStore.settings.value)
        assertEquals(calm, calmStore.settings.value)
        rule.onNode(hasText(string(R.string.site_sheet_undo))).assertDoesNotExist()
    }

    @Test
    fun recommendedKeepsThePersonsOwnLimit() {
        calmStore.update { CalmSettings(pauseSeconds = 0, dailyMinutes = 30) }
        webStore.update { it.withCalmRule(CalmSiteRule.Reels, on = false) }
        show()
        button(R.string.calm_page_recommended).tap()
        assertEquals(6, calmStore.settings.value.pauseSeconds)
        assertEquals(30, calmStore.settings.value.dailyMinutes)
        assertTrue(isOn(SiteTweak.InstagramReels))
        button(R.string.calm_page_recommended).assertIsNotEnabled()
        rule.onNode(hasText(string(R.string.site_sheet_undo))).assertExists()
    }

    @Test
    fun undoIsGoneOnceSomethingElseWasChanged() {
        show()
        button(R.string.calm_page_off).tap()
        chip(R.string.calm_rule_check, "10 minutes").tap()
        rule.onNode(hasText(string(R.string.site_sheet_undo))).assertDoesNotExist()
        button(R.string.calm_page_off).tap()
        assertEquals("the button works again", 0, calmStore.settings.value.checkInMinutes)
    }

    @Test
    fun countsAreClearedOnlyAfterTheQuestion() {
        DayLog.get(context).add(LiveWebSite.X) { it.copy(seconds = 600) }
        val putOff = CalmCounts(limitAsk = LimitAsk(day = "2026-12-25", atSeconds = 2700))
        SavedCalmMemory.of(context).write(putOff)
        show()
        rule.onNode(hasText("10 minutes")).assertExists()
        button(R.string.calm_clear_counts).tap()
        button(R.string.calm_time_cancel).performClick()
        rule.waitForIdle()
        assertEquals(600, DayLog.get(context).today(LiveWebSite.X).seconds)
        assertEquals(putOff, SavedCalmMemory.of(context).read())
        button(R.string.calm_clear_counts).tap()
        button(R.string.calm_clear_counts_confirm).performClick()
        rule.waitForIdle()
        assertTrue(DayLog.get(context).days.value.isEmpty())
        assertEquals("a limit that was put off starts over too", CalmCounts(), SavedCalmMemory.of(context).read())
        button(R.string.calm_clear_counts).assertIsNotEnabled()
        rule.onNode(hasText(string(R.string.calm_today_none))).assertExists()
    }

    @Test
    fun theHoursShowOnceTheNightIsOnAndTheDialogSetsThem() {
        show()
        val from = hasContentDescription(string(R.string.calm_nights_from_title), substring = true) and hasClickAction()
        rule.onNode(from).assertDoesNotExist()
        switchOf(R.string.calm_rule_nights).assertIsOff().tap()
        assertTrue(calmStore.settings.value.nightPause)
        rule.onNode(from).tap()
        button(R.string.calm_time_set).performClick()
        rule.waitForIdle()
        assertEquals("set without a change", CalmSettings(nightPause = true), calmStore.settings.value)
        calmStore.update { it.copy(nightStartMinute = it.nightEndMinute) }
        rule.waitForIdle()
        rule.onNode(hasText(string(R.string.calm_nights_same))).assertExists()
    }

    @Test
    fun aSiteThatHidesNothingSaysSoAndLeadsToItsCard() {
        webStore.update { all -> all.updateSite(LiveWebSite.Reddit) { it.withHiding(false) } }
        ShowForNow.start(LiveWebSite.Instagram, SystemClock.elapsedRealtime(), setOf(SiteTweak.InstagramReels))
        show()
        val reels = switchOf(R.string.calm_rule_reels).assertIsOn().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        assertTrue(reels, reels.endsWith(string(R.string.site_sheet_resting)))
        noteOf("Reddit", R.string.calm_page_site_off, string(R.string.site_sheet_off, "Reddit")).tap()
        assertEquals(listOf<Route>(Route.Settings.PrivacyTweaks("Reddit")), opened)
    }

    @Test
    fun afterANoticeTheRulesOfInstagramSayThatTheyRest() {
        InstagramCareStore.get(context).onPage("https://www.instagram.com/accounts/scraping_warning/", signedIn = true)
        show()
        val shows = string(R.string.calm_rule_site_shows)
        listOf(R.string.calm_rule_reels, R.string.site_sheet_tap_to_play).forEach { title ->
            val spoken = switchOf(title).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
            assertTrue(spoken, spoken.endsWith(shows))
        }
        rule.onNode(hasText("Instagram") and hasText("until", substring = true) and hasClickAction()).assertExists()
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun everySearchResultFindsItsRow() {
        val ids = CALM_ROW_IDS
        var round by mutableStateOf(0)
        rule.setContent {
            CruxTheme(darkTheme = false, dynamicColor = false) {
                key(round) { CalmSettingsScreen(onBack = {}) }
            }
        }
        ids.forEach { id ->
            SettingsSearchFocus.request(id)
            round++
            rule.waitForIdle()
            assertNull("no row takes \"$id\"", SettingsSearchFocus.pendingId())
        }
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun aResultFarDownIsScrolledTo() {
        SettingsSearchFocus.request(CalmLookRule.Grayscale.id)
        show()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        switchOf(R.string.crux_grayscale_title).assertIsDisplayed()
    }

    @Test
    fun everyGroupHasAHeading() {
        show()
        CalmSection.entries.forEach { rule.onNode(hasText(string(it.titleRes)) and isHeading()).assertExists() }
    }

    @Test
    @Config(qualifiers = "w360dp-h6000dp-xhdpi")
    fun everythingToTapIsBigEnough() {
        calmStore.update { it.copy(nightPause = true) }
        show()
        val density = context.resources.displayMetrics.density
        val nodes = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("found the controls: ${nodes.size}", nodes.size > 60)
        nodes.forEach { node ->
            val height = (node.touchBoundsInRoot.height / density).dp
            val width = (node.touchBoundsInRoot.width / density).dp
            val name = node.config.getOrNull(SemanticsProperties.ContentDescription) ?: node.config.getOrNull(SemanticsProperties.Text)
            assertTrue("$name is $width by $height", height >= 47.9.dp && width >= 47.9.dp)
        }
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun largeTextKeepsEveryControl() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        switchOf(R.string.calm_rule_reels).tap()
        assertFalse(isOn(SiteTweak.InstagramReels))
        chip(R.string.calm_rule_check, "30 minutes").tap()
        assertEquals(30, calmStore.settings.value.checkInMinutes)
    }
}
