package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.crux.R
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.theme.first
import org.crux.ui.theme.item
import org.crux.ui.theme.last

/** Where links open that Crux has no screen of its own for. */
internal enum class LinkChoice {
    /** Crux's browser, with ads and trackers stopped. */
    Crux,
    PhoneBrowser,

    /** Articles as plain text. What is no article goes where links went before this was chosen. */
    Reader,
}

/** The one choice the two stored switches add up to. [cruxPossible] is false on a phone whose WebView has no profiles. */
internal fun WebPrivacySettings.linkChoice(cruxPossible: Boolean): LinkChoice =
    when {
        openLinksInReader -> LinkChoice.Reader
        openLinksInCrux && cruxPossible -> LinkChoice.Crux
        else -> LinkChoice.PhoneBrowser
    }

internal fun WebPrivacySettings.withLinkChoice(choice: LinkChoice): WebPrivacySettings =
    when (choice) {
        LinkChoice.Crux -> copy(openLinksInCrux = true, openLinksInReader = false)
        LinkChoice.PhoneBrowser -> copy(openLinksInCrux = false, openLinksInReader = false)
        LinkChoice.Reader -> copy(openLinksInReader = true)
    }

/** Three rows of which one is chosen. */
@Composable
internal fun LinkChoiceRows(
    web: WebPrivacySettings,
    cruxPossible: Boolean,
    onChoose: (LinkChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chosen = web.linkChoice(cruxPossible)
    val othersOpenInCrux = web.openLinksInCrux && cruxPossible
    Column(
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        modifier = modifier.selectableGroup(),
    ) {
        ChoiceRow(
            title = R.string.ux_links_crux,
            text = if (cruxPossible) R.string.ux_links_crux_text else R.string.ux_links_crux_missing,
            selected = chosen == LinkChoice.Crux,
            enabled = cruxPossible,
            shapes = ListItemDefaults.first(),
            onClick = { onChoose(LinkChoice.Crux) },
        )
        ChoiceRow(
            title = R.string.ux_links_browser,
            text = R.string.ux_links_browser_text,
            selected = chosen == LinkChoice.PhoneBrowser,
            shapes = ListItemDefaults.item(),
            onClick = { onChoose(LinkChoice.PhoneBrowser) },
        )
        ChoiceRow(
            title = R.string.web_tweaks_open_in_reader,
            text = if (othersOpenInCrux) R.string.ux_links_reader_then_crux else R.string.ux_links_reader_then_browser,
            selected = chosen == LinkChoice.Reader,
            shapes = ListItemDefaults.last(),
            onClick = { onChoose(LinkChoice.Reader) },
            modifier = Modifier.settingsSearchTarget("open_in_reader"),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChoiceRow(
    title: Int,
    text: Int,
    selected: Boolean,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = SegmentedListItem(
    selected = selected,
    onClick = onClick,
    shapes = shapes,
    modifier = modifier,
    enabled = enabled,
    colors = quietColors(),
    leadingContent = { RadioButton(selected = selected, onClick = null, enabled = enabled) },
    supportingContent = { Text(stringResource(text)) },
    content = { Text(stringResource(title)) },
)

/** The chosen row keeps the look of the others: its round button says enough, and no other row in Settings lights up. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun quietColors(): ListItemColors {
    val colors = ListItemDefaults.segmentedColors()
    return colors.copy(
        selectedContainerColor = colors.containerColor,
        selectedContentColor = colors.contentColor,
        selectedSupportingContentColor = colors.supportingContentColor,
    )
}
