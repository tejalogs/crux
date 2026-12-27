package org.crux.ui.screen.crux

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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

/**
 * The list opens on what is already picked, which is all most people need to see; the rest is one topic
 * at a time. There is no button for every feed at once: that would be far more than anybody reads.
 */
@Composable
private fun StarterFeedList(feeds: StarterFeeds) {
    var topicIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val recommended = starterFeedPicks()
    // Kept while the group is open, so a feed that is unticked stays in its place and can be ticked again.
    val shown =
        remember(topicIndex) {
            topicIndex?.let { CuratedRssDirectory.categories[it].feeds } ?: (recommended + feeds.selected).distinct()
        }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ListAction(stringResource(R.string.crux_onboarding_rss_select_recommended, recommended.size)) { feeds.onReplace(recommended) }
            if (topicIndex != null) {
                ListAction(stringResource(R.string.ux_rss_starter_select_topic)) { feeds.onReplace((feeds.selected + shown).distinct()) }
            }
            ListAction(stringResource(R.string.crux_onboarding_rss_deselect_all)) { feeds.onReplace(emptyList()) }
        }
        TopicChips(topicIndex, onPick = { topicIndex = it })
        Column {
            shown.forEach { feed ->
                val isAdded = feed.url in feeds.alreadyAdded
                FeedRow(feed, isPicked = isAdded || feed in feeds.selected, isAdded = isAdded) { feeds.onToggle(feed, it) }
            }
        }
    }
}

/** One line that scrolls sideways: wrapped, so many topics would push the feeds off the screen. */
@Composable
private fun TopicChips(
    topicIndex: Int?,
    onPick: (Int?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CategoryChip(stringResource(R.string.ux_rss_starter_group_picked), topicIndex == null) { onPick(null) }
        CuratedRssDirectory.categories.forEachIndexed { index, category ->
            CategoryChip(category.name, topicIndex == index) { onPick(index) }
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
            )
        }
    }
}
