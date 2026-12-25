package org.crux.ui.screen.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Brands
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.brands.Github
import compose.icons.fontawesomeicons.solid.Book
import compose.icons.fontawesomeicons.solid.Bug
import compose.icons.fontawesomeicons.solid.FileContract
import compose.icons.fontawesomeicons.solid.Leaf
import compose.icons.fontawesomeicons.solid.Lock
import org.crux.CruxLinks
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.component.toggleRowSemantics
import org.crux.ui.screen.home.openInSystemBrowser
import org.crux.ui.theme.segmentedShapes2

/** One row of the About page. */
internal data class AboutRow(
    @StringRes val title: Int,
    val supporting: String? = null,
    @StringRes val supportingRes: Int? = null,
    val icon: ImageVector? = null,
    val trailing: (@Composable () -> Unit)? = null,
    val checked: Boolean? = null,
    val onClick: () -> Unit,
    val modifier: Modifier = Modifier,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AboutRowGroup(
    @StringRes title: Int,
    rows: List<AboutRow>,
) {
    Column {
        SettingsSectionHeader(text = stringResource(id = title))
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            rows.forEachIndexed { index, row ->
                val supporting = row.supporting ?: row.supportingRes?.let { stringResource(id = it) }
                SegmentedListItem(
                    onClick = row.onClick,
                    shapes = ListItemDefaults.segmentedShapes2(index, rows.size),
                    modifier = (row.checked?.let { Modifier.toggleRowSemantics(it) } ?: Modifier).then(row.modifier),
                    leadingContent =
                        row.icon?.let { icon ->
                            { FAIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp)) }
                        },
                    supportingContent = supporting?.let { text -> { Text(text = text) } },
                    trailingContent = row.trailing,
                    content = { Text(text = stringResource(id = row.title)) },
                )
            }
        }
    }
}

/**
 * The project's own pages. They open in the person's browser and not in Crux's, because GitHub asks
 * people to sign in before they can report something.
 */
@Composable
internal fun aboutCruxRows(
    context: Context,
    onReplayTour: () -> Unit,
    toOpenSourceLicenses: () -> Unit,
): List<AboutRow> =
    listOf(
        AboutRow(
            icon = FontAwesomeIcons.Solid.Leaf,
            title = R.string.crux_replay_welcome,
            modifier = Modifier.settingsSearchTarget("replay_tour"),
            supportingRes = R.string.settings_about_replay_tour_description,
            onClick = onReplayTour,
        ),
        AboutRow(
            icon = FontAwesomeIcons.Solid.Bug,
            title = R.string.settings_about_report_issue,
            modifier = Modifier.settingsSearchTarget("report_issue"),
            supportingRes = R.string.about_report_issue_text,
            onClick = { openInSystemBrowser(context, CruxLinks.ISSUES) },
        ),
        AboutRow(
            icon = FontAwesomeIcons.Solid.Lock,
            title = R.string.settings_privacy_policy,
            modifier = Modifier.settingsSearchTarget("privacy_policy"),
            supportingRes = R.string.settings_about_privacy_policy_description,
            onClick = { openInSystemBrowser(context, CruxLinks.PRIVACY) },
        ),
        AboutRow(
            icon = FontAwesomeIcons.Brands.Github,
            title = R.string.settings_about_source_code,
            modifier = Modifier.settingsSearchTarget("source_code"),
            supporting = CruxLinks.REPOSITORY.removePrefix("https://"),
            onClick = { openInSystemBrowser(context, CruxLinks.REPOSITORY) },
        ),
        AboutRow(
            icon = FontAwesomeIcons.Solid.FileContract,
            title = R.string.settings_about_license,
            modifier = Modifier.settingsSearchTarget("license"),
            supportingRes = R.string.settings_about_license_description,
            onClick = { openInSystemBrowser(context, CruxLinks.LICENSE) },
        ),
        AboutRow(
            icon = FontAwesomeIcons.Solid.Book,
            title = R.string.settings_about_open_source_licenses,
            supportingRes = R.string.settings_about_open_source_licenses_description,
            onClick = toOpenSourceLicenses,
        ),
    )

/** Whose work Crux stands on. Licenses and versions are on the page with all libraries. */
private enum class AboutCredit(
    @StringRes val title: Int,
    @StringRes val text: Int,
    val url: String,
) {
    UBlockOrigin(R.string.about_credit_ublock, R.string.about_credit_ublock_text, "https://github.com/gorhill/uBlock"),
    Brave(R.string.about_credit_brave, R.string.about_credit_brave_text, "https://github.com/brave/adblock-rust"),
    EasyList(R.string.about_credit_easylist, R.string.about_credit_easylist_text, "https://easylist.to/"),
    AdGuard(R.string.about_credit_adguard, R.string.about_credit_adguard_text, "https://github.com/AdguardTeam/AdguardFilters"),
    Flare(R.string.about_credit_flare, R.string.about_credit_flare_text, "https://github.com/DimensionDev/Flare"),
}

internal fun aboutCreditRows(context: Context): List<AboutRow> =
    AboutCredit.entries.map { credit ->
        AboutRow(title = credit.title, supportingRes = credit.text, onClick = { openInSystemBrowser(context, credit.url) })
    }
