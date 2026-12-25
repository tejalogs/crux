package org.crux.ui.screen.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.ui.component.CruxScaffold

/** Below this the line would look stuck; a page that has started to load always shows a little. */
private const val LEAST_SHOWN_PROGRESS = 0.05f

/**
 * Everything around a page in Crux's browser: the bar, the thin line while it loads, the note on a
 * sign-in, and what stands in for a page that is not there. [page] draws the page itself, so the
 * rest can be looked at and tested without a WebView.
 */
@Composable
internal fun BrowserFrame(
    state: BrowserState,
    stopped: () -> Int,
    actions: BrowserBarActions,
    onOpenTyped: (String) -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable () -> Unit,
) {
    CruxScaffold(
        modifier = modifier,
        topBar = { BrowserBar(state, stopped, actions) },
    ) { contentPadding ->
        // The keyboard covers Android's own buttons, so their height is not left free a second time.
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding).consumeWindowInsets(contentPadding).imePadding()) {
            when (state.pane) {
                BrowserPane.Page -> {
                    page()
                    if (!state.visible) NothingYet()
                }
                BrowserPane.Start -> BrowserStart(onOpen = onOpenTyped)
                else -> BrowserTrouble(state, onAgain = actions.onReload, onOpenOutside = actions.onOpenOutside)
            }
            LoadingLine(state)
            SignInNoteFor(state, actions.onOpenOutside, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * Lies over a WebView that has drawn nothing yet. Giving the view itself the app's color would do
 * the same, but pages that name no background keep it, and in dark mode their letters are black.
 */
@Composable
private fun NothingYet() = Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))

@Composable
private fun LoadingLine(state: BrowserState) {
    val loading = stringResource(R.string.ux_browser_loading)
    AnimatedVisibility(visible = state.progress != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            // While the line fades out there is no number any more, and the page is there.
            progress = { state.progress?.let { (it / 100f).coerceIn(LEAST_SHOWN_PROGRESS, 1f) } ?: 1f },
            trackColor = Color.Transparent,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(2.dp).semantics { contentDescription = loading },
        )
    }
}

/** Shown once per site, and gone for good when the person has read it. */
@Composable
private fun SignInNoteFor(
    state: BrowserState,
    onOpenOutside: () -> Unit,
    modifier: Modifier,
) {
    var dismissedOn by rememberSaveable { mutableStateOf("") }
    AnimatedVisibility(
        visible = state.pane == BrowserPane.Page && state.looksLikeSignIn && state.site != dismissedOn,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.padding(12.dp),
    ) {
        SignInNote(onOpenOutside = onOpenOutside, onDismiss = { dismissedOn = state.site })
    }
}
