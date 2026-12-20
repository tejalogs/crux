package org.crux.ui.screen.home

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A released app rejects the whole published site-rules file when it meets a tweak name or patch
 * field it does not know, and keeps its old copy without a word. So every name in the live file
 * must be known to every version the file still claims to support. The names each release
 * accepts are in site-rules-compat.json (made by tools/site-rules-compat/extract.py).
 */
class SiteRulesCompatTest {
    private class Accepted(
        val tweaks: Set<String>,
        val fields: Set<String>,
    )

    private val published = File("../web/rules/site-rules.json")
    private val fixtureFile = File("src/test/resources/site-rules-compat.json")
    private val properties = File("../fdroid.properties")
    private val overlaySource = File("src/main/java/org/crux/ui/screen/home/SiteRulesOverlay.kt")
    private val fieldConstant = Regex("const val FIELD_[A-Z_]+ = \"(\\w+)\"")

    private fun names(element: JsonElement?): Set<String> =
        (element as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }.toSet()

    private fun fixture(): Map<Int, Accepted> {
        assertTrue("missing ${fixtureFile.absolutePath}", fixtureFile.isFile)
        val versions = Json.parseToJsonElement(fixtureFile.readText()).jsonObject.getValue("versions").jsonObject
        return versions.entries.associate { (code, entry) ->
            val obj = entry.jsonObject
            code.toInt() to Accepted(names(obj["tweaks"]), names(obj["fields"]))
        }
    }

    /**
     * What this source tree's own parser accepts: the tweak enum and the patch field constants.
     * It stands in for the current version until extract.py has put that version in the fixture.
     */
    private fun currentSourceAccepts(): Accepted {
        assertTrue("missing ${overlaySource.absolutePath}", overlaySource.isFile)
        val fields = fieldConstant.findAll(overlaySource.readText()).map { it.groupValues[1] }.toSet()
        assertTrue("no FIELD_ constants found in ${overlaySource.name}", fields.isNotEmpty())
        return Accepted(SiteTweak.values().map { it.name }.toSet(), fields)
    }

    /** The fixture, plus the current source as the entry for [released] when the fixture lacks it. */
    private fun fixtureWithCurrent(released: Int): Map<Int, Accepted> {
        val recorded = fixture()
        return if (released in recorded) recorded else recorded + (released to currentSourceAccepts())
    }

    private fun releasedVersionCode(): Int {
        assertTrue("missing ${properties.absolutePath}", properties.isFile)
        val line = properties.readLines().firstOrNull { it.startsWith("versionCode=") }
        val code = line?.substringAfter('=')?.trim()?.toIntOrNull()
        return requireNotNull(code) { "versionCode not found in fdroid.properties" }
    }

    private fun root(): JsonObject = Json.parseToJsonElement(published.readText()).jsonObject

    private fun JsonObject.optionalInt(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

    @Test
    fun fixtureHasEarlierReleases() {
        // A missing entry for the current versionCode is fine (see fixtureWithCurrent); regenerate
        // the fixture with tools/site-rules-compat/extract.py before tagging.
        assertTrue("site-rules-compat.json has no versions", fixture().isNotEmpty())
    }

    @Test
    fun fileIsForTheVersionsItClaims() {
        val released = releasedVersionCode()
        val min = root().optionalInt("minAppVersionCode")
        val max = root().optionalInt("maxAppVersionCode")
        assertTrue("minAppVersionCode $min is above the released versionCode $released", min == null || min <= released)
        assertTrue("maxAppVersionCode $max is below the released versionCode $released", max == null || max >= released)
    }

    @Test
    fun everyNameIsKnownToEveryVersionTheFileSupports() {
        val released = releasedVersionCode()
        val min = root().optionalInt("minAppVersionCode") ?: 0
        val max = root().optionalInt("maxAppVersionCode") ?: Int.MAX_VALUE
        val tweaks = (root()["tweaks"] as? JsonObject).orEmpty()
        val fields = tweaks.values.flatMap { it.jsonObject.keys }.toSet()
        val problems = mutableListOf<String>()
        for ((code, accepted) in fixtureWithCurrent(released).toSortedMap()) {
            // Versions outside the file's range skip the file on purpose, so they cannot choke on it.
            if (code < min || code > max || code > released) continue
            (tweaks.keys - accepted.tweaks).forEach { problems += "versionCode $code does not know tweak $it" }
            (fields - accepted.fields).forEach { problems += "versionCode $code does not know patch field $it" }
        }
        assertEquals(problems.joinToString("\n"), emptyList<String>(), problems)
    }
}
