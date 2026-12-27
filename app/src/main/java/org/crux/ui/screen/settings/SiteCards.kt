package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Leaf
import kotlinx.coroutines.flow.first
import org.crux.R
import org.crux.ui.route.Route
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.SHEET_CARD_SHAPE
import org.crux.ui.screen.home.SiteReportSheet
import org.crux.ui.screen.home.SiteWebSettings
import org.crux.ui.screen.home.calm.DayLog
import org.crux.ui.screen.home.calm.SiteDay
import org.crux.ui.screen.home.hideAgain
import org.crux.ui.screen.home.rememberSteppedBack
import org.crux.ui.screen.home.withSheetSwitch

/** One card per site, fed from the app's own stores. [target]'s card starts open and says where it stands. */
@Composable
internal fun SiteCards(
    target: LiveWebSite?,
    onOpenRoute: (Route) -> Unit,
    onOpenRules: () -> Unit,
    onTargetPlaced: (Int) -> Unit,
) {
    val context = LocalContext.current
    val settings by remember(context) { LiveWebPrivacyStore.get(context) }.settings.collectAsState()
    val log = remember(context) { DayLog.get(context) }
    val days by log.days.collectAsState()
    val week = remember(days) { days.lastWeek(log.currentDay()) }
    var openSites by rememberSaveable(target) { mutableStateOf(listOfNotNull(target?.name)) }
    SITES_IN_ORDER.forEach { site ->
        key(site) {
            StoredSiteCard(
                site = site,
                settings = settings.site(site),
                week = week[site] ?: SiteDay(),
                isOpen = site.name in openSites,
                onOpen = { open -> openSites = if (open) openSites + site.name else openSites - site.name },
                onOpenRoute = onOpenRoute,
                onOpenRules = onOpenRules,
                modifier = if (site == target) Modifier.onGloballyPositioned { onTargetPlaced(it.positionInParent().y.toInt()) } else Modifier,
            )
        }
    }
}

@Composable
private fun StoredSiteCard(
    site: LiveWebSite,
    settings: SiteWebSettings,
    week: SiteDay,
    isOpen: Boolean,
    onOpen: (Boolean) -> Unit,
    onOpenRoute: (Route) -> Unit,
    onOpenRules: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val store = remember(context) { LiveWebPrivacyStore.get(context) }
    val state = rememberSiteSettingsState(site, settings)
    var undo by rememberResetUndo(store)
    var reporting by rememberSaveable { mutableStateOf(false) }
    val all by store.settings.collectAsState()
    SiteSettingsCard(
        state = state,
        settings = settings,
        week = week,
        isOpen = isOpen,
        modifier = modifier,
        actions =
            SiteCardActions(
                onOpen = onOpen,
                onHide = { hide ->
                    store.update { it.updateSite(site) { one -> one.withHiding(hide) } }
                    if (hide) hideAgain(context, site, state.hiding)
                },
                onSwitch = { switch, on -> store.update { it.withSheetSwitch(site, switch, on) } },
                onProtection = { level -> store.update { it.updateSite(site) { one -> one.withProtection(level) } } },
                onReport = { reporting = true },
                onSitePrivacy = { onOpenRoute(Route.Settings.PrivacyCheckup) },
                onReset = {
                    undo = store.settings.value.undoFor(listOf(site))
                    store.update { it.withSitesReset(listOf(site)) }
                },
                onUndoReset = undo?.takeIf { it.isPossible(all) }?.let { possible -> { store.update(possible::undo) } },
            ),
    )
    if (reporting) SiteReportSheet(site, settings, onDismiss = { reporting = false }, onOpenRules = onOpenRules)
}

/**
 * The way back from the last reset. Forgotten with the first change after it, or a later reset would
 * make it look possible again and bring back what was there before the older one.
 */
@Composable
private fun rememberResetUndo(store: LiveWebPrivacyStore): MutableState<SiteResetUndo?> {
    val undo = remember { mutableStateOf<SiteResetUndo?>(null) }
    val offered = undo.value
    LaunchedEffect(offered) {
        if (offered == null) return@LaunchedEffect
        store.settings.first { !offered.isPossible(it) }
        undo.value = null
    }
    return undo
}

/** The way to the pauses and stops, which are no switches of one site, and the way to start over. */
@Composable
internal fun AdsPageEnd(
    onOpenCalm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(shape = SHEET_CARD_SHAPE, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
        Column {
            CardActionRow(
                title = stringResource(R.string.site_sheet_calm),
                icon = FontAwesomeIcons.Solid.Leaf,
                onClick = onOpenCalm,
                note = stringResource(R.string.ads_calm_text),
            )
            ResetAllSites()
        }
    }
}

/** "Reset all sites", with the way back in the same place. Only what the cards above show goes back. */
@Composable
private fun ResetAllSites() {
    val context = LocalContext.current
    val store = remember(context) { LiveWebPrivacyStore.get(context) }
    val settings by store.settings.collectAsState()
    val steppedBack = SITES_IN_ORDER.filter { rememberSteppedBack(it) != null }.toSet()
    val sites = settings.sitesToReset(SITES_IN_ORDER, steppedBack)
    var undo by rememberResetUndo(store)
    CardResetRow(
        title = stringResource(R.string.ads_reset_all),
        text = stringResource(R.string.ads_reset_all_text),
        doneText = stringResource(R.string.ads_reset_all_done),
        canReset = sites.isNotEmpty(),
        onReset = {
            undo = settings.undoFor(sites)
            store.update { it.withSitesReset(sites) }
        },
        onUndo = undo?.takeIf { it.isPossible(settings) }?.let { possible -> { store.update(possible::undo) } },
        modifier = Modifier.settingsSearchTarget("reset_web_tweaks"),
    )
}
