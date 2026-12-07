package org.crux.ui.screen.settings

import org.crux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyClearAndHardenedSecureTest {
    @Test
    fun signedInMessageMentionsSignOut() {
        assertEquals(R.string.web_tweaks_clear_message, webSessionClearMessageRes(true, true))
    }

    @Test
    fun signedOutMessageDoesNotMentionSignOut() {
        assertEquals(
            R.string.privacy_web_session_clear_message_signed_out,
            webSessionClearMessageRes(false, true),
        )
    }

    @Test
    fun sharedProfileSignedInMessageMentionsSignOut() {
        assertEquals(
            R.string.privacy_web_session_clear_message_shared_signed_in,
            webSessionClearMessageRes(true, false),
        )
    }

    @Test
    fun sharedProfileSignedOutUsesSharedMessage() {
        assertEquals(R.string.web_tweaks_clear_message_shared, webSessionClearMessageRes(false, false))
    }

    @Test
    fun hardenedBrowserIsSecureOnlyOnPrivatePages() {
        assertFalse(hardenedBrowserNeedsSecureWindow(null))
        assertFalse(hardenedBrowserNeedsSecureWindow("https://example.com/article"))
        assertTrue(hardenedBrowserNeedsSecureWindow("https://www.instagram.com/direct/inbox/"))
        assertTrue(hardenedBrowserNeedsSecureWindow("https://x.com/messages"))
    }
}
