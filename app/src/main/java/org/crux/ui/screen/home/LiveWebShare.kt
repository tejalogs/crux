package org.crux.ui.screen.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URLEncoder
import org.crux.R
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.CruxTopAppBar
import org.crux.ui.screen.crux.CruxPlatform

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
        SiteLoadProgress(page, Modifier.align(Alignment.TopCenter))
        if (page.loadError != null) {
            SiteLoadErrorPane(site = site, onRetry = { page.webView.reload() })
        }
        FullscreenWebVideoOverlay(page = page)
    }
}
