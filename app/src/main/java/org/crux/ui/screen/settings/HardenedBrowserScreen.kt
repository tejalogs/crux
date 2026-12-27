package org.crux.ui.screen.settings

import androidx.compose.runtime.Composable
import org.crux.ui.screen.browser.BrowserScreen
import org.crux.ui.screen.home.tabNeedsSecureWindow

/** Crux's browser, opened from Settings without a link: it asks for an address. */
@Composable
internal fun HardenedBrowserScreen(onBack: () -> Unit) = BrowserScreen(url = null, onBack = onBack)

/** Crux's browser follows the site-tab rule: secure window only on a private page. */
internal fun hardenedBrowserNeedsSecureWindow(url: String?): Boolean = tabNeedsSecureWindow(isVisible = true, url = url)
