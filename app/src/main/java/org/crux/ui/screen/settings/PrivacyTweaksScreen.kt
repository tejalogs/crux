package org.crux.ui.screen.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.route.Route
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.rss.SponsoredPostsRow
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.ui.theme.single

/**
 * "Ads and distractions": what Crux hides on each site, the sponsored posts in feeds, and the rules
 * behind both. The switches are the same ones as in a site's sheet, in the same words.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PrivacyTweaksScreen(
    onBack: () -> Unit,
    onOpenRoute: (Route) -> Unit = {},
    /** The name of the [LiveWebSite] whose card opens at once, or null for none. */
    site: String? = null,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scroll = rememberScrollState()
    val target = remember(site) { site?.let(LiveWebSite::fromName) }
    var targetTop by remember { mutableIntStateOf(NOT_PLACED) }
    var rulesTop by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    ScrollToCard(target, scroll) { targetTop }
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = { Text(text = stringResource(id = R.string.web_tweaks_title)) },
                navigationIcon = { BackButton(onBack = onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(scroll)
                    .padding(horizontal = screenHorizontalPadding)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(id = R.string.ads_page_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            SiteCards(
                target = target,
                onOpenRoute = onOpenRoute,
                onOpenRules = { scope.launch { scroll.animateScrollTo(rulesTop) } },
                onTargetPlaced = { targetTop = it },
            )
            Column {
                SettingsSectionHeader(text = stringResource(R.string.ads_feeds))
                SponsoredPostsRow(shapes = ListItemDefaults.single(), modifier = Modifier.settingsSearchTarget("hide_sponsored"))
            }
            Column(modifier = Modifier.onGloballyPositioned { rulesTop = it.positionInParent().y.toInt() }) {
                SettingsSectionHeader(text = stringResource(R.string.ads_rules))
                SiteRulesSection()
            }
            AdsPageEnd(onOpenCalm = { onOpenRoute(Route.Settings.Calm) })
        }
    }
}

private const val NOT_PLACED = -1

/** By then a row that a search result asked for has taken the request, if it is on the page at all. */
private const val ROW_ANSWERS_WITHIN_MS = 100L

/**
 * Brings [target]'s card to the top, once per visit. When a search result asked for one of its rows
 * the row does that itself; a row that is not there now, because the site shows as it is, leaves it
 * to the card.
 */
@Composable
private fun ScrollToCard(
    target: LiveWebSite?,
    scroll: ScrollState,
    top: () -> Int,
) {
    var done by rememberSaveable { mutableStateOf(false) }
    val rowWasAsked = remember { SettingsSearchFocus.pendingId() != null }
    LaunchedEffect(target) {
        if (target == null || done) return@LaunchedEffect
        done = true
        if (rowWasAsked) {
            delay(ROW_ANSWERS_WITHIN_MS)
            if (SettingsSearchFocus.pendingId() == null) return@LaunchedEffect
            SettingsSearchFocus.clear()
        }
        scroll.scrollTo(snapshotFlow { top() }.first { it != NOT_PLACED })
    }
}
