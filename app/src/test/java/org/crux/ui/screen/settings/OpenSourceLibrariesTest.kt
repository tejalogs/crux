package org.crux.ui.screen.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSourceLibrariesTest {
    private val sample =
        """
        {
          "libraries": [
            {"uniqueId": "org.b:zeta", "name": "Zeta", "artifactVersion": "2.0", "licenses": ["MIT"], "website": "https://zeta.example"},
            {"uniqueId": "org.a:alpha", "name": "alpha", "artifactVersion": "1.0", "licenses": ["Apache-2.0", "X-Unknown"],
             "scm": {"url": "https://github.com/a/alpha.git"}},
            {"uniqueId": "com.github.x:bare", "name": "com.github.x:bare", "licenses": [], "website": "http://insecure.example"},
            {"name": "no id"},
            {"uniqueId": "org.b:zeta", "name": "Zeta duplicate", "licenses": []}
          ],
          "licenses": {
            "MIT": {"name": "MIT License"},
            "Apache-2.0": {"name": "Apache License 2.0"}
          }
        }
        """.trimIndent()

    @Test
    fun sortsByNameAndResolvesLicenseNames() {
        val libraries = parseOpenSourceLibraries(sample)
        assertEquals(listOf("alpha", "bare", "Zeta"), libraries.map { it.name })
        assertEquals(listOf("Apache License 2.0", "X-Unknown"), libraries.first().licenses)
        assertEquals("MIT License", libraries.last().licenses.single())
    }

    @Test
    fun usesScmUrlAndRejectsNonHttps() {
        val libraries = parseOpenSourceLibraries(sample).associateBy { it.id }
        assertEquals("https://github.com/a/alpha.git", libraries.getValue("org.a:alpha").website)
        assertNull(libraries.getValue("com.github.x:bare").website)
        assertTrue(libraries.getValue("com.github.x:bare").licenses.isEmpty())
    }

    @Test
    fun skipsEntriesWithoutIdAndDuplicates() {
        assertEquals(3, parseOpenSourceLibraries(sample).size)
    }

    @Test
    fun malformedInputGivesEmptyList() {
        assertTrue(parseOpenSourceLibraries("not json").isEmpty())
        assertTrue(parseOpenSourceLibraries("{}").isEmpty())
    }

    @Test
    fun aLibraryWithNoDeclaredLicenseShowsNoneUnlessCheckedByHand() {
        val json = """{"libraries":[{"uniqueId":"com.example:nolicense","name":"nolicense","licenses":[]}]}"""
        assertEquals(emptyList<String>(), parseOpenSourceLibraries(json).single().licenses)
    }

    @Test
    fun bundledDataCreditsNameTheSourceAndInventNoLicense() {
        assertTrue(BUNDLED_DATA_CREDITS.isNotEmpty())
        BUNDLED_DATA_CREDITS.forEach {
            // A data list is used with credit and no licence of its own; shipped code names its licence.
            assertTrue(it.name, it.usedWithCreditOnly == it.licenses.isEmpty())
            assertTrue(it.website.orEmpty().startsWith("https://"))
        }
        val scriptlets = BUNDLED_DATA_CREDITS.single { it.id == "asset:ubo-scriptlets.json" }
        assertEquals(listOf("GNU General Public License v3.0 or later"), scriptlets.licenses)
    }

    @Test
    fun creditsAreMergedIntoTheSortedList() {
        val merged = withBundledDataCredits(parseOpenSourceLibraries(sample))
        assertEquals(3 + BUNDLED_DATA_CREDITS.size, merged.size)
        val host = merged.single { it.id == "asset:ublock_lite_hosts.txt" }
        assertEquals("https://pgl.yoyo.org/adservers/", host.website)
        assertEquals(merged.map { it.name.lowercase() }, merged.map { it.name.lowercase() }.sorted())
    }

    @Test
    fun creditsAloneWhenNoLibrariesParsed() {
        assertEquals(BUNDLED_DATA_CREDITS, withBundledDataCredits(emptyList()))
    }

    @Test
    fun everyBundledAssetIsCredited() {
        val assets = File("src/main/assets").listFiles { f -> f.isFile && !f.name.startsWith(".") }.orEmpty()
        assertTrue(assets.isNotEmpty())
        assets.forEach { file ->
            assertNotNull(
                "${file.name} is bundled but has no entry in BUNDLED_DATA_CREDITS",
                BUNDLED_DATA_CREDITS.firstOrNull { it.id == "asset:" + file.name },
            )
        }
    }
}
