package org.crux.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * What [site]'s page is built with right now: the person's settings, the rules and lists, and
 * anything shown for a few minutes. The home tab and the site's separate screen both ask here, so
 * they can never disagree about a page they share.
 *
 * A changed answer needs a fresh page. A page that is there keeps the config it was built with until
 * that can cost the person nothing: see [configFor] and [LetChangesIn].
 */
@Composable
internal fun rememberSiteConfig(site: LiveWebSite): LiveWebConfig {
    val context = LocalContext.current
    val store = remember(context) { LiveWebPrivacyStore.get(context) }
    val settings by store.settings.collectAsState()
    val rulesOverlay by SiteRulesStore.overlay.collectAsState()
    val communityRules by CommunityRulesStore.rules.collectAsState()
    val shown by ShowForNow.state.collectAsState()
    val care by remember(context) { InstagramCareStore.get(context) }.state.collectAsState()
    return remember(settings, rulesOverlay, communityRules, shown, care, site) {
        settings.configFor(site, rulesOverlay, communityRules[site] ?: CommunityRules.Empty, shown[site], care)
    }
}
