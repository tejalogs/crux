package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentMapOf
import org.crux.R
import org.crux.data.model.BottomBarBehavior
import org.crux.data.model.BottomBarStyle
import org.crux.data.model.PostActionStyle
import org.crux.data.model.TimelineDisplayMode
import org.crux.data.model.appearance.AppearanceKeys
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.component.LocalTimelineAppearance
import org.crux.ui.component.toggleRowSemantics
import org.crux.ui.theme.first
import org.crux.ui.theme.item
import org.crux.ui.theme.last

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppearanceLayoutContent(state: AppearanceSettingsUpdater) {
    val globalAppearance = LocalGlobalAppearance.current
    val timelineAppearance = LocalTimelineAppearance.current
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            SingleChoiceSettingsItem(
                modifier = Modifier.settingsSearchTarget("dock_style"),
                headline = { Text(text = stringResource(id = R.string.settings_appearance_bottombar_style)) },
                supporting = { Text(text = stringResource(id = R.string.settings_appearance_bottombar_style_description)) },
                items =
                    persistentMapOf(
                        BottomBarStyle.Floating to stringResource(id = R.string.settings_appearance_bottombar_style_floating),
                        BottomBarStyle.Classic to stringResource(id = R.string.settings_appearance_bottombar_style_classic),
                    ),
                selected = globalAppearance.bottomBarStyle,
                onSelected = {
                    state.update(AppearanceKeys.BottomBarStyle, it)
                },
                shapes = ListItemDefaults.first(),
            )
            SingleChoiceSettingsItem(
                modifier = Modifier.settingsSearchTarget("dock_behavior"),
                headline = { Text(text = stringResource(id = R.string.settings_appearance_bottombar_behavior)) },
                supporting = { Text(text = stringResource(id = R.string.settings_appearance_bottombar_behavior_description)) },
                items =
                    persistentMapOf(
                        BottomBarBehavior.AlwaysShow to stringResource(id = R.string.settings_appearance_bottombar_behavior_fixed),
                        BottomBarBehavior.MinimizeOnScroll to
                            stringResource(id = R.string.settings_appearance_bottombar_behavior_minimize_on_scroll),
                        BottomBarBehavior.HideOnScroll to
                            stringResource(id = R.string.settings_appearance_bottombar_behavior_hide_on_scroll),
                    ),
                selected = globalAppearance.bottomBarBehavior,
                onSelected = {
                    state.update(AppearanceKeys.BottomBarBehavior, it)
                },
                shapes = ListItemDefaults.item(),
            )
            SegmentedListItem(
                modifier = Modifier.toggleRowSemantics(globalAppearance.showBottomBarLabels).settingsSearchTarget("dock_labels"),
                onClick = {
                    state.update(AppearanceKeys.ShowBottomBarLabels, !globalAppearance.showBottomBarLabels)
                },
                shapes = ListItemDefaults.item(),
                content = {
                    Text(text = stringResource(id = R.string.settings_appearance_show_bottom_bar_labels))
                },
                supportingContent = {
                    Text(text = stringResource(id = R.string.settings_appearance_show_bottom_bar_labels_description))
                },
                trailingContent = {
                    Switch(
                        checked = globalAppearance.showBottomBarLabels,
                        onCheckedChange = null,
                    )
                },
            )
            SegmentedListItem(
                modifier = Modifier.toggleRowSemantics(globalAppearance.deckMode).settingsSearchTarget("deck_mode"),
                onClick = {
                    state.update(AppearanceKeys.DeckMode, !globalAppearance.deckMode)
                },
                shapes = ListItemDefaults.last(),
                content = {
                    Text(text = stringResource(id = R.string.settings_appearance_deck_mode))
                },
                supportingContent = {
                    Text(text = stringResource(id = R.string.settings_appearance_deck_mode_description))
                },
                trailingContent = {
                    Switch(
                        checked = globalAppearance.deckMode,
                        onCheckedChange = null,
                    )
                },
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            SingleChoiceSettingsItem(
                modifier = Modifier.settingsSearchTarget("timeline_display"),
                headline = { Text(text = stringResource(id = R.string.settings_appearance_timeline_display_mode)) },
                supporting = { Text(text = stringResource(id = R.string.settings_appearance_timeline_display_mode_description)) },
                items =
                    persistentMapOf(
                        TimelineDisplayMode.Card to stringResource(id = R.string.settings_appearance_timeline_display_mode_card),
                        TimelineDisplayMode.Plain to stringResource(id = R.string.settings_appearance_timeline_display_mode_plain),
                        TimelineDisplayMode.Gallery to stringResource(id = R.string.settings_appearance_timeline_display_mode_gallery),
                    ),
                selected = timelineAppearance.timelineDisplayMode,
                onSelected = {
                    state.update(AppearanceKeys.TimelineDisplayMode, it)
                },
                shapes = ListItemDefaults.first(),
            )
            SegmentedListItem(
                modifier = Modifier.toggleRowSemantics(timelineAppearance.absoluteTimestamp).settingsSearchTarget("absolute_timestamp"),
                onClick = {
                    state.update(AppearanceKeys.AbsoluteTimestamp, !timelineAppearance.absoluteTimestamp)
                },
                shapes = ListItemDefaults.last(),
                content = {
                    Text(text = stringResource(id = R.string.settings_appearance_absolute_timestamp))
                },
                supportingContent = {
                    Text(text = stringResource(id = R.string.settings_appearance_absolute_timestamp_description))
                },
                trailingContent = {
                    Switch(
                        checked = timelineAppearance.absoluteTimestamp,
                        onCheckedChange = null,
                    )
                },
            )
        }
    }
}
