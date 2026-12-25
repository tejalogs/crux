package org.crux.ui.screen.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowUpRightFromSquare
import compose.icons.fontawesomeicons.solid.RotateRight
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.crux.PlatformBadge

/** Below this the bar would look stuck; a page that has started loading always shows a little. */
private const val LEAST_SHOWN_PROGRESS = 0.05f

/** A page that got this far paints any moment, so the waiting cover leaves by itself. */
private const val NEARLY_THERE_PROGRESS = 50

/** The thin line across the top of a site's page while it loads. */
@Composable
internal fun SiteLoadProgress(
    page: LiveWebPage,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = page.isLoading && page.loadError == null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxWidth(),
    ) {
        LinearProgressIndicator(
            progress = { (page.loadProgress / 100f).coerceIn(LEAST_SHOWN_PROGRESS, 1f) },
            modifier = Modifier.fillMaxWidth().height(2.dp),
        )
    }
}

/** Covers a site's page until it paints for the first time, so a new tab is never a blank sheet. */
@Composable
internal fun SiteOpeningPane(
    site: LiveWebSite,
    page: LiveWebPage,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible =
            !page.hasLoadedOnce && !page.hasCommittedVisible && page.isLoading &&
                page.loadProgress < NEARLY_THERE_PROGRESS && page.loadError == null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize(),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PlatformBadge(platform = CruxPlatform.forSite(site), size = 56.dp)
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.live_web_opening_site, site.label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Shown over a site's page that could not be loaded. */
@Composable
internal fun SiteLoadErrorPane(
    site: LiveWebSite,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenInBrowser: (() -> Unit)? = null,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PlatformBadge(platform = CruxPlatform.forSite(site), size = 56.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.crux_web_error_title, site.label),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.crux_web_error_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = onRetry) {
                    FAIcon(FontAwesomeIcons.Solid.RotateRight, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.crux_web_error_retry))
                }
                if (onOpenInBrowser != null) {
                    OutlinedButton(onClick = onOpenInBrowser) {
                        FAIcon(
                            FontAwesomeIcons.Solid.ArrowUpRightFromSquare,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.web_open_in_browser))
                    }
                }
            }
        }
    }
}
