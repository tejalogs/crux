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
import kotlin.test.assertTrue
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
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) = assertTrue(picture(name, dark, content = content).length() > 0, name)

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
        drawn("home-light") { Home() }
    }

    @Test
    fun homeDarkWithManyStates() {
        manyStates()
        drawn("home-dark", dark = true) { Home() }
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun homeSmall() {
        someUse()
        drawn("home-small") { Home() }
    }

    @Test
    fun homeLargeText() {
        someUse()
        largeText()
        drawn("home-large") { Home() }
    }

    @Test
    fun homeSearch() {
        drawn("home-search") { Home() }
        rule.onNode(hasSetTextAction()).performTextInput("for you")
        rule.savePicture("home-search")
    }

    @Test
    fun siteSwitchesLight() {
        someUse()
        drawn("tweaks-light") { Ads() }
    }

    @Test
    fun siteSwitchesDark() {
        manyStates()
        drawn("tweaks-dark", dark = true) { Ads() }
    }

    @Test
    fun instagramOpen() {
        someUse()
        drawn("tweaks-instagram") { Ads(LiveWebSite.Instagram) }
    }

    @Test
    fun xOpenDark() {
        someUse()
        drawn("tweaks-x-dark", dark = true) { Ads(LiveWebSite.X) }
    }

    @Test
    fun instagramRestingOpen() {
        manyStates()
        drawn("tweaks-instagram-resting") { Ads(LiveWebSite.Instagram) }
    }

    @Test
    fun linkedInOffOpen() {
        manyStates()
        drawn("tweaks-linkedin-off") { Ads(LiveWebSite.LinkedIn) }
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun redditOpenSmall() {
        manyStates()
        drawn("tweaks-small") { Ads(LiveWebSite.Reddit) }
    }

    @Test
    fun largeTextWithXOpen() {
        manyStates()
        largeText()
        drawn("tweaks-large") { Ads(LiveWebSite.Mastodon) }
    }

    @Test
    fun rulesExplained() {
        drawn("tweaks-rules") { Ads() }
        rule.onNode(hasText(context.getString(R.string.ads_rules_how))).performScrollTo().performClick()
        rule.savePicture("tweaks-rules")
    }

    @Test
    fun privacyWithNumbers() {
        LiveWebPrivacyCounters.get(context).recordBlockedRequest(LiveWebSite.Reddit)
        LiveWebPrivacyCounters.get(context).recordLinkCleaned("https://example.org/?utm_source=a&utm_medium=b", "https://example.org/")
        drawn("privacy-light") { PrivacySettingsScreen(onBack = {}, toTrafficLog = {}, toPrivacyTweaks = {}) }
    }

    @Test
    fun privacyLargeDark() {
        largeText()
        drawn("privacy-large-dark", dark = true) { PrivacySettingsScreen(onBack = {}, toTrafficLog = {}, toPrivacyTweaks = {}) }
    }

    @Test
    fun browsingWithTheBrowserRow() = drawn("browsing-light") { BehaviorScreen(toLinkOpenDefaults = {}, onBack = {}, cruxPossible = true, toBrowser = {}) }

    @Test
    fun about() = drawn("about-light") { AboutScreen(onBack = {}, toOpenSourceLicenses = {}, toSiteRules = {}) }

    @Test
    fun aboutLargeDark() {
        largeText()
        drawn("about-large-dark", dark = true) { AboutScreen(onBack = {}, toOpenSourceLicenses = {}, toSiteRules = {}) }
    }

    @Test
    fun advanced() = drawn("advanced-light") { AdvancedSettingsScreen(onBack = {}, navigate = {}) }
}
