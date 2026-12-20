package org.crux.data.datastore.model

/**
 * A copy of these settings with every API key blanked, for the exported backup file. Crux no
 * longer uses cloud translation or cloud AI (only the on-device model), so these keys are leftovers
 * from older versions; writing them into a readable JSON file the person may store or share would
 * only expose them. Importing such a backup leaves those dead providers without a key, which
 * changes nothing the app does.
 */
internal fun AppSettings.withoutApiKeys(): AppSettings {
    val aiType =
        when (val type = aiConfig.type) {
            is AppSettings.AiConfig.Type.OpenAI -> type.copy(apiKey = "")
            is AppSettings.AiConfig.Type.OnDevice -> type
        }
    val translateProvider =
        when (val provider = translateConfig.provider) {
            is AppSettings.TranslateConfig.Provider.DeepL -> provider.copy(apiKey = "")
            is AppSettings.TranslateConfig.Provider.GoogleCloud -> provider.copy(apiKey = "")
            is AppSettings.TranslateConfig.Provider.LibreTranslate -> provider.copy(apiKey = "")
            AppSettings.TranslateConfig.Provider.AI,
            AppSettings.TranslateConfig.Provider.GoogleWeb,
            -> provider
        }
    return copy(
        aiConfig = aiConfig.copy(type = aiType),
        translateConfig = translateConfig.copy(provider = translateProvider),
    )
}
