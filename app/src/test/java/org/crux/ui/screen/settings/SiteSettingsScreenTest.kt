package org.crux.ui.screen.settings

import android.content.Context
import android.os.SystemClock
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.route.Route
import org.crux.ui.screen.home.CommunityRulesStore
import org.crux.ui.screen.home.InstagramCareStore
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.ShowForNow
import org.crux.ui.screen.home.SiteRuleHealth
import org.crux.ui.screen.home.SiteRulesOverlay
import org.crux.ui.screen.home.SiteRulesPrefs
import org.crux.ui.screen.home.SiteRulesStore
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.calm.DayLog
import org.crux.ui.screen.home.forgetInstagramCare
import org.crux.ui.screen.home.label
import org.crux.ui.theme.CruxTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** What taps on "Ads and distractions" do, on the real page with the app's own stores. */
class SiteSettingsScreenTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val store get() = LiveWebPrivacyStore.get(context)
    private val routes = mutableListOf<Route>()

    @Before
    fun freshSession() {
        SiteRulesPrefs.get(context).setEnabled(true)
        ShowForNow.reset()
        SiteRuleHealth.reset()
        SiteRulesStore.publish(SiteRulesOverlay.Empty)
        CommunityRulesStore.publish(emptyMap())
        forgetInstagramCare(context)
        SettingsSearchFocus.clear()
    }

    @After
    fun leaveNothingBehind() = freshSession()

    private fun show(site: LiveWebSite? = null) {
        rule.setContent {
            CruxTheme(darkTheme = false, dynamicColor = false) {
                PrivacyTweaksScreen(
                    onBack = {},
                    onOpenRoute = { routes += it },
                    site = site?.name,
                )
            }
        }
        rule.waitForIdle()
    }

    private fun text(
        id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun settings(site: LiveWebSite) = store.settings.value.site(site)

    private fun header(site: LiveWebSite): SemanticsNodeInteraction =
        rule.onNode(hasText(site.label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))

    private fun siteSwitch(site: LiveWebSite): SemanticsNodeInteraction =
        rule.onNode(hasContentDescription(text(R.string.site_sheet_switch_label, site.label)) and hasClickAction())

    private fun switchRow(
        label: Int,
        site: LiveWebSite,
    ): SemanticsNodeInteraction =
        rule.onNode(hasContentDescription(text(R.string.site_sheet_switch_on_site, text(label), site.label), substring = true) and hasClickAction())

    private fun SemanticsNodeInteraction.tap() {
        performScrollTo()
        performClick()
        rule.waitForIdle()
    }

    private fun button(id: Int) = rule.onNode(hasText(text(id)) and hasClickAction())

    @Test
    fun allCardsStartClosedAndOneOpensAndCloses() {
        show()
        rule.onAllNodesWithText(text(R.string.ads_site_more)).assertCountEquals(0)
        header(LiveWebSite.X).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.ads_site_is_closed)))
        header(LiveWebSite.X).tap()
        header(LiveWebSite.X).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.ads_site_is_open)))
        header(LiveWebSite.X).assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
        rule.onAllNodesWithText(text(R.string.ads_site_more)).assertCountEquals(1)
        header(LiveWebSite.X).tap()
        rule.onAllNodesWithText(text(R.string.ads_site_more)).assertCountEquals(0)
    }

    @Test
    fun oneSwitchChangesOnlyItself() {
        show(LiveWebSite.X)
        val before = settings(LiveWebSite.X)
        switchRow(R.string.web_tweak_x_trends, LiveWebSite.X).tap()
        assertEquals(before.withTweak(SiteTweak.XTrends, !before.isOn(SiteTweak.XTrends)), settings(LiveWebSite.X))
    }

    @Test
    fun aSiteTurnedOffKeepsItsSwitchesForLater() {
        show()
        val before = settings(LiveWebSite.Reddit)
        siteSwitch(LiveWebSite.Reddit).assertIsOn()
        siteSwitch(LiveWebSite.Reddit).tap()
        siteSwitch(LiveWebSite.Reddit).assertIsOff()
        header(LiveWebSite.Reddit).assert(hasText(text(R.string.ads_site_off)))
        siteSwitch(LiveWebSite.Reddit).tap()
        assertEquals(before, settings(LiveWebSite.Reddit))
    }

    @Test
    fun turningASiteOnEndsShowForNow() {
        ShowForNow.start(LiveWebSite.X, SystemClock.elapsedRealtime())
        show()
        siteSwitch(LiveWebSite.X).assertIsOff()
        siteSwitch(LiveWebSite.X).tap()
        siteSwitch(LiveWebSite.X).assertIsOn()
        assertNull(ShowForNow.on(LiveWebSite.X))
    }

    @Test
    fun strictOnInstagramSaysItsRiskBeforeItIsChosen() {
        show(LiveWebSite.Instagram)
        rule.onNode(hasText(text(R.string.web_tweaks_strict_account_warning)) and hasText(text(R.string.web_tweaks_strict))).performScrollTo().assertIsDisplayed()
        assertEquals(ProtectionLevel.Standard, settings(LiveWebSite.Instagram).protection)
    }

    @Test
    fun aSiteIsResetAndTheResetUndone() {
        store.update { all -> all.updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XTrends, false).withProtection(ProtectionLevel.Strict) } }
        val mine = settings(LiveWebSite.X)
        show(LiveWebSite.X)
        button(R.string.site_sheet_reset).tap()
        assertEquals(SiteWebSettings.defaultsFor(LiveWebSite.X), settings(LiveWebSite.X))
        button(R.string.site_sheet_undo).tap()
        assertEquals(mine, settings(LiveWebSite.X))
    }

    /** Two resets, one after the other: the card must not bring back what was there before the first. */
    @Test
    fun undoBelongsToTheLastResetOnly() {
        store.update { all -> all.updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XTrends, false) } }
        show(LiveWebSite.X)
        button(R.string.site_sheet_reset).tap()
        switchRow(R.string.web_tweak_x_spaces, LiveWebSite.X).tap()
        val last = settings(LiveWebSite.X)
        button(R.string.ads_reset_all).tap()
        rule.onAllNodesWithText(text(R.string.site_sheet_undo)).assertCountEquals(1)
        button(R.string.site_sheet_undo).tap()
        assertEquals(last, settings(LiveWebSite.X))
    }

    @Test
    fun resetAllKeepsWhatIsNotAboutTheSitesAndCanBeUndone() {
        store.update { all ->
            all.copy(cleanOutgoingLinks = false).updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XTrends, false) }
                .updateSite(LiveWebSite.Mastodon) { it.withHiding(false) }
        }
        val mine = store.settings.value
        show()
        button(R.string.ads_reset_all).tap()
        assertFalse(store.settings.value.cleanOutgoingLinks)
        LiveWebSite.entries.forEach { assertEquals(SiteWebSettings.defaultsFor(it), settings(it)) }
        button(R.string.site_sheet_undo).tap()
        assertEquals(mine, store.settings.value)
    }

    @Test
    fun afterANoticeInstagramIsNotSetBackIntoHiding() {
        InstagramCareStore.get(context).onPage("https://www.instagram.com/accounts/scraping_warning/", signedIn = true)
        store.update { all -> all.updateSite(LiveWebSite.Instagram) { it.withTweak(SiteTweak.InstagramFeedAdData, false) } }
        val mine = settings(LiveWebSite.Instagram)
        show(LiveWebSite.Instagram)
        siteSwitch(LiveWebSite.Instagram).assertIsOff()
        rule.onAllNodesWithText(text(R.string.site_sheet_reset)).assertCountEquals(0)
        assertEquals(mine, settings(LiveWebSite.Instagram))
    }

    @Test
    fun theWeekIsCountedOnTheCard() {
        DayLog.get(context).add(LiveWebSite.X) { it.copy(adsRemoved = it.adsRemoved + 128) }
        show()
        header(LiveWebSite.X).assert(hasText("128 ads hidden in 7 days"))
    }

    /** "Show for 10 minutes" on the Reels page rests one switch; ads and suggestions stay hidden. */
    @Test
    fun oneSwitchThatRestsIsNotEverything() {
        ShowForNow.start(LiveWebSite.Instagram, SystemClock.elapsedRealtime(), setOf(SiteTweak.InstagramReels))
        ShowForNow.start(LiveWebSite.X, SystemClock.elapsedRealtime())
        rule.setContent { Text(adsHomeText()) }
        rule.onNodeWithText(text(R.string.ads_home_shown, LiveWebSite.X.label), substring = true).assertExists()
        rule.onAllNodesWithText(LiveWebSite.Instagram.label, substring = true).assertCountEquals(0)
    }

    @Test
    fun theLastCardsLeadOn() {
        show(LiveWebSite.LinkedIn)
        rule.onNode(hasText(text(R.string.ads_site_privacy, LiveWebSite.LinkedIn.label)) and hasClickAction()).tap()
        button(R.string.site_sheet_calm).tap()
        assertEquals(listOf<Route>(Route.Settings.PrivacyCheckup, Route.Settings.Calm), routes)
    }

    /** Opening the address already gives GitHub the whole text, so the person sees it before. */
    @Test
    fun aReportIsReadBeforeGitHubGetsIt() {
        show(LiveWebSite.X)
        button(R.string.site_sheet_report).tap()
        assertNull(shadowOf(rule.activity).nextStartedActivity)
        rule.onNodeWithText("- Site: X, protection Standard", substring = true).assertExists()
        rule.onNodeWithText(text(R.string.site_report_public)).assertExists()
        rule.onAllNodesWithText("- Page:", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("- On this page", substring = true).assertCountEquals(0)
        button(R.string.site_report_github).tap()
        val sent = shadowOf(rule.activity).nextStartedActivity
        assertTrue(sent.dataString.orEmpty().startsWith("https://github.com/tejalogs/crux/issues/new?title="))
    }

    @Test
    fun theReportLeadsToTheSwitchForNewRules() {
        SiteRulesPrefs.get(context).setEnabled(false)
        show(LiveWebSite.X)
        button(R.string.site_sheet_report).tap()
        button(R.string.site_sheet_rules_settings).tap()
        rule.onAllNodesWithText(text(R.string.site_report_public)).assertCountEquals(0)
        rule.onNode(hasContentDescription(text(R.string.settings_site_fixes), substring = true) and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun anOpenCardStaysOpenWhenThePhoneIsTurned() {
        val turned = StateRestorationTester(rule)
        turned.setContent { CruxTheme(darkTheme = false, dynamicColor = false) { PrivacyTweaksScreen(onBack = {}) } }
        header(LiveWebSite.Mastodon).tap()
        turned.emulateSavedInstanceStateRestore()
        header(LiveWebSite.Mastodon).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.ads_site_is_open)))
    }

    @Test
    fun aSitesOwnCardComesIntoView() {
        show(LiveWebSite.Mastodon)
        header(LiveWebSite.Mastodon).assertIsDisplayed()
        assertTrue(header(LiveWebSite.Mastodon).fetchSemanticsNode().boundsInRoot.top < rule.activity.window.decorView.height / 2)
    }
}

/** Every switch the search offers is a row on the page, and takes the request when it is drawn. */
class SiteSwitchSearchScreenTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun freshSession() {
        ShowForNow.reset()
        forgetInstagramCare(context)
        SettingsSearchFocus.clear()
    }

    /** All switches of the five sites, looked for one after the other on one page. */
    @Test
    fun everySwitchHasItsRow() {
        val entries = adsSearchEntries(context::getString).filter { it.scrollsToRow() }
        assertTrue(entries.size > SITE_SWITCH_IDS.size)
        var asked by mutableStateOf<SettingsSearchEntry?>(null)
        rule.setContent {
            CruxTheme(darkTheme = false, dynamicColor = false) {
                asked?.let { entry ->
                    // A fresh page for each, as when a result is tapped.
                    key(entry.id) { PrivacyTweaksScreen(onBack = {}, site = (entry.route as Route.Settings.PrivacyTweaks).site) }
                }
            }
        }
        entries.forEach { entry ->
            rule.runOnIdle {
                SettingsSearchFocus.request(entry.id)
                asked = entry
            }
            rule.waitForIdle()
            assertNull("no row took ${entry.id}", SettingsSearchFocus.pendingId())
        }
    }
}
