package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * A row that is hidden for its heading ("People you may know") goes alone: never the feed it lies in,
 * not even when it arrives before the first post. Runs LinkedIn's real page script under node; the
 * pages and cases are in `live-web-linkedin/headings.js`, the fake browser is the one for X's pages.
 */
@RunWith(Parameterized::class)
class LiveWebHeadingRowsBehaviourTest(
    @Suppress("unused") private val name: String,
    private val problem: String?,
) {
    @Test
    fun holds() = assertNull(problem, problem)

    companion object {
        private const val TIMEOUT_SECONDS = 60L
        private val resources = File("src/test/resources")

        private fun writtenScript(): File =
            File("build/page-scripts/linkedin").apply {
                mkdirs()
                val config = LiveWebConfig.defaultsFor(LiveWebSite.LinkedIn)
                val script = buildSiteScript(LiveWebSite.LinkedIn, config.tweaks, hideEngagementCounts = false, bridgeToken = "t")
                File(this, "linkedin.js").writeText(requireNotNull(script))
            }

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> {
            val runner = File(resources, "live-web-x/run.js").path
            val cases = File(resources, "live-web-linkedin/headings.js").path
            val process =
                ProcessBuilder(NodeHarness.require(), runner, writtenScript().path, cases)
                    .redirectErrorStream(true)
                    .start()
            val output = process.inputStream.bufferedReader().readText()
            check(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "node did not finish" }
            check(process.exitValue() == 0) { output }
            return Json
                .parseToJsonElement(output.trim().lines().last())
                .jsonObject
                .map { (name, problem) -> arrayOf(name, problem.jsonPrimitive.contentOrNull) }
        }
    }
}
