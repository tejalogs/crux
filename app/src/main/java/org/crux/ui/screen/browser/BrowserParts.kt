package org.crux.ui.screen.browser

import android.content.Context
import android.webkit.WebView
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.crux.data.adblock.PageBlocker
import org.crux.data.adblock.PageBlockers
import org.crux.data.adblock.PageRequest
import org.crux.data.adblock.StandIn
import org.crux.ui.screen.home.LiveWebPrivacyStore

/** What a page in Crux's browser needs from the rest of the app. Tests put their own in its place. */
internal class BrowserParts(
    val app: Context,
    val blocker: PageBlocker,
    val standIn: (PageRequest) -> StandIn? = { null },
    /** What the person has set about links, read each time a page wants to go somewhere. */
    val choices: () -> LinkChoices,
    /** A WebView that keeps everything in the store of the given name. */
    val makeWebView: (Context, String) -> WebView,
    val background: CoroutineDispatcher = Dispatchers.Default,
) {
    companion object {
        fun of(context: Context): BrowserParts {
            val app = context.applicationContext
            val settings = LiveWebPrivacyStore.get(app).settings
            return BrowserParts(
                app = app,
                blocker = PageBlockers.get(app),
                standIn = PageBlockers.standIns(app)::answerFor,
                choices = {
                    LinkChoices(
                        clean = settings.value.cleanOutgoingLinks,
                        inReader = false,
                        inCrux = true,
                        phoneSites = PhoneSites.hosts,
                    )
                },
                makeWebView = { activity, store -> makeBrowserWebView(activity, store, settings.value.allowPinchZoom) },
            )
        }
    }
}
