package org.crux.ui.screen.home

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.activity.ComponentDialog
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.route.Route
import org.crux.ui.theme.CruxTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** The store lives as long as the process, so the next test must not find this one's notice in it. */
internal fun forgetInstagramCare(context: Context) =
    InstagramCareStore.get(context).run {
        onPage(url = null, signedIn = true)
        endNow()
    }

/** What taps in a site's sheet do, with the sheet used the way a site's tab uses it. */
class SiteSheetScreenTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val store get() = LiveWebPrivacyStore.get(context)
    private var open by mutableStateOf(true)
    private val opened = mutableListOf<Route>()
    private var editTabs = 0

    /** Every config the page behind the sheet was built with. */
    private val pages = mutableListOf<LiveWebConfig>()

    @Before
    fun freshSession() {
        ShowForNow.reset()
        SiteRuleHealth.reset()
        SiteRulesStore.publish(SiteRulesOverlay.Empty)
        CommunityRulesStore.publish(emptyMap())
        forgetInstagramCare(context)
    }

    @After
    fun leaveNothingBehind() = freshSession()

    private fun show(
        site: LiveWebSite = LiveWebSite.Instagram,
        report: PageReport = PageReport(),
        url: String? = "https://www.instagram.com/some_person/p/abc123/",
    ) {
        rule.setContent {
            CruxTheme(darkTheme = false, dynamicColor = false) {
                val latest = rememberSiteConfig(site)
                var config by remember { mutableStateOf(latest) }
                if (!open) config = latest
                SideEffect { if (pages.lastOrNull() != config) pages += config }
                if (open) {
                    SiteSheet(
                        site = site,
                        report = report,
                        pageUrl = url,
                        onDismiss = { open = false },
                        onOpenRoute = { opened += it },
                        onEditTabs = { editTabs++ },
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private fun settings(site: LiveWebSite = LiveWebSite.Instagram) = store.settings.value.site(site)

    private fun switchRow(
        label: Int,
        site: LiveWebSite = LiveWebSite.Instagram,
    ): SemanticsNodeInteraction =
        rule.onNode(hasContentDescription(context.getString(R.string.site_sheet_switch_on_site, context.getString(label), site.label)) and hasClickAction())

    private fun button(text: String): SemanticsNodeInteraction = rule.onNode(hasText(text) and hasClickAction())

    private fun button(
        text: Int,
        vararg args: Any,
    ): SemanticsNodeInteraction = button(context.getString(text, *args))

    private fun SemanticsNodeInteraction.tap() {
        performScrollTo()
        performClick()
        rule.waitForIdle()
    }

    private fun bigSwitch(): SemanticsNodeInteraction =
        rule.onNode(hasContentDescription(context.getString(R.string.site_sheet_switch_label, "Instagram"), substring = true) and hasClickAction())

    private fun pressBack() {
        rule.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    /** What a finger does first: the sheet takes its whole height before anything in it scrolls. */
    private fun pullUp() {
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)).performSemanticsAction(SemanticsActions.Expand)
        rule.waitForIdle()
    }

    private fun assertSheetSays(sentence: Int) =
        rule.onNode(hasContentDescription(context.getString(sentence), substring = true) and hasClickAction()).assertIsOn()

    private fun assertNotOffered(vararg texts: String) = texts.forEach { rule.onNodeWithText(it).assertDoesNotExist() }

    private val showEverything get() = context.getString(R.string.site_sheet_show_all, SHOW_FOR_NOW_MINUTES)

    private val notice get() = context.getString(R.string.site_sheet_reloads)

    @Test
    fun severalChangesReloadThePageOnceWhenTheSheetCloses() {
        show()
        rule.onNodeWithContentDescription(notice).assertDoesNotExist()
        switchRow(R.string.web_tweak_instagram_reels).assertIsOn().tap()
        switchRow(R.string.web_tweak_instagram_reels).assertIsOff()
        switchRow(R.string.web_tweak_instagram_suggested).tap()
        assertFalse("saved at once", settings().isOn(SiteTweak.InstagramReels))
        assertFalse(settings().isOn(SiteTweak.InstagramSuggested))
        rule.onNodeWithContentDescription(notice).assertExists()
        assertEquals("the page waits", 1, pages.size)

        pressBack()
        assertFalse(open)
        assertEquals("one new page for both changes", 2, pages.size)
        assertFalse(SiteTweak.InstagramReels in pages.last().tweaks)
        assertFalse(SiteTweak.InstagramSuggested in pages.last().tweaks)
    }

    @Test
    fun changingBackReloadsNothing() {
        show()
        switchRow(R.string.web_tweak_instagram_reels).tap()
        switchRow(R.string.web_tweak_instagram_reels).tap()
        rule.onNodeWithContentDescription(notice).assertDoesNotExist()
        pressBack()
        assertEquals(1, pages.size)
    }

    @Test
    fun aPageWhereInstagramWaitsForAnAnswerIsNotSaidToReload() {
        show(url = "https://www.instagram.com/challenge/")
        switchRow(R.string.web_tweak_instagram_reels).tap()
        switchRow(R.string.web_tweak_instagram_reels).assertIsOff()
        rule.onNodeWithContentDescription(notice).assertDoesNotExist()
        rule.onNodeWithContentDescription(context.getString(R.string.site_sheet_starts_later)).assertExists()
    }

    @Test
    fun newerRulesAreSaidToStartOnlyWhereSomethingIsHidden() {
        var hiding by mutableStateOf(true)
        var pageStays by mutableStateOf(false)
        rule.setContent {
            CruxTheme(darkTheme = false, dynamicColor = false) {
                val settings = SiteWebSettings.defaultsFor(LiveWebSite.X).withHiding(hiding)
                val state = siteSheetState(LiveWebSite.X, settings, PageReport(), nowMs = 0L)
                SiteSheetPage(state, SheetRules.BuiltIn, RulesCheck.NewOnes, SiteSheetActions(), pageStays = pageStays)
            }
        }
        rule.onNodeWithText(context.getString(R.string.site_sheet_rules_new)).assertExists()
        rule.runOnIdle { pageStays = true }
        rule.onNodeWithText(context.getString(R.string.site_sheet_rules_new_later)).assertExists()
        rule.runOnIdle { hiding = false }
        rule.onNodeWithText(context.getString(R.string.site_sheet_rules_new_unused)).assertExists()
    }

    @Test
    fun theBigSwitchTurnsEverythingOffAndKeepsTheChoices() {
        show()
        switchRow(R.string.web_tweak_instagram_reels).tap()
        val choices = settings().tweaks
        bigSwitch().assertIsOn().tap()
        bigSwitch().assertIsOff()
        assertFalse(settings().hiding)
        assertEquals(choices, settings().tweaks)
        rule.onNodeWithText(context.getString(R.string.site_sheet_kept_off)).assertExists()
        rule.onNodeWithText(context.getString(R.string.site_sheet_report)).assertDoesNotExist()
        bigSwitch().tap()
        assertTrue(settings().hiding)
        assertEquals(choices, settings().tweaks)
    }

    @Test
    fun showEverythingStartsTheMinutesAndLetsThePageReload() {
        show()
        val earliest = SystemClock.elapsedRealtime()
        button(R.string.site_sheet_show_all, SHOW_FOR_NOW_MINUTES).tap()
        val started = (ShowForNow.on(LiveWebSite.Instagram)?.untilMs ?: 0L) - SHOW_FOR_NOW_MINUTES * 60_000L
        assertTrue("$started", started in earliest..SystemClock.elapsedRealtime())
        assertNull("everything, not only a part", ShowForNow.on(LiveWebSite.Instagram)?.tweaks)
        assertFalse("the page can only show it once the sheet is gone", open)
        assertEquals(2, pages.size)
        assertTrue("nothing saved changed", settings() == SiteWebSettings.defaultsFor(LiveWebSite.Instagram))
    }

    @Test
    fun hideAgainEndsTheMinutes() {
        ShowForNow.start(LiveWebSite.Instagram, SystemClock.elapsedRealtime())
        show()
        bigSwitch().assertIsOff()
        button(R.string.site_sheet_hide_again).tap()
        assertNull(ShowForNow.on(LiveWebSite.Instagram))
        assertFalse(open)
    }

    @Test
    fun theBigSwitchAlsoEndsTheMinutes() {
        ShowForNow.start(LiveWebSite.Instagram, SystemClock.elapsedRealtime())
        show()
        bigSwitch().tap()
        assertNull(ShowForNow.on(LiveWebSite.Instagram))
        assertTrue(settings().hiding)
        bigSwitch().assertIsOn()
    }

    /** The big switch while the sheet says why Crux has stepped back. */
    private fun steppedBackSwitch(): SemanticsNodeInteraction = rule.onNode(hasContentDescription("hides nothing there until", substring = true))

    @Test
    fun nobodyEndsTheRestAfterANoticeWithoutHavingReadOfIt() {
        store.update { all -> all.updateSite(LiveWebSite.Instagram) { it.withHiding(false) } }
        noteInstagramPage(context, "https://www.instagram.com/accounts/scraping_warning/", signedIn = true)
        show()
        rule.onNodeWithText(context.getString(R.string.site_sheet_reset)).assertDoesNotExist()
        rule.onNode(hasContentDescription(context.getString(R.string.site_sheet_off, "Instagram"), substring = true)).assertIsOff().tap()
        assertTrue(settings().hiding)
        assertNotNull("the first tap only brings the notice up", InstagramCareStore.get(context).state.value)
        steppedBackSwitch().assertIsOff().tap()
        assertNull(InstagramCareStore.get(context).state.value)
        bigSwitch().assertIsOn()
    }

    @Test
    fun afterANoticeAboutTheAccountTheBigSwitchBringsCruxBack() {
        noteInstagramPage(context, "https://www.instagram.com/accounts/scraping_warning/", signedIn = true)
        show()
        steppedBackSwitch().assertIsOff()
        assertNotOffered(context.getString(R.string.site_sheet_reset), showEverything)
        bigSwitch().tap()
        assertNull(InstagramCareStore.get(context).state.value)
        bigSwitch().assertIsOn()
        assertFalse("the data switches wait for the person", settings().isOn(SiteTweak.InstagramFeedAdData))
    }

    @Test
    fun resetCanBeTakenBack() {
        store.update { all -> all.updateSite(LiveWebSite.Instagram) { it.withTweak(SiteTweak.InstagramReels, false).withBlockAutoplay(false) } }
        val before = settings()
        show()
        button(R.string.site_sheet_reset).tap()
        assertEquals(SiteWebSettings.defaultsFor(LiveWebSite.Instagram), settings())
        rule.onNodeWithText(context.getString(R.string.site_sheet_reset_done, "Instagram"), useUnmergedTree = true).assertExists()
        button(R.string.site_sheet_undo).tap()
        assertEquals(before, settings())
        rule.onNodeWithText(context.getString(R.string.site_sheet_undo)).assertDoesNotExist()
    }

    @Test
    fun resetIsNotOfferedWhenNothingWasChanged() {
        show()
        rule.onNode(hasText(context.getString(R.string.site_sheet_reset)) and hasClickAction()).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun theReportIsSentWordForWordAsItIsShown() {
        show(report = PageReport(adsHidden = 3))
        button(R.string.site_sheet_report).tap()
        rule.onNode(hasText(context.getString(R.string.site_report_spot_post)) and hasClickAction()).assertIsSelected()
        button(R.string.site_report_spot_between).tap()
        val text =
            siteReportText(
                siteReportInfo(context, LiveWebSite.Instagram, settings(), PageReport(adsHidden = 3), SitePlace.Post, AdSpot.Between),
            )
        rule.onNodeWithText(text.whole).assertExists()
        assertFalse("no name and no address", "some_person" in text.whole || "abc123" in text.whole || "instagram.com" in text.whole)

        button(R.string.site_report_github).tap()
        val issue = shadowOf(rule.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, issue.action)
        val url = issue.data ?: Uri.EMPTY
        assertEquals("github.com", url.host)
        assertEquals(text.title, url.getQueryParameter("title"))
        assertEquals(text.body, url.getQueryParameter("body"))

        button(R.string.site_report_copy).tap()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertEquals(
            text.whole,
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                ?.toString(),
        )
        button(R.string.site_report_copied).assertExists()

        button(R.string.site_report_share).tap()
        val chooser = shadowOf(rule.activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val shared = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals(text.whole, shared?.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun theReportStartsAtItsTopHoweverFarTheSheetWasScrolled() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        pullUp()
        val before = button(R.string.site_sheet_report).performScrollTo().getUnclippedBoundsInRoot()
        button(R.string.site_sheet_report).tap()
        rule.onNodeWithText(context.getString(R.string.site_sheet_report)).assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.site_report_spot_title)).assertIsDisplayed()
        button(R.string.site_report_share).performScrollTo()
        pressBack()
        button(R.string.site_sheet_report).assertIsDisplayed()
        assertEquals("the first page stands where it was left", before, button(R.string.site_sheet_report).getUnclippedBoundsInRoot())
    }

    @Test
    fun backLeadsFromTheReportToTheSheetAndOnlyThenOut() {
        show()
        button(R.string.site_sheet_report).tap()
        button(R.string.site_report_github).assertExists()
        pressBack()
        assertTrue(open)
        bigSwitch().assertExists()
        pressBack()
        assertFalse(open)
    }

    @Test
    fun theLinksLeadOnAfterTheSheetIsGone() {
        show()
        button(R.string.site_sheet_calm).tap()
        assertEquals(listOf<Route>(Route.Settings.Calm), opened)
        assertFalse(open)
    }

    @Test
    fun allSitesOpensAtThisSite() {
        show(site = LiveWebSite.X, url = null)
        button(R.string.site_sheet_all_sites).tap()
        assertEquals(listOf<Route>(Route.Settings.PrivacyTweaks("X")), opened)
    }

    @Test
    fun editTabsMovedInHere() {
        show()
        button(R.string.site_sheet_edit_tabs).tap()
        assertEquals(1, editTabs)
        assertFalse(open)
    }

    @Test
    fun aPausedSwitchSaysSoAndSoDoesTheSheet() {
        SiteRuleHealth.reportPaused(SiteTweak.InstagramReels)
        show()
        val row = context.getString(R.string.site_sheet_switch_on_site, context.getString(R.string.web_tweak_instagram_reels), "Instagram")
        rule.onNode(hasContentDescription("$row. ${context.getString(R.string.site_sheet_paused)}") and hasClickAction()).assertIsOn()
        rule.onNodeWithText(context.getString(R.string.site_sheet_changed, "Instagram")).assertExists()
    }

    @Test
    fun withTheOnlySwitchOffTheSheetOffersNothingToReportOrToShow() {
        store.update { all -> all.updateSite(LiveWebSite.Mastodon) { it.copy(tweaks = emptySet()) } }
        show(site = LiveWebSite.Mastodon, url = null)
        assertSheetSays(R.string.site_sheet_hides_nothing)
        assertNotOffered(context.getString(R.string.site_sheet_report), context.getString(R.string.site_sheet_counts_none), showEverything)
        switchRow(R.string.web_tweak_mastodon_trending, LiveWebSite.Mastodon).tap()
        button(R.string.site_sheet_report).assertExists()
        button(showEverything).assertExists()
    }

    /** Reels by people the person follows stay in the feed, so the sheet names what really goes. */
    @Test
    fun theSheetSaysThatTheReelsTabIsHidden() {
        show()
        rule.onNode(hasContentDescription("Ads, the Reels tab and suggestions are hidden.", substring = true) and hasClickAction()).assertExists()
        store.update { all -> all.updateSite(LiveWebSite.Instagram) { it.copy(tweaks = setOf(SiteTweak.InstagramReels)) } }
        rule.onNode(hasContentDescription("The Reels tab is hidden.", substring = true) and hasClickAction()).assertExists()
        ShowForNow.start(LiveWebSite.Instagram, SystemClock.elapsedRealtime(), setOf(SiteTweak.InstagramReels), minutes = 8)
        rule.onNode(hasContentDescription("Reels are shown for 8 more minutes.", substring = true)).assertExists()
    }

    @Test
    fun aRuleThatAPublishedFixTurnedOffIsNotSaidToHideAnything() {
        SiteRulesStore.publish(SiteRulesOverlay("2026-12-23.1", mapOf(SiteTweak.MastodonTrending to TweakPatch(disable = true))))
        show(site = LiveWebSite.Mastodon, url = null)
        assertSheetSays(R.string.site_sheet_hides_paused)
        rule.onNodeWithText(context.getString(R.string.site_sheet_changed, "Mastodon")).assertExists()
        assertNotOffered(context.getString(R.string.site_sheet_counts_none), showEverything)
        button(R.string.site_sheet_report).assertExists()
    }

    @Test
    fun whatOnlyThePublicListsHideIsNotCalledNothing() {
        CommunityRulesStore.publish(mapOf(LiveWebSite.X to CommunityRules(css = listOf(".made-up-ad"))))
        store.update { all -> all.updateSite(LiveWebSite.X) { it.copy(tweaks = setOf(SiteTweak.XOpenOnFollowing)) } }
        show(site = LiveWebSite.X, url = null)
        assertSheetSays(R.string.site_sheet_hides_lists)
        button(showEverything).assertExists()
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun everythingThatTakesATapIsLargeEnoughForAFinger() {
        show(site = LiveWebSite.X, report = PageReport(adsHidden = 2), url = null)
        button(R.string.site_sheet_switches_all, SiteTweak.forSite(LiveWebSite.X).size + 1).tap()
        assertTargetsAreLargeEnough()
        button(R.string.site_sheet_report).tap()
        assertTargetsAreLargeEnough()
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun largeTextCutsNothingOff() {
        RuntimeEnvironment.setFontScale(2f)
        show(report = PageReport(adsRemoved = 4))
        button(R.string.site_sheet_show_all, SHOW_FOR_NOW_MINUTES).performScrollTo()
        assertTargetsAreLargeEnough()
    }

    private fun assertTargetsAreLargeEnough() {
        val least = with(rule.density) { 48.dp.toPx() } - 1f
        val targets = rule.onAllNodes(hasClickAction() and hasAnyAncestor(hasScrollAction()))
        val count = targets.fetchSemanticsNodes().size
        assertTrue("$count targets", count > 5)
        repeat(count) { index ->
            // What lies outside the view has no size there, so each one is brought into it first.
            val node = targets[index].performScrollTo().fetchSemanticsNode()
            val bounds = node.touchBoundsInRoot
            assertTrue("${node.config} is ${bounds.width} x ${bounds.height} px", bounds.width >= least && bounds.height >= least)
        }
    }
}
