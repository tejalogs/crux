package org.crux.ui.screen.home

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.common.OfflineMediaPrefetcher
import org.crux.data.readinglist.ReadingListLoadProblem
import org.crux.data.readinglist.ReadingListRepository
import org.crux.ui.lock.AppLock
import org.koin.compose.koinInject

/** The words and the store a save needs, gathered once so the action itself stays short. */
private class NativeSave(
    val repository: ReadingListRepository,
    val prefetcher: OfflineMediaPrefetcher,
    val saved: String,
    val failed: String,
    val blocked: String,
    val offer: String,
    val offerAction: String,
) {
    suspend fun quietly(
        post: ExtractedSocialPost,
        host: SnackbarHostState,
    ) {
        val message =
            when {
                saveNativeBookmarkSilently(repository, prefetcher, post) -> saved
                repository.itemsLoadProblem.value == ReadingListLoadProblem.Blocked -> blocked
                else -> failed
            }
        host.showSnackbar(message, duration = SnackbarDuration.Short)
    }

    /** True when the person tapped the offer. */
    suspend fun offered(host: SnackbarHostState): Boolean =
        host.showSnackbar(offer, actionLabel = offerAction, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed
}

/**
 * What a tap on a site's own bookmark or save button does in Crux. The tap is only listened to: the
 * site saves as always, and the Ask / Always / Off setting decides whether Crux offers its own list.
 * [openSaveSheet] shows the folder sheet for the post.
 */
@Composable
internal fun rememberNativeBookmarkAction(
    site: LiveWebSite,
    page: LiveWebPage,
    snackbarHost: SnackbarHostState,
    openSaveSheet: (ExtractedSocialPost) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val store = remember(context) { LiveWebPrivacyStore.get(context) }
    val settings by store.settings.collectAsState()
    val mode by rememberUpdatedState(settings.nativeBookmarkMode)
    val latestOpenSheet by rememberUpdatedState(openSaveSheet)
    val scope = rememberCoroutineScope()
    val repository = koinInject<ReadingListRepository>()
    val save =
        NativeSave(
            repository = repository,
            prefetcher = remember(context) { OfflineMediaPrefetcher(context) },
            saved = stringResource(R.string.linkedin_reading_list_saved),
            failed = stringResource(R.string.reading_list_save_failed),
            blocked = stringResource(R.string.reading_list_load_blocked),
            offer = stringResource(R.string.web_native_bookmark_snackbar),
            offerAction = stringResource(R.string.web_native_bookmark_snackbar_action),
        )
    val latestSave by rememberUpdatedState(save)
    return remember(site, page, snackbarHost) {
        {
            val reaction = nativeBookmarkReactionFor(site, mode)
            if (reaction != NativeBookmarkReaction.Ignore) {
                extractPostFromWebView(site, page.webView) { post ->
                    // Reading the page takes a moment: drop an answer that lands after the app re-locked.
                    if (!AppLock.isUnlocked) return@extractPostFromWebView
                    if (reaction == null) {
                        // Outside X and Reddit the save sheet opens at once for the person to decide.
                        latestOpenSheet(post)
                        return@extractPostFromWebView
                    }
                    snackbarHost.currentSnackbarData?.dismiss()
                    scope.launch {
                        if (reaction == NativeBookmarkReaction.SaveSilently) {
                            latestSave.quietly(post, snackbarHost)
                        } else if (latestSave.offered(snackbarHost) && AppLock.isUnlocked) {
                            latestOpenSheet(post)
                        }
                    }
                }
            }
        }
    }
}
