package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What the page scripts tell the app carries a secret of the page, so that nothing else on the page can
 * speak in their name. A page that replaces the browser's functions after the start must never get to see
 * it. The cases are in `live-web-x/secret.js`, and run what each site really gets.
 */
class LiveWebBridgeSecretTest {
    @Test
    fun noPageGetsToSeeTheSecret() {
        val node = NodeHarness.require()
        val folder = File("build/page-scripts/secret").apply { mkdirs() }
        val catalog = ListScriptletsTest.shippedCatalog()
        LiveWebSite.entries.forEach { site ->
            val scripts = LiveWebConfig.defaultsFor(site).documentStartScripts(site, bridgeToken = "s3cretpage", catalog = catalog)
            File(folder, "${site.name}.js").writeText(scripts.joinToString("\n;\n"))
        }
        val cases = File("src/test/resources/live-web-x")
        val process =
            ProcessBuilder(node, File(cases, "run.js").path, folder.path, File(cases, "secret.js").path)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor(60, TimeUnit.SECONDS)) { "node did not finish" }
        check(process.exitValue() == 0) { output }
        val problems =
            Json.parseToJsonElement(output.trim().lines().last()).jsonObject.mapNotNull { (name, problem) ->
                problem.jsonPrimitive.contentOrNull?.let { "$name: $it" }
            }
        assertEquals("", problems.joinToString("\n"))
    }
}
