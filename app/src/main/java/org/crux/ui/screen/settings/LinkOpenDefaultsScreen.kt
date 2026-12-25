package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Xmark
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.R
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.component.FAIcon
import org.crux.ui.model.takeSuccessOr
import org.crux.ui.presenter.invoke
import org.crux.ui.presenter.settings.LinkOpenDefaultsPresenter
import org.crux.ui.screen.browser.opensInItsOwnTab
import org.crux.ui.screen.browser.siteName
import org.crux.ui.screen.browser.typedAddress
import org.crux.ui.theme.first
import org.crux.ui.theme.item
import org.crux.ui.theme.last
import org.crux.ui.theme.screenHorizontalPadding
import org.crux.ui.theme.single

/** The sites whose links always open in the person's own browser, whatever is chosen for the rest. */
@Composable
internal fun LinkOpenDefaultsScreen(onBack: () -> Unit) {
    val state by producePresenter("link_open_defaults_settings") {
        remember { LinkOpenDefaultsPresenter() }.invoke()
    }
    LinkExceptions(state, onBack)
}

/** The list as it is stored. */
@Composable
internal fun LinkExceptions(
    state: LinkOpenDefaultsPresenter.State,
    onBack: () -> Unit,
) {
    val targets = state.targets.takeSuccessOr(persistentListOf())
    LinkExceptionsPage(
        sites = targets.filter { it.selectedOption.isBrowser }.map { it.id }.toImmutableList(),
        onAdd = { state.select(browserTarget(it), LinkOpenDefaultsPresenter.Option.Browser) },
        onRemove = { state.select(browserTarget(it), LinkOpenDefaultsPresenter.Option.Ask) },
        onBack = onBack,
    )
}

private fun browserTarget(site: String) =
    LinkOpenDefaultsPresenter.Target(
        id = site,
        title = site,
        options = persistentListOf(LinkOpenDefaultsPresenter.Option.Ask, LinkOpenDefaultsPresenter.Option.Browser),
        selectedOption = LinkOpenDefaultsPresenter.Option.Browser,
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LinkExceptionsPage(
    sites: ImmutableList<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onBack: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.settings_link_open_defaults_title)) },
                navigationIcon = { BackButton(onBack = onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { contentPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding)
                    .imePadding()
                    .padding(horizontal = screenHorizontalPadding)
                    .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.ux_links_exceptions_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
            AddSite(onAdd)
            if (sites.isEmpty()) NoSites() else SiteRows(sites, onRemove)
        }
    }
}

@Composable
private fun AddSite(onAdd: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var refused by rememberSaveable { mutableStateOf(false) }

    val site = siteName(typedAddress(typed))

    fun add() {
        refused = site.isEmpty() || opensInItsOwnTab(site)
        if (!refused) {
            onAdd(site)
            typed = ""
        }
    }
    OutlinedTextField(
        value = typed,
        onValueChange = {
            typed = it
            refused = false
        },
        label = { Text(stringResource(R.string.ux_links_exceptions_add)) },
        placeholder = { Text(stringResource(R.string.ux_browser_start_example)) },
        isError = refused,
        supportingText = if (refused) ({ Text(refusal(site)) }) else null,
        trailingIcon = {
            TextButton(onClick = ::add, enabled = typed.isNotBlank(), modifier = Modifier.padding(end = 6.dp)) {
                Text(stringResource(R.string.ux_links_exceptions_add_button))
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { add() }),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    )
}

@Composable
private fun refusal(site: String): String =
    if (site.isEmpty()) {
        stringResource(R.string.ux_links_exceptions_refused)
    } else {
        stringResource(R.string.ux_links_exceptions_own_tab, site)
    }

@Composable
private fun NoSites() =
    Text(
        text = stringResource(R.string.ux_links_exceptions_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SiteRows(
    sites: ImmutableList<String>,
    onRemove: (String) -> Unit,
) = sites.forEachIndexed { index, site ->
    SegmentedListItem(
        shapes =
            when {
                sites.size == 1 -> ListItemDefaults.single()
                index == 0 -> ListItemDefaults.first()
                index == sites.lastIndex -> ListItemDefaults.last()
                else -> ListItemDefaults.item()
            },
        content = { Text(site) },
        trailingContent = {
            IconButton(onClick = { onRemove(site) }) {
                FAIcon(
                    imageVector = FontAwesomeIcons.Solid.Xmark,
                    contentDescription = stringResource(R.string.ux_links_exceptions_remove, site),
                    modifier = Modifier.size(16.dp),
                )
            }
        },
    )
}
