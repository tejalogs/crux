package org.crux.data.datastore.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AppSettingsRedactionTest {
    private val base = AppSettings(version = "1")

    @Test
    fun translationKeysAreBlanked() {
        val withKey = base.copy(translateConfig = base.translateConfig.copy(provider = AppSettings.TranslateConfig.Provider.DeepL(apiKey = "secret")))
        val provider = withKey.withoutApiKeys().translateConfig.provider as AppSettings.TranslateConfig.Provider.DeepL
        assertEquals("", provider.apiKey)
    }

    @Test
    fun cloudAiKeyIsBlankedAndOtherFieldsKept() {
        val ai = AppSettings.AiConfig.Type.OpenAI(serverUrl = "https://example.com", apiKey = "secret", model = "m")
        val withKey = base.copy(aiConfig = base.aiConfig.copy(type = ai))
        val type = withKey.withoutApiKeys().aiConfig.type as AppSettings.AiConfig.Type.OpenAI
        assertEquals("", type.apiKey)
        assertEquals("https://example.com", type.serverUrl)
        assertEquals("m", type.model)
    }

    @Test
    fun settingsWithoutKeysAreUnchanged() {
        assertEquals(base, base.withoutApiKeys())
    }
}
