package org.crux.ui.screen.settings

import org.crux.R
import org.junit.Assert.assertEquals
import org.junit.Test

class WebSessionsCardTest {
    @Test
    fun signedInUsesSignOutLabel() {
        assertEquals(R.string.privacy_web_session_sign_out, webSessionActionLabelRes(true))
    }

    @Test
    fun signedOutUsesClearLabel() {
        assertEquals(R.string.privacy_web_session_clear, webSessionActionLabelRes(false))
    }

    @Test
    fun signedInUsesSignOutDescription() {
        assertEquals(R.string.privacy_web_session_sign_out_cd, webSessionActionCdRes(true))
    }

    @Test
    fun signedOutUsesClearDescription() {
        assertEquals(R.string.privacy_web_session_clear_cd, webSessionActionCdRes(false))
    }
}
