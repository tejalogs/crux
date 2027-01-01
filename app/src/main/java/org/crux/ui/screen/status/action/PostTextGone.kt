package org.crux.ui.screen.status.action

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.ui.route.Route
import org.crux.ui.theme.screenHorizontalPadding

/** For a way in whose text Crux no longer has, such as an old link to the sheet. It is never left empty. */
@Composable
internal fun PostTextGone(
    title: String,
    url: String,
    navigate: (Route) -> Unit,
    onBack: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = screenHorizontalPadding)
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.post_gone_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() },
        )
        Text(text = stringResource(R.string.post_gone_body), style = MaterialTheme.typography.bodyMedium)
        if (title.isNotBlank()) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (url.isNotBlank()) {
            Button(
                onClick = {
                    onBack()
                    // The reader is for articles; a post opens on its own site, as any other link does.
                    if (title.isNotBlank()) navigate(Route.Rss.Detail(url = url, title = title)) else uriHandler.openUri(url)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (title.isNotBlank()) R.string.post_gone_open_article else R.string.post_gone_open_post)) }
        }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.post_close)) }
    }
}
