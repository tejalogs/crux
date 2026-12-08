package org.crux.ui.screen.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.webkit.WebViewCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.crux.R

private const val KEY_SHARED_STORE_NOTICE_SEEN = "shared_store_notice_seen"

/**
 * The note shows only where WebView has no profiles, only once, only on the tab in front and only
 * after App Lock opens, so it never sits over a fullscreen video or an error page.
 */
internal fun shouldShowSharedStoreNotice(
    multiProfileSupported: Boolean,
    seen: Boolean,
    visible: Boolean,
    unlocked: Boolean,
    covered: Boolean,
): Boolean = !multiProfileSupported && !seen && visible && unlocked && !covered

internal const val DEFAULT_WEBVIEW_PACKAGE = "com.google.android.webview"

/** On Android 7-9 the provider can be Chrome, so the link uses whichever package WebView reports. */
internal fun webViewUpdatePackage(current: String?): String =
    current?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_WEBVIEW_PACKAGE

/** Store app first, then the web page for phones with no Play Store app. */
internal fun webViewStoreUris(pkg: String): List<String> =
    listOf("market://details?id=$pkg", "https://play.google.com/store/apps/details?id=$pkg")

/** Opens the store page of the WebView in use. Does nothing if no app can show it. */
internal fun openWebViewUpdate(context: Context) {
    val pkg =
        webViewUpdatePackage(
            runCatching { WebViewCompat.getCurrentWebViewPackage(context)?.packageName }.getOrNull(),
        )
    for (uri in webViewStoreUris(pkg)) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // No store app for this link; try the web one.
        }
    }
}

/**
 * Whether the person has seen the shared-store note. One process-wide flow, not remember: every
 * site's tab is composed in the pager, so dismissing on X must also hide it on Reddit.
 */
internal object SharedStoreNotice {
    private var flow: MutableStateFlow<Boolean>? = null

    fun seen(context: Context): StateFlow<Boolean> =
        synchronized(this) {
            flow ?: MutableStateFlow(prefs(context).getBoolean(KEY_SHARED_STORE_NOTICE_SEEN, false))
                .also { flow = it }
        }

    fun markSeen(context: Context) {
        prefs(context).edit { putBoolean(KEY_SHARED_STORE_NOTICE_SEEN, true) }
        synchronized(this) {
            val current = flow
            if (current == null) flow = MutableStateFlow(true) else current.value = true
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(ISOLATION_PREFS, Context.MODE_PRIVATE)
}

/** Tells the person, once, that on this WebView all sites share one cookie store. */
@Composable
internal fun SharedStoreNote(
    onDismiss: () -> Unit,
    onUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.live_web_shared_store_note_title)
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                // A pane title is announced when the note appears.
                .semantics { paneTitle = title },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 8.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.live_web_shared_store_note_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.live_web_shared_store_note_dismiss))
                }
                TextButton(onClick = onUpdate) {
                    Text(stringResource(R.string.live_web_shared_store_note_update))
                }
            }
        }
    }
}
