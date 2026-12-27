package org.crux.ui.screen.crux

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.snapshots.SnapshotStateList
import org.crux.data.datastore.model.AppSettings
import org.crux.rss.CuratedRssDirectory
import org.crux.ui.screen.home.LiveWebSite

/*
 * What setup decides, as plain functions: which steps there are, what is picked at the start and what
 * is saved at the end. The screens are in CruxOnboarding.kt and the Onboarding*.kt files beside it.
 */

internal enum class OnboardingStep { Welcome, Platforms, SignIn, Calm }

/** Saves the picked platforms by name, so they survive activity recreation alongside the step. */
internal val platformListSaver =
    listSaver<SnapshotStateList<CruxPlatform>, String>(
        save = { list -> list.map { it.name } },
        restore = { names -> mutableStateListOf<CruxPlatform>().apply { addAll(names.mapNotNull { CruxPlatform.fromName(it) }) } },
    )

/**
 * Saves the starter-feed picks by URL. starterFeedsPrimed is saveable, so if the picks were not,
 * a recreation (dark-mode switch, process death while signing in) would bring back an empty list
 * that is never primed again, and Finish would add no feeds at all.
 */
internal val starterFeedListSaver =
    listSaver<SnapshotStateList<CuratedRssDirectory.CuratedFeed>, String>(
        save = { list -> list.map { it.url } },
        restore = { urls ->
            val byUrl = CuratedRssDirectory.allFeeds.associateBy { it.url }
            mutableStateListOf<CuratedRssDirectory.CuratedFeed>().apply { addAll(urls.mapNotNull { byUrl[it] }) }
        },
    )

/** The steps this user will actually see: Sign in only appears when a site (not just Feeds) is picked. */
internal fun visibleOnboardingSteps(selected: Collection<CruxPlatform>): List<OnboardingStep> =
    OnboardingStep.entries.filter { it != OnboardingStep.SignIn || selected.any { platform -> platform.site != null } }

/** The next visible step after [current], or null on the last one. */
internal fun nextOnboardingStep(
    current: OnboardingStep,
    visible: List<OnboardingStep>,
): OnboardingStep? = visible.firstOrNull { it.ordinal > current.ordinal }

/** The visible step before [current], so Back never lands on a skipped step. Null on the first one. */
internal fun previousOnboardingStep(
    current: OnboardingStep,
    visible: List<OnboardingStep>,
): OnboardingStep? = visible.lastOrNull { it.ordinal < current.ordinal }

/** 1-based position of [current] among the visible steps, for "Step x of y". */
internal fun onboardingStepPosition(
    current: OnboardingStep,
    visible: List<OnboardingStep>,
): Int = visible.count { it.ordinal <= current.ordinal }.coerceAtLeast(1)

/**
 * What the Platforms step starts with. A fresh install still carries the stored default platforms,
 * which the user never chose, so it starts with only Feeds and the user picks the rest. Anyone who
 * changed their platforms or signed in somewhere keeps what they have.
 */
internal fun initialOnboardingPicks(
    enabled: List<CruxPlatform>,
    signedIn: Set<CruxPlatform>,
    returningUser: Boolean = false,
): List<CruxPlatform> {
    if (enabled.isEmpty()) return listOf(CruxPlatform.Rss)
    // A replayed tour must not quietly drop tabs the user has been living with.
    if (returningUser) return enabled
    val untouchedDefaults =
        enabled.map { it.name }.toSet() == AppSettings.DEFAULT_CRUX_PLATFORMS.toSet() &&
            enabled.none { it.site != null && it in signedIn }
    return if (untouchedDefaults) listOf(CruxPlatform.Rss) else enabled
}

/**
 * Whether this person finished the tour before (Settings > Replay welcome only clears
 * onboardingCompleted). Finishing onboarding always syncs the live-web tabs, which sets
 * liveWebTabsMigrated; picking feeds sets rssDefaultsSeeded; a fresh install has neither and no feeds.
 */
internal fun isReturningOnboardingUser(
    settings: AppSettings,
    existingFeedCount: Int,
): Boolean = settings.liveWebTabsMigrated || settings.rssDefaultsSeeded || existingFeedCount > 0

/**
 * As above, but a library that is exactly the starter pack, with neither flag set, is what older
 * builds seeded silently on first launch. That is a fresh install, not a returning user.
 */
internal fun isReturningOnboardingUser(
    settings: AppSettings,
    existingFeedUrls: Set<String>,
): Boolean {
    val onlySilentStarterSeed = existingFeedUrls == CuratedRssDirectory.starterFeeds.map { it.url }.toSet()
    return settings.liveWebTabsMigrated ||
        settings.rssDefaultsSeeded ||
        (existingFeedUrls.isNotEmpty() && !onlySilentStarterSeed)
}

private fun starterSeedUrls(): Set<String> = CuratedRssDirectory.starterFeeds.map { it.url }.toSet()

/**
 * True for an install that got the old silent starter seed and never finished onboarding: the
 * library is exactly the starter set and neither flag is set. Those feeds were not chosen by the
 * person, so the picker treats them as removable picks rather than "already added".
 */
internal fun isSilentStarterSeedOnly(
    settings: AppSettings,
    existingFeedUrls: Set<String>,
): Boolean =
    !settings.liveWebTabsMigrated && !settings.rssDefaultsSeeded && existingFeedUrls == starterSeedUrls()

/** Seeded starter feed urls the user unticked, to remove at finish (only in the silent-seed case). */
internal fun untickedSeededFeedUrls(
    existingFeedUrls: Set<String>,
    chosenFeedUrls: Set<String>,
): Set<String> = existingFeedUrls.filterTo(mutableSetOf()) { it in starterSeedUrls() && it !in chosenFeedUrls }

/** Every known page for a site that is not saved is evicted, including sign-in pages. */
internal fun onboardingSitesToEvict(
    knownSites: Set<LiveWebSite>,
    savedSites: Set<LiveWebSite>,
): Set<LiveWebSite> = knownSites - savedSites

/**
 * The platforms to save when the tour ends. Someone who never reached the Platforms step (Skip on
 * Welcome) keeps what they have unless they are known to be new, so a replay never removes tabs.
 * [returningUser] is null while settings are still loading.
 */
internal fun onboardingPlatformsToSave(
    selected: List<CruxPlatform>,
    enabled: List<CruxPlatform>,
    returningUser: Boolean?,
    platformsVisited: Boolean,
): List<CruxPlatform> =
    if (!platformsVisited && returningUser != false && enabled.isNotEmpty()) enabled else selected

/**
 * The starter feeds to add when the tour ends. Only feeds the person saw ticked on the Platforms
 * step are added: Skip before the starter list was shown adds none, even though some are pre-ticked.
 */
internal fun <T> onboardingStarterFeedCandidates(
    starterFeedsShown: Boolean,
    starterFeedsPrimed: Boolean,
    chosenFeeds: List<T>,
    libraryEmpty: Boolean,
    defaultPicks: List<T>,
): List<T> =
    when {
        !starterFeedsShown -> emptyList()
        starterFeedsPrimed -> chosenFeeds
        libraryEmpty -> defaultPicks
        else -> emptyList()
    }

/** "A", "A and B", "A, B and C", with the final joiner supplied by a string resource. */
internal fun joinPlatformNames(
    names: List<String>,
    joinLastTwo: (String, String) -> String,
): String =
    when (names.size) {
        0 -> ""
        1 -> names.first()
        else -> joinLastTwo(names.dropLast(1).joinToString(", "), names.last())
    }

internal fun nextUnsignedPlatform(
    platforms: List<CruxPlatform>,
    signedIn: Set<CruxPlatform>,
): CruxPlatform? =
    platforms.firstOrNull { it.site != null && !it.worksSignedOut && it !in signedIn }
        ?: platforms.firstOrNull { it.site != null && it !in signedIn }

/**
 * What a new reader starts with: one source for each kind of reading, named one by one, because the
 * order of a topic's list says nothing about which of its feeds suits everybody. Left out on purpose:
 * feeds that post many times a day, are partly paid or argue for one side, and Hacker News Best, which
 * the privacy page says is off until someone adds it.
 */
private val STARTER_PICK_URLS: List<String> =
    listOf(
        "https://aeon.co/essays/feed.rss",
        "https://www.quantamagazine.org/feed/",
        "https://daily.jstor.org/feed/",
        "https://ourworldindata.org/atom.xml",
        "https://www.thedial.world/articles?format=rss",
        "https://greatergood.berkeley.edu/rss",
        "https://idronline.org/feed/",
        "https://restofworld.org/feed/latest/",
        "https://biographic.com/feed/",
        "https://thecreativeindependent.com/feed.xml",
        "https://sriramv.com/feed/",
    )

private val STARTER_PICKS: List<CuratedRssDirectory.CuratedFeed> =
    STARTER_PICK_URLS.map { url -> CuratedRssDirectory.allFeeds.first { it.url == url } }

/** The feeds setup ticks for a new reader, in the order they are shown. */
internal fun starterFeedPicks(): List<CuratedRssDirectory.CuratedFeed> = STARTER_PICKS
