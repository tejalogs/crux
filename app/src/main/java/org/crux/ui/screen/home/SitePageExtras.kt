package org.crux.ui.screen.home

import android.content.Context
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.flow.collectLatest
import org.crux.R
import org.crux.ui.route.Route
import org.crux.ui.screen.home.calm.CalmGate
import org.crux.ui.screen.home.calm.CalmHold

/** Where a site's page can send the person. */
internal class SiteExits(
    /** Away from the site: to another tab, or back from a separate screen. False when there is nowhere to go. */
    val leave: () -> Boolean,
    val openRoute: (Route) -> Unit,
    /** Opens the tab editor; null where the site is no tab of the home screen. */
    val editTabs: (() -> Unit)? = null,
    /** False where other sites stand beside this one: Back is not meant for a stop here. */
    val takesBack: Boolean = true,
)

/**
 * What lies over one site's page: the sheet behind its shield, and how still the calm rules want the
 * page below. The home tab and the site's separate screen each keep one, and whoever draws the
 * shield opens the sheet through it.
 */
@Stable
internal class SiteOverPage {
    var isSheetOpen: Boolean by mutableStateOf(false)

    var hold: CalmHold by mutableStateOf(CalmHold.None)

    /** The page in front, once there is one. */
    var page: LiveWebPage? by mutableStateOf(null)

    /** The changed config that may come in now, though the page was built with another: see [LetChangesIn]. */
    var letIn: LiveWebConfig? by mutableStateOf(null)
}

/** Something that just happened on a page and is worth one line, for a moment. */
internal enum class PageNote(
    @StringRes val textRes: Int,
) {
    /** The app turned back from Instagram's page of nothing but Reels. */
    ReelsOff(R.string.ux_instagram_reels_off),

    /** Sites never get the camera, the microphone or the location. Said when a page asks, or its button looks broken. */
    CameraRefused(R.string.site_page_camera_refused),
    MicrophoneRefused(R.string.site_page_microphone_refused),
    LocationRefused(R.string.site_page_location_refused),
}

/**
 * What Crux puts over a site's page: the calm rules, short notes and the sheet. Call it last inside
 * the page's Box, so that a pause lies over everything else there.
 *
 * @param isInFront the page is on the screen and the app lock is open.
 * @param coveredEdges what bars and the dock cover of the page.
 * @param fromLink the page was opened for one address, not for the feed.
 */
@Composable
internal fun BoxScope.SitePageExtras(
    site: LiveWebSite,
    page: LiveWebPage,
    over: SiteOverPage,
    isInFront: Boolean,
    exits: SiteExits,
    snackbarHost: SnackbarHostState,
    coveredEdges: PaddingValues,
    fromLink: Boolean = false,
) {
    val report by page.report.collectAsState()
    SitePageNotes(site, page, snackbarHost)
    if (page.hasSteppedBack && isInFront) StepBackNote(page)
    CalmGate(
        site = site,
        // No rule covers an error page: its way out is to load again.
        url = page.currentUrl.takeIf { page.loadError == null },
        visible = isInFront,
        signedIn = page.isSignedIn,
        report = report,
        onLeave = exits.leave,
        onChangeRules = { exits.openRoute(Route.Settings.Calm) },
        fromLink = fromLink,
        busy = page.customVideoView != null || over.isSheetOpen || page.hasSteppedBack,
        takesBack = exits.takesBack,
        contentPadding = coveredEdges,
        onShowSuggestions =
            site.suggestions?.takeIf { it in page.config.tweaks }?.let { switch ->
                {
                    // In the page, where the person is: building it again would load the site once more, from the top.
                    page.webView.showInstagramSuggestions(
                        otherwise = { ShowForNow.start(site, SystemClock.elapsedRealtime(), setOf(switch), waits = true) },
                    )
                }
            },
        onOpenMessages = site.messagesUrl.takeIf { page.isSignedIn }?.let { address -> { page.webView.loadUrl(address) } },
        onHold = { over.hold = it },
    )
    if (over.isSheetOpen && isInFront) {
        // A page that is built again when the sheet closes opens where the person was.
        var holdsText by remember(page) { mutableStateOf(true) }
        LaunchedEffect(page) {
            page.saveSessionState()
            page.changeWait.on(PageEvent.SheetOpened, page.currentUrl)
            holdsText = page.webView.holdsTypedText()
        }
        val isFree = PageMoment(page.currentUrl, page.changeWait.after).letsChangesIn()
        SiteSheet(
            site = site,
            report = report,
            pageUrl = page.currentUrl,
            onDismiss = { over.isSheetOpen = false },
            onOpenRoute = exits.openRoute,
            onEditTabs = exits.editTabs,
            pageConfig = page.config,
            pageStays = holdsText || !isFree,
        )
    }
}

/** Instagram showed a notice about the account just now: says once what Crux does about it, while it does. */
@Composable
private fun StepBackNote(page: LiveWebPage) {
    val context = LocalContext.current
    val care by remember(context) { InstagramCareStore.get(context) }.state.collectAsState()
    val running = care
    if (running == null) {
        // Over before anybody read of it, so nothing is left to read, and nothing waits for that.
        LaunchedEffect(page) { page.onStepBackRead() }
    } else {
        InstagramCareDialog(care = running, onRead = page::onStepBackRead)
    }
}

/** The switch behind "Show suggested posts" at the end of the feed; null where Crux cannot tell that end. */
private val LiveWebSite.suggestions: SiteTweak?
    get() = SiteTweak.InstagramSuggested.takeIf { this == LiveWebSite.Instagram }

/** The site's own inbox. No calm rule holds messages up, so a site that rests still offers the way there. */
internal val LiveWebSite.messagesUrl: String
    get() =
        when (this) {
            LiveWebSite.Instagram -> "https://www.instagram.com/direct/inbox/"
            LiveWebSite.LinkedIn -> "https://www.linkedin.com/messaging/"
            LiveWebSite.X -> "https://x.com/messages"
            LiveWebSite.Reddit -> "https://chat.reddit.com/"
            LiveWebSite.Mastodon -> "https://mastodon.social/conversations"
        }

@Composable
private fun SitePageNotes(
    site: LiveWebSite,
    page: LiveWebPage,
    snackbarHost: SnackbarHostState,
) {
    val resources = LocalResources.current
    LaunchedEffect(page, snackbarHost, resources) {
        page.notes.collectLatest { note ->
            val answer =
                snackbarHost.showSnackbar(
                    message = resources.getString(note.textRes, site.label),
                    actionLabel = resources.getString(R.string.ux_instagram_reels_show_for_now).takeIf { note == PageNote.ReelsOff },
                    duration = SnackbarDuration.Long,
                )
            if (note == PageNote.ReelsOff && answer == SnackbarResult.ActionPerformed) {
                ShowForNow.start(site, SystemClock.elapsedRealtime(), setOf(SiteTweak.InstagramReels), waits = true)
            }
        }
    }
}

/**
 * What was shown for a few minutes, and Crux's step back from Instagram, end when the page is opened
 * or left and the time is over: never under the finger of someone who is reading. The page itself
 * follows when nothing on it can get lost any more: see [LetChangesIn].
 */
@Composable
internal fun EndWhatIsOver(
    site: LiveWebSite,
    isInFront: Boolean,
) {
    val context = LocalContext.current
    LifecycleStartEffect(site, isInFront) {
        endWhatIsOver(context, site)
        onStopOrDispose { endWhatIsOver(context, site) }
    }
}

private fun endWhatIsOver(
    context: Context,
    site: LiveWebSite,
) {
    ShowForNow.endIfDue(site, SystemClock.elapsedRealtime())
    if (site == LiveWebSite.Instagram) InstagramCareStore.get(context).endIfDue()
}

/** Tells the dock about the tab in front: its number of ads, and how to open its sheet. */
@Composable
internal fun SitePageDockReporter(
    page: LiveWebPage,
    over: SiteOverPage,
    isVisible: Boolean,
) {
    val report by page.report.collectAsState()
    SiteSheetDockReporter(isVisible = isVisible, adCount = report.ads, onOpen = { over.isSheetOpen = true })
}
