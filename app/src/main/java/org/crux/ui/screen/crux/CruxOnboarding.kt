package org.crux.ui.screen.crux

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.crux.data.datastore.model.AppSettings
import org.crux.data.repository.SettingsRepository
import org.crux.rss.CuratedRssDirectory
import org.crux.rss.RssRepository
import org.crux.ui.screen.home.LiveWebPages
import org.crux.ui.screen.home.LiveWebScreen
import org.crux.ui.screen.home.LocalLiveWebPages
import org.crux.ui.screen.home.calm.CALM_INTRO_VERSION
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.koin.compose.koinInject

/**
 * First-run flow. Crux is a set of real sites behind one calm shell, so setup is: understand what
 * Crux is, pick what you actually use, sign in on the real sites (never in Crux), and see the calm
 * rules that are on from the start. Every step can be skipped and changed later.
 *
 * Until it is finished Crux contacts nobody by itself: no rules, no lists, and no site before the
 * person taps its row on the sign-in step.
 */
@Composable
internal fun CruxOnboardingScreen(connections: CruxConnectionsState) {
    val context = LocalContext.current
    val rssRepository = remember(context) { RssRepository.get(context) }
    val settingsRepository = koinInject<SettingsRepository>()
    val scope = rememberCoroutineScope()
    var finishing by remember { mutableStateOf(false) }
    var step by rememberSaveable { mutableStateOf(OnboardingStep.Welcome) }
    // Saveable like `step`, so a recreated activity does not come back on Sign in with the picks reset.
    val selected =
        rememberSaveable(saver = platformListSaver) {
            mutableStateListOf<CruxPlatform>().apply {
                addAll(initialOnboardingPicks(connections.enabled, connections.signedIn))
            }
        }
    var picksTouched by rememberSaveable { mutableStateOf(false) }
    var platformsVisited by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(step) {
        if (step.ordinal >= OnboardingStep.Platforms.ordinal) platformsVisited = true
    }
    // True once the starter-feed list (shown under Feeds on the Platforms step) has been on screen.
    var starterFeedsShown by rememberSaveable { mutableStateOf(false) }
    val rssSelected = CruxPlatform.Rss in selected
    LaunchedEffect(step, rssSelected) {
        if (step == OnboardingStep.Platforms && rssSelected) starterFeedsShown = true
    }
    val storedSettings by produceState<AppSettings?>(initialValue = null) {
        value = settingsRepository.appSettings.first()
    }
    val selectedStarterFeeds =
        rememberSaveable(saver = starterFeedListSaver) { mutableStateListOf<CuratedRssDirectory.CuratedFeed>() }
    // Feeds already in the library. Null until loaded; on a replayed tour nothing is preselected,
    // so feeds the user removed are not quietly added back.
    val existingFeedUrls by produceState<Set<String>?>(initialValue = null) {
        rssRepository.ensureLoaded()
        value = rssRepository.feeds.value.map { it.url }.toSet()
    }
    var starterFeedsPrimed by rememberSaveable { mutableStateOf(false) }
    // Silently seeded starter feeds (old builds) the person never chose: preselected, untickable.
    val silentStarterSeed =
        storedSettings?.let { settings ->
            existingFeedUrls?.let { isSilentStarterSeedOnly(settings, it) }
        } == true
    LaunchedEffect(existingFeedUrls, storedSettings) {
        val existing = existingFeedUrls ?: return@LaunchedEffect
        if (starterFeedsPrimed) return@LaunchedEffect
        if (existing.isEmpty()) {
            selectedStarterFeeds.addAll(starterFeedPicks())
        } else {
            val settings = storedSettings ?: return@LaunchedEffect
            if (isSilentStarterSeedOnly(settings, existing)) {
                // Keep every seeded feed ticked too, so only an explicit untick removes one.
                selectedStarterFeeds.addAll((starterFeedPicks() + CuratedRssDirectory.starterFeeds).distinct())
            }
        }
        starterFeedsPrimed = true
    }
    // Null until both settings and the feed library have loaded.
    val returningUser: Boolean? =
        storedSettings?.let { settings ->
            existingFeedUrls?.let { feeds -> isReturningOnboardingUser(settings, feeds) }
        }
    LaunchedEffect(returningUser) {
        // The first picks were made before settings loaded; a returning user keeps their platforms.
        if (returningUser == true && !picksTouched) {
            val keep = initialOnboardingPicks(connections.enabled, connections.signedIn, returningUser = true)
            if (selected.toList() != keep) {
                selected.clear()
                selected.addAll(keep)
            }
        }
    }
    var signingIn by remember { mutableStateOf<CruxPlatform?>(null) }
    val haptics = LocalHapticFeedback.current
    var previousSignedIn by remember { mutableStateOf(connections.signedIn) }
    LaunchedEffect(connections.signedIn) {
        if ((connections.signedIn - previousSignedIn).isNotEmpty()) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        previousSignedIn = connections.signedIn
    }

    val externalWebPages = LocalLiveWebPages.current
    val onboardingWebPages = remember(externalWebPages) { externalWebPages ?: LiveWebPages() }

    fun finish() {
        if (finishing) return
        finishing = true
        val chosenFeeds = if (starterFeedsPrimed) selectedStarterFeeds.toList() else starterFeedPicks()
        val platforms = onboardingPlatformsToSave(selected.toList(), connections.enabled, returningUser, platformsVisited)
        val rssChosen = CruxPlatform.Rss in platforms
        val removeUnticked = silentStarterSeed && starterFeedsPrimed
        val feedsShown = starterFeedsShown
        // Save before completing: completing removes this screen, which cancels `scope`.
        scope.launch {
            try {
                if (rssChosen) {
                    rssRepository.ensureLoaded()
                    val existing = existingFeedUrls ?: rssRepository.feeds.value.map { it.url }.toSet()
                    val candidateFeeds =
                        onboardingStarterFeedCandidates(
                            starterFeedsShown = feedsShown,
                            starterFeedsPrimed = starterFeedsPrimed,
                            chosenFeeds = chosenFeeds,
                            libraryEmpty = existing.isEmpty(),
                            defaultPicks = starterFeedPicks(),
                        )
                    val newFeeds = candidateFeeds.filter { it.url !in existing }
                    if (removeUnticked) {
                        val drop = untickedSeededFeedUrls(existing, chosenFeeds.map { it.url }.toSet())
                        rssRepository.feeds.value.filter { it.url in drop }.forEach { rssRepository.deleteFeed(it.id) }
                    }
                    newFeeds.forEach { feed ->
                        rssRepository.addFeed(
                            url = feed.url,
                            title = feed.title,
                            category = feed.category,
                            displayMode = feed.displayMode,
                        )
                    }
                    // The user picked their starter feeds here, so the feeds screen must not
                    // later seed all defaults into an empty library.
                    settingsRepository.updateAppSettings { copy(rssDefaultsSeeded = true) }
                }
            } finally {
                // HomeScreen's shared pages outlive this screen: drop every sign-in page
                // for a site that was not saved, so it stops running in the background.
                val savedSites = platforms.mapNotNull { it.site }.toSet()
                onboardingSitesToEvict(onboardingWebPages.sites(), savedSites).forEach { onboardingWebPages.evict(it) }
                // Setup has just told about the calm rules, so "What changed" has nothing to add.
                CalmSettingsStore.get(context).update { it.copy(introSeen = maxOf(it.introSeen, CALM_INTRO_VERSION)) }
                connections.completeOnboarding(platforms)
            }
        }
    }

    DisposableEffect(onboardingWebPages, externalWebPages) {
        onDispose {
            if (externalWebPages == null) {
                onboardingWebPages.destroy()
            }
        }
    }
    val activeSignIn = signingIn
    if (activeSignIn != null) {
        val close = {
            signingIn = null
            connections.refresh()
        }
        BackHandler(onBack = close)
        CompositionLocalProvider(LocalLiveWebPages provides onboardingWebPages) {
            activeSignIn.site?.let { site ->
                LiveWebScreen(
                    siteName = site.name,
                    onBack = close,
                    forSignIn = true,
                )
            }
        }
        return
    }

    val visibleSteps = visibleOnboardingSteps(selected)
    val goBack: () -> Unit = {
        previousOnboardingStep(step, visibleSteps)?.let { step = it }
    }
    BackHandler(enabled = step != OnboardingStep.Welcome, onBack = goBack)

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .imePadding(),
        ) {
            OnboardingTopBar(
                step = step,
                visibleSteps = visibleSteps,
                onBack = goBack,
                onSkip = ::finish,
            )
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
                },
                modifier = Modifier.weight(1f),
                label = "onboarding_step",
            ) { current ->
                when (current) {
                    OnboardingStep.Welcome -> {
                        WelcomeStep(
                            isReturning = returningUser == true,
                            onContinue = { nextOnboardingStep(current, visibleSteps)?.let { step = it } },
                        )
                    }

                    OnboardingStep.Platforms -> {
                        PlatformsStep(
                            selected = selected.toList(),
                            starterFeeds =
                                StarterFeeds(
                                    selected = selectedStarterFeeds.toList(),
                                    alreadyAdded = if (silentStarterSeed) emptySet() else existingFeedUrls.orEmpty(),
                                    onToggle = { feed, checked ->
                                        if (!checked) {
                                            selectedStarterFeeds.remove(feed)
                                        } else if (feed !in selectedStarterFeeds) {
                                            selectedStarterFeeds.add(feed)
                                        }
                                    },
                                    onReplace = { feeds ->
                                        // 'Recommended' keeps silently seeded feeds that are still ticked; it never
                                        // re-ticks one the user unticked. 'Clear' clears everything.
                                        val keepSeeded = silentStarterSeed && feeds == starterFeedPicks()
                                        val stillTickedSeeds =
                                            if (keepSeeded) selectedStarterFeeds.filter { it in CuratedRssDirectory.starterFeeds } else emptyList()
                                        selectedStarterFeeds.clear()
                                        selectedStarterFeeds.addAll((feeds + stillTickedSeeds).distinct())
                                    },
                                ),
                            onTogglePlatform = { platform ->
                                picksTouched = true
                                if (platform in selected) selected.remove(platform) else selected.add(platform)
                            },
                            onContinue = { nextOnboardingStep(current, visibleOnboardingSteps(selected))?.let { step = it } },
                        )
                    }

                    OnboardingStep.SignIn -> {
                        SignInStep(
                            platforms = selected.filter { it.site != null }.sortedBy { it.ordinal },
                            signedIn = connections.signedIn,
                            onSignIn = { signingIn = it },
                            onContinue = { nextOnboardingStep(current, visibleSteps)?.let { step = it } },
                        )
                    }

                    OnboardingStep.Calm -> {
                        CalmStep(platforms = selected.toList(), onFinish = ::finish)
                    }
                }
            }
        }
    }
}
