package org.crux.ui.picture

import kotlin.test.assertTrue
import org.crux.ui.screen.settings.PrivacyTweaksScreen
import org.junit.Test
import org.robolectric.annotation.Config

class SettingsScreenPicturesTest : ScreenPictureTest() {
    @Test
    fun siteSwitchesLight() {
        assertTrue(picture("tweaks-light") { PrivacyTweaksScreen(onBack = {}) }.length() > 0)
    }

    @Test
    @Config(qualifiers = PICTURE_TALL_PHONE)
    fun siteSwitchesDark() {
        assertTrue(picture("tweaks-dark", dark = true) { PrivacyTweaksScreen(onBack = {}) }.length() > 0)
    }
}
