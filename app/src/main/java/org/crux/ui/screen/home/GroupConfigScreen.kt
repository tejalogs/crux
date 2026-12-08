package org.crux.ui.screen.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.TableList
import kotlinx.collections.immutable.toImmutableList
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.R
import org.crux.data.model.IconType
import org.crux.data.model.appearance.AppearancePatch
import org.crux.data.model.appearance.TimelineAppearance
import org.crux.data.model.appearance.withPatch
import org.crux.data.model.tab.TimelineFilterConfig
import org.crux.data.model.tab.TimelineMergePolicy
import org.crux.data.model.tab.UiGroupTimelineTabItem
import org.crux.data.model.tab.UiTimelineTabItem
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.FAIcon
import org.crux.ui.component.LocalTimelineAppearance
import org.crux.ui.model.UiIcon
import org.crux.ui.model.UiText
import org.crux.ui.model.onSuccess
import org.crux.ui.presenter.home.HomeTabSettingsPresenter
import org.crux.ui.presenter.invoke
import org.crux.ui.screen.settings.AllTabsPresenter
import org.crux.ui.screen.settings.EditTabDialog
import org.crux.ui.screen.settings.TabAddBottomSheet
import org.crux.ui.screen.settings.TabCustomItem
import org.crux.ui.screen.settings.TimelinePresentationEditor
import org.crux.ui.screen.settings.movedOneStep
import org.crux.ui.theme.first
import org.crux.ui.theme.item
import org.crux.ui.theme.last
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.ui.theme.segmentedShapes2
import org.crux.ui.theme.single
import sh.calvin.reorderable.rememberReorderableLazyListState
import org.crux.ui.presenter.home.GroupConfigPresenter as SharedGroupConfigPresenter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun GroupConfigScreen(
    groupId: String?,
    onBack: () -> Unit,
    toAddRssSource: () -> Unit,
) {
    val topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val haptics = LocalHapticFeedback.current
    val appearance = LocalTimelineAppearance.current
    val state by producePresenter(key = groupId ?: "new_group") { presenter(groupId, appearance) }

    DisposableEffect(Unit) {
        onDispose {
            state.commit()
        }
    }
    state.selectedEditTab?.let {
        EditTabDialog(
            tabItem = it,
            onDismissRequest = {
                state.setEditTab(null)
            },
            onConfirm = { updatedTab ->
                state.setEditTab(null)
                state.updateTab(updatedTab)
            },
            titleAndIconOnly = true,
        )
    }

    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = {
                    Text(
                        text =
                            if (groupId ==
                                null
                            ) {
                                stringResource(R.string.tab_settings_add_group)
                            } else {
                                stringResource(R.string.tab_settings_edit_group)
                            },
                    )
                },
                navigationIcon = {
                    BackButton(onBack = {
                        onBack()
                    })
                },
                actions = {
                    IconButton(
                        onClick = {
                            state.setAddTab(true)
                        },
                    ) {
                        FAIcon(
                            imageVector = FontAwesomeIcons.Solid.Plus,
                            contentDescription = stringResource(id = R.string.tab_settings_add),
                        )
                    }
                },
                scrollBehavior = topAppBarScrollBehavior,
            )
        },
        modifier = Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
    ) { padding ->
        val lazyListState = rememberLazyListState()
        val reorderableLazyColumnState =
            rememberReorderableLazyListState(lazyListState) { from, to ->
                state.moveTab(from.key, to.key)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }

        LazyColumn(
            state = lazyListState,
            contentPadding = padding,
            modifier = Modifier.padding(horizontal = screenHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                TimelinePresentationEditor(
                    text = state.name,
                    icon = state.icon,
                    availableIcons = state.availableIcons,
                    showIconPicker = state.showIconPicker,
                    onShowIconPickerChange = state::setShowIconPicker,
                    onIconChange = state::setIcon,
                    withAvatar = false,
                    canUseAvatar = false,
                    onWithAvatarChange = {},
                    enabled = state.enabled,
                    onEnabledChange = state::setEnabled,
                    filterConfig = state.filterConfig,
                    onFilterConfigChange = state::setFilterConfig,
                    timelineAppearance = state.timelineAppearance,
                    appearancePatch = state.appearancePatch,
                    onAppearancePatchChange = state::setAppearancePatch,
                    behaviorContent = {
                        MergePolicySettingsItem(
                            selected = state.mergePolicy,
                            onSelected = state::setMergePolicy,
                            shapes = ListItemDefaults.item(),
                        )
                    },
                    label = { Text(stringResource(R.string.tab_settings_group_name_placeholder)) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                )
            }

            if (state.tabs.isEmpty()) {
                item {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FAIcon(
                            FontAwesomeIcons.Solid.TableList,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        )
                        Text(
                            text = stringResource(R.string.tab_settings_group_empty),
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            itemsIndexed(state.tabs, key = { _, item -> item.id }) { index, item ->
                TabCustomItem(
                    item = item,
                    shapes = ListItemDefaults.segmentedShapes2(index, state.tabs.size),
                    deleteTab = { state.deleteTab(item) },
                    editTab = {
                        state.setEditTab(it)
                    },
                    reorderableLazyColumnState = reorderableLazyColumnState,
                    canSwipeToDelete = true,
                    isEditing = state.selectedEditTab == item,
                    canMoveUp = index > 0,
                    canMoveDown = index < state.tabs.lastIndex,
                    onMoveUp = {
                        state.moveTabBy(item.id, -1)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onMoveDown = {
                        state.moveTabBy(item.id, 1)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                )
            }
        }
    }

    if (state.showAddTab) {
        TabAddBottomSheet(
            tabs = state.tabs.toImmutableList(),
            allTabs = state.allTabs,
            onDismissRequest = { state.setAddTab(false) },
            onAddTab = { tabItem ->
                state.addTab(tabItem)
            },
            onDeleteTab = state::deleteTab,
            toAddRssSource = toAddRssSource,
        )
    }
}

@Composable
private fun presenter(
    groupId: String?,
    appearance: TimelineAppearance,
) = run {
    val sharedState = remember { SharedGroupConfigPresenter() }.invoke()
    val tabSettingsState = remember { HomeTabSettingsPresenter() }.invoke()
    var initialItem by remember(groupId) { mutableStateOf<UiGroupTimelineTabItem?>(null) }
    tabSettingsState.homeTimelineTabs
        .onSuccess { tabs ->
            LaunchedEffect(groupId, tabs) {
                initialItem = tabs.filterIsInstance<UiGroupTimelineTabItem>().firstOrNull { it.id == groupId }
            }
        }
    val name =
        rememberTextFieldState()
    var icon by remember {
        mutableStateOf<IconType>(IconType.Material(UiIcon.Rss))
    }
    var enabled by remember(groupId) { mutableStateOf(true) }
    var mergePolicy by remember(groupId) { mutableStateOf(TimelineMergePolicy.Time) }
    var filterConfig by remember(groupId) { mutableStateOf(TimelineFilterConfig()) }
    var appearancePatch by remember(groupId) { mutableStateOf(AppearancePatch.EMPTY) }
    val timelineAppearance by remember {
        derivedStateOf {
            appearance.withPatch(appearancePatch)
        }
    }
    val tabs =
        remember {
            mutableStateListOf<UiTimelineTabItem>()
        }
    var initializedGroupId by remember(groupId) { mutableStateOf<String?>(null) }
    LaunchedEffect(initialItem?.id) {
        val item = initialItem ?: return@LaunchedEffect
        if (initializedGroupId == item.id) return@LaunchedEffect
        name.edit {
            replace(0, length, item.title.editableText)
        }
        icon = item.icon
        enabled = item.enabled
        mergePolicy = item.mergePolicy
        filterConfig = item.filterConfig
        appearancePatch = item.appearancePatch ?: AppearancePatch.EMPTY
        tabs.clear()
        tabs.addAll(item.children.distinctBy { it.id })
        initializedGroupId = item.id
    }
    var showAddTab by remember { mutableStateOf(false) }
    var showIconPicker by remember { mutableStateOf(false) }
    var selectedEditTab by remember { mutableStateOf<UiTimelineTabItem?>(null) }
    val allTabs = remember { AllTabsPresenter() }.invoke()

    object {
        val initialItem = initialItem
        val name = name
        val icon = icon
        val enabled = enabled
        val mergePolicy = mergePolicy
        val appearancePatch = appearancePatch
        val filterConfig = filterConfig
        val timelineAppearance = timelineAppearance
        val tabs = tabs
        val showAddTab = showAddTab
        val showIconPicker = showIconPicker
        val selectedEditTab = selectedEditTab
        val allTabs = allTabs
        val availableIcons = sharedState.availableIcons

        fun setIcon(value: IconType) {
            icon = value
        }

        fun setEnabled(value: Boolean) {
            enabled = value
        }

        fun setMergePolicy(value: TimelineMergePolicy) {
            mergePolicy = value
        }

        fun setAppearancePatch(value: AppearancePatch) {
            appearancePatch = value
        }

        fun setFilterConfig(value: TimelineFilterConfig) {
            filterConfig = value
        }

        fun setAddTab(show: Boolean) {
            showAddTab = show
        }

        fun setShowIconPicker(show: Boolean) {
            showIconPicker = show
        }

        fun setEditTab(tab: UiTimelineTabItem?) {
            selectedEditTab = tab
        }

        fun addTab(tab: UiTimelineTabItem) {
            if (tabs.none { it.id == tab.id }) {
                tabs.add(tab)
            }
        }

        fun deleteTab(tab: UiTimelineTabItem) {
            tabs.removeIf { it.id == tab.id }
        }

        fun deleteTab(key: String) {
            tabs.removeIf { it.id == key }
        }

        fun updateTab(tab: UiTimelineTabItem) {
            val index = tabs.indexOfFirst { it.id == tab.id }
            if (index != -1) {
                tabs[index] = tab
            }
        }

        fun moveTab(
            from: Any,
            to: Any,
        ) {
            val fromIndex = tabs.indexOfFirst { it.id == from }
            val toIndex = tabs.indexOfFirst { it.id == to }
            if (fromIndex != -1 && toIndex != -1) {
                tabs.add(toIndex, tabs.removeAt(fromIndex))
            }
        }

        fun moveTabBy(
            key: String,
            step: Int,
        ) {
            val current = tabs.toList()
            val moved = current.movedOneStep(current.indexOfFirst { it.id == key }, step)
            if (moved !== current) {
                tabs.clear()
                tabs.addAll(moved)
            }
        }

        fun commit() {
            sharedState.commit(
                initialItem = initialItem,
                name = name.text.toString(),
                icon = icon,
                appearancePatch = appearancePatch,
                enabled = enabled,
                tabs = tabs.toList(),
                mergePolicy = mergePolicy,
                filterConfig = filterConfig,
                defaultGroupName = "Group",
            )
        }
    }
}

private val UiText.editableText: String
    get() =
        when (this) {
            is UiText.Raw -> string
            is UiText.Localized -> ""
        }
