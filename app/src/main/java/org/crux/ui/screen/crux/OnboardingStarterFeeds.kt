package org.crux.ui.screen.crux

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.rss.CuratedRssDirectory

/** Under Feeds: how many starter feeds are picked, and the list to choose from, closed until asked for. */
@Composable
internal fun StarterFeedsPicker(feeds: StarterFeeds) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                Text(
                    text = stringResource(R.string.crux_onboarding_rss_starter_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = starterFeedsText(feeds.selected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { isOpen = !isOpen }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(if (isOpen) R.string.crux_onboarding_rss_close else R.string.crux_onboarding_rss_choose))
            }
        }
        AnimatedVisibility(visible = isOpen) { StarterFeedList(feeds) }
    }
}

@Composable
private fun starterFeedsText(selected: List<CuratedRssDirectory.CuratedFeed>): String {
    val count = selected.size
    return when {
        count == 0 -> stringResource(R.string.crux_onboarding_rss_chosen_none)
        selected.toSet() == starterFeedPicks().toSet() -> pluralStringResource(R.plurals.crux_onboarding_rss_picked, count, count)
        else -> pluralStringResource(R.plurals.crux_onboarding_rss_chosen, count, count)
    }
}

@Composable
private fun StarterFeedList(feeds: StarterFeeds) {
    var categoryIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val categories = CuratedRssDirectory.categories
    val shown = remember(categoryIndex) { categoryIndex?.let { categories[it].feeds } ?: CuratedRssDirectory.allFeeds }
    val recommended = remember { starterFeedPicks() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ListAction(stringResource(R.string.crux_onboarding_rss_select_recommended, recommended.size)) { feeds.onReplace(recommended) }
            ListAction(stringResource(R.string.crux_onboarding_rss_select_all)) { feeds.onReplace(CuratedRssDirectory.allFeeds) }
            ListAction(stringResource(R.string.crux_onboarding_rss_deselect_all)) { feeds.onReplace(emptyList()) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CategoryChip(stringResource(R.string.rss_curated_category_all), categoryIndex == null) { categoryIndex = null }
            categories.forEachIndexed { index, category ->
                CategoryChip(category.name, categoryIndex == index) { categoryIndex = index }
            }
        }
        Column {
            shown.forEach { feed ->
                val isAdded = feed.url in feeds.alreadyAdded
                FeedRow(feed, isPicked = isAdded || feed in feeds.selected, isAdded = isAdded) { feeds.onToggle(feed, it) }
            }
        }
    }
}

@Composable
private fun ListAction(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(text) }
}

@Composable
private fun CategoryChip(
    text: String,
    isShown: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = isShown,
        onClick = onClick,
        label = { Text(text) },
        colors =
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            ),
    )
}

@Composable
private fun FeedRow(
    feed: CuratedRssDirectory.CuratedFeed,
    isPicked: Boolean,
    isAdded: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = isPicked, enabled = !isAdded, role = Role.Checkbox, onValueChange = onChange)
                .heightIn(min = 56.dp)
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = isPicked, enabled = !isAdded, onCheckedChange = null)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = feed.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = if (isAdded) stringResource(R.string.crux_onboarding_rss_added) else feed.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
