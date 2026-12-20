package org.crux.ui.screen.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.PlatformBadge

/** Shown instead of a page whose renderer died more than once: nothing loads until the person taps. */
@Composable
internal fun RendererStoppedPane(
    site: LiveWebSite,
    contentPadding: PaddingValues,
    onReload: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PlatformBadge(platform = CruxPlatform.forSite(site), size = 56.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.live_web_renderer_stopped_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.live_web_renderer_stopped_subtitle, site.label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            FilledTonalButton(onClick = onReload) { Text(stringResource(R.string.browser_reload)) }
        }
    }
}

/** Shown when Android System WebView is missing or updating, instead of crashing the app. */
@Composable
internal fun WebViewUnavailablePane(
    contentPadding: PaddingValues,
    onRetry: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.live_web_webview_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.crux_web_error_retry)) }
        }
    }
}


/** Full screen version for [LiveWebScreen]: a way back plus the same tap-to-reload or retry. */
@Composable
internal fun RendererStoppedScreen(
    site: LiveWebSite,
    onBack: () -> Unit,
    unavailable: Boolean = false,
    onReload: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
            Text(stringResource(R.string.browser_back))
        }
        if (unavailable) {
            WebViewUnavailablePane(contentPadding = PaddingValues(0.dp), onRetry = onReload)
        } else {
            RendererStoppedPane(site = site, contentPadding = PaddingValues(0.dp), onReload = onReload)
        }
    }
}
