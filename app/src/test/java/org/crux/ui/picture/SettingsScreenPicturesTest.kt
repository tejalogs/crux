package org.crux.ui.picture

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.screen.home.CommunityRulesStore
import org.crux.ui.screen.home.InstagramCareStore
import org.crux.ui.screen.home.LiveWebPrivacyCounters
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ProtectionLevel
import org.crux.ui.screen.home.ShowForNow
import org.crux.ui.screen.home.SiteRuleHealth
import org.crux.ui.screen.home.SiteRulesOverlay
import org.crux.ui.screen.home.SiteRulesStore
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.calm.DayLog
import org.crux.ui.screen.home.forgetInstagramCare
import org.crux.ui.screen.settings.AboutScreen
import org.crux.ui.screen.settings.AdvancedSettingsScreen
import org.crux.ui.screen.settings.BehaviorScreen
import org.crux.ui.screen.settings.PrivacySettingsScreen
import org.crux.ui.screen.settings.PrivacyTweaksScreen
import org.crux.ui.screen.settings.SettingsScreen
import org.crux.ui.screen.settings.SettingsSearchFocus
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Settings and "Ads and distractions" as they look after some use, and in the states that are easy to forget. */
@Config(qualifiers = PICTURE_TALL_PHONE)
class SettingsScreenPicturesTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun freshSession() {
        ShowForNow.reset()
        SiteRuleHealth.reset()
        SiteRulesStore.publish(SiteRulesOverlay.Empty)
        CommunityRulesStore.publish(emptyMap())
        forgetInstagramCare(context)
        SettingsSearchFocus.clear()
    }

    @After
    fun leaveNothingBehind() = freshSession()

    private fun drawn(
        name: String,
        says: String,
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        picture(name, dark, content = content)
        assertSays(says)
    }

    private fun text(
        id: Int,
        vararg values: Any,
    ) = context.getString(id, *values)

    private fun someUse() {
        val log = DayLog.get(context)
        log.add(LiveWebSite.Instagram) { it.copy(adsRemoved = 84, hidden = 12) }
        log.add(LiveWebSite.X) { it.copy(adsRemoved = 41, hidden = 60) }
        log.add(LiveWebSite.LinkedIn) { it.copy(hidden = 9) }
        log.add(LiveWebSite.Reddit) { it.copy(adsRemoved = 3) }
    }

    /** One site off, one shown for ten minutes, one resting after a notice, one with switches off and Strict. */
    private fun manyStates() {
        someUse()
        val store = LiveWebPrivacyStore.get(context)
        store.update { all ->
            all
                .updateSite(LiveWebSite.LinkedIn) { it.withHiding(false) }
                .updateSite(LiveWebSite.Reddit) { it.withTweak(SiteTweak.RedditTrending, false).withProtection(ProtectionLevel.Strict) }
        }
        ShowForNow.start(LiveWebSite.X, SystemClock.elapsedRealtime())
        InstagramCareStore.get(context).onPage("https://www.instagram.com/accounts/scraping_warning/", signedIn = true)
    }

    private fun largeText() = RuntimeEnvironment.setFontScale(2f)

    @Composable
    private fun Home() = SettingsScreen(navigate = {}, onBack = {})

    @Composable
    private fun Ads(site: LiveWebSite? = null) = PrivacyTweaksScreen(onBack = {}, site = site?.name)

    @Test
    fun homeAfterSomeUse() {
        someUse()
        drawn("home-light", "128") { Home() }
    }

    @Test
    fun homeDarkWithManyStates() {
        manyStates()
        drawn("home-dark", text(R.string.ads_home_off, "LinkedIn"), dark = true) { Home() }
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun homeSmall() {
        someUse()
        drawn("home-small", "128") { Home() }
    }

    @Test
    fun homeLargeText() {
        someUse()
        largeText()
        drawn("home-large", "128") { Home() }
    }

    @Test
    fun homeSearch() {
        drawn("home-search", text(R.string.settings_title)) { Home() }
        rule.onNode(hasSetTextAction()).performTextInput("for you")
        assertSays(R.string.web_tweak_x_hide_for_you)
        rule.savePicture("home-search")
    }

    @Test
    fun siteSwitchesLight() {
        someUse()
        drawn("tweaks-light", "84") { Ads() }
    }

    @Test
    fun siteSwitchesDark() {
        manyStates()
        drawn("tweaks-dark", "Everything is shown for 10 more minutes.", dark = true) { Ads() }
    }

    @Test
    fun instagramOpen() {
        someUse()
        drawn("tweaks-instagram", text(R.string.web_tweak_instagram_reels)) { Ads(LiveWebSite.Instagram) }
    }

    @Test
    fun xOpenDark() {
        someUse()
        drawn("tweaks-x-dark", text(R.string.web_tweak_x_open_on_following), dark = true) { Ads(LiveWebSite.X) }
    }

    @Test
    fun instagramRestingOpen() {
        manyStates()
        drawn("tweaks-instagram-resting", text(R.string.site_sheet_kept_stepped_back)) { Ads(LiveWebSite.Instagram) }
    }

    @Test
    fun linkedInOffOpen() {
        manyStates()
        drawn("tweaks-linkedin-off", text(R.string.site_sheet_kept_off)) { Ads(LiveWebSite.LinkedIn) }
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun redditOpenSmall() {
        manyStates()
        drawn("tweaks-small", text(R.string.ads_strict_own)) { Ads(LiveWebSite.Reddit) }
    }

    @Test
    fun largeTextWithXOpen() {
        manyStates()
        largeText()
        drawn("tweaks-large", text(R.string.web_tweak_mastodon_trending)) { Ads(LiveWebSite.Mastodon) }
    }

    @Test
    fun rulesExplained() {
        drawn("tweaks-rules", text(R.string.ads_rules)) { Ads() }
        rule.onNode(hasText(context.getString(R.string.ads_rules_how))).performScrollTo().performClick()
        assertSays(R.string.ads_rules_how_size)
        rule.savePicture("tweaks-rules")
    }

    @Test
    fun privacyWithNumbers() {
        LiveWebPrivacyCounters.get(context).recordBlockedRequest(LiveWebSite.Reddit)
        LiveWebPrivacyCounters.get(context).recordLinkCleaned("https://example.org/?utm_source=a&utm_medium=b", "https://example.org/")
        drawn("privacy-light", text(R.string.privacy_numbers_title)) { PrivacySettingsScreen(onBack = {}, toTrafficLog = {}, toPrivacyTweaks = {}) }
    }

    @Test
    fun privacyLargeDark() {
        largeText()
        drawn("privacy-large-dark", text(R.string.settings_privacy_app_lock), dark = true) { PrivacySettingsScreen(onBack = {}, toTrafficLog = {}, toPrivacyTweaks = {}) }
    }

    @Test
    fun browsingWithTheBrowserRow() = drawn("browsing-light", text(R.string.ux_links_crux)) { BehaviorScreen(toLinkOpenDefaults = {}, onBack = {}, cruxPossible = true, toBrowser = {}) }

    @Test
    fun about() = drawn("about-light", text(R.string.about_section_credits)) { AboutScreen(onBack = {}, toOpenSourceLicenses = {}, toSiteRules = {}) }

    @Test
    fun aboutLargeDark() {
        largeText()
        drawn("about-large-dark", text(R.string.settings_about_description), dark = true) { AboutScreen(onBack = {}, toOpenSourceLicenses = {}, toSiteRules = {}) }
    }

    @Test
    fun advanced() = drawn("advanced-light", text(R.string.settings_storage_app_log)) { AdvancedSettingsScreen(onBack = {}, navigate = {}) }
}
