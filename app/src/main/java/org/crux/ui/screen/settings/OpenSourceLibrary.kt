package org.crux.ui.screen.settings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.crux.data.privacy.UBlockLiteFilter
import org.crux.ui.screen.home.ScriptletCatalogStore

/** A third-party library that ships inside Crux, as listed by the AboutLibraries Gradle plugin. */
internal data class OpenSourceLibrary(
    val id: String,
    val name: String,
    val version: String,
    /** Display names of the licenses; empty when the library does not declare one. */
    val licenses: List<String>,
    val website: String?,
    /** True for bundled data whose source states no formal license; shown as "used with credit". */
    val usedWithCreditOnly: Boolean = false,
)

/**
 * Licenses for libraries whose published POM declares none, checked by hand against the upstream
 * repository and used only when the generated data lists no license. Empty while every library
 * declares its own.
 */
internal val UNDECLARED_LICENSE_OVERRIDES: Map<String, String> = emptyMap()

/**
 * Data files shipped in assets are not Gradle dependencies, so AboutLibraries cannot list them;
 * they are credited by hand. Each entry's id is "asset:" plus the file name.
 */
internal val BUNDLED_DATA_CREDITS: List<OpenSourceLibrary> =
    listOf(
        OpenSourceLibrary(
            id = "asset:" + UBlockLiteFilter.ASSET_NAME,
            name = "Peter Lowe's Ad and tracking server list",
            version = "",
            licenses = emptyList(),
            website = "https://pgl.yoyo.org/adservers/",
            usedWithCreditOnly = true,
        ),
        // uBlock Origin's own code, shipped unchanged (tools/ubo-scriptlets/build.mjs).
        OpenSourceLibrary(
            id = "asset:" + ScriptletCatalogStore.ASSET,
            name = "uBlock Origin scriptlets",
            version = "1.77.4",
            licenses = listOf("GNU General Public License v3.0 or later"),
            website = "https://github.com/gorhill/uBlock",
        ),
    )

private val LIBRARY_ORDER = compareBy<OpenSourceLibrary>({ it.name.lowercase() }, { it.id })

/**
 * Reads the `aboutlibraries.json` generated at build time (res/raw). Unknown or malformed entries
 * are skipped instead of failing the whole screen.
 */
internal fun parseOpenSourceLibraries(json: String): List<OpenSourceLibrary> {
    val root = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull() ?: return emptyList()
    val licenseNames =
        (root["licenses"] as? JsonObject)
            .orEmpty()
            .mapValues { (key, value) ->
                (value as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull ?: key
            }
    val libraries = (root["libraries"] as? JsonArray).orEmpty()
    return libraries
        .mapNotNull { element ->
            val library = element as? JsonObject ?: return@mapNotNull null
            val id = library["uniqueId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name =
                library["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != id }
                    ?: id.substringAfter(':')
            val licenses =
                (library["licenses"] as? JsonArray)
                    .orEmpty()
                    .mapNotNull { it.jsonPrimitive.contentOrNull }
                    .map { licenseNames[it] ?: it }
                    .ifEmpty { listOfNotNull(UNDECLARED_LICENSE_OVERRIDES[id.lowercase()]) }
            val website =
                library["website"]?.jsonPrimitive?.contentOrNull
                    ?: (library["scm"] as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull
            OpenSourceLibrary(
                id = id,
                name = name,
                version = library["artifactVersion"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                licenses = licenses,
                website = website?.trim()?.takeIf { it.startsWith("https://") },
            )
        }.distinctBy { it.id }
        .sortedWith(LIBRARY_ORDER)
}

/** Adds the hand-kept credits for bundled data files to the parsed libraries, in one sorted list. */
internal fun withBundledDataCredits(libraries: List<OpenSourceLibrary>): List<OpenSourceLibrary> =
    (libraries + BUNDLED_DATA_CREDITS).distinctBy { it.id }.sortedWith(LIBRARY_ORDER)

private fun JsonObject?.orEmpty(): JsonObject = this ?: JsonObject(emptyMap())

private fun JsonArray?.orEmpty(): List<kotlinx.serialization.json.JsonElement> = this?.jsonArray ?: emptyList()
