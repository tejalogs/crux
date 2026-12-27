package org.crux.ui.screen.crux

import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingSkipFeedsTest {
    private val picks = listOf("a", "b")
    private val chosen = listOf("a")

    @Test
    fun skipBeforeTheStarterListWasShownAddsNoFeeds() {
        assertEquals(
            emptyList<String>(),
            onboardingStarterFeedCandidates(
                starterFeedsShown = false,
                starterFeedsPrimed = true,
                chosenFeeds = picks,
                libraryEmpty = true,
                defaultPicks = picks,
            ),
        )
        assertEquals(
            emptyList<String>(),
            onboardingStarterFeedCandidates(
                starterFeedsShown = false,
                starterFeedsPrimed = false,
                chosenFeeds = emptyList(),
                libraryEmpty = true,
                defaultPicks = picks,
            ),
        )
    }

    @Test
    fun feedsSeenTickedAreAdded() {
        assertEquals(
            chosen,
            onboardingStarterFeedCandidates(
                starterFeedsShown = true,
                starterFeedsPrimed = true,
                chosenFeeds = chosen,
                libraryEmpty = true,
                defaultPicks = picks,
            ),
        )
        // Shown but not yet primed: the list showed the default picks on an empty library.
        assertEquals(
            picks,
            onboardingStarterFeedCandidates(
                starterFeedsShown = true,
                starterFeedsPrimed = false,
                chosenFeeds = emptyList(),
                libraryEmpty = true,
                defaultPicks = picks,
            ),
        )
        assertEquals(
            emptyList<String>(),
            onboardingStarterFeedCandidates(
                starterFeedsShown = true,
                starterFeedsPrimed = false,
                chosenFeeds = emptyList(),
                libraryEmpty = false,
                defaultPicks = picks,
            ),
        )
    }
}
