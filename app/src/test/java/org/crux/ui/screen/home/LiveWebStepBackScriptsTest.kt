package org.crux.ui.screen.home

import android.app.Application
import android.content.Context
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

private const val WARNING = "https://www.instagram.com/accounts/scraping_warning/"

/** The scripts every new document of the page would get now. */
private val inEveryDocument = mutableListOf<String>()

@Implements(WebViewFeature::class)
class DocumentStartFeature {
    companion object {
        @JvmStatic
        @Implementation
        fun isFeatureSupported(feature: String): Boolean = feature == WebViewFeature.DOCUMENT_START_SCRIPT
    }
}

@Implements(WebViewCompat::class)
class DocumentStartScripts {
    companion object {
        @JvmStatic
        @Implementation
        @Suppress("UnusedParameter")
        fun addDocumentStartJavaScript(
            webView: WebView,
            script: String,
            allowedOriginRules: Set<String>,
        ): ScriptHandler {
            inEveryDocument += script
            return ScriptHandler { inEveryDocument -= script }
        }
    }
}

/** On a WebView that runs Crux's scripts before a page's own, as every phone of the last years has. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = Application::class,
    instrumentedPackages = ["androidx.webkit"],
    shadows = [AnsweringWebView::class, DocumentStartFeature::class, DocumentStartScripts::class],
)
class LiveWebStepBackScriptsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    @After
    fun startClean() {
        inEveryDocument.clear()
        forgetInstagramCare(context)
    }

    private fun instagram(opensSite: Boolean = false) =
        LiveWebPage(LiveWebSite.Instagram, context, config = LiveWebConfig.defaultsFor(LiveWebSite.Instagram), opensSite = opensSite)

    private fun LiveWebPage.movesTo(address: String) = shadowOf(webView).webViewClient.doUpdateVisitedHistory(webView, address, false)

    @Test
    fun aWarningTakesEveryScriptOffAllLaterDocuments() {
        val page = instagram(opensSite = true)
        assertTrue("usually there are some", inEveryDocument.isNotEmpty())
        page.movesTo("https://www.instagram.com/p/DAbc123/")
        assertTrue(inEveryDocument.isNotEmpty())
        page.movesTo(WARNING)
        assertEquals(emptyList<String>(), inEveryDocument)
    }

    @Test
    fun aSecondPageThatShowsTheSameWarningLetsItsScriptsGoToo() {
        instagram().movesTo(WARNING)
        inEveryDocument.clear()
        val other = instagram()
        assertTrue(inEveryDocument.isNotEmpty())
        other.movesTo(WARNING)
        assertEquals(emptyList<String>(), inEveryDocument)
    }

    @Test
    fun aLinkToTheWarningTakesNothingAway() {
        val page = LiveWebPage(LiveWebSite.Instagram, context, startUrl = WARNING, config = LiveWebConfig.defaultsFor(LiveWebSite.Instagram))
        page.movesTo(WARNING)
        assertTrue(inEveryDocument.isNotEmpty())
    }
}
