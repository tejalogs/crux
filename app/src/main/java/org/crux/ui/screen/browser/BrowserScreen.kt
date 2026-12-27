package org.crux.ui.screen.browser

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.data.adblock.PageBlockers
import org.crux.data.datastore.model.LinkOpenDefaultMethod
import org.crux.data.datastore.model.upsert
import org.crux.data.repository.SettingsRepository
import org.crux.di.koinGet
import org.crux.ui.lock.AppLock
import org.crux.ui.screen.home.FullscreenCustomVideoOverlay
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebPrivateScreens
import org.crux.ui.screen.home.SiteRulesPrefs
import org.crux.ui.screen.home.WebSessionLifecycleSuspender
import org.crux.ui.screen.home.cleanLinkToShare
import org.crux.ui.screen.home.isReaderEligibleUrl
import org.crux.ui.screen.home.multiProfileSupported
import org.crux.ui.screen.home.openInSystemBrowser
import org.crux.ui.screen.settings.hardenedBrowserNeedsSecureWindow

/** Keeps the page while another screen lies over this one, and ends it when this one is closed. */
internal class BrowserPageHolder(
    val page: BrowserPage,
) : ViewModel() {
    override fun onCleared() = page.close()
}

/**
 * Crux's own browser with one page, where links open that people tap in Crux. Ads and trackers are
 * stopped, and closing it forgets everything. Without [url] it asks for an address.
 */
@Composable
internal fun BrowserScreen(
    url: String?,
    onBack: () -> Unit,
) {
    // Without separate WebView profiles a page would share the signed-in sites' cookies, so there is
    // no browser at all rather than one that only looks private.
    if (!multiProfileSupported) {
        BrowserNotPossible(url, onBack)
        return
    }
    val context = LocalContext.current
    BrowserPageScreen(
        page = viewModel { BrowserPageHolder(BrowserPage(BrowserParts.of(context), url)) }.page,
        onBack = onBack,
    )
}

/** [onBack], once. A second tap while this screen slides away would close the one under it, too. */
@Composable
private fun rememberClosing(onBack: () -> Unit): () -> Unit {
    val goBack by rememberUpdatedState(onBack)
    return remember {
        var closed = false
        {
            if (!closed) {
                closed = true
                goBack()
            }
        }
    }
}

@Composable
private fun BrowserNotPossible(
    url: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val close = rememberClosing(onBack)
    BrowserFrame(
        state = BrowserState(pane = BrowserPane.Unavailable, address = url, link = url),
        stopped = { 0 },
        actions = BrowserBarActions(onClose = close, onOpenOutside = { openOutside(context, url, close) }),
        onOpenTyped = {},
        page = {},
    )
}

/** One [page] with everything around it. */
@Composable
internal fun BrowserPageScreen(
    page: BrowserPage,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    DisposableEffect(page, context) {
        page.appear(context)
        onDispose(page::disappear)
    }
    val state by page.state.collectAsState()
    val view by page.view.collectAsState()
    val video by page.video.collectAsState()
    var shieldOpen by remember { mutableStateOf(false) }
    val close = rememberClosing(onBack)
    CloseWhenLeaving(state.leaving, close)
    BackHandler(enabled = state.canGoBack, onBack = page::goBack)
    WebSessionLifecycleSuspender(webView = view, isVisible = AppLock.isUnlocked)
    HideFromScreenshots(state.address)

    val stopped = page.stopped.collectAsState()
    Box(modifier = Modifier.fillMaxSize()) {
        BrowserFrame(
            state = state,
            stopped = { stopped.value.count },
            actions = rememberBarActions(page, state, onShield = { shieldOpen = true }, onClose = close),
            onOpenTyped = page::openTyped,
        ) {
            view?.let { PageView(it) }
        }
        FullscreenCustomVideoOverlay(customView = video, onExit = page::closeVideo)
    }
    // A sheet has a window of its own and would lie over the App Lock.
    if (shieldOpen && AppLock.isUnlocked) {
        PageShieldSheet(page, state, stopped.value.count, onClose = close, onDismiss = { shieldOpen = false })
    }
}

/** Closes this browser when nothing is left to show in it, and then goes one of the [ways] that are left. */
@Composable
private fun CloseWhenLeaving(
    ways: List<LinkWay>?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(ways) {
        if (ways == null) return@LaunchedEffect
        onClose()
        if (ways.isNotEmpty() && !openFirstWay(context, ways)) {
            Toast.makeText(context, R.string.unable_to_open_link, Toast.LENGTH_SHORT).show()
        }
    }
}

/** The page itself. The view outlives this place on screen, so it is only lent to it. */
@Composable
private fun PageView(view: WebView) {
    key(view) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                FrameLayout(context).apply {
                    (view.parent as? ViewGroup)?.removeView(view)
                    addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
            },
            onRelease = { it.removeAllViews() },
        )
    }
}

/**
 * Pages with messages or a sign-in stay out of screenshots and the recents list, by the rule the site
 * tabs follow. The setting for the whole app is applied elsewhere.
 */
@Composable
private fun HideFromScreenshots(address: String?) {
    LaunchedEffect(Unit) { LiveWebPrivateScreens.markWebContentShown() }
    val needsSecure = hardenedBrowserNeedsSecureWindow(address)
    DisposableEffect(needsSecure) {
        val owner = Any()
        LiveWebPrivateScreens.update(owner, needsSecure)
        onDispose { LiveWebPrivateScreens.update(owner, false) }
    }
}

@Composable
private fun rememberBarActions(
    page: BrowserPage,
    state: BrowserState,
    onShield: () -> Unit,
    onClose: () -> Unit,
): BrowserBarActions {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val settings = remember { koinGet<SettingsRepository>() }
    val address = state.address
    return BrowserBarActions(
        onClose = onClose,
        onShield = onShield,
        onReload = page::reload,
        onOpenOutside = { openOutside(context, state.outsideAddress, onClose) },
        // Links to a site with a tab of its own in Crux open there all the same, so this would be an empty promise.
        onAlwaysOutside =
            state.site.takeUnless(::opensInItsOwnTab)?.let { site ->
                {
                    scope.launch {
                        settings.updateAppSettings {
                            copy(linkOpenDefaults = linkOpenDefaults.upsert(site, LinkOpenDefaultMethod.Browser))
                        }
                        Toast.makeText(context, context.getString(R.string.ux_browser_always_outside_done, site), Toast.LENGTH_LONG).show()
                        openOutside(context, state.outsideAddress, onClose)
                    }
                }
            },
        onReader =
            address?.takeIf { state.pane == BrowserPane.Page && isReaderEligibleUrl(it) }?.let {
                { openFirstWay(context, listOf(LinkWay.Reader(it))) }
            },
        onShare = { shareLink(context, address, state.title) },
        onCopy = {
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(state.title, linkToShare(context, address))))
                // Android 13 and newer say so themselves.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, R.string.ux_browser_copied, Toast.LENGTH_SHORT).show()
                }
            }
        },
    )
}

@Composable
private fun PageShieldSheet(
    page: BrowserPage,
    state: BrowserState,
    stopped: Int,
    onClose: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by remember(context) { PageBlockers.get(context) }.status.collectAsState()
    val comeByThemselves by remember(context) { SiteRulesPrefs.get(context) }.enabled.collectAsState()
    var failed by remember { mutableStateOf(false) }
    ShieldSheet(
        facts =
            ShieldFacts(
                site = state.site,
                blocking = state.blocking,
                stopped = stopped,
                blocker = blockerLine(status, comeByThemselves, failed),
                listsFrom = status.listsUpdatedAtMs,
                lists = status.lists,
            ),
        actions =
            ShieldActions(
                onBlock = page::setBlocking,
                onGetLists = {
                    failed = false
                    scope.launch { failed = !PageBlockers.updateNow(context) }
                },
                onReloadWithout = { page.setBlocking(false) },
                onOpenOutside = { openOutside(context, state.outsideAddress, onClose) },
            ),
        onDismiss = onDismiss,
    )
}

/** Hands the page to the person's own browser. This one has done its part then and closes. */
private fun openOutside(
    context: Context,
    address: String?,
    onClose: () -> Unit,
) {
    if (address != null && openInSystemBrowser(context, address)) onClose()
}

/** [address] as it is shared or copied: without its tracking, unless the person turned link cleaning off. */
internal fun linkToShare(
    context: Context,
    address: String?,
): String {
    val clean = LiveWebPrivacyStore.get(context).settings.value.cleanOutgoingLinks
    return address.orEmpty().let { if (clean) cleanLinkToShare(it) else it }
}

private fun shareLink(
    context: Context,
    address: String?,
    title: String,
) {
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, linkToShare(context, address))
            .apply { if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TITLE, title) }
    if (!startOutside(context, Intent.createChooser(send, null))) {
        Toast.makeText(context, R.string.unable_to_open_link, Toast.LENGTH_SHORT).show()
    }
}
