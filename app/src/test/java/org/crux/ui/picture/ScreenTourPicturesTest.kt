package org.crux.ui.picture

import androidx.compose.runtime.Composable
import org.crux.R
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
    fun home() = drawn("settings-home", R.string.settings_title) { SettingsScreen(navigate = {}, onBack = {}) }

    @Test
    fun accounts() = drawn("settings-accounts", R.string.crux_accounts_platforms_title) { AccountsScreen(onBack = {}, navigate = {}) }

    @Test
    fun appearance() = drawn("settings-appearance", R.string.settings_appearance_theme) { AppearanceThemeScreen(onBack = {}, toColorPicker = {}) }

    @Test
    fun browsing() = drawn("settings-browsing", R.string.ux_links_title) { BehaviorScreen(toLinkOpenDefaults = {}, onBack = {}) }

    @Test
    fun privacy() = drawn("settings-privacy", R.string.settings_privacy_app_lock) { PrivacySettingsScreen(onBack = {}, toTrafficLog = {}, toPrivacyTweaks = {}) }

    @Test
    fun checkup() = drawn("settings-checkup", R.string.privacy_checkup_intro) { PrivacyCheckupScreen(onBack = {}, onOpenRoute = {}) }

    @Test
    fun ai() = drawn("settings-ai", R.string.settings_ai_config_on_device_privacy) { AiConfigScreen(onBack = {}) }

    @Test
    fun storage() = drawn("settings-storage", R.string.settings_storage_title) { StorageScreen(onBack = {}) }

    @Test
    fun about() = drawn("settings-about", R.string.settings_about_description) { AboutScreen(onBack = {}, toOpenSourceLicenses = {}) }

    @Test
    fun advanced() = drawn("settings-advanced", R.string.settings_storage_app_log) { AdvancedSettingsScreen(onBack = {}, navigate = {}) }

    private fun drawn(
        name: String,
        says: Int,
        content: @Composable () -> Unit,
    ) {
        picture(name, content = content)
        assertSays(says)
    }
}
