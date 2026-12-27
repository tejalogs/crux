package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Writes what each site's page really gets at document start to `app/build/page-scripts/<site>.js`, so
 * it can be tried in a browser on a local test page, and checks that a JavaScript engine reads it.
 */
class PageScriptFilesTest {
    @Test
    fun everySitesScriptsAreValidJavaScript() {
        val node = NodeHarness.require()
        val catalog = ListScriptletsTest.shippedCatalog()
        LiveWebSite.entries.forEach { site ->
            val scripts = LiveWebConfig.defaultsFor(site).documentStartScripts(site, bridgeToken = "local-test", catalog = catalog)
            val file = File("build/page-scripts", "${site.name}.js")
            file.parentFile?.mkdirs()
            // Each script runs in its own scope on a phone too; a failure in one must not stop the next.
            file.writeText(scripts.joinToString("\n;\n"))
            val check = ProcessBuilder(node, "--check", file.path).redirectErrorStream(true).start()
            val output = check.inputStream.bufferedReader().readText()
            assertEquals("node did not finish on $site", true, check.waitFor(CHECK_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertEquals("$site: $output", 0, check.exitValue())
        }
    }

    private companion object {
        const val CHECK_TIMEOUT_SECONDS = 30L
    }
}
