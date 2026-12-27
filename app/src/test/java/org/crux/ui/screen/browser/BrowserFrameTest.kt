package org.crux.ui.screen.browser

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.crux.ui.picture.ScreenPictureTest
import org.crux.ui.theme.CruxTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** How much of the screen a page gets between the bar and what Android draws at the bottom. */
class BrowserFrameTest : ScreenPictureTest() {
    private val shown = BrowserState(pane = BrowserPane.Page, address = "https://example.com/form", visible = true)

    private fun pageBottom() = rule.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot.bottom

    private fun showInsets(
        navigation: Int,
        keyboard: Int,
    ) {
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigation))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
                .build()
        rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(rule.activity.findViewById(android.R.id.content), insets) }
        rule.waitForIdle()
    }

    /** The keyboard covers Android's own buttons, so their height must not be left free a second time. */
    @Test
    fun thePageEndsWhereTheKeyboardBegins() {
        rule.setContent {
            CruxTheme { BrowserFrame(shown, { 0 }, BrowserBarActions(), onOpenTyped = {}) { Box(Modifier.fillMaxSize().testTag("page")) } }
        }
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        showInsets(navigation = 100, keyboard = 0)
        assertEquals(screen - 100, pageBottom(), 1f)
        showInsets(navigation = 100, keyboard = 700)
        assertEquals(screen - 700, pageBottom(), 1f)
    }
}
