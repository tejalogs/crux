package org.crux.ui.screen.home

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.PICTURE_TALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.picture.savePicture
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val INSTAGRAM_FEED = "https://www.instagram.com/?variant=following"
private const val X_POST = "https://x.com/someone/status/1234567890"

/** A site's sheet as it opens on a phone, in every state it can be in. */
class SiteSheetPicturesTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val busyPage = PageReport(adsRemoved = 7, adsHidden = 5, extrasHidden = 9, swipesStopped = 3)

    @Before
    fun freshSession() {
        ShowForNow.reset()
        SiteRuleHealth.reset()
        forgetInstagramCare(context)
        SiteRulesStore.publish(SiteRulesOverlay("2026-12-23.1", emptyMap()))
    }

    @After
    fun leaveNothingBehind() {
        ShowForNow.reset()
        SiteRuleHealth.reset()
        forgetInstagramCare(context)
        SiteRulesStore.publish(SiteRulesOverlay.Empty)
    }

    private fun sheet(
        name: String,
        site: LiveWebSite = LiveWebSite.Instagram,
        report: PageReport = busyPage,
        url: String = INSTAGRAM_FEED,
        dark: Boolean = false,
    ) {
        picture(name, dark) { Sheet(site, report, url) }
        assertSays(site.label)
    }

    @Composable
    private fun Sheet(
        site: LiveWebSite,
        report: PageReport,
        url: String,
    ) = SiteSheet(site = site, report = report, pageUrl = url, onDismiss = {}, onOpenRoute = {}, onEditTabs = {})

    private fun change(
        site: LiveWebSite,
        transform: (SiteWebSettings) -> SiteWebSettings,
    ) = LiveWebPrivacyStore.get(context).update { all -> all.updateSite(site, transform) }

    @Test
    fun instagram() {
        sheet("sheet-instagram")
        assertSays(R.string.site_sheet_hides_three, "Ads", "the Reels tab", "suggestions")
    }

    @Test
    fun instagramDark() {
        sheet("sheet-instagram-dark", dark = true)
        assertSays(R.string.site_sheet_counts_title)
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun instagramOnASmallPhone() {
        sheet("sheet-instagram-small")
        assertSays(R.string.site_sheet_hides_three, "Ads", "the Reels tab", "suggestions")
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun instagramOnASmallPhoneWithLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        sheet("sheet-instagram-small-large-text")
        assertSays(R.string.site_sheet_hides_three, "Ads", "the Reels tab", "suggestions")
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun theWholeInstagramSheet() {
        SiteRuleHealth.reportPaused(SiteTweak.InstagramReels)
        whole("sheet-instagram-whole")
        assertSays(R.string.site_sheet_paused)
        tap(R.string.site_sheet_explain)
        tap(context.getString(R.string.site_sheet_switches_all, SiteTweak.forSite(LiveWebSite.Instagram).size + 1))
        rule.savePicture("sheet-instagram-whole-explained")
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun theWholeXSheet() {
        whole("sheet-x-whole", LiveWebSite.X, busyPage.copy(requestsStopped = 4, swipesStopped = 0), dark = true)
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun theWholeLinkedInSheet() {
        whole("sheet-linkedin-whole", LiveWebSite.LinkedIn, PageReport(adsHidden = 4, extrasHidden = 2))
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun theWholeRedditSheet() {
        whole("sheet-reddit-whole", LiveWebSite.Reddit, PageReport(adsHidden = 1, extrasHidden = 1, requestsStopped = 1), dark = true)
    }

    @Test
    fun everySwitchPaused() {
        SiteRuleHealth.reportPaused(SiteTweak.MastodonTrending)
        sheet("sheet-mastodon-paused", site = LiveWebSite.Mastodon, report = PageReport(), url = "https://mastodon.social/home")
        assertSays(R.string.site_sheet_hides_paused)
    }

    @Test
    fun everySwitchOff() {
        change(LiveWebSite.X) { it.copy(tweaks = emptySet()) }
        sheet("sheet-x-switches-off", site = LiveWebSite.X, report = PageReport(), url = X_POST)
        assertSays(R.string.site_sheet_hides_nothing)
    }

    /** The first page as high as it gets, without the sheet's own half height. */
    private fun whole(
        name: String,
        site: LiveWebSite = LiveWebSite.Instagram,
        report: PageReport = busyPage,
        dark: Boolean = false,
    ) {
        picture(name, dark) { WholePage(site, report) }
        assertSays(R.string.site_sheet_report)
        assertSays(R.string.site_sheet_all_sites)
    }

    @Composable
    private fun WholePage(
        site: LiveWebSite,
        report: PageReport,
    ) {
        val settings = LiveWebPrivacyStore.get(context).settings.collectAsState()
        val state = siteSheetState(site, settings.value.site(site), report, nowMs = 0L, paused = SiteRuleHealth.paused.value[site].orEmpty())
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            SiteSheetPage(
                state = state,
                rules = rememberSheetRules(),
                check = RulesCheck.Idle,
                actions = SiteSheetActions(onEditTabs = {}),
                modifier = Modifier.padding(16.dp),
            )
        }
    }

    @Test
    fun nothingHiddenYet() {
        sheet("sheet-x-nothing-yet", site = LiveWebSite.X, report = PageReport(), url = X_POST)
        assertSays(R.string.site_sheet_counts_none)
    }

    @Test
    fun turnedOff() {
        change(LiveWebSite.Instagram) { it.withHiding(false) }
        sheet("sheet-instagram-off", report = PageReport())
        assertSays(R.string.site_sheet_off, "Instagram")
    }

    @Test
    fun afterANoticeAboutTheAccount() {
        noteInstagramPage(context, "https://www.instagram.com/accounts/scraping_warning/", signedIn = true)
        sheet("sheet-instagram-stepped-back", report = PageReport())
        assertSays(R.string.site_sheet_kept_stepped_back)
    }

    @Test
    fun shownForNow() {
        ShowForNow.start(LiveWebSite.X, SystemClock.elapsedRealtime(), minutes = 7)
        sheet("sheet-x-shown-for-now", site = LiveWebSite.X, report = PageReport(), url = X_POST)
        assertSays("7 more minutes")
    }

    @Test
    fun onlyReelsShown() {
        ShowForNow.start(LiveWebSite.Instagram, SystemClock.elapsedRealtime(), setOf(SiteTweak.InstagramReels), minutes = 8)
        sheet("sheet-instagram-reels-shown", dark = true)
        assertSays("Reels are shown for 8 more minutes.")
    }

    @Test
    fun afterAChange() {
        sheet("sheet-instagram-before-change")
        LiveWebPrivacyStore.get(context).update { it.updateSite(LiveWebSite.Instagram) { settings -> settings.withHiding(false) } }
        assertSays(R.string.site_sheet_off, "Instagram")
        rule.savePicture("sheet-instagram-after-change")
    }

    @Test
    fun theReport() {
        sheet("sheet-instagram-before-report")
        tap(R.string.site_sheet_report)
        assertSays(R.string.site_report_public)
        rule.savePicture("sheet-report-instagram")
        tap(R.string.site_report_copy)
        rule.savePicture("sheet-report-instagram-copied")
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun theReportWithLargeTextOnASmallPhone() {
        RuntimeEnvironment.setFontScale(2f)
        sheet("sheet-instagram-large-text-before-report")
        tap(R.string.site_sheet_report)
        assertSays(R.string.site_report_public)
        rule.savePicture("sheet-report-large-text")
        rule.onNodeWithText(context.getString(R.string.site_report_share)).performScrollTo()
        rule.savePicture("sheet-report-large-text-end")
    }

    @Test
    fun theReportInTheDark() {
        sheet("sheet-x-before-report", site = LiveWebSite.X, url = X_POST, dark = true)
        tap(R.string.site_sheet_report)
        assertSays(R.string.site_report_public)
        rule.savePicture("sheet-report-x-dark")
    }

    @Test
    @Config(qualifiers = "w840dp-h500dp-xhdpi")
    fun lyingDown() {
        sheet("sheet-instagram-landscape")
        assertSays(R.string.site_sheet_hides_three, "Ads", "the Reels tab", "suggestions")
    }

    private fun tap(text: Int) = tap(context.getString(text))

    private fun tap(text: String) {
        val button = rule.onAllNodes(hasText(text) and hasClickAction()).onFirst()
        if (rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty()) button.performScrollTo()
        button.performClick()
        rule.waitForIdle()
    }
}
