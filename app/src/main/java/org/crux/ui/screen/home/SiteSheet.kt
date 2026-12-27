package org.crux.ui.screen.home

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.ui.route.Route

/**
 * The panel for one site: what is hidden on its page, the site's switches, and the way to tell about
 * an ad that got through. The home tab and the site's separate screen open the same one.
 *
 * A changed switch builds the page anew. Keep the old page while this is open, as [LetChangesIn]
 * does, so that it happens once, when [onDismiss] is called.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SiteSheet(
    site: LiveWebSite,
    report: PageReport,
    /** Only tells which kind of page it is; the address itself goes nowhere. */
    pageUrl: String?,
    onDismiss: () -> Unit,
    onOpenRoute: (Route) -> Unit,
    /** Null where the site is not a tab of the home screen. */
    onEditTabs: (() -> Unit)? = null,
    /** What the page was built with. It can be behind the settings already when this opens. */
    pageConfig: LiveWebConfig? = null,
    /** Something typed or still under way on the page keeps it as it is when this closes. */
    pageStays: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val staysAsItIs = pageStays || (pageUrl != null && !mayReloadUnasked(pageUrl))
    val changeStarts = changeStarts(site, pageConfig, staysAsItIs)
    var heightBeforeReport by remember { mutableStateOf(SheetValue.PartiallyExpanded) }

    fun close(then: () -> Unit = {}) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            // Held back by a finger on its way down, the sheet stays, and so does the person.
            if (!sheetState.isVisible) {
                onDismiss()
                then()
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { SheetHandle(changeStarts) },
    ) {
        SiteSheetPages(
            site = site,
            report = report,
            pageUrl = pageUrl,
            pageConfig = pageConfig,
            pageStays = staysAsItIs,
            onClose = { close() },
            onOpenRoute = { route -> close { onOpenRoute(route) } },
            onEditTabs = onEditTabs?.let { edit -> { close(edit) } },
            // The report needs the whole height; coming back from it, the sheet is as high as it was.
            onReportPage = { isOpen ->
                if (isOpen) heightBeforeReport = sheetState.currentValue
                scope.launch {
                    if (isOpen) {
                        sheetState.expand()
                    } else if (heightBeforeReport == SheetValue.PartiallyExpanded && sheetState.hasPartiallyExpandedState) {
                        sheetState.partialExpand()
                    }
                }
            },
        )
    }
}

/** When the page behind the sheet follows what was changed. */
private enum class ChangeStarts(
    @StringRes val noticeRes: Int,
) {
    OnClosing(R.string.site_sheet_reloads),

    /** In a chat, over a post being written or on a page about the account: once the person has moved on. */
    Later(R.string.site_sheet_starts_later),
}

/** Null while the page is built with what is set, which is how things are most of the time. */
@Composable
private fun changeStarts(
    site: LiveWebSite,
    pageConfig: LiveWebConfig?,
    pageStays: Boolean,
): ChangeStarts? {
    val latest = rememberSiteConfig(site)
    val atOpening = remember(site) { latest }
    return when {
        latest == (pageConfig ?: atOpening) -> null
        pageStays -> ChangeStarts.Later
        else -> ChangeStarts.OnClosing
    }
}

/** How much of the empty room below the handle's bar the notice may use. */
private val HANDLE_ROOM_BELOW = 16.dp

/**
 * The sheet's handle, with the word on when a change starts right below its bar: it stays
 * in sight however far the sheet is scrolled, and its room is always kept, so nothing moves under a
 * finger when it appears.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetHandle(changeStarts: ChangeStarts?) {
    val notice = stringResource((changeStarts ?: ChangeStarts.OnClosing).noticeRes)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        BottomSheetDefaults.DragHandle()
        Text(
            text = notice,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            // On one line at any text size: its room is empty most of the time.
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.bodySmall.fontSize, stepSize = 0.5.sp),
            modifier =
                Modifier
                    .pulledUp(HANDLE_ROOM_BELOW)
                    .padding(horizontal = 16.dp)
                    .alpha(if (changeStarts != null) 1f else 0f)
                    .clearAndSetSemantics {
                        liveRegion = LiveRegionMode.Polite
                        if (changeStarts != null) contentDescription = notice
                    },
        )
    }
}

/** Draws this [by] that much higher, and takes that much less room. */
private fun Modifier.pulledUp(by: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val up = by.roundToPx()
        layout(placeable.width, (placeable.height - up).coerceAtLeast(0)) { placeable.place(0, -up) }
    }

/** Both pages of the sheet, fed from the app's own stores. */
@Composable
private fun SiteSheetPages(
    site: LiveWebSite,
    report: PageReport,
    pageUrl: String?,
    pageConfig: LiveWebConfig?,
    pageStays: Boolean,
    onClose: () -> Unit,
    onOpenRoute: (Route) -> Unit,
    onEditTabs: (() -> Unit)?,
    onReportPage: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val store = remember(context) { LiveWebPrivacyStore.get(context) }
    val settings = store.settings.collectAsState().value.site(site)
    val state = rememberSiteSheetState(site, settings, report, pageConfig)
    val rules = rememberSheetRules()
    val rulesCheck = rememberSheetRulesState(site)
    var reporting by rememberSaveable { mutableStateOf(false) }
    val showReport: (Boolean) -> Unit = {
        reporting = it
        onReportPage(it)
    }
    // What the site had before "Reset this site", for as long as the sheet is open and nothing else changed.
    var beforeReset by remember { mutableStateOf<SiteWebSettings?>(null) }

    fun change(transform: (WebPrivacySettings) -> WebPrivacySettings) {
        beforeReset = null
        store.update(transform)
    }
    val siteSettingsRoute = Route.Settings.PrivacyTweaks(site.name)
    // The report starts at its top each time; coming back, the first page stands where it was left.
    val firstPageScroll = rememberScrollState()
    if (reporting) {
        BackHandler { showReport(false) }
        SheetColumn(rememberScrollState()) {
            SiteReportPage(
                state = rememberReportPageState(site, settings, report, pageUrl, rules, rulesCheck.check, pageStays),
                senders = rememberSiteReportSenders(),
                onBack = { showReport(false) },
                onCheckRules = rulesCheck::checkNow,
                onOpenSettings = { onOpenRoute(siteSettingsRoute) },
            )
        }
        return
    }
    SheetColumn(firstPageScroll) {
        SiteSheetPage(
            state = state,
            rules = rules,
            check = rulesCheck.check,
            wasReset = beforeReset != null,
            pageStays = pageStays,
            actions =
                SiteSheetActions(
                    onHide = { hide ->
                        change { all -> all.updateSite(site) { it.withHiding(hide) } }
                        if (hide) hideAgain(context, site, state.hiding)
                    },
                    onReport = { showReport(true) },
                    onShowEverything = {
                        ShowForNow.start(site, SystemClock.elapsedRealtime(), waits = true)
                        onClose()
                    },
                    onHideAgain = {
                        hideAgain(context, site, state.hiding)
                        onClose()
                    },
                    onSwitch = { switch, on -> change { it.withSheetSwitch(site, switch, on) } },
                    onCheckRules = rulesCheck::checkNow,
                    onOpenSiteSettings = { onOpenRoute(siteSettingsRoute) },
                    onCalmSettings = { onOpenRoute(Route.Settings.Calm) },
                    onEditTabs = onEditTabs,
                    onReset = {
                        change { it.withSiteReset(site) }
                        beforeReset = settings
                    },
                    onUndoReset = {
                        val before = beforeReset
                        if (before != null) change { all -> all.updateSite(site) { before } }
                    },
                ),
        )
    }
}

@Composable
private fun SheetColumn(
    scroll: ScrollState,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
    ) {
        content()
    }
}

/** What the first page can do. */
internal class SiteSheetActions(
    val onHide: (Boolean) -> Unit = {},
    val onReport: () -> Unit = {},
    val onShowEverything: () -> Unit = {},
    val onHideAgain: () -> Unit = {},
    val onSwitch: (SheetSwitch, Boolean) -> Unit = { _, _ -> },
    val onCheckRules: () -> Unit = {},
    val onOpenSiteSettings: () -> Unit = {},
    val onCalmSettings: () -> Unit = {},
    val onEditTabs: (() -> Unit)? = null,
    val onReset: () -> Unit = {},
    val onUndoReset: () -> Unit = {},
)

/** The sheet's first page, top to bottom. It draws plain values and knows no store. */
@Composable
internal fun SiteSheetPage(
    state: SiteSheetState,
    rules: SheetRules,
    check: RulesCheck,
    actions: SiteSheetActions,
    modifier: Modifier = Modifier,
    wasReset: Boolean = false,
    pageStays: Boolean = false,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SiteHidingCard(state.site, state.hiding, onChange = actions.onHide)
        // Right after turning hiding off the old page still stands, but "nothing is hidden" is what comes next.
        if (state.showsCounts) SheetCounts(state)
        SheetButtons(state, actions.onReport, actions.onShowEverything, actions.onHideAgain)
        SheetSwitchList(state, onChange = actions.onSwitch, modifier = Modifier.padding(top = 12.dp))
        SheetRulesLine(
            state = state,
            rules = rules,
            check = check,
            onCheck = actions.onCheckRules,
            onOpenSettings = actions.onOpenSiteSettings,
            modifier = Modifier.padding(top = 12.dp),
            pageStays = pageStays,
        )
        SheetLinks(
            state = state,
            wasReset = wasReset,
            onEditTabs = actions.onEditTabs,
            onCalmSettings = actions.onCalmSettings,
            onAllSites = actions.onOpenSiteSettings,
            onReset = actions.onReset,
            onUndoReset = actions.onUndoReset,
        )
    }
}

@Composable
private fun rememberSiteSheetState(
    site: LiveWebSite,
    settings: SiteWebSettings,
    report: PageReport,
    pageConfig: LiveWebConfig?,
): SiteSheetState {
    val asked = ShowForNow.state.collectAsState().value[site]
    // Another page of the site may show it already while this one could not be built anew yet.
    val shown = asked?.copy(waits = asked.waits || (pageConfig != null && !pageConfig.shows(asked)))
    val paused = rememberPausedSwitches(site)
    val leaks = SiteRuleHealth.leaks.collectAsState().value[site] ?: 0
    val steppedBack = rememberSteppedBack(site)
    val listsHide = rememberListsHide(site)
    val now = rememberMinuteClock(shown?.untilMs)
    return remember(site, settings, report, now, shown, paused, leaks, steppedBack, listsHide) {
        siteSheetState(site, settings, report, now, shown, paused, leaks, steppedBack, listsHide)
    }
}

/** The time since the phone started, looked at again exactly when the minutes left until [untilMs] change. */
@Composable
internal fun rememberMinuteClock(untilMs: Long?): Long {
    var now by remember(untilMs) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(untilMs) {
        while (untilMs != null && now < untilMs) {
            delay(msUntilNextMinute(untilMs, now))
            now = SystemClock.elapsedRealtime()
        }
    }
    return now
}

@Composable
internal fun rememberReportPageState(
    site: LiveWebSite,
    settings: SiteWebSettings,
    report: PageReport,
    pageUrl: String?,
    rules: SheetRules,
    check: RulesCheck,
    pageStays: Boolean = false,
): SiteReportPageState {
    val context = LocalContext.current
    val place = remember(site, pageUrl) { sitePlace(site, pageUrl) }
    val mayBeOld =
        remember(check) {
            val prefs = SiteRulesPrefs.get(context)
            rulesMayBeOld(prefs.enabled.value, prefs.lastCheckedAtMs, prefs.lastError.value, System.currentTimeMillis())
        }
    return SiteReportPageState(
        site = site,
        place = place,
        info = { spot -> siteReportInfo(context, site, settings, report, place, spot) },
        rules = rules,
        check = check,
        rulesMayBeOld = mayBeOld,
        pageStays = pageStays,
    )
}
