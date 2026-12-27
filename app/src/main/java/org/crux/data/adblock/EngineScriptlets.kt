package org.crux.data.adblock

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.crux.ui.screen.home.ScriptletCall
import org.crux.ui.screen.home.neverRuns
import java.util.Base64

/**
 * uBlock Origin's scriptlets (`assets/ubo-scriptlets.json`) in the form Brave's engine reads, so a
 * list's `##+js(...)` rule runs the same code here as in uBlock Origin.
 *
 * Two rules of the app stay in force. A scriptlet kept for trusted sources only runs for uBlock
 * Origin's own lists: it carries a permission the engine grants to no other list. And the ones that
 * click, navigate, or write cookies or site storage ([neverRuns]) are left out for every list, so a
 * page is only ever answered by the person. Cookie notices are hidden, never accepted or refused.
 */
internal object EngineScriptlets {
    /** Matches `TRUSTED` in native/adblock/src/engine.rs. */
    private const val TRUSTED = 1

    fun fromAsset(asset: String): ByteArray {
        val root = Json.parseToJsonElement(asset).jsonObject
        val functions = root.getValue("functions").jsonObject
        val scriptlets =
            root
                .getValue("scriptlets")
                .jsonArray
                .map { Scriptlet.read(it.jsonObject) }
                .filterNot { it.isLeftOut }
        val own = scriptlets.mapTo(HashSet()) { it.key }
        val helpers = scriptlets.flatMap { it.helpers }.distinct().filterNot { it in own }
        return buildJsonArray {
            helpers.forEach { key -> addResource(key, "fn/javascript", source(functions, key)) }
            scriptlets.forEach { scriptlet ->
                addResource(scriptlet.key, "application/javascript", source(functions, scriptlet.key), scriptlet)
            }
        }.toString().encodeToByteArray()
    }

    private fun source(
        functions: JsonObject,
        key: String,
    ): String = functions.getValue(key).jsonObject.text("source")

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

    private fun JsonArrayBuilder.addResource(
        name: String,
        mime: String,
        source: String,
        scriptlet: Scriptlet? = null,
    ) = addJsonObject {
        put("name", name)
        putJsonObject("kind") { put("mime", mime) }
        put("content", Base64.getEncoder().encodeToString(source.encodeToByteArray()))
        if (scriptlet != null) {
            putJsonArray("aliases") { scriptlet.aliases.forEach { add("$it.js") } }
            putJsonArray("dependencies") { scriptlet.helpers.forEach { add(it) } }
            if (scriptlet.trusted) put("permission", TRUSTED)
        }
    }

    private class Scriptlet(
        val name: String,
        val aliases: List<String>,
        val trusted: Boolean,
        /** Every function it needs, by uBlock Origin's file name; its own comes last. */
        needs: List<String>,
    ) {
        val key: String = needs.last()
        val helpers: List<String> = needs.dropLast(1)
        val isLeftOut: Boolean = (aliases + name).any { neverRuns(ScriptletCall(it, emptyList())) }

        companion object {
            fun read(entry: JsonObject): Scriptlet {
                val name = entry.text("name")
                return Scriptlet(
                    name = name,
                    aliases = (entry["aliases"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content },
                    // A trusted- name stays trusted even if an older asset forgot to mark it.
                    trusted = entry.getValue("trusted").jsonPrimitive.boolean || name.startsWith("trusted-"),
                    needs = entry.getValue("needs").jsonArray.map { it.jsonPrimitive.content },
                )
            }
        }
    }
}
