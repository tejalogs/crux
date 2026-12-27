package org.crux.ui.screen.browser

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What another app gets from a link on a page, and everything it does not. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class AppLinkTest {
    private val own = "org.crux.social"

    private fun read(url: String) = readAppLink(url, own)

    @Test
    fun aMailAddressGoesToAnyAppThatTakesIt() {
        val intent = read("mailto:someone@example.com?subject=Hi")
            .intent!!
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("mailto:someone@example.com?subject=Hi", intent.dataString)
        assertEquals(setOf(Intent.CATEGORY_BROWSABLE), intent.categories)
        assertNull(intent.`package`)
    }

    @Test
    fun anIntentLinkGivesItsAddressAndItsAppAndNothingElse() {
        val link =
            "intent://open/1#Intent;scheme=someapp;package=org.some.app;component=org.some.app/.Secret;" +
                "launchFlags=0x10000001;S.token=abc;S.browser_fallback_url=http%3A%2F%2Fsome.example%2Fopen;end"
        val read = read(link)
        val intent = read.intent!!
        assertEquals("someapp://open/1", intent.dataString)
        assertEquals("org.some.app", intent.`package`)
        assertNull("no screen of the app's choosing", intent.component)
        assertNull(intent.selector)
        assertNull("nothing the page wrote goes along", intent.extras)
        assertEquals(0, intent.flags)
        assertEquals("https://some.example/open", read.page)
    }

    @Test
    fun aWebAddressWithoutAnAppIsAPage() {
        val read = read("intent://www.example.com/a?b=c#Intent;scheme=https;end")
        assertNull(read.intent)
        assertEquals("https://www.example.com/a?b=c", read.page)
        val maps = read("intent://maps.example.com/x#Intent;scheme=https;package=org.maps;end")
        assertEquals("org.maps", maps.intent!!.`package`)
        assertEquals("https://maps.example.com/x", maps.page)
    }

    @Test
    fun cruxIsNeverTheTarget() {
        listOf(
            "intent://0a0b#Intent;scheme=crux;end",
            "intent://0a0b#Intent;scheme=CRUX;package=$own;end",
            "intent://x#Intent;scheme=someapp;package=$own;end",
            "intent:#Intent;component=$own/org.crux.MainActivity;end",
            "crux://0a0b",
            "flare-event://0a",
        ).forEach { assertNull(it, read(it).intent) }
    }

    @Test
    fun onlyViewingIsAllowedAndNeverAFileOrCode() {
        listOf(
            "intent://scan#Intent;scheme=zxing;action=org.scanner.SCAN;end",
            "intent://1234#Intent;scheme=tel;action=android.intent.action.CALL;end",
            "intent:///sdcard/x#Intent;scheme=file;package=org.some.app;end",
            "intent://org.crux/x#Intent;scheme=content;package=org.some.app;end",
            "intent:alert(1)#Intent;scheme=javascript;package=org.some.app;end",
            "intent:#Intent;end",
            "intent:nonsense;;;",
            "file:///sdcard/x",
            "javascript:alert(1)",
            "",
        ).forEach { assertNull(it, read(it).intent) }
    }

    @Test
    fun theOtherPageIsOnlyEverAWebPage() {
        val link = "intent://x#Intent;scheme=someapp;S.browser_fallback_url=javascript%3Aalert(1);end"
        assertNull(read(link).page)
        assertTrue(read(link).intent != null)
    }
}
