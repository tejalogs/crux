package org.crux.ui.screen.home.calm

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.PageReport
import java.time.LocalTime

/** A tap meant for the page, or the second half of a double tap, must not answer a stop that just came up. */
private const val TAP_GUARD_MS = 400L

private const val FADE_IN_MS = 250
private const val FADE_OUT_MS = 200

/**
 * The calm rules over one site page: put it last inside the page's Box, so that it lies over
 * everything else there. It keeps the count while [visible] (the tab is on the screen and the app
 * lock is open) and draws the pause, a stop or the resting site when one is due.
 *
 * @param url the page's address, or the one about to load; null while an error page is up, which
 *   no rule covers.
 * @param signedIn rules apply to Instagram, LinkedIn and X only with an account; Reddit and Mastodon always.
 * @param onLeave the way out: to another tab, or back from a separate screen. It says false when
 *   there is nowhere to go; the site then rests where it is, and Back leaves the app.
 * @param onChangeRules opens Settings > Calm.
 * @param fromLink the page was opened for a link, a notification or a saved post: that page opens
 *   without a question, and the pause waits for the feed the person goes on to.
 * @param busy a full-screen video or a sheet is up, so a new stop waits.
 * @param takesBack false where other sites stand beside this one: Back is then not meant for this
 *   page's stop, which has its own buttons.
 * @param contentPadding what bars and the dock cover.
 * @param onShowSuggestions shows suggested posts from here on, until the page is loaded again; null where the site has no such choice.
 * @param onOpenMessages opens the site's messages, which no rule holds up; null where there are none.
 * @param onHold how still the page has to be: pass it to [CalmPageHold] and, for
 *   [CalmHold.Still], pause the page through WebSessionLifecycleSuspender.
 */
@Composable
internal fun BoxScope.CalmGate(
    site: LiveWebSite,
    url: String?,
    visible: Boolean,
    signedIn: Boolean,
    report: PageReport,
    onLeave: () -> Boolean,
    onChangeRules: () -> Unit,
    fromLink: Boolean = false,
    busy: Boolean = false,
    takesBack: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onShowSuggestions: (() -> Unit)? = null,
    onOpenMessages: (() -> Unit)? = null,
    onHold: (CalmHold) -> Unit = {},
    session: CalmSession = rememberCalmSession(),
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isActive = visible && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val pageKind = sitePageKind(site, url)
    val touch = rememberTouchState(site)
    val isFromMessages = isPageFromMessages(site, url, pageKind)
    val scene =
        CalmScene(
            site = site,
            // Signed out, these sites show little more than their sign-in page, and no rule applies.
            kind = if (signedIn || !site.isSignedInAccount) pageKind else PageKind.Other,
            fromLink = isFromMessages || (fromLink && isLinkedPage(site, url, pageKind, touch.hasTouched)),
            caughtUp = report.caughtUp,
            waiting = busy || isStoryPage(url),
            touching = touch.isRecent,
            typing = isTypingHere(visible),
        )
    val stop = stopToDraw(session, scene, isActive)
    CountPosts(session, scene, isActive, isCovered = stop?.coversPage == true, postsSeen = report.postsSeen)
    KeepLooking(session, scene, isActive)
    ReportHold(holdFor(stop), onHold)
    val upSinceMs = remember(stop?.let { it::class }) { SystemClock.uptimeMillis() }
    val isSettled = { SystemClock.uptimeMillis() - upSinceMs >= TAP_GUARD_MS }
    val goOn = {
        session.look(scene)
        session.goOn(site)
    }
    val actions =
        CalmActions(
            onStop = {
                session.look(scene)
                session.leave(site)
                onLeave()
            },
            onGoOn = {
                goOn()
                if (stop is CalmStop.CaughtUp) onShowSuggestions?.invoke()
            },
            onChangeRules = onChangeRules,
            // Messages are offered where the way in is closed, not over the feed itself.
            onOpenMessages = onOpenMessages.takeIf { stop?.coversPage == true },
            // Without suggestions to show, the way on is this already; without a post there is nothing to go back to.
            onBackToPosts = goOn.takeIf { stop is CalmStop.CaughtUp && onShowSuggestions != null && report.postsSeen > 0 },
        )

    Box(Modifier.matchParentSize().watchTouches { touch.onTouch(isDown = it, isOnPage = pageKind != PageKind.SignIn) })
    BackLeaves(stop.takeIf { isActive && takesBack }, isSettled, onLeave, actions.onStop)
    AnimatedContent(
        targetState = stop,
        // Only another kind of stop is a new picture; a number that changes in it is not.
        contentKey = { it?.let { shown -> shown::class } },
        transitionSpec = {
            // What stands before a feed is there at once, so the feed never flashes by.
            val isDoor = targetState is CalmStop.Pause || targetState is CalmStop.Rest
            val enter = if (isDoor) EnterTransition.None else fadeIn(tween(FADE_IN_MS))
            (enter togetherWith fadeOut(tween(FADE_OUT_MS))).using(null)
        },
        label = "calm stop",
        modifier = Modifier.matchParentSize(),
    ) { shown ->
        if (shown != null) {
            // A stop that fades out was answered: it takes neither a second tap nor the focus.
            val isCurrent = transition.targetState == EnterExitState.Visible
            val hasSuggestions = keptOnTheWayOut(onShowSuggestions != null, isCurrent)
            CalmStopOver(
                session = session,
                stop = shown,
                site = site,
                isActive = isActive && isCurrent,
                words = rememberCalmWords(session, shown, site, isActive, hasSuggestions),
                actions = keptOnTheWayOut(actions, isCurrent).guarded(stopAtOnce = shown is CalmStop.Pause) { isAtOnce -> isCurrent && (isAtOnce || isSettled()) },
                contentPadding = contentPadding,
            )
        }
    }
}

@Composable
internal fun rememberCalmSession(): CalmSession {
    val context = LocalContext.current
    return remember(context) { CalmSession.get(context) }
}

/** [value] now, or as it last was on a stop that fades out: an answer may change it, and the words must not follow. */
@Composable
private fun <T> keptOnTheWayOut(
    value: T,
    isCurrent: Boolean,
): T {
    var kept by remember { mutableStateOf(value) }
    if (isCurrent) kept = value
    return kept
}

/** Each action only when [mayPress] says so. "Not now" at the pause works from the first moment. */
private fun CalmActions.guarded(
    stopAtOnce: Boolean,
    mayPress: (isAtOnce: Boolean) -> Boolean,
): CalmActions =
    CalmActions(
        onStop = { if (mayPress(stopAtOnce)) onStop() },
        onGoOn = { if (mayPress(false)) onGoOn() },
        onChangeRules = onChangeRules?.let { change -> { if (mayPress(false)) change() } },
        onOpenMessages = onOpenMessages?.let { open -> { if (mayPress(false)) open() } },
        onBackToPosts = onBackToPosts?.let { back -> { if (mayPress(false)) back() } },
    )

/** Tells the page's owner how still it has to be, and lets go of the page with the gate. */
@Composable
private fun ReportHold(
    hold: CalmHold,
    onHold: (CalmHold) -> Unit,
) {
    val latest by rememberUpdatedState(onHold)
    LaunchedEffect(hold) { latest(hold) }
    DisposableEffect(Unit) { onDispose { latest(CalmHold.None) } }
}

/**
 * System Back is the way out of a stop: the hidden page must not go back under it. From a resting
 * site with nowhere else to go it leaves the app, as Back does on every first screen.
 */
@Composable
private fun BackLeaves(
    stop: CalmStop?,
    isSettled: () -> Boolean,
    onLeave: () -> Boolean,
    onStop: () -> Unit,
) {
    val activity = LocalActivity.current
    BackHandler(enabled = stop != null) {
        when {
            stop is CalmStop.Rest -> if (!onLeave()) activity?.moveTaskToBack(true)
            // A Back that was meant for the page a moment ago closes nothing.
            stop is CalmStop.Pause || isSettled() -> onStop()
        }
    }
}

@Composable
private fun CalmStopOver(
    session: CalmSession,
    stop: CalmStop,
    site: LiveWebSite,
    isActive: Boolean,
    words: CalmWords,
    actions: CalmActions,
    contentPadding: PaddingValues,
) {
    when (stop) {
        is CalmStop.Pause -> {
            CalmPauseCover(
                site = site,
                words = words,
                clock = rememberPauseClock(session, site, stop.seconds, isActive),
                isStill = remember(isActive) { isMotionOff() },
                actions = actions,
                contentPadding = contentPadding,
                takesFocus = isActive,
            )
        }

        is CalmStop.CaughtUp, is CalmStop.FeedEnd -> {
            CalmFeedEndCard(words = words, actions = actions, contentPadding = contentPadding, takesFocus = isActive)
        }

        is CalmStop.Rest, is CalmStop.Night, is CalmStop.DailyLimit, is CalmStop.CheckIn -> {
            CalmQuestionCover(
                stop = stop,
                site = site,
                words = words,
                actions = actions,
                contentPadding = contentPadding,
                takesFocus = isActive,
            )
        }
    }
}

/** Runs only while the pause is on the screen. The session keeps how far it got, and when it starts again. */
@Composable
private fun rememberPauseClock(
    session: CalmSession,
    site: LiveWebSite,
    seconds: Int,
    isActive: Boolean,
): PauseClock {
    val clock = remember(session, site, seconds) { PauseClock(seconds * SECOND_MS, session.pausedMs(site)) }
    LaunchedEffect(clock, isActive) {
        if (!isActive) return@LaunchedEffect
        clock.goOnFrom(session.pausedMs(site))
        clock.run()
    }
    return clock
}

@Composable
private fun rememberCalmWords(
    session: CalmSession,
    stop: CalmStop,
    site: LiveWebSite,
    isActive: Boolean,
    hasSuggestions: Boolean,
): CalmWords {
    val context = LocalContext.current
    val resources = LocalResources.current
    var now by remember { mutableStateOf<LocalTime>(session.localTime()) }
    LaunchedEffect(isActive, stop is CalmStop.Night) {
        while (isActive && stop is CalmStop.Night) {
            now = session.localTime()
            delay(LOOK_EVERY_MS)
        }
    }
    val clock =
        CalmTimeFormat(
            now = now.withSecond(0).withNano(0),
            is24Hour = remember(context, isActive) { DateFormat.is24HourFormat(context) },
            locale = resources.configuration.locales[0],
        )
    return remember(resources, stop, site, clock, hasSuggestions) {
        calmWords(
            resources = resources,
            stop = stop,
            site = site,
            today = session.today(site),
            clock = clock,
            hasSuggestions = hasSuggestions,
        )
    }
}
