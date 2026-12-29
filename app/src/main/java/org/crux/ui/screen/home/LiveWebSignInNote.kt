package org.crux.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.crux.R
import java.net.URI

/** True on a page of Mastodon that is read signed out, and not on the pages where one signs in. */
internal fun showsSignInNote(
    site: LiveWebSite,
    signedIn: Boolean,
    url: String?,
): Boolean {
    if (site != LiveWebSite.Mastodon || signedIn) return false
    val host = url?.let { runCatching { URI(it).host }.getOrNull() } ?: return false
    return site.allows(host) && !LiveWebSessionState.isAuthOrLoginUrl(url)
}

/**
 * Mastodon's signed-out page offers "Sign up" and keeps "Log in" in its menu, and a tap on reply or boost asks which
 * server one uses. This is the way straight to the sign-in page.
 */
@Composable
internal fun SignInNote(
    site: LiveWebSite,
    page: LiveWebPage,
    modifier: Modifier = Modifier,
) {
    if (page.isSignInNoteDismissed || !showsSignInNote(site, page.isSignedIn, page.currentUrl)) return
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            Text(
                text = stringResource(R.string.live_web_mastodon_signed_out),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(end = 8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { page.isSignInNoteDismissed = true }) {
                    Text(stringResource(R.string.calm_not_now))
                }
                TextButton(onClick = { page.webView.loadUrl(site.loginUrl) }) {
                    Text(stringResource(R.string.crux_action_sign_in))
                }
            }
        }
    }
}
