package org.crux.ui.screen.home

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * A small, signed-by-nothing, declarative patch on top of the built-in tweak rules. It can add or
 * remove selectors, add labels, or switch a tweak off. It never carries JavaScript or raw CSS. Its
 * [SiteRulesOverlay.listRules] are filter list lines, read like a public list's: they can name one of
 * the uBlock Origin scriptlets allowed for this file (OWN_FILE_SCRIPTLETS), never code of their own.
 * So the worst a tampered file can do is hide content, prune or edit site data, or turn off some of
 * a page's own scripts on these sites.
 */
internal data class TweakPatch(
    val disable: Boolean = false,
    val addCss: List<String> = emptyList(),
    val removeCss: List<String> = emptyList(),
    val addPostLabels: List<String> = emptyList(),
    val addHeadingLabels: List<String> = emptyList(),
    val addTabLabels: List<String> = emptyList(),
    val addPromptLabels: List<String> = emptyList(),
    val addButtonLabels: List<String> = emptyList(),
)

internal data class SiteRulesOverlay(
    val version: String,
    val patches: Map<SiteTweak, TweakPatch>,
    /** Filter list lines for the five sites, in uBlock Origin's syntax; exceptions apply to the public lists too. */
    val listRules: List<String> = emptyList(),
    /**
     * Known forwarding addresses: a keyword domain to the site it redirects to (a registrable
     * domain). Links showing one of them get an "ad address for …" label in the page; data only.
     */
    val forwardingDomains: Map<String, String> = emptyMap(),
) {
    fun patchFor(tweak: SiteTweak): TweakPatch? = patches[tweak]

    fun disables(tweak: SiteTweak): Boolean = patches[tweak]?.disable == true

    companion object {
        val Empty = SiteRulesOverlay(version = "", patches = emptyMap())
    }
}

/** This rule with [patch] applied. `js` and `rawCss` are never touched; null patch changes nothing. */
internal fun TweakRule.withPatch(patch: TweakPatch?): TweakRule {
    if (patch == null) return this
    val removed = patch.removeCss.toSet()
    return copy(
        css = (css.filterNot { it in removed } + patch.addCss).distinct(),
        nextCss = nextCss.filterNot { it in removed },
        postLabels = (postLabels + patch.addPostLabels).distinct(),
        headingLabels = (headingLabels + patch.addHeadingLabels).distinct(),
        tabLabels = (tabLabels + patch.addTabLabels).distinct(),
        promptLabels = (promptLabels + patch.addPromptLabels).distinct(),
        buttonLabels = (buttonLabels + patch.addButtonLabels).distinct(),
    )
}

internal sealed interface OverlayParseResult {
    data class Ok(
        val overlay: SiteRulesOverlay,
    ) : OverlayParseResult

    data class Rejected(
        val reason: String,
    ) : OverlayParseResult
}

private const val SUPPORTED_SCHEMA = 1
internal const val OVERLAY_MAX_CHARS = 64 * 1024
private const val MAX_TWEAKS = 100
private const val MAX_LIST_RULES = 200
private const val MAX_LIST_RULE_LENGTH = 2_000
private const val MAX_LIST_ENTRIES = 40
private const val MAX_VERSION_LENGTH = 40
private const val MAX_SELECTOR_LENGTH = 300
private const val MAX_LABEL_LENGTH = 60
private const val MIN_LABEL_TEXT = 2
private val VERSION_PATTERN = Regex("^[A-Za-z0-9._-]+$")
private val FORBIDDEN_SELECTOR_CHARS = setOf('{', '}', '<', '@', ';', '\\', '`')
private val FORBIDDEN_SELECTOR_WORDS = listOf("url(", "expression(", "javascript:", "/*", "*/", "__")

/** Selectors that would hide the page itself; the engine's guard would pause them, but never ship them. */
private val PAGE_ROOT_SELECTORS = setOf("html", "body", "main", ":root", "*", "[role=\"main\"]", "[role=main]")

private const val FIELD_DISABLE = "disable"
private const val FIELD_ADD_CSS = "addCss"
private const val FIELD_REMOVE_CSS = "removeCss"
private const val FIELD_ADD_POST = "addPostLabels"
private const val FIELD_ADD_HEADING = "addHeadingLabels"
private const val FIELD_ADD_TAB = "addTabLabels"
private const val FIELD_ADD_PROMPT = "addPromptLabels"
private const val FIELD_ADD_BUTTON = "addButtonLabels"

private class OverlayRejection(
    reason: String,
) : Exception(reason)

private fun reject(reason: String): Nothing = throw OverlayRejection(reason)

internal fun parseSiteRulesOverlay(
    json: String,
    appVersionCode: Int,
): OverlayParseResult =
    try {
        OverlayParseResult.Ok(parseOrThrow(json, appVersionCode))
    } catch (e: OverlayRejection) {
        OverlayParseResult.Rejected(e.message ?: "Invalid rules file")
    } catch (
        @Suppress("TooGenericExceptionCaught") e: Exception,
    ) {
        OverlayParseResult.Rejected("Not valid JSON")
    }

private fun parseOrThrow(
    text: String,
    appVersionCode: Int,
): SiteRulesOverlay {
    if (text.length > OVERLAY_MAX_CHARS) reject("File is too large")
    val root = Json.parseToJsonElement(text) as? JsonObject ?: reject("Top level must be an object")
    val schema = root.optionalInt("schema") ?: reject("Missing schema")
    if (schema != SUPPORTED_SCHEMA) reject("Unsupported schema")
    val version = parseVersion(root["version"])
    val min = root.optionalInt("minAppVersionCode")
    val max = root.optionalInt("maxAppVersionCode")
    if ((min != null && appVersionCode < min) || (max != null && appVersionCode > max)) {
        reject("not for this app version")
    }
    return SiteRulesOverlay(
        version,
        parseTweaks(root["tweaks"]),
        parseListRules(root["listRules"]),
        parseForwardingDomains(root["forwardingDomains"]),
    )
}

private const val MAX_FORWARDING_DOMAINS = 500

/** A lowercase host name: labels of letters, digits and inner hyphens, a letter-only top level. */
private val HOST_NAME = Regex("^(?=.{4,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$")

private fun parseForwardingDomains(element: JsonElement?): Map<String, String> {
    if (element == null) return emptyMap()
    val obj = element as? JsonObject ?: reject("forwardingDomains must be an object")
    if (obj.size > MAX_FORWARDING_DOMAINS) reject("forwardingDomains has too many entries")
    return obj.entries.associate { (from, value) ->
        val primitive = value as? JsonPrimitive ?: reject("forwardingDomains values must be text")
        if (!primitive.isString) reject("forwardingDomains values must be text")
        val key = from.trim().lowercase().removePrefix("www.")
        val to = primitive.content.trim().lowercase()
        if (!HOST_NAME.matches(key) || !HOST_NAME.matches(to)) reject("forwardingDomains has a bad host: ${from.take(MAX_LABEL_LENGTH)}")
        if (registrableDomain(key) == registrableDomain(to)) reject("forwardingDomains entry points to itself: ${key.take(MAX_LABEL_LENGTH)}")
        key to to
    }
}

private fun parseListRules(element: JsonElement?): List<String> {
    if (element == null) return emptyList()
    val array = element as? JsonArray ?: reject("listRules must be a list")
    if (array.size > MAX_LIST_RULES) reject("listRules has too many entries")
    return array.map { item ->
        val primitive = item as? JsonPrimitive ?: reject("listRules entries must be text")
        if (!primitive.isString) reject("listRules entries must be text")
        val line = primitive.content.trim()
        if (line.length > MAX_LIST_RULE_LENGTH || line.any { it.isISOControl() }) reject("listRules entry is too long")
        if (!isForOurSites(line)) reject("listRules entry is not for one of the sites: ${line.take(MAX_LABEL_LENGTH)}")
        line
    }
}

private fun JsonObject.optionalInt(key: String): Int? {
    val element = this[key] ?: return null
    val primitive = element as? JsonPrimitive ?: reject("$key must be a number")
    if (primitive.isString) reject("$key must be a number")
    return primitive.intOrNull ?: reject("$key must be a whole number")
}

private fun parseVersion(element: JsonElement?): String {
    val primitive = element as? JsonPrimitive ?: reject("Missing version")
    if (!primitive.isString) reject("version must be text")
    val version = primitive.content
    if (version.isEmpty() || version.length > MAX_VERSION_LENGTH) reject("version has a bad length")
    if (!VERSION_PATTERN.matches(version)) reject("version has bad characters")
    return version
}

private fun parseTweaks(element: JsonElement?): Map<SiteTweak, TweakPatch> {
    if (element == null) return emptyMap()
    val tweaks = element as? JsonObject ?: reject("tweaks must be an object")
    if (tweaks.size > MAX_TWEAKS) reject("Too many tweaks")
    val byName = SiteTweak.values().associateBy { it.name }
    return tweaks.entries.associate { (name, value) ->
        val tweak = byName[name] ?: reject("Unknown tweak: ${name.take(MAX_LABEL_LENGTH)}")
        tweak to parsePatch(name, value)
    }
}

private fun parsePatch(
    name: String,
    element: JsonElement,
): TweakPatch {
    val obj = element as? JsonObject ?: reject("$name must be an object")
    val known =
        setOf(
            FIELD_DISABLE, FIELD_ADD_CSS, FIELD_REMOVE_CSS, FIELD_ADD_POST,
            FIELD_ADD_HEADING, FIELD_ADD_TAB, FIELD_ADD_PROMPT, FIELD_ADD_BUTTON,
        )
    obj.keys.firstOrNull { it !in known }?.let { reject("Unknown field in $name: ${it.take(MAX_LABEL_LENGTH)}") }
    return TweakPatch(
        disable = parseDisable(obj[FIELD_DISABLE]),
        addCss = parseStrings(obj[FIELD_ADD_CSS], FIELD_ADD_CSS, ::validSelector),
        removeCss = parseStrings(obj[FIELD_REMOVE_CSS], FIELD_REMOVE_CSS, ::validSelector),
        addPostLabels = parseStrings(obj[FIELD_ADD_POST], FIELD_ADD_POST, ::validLabel),
        addHeadingLabels = parseStrings(obj[FIELD_ADD_HEADING], FIELD_ADD_HEADING, ::validLabel),
        addTabLabels = parseStrings(obj[FIELD_ADD_TAB], FIELD_ADD_TAB, ::validLabel),
        addPromptLabels = parseStrings(obj[FIELD_ADD_PROMPT], FIELD_ADD_PROMPT, ::validLabel),
        addButtonLabels = parseStrings(obj[FIELD_ADD_BUTTON], FIELD_ADD_BUTTON, ::validLabel),
    )
}

private fun parseDisable(element: JsonElement?): Boolean {
    if (element == null) return false
    val primitive = element as? JsonPrimitive ?: reject("disable must be true or false")
    if (primitive.isString) reject("disable must be true or false")
    return primitive.booleanOrNull ?: reject("disable must be true or false")
}

private fun parseStrings(
    element: JsonElement?,
    field: String,
    validate: (String, String) -> String,
): List<String> {
    if (element == null) return emptyList()
    val array = element as? JsonArray ?: reject("$field must be a list")
    if (array.size > MAX_LIST_ENTRIES) reject("$field has too many entries")
    return array.map { item ->
        val primitive = item as? JsonPrimitive ?: reject("$field entries must be text")
        if (!primitive.isString) reject("$field entries must be text")
        validate(field, primitive.content)
    }
}

private fun validSelector(
    field: String,
    value: String,
): String {
    if (value.isEmpty() || value.length > MAX_SELECTOR_LENGTH) reject("$field has a selector with a bad length")
    if (value.any { it in FORBIDDEN_SELECTOR_CHARS || it.isISOControl() }) {
        reject("$field has a selector with a forbidden character")
    }
    if (FORBIDDEN_SELECTOR_WORDS.any { value.contains(it, ignoreCase = true) }) {
        reject("$field has a selector with forbidden text")
    }
    if (!isBalanced(value)) reject("$field has a selector with an unclosed bracket or quote")
    if (value.split(',').any { it.trim().lowercase() in PAGE_ROOT_SELECTORS }) reject("$field has a selector that matches the whole page")
    return value
}

/**
 * True when every bracket, parenthesis and quote closes in order. An unclosed one would run on into
 * the next switch's rules in the shared stylesheet and silently drop them.
 */
internal fun isBalanced(selector: String): Boolean {
    val open = ArrayDeque<Char>()
    var quote: Char? = null
    var escaped = false
    for (ch in selector) {
        when {
            escaped -> escaped = false
            quote != null && ch == '\\' -> escaped = true
            quote != null -> if (ch == quote) quote = null
            ch == '"' || ch == '\'' -> quote = ch
            ch == '[' || ch == '(' -> open.addLast(ch)
            ch == ']' -> if (open.removeLastOrNull() != '[') return false
            ch == ')' -> if (open.removeLastOrNull() != '(') return false
        }
    }
    return quote == null && open.isEmpty()
}

private fun validLabel(
    field: String,
    value: String,
): String {
    val label = value.trim()
    if (label.isEmpty() || label.length > MAX_LABEL_LENGTH) reject("$field has a label with a bad length")
    if (label.any { it.isISOControl() }) reject("$field has a label with a control character")
    if (label.contains("__")) reject("$field has a label with forbidden text")
    // A trailing * makes a label a prefix; a near-empty prefix would match every post's text.
    if (label.trimEnd('*').trim().length < MIN_LABEL_TEXT) reject("$field has a label that is too short")
    return label
}
