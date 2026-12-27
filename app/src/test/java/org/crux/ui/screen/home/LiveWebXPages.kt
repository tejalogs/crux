package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Runs the real page scripts for X against made-up pages of both its clients, under node. The pages
 * and the cases are JavaScript, in `src/test/resources/live-web-x`: `dom.js` and `page.js` are the fake
 * browser, `x-client.js` the markup. Here the scripts are written out, one file for each set of
 * switches a case can ask for, and the cases' answers are read back.
 */
internal object LiveWebXPages {
    private const val TIMEOUT_SECONDS = 120L
    private const val TOKEN = "t"
    private val folder = File("build/page-scripts/x")
    private val cases = File("src/test/resources/live-web-x")

    /** What public lists say about X's newer client today (EasyList and AdGuard Base, GPL-3.0). */
    private val listRules =
        sequenceOf(
            "x.com##div[role=\"article\"]:has([id$=\"-promoted\"])",
            "x.com##[id^=\"urt\"] > ul > li:has([target=\"_blank\"][href*=\"?twclid=\"])",
        )

    private fun script(
        tweaks: Collection<SiteTweak>,
        counts: Boolean = false,
        community: CommunityRules = CommunityRules.Empty,
    ): String =
        requireNotNull(buildSiteScript(LiveWebSite.X, tweaks.toSet(), hideEngagementCounts = counts, bridgeToken = TOKEN, community = community))

    private val written: File by lazy {
        val x = SiteTweak.forSite(LiveWebSite.X)
        val scripts =
            x.associate { it.name to runCatching { script(listOf(it)) }.getOrDefault("") } +
                mapOf(
                    "all" to script(x),
                    "defaults" to script(LiveWebConfig.defaultsFor(LiveWebSite.X).tweaks),
                    "metrics" to script(emptyList(), counts = true),
                    "following" to xOpenOnFollowingScript(),
                    "leaks" to xAdLeakScript(TOKEN),
                    "save" to EXTRACT_BOOKMARK_POST_SCRIPT,
                    "read" to READ_POST_SCRIPT,
                    "unread" to unreadObserverScript(LiveWebSite.X, TOKEN),
                    "lists" to script(emptyList(), community = parseCommunityRules(listRules, LiveWebSite.X)),
                )
        folder.mkdirs()
        scripts.forEach { (name, text) -> File(folder, "$name.js").writeText(text) }
        folder
    }

    /** Each case of [file] and what went wrong in it, or null when it holds. */
    fun run(file: String): List<Array<Any?>> {
        val node = NodeHarness.require()
        val process =
            ProcessBuilder(node, File(cases, "run.js").path, written.path, File(cases, file).path)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "node did not finish $file" }
        check(process.exitValue() == 0) { output }
        return Json
            .parseToJsonElement(output.trim().lines().last())
            .jsonObject
            .map { (name, problem) -> arrayOf(name, problem.jsonPrimitive.contentOrNull) }
    }
}
