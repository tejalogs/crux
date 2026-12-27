package org.crux.ui.picture

import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.data.model.appearance.GlobalAppearance
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.ShowForNow
import org.crux.ui.screen.home.SiteRuleHealth
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.screen.home.calm.DayLog
import org.crux.ui.screen.settings.CalmPageState
import org.crux.ui.screen.settings.CalmSettingsScreen
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** High enough for the whole Calm page. */
private const val WHOLE_PAGE = "w412dp-h4600dp-xhdpi"
private const val WHOLE_PAGE_LARGE_TEXT = "w360dp-h9000dp-mdpi"

/** The Calm page in Settings, in every state worth a look. */
class CalmPagePicturesTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun freshSession() {
        ShowForNow.reset()
        SiteRuleHealth.reset()
    }

    @After
    fun leaveNothingBehind() = freshSession()

    private fun page(
        name: String,
        dark: Boolean = false,
        appearance: GlobalAppearance = GlobalAppearance(),
    ) {
        picture(name, dark, appearance) { CalmSettingsScreen(onBack = {}) }
        assertSays(R.string.calm_page_intro)
    }

    private fun aDay() {
        val log = DayLog.get(context)
        log.add(LiveWebSite.Instagram) { it.copy(seconds = 25 * 60 + 12, opens = 3) }
        log.add(LiveWebSite.X) { it.copy(seconds = 14 * 60, opens = 2) }
        log.add(LiveWebSite.LinkedIn) { it.copy(seconds = 40, opens = 1) }
    }

    private fun tap(spoken: String) {
        rule.onNode(hasContentDescription(spoken) and hasClickAction()).performScrollTo().performClick()
        rule.waitForIdle()
    }

    private fun why(title: Int) = tap(context.getString(R.string.calm_why_spoken, context.getString(title)))

    @Test
    fun asItOpens() {
        page("calm-page")
    }

    @Test
    @Config(qualifiers = WHOLE_PAGE)
    fun theWholePage() {
        aDay()
        page("calm-page-whole")
        assertSays(R.string.calm_page_off)
    }

    @Test
    @Config(qualifiers = WHOLE_PAGE)
    fun theWholePageDarkWithReasonsOpenAndNightsOn() {
        aDay()
        CalmSettingsStore.get(context).update { it.copy(nightPause = true, nightStartMinute = 22 * 60 + 30, dailyMinutes = 60) }
        page("calm-page-whole-dark", dark = true)
        why(R.string.calm_rule_reels)
        why(R.string.calm_rule_pause)
        why(R.string.calm_rule_trends)
        assertSays(R.string.calm_nights_from)
        rule.savePicture("calm-page-whole-dark")
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun onASmallPhone() {
        page("calm-page-small")
    }

    @Test
    @Config(qualifiers = WHOLE_PAGE_LARGE_TEXT)
    fun withLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        aDay()
        CalmSettingsStore.get(context).update { it.copy(nightPause = true) }
        page("calm-page-large-text")
        why(R.string.calm_rule_reels)
        rule.savePicture("calm-page-large-text")
    }

    @Test
    @Config(qualifiers = WHOLE_PAGE)
    fun everythingOff() {
        val web = LiveWebPrivacyStore.get(context)
        val calm = CalmSettingsStore.get(context)
        val off = CalmPageState.of(web.settings.value, CalmSettings(), grayscale = false, paperTint = false).allOff()
        web.update { off.applyTo(it) }
        calm.update { off.applyTo(it) }
        page("calm-page-all-off")
        assertSays(R.string.calm_page_off_now)
    }

    /** One site turned off, one shown for a few minutes, one switch resting, and a mixed rule. */
    @Test
    @Config(qualifiers = WHOLE_PAGE)
    fun whenSitesHideNothing() {
        LiveWebPrivacyStore.get(context).update { all ->
            all
                .updateSite(LiveWebSite.Reddit) { it.withHiding(false) }
                .updateSite(LiveWebSite.X) { it.withTweak(SiteTweak.XDiscoverMore, false) }
                .updateSite(LiveWebSite.LinkedIn) { it.withTweak(SiteTweak.LinkedInSuggested, false) }
        }
        ShowForNow.start(LiveWebSite.X, SystemClock.elapsedRealtime())
        ShowForNow.start(LiveWebSite.Instagram, SystemClock.elapsedRealtime(), setOf(SiteTweak.InstagramReels))
        SiteRuleHealth.reportPaused(SiteTweak.LinkedInNews)
        page("calm-page-sites-off")
        assertSays(R.string.site_sheet_off, "Reddit")
    }

    private fun askForTheNight(name: String) {
        CalmSettingsStore.get(context).update { it.copy(nightPause = true, nightStartMinute = 22 * 60 + 30) }
        page(name)
        rule
            .onNode(hasContentDescription(context.getString(R.string.calm_nights_from_title), substring = true) and hasClickAction())
            .performScrollTo()
            .performClick()
        assertSays(R.string.calm_nights_from_title)
        rule.savePicture(name)
    }

    @Test
    fun theTimePicker() {
        askForTheNight("calm-page-time")
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun theTimePickerOnASmallPhone() {
        askForTheNight("calm-page-time-small")
    }

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun theTimePickerWithLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        askForTheNight("calm-page-time-large-text")
    }

    @Test
    fun theQuestionBeforeClearing() {
        aDay()
        page("calm-page-clear")
        rule
            .onNode(hasText(context.getString(R.string.calm_clear_counts), substring = true) and hasClickAction())
            .performScrollTo()
            .performClick()
        assertSays(R.string.calm_clear_counts_ask_text)
        rule.savePicture("calm-page-clear")
    }

    @Test
    fun theEndOfThePageAfterTurningAllOff() {
        page("calm-page-end")
        rule
            .onNode(hasText(context.getString(R.string.calm_page_off), substring = true) and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertSays(R.string.calm_page_off_now)
        rule.onNode(hasText(context.getString(R.string.calm_page_sources), substring = true) and hasClickAction()).performScrollTo()
        rule.savePicture("calm-page-end")
    }
}
