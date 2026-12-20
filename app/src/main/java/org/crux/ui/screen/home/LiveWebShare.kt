package org.crux.ui.screen.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.RotateRight
import compose.icons.fontawesomeicons.solid.WandMagicSparkles
import java.net.URLEncoder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.common.OfflineMediaPrefetcher
import org.crux.data.readinglist.ReadingListRepository
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.CruxTopAppBar
import org.crux.ui.component.FAIcon
import org.crux.ui.lock.AppLock
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.LocalCruxConnections
import org.crux.ui.screen.crux.PlatformBadge
import org.crux.ui.screen.crux.hasSession
import org.koin.compose.koinInject

/** Sites the post panel can open a ready-to-post composer on. Instagram opens home with caption copied to clipboard. */
internal val LIVE_SHARE_SITES: List<LiveWebSite>
    get() = CruxPlatform.shareTargets.mapNotNull { it.site }

/** Display name shown in the post walk-through. */
internal val LiveWebSite.label: String
    get() = CruxPlatform.forSite(this).displayName

private fun String.encoded(): String = URLEncoder.encode(this, "UTF-8").replace("+", "%20")

/**
 * The site's own share link. It only fills in the composer: the person always presses Post
 * themselves, because automating that inside a logged-in account is what gets accounts flagged.
 */
internal fun LiveWebSite.shareUrl(
    text: String,
    url: String,
): String? =
    when (this) {
        LiveWebSite.X -> {
            buildString {
                append("https://x.com/intent/post?text=").append(text.encoded())
                if (url.isNotBlank()) append("&url=").append(url.encoded())
            }
        }

        LiveWebSite.LinkedIn -> {
            val body = listOf(text, url).filter { it.isNotBlank() }.joinToString("\n\n")
            "https://www.linkedin.com/feed/?shareActive=true&text=${body.encoded()}"
        }

        LiveWebSite.Reddit -> {
            val title = redditTitle(text).encoded()
            if (url.isBlank()) {
                val body = redditBody(text)
                buildString {
                    append("https://www.reddit.com/submit?title=").append(title)
                    if (body.isNotEmpty()) append("&text=").append(body.encoded())
                }
            } else {
                "https://www.reddit.com/submit?title=$title&url=${url.encoded()}"
            }
        }

        LiveWebSite.Instagram -> {
            null
        }

        LiveWebSite.Mastodon -> {
            val body = listOf(text, url).filter { it.isNotBlank() }.joinToString("\n\n")
            "https://mastodon.social/share?text=${body.encoded()}"
        }
    }

private const val REDDIT_TITLE_LIMIT = 300

private fun redditTitle(text: String): String = text.lineSequence().first().trim().take(REDDIT_TITLE_LIMIT)

/** Everything after the title line, so the title is never repeated in the body. */
internal fun redditBody(text: String): String = text.lineSequence().drop(1).joinToString("\n").trim()

/** Why Crux put text on the clipboard for a share step; picks the hint shown above the page. */
internal enum class ShareClipboardKind { InstagramCaption, RedditFirstComment, LinkedInPaste }

/** Text copied for the person to paste themselves, and why. Crux never pastes or posts for them. */
internal data class ShareClipboard(
    val kind: ShareClipboardKind,
    val text: String,
)

/**
 * What to put on the clipboard for [this] site's step, or null when the share link carries it all.
 * Instagram has no share link at all. A Reddit link post cannot carry a body, so it goes to the
 * clipboard for the first comment. LinkedIn's prefill is not reliable, so its text is copied too.
 */
internal fun LiveWebSite.shareClipboard(
    text: String,
    url: String,
): ShareClipboard? =
    when (this) {
        LiveWebSite.Instagram -> {
            text.takeIf { it.isNotBlank() }?.let { ShareClipboard(ShareClipboardKind.InstagramCaption, it) }
        }

        LiveWebSite.Reddit -> {
            redditBody(text).takeIf { url.isNotBlank() && it.isNotEmpty() }?.let {
                ShareClipboard(ShareClipboardKind.RedditFirstComment, it)
            }
        }

        LiveWebSite.LinkedIn -> {
            listOf(text, url).filter { it.isNotBlank() }.joinToString("\n\n").takeIf { it.isNotEmpty() }?.let {
                ShareClipboard(ShareClipboardKind.LinkedInPaste, it)
            }
        }

        else -> {
            null
        }
    }

private fun copyToClipboard(
    context: Context,
    text: String,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Crux Post", text))
}

/**
 * Where Back goes in the walk-through: the previous site while there is one, otherwise out.
 * Returns the new index, or null to leave the flow.
 */
internal fun stepBackIndex(index: Int): Int? = if (index > 0) index - 1 else null

/** Leaving from the first site would drop the post text, so that asks first (unless there is none). */
internal fun shareLeaveNeedsConfirm(
    index: Int,
    text: String,
): Boolean = index == 0 && text.isNotBlank()

/** How often the sign-in screen checks whether the person has finished signing in. */
private const val SIGN_IN_POLL_MS = 1_000L

/**
 * Whether closing a separate page of a site should reload that site's home tab: only when the
 * person signed in or out there. Any other visit leaves the home tab's feed and place alone.
 */
internal fun shouldReloadHomeTab(
    signedInBefore: Boolean,
    signedInAfter: Boolean,
): Boolean = signedInBefore != signedInAfter

/** Walks through the chosen sites one at a time, each with its composer already filled in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiveShareScreen(
    siteNames: List<String>,
    text: String,
    url: String,
    slidesSaved: Boolean,
    onBack: () -> Unit,
) {
    val sites = remember(siteNames) { siteNames.mapNotNull { name -> LiveWebSite.fromName(name) } }
    var index by rememberSaveable { mutableIntStateOf(0) }
    // The text can be fixed between sites without leaving the walk-through.
    var currentText by rememberSaveable(text) { mutableStateOf(text) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val site = sites.getOrNull(index)
    if (site == null) {
        DisposableEffect(Unit) {
            onBack()
            onDispose { }
        }
        return
    }
    val context = LocalContext.current
    val slidesHint = stringResource(R.string.live_share_slides_hint)
    DisposableEffect(slidesSaved) {
        if (slidesSaved) Toast.makeText(context, slidesHint, Toast.LENGTH_LONG).show()
        onDispose { }
    }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val stepBack = {
        val previous = stepBackIndex(index)
        when {
            previous != null -> index = previous
            shareLeaveNeedsConfirm(index, currentText) -> confirmLeave = true
            else -> onBack()
        }
    }
    // Registered before the page's own handler, so the page's history is walked first.
    BackHandler(enabled = index > 0 || shareLeaveNeedsConfirm(index, currentText)) { stepBack() }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.crux_compose_discard_title)) },
            text = { Text(stringResource(R.string.live_share_leave_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onBack()
                }) { Text(stringResource(R.string.crux_compose_discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) {
                    Text(stringResource(R.string.crux_compose_discard_keep))
                }
            },
        )
    }
    if (editing) {
        EditShareTextDialog(
            initial = currentText,
            onSave = {
                currentText = it
                editing = false
            },
            onCancel = { editing = false },
        )
    }
    CruxScaffold(
        topBar = {
            CruxTopAppBar(
                title = { Text(text = stringResource(R.string.live_share_step, site.label, index + 1, sites.size)) },
                navigationIcon = { BackButton(onBack = { stepBack() }) },
                actions = {
                    TextButton(onClick = { index += 1 }) {
                        Text(
                            text =
                                stringResource(
                                    if (index == sites.lastIndex) R.string.live_share_done else R.string.live_share_next,
                                ),
                        )
                    }
                },
            )
        },
    ) { contentPadding ->
        // A fresh page and view per site (and per edit), so each composer opens with this post's text.
        key(site, currentText) {
            val page =
                remember {
                    LiveWebPage(site, context, startUrl = site.shareUrl(currentText, url) ?: site.homeUrl)
                }
            BindFileChooser(page)
            WebSessionLifecycleSuspender(webView = page.webView, isVisible = true)
            val webBackgroundColor = MaterialTheme.colorScheme.background.toArgb()
            LaunchedEffect(page, webBackgroundColor) {
                page.webView.setBackgroundColor(webBackgroundColor)
            }
            BackHandler(enabled = page.customVideoView != null || page.canGoBack) {
                if (page.customVideoView != null) {
                    page.exitFullscreenVideo()
                } else {
                    page.goBack()
                }
            }
            val clipboard = remember(site, currentText, url) { site.shareClipboard(currentText, url) }
            var hintVisible by remember { mutableStateOf(clipboard != null) }
            LaunchedEffect(clipboard) {
                clipboard?.let { copyToClipboard(context, it.text) }
            }
            DisposableEffect(page) {
                onDispose { page.destroy() }
            }
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .imePadding(),
            ) {
                ShareStepControls(
                    canGoPrevious = index > 0,
                    onPrevious = { stepBack() },
                    onEditText = { editing = true },
                )
                if (clipboard != null && hintVisible) {
                    ShareClipboardBar(
                        kind = clipboard.kind,
                        onCopyAgain = { copyToClipboard(context, clipboard.text) },
                        onDismiss = { hintVisible = false },
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    SharePageContent(page = page, site = site)
                }
            }
        }
    }
}

@Composable
private fun ShareStepControls(
    canGoPrevious: Boolean,
    onPrevious: () -> Unit,
    onEditText: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canGoPrevious) {
            TextButton(onClick = onPrevious) { Text(stringResource(R.string.live_share_previous)) }
        }
        Spacer(modifier = Modifier.weight(1f))
        TextButton(onClick = onEditText) { Text(stringResource(R.string.live_share_edit_text)) }
    }
}

/** Stays until dismissed, so the hint outlives a toast and the text can be copied again. */
@Composable
private fun ShareClipboardBar(
    kind: ShareClipboardKind,
    onCopyAgain: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    stringResource(
                        when (kind) {
                            ShareClipboardKind.InstagramCaption -> R.string.live_share_instagram_hint
                            ShareClipboardKind.RedditFirstComment -> R.string.live_share_reddit_hint
                            ShareClipboardKind.LinkedInPaste -> R.string.live_share_linkedin_hint
                        },
                    ),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onCopyAgain) { Text(stringResource(R.string.live_share_copy_again)) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.live_share_hint_dismiss)) }
        }
    }
}

@Composable
private fun EditShareTextDialog(
    initial: String,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.live_share_edit_text)) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft.trim()) }, enabled = draft.isNotBlank()) {
                Text(stringResource(R.string.live_share_edit_apply))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun SharePageContent(
    page: LiveWebPage,
    site: LiveWebSite,
) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { viewContext ->
            FrameLayout(viewContext).apply {
                addView(
                    page.webView,
                    ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                )
            }
        },
        onRelease = { it.removeAllViews() },
    )
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = page.isLoading && page.loadError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        ) {
            LinearProgressIndicator(
                progress = { (page.loadProgress / 100f).coerceIn(0.08f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp),
            )
        }
        if (page.loadError != null) {
            ShareLoadError(page = page, site = site)
        }
        FullscreenWebVideoOverlay(page = page)
    }
}

@Composable
private fun ShareLoadError(
    page: LiveWebPage,
    site: LiveWebSite,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PlatformBadge(platform = CruxPlatform.forSite(site), size = 56.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.crux_web_error_title, site.label),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.crux_web_error_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(20.dp))
            FilledTonalButton(onClick = { page.webView.reload() }) {
                FAIcon(
                    imageVector = FontAwesomeIcons.Solid.RotateRight,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.crux_web_error_retry))
            }
        }
    }
}

/**
 * A platform's real site on its own page, used to sign in or browse outside the home pills.
 * Shares the site's isolated cookie jar with its home tab, which is reloaded on the way out only
 * if the person signed in or out here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiveWebScreen(
    siteName: String,
    onBack: () -> Unit,
    initialUrl: String? = null,
    forSignIn: Boolean = false,
) {
    val site = remember(siteName) { LiveWebSite.fromName(siteName) }
    if (site == null) {
        DisposableEffect(Unit) {
            onBack()
            onDispose { }
        }
        return
    }
    val context = LocalContext.current
    val pages = LocalLiveWebPages.current
    val connections = LocalCruxConnections.current
    val customUrl =
        remember(site, initialUrl) {
            initialUrl
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { raw ->
                    val sanitized = sanitizeSiteInitialUrl(site, raw)
                    sanitized.takeIf { it != site.startUrlForSession() || raw.equals(it, ignoreCase = true) }
                }
        }
    val startUrl =
        remember(site, customUrl, forSignIn) {
            when {
                customUrl != null -> customUrl
                forSignIn && !site.hasSession() -> site.loginUrl
                else -> site.startUrlForSession()
            }
        }
    val autoReturnOnSignIn =
        remember(site, customUrl, forSignIn) {
            forSignIn || (customUrl != null && LiveWebSessionState.isAuthOrLoginUrl(customUrl) && !site.hasSession())
        }
    // Whether the site was signed in when this screen opened: the home tab is reloaded on the way
    // out only if that changed here, so opening a link never reshuffles its feed or scroll.
    val signedInAtOpen = remember(site) { site.hasSession() }
    key(site, startUrl) {
        val ownsPage = (customUrl != null && !forSignIn) || pages == null
        var crashGeneration by remember(site, startUrl) { mutableIntStateOf(0) }
        var stoppedWaitingForTap by remember(site, startUrl) { mutableStateOf(false) }
        var buildAttempt by remember(site, startUrl) { mutableIntStateOf(0) }
        // Loss times for a page this screen owns; a shared page keeps its log in the pages holder.
        var ownCrashTimes by remember(site, startUrl) { mutableStateOf(emptyList<Long>()) }
        // After Reload, an owned page opens the site's start page instead of the link that crashed.
        var restartFromStart by remember(site, startUrl) { mutableStateOf(false) }
        // A real crash may come from the saved deep link; Android reclaiming memory does not.
        var lastLossWasCrash by remember(site, startUrl) { mutableStateOf(true) }
        if (stoppedWaitingForTap) {
            RendererStoppedScreen(site = site, onBack = onBack) {
                if (ownsPage) {
                    // This screen's own page: the home tab's saved place has nothing to do with it.
                    restartFromStart = true
                    ownCrashTimes = emptyList()
                } else {
                    // After a crash, from the site's start page, not the saved deep link that may
                    // have caused it. After a memory reclaim the person keeps their place.
                    if (lastLossWasCrash) LiveWebSessionState.clear(context, site)
                    pages?.forgetRendererLoss(site)
                }
                stoppedWaitingForTap = false
                crashGeneration += 1
            }
        } else {
            val page =
                remember(site, startUrl, pages, crashGeneration, buildAttempt) {
                    try {
                        if (!ownsPage && pages != null) {
                            pages.page(site, context)
                        } else {
                            LiveWebPage(site, context, startUrl = if (restartFromStart) site.startUrlForSession() else startUrl)
                        }
                    } catch (e: RuntimeException) {
                        null
                    }
                }
            if (page == null) {
                RendererStoppedScreen(site = site, onBack = onBack, unavailable = true) { buildAttempt += 1 }
            } else {
                LaunchedEffect(page.rendererCrashed) {
                    if (page.rendererCrashed) {
                        lastLossWasCrash = page.rendererDidCrash
                        val action =
                            if (!ownsPage && pages != null) {
                                pages.onRendererGone(site, page.rendererDidCrash)
                            } else {
                                page.destroy()
                                val nowMs = System.currentTimeMillis()
                                ownCrashTimes = RendererRecovery.record(ownCrashTimes, nowMs)
                                RendererRecovery.decide(ownCrashTimes, nowMs)
                            }
                        // The first loss rebuilds the screen the person is looking at; a repeat waits for a tap.
                        if (action == RendererRecoveryAction.Rebuild) {
                            crashGeneration += 1
                        } else {
                            stoppedWaitingForTap = true
                        }
                    }
                }
                LaunchedEffect(page, site, forSignIn) {
                    if (forSignIn && !site.hasSession()) {
                        val current = page.webView.url
                        if (!LiveWebSessionState.isAuthOrLoginUrl(current) || isExternalOAuthUrl(current)) {
                            page.webView.loadUrl(site.loginUrl)
                        }
                    }
                }
                LaunchedEffect(site, page, autoReturnOnSignIn) {
                    if (!autoReturnOnSignIn) return@LaunchedEffect
                    // getCookie sees cookies as soon as the page sets them, so the poll needs no flush.
                    while (true) {
                        if (site.hasSession()) {
                            // Once, so the new sign-in reaches disk even if the app is killed right away.
                            runCatching { site.cookieManager().flush() }
                            delay(350L)
                            // A page this screen owns is destroyed on the way out, which reloads the
                            // home tab because the signed-in state changed.
                            if (!ownsPage) page.webView.loadUrl(site.homeUrl)
                            connections?.refresh()
                            Toast.makeText(context, "Signed in to ${site.label}", Toast.LENGTH_SHORT).show()
                            onBack()
                            break
                        }
                        delay(SIGN_IN_POLL_MS)
                    }
                }
                var pendingBookmarkPost by remember { mutableStateOf<ExtractedSocialPost?>(null) }
                val privacyStore = remember(context) { LiveWebPrivacyStore.get(context) }
                val privacySettings by privacyStore.settings.collectAsState()
                val nativeBookmarkMode by rememberUpdatedState(privacySettings.nativeBookmarkMode)
                val bookmarkRepository = koinInject<ReadingListRepository>()
                val bookmarkScope = rememberCoroutineScope()
                val savedToCruxMsg = stringResource(R.string.linkedin_reading_list_saved)
                val saveFailedMsg = stringResource(R.string.reading_list_save_failed)
                DisposableEffect(page, site) {
                    // Same Ask / Always / Off rule as home tabs; Ask opens the sheet here (no snackbar host).
                    val trigger = {
                        val reaction = nativeBookmarkReactionFor(site, nativeBookmarkMode)
                        if (reaction != NativeBookmarkReaction.Ignore) {
                            extractPostFromWebView(site, page.webView) { extracted ->
                                if (!AppLock.isUnlocked) return@extractPostFromWebView
                                if (reaction == NativeBookmarkReaction.SaveSilently) {
                                    bookmarkScope.launch {
                                        val saved =
                                            saveNativeBookmarkSilently(
                                                repository = bookmarkRepository,
                                                prefetcher = OfflineMediaPrefetcher(context),
                                                post = extracted,
                                            )
                                        Toast.makeText(context, if (saved) savedToCruxMsg else saveFailedMsg, Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    pendingBookmarkPost = extracted
                                }
                            }
                        }
                    }
                    page.onNativeBookmarkTap = trigger
                    onDispose {
                        if (page.onNativeBookmarkTap === trigger) page.onNativeBookmarkTap = null
                    }
                }
                val smartReply = rememberSmartReplyAction(site, page)
                pendingBookmarkPost?.let { postToSave ->
                    SaveToBookmarkFolderSheet(
                        post = postToSave,
                        onDismiss = { pendingBookmarkPost = null },
                        onSmartReply = if (site.smartReplies) smartReply else null,
                    )
                }
                CruxScaffold(
                    topBar = {
                        CruxTopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    PlatformBadge(platform = CruxPlatform.forSite(site), size = 28.dp)
                                    Column {
                                        Text(
                                            text = if (autoReturnOnSignIn) "Sign in to ${site.label}" else site.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val subtitle =
                                            if (autoReturnOnSignIn) {
                                                "Returns automatically once signed in"
                                            } else {
                                                formatCompactHostPath(page.currentUrl)
                                            }
                                        if (subtitle != null) {
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            },
                            navigationIcon = {
                                BackButton(
                                    onBack = {
                                        if (page.customVideoView != null) {
                                            page.exitFullscreenVideo()
                                        } else if (isExternalOAuthUrl(page.webView.url)) {
                                            page.goBack()
                                        } else {
                                            onBack()
                                        }
                                    },
                                )
                            },
                            actions = {
                                if (autoReturnOnSignIn) {
                                    IconButton(onClick = { page.webView.reload() }) {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.RotateRight,
                                            contentDescription = stringResource(R.string.web_nav_reload),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    if (site.smartReplies) {
                                        IconButton(onClick = smartReply) {
                                            FAIcon(
                                                imageVector = FontAwesomeIcons.Solid.WandMagicSparkles,
                                                contentDescription = stringResource(R.string.live_web_smart_reply),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            extractPostFromWebView(site, page.webView) { extracted ->
                                                pendingBookmarkPost = extracted
                                            }
                                        },
                                    ) {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.Bookmark,
                                            contentDescription = "Save to Bookmark Folder",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                        )
                    },
                ) { contentPadding ->
                    BindFileChooser(page)
                    WebSessionLifecycleSuspender(webView = page.webView, isVisible = true)
                    val webBackgroundColor = MaterialTheme.colorScheme.background.toArgb()
                    LaunchedEffect(page, webBackgroundColor) {
                        page.webView.setBackgroundColor(webBackgroundColor)
                    }
                    BackHandler(enabled = page.customVideoView != null || page.canGoBack) {
                        if (page.customVideoView != null) {
                            page.exitFullscreenVideo()
                        } else {
                            page.goBack()
                        }
                    }
                    DisposableEffect(page, ownsPage) {
                        onDispose {
                            (page.webView.parent as? ViewGroup)?.removeView(page.webView)
                            if (ownsPage) {
                                page.destroy()
                                if (shouldReloadHomeTab(signedInAtOpen, site.hasSession())) pages?.reload(site)
                            } else if (site.hasSession() && LiveWebSessionState.isAuthOrLoginUrl(page.webView.url)) {
                                page.webView.loadUrl(site.homeUrl)
                            } else if (!site.hasSession() && isExternalOAuthUrl(page.webView.url)) {
                                page.webView.loadUrl(site.startUrlForSession())
                            }
                        }
                    }
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(contentPadding)
                                .imePadding(),
                    ) {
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
                        AnimatedVisibility(
                            visible = page.isLoading && page.loadError == null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier =
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth(),
                        ) {
                            LinearProgressIndicator(
                                progress = { (page.loadProgress / 100f).coerceIn(0.08f, 1f) },
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(2.dp),
                            )
                        }
                        AnimatedVisibility(
                            visible = !page.hasLoadedOnce && page.isLoading && page.loadProgress < 75 && page.loadError == null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background,
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    PlatformBadge(platform = CruxPlatform.forSite(site), size = 56.dp)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.5.dp,
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Opening ${site.label}…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (page.loadError != null) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background,
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    PlatformBadge(platform = CruxPlatform.forSite(site), size = 56.dp)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = stringResource(R.string.crux_web_error_title, site.label),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.crux_web_error_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(modifier = Modifier.height(20.dp))
                                    FilledTonalButton(onClick = { page.webView.reload() }) {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.RotateRight,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.crux_web_error_retry))
                                    }
                                }
                            }
                        }
                        FullscreenWebVideoOverlay(page = page)
                    }
                }
            }
        }
    }
}
