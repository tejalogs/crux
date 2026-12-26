package org.crux.ui.screen.crux

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SiteTweak
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.CALM_INTRO_VERSION
import org.crux.ui.screen.home.calm.CalmSettings

/**
 * Whether to tell someone what this update changed: once, and only a person who used Crux before,
 * because setup has just told a new one. Not over a site ([onSite]) while there is another tab to wait
 * for, and only while Home is unlocked and nothing else lies over it ([inFront]).
 */
internal fun shouldShowWhatChanged(
    introSeen: Int,
    setupDone: Boolean,
    onSite: Boolean = false,
    inFront: Boolean = true,
    hasNews: Boolean = true,
): Boolean = introSeen < CALM_INTRO_VERSION && setupDone && !onSite && inFront && hasNews

/** What is different for this person, read from their settings, so that no line says what is not so. */
internal data class ChangedFacts(
    /** Sites where a video no longer leads to the next one. */
    val oneVideo: List<LiveWebSite>,
    val openOnFollowing: List<LiveWebSite>,
    val hidesSuggestions: Boolean,
    /** X's "For you" tab goes while another one is open. */
    val hidesForYou: Boolean,
    /** Sites whose videos used to start by themselves and now wait for a tap. */
    val waitForTap: List<LiveWebSite>,
    /** 0 where the rule is off, as in [CalmSettings]. */
    val pauseSeconds: Int,
    val checkInMinutes: Int,
    val feedEndPosts: Int,
    /** The shield beside the tabs is there on sites only. */
    val hasShield: Boolean,
    /** Whether links can open in Crux on this phone. */
    val links: Boolean,
) {
    val isEmpty: Boolean get() = !hasShield && !links
}

private val ONE_VIDEO = listOf(SiteTweak.InstagramReels, SiteTweak.XVideoViewer)
private val ON_FOLLOWING = listOf(SiteTweak.InstagramOpenOnFollowing, SiteTweak.XOpenOnFollowing)

/** Hidden from this update on. Reddit's recommended posts were hidden before, so they are no news. */
private val SUGGESTED = listOf(SiteTweak.InstagramSuggested, SiteTweak.LinkedInSuggested)

/** The other three sites let videos wait before this update. */
private val NEWLY_WAIT_FOR_TAP = listOf(LiveWebSite.Instagram, LiveWebSite.Mastodon)

internal fun changedFacts(
    sites: Set<LiveWebSite>,
    web: WebPrivacySettings,
    calm: CalmSettings,
    linksPossible: Boolean,
): ChangedFacts {
    fun List<SiteTweak>.atWork() = filter { it.site in sites && web.site(it.site).hiding && web.isOn(it) }
    val hasSites = sites.isNotEmpty()
    return ChangedFacts(
        oneVideo = ONE_VIDEO.atWork().map { it.site },
        openOnFollowing = ON_FOLLOWING.atWork().map { it.site },
        hidesSuggestions = SUGGESTED.atWork().isNotEmpty(),
        hidesForYou = listOf(SiteTweak.XHideForYou).atWork().isNotEmpty(),
        // Not one of the switches that hide things, so it counts where hiding is off too.
        waitForTap = NEWLY_WAIT_FOR_TAP.filter { it in sites && web.site(it).blockAutoplay },
        pauseSeconds = if (hasSites) calm.pauseSeconds else 0,
        checkInMinutes = if (hasSites) calm.checkInMinutes else 0,
        feedEndPosts = if (hasSites) calm.feedEndPosts else 0,
        hasShield = hasSites,
        links = linksPossible,
    )
}

/** Sheets that come up by themselves when the app opens. */
internal enum class SelfOpeningSheet { WhatChanged, AppUpdate }

/** Those that want to be seen now, the first one first. Touched on the main thread only, by composition. */
private val waitingSheets = mutableStateListOf<SelfOpeningSheet>()

/**
 * Takes turns between sheets nobody asked for, so two never lie on top of each other. True while
 * [sheet] [wants] to be shown and none came before it; the next one follows when that is closed.
 */
@Composable
internal fun rememberItsTurn(
    sheet: SelfOpeningSheet,
    wants: Boolean,
): Boolean {
    DisposableEffect(sheet, wants) {
        if (wants && sheet !in waitingSheets) waitingSheets += sheet
        onDispose { waitingSheets -= sheet }
    }
    return wants && waitingSheets.firstOrNull() == sheet
}
