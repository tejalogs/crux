package org.crux.ui.screen.status.action

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Xmark
import kotlinx.coroutines.CancellationException
import org.crux.R
import org.crux.common.OnDeviceAI
import org.crux.data.ai.scribe.PostBrief
import org.crux.data.ai.scribe.PostShortener
import org.crux.data.ai.scribe.PostSource
import org.crux.data.ai.scribe.siteLabel
import org.crux.data.repository.DebugRepository
import org.crux.rss.RssRepository
import org.crux.ui.component.FAIcon
import org.crux.ui.component.SheetDismissGuard
import org.crux.ui.route.Route
import org.crux.ui.theme.screenHorizontalPadding
import org.koin.compose.koinInject

/**
 * A post and slides made from an article or a saved post, ready to share without any typing. Every
 * word can be changed. The person sends it themselves: Crux posts nothing.
 *
 * @param requestKey finds the text in [PostRequests]; [title] and [url] serve when it is gone from there.
 */
@Composable
internal fun PostFromArticleSheet(
    requestKey: String,
    title: String,
    url: String,
    navigate: (Route) -> Unit,
    onBack: () -> Unit,
    dismissGuard: SheetDismissGuard? = null,
) {
    val request = remember(requestKey) { PostRequests.get(requestKey) }
    if (request == null) {
        PostTextGone(title = title, url = url, navigate = navigate, onBack = onBack)
        return
    }
    val context = LocalContext.current
    val shortener = rememberShortener()
    PostFromArticle(
        request = request,
        shorten = shortener,
        recordPosted = { RssRepository.get(context).recordPosted(it) },
        navigate = navigate,
        onBack = onBack,
        dismissGuard = dismissGuard,
    )
}

/** Null when no model is on this phone, so that nothing offers what cannot be done. */
@Composable
private fun rememberShortener(): (suspend (PostBrief) -> PostBrief?)? {
    val onDeviceAI = koinInject<OnDeviceAI>()
    val hasModel by produceState(initialValue = false, onDeviceAI) {
        value =
            try {
                onDeviceAI.hasDownloadedModel()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugRepository.error(e)
                false
            }
    }
    return remember(onDeviceAI, hasModel) { if (hasModel) PostShortener(onDeviceAI)::shorten else null }
}

@Composable
internal fun PostFromArticle(
    request: PostRequest,
    shorten: (suspend (PostBrief) -> PostBrief?)?,
    recordPosted: suspend (link: String) -> Unit,
    navigate: (Route) -> Unit,
    onBack: () -> Unit,
    dismissGuard: SheetDismissGuard? = null,
) {
    val state = rememberPostSheetState(request, recordPosted)
    val closing = rememberCarefulClose(hasOwnWork = state.draft.hasOwnWork, dismissGuard = dismissGuard, onBack = onBack)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = screenHorizontalPadding)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        PostSheetHeader(source = state.source, isArticle = state.isArticle, onClose = closing.ask)
        val post = state.post
        if (post == null) {
            val working = stringResource(R.string.post_preparing)
            LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = working })
            return@Column
        }
        PostTextSection(state = state, post = post, shorten = shorten)
        PostSlidesSection(state = state, post = post)
        PostActionsSection(state = state, post = post, navigate = navigate, leave = closing.now)
    }
}

@Composable
private fun rememberPostSheetState(
    request: PostRequest,
    recordPosted: suspend (link: String) -> Unit,
): PostSheetState {
    val context = LocalContext.current
    val preferences = remember(context) { PostPreferences(context) }
    val draft = rememberSaveable(stateSaver = PostDraftSaver) { mutableStateOf(PostDraft(template = preferences.template)) }
    val byline = rememberSaveable { mutableStateOf(preferences.byline) }
    val record by rememberUpdatedState(recordPosted)
    val state = remember(request) { PostSheetState(request, draft, byline, preferences, recordPosted = { record(it) }) }
    LaunchedEffect(state) { state.readSource() }
    val post = state.post
    LaunchedEffect(state, post?.kind, post?.brief, state.draft.template) { state.makeSlides() }
    LaunchedEffect(state, state.deck, state.freshDeck) { state.measureSlides() }
    return state
}

/** The two ways out: asking first when something of theirs would be lost, or at once. */
private class SheetClose(
    val ask: () -> Unit,
    val now: () -> Unit,
)

@Composable
private fun rememberCarefulClose(
    hasOwnWork: Boolean,
    dismissGuard: SheetDismissGuard?,
    onBack: () -> Unit,
): SheetClose {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    val leave = {
        // The sheet refuses to hide while the guard is up.
        dismissGuard?.needsConfirm = false
        onBack()
    }
    BackHandler(enabled = hasOwnWork) { isAsking = true }
    DisposableEffect(dismissGuard, hasOwnWork) {
        dismissGuard?.needsConfirm = hasOwnWork
        dismissGuard?.onDismissBlocked = { isAsking = true }
        onDispose {
            dismissGuard?.needsConfirm = false
            dismissGuard?.onDismissBlocked = {}
        }
    }
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(stringResource(R.string.post_close_title)) },
            text = { Text(stringResource(R.string.post_close_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        isAsking = false
                        leave()
                    },
                ) { Text(stringResource(R.string.post_close)) }
            },
            dismissButton = { TextButton(onClick = { isAsking = false }) { Text(stringResource(R.string.crux_compose_discard_keep)) } },
        )
    }
    return SheetClose(ask = { if (hasOwnWork) isAsking = true else leave() }, now = leave)
}

@Composable
private fun PostSheetHeader(
    source: PostSource,
    isArticle: Boolean,
    onClose: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(if (isArticle) R.string.post_sheet_title else R.string.post_sheet_title_saved),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            val name = if (isArticle) source.title else source.author
            listOf(name, siteLabel(source)).filter { it.isNotBlank() }.distinct().forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        CloseButton(onClose)
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit) {
    IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
        FAIcon(
            imageVector = FontAwesomeIcons.Solid.Xmark,
            contentDescription = stringResource(R.string.post_close),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
