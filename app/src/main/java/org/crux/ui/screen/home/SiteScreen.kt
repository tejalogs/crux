package org.crux.ui.screen.home

import android.content.Context
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.RotateRight
import kotlinx.coroutines.delay
import org.crux.R
import org.crux.ui.component.CruxScaffold
import org.crux.ui.lock.AppLock
import org.crux.ui.route.Route
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.LocalCruxConnections
import org.crux.ui.screen.crux.hasSession
import org.crux.ui.screen.home.calm.CalmHold
import org.crux.ui.screen.home.calm.CalmPageHold
import org.crux.ui.screen.home.calm.rememberCalmSession

/** How often the cookie jar is looked at while the person signs in. */
private const val SIGN_IN_POLL_MS = 1_000L

/** Lets the sign-in's last redirect finish before the screen closes. */
private const val SIGN_IN_SETTLE_MS = 350L

/**
 * One of the five sites on a screen of its own: to sign in, to open a link, or to look around
 * outside the home pills. It shares the site's cookie jar, rules and settings with the home tab,
 * which is reloaded on the way out only if the person signed in or out here.
 */
@Composable
internal fun LiveWebScreen(
    siteName: String,
    onBack: () -> Unit,
    initialUrl: String? = null,
    forSignIn: Boolean = false,
    onNavigate: (Route) -> Unit = {},
) {
    val site = remember(siteName) { LiveWebSite.fromName(siteName) }
    if (site == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val start = remember(site, initialUrl, forSignIn) { siteScreenStart(site, initialUrl, forSignIn) }
    key(site, start) { SiteScreen(site, start, onBack, onNavigate) }
}

/**
 * The page a separate screen shows: the home tab's own when this is only another view of it, or
 * else one that this screen builds, follows settings changes with, and destroys when it closes.
 */
@Stable
private class SiteScreenPages(
    private val site: LiveWebSite,
    private val context: Context,
    private val shared: LiveWebPages?,
    private val firstUrl: String,
) {
    val ownsPage: Boolean get() = shared == null

    /** Goes up whenever the page has to be built again. */
    var generation by mutableIntStateOf(0)
        private set

    /** The page stopped twice in a short time: it comes back only when the person asks. */
    var waitsForTap by mutableStateOf(false)
        private set

    private var last: LiveWebPage? = null
    private var restartsAtHome = false
    private var losses = emptyList<Long>()
    private var lastLossWasCrash = true

    /** Null when Android System WebView is missing or being updated. */
    fun build(config: LiveWebConfig): LiveWebPage? =
        try {
            val page = shared?.page(site, context, config) ?: LiveWebPage(site, context, startUrl = nextUrl(config.tweaks), config = config)
            last = page
            restartsAtHome = false
            page
        } catch (e: RuntimeException) {
            Log.w("SiteScreen", "WebView could not be created for ${site.label}", e)
            null
        }

    /** A page built again goes on where the person was, unless that place kept stopping it. */
    private fun nextUrl(tweaks: Set<SiteTweak>): String {
        if (restartsAtHome) return site.startUrlFor(tweaks)
        val here = last?.currentUrl ?: return site.openUrl(firstUrl, tweaks)
        val host = runCatching { java.net.URI(here).host }.getOrNull()
        return if (site.allows(host)) here else site.openUrl(firstUrl, tweaks)
    }

    fun tryAgain() {
        generation += 1
    }

    fun onRendererGone(page: LiveWebPage) {
        lastLossWasCrash = page.rendererDidCrash
        val nowMs = System.currentTimeMillis()
        val action =
            if (shared != null) {
                shared.onRendererGone(site, page.rendererDidCrash)
            } else {
                losses = RendererRecovery.record(losses, nowMs)
                RendererRecovery.decide(losses, nowMs)
            }
        if (action == RendererRecoveryAction.Rebuild) generation += 1 else waitsForTap = true
    }

    /** The person tapped Reload after the page kept stopping. */
    fun reloadOnTap() {
        if (shared == null) {
            restartsAtHome = true
            losses = emptyList()
        } else {
            // Only a real crash can come from the saved place; memory taken back by Android cannot.
            if (lastLossWasCrash) LiveWebSessionState.clear(context, site)
            shared.forgetRendererLoss(site)
        }
        waitsForTap = false
        generation += 1
    }
}

@Composable
private fun SiteScreen(
    site: LiveWebSite,
    start: SiteScreenStart,
    onBack: () -> Unit,
    onNavigate: (Route) -> Unit,
) {
    val context = LocalContext.current
    val homePages = LocalLiveWebPages.current
    val over = remember { SiteOverPage() }
    EndWhatIsOver(site, isInFront = AppLock.isUnlocked)
    val source = remember { SiteScreenPages(site, context, homePages.takeUnless { start.ownsPage }, start.url) }
    if (source.waitsForTap) {
        RendererStoppedScreen(site = site, onBack = onBack, onReload = source::reloadOnTap)
        return
    }
    val config = rememberSiteConfig(site, hold = over.keepsPage)
    val page = remember(source, config, source.generation) { source.build(config) }
    if (page == null) {
        RendererStoppedScreen(site = site, onBack = onBack, unavailable = true, onReload = source::tryAgain)
        return
    }
    SideEffect { over.page = page }
    LaunchedEffect(page.rendererCrashed) {
        if (page.rendererCrashed) source.onRendererGone(page)
    }
    LeaveSiteScreenTidy(site, page, source.ownsPage, homePages)
    if (start.forSignIn) StartOnSignInPage(site, page)
    if (start.closesOnSignIn) CloseWhenSignedIn(site, page, source.ownsPage, onBack)
    SiteScreenContent(site, page, over, start, onBack, onNavigate)
}

/** Lets go of the page, and brings the home tab up to date with a sign-in or sign-out made here. */
@Composable
private fun LeaveSiteScreenTidy(
    site: LiveWebSite,
    page: LiveWebPage,
    ownsPage: Boolean,
    homePages: LiveWebPages?,
) {
    val signedInAtOpen = remember { site.hasSession() }
    val latestPage by rememberUpdatedState(page)
    DisposableEffect(page) {
        onDispose {
            (page.webView.parent as? ViewGroup)?.removeView(page.webView)
            if (ownsPage) page.destroy()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val signedIn = site.hasSession()
            if (ownsPage) {
                if (shouldReloadHomeTab(signedInAtOpen, signedIn)) homePages?.reload(site)
            } else if (!latestPage.rendererCrashed) {
                val url = latestPage.webView.url
                if (signedIn && LiveWebSessionState.isLeftoverSignInUrl(url)) latestPage.webView.loadUrl(site.startUrlFor(latestPage.config.tweaks))
                if (!signedIn && isExternalOAuthUrl(url)) latestPage.webView.loadUrl(site.startUrlForSession())
            }
        }
    }
}

/** The home tab's page may stand anywhere, so a visit made to sign in goes to the sign-in page first. */
@Composable
private fun StartOnSignInPage(
    site: LiveWebSite,
    page: LiveWebPage,
) = LaunchedEffect(page) {
    val url = page.webView.url
    val onSignInPage = LiveWebSessionState.isAuthOrLoginUrl(url) && !isExternalOAuthUrl(url)
    if (!site.hasSession() && !onSignInPage) page.webView.loadUrl(site.loginUrl)
}

@Composable
private fun CloseWhenSignedIn(
    site: LiveWebSite,
    page: LiveWebPage,
    ownsPage: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val connections = LocalCruxConnections.current
    val signedIn = stringResource(R.string.live_web_signed_in_to, site.label)
    LaunchedEffect(site, page) {
        // The jar shows cookies as soon as the page sets them, so looking needs no flush. While
        // Instagram still wants an answer, such as a code, the page stays.
        while (!site.hasSession() || instagramNeedsAnAnswer(page.currentUrl)) delay(SIGN_IN_POLL_MS)
        // Once, so the new sign-in reaches disk even if the app is killed right away.
        runCatching { site.cookieManager().flush() }
        delay(SIGN_IN_SETTLE_MS)
        if (!ownsPage) page.webView.loadUrl(site.startUrlFor(page.config.tweaks))
        connections?.refresh()
        Toast.makeText(context, signedIn, Toast.LENGTH_SHORT).show()
        onBack()
    }
}

@Composable
private fun SiteScreenContent(
    site: LiveWebSite,
    page: LiveWebPage,
    over: SiteOverPage,
    start: SiteScreenStart,
    onBack: () -> Unit,
    onNavigate: (Route) -> Unit,
) {
    val context = LocalContext.current
    val connections = LocalCruxConnections.current
    val calm = rememberCalmSession()
    val signingIn = start.closesOnSignIn
    // Read inside the shield only, so a page that keeps counting redraws nothing else.
    val report = page.report.collectAsState()
    var postToSave by remember { mutableStateOf<ExtractedSocialPost?>(null) }
    val snackbarHost = remember { SnackbarHostState() }
    val smartReply = rememberSmartReplyAction(site, page)
    val onNativeBookmark = rememberNativeBookmarkAction(site, page, snackbarHost) { postToSave = it }
    DisposableEffect(page, onNativeBookmark) {
        page.onNativeBookmarkTap = onNativeBookmark
        onDispose { if (page.onNativeBookmarkTap === onNativeBookmark) page.onNativeBookmarkTap = null }
    }
    postToSave?.let { post ->
        SaveToBookmarkFolderSheet(
            post = post,
            onDismiss = { postToSave = null },
            onSmartReply = if (site.smartReplies) smartReply else null,
        )
    }
    CruxScaffold(
        topBar = {
            SiteScreenBar(
                site = site,
                title = if (signingIn) stringResource(R.string.site_screen_sign_in_title, site.label) else site.label,
                subtitle = if (signingIn) stringResource(R.string.site_screen_sign_in_note) else formatCompactHostPath(page.currentUrl),
                onArrow = {
                    val covered = over.hold != CalmHold.None
                    val onOtherSignIn = isExternalOAuthUrl(page.webView.url)
                    when (siteScreenArrow(page.customVideoView != null, page.canGoBack, onOtherSignIn, signingIn, covered)) {
                        SiteScreenArrow.ExitVideo -> page.exitFullscreenVideo()
                        SiteScreenArrow.PageBack -> page.goBack()
                        SiteScreenArrow.Leave -> {
                            if (covered) calm.leave(site)
                            onBack()
                        }
                    }
                },
            ) {
                if (signingIn) {
                    SiteScreenAction(FontAwesomeIcons.Solid.RotateRight, stringResource(R.string.web_nav_reload)) { page.webView.reload() }
                    return@SiteScreenBar
                }
                SiteShieldButton(site = site, onClick = { over.isSheetOpen = true }, adCount = { report.value.ads })
                SiteScreenAction(FontAwesomeIcons.Solid.Bookmark, stringResource(R.string.live_web_save_post)) {
                    extractPostFromWebView(site, page.webView) { post -> if (AppLock.isUnlocked) postToSave = post }
                }
                SiteScreenMenu(
                    site = site,
                    menu =
                        SiteScreenMenuActions(
                            onSmartReply = smartReply.takeIf { site.smartReplies },
                            onReload = { page.webView.reload() },
                            onOpenInBrowser = { openInSystemBrowser(context, page.currentUrl) },
                            // The connections state sends every open page of the site to its start page.
                            onSignOut = connections?.takeIf { site.hasSession() }?.let { { it.signOut(CruxPlatform.forSite(site)) } },
                            onClose = onBack.takeIf { page.canGoBack },
                        ),
                )
            }
        },
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding).consumeWindowInsets(contentPadding).imePadding()) {
            SiteScreenWebView(site, page, over.hold)
            SnackbarHost(hostState = snackbarHost, modifier = Modifier.align(Alignment.BottomCenter))
            FullscreenWebVideoOverlay(page = page)
            // Nobody has to pause on the way to signing in.
            if (!signingIn) {
                SitePageExtras(
                    site = site,
                    page = page,
                    over = over,
                    isInFront = AppLock.isUnlocked,
                    exits = remember(onBack, onNavigate) { SiteExits(leave = { onBack().let { true } }, openRoute = onNavigate) },
                    snackbarHost = snackbarHost,
                    coveredEdges = PaddingValues(),
                    fromLink = start.fromLink,
                )
            }
        }
    }
}

@Composable
private fun SiteScreenWebView(
    site: LiveWebSite,
    page: LiveWebPage,
    hold: CalmHold,
) {
    val context = LocalContext.current
    BindFileChooser(page)
    WebSessionLifecycleSuspender(
        webView = page.webView,
        isVisible = AppLock.isUnlocked && hold != CalmHold.Still,
        privateScreenVisible = true,
    )
    CalmPageHold(page.webView, hold)
    val background = MaterialTheme.colorScheme.background.toArgb()
    LaunchedEffect(page, background) { page.webView.setBackgroundColor(background) }
    BackHandler(enabled = page.customVideoView != null || page.canGoBack) {
        if (page.customVideoView != null) page.exitFullscreenVideo() else page.goBack()
    }
    // A changed setting brings another page, so the view that holds it is made again with it.
    key(page) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                FrameLayout(viewContext).apply {
                    (page.webView.parent as? ViewGroup)?.removeView(page.webView)
                    addView(
                        page.webView,
                        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                    )
                }
            },
            onRelease = { it.removeAllViews() },
        )
    }
    SiteLoadProgress(page)
    SiteOpeningPane(site, page)
    if (page.loadError != null) {
        SiteLoadErrorPane(
            site = site,
            onRetry = { page.webView.reload() },
            onOpenInBrowser = { openInSystemBrowser(context, page.currentUrl) },
        )
    }
}
