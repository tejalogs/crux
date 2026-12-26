package org.crux.ui.screen.home

import android.content.Context
import android.content.MutableContextWrapper
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import org.crux.ui.screen.crux.hasSession
import java.lang.ref.WeakReference

/**
 * One visit to a site's separate screen, with the page it shows: the home tab's own when this is only
 * another view of it, or else one that the visit builds, follows settings changes with and destroys.
 *
 * It outlives the screen while another one lies on top (Crux's browser, a settings page), so coming
 * back finds the page as it was, and it ends when the screen is closed for good.
 */
@Stable
internal class SiteScreenPages(
    private val site: LiveWebSite,
    private val app: Context,
    private val firstUrl: String,
    val ownsPage: Boolean,
) : ViewModel() {
    /** The home screen's pages. It makes new ones when Android builds the activity again. */
    private var home: LiveWebPages? = null

    /** Goes up whenever the page has to be built again. */
    var generation by mutableIntStateOf(0)
        private set

    /** The page stopped twice in a short time: it comes back only when the person asks. */
    var waitsForTap by mutableStateOf(false)
        private set

    private val signedInAtOpen = site.hasSession()

    /** An own page talks to whatever screen is in front, and never keeps a closed one alive. */
    private val around = MutableContextWrapper(app)

    /** Places on screen that show this visit: normally one, for a moment two when one slides over the other. */
    private var places = 0

    private var own: LiveWebPage? = null

    /** Where the last own page was when it ended. */
    private var place: String? = null
    private var restartsAtHome = false
    private var losses = emptyList<Long>()
    private var lastLossWasCrash = true
    private var showsHomePage = false
    private var signInStartedOn = WeakReference<LiveWebPage>(null)

    /** The page that is there already, if any. */
    val standing: LiveWebPage? get() = if (ownsPage) own else home?.open(site)

    /** The page for [config], built only if none that fits is there. Null when Android System WebView is missing or being updated. */
    fun build(
        config: LiveWebConfig,
        activity: Context,
    ): LiveWebPage? =
        try {
            if (ownsPage) ownPage(config, activity) else homePage(config, activity)
        } catch (e: RuntimeException) {
            Log.w("SiteScreen", "WebView could not be created for ${site.label}", e)
            null
        }

    private fun ownPage(
        config: LiveWebConfig,
        activity: Context,
    ): LiveWebPage {
        around.setBaseContext(activity)
        own?.takeIf { it.fits(config) }?.let { return it }
        letOwnPageGo()
        return LiveWebPage(site, around, startUrl = nextUrl(config.tweaks), config = config).also {
            own = it
            restartsAtHome = false
        }
    }

    /** Asked for once in a visit: the home screen's pages put a page right that is opened, and this one may be halfway through a sign-in. */
    private fun homePage(
        config: LiveWebConfig,
        activity: Context,
    ): LiveWebPage? =
        home?.open(site)?.takeIf { showsHomePage && it.fits(config) }
            ?: home?.page(site, activity, config)?.also { showsHomePage = true }

    private fun LiveWebPage.fits(wanted: LiveWebConfig): Boolean = config == wanted && !rendererCrashed

    /** A page built again goes on where the person was, unless that place kept stopping it. */
    private fun nextUrl(tweaks: Set<SiteTweak>): String {
        if (restartsAtHome) return site.startUrlFor(tweaks)
        val here = place ?: return site.openUrl(firstUrl, tweaks)
        val host = runCatching { java.net.URI(here).host }.getOrNull()
        return if (site.allows(host)) here else site.openUrl(firstUrl, tweaks)
    }

    private fun letOwnPageGo() {
        val gone = own ?: return
        own = null
        place = gone.currentUrl
        gone.destroy()
    }

    /** The visit has a place on screen, in [activity]. */
    fun appear(activity: Context) {
        places += 1
        around.setBaseContext(activity)
        if (ownsPage) home?.linkPages?.onShown(this)
    }

    /** That place is gone: another screen is in front, or this one is closing. */
    fun disappear() {
        places -= 1
        if (places > 0) return
        around.setBaseContext(app)
        if (ownsPage) home?.linkPages?.onCovered(this)
    }

    /** Whether the page can be opened again without anything getting lost: nothing typed, chosen or still being sent. */
    suspend fun canSpareItsPage(): Boolean {
        val page = own?.takeIf { !it.rendererCrashed } ?: return true
        val moment = PageMoment(page.currentUrl, page.changeWait.after, page.hasSteppedBack, page.changeWait.isChoosingFile)
        return moment.letsChangesIn() && !page.webView.holdsTypedText()
    }

    /** Lets the page go for now. The next look at this visit builds it again, where it was. */
    fun rest() = letOwnPageGo()

    /** The home screen this visit was opened over, right now. */
    fun follow(homePages: LiveWebPages?) {
        home = homePages
    }

    fun tryAgain() {
        generation += 1
    }

    fun onRendererGone(page: LiveWebPage) {
        lastLossWasCrash = page.rendererDidCrash
        val nowMs = System.currentTimeMillis()
        val action =
            if (ownsPage) {
                losses = RendererRecovery.record(losses, nowMs)
                letOwnPageGo()
                RendererRecovery.decide(losses, nowMs)
            } else {
                home?.onRendererGone(site, page.rendererDidCrash)
            }
        if (action == RendererRecoveryAction.Rebuild) generation += 1 else waitsForTap = true
    }

    /** The person tapped Reload after the page kept stopping. */
    fun reloadOnTap() {
        if (ownsPage) {
            restartsAtHome = true
            losses = emptyList()
        } else {
            // Only a real crash can come from the saved place; memory taken back by Android cannot.
            if (lastLossWasCrash) LiveWebSessionState.clear(app, site)
            home?.forgetRendererLoss(site)
        }
        waitsForTap = false
        generation += 1
    }

    /** True once for each page, so a screen that was only covered does not start the sign-in over. */
    fun startsSignInOn(page: LiveWebPage): Boolean {
        if (signInStartedOn.get() === page) return false
        signInStartedOn = WeakReference(page)
        return true
    }

    override fun onCleared() = end()

    /** The screen is closed for good. Brings the home tab up to date with a sign-in or sign-out made here. */
    fun end() {
        val signedIn = site.hasSession()
        if (ownsPage) {
            home?.linkPages?.onOver(this)
            letOwnPageGo()
            if (shouldReloadHomeTab(signedInAtOpen, signedIn)) home?.reload(site)
            return
        }
        val page = home?.open(site)?.takeIf { !it.rendererCrashed } ?: return
        val url = page.webView.url
        if (signedIn && LiveWebSessionState.isLeftoverSignInUrl(url)) page.webView.loadUrl(site.startUrlFor(page.config.tweaks))
        if (!signedIn && isExternalOAuthUrl(url)) page.webView.loadUrl(site.startUrlForSession())
    }
}

/** This visit, kept with the screen's entry on the back stack. */
@Composable
internal fun rememberSiteScreenPages(
    site: LiveWebSite,
    start: SiteScreenStart,
    homePages: LiveWebPages?,
): SiteScreenPages {
    val context = LocalContext.current
    val open = { SiteScreenPages(site, context.applicationContext, start.url, ownsPage = start.ownsPage || homePages == null) }
    val owner = LocalViewModelStoreOwner.current
    val pages =
        if (owner == null || owner === LocalActivity.current) {
            // While the app is being set up this screen is on no back stack: there, going away is closing.
            remember { open() }.also { DisposableEffect(it) { onDispose(it::end) } }
        } else {
            viewModel(viewModelStoreOwner = owner, key = "${site.name} ${start.url}") { open() }
        }
    pages.follow(homePages)
    DisposableEffect(pages, context) {
        pages.appear(context)
        onDispose(pages::disappear)
    }
    return pages
}
