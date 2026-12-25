package org.crux.ui.screen.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.serialization.json.Json
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.data.model.appearance.AppearanceKeys
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmSettingsStore

/**
 * What the Calm page shows and changes. It keeps nothing of its own: the switches are the ones of
 * the site cards, the numbers the ones the stops read, the look the one of the Appearance page.
 */
internal class CalmPageEdits(
    val web: WebPrivacySettings,
    val calm: CalmSettings,
    val page: CalmPageState,
    /** The button that was just used, while it can still be taken back. */
    val undoable: CalmPageButton?,
    private val updateWeb: ((WebPrivacySettings) -> WebPrivacySettings) -> Unit,
    private val updateCalm: ((CalmSettings) -> CalmSettings) -> Unit,
    val onGrayscale: (Boolean) -> Unit,
    val onPaperTint: (Boolean) -> Unit,
    private val lastChange: CalmPageChange?,
    private val rememberChange: (CalmPageChange?) -> Unit,
) {
    fun onRule(
        rule: CalmSiteRule,
        on: Boolean,
        sites: List<LiveWebSite>,
    ) = updateWeb { it.withCalmRule(rule, on, sites) }

    fun onCalm(change: (CalmSettings) -> CalmSettings) = updateCalm(change)

    fun onHideCounts(on: Boolean) = updateWeb { it.copy(hideEngagementCounts = on) }

    fun onButton(button: CalmPageButton) {
        val next = if (button == CalmPageButton.Recommended) page.recommended() else page.allOff()
        rememberChange(CalmPageChange(before = page, after = next, button = button))
        apply(next)
    }

    fun onUndo() {
        lastChange?.let { apply(it.before) }
        rememberChange(null)
    }

    private fun apply(next: CalmPageState) {
        updateWeb { next.applyTo(it) }
        updateCalm { next.applyTo(it) }
        if (next.grayscale != page.grayscale) onGrayscale(next.grayscale)
        if (next.paperTint != page.paperTint) onPaperTint(next.paperTint)
    }
}

private val CHANGE_SAVER: Saver<CalmPageChange?, String> =
    Saver(
        save = { change -> change?.let { Json.encodeToString(it) } },
        restore = { Json.decodeFromString<CalmPageChange>(it) },
    )

@Composable
internal fun rememberCalmPageEdits(): CalmPageEdits {
    val context = LocalContext.current
    val webStore = remember(context) { LiveWebPrivacyStore.get(context) }
    val calmStore = remember(context) { CalmSettingsStore.get(context) }
    val web by webStore.settings.collectAsState()
    val calm by calmStore.settings.collectAsState()
    val look = LocalGlobalAppearance.current
    val appearance by producePresenter { appearancePresenter() }
    var lastChange by rememberSaveable(stateSaver = CHANGE_SAVER) { mutableStateOf<CalmPageChange?>(null) }
    val page = CalmPageState.of(web, calm, look.grayscale, look.paperTint)
    return CalmPageEdits(
        web = web,
        calm = calm,
        page = page,
        undoable = lastChange?.takeIf { it.canBeUndoneFrom(page) }?.button,
        updateWeb = webStore::update,
        updateCalm = calmStore::update,
        onGrayscale = { appearance.update(AppearanceKeys.Grayscale, it) },
        onPaperTint = { appearance.update(AppearanceKeys.PaperTint, it) },
        lastChange = lastChange,
        rememberChange = { lastChange = it },
    )
}
