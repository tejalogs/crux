package org.crux.ui.screen.crux

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.screen.home.LiveWebPages
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.LocalLiveWebPages
import org.crux.ui.screen.home.calm.CALM_INTRO_VERSION
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.theme.CruxTheme
import org.crux.ui.theme.TEXT_CONTRAST
import org.crux.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What taps in setup really do: what is saved, what is announced, and that no site is opened early. */
class OnboardingScreenTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val calm get() = CalmSettingsStore.get(context).settings.value
    private val web get() = LiveWebPrivacyStore.get(context).settings.value

    @Test
    fun theWholeCardIsACheckbox() {
        val picked = mutableStateListOf(CruxPlatform.Instagram)
        show {
            PlatformsStep(
                picked,
                StarterFeeds(emptyList(), emptySet(), { _, _ -> }, {}),
                onTogglePlatform = { if (it in picked) picked.remove(it) else picked.add(it) },
                onContinue = {},
            )
        }
        val instagram = rule.onNode(hasText("Instagram") and isToggleable() and CHECKBOX)
        instagram.assertIsOn().assertHeightIsAtLeast(48.dp).performClick()
        instagram.assertIsOff()
        rule.onNode(hasText(text(R.string.crux_onboarding_continue)) and hasClickAction()).assertIsNotEnabled()
        rule.onNodeWithText(text(R.string.crux_onboarding_pick_one)).assertExists()
    }

    @Test
    fun pickedCardsStayReadable() {
        val worst = mutableMapOf<Boolean, Double>()
        rule.setContent {
            listOf(false, true).forEach { dark ->
                CruxTheme(darkTheme = dark, dynamicColor = false) {
                    val card = pickedCardColor(isPicked = true)
                    val words = with(MaterialTheme.colorScheme) { listOf(onSurface, onSurfaceVariant, primary) }
                    worst[dark] = words.minOf { contrastRatio(it, card) }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(2, worst.size)
        worst.forEach { (dark, ratio) -> assertTrue("dark=$dark: $ratio", ratio >= TEXT_CONTRAST) }
    }

    @Test
    fun calmSwitchesSaveTheRealSettings() {
        show { CalmStep(CruxPlatform.entries, onFinish = {}, linksPossible = true) }
        assertEquals(CalmSettings(), calm)

        tapSwitch(R.string.calm_rule_pause)
        assertEquals(0, calm.pauseSeconds)
        tapSwitch(R.string.calm_rule_pause)
        assertEquals(CalmSettings().pauseSeconds, calm.pauseSeconds)

        tapSwitch(R.string.crux_onboarding_rule_links)
        assertFalse(web.openLinksInCrux)
        assertFalse(web.openLinksInReader)
        rule.onNodeWithText(text(R.string.crux_onboarding_rule_links_off), useUnmergedTree = true).assertExists()

        tapSwitch(R.string.calm_rule_nights)
        assertTrue(calm.nightPause)
    }

    @Test
    fun aDailyLimitStartsAtNoneAndIsSavedWhenChosen() {
        show { CalmStep(CruxPlatform.entries, onFinish = {}, linksPossible = true) }
        rule.onNode(hasContentDescription(text(R.string.crux_onboarding_limit_none)) and hasClickAction()).performScrollTo().assertIsSelected()
        val sixty = context.resources.getQuantityString(R.plurals.calm_minutes, 60, 60)
        rule.onNode(hasContentDescription(sixty) and hasClickAction()).performScrollTo().performClick().assertIsSelected()
        assertEquals(60, calm.dailyMinutes)
    }

    @Test
    fun skippingKeepsTheRecommendedSettingsAndCountsAsTold() {
        var completed = false
        showSetup(LiveWebPages()) { completed = true }
        rule.onNodeWithText(text(R.string.crux_onboarding_skip_setup)).performClick()
        rule.waitUntil(WAIT_MS) { completed }
        assertEquals(CalmSettings().copy(introSeen = CALM_INTRO_VERSION), calm)
        assertTrue(web.openLinksInCrux)
    }

    @Test
    fun goingThroughSetupOpensNoSiteByItself() {
        val pages = LiveWebPages()
        var saved = emptyList<CruxPlatform>()
        showSetup(pages) { saved = it }
        tap(R.string.crux_onboarding_get_started)
        rule.onNode(hasText("Instagram") and isToggleable()).performScrollTo().performClick()
        tap(R.string.crux_onboarding_continue)
        rule.onNodeWithText(text(R.string.crux_onboarding_signin_subtitle)).assertExists()
        assertTrue("a site was opened before a tap: ${pages.sites()}", pages.sites().isEmpty())
        tap(R.string.crux_onboarding_signin_later)
        tapSwitch(R.string.calm_rule_check)
        tap(R.string.crux_onboarding_finish)
        rule.waitUntil(WAIT_MS) { saved.isNotEmpty() }
        assertTrue(CruxPlatform.Instagram in saved)
        assertTrue(pages.sites().isEmpty())
        assertEquals(CalmSettings(checkInMinutes = 0, introSeen = CALM_INTRO_VERSION), calm)
    }

    /** The other half of the test above: a page does show up in [LiveWebPages] once the person taps. */
    @Test
    fun aTapOnASiteOpensItsSignInPage() {
        val pages = LiveWebPages()
        showSetup(pages) {}
        tap(R.string.crux_onboarding_get_started)
        rule.onNode(hasText("Instagram") and isToggleable()).performScrollTo().performClick()
        tap(R.string.crux_onboarding_continue)
        rule.onNode(hasText("Instagram") and hasClickAction()).performClick()
        rule.waitForIdle()
        assertEquals(setOf(LiveWebSite.Instagram), pages.sites().toSet())
    }

    private fun showSetup(
        pages: LiveWebPages,
        onDone: (List<CruxPlatform>) -> Unit,
    ) = show {
        CompositionLocalProvider(LocalLiveWebPages provides pages) {
            CruxOnboardingScreen(sampleConnections(emptyList(), onboardingCompleted = false, onCompleteOnboarding = onDone))
        }
    }

    private fun show(content: @Composable () -> Unit) =
        rule.setContent { CruxTheme(darkTheme = false, dynamicColor = false, content = content) }

    private fun tap(id: Int) = rule.onNode(hasText(text(id)) and hasClickAction()).performClick().also { rule.waitForIdle() }

    private fun tapSwitch(title: Int) = rule.onNode(hasText(text(title)) and isToggleable()).performScrollTo().performClick()

    private fun text(id: Int) = context.getString(id)

    private companion object {
        const val WAIT_MS = 10_000L
        val CHECKBOX = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)
    }
}
