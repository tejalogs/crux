package org.crux.ui.screen.settings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.crux.CruxLinks
import org.crux.data.privacy.UBlockLiteFilter
import org.crux.ui.screen.home.LinkCleaningStore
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

/** How the page lists them. Stands before the lists below, which are sorted while this file loads. */
private val LIBRARY_ORDER = compareBy<OpenSourceLibrary>({ it.name.lowercase() }, { it.id })

/** Data files shipped in assets. Each entry's id is "asset:" plus the file name. */
private val ASSET_CREDITS: List<OpenSourceLibrary> =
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
        // Shipped as data, reduced from Brave's lists (tools/link-cleaning/build.py).
        OpenSourceLibrary(
            id = "asset:" + LinkCleaningStore.ASSET,
            name = "Brave's lists of tracking parameters",
            version = "",
            licenses = listOf("Mozilla Public License 2.0"),
            website = "https://github.com/brave/adblock-lists",
        ),
    )

/**
 * What blocks ads in Crux's own browser: a Rust library, which AboutLibraries cannot see either, and
 * the public lists it reads. The lists are fetched from their publishers and not shipped, but the
 * blocking is their authors' work, so they are named here too.
 */
private val BROWSER_BLOCKING_CREDITS: List<OpenSourceLibrary> =
    listOf(
        OpenSourceLibrary(
            id = "native:adblock",
            name = "Brave's ad-block engine (adblock-rust)",
            version = "0.14.0",
            licenses = listOf("Mozilla Public License 2.0"),
            website = "https://github.com/brave/adblock-rust",
        ),
        OpenSourceLibrary(
            id = "native:crates",
            name = "Rust libraries in the ad-block engine",
            version = "",
            licenses = listOf("MIT License", "Apache License 2.0", "Mozilla Public License 2.0", "Unicode License v3", "The Unlicense"),
            website = CruxLinks.REPOSITORY + "/blob/main/native/adblock/README.md",
        ),
        OpenSourceLibrary(
            id = "list:easylist",
            name = "EasyList, EasyPrivacy, EasyList Cookie Notices and IndianList",
            version = "",
            licenses = listOf("GNU General Public License v3.0 or later", "Creative Commons Attribution-ShareAlike 3.0"),
            website = "https://easylist.to/",
        ),
        OpenSourceLibrary(
            id = "list:ublock",
            name = "uBlock filters",
            version = "",
            licenses = listOf("GNU General Public License v3.0"),
            website = "https://github.com/uBlockOrigin/uAssets",
        ),
        OpenSourceLibrary(
            id = "list:adguard",
            name = "AdGuard filters",
            version = "",
            licenses = listOf("GNU General Public License v3.0"),
            website = "https://github.com/AdguardTeam/AdguardFilters",
        ),
        OpenSourceLibrary(
            id = "list:brave",
            name = "Brave's ad-block lists",
            version = "",
            licenses = listOf("Mozilla Public License 2.0"),
            website = "https://github.com/brave/adblock-lists",
        ),
    )

/**
 * What AboutLibraries cannot list, because it is no Gradle dependency, credited by hand and in the
 * order the page shows it.
 */
internal val BUNDLED_DATA_CREDITS: List<OpenSourceLibrary> =
    (ASSET_CREDITS + BROWSER_BLOCKING_CREDITS).sortedWith(LIBRARY_ORDER)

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
