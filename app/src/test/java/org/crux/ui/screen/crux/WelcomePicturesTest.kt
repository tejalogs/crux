package org.crux.ui.screen.crux

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.crux.R
import org.crux.rss.CuratedRssDirectory
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.PICTURE_TALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.picture.savePicture
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.theme.CruxTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val LARGE_TEXT = 2f

private const val TALL_SMALL_PHONE = "w360dp-h3600dp-xhdpi"

/** Every step of setup and "What changed", drawn: light, dark, on a small phone and with large text. */
class WelcomePicturesTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val everything = CruxPlatform.entries.toList()

    @Test
    fun welcome() = step("welcome-first", OnboardingStep.Welcome)

    @Test
    fun welcomeDark() = step("welcome-first-dark", OnboardingStep.Welcome, dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun welcomeSmall() = step("welcome-first-small", OnboardingStep.Welcome)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun welcomeSmallLargeText() = step("welcome-first-small-large", OnboardingStep.Welcome, fontScale = LARGE_TEXT)

    @Test
    fun platforms() = step("welcome-platforms", OnboardingStep.Platforms, picked = listOf(CruxPlatform.Rss, CruxPlatform.Instagram))

    @Test
    fun platformsDark() =
        step("welcome-platforms-dark", OnboardingStep.Platforms, picked = listOf(CruxPlatform.Rss, CruxPlatform.Instagram), dark = true)

    @Test
    fun platformsNone() = step("welcome-platforms-none", OnboardingStep.Platforms, picked = emptyList())

    @Test
    @Config(qualifiers = TALL_SMALL_PHONE)
    fun platformsSmallLargeText() = step("welcome-platforms-small-large", OnboardingStep.Platforms, fontScale = LARGE_TEXT)

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun starterFeedsOpen() {
        show(OnboardingStep.Platforms, listOf(CruxPlatform.Rss))
        rule.onNode(hasText(context.getString(R.string.crux_onboarding_rss_choose)) and hasClickAction()).performClick()
        assertSays(R.string.crux_onboarding_rss_starter_title)
        starterFeedPicks().forEach { assertSays(it.title) }
        rule.savePicture("welcome-starter-feeds")
    }

    /** Feeds an older build added by itself are ticked too, and only a list that shows them lets them go. */
    @Test
    fun everyTickedFeedIsInTheListThatOpens() {
        val ticked = starterFeedPicks() + CuratedRssDirectory.starterFeeds
        rule.setContent {
            CruxTheme(darkTheme = false, dynamicColor = false) {
                StarterFeedsPicker(StarterFeeds(ticked, emptySet(), { _, _ -> }, {}))
            }
        }
        rule.onNode(hasText(context.getString(R.string.crux_onboarding_rss_choose)) and hasClickAction()).performClick()
        ticked.forEach { assertSays(it.title) }
    }

    @Test
    fun aWholeTopicIsAddedToThePicks() {
        var picked = starterFeedPicks()
        rule.setContent {
            CruxTheme(darkTheme = false, dynamicColor = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StarterFeedsPicker(StarterFeeds(picked, emptySet(), { _, _ -> }, { picked = it }))
                }
            }
        }
        rule.onNode(hasText(context.getString(R.string.crux_onboarding_rss_choose)) and hasClickAction()).performClick()
        val history = CuratedRssDirectory.categories.single { it.name == "History" }
        rule.onNode(hasText(history.name) and hasClickAction()).performScrollTo().performClick()
        rule.onNode(hasText(context.getString(R.string.ux_rss_starter_select_topic)) and hasClickAction()).performClick()
        // JSTOR Daily is in both and must not be there twice.
        assertEquals((starterFeedPicks() + history.feeds).distinct(), picked)
    }

    @Test
    fun signIn() = step("welcome-signin", OnboardingStep.SignIn)

    @Test
    fun signInDark() = step("welcome-signin-dark", OnboardingStep.SignIn, dark = true)

    @Test
    fun signInOneDone() = step("welcome-signin-one", OnboardingStep.SignIn, signedIn = setOf(CruxPlatform.Instagram))

    @Test
    @Config(qualifiers = TALL_SMALL_PHONE)
    fun signInSmallLargeText() = step("welcome-signin-small-large", OnboardingStep.SignIn, fontScale = LARGE_TEXT)

    @Test
    fun calm() = step("welcome-calm", OnboardingStep.Calm)

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun calmWhole() = step("welcome-calm-whole", OnboardingStep.Calm)

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun calmWholeDark() = step("welcome-calm-whole-dark", OnboardingStep.Calm, dark = true)

    @Test
    @Config(qualifiers = TALL_SMALL_PHONE)
    fun calmSmallLargeText() = step("welcome-calm-small-large", OnboardingStep.Calm, fontScale = LARGE_TEXT)

    @Test
    fun calmFeedsOnly() = step("welcome-calm-feeds-only", OnboardingStep.Calm, picked = listOf(CruxPlatform.Rss))

    @Test
    fun whatChanged() = changed("what-changed")

    @Test
    fun whatChangedDark() = changed("what-changed-dark", dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun whatChangedSmall() = changed("what-changed-small")

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun whatChangedSmallLargeText() = changed("what-changed-small-large", fontScale = LARGE_TEXT)

    @Test
    fun whatChangedFeedsOnly() = changed("what-changed-feeds-only", platforms = listOf(CruxPlatform.Rss))

    @Test
    fun whatChangedOwnSettings() {
        CalmSettingsStore.get(context).update { CalmSettings().off() }
        LiveWebPrivacyStore.get(context).update { it.copy(openLinksInCrux = false) }
        changed("what-changed-own", platforms = listOf(CruxPlatform.Rss, CruxPlatform.X))
    }

    private fun step(
        name: String,
        step: OnboardingStep,
        picked: List<CruxPlatform> = everything,
        signedIn: Set<CruxPlatform> = emptySet(),
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        picture(name, dark) { Step(step, picked, signedIn) }
        assertSays(
            when (step) {
                OnboardingStep.Welcome -> R.string.crux_onboarding_welcome_title
                OnboardingStep.Platforms -> R.string.crux_onboarding_platforms_title
                OnboardingStep.SignIn -> R.string.crux_onboarding_signin_title
                OnboardingStep.Calm -> R.string.crux_onboarding_calm_title
            },
        )
    }

    private fun show(
        step: OnboardingStep,
        picked: List<CruxPlatform>,
    ) = rule.setContent { CruxTheme(darkTheme = false, dynamicColor = false) { Step(step, picked, emptySet()) } }

    private fun changed(
        name: String,
        platforms: List<CruxPlatform> = everything,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        // A sheet is a window of its own, so the letters are set for the whole phone.
        RuntimeEnvironment.setFontScale(fontScale)
        picture(name, dark) {
            CompositionLocalProvider(LocalCruxConnections provides sampleConnections(platforms)) {
                WhatChangedSheet(onDismiss = {}, onOpenRoute = {}, linksPossible = true)
            }
        }
        assertSays(R.string.what_changed_title)
        // The newest fact, which only people with Instagram and Mastodon hear.
        if (platforms == everything) assertSays(R.string.what_changed_tap_both)
    }

    @Composable
    private fun Step(
        step: OnboardingStep,
        picked: List<CruxPlatform>,
        signedIn: Set<CruxPlatform>,
    ) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Column {
        OnboardingTopBar(step, visibleOnboardingSteps(everything), onBack = {}, onSkip = {})
        Box(Modifier.weight(1f)) {
            when (step) {
                OnboardingStep.Welcome -> WelcomeStep(isReturning = false, onContinue = {})
                OnboardingStep.Platforms ->
                    PlatformsStep(picked, StarterFeeds(starterFeedPicks(), emptySet(), { _, _ -> }, {}), onTogglePlatform = {}, onContinue = {})
                OnboardingStep.SignIn ->
                    SignInStep(picked.filter { it.site != null }, signedIn, onSignIn = {}, onContinue = {}, sitesKeptApart = true)
                OnboardingStep.Calm -> CalmStep(picked, onFinish = {}, linksPossible = true)
            }
        }
      }
    }
}

/** The state Home shares, made up for a test: setup is done and [platforms] are in use. */
internal fun sampleConnections(
    platforms: List<CruxPlatform>,
    onboardingCompleted: Boolean = true,
    onCompleteOnboarding: (List<CruxPlatform>) -> Unit = {},
) = CruxConnectionsState(
    loaded = true,
    onboardingCompleted = onboardingCompleted,
    enabled = platforms,
    signedIn = emptySet(),
    onSetEnabled = { _, _ -> },
    onHide = {},
    onCompleteOnboarding = onCompleteOnboarding,
    onResetOnboarding = {},
    onSignOut = {},
    onRefresh = {},
)
