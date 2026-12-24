package org.crux.ui.picture

import androidx.compose.runtime.Composable
import kotlin.test.assertTrue
import org.crux.ui.screen.settings.AboutScreen
import org.crux.ui.screen.settings.AccountsScreen
import org.crux.ui.screen.settings.AdvancedSettingsScreen
import org.crux.ui.screen.settings.AiConfigScreen
import org.crux.ui.screen.settings.AppearanceThemeScreen
import org.crux.ui.screen.settings.BehaviorScreen
import org.crux.ui.screen.settings.PrivacyCheckupScreen
import org.crux.ui.screen.settings.PrivacySettingsScreen
import org.crux.ui.screen.settings.SettingsScreen
import org.crux.ui.screen.settings.StorageScreen
import org.junit.Test
import org.robolectric.annotation.Config

/** Every settings screen, each in its own app start because two screens cannot share one presenter slot. */
@Config(qualifiers = PICTURE_TALL_PHONE)
class ScreenTourPicturesTest : ScreenPictureTest() {
    @Test
    fun home() = drawn("settings-home") { SettingsScreen(navigate = {}, onBack = {}) }

    @Test
    fun accounts() = drawn("settings-accounts") { AccountsScreen(onBack = {}, navigate = {}) }

    @Test
    fun appearance() = drawn("settings-appearance") { AppearanceThemeScreen(onBack = {}, toColorPicker = {}) }

    @Test
    fun browsing() = drawn("settings-browsing") { BehaviorScreen(toLinkOpenDefaults = {}, onBack = {}) }

    @Test
    fun privacy() = drawn("settings-privacy") { PrivacySettingsScreen(onBack = {}, toTrafficLog = {}, toPrivacyTweaks = {}) }

    @Test
    fun checkup() = drawn("settings-checkup") { PrivacyCheckupScreen(onBack = {}, onOpenRoute = {}) }

    @Test
    fun ai() = drawn("settings-ai") { AiConfigScreen(onBack = {}) }

    @Test
    fun storage() = drawn("settings-storage") { StorageScreen(onBack = {}) }

    @Test
    fun about() = drawn("settings-about") { AboutScreen(onBack = {}, toOpenSourceLicenses = {}) }

    @Test
    fun advanced() = drawn("settings-advanced") { AdvancedSettingsScreen(onBack = {}, navigate = {}) }

    private fun drawn(
        name: String,
        content: @Composable () -> Unit,
    ) = assertTrue(picture(name, content = content).length() > 0, name)
}
