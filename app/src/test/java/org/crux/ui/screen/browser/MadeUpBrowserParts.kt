package org.crux.ui.screen.browser

import android.content.Context
import android.os.Looper
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.ComposeTestRule
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.crux.data.adblock.BlockerKind
import org.crux.data.adblock.BlockerStatus
import org.crux.data.adblock.PageBlocker
import org.crux.data.adblock.PageCosmetics
import org.crux.data.adblock.PageRequest
import org.crux.ui.presenter.invoke
import org.crux.ui.presenter.settings.LinkOpenDefaultsPresenter
import org.crux.ui.screen.settings.LinkExceptions
import org.robolectric.Shadows.shadowOf

/** A list with one entry: ads.example. */
private object OneAdHost : PageBlocker {
    override val status = MutableStateFlow(BlockerStatus(BlockerKind.Brave))

    override fun blocks(request: PageRequest) = "ads.example" in request.url

    override fun cosmetics(pageUrl: String) = PageCosmetics.None

    override fun moreCss(
        classes: Collection<String>,
        ids: Collection<String>,
        exceptions: Set<String>,
    ) = ""
}

/** What a page of Crux's browser needs, for tests: a small list and a WebView that loads nothing. */
internal fun madeUpParts(
    app: Context,
    phoneSites: () -> Set<String> = { emptySet() },
    makeWebView: (Context, String) -> WebView = { context, _ -> WebView(context) },
) = BrowserParts(
    app = app,
    blocker = OneAdHost,
    choices = { LinkChoices(clean = true, inReader = false, inCrux = true, phoneSites = phoneSites()) },
    makeWebView = makeWebView,
    background = Dispatchers.Unconfined,
)

/**
 * The sites that always open in the person's own browser, as they are stored. The screen itself runs
 * its presenter on a clock that Robolectric winds up once for all tests, so here it runs on the test's.
 */
@Composable
internal fun StoredExceptions() = LinkExceptions(remember { LinkOpenDefaultsPresenter() }.invoke(), onBack = {})

/** Waits for something that is first written to the settings on disk. */
internal fun ComposeTestRule.waitForStored(condition: () -> Boolean) =
    waitUntil(STORED_WITHIN_MS) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        condition()
    }

private const val STORED_WITHIN_MS = 10_000L
