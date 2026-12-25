package org.crux.ui.screen.rss

import android.content.Context
import android.content.SharedPreferences
import android.view.View
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.crux.R

private const val HINT_PREFS = "reader_settings"
private const val KEY_PAGE_HINT_SEEN = "page_hint_seen"

/** How long the screen stays on after a page turn: long enough for a slow page, not for a phone put down. */
internal const val READER_SCREEN_ON_MILLIS: Long = 5 * 60 * 1000L

/** Whether the note that explains how pages turn still has to be shown. It is shown once. */
internal class ReaderPageHint(
    private val prefs: SharedPreferences,
) {
    var isDue: Boolean by mutableStateOf(!prefs.getBoolean(KEY_PAGE_HINT_SEEN, false))
        private set

    fun seen() {
        if (!isDue) return
        isDue = false
        prefs.edit { putBoolean(KEY_PAGE_HINT_SEEN, true) }
    }
}

@Composable
internal fun rememberReaderPageHint(): ReaderPageHint {
    val context = LocalContext.current.applicationContext
    return remember(context) { ReaderPageHint(context.getSharedPreferences(HINT_PREFS, Context.MODE_PRIVATE)) }
}

/** Says where to tap in Pages mode: the edges turn pages and hide the bar, and nothing else shows it. */
@Composable
internal fun ReaderPageHintNote(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                // A tap on the note is not a tap on the page behind it.
                .pointerInput(Unit) { detectTapGestures {} }
                .semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            Text(text = stringResource(R.string.reader_page_hint_title), style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(R.string.reader_page_hint_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, end = 8.dp),
            )
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.live_web_shared_store_note_dismiss))
            }
        }
    }
}

/** Keeps the screen on while pages are being turned, and lets it switch off once nobody has for a while. */
@Composable
internal fun KeepScreenOnWhileTurningPages(
    view: View,
    paged: Boolean,
    scrollState: ScrollState,
) {
    LaunchedEffect(view, paged, scrollState) {
        if (!paged) {
            view.keepScreenOn = false
            return@LaunchedEffect
        }
        snapshotFlow { scrollState.value }.collectLatest {
            view.keepScreenOn = true
            delay(READER_SCREEN_ON_MILLIS)
            view.keepScreenOn = false
        }
    }
    DisposableEffect(view) {
        onDispose { view.keepScreenOn = false }
    }
}
