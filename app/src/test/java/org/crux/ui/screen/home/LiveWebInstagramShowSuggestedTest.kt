package org.crux.ui.screen.home

import android.webkit.ValueCallback
import android.webkit.WebView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** "Show suggested posts": the page is asked first, and only one that does not answer is built anew. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class LiveWebInstagramShowSuggestedTest {
    private class AnsweringWebView(
        private val answer: String?,
    ) : WebView(RuntimeEnvironment.getApplication()) {
        val asked = mutableListOf<String>()

        override fun evaluateJavascript(
            script: String,
            resultCallback: ValueCallback<String?>?,
        ) {
            asked += script
            resultCallback?.onReceiveValue(answer)
        }
    }

    private fun waysOnAfter(answer: String?): Int {
        var others = 0
        val page = AnsweringWebView(answer)
        page.showInstagramSuggestions { others++ }
        assertEquals(listOf(INSTAGRAM_SHOW_SUGGESTED_JS), page.asked)
        return others
    }

    @Test
    fun aPageThatTookTheWordStaysAsItIs() = assertEquals(0, waysOnAfter("false"))

    @Test
    fun aPageThatDoesNotAnswerIsBuiltAnew() = listOf("true", "null", null).forEach { assertEquals("answer $it", 1, waysOnAfter(it)) }

    @Test
    fun onlyTheScriptThatFindsTheEndListensAndTheNameSaysNothing() {
        val usual = LiveWebConfig.defaultsFor(LiveWebSite.Instagram).tweaks

        fun script(tweaks: Set<SiteTweak>) = buildSiteScript(LiveWebSite.Instagram, tweaks, bridgeToken = "t").orEmpty()
        assertTrue(script(usual).contains(INSTAGRAM_SHOW_SUGGESTED_EVENT))
        assertFalse(script(usual - SiteTweak.InstagramSuggested).contains(INSTAGRAM_SHOW_SUGGESTED_EVENT))
        assertFalse(Regex("crux|cx|suggest", RegexOption.IGNORE_CASE).containsMatchIn(INSTAGRAM_SHOW_SUGGESTED_EVENT))
    }
}
