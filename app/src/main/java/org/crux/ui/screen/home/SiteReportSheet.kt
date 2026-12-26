package org.crux.ui.screen.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * "I still see an ad", asked for in Settings: the same page as in a site's own sheet, so the person
 * reads the whole report before anybody else gets it. No page is in front here, so it names none and
 * counts nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SiteReportSheet(
    site: LiveWebSite,
    settings: SiteWebSettings,
    onDismiss: () -> Unit,
    /** To the switch "Get site fixes", when it is off. */
    onOpenRules: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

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
    ) {
        val rules = rememberSheetRulesState(site)
        val state = rememberReportPageState(site, settings, PageReport(), pageUrl = null, rememberSheetRules(), rules.check)
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            SiteReportPage(
                state = state.withoutPage(),
                senders = rememberSiteReportSenders(),
                onBack = { close() },
                onCheckRules = rules::checkNow,
                onOpenSettings = { close(onOpenRules) },
            )
        }
    }
}

private fun SiteReportPageState.withoutPage() =
    SiteReportPageState(
        site = site,
        place = place,
        info = { spot -> info(spot).copy(place = null, counts = null) },
        rules = rules,
        check = check,
        rulesMayBeOld = rulesMayBeOld,
    )
