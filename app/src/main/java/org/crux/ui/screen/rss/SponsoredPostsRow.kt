package org.crux.ui.screen.rss

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.crux.R
import org.crux.rss.RssRepository
import org.crux.ui.component.SwitchListItem

/** The one choice about adverts in feeds: posts a feed itself marks as sponsored are left out. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SponsoredPostsRow(
    shapes: ListItemShapes,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val repository = remember(context) { RssRepository.get(context) }
    val hidden by repository.hideSponsored.collectAsState()
    SwitchListItem(
        checked = hidden,
        onCheckedChange = repository::setHideSponsored,
        shapes = shapes,
        modifier = modifier,
        supportingContent = { Text(text = stringResource(R.string.feeds_hide_sponsored_description)) },
        content = { Text(text = stringResource(R.string.feeds_hide_sponsored_title)) },
    )
}
