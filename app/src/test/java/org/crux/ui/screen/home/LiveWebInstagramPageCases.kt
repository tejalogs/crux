package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Runs the real page scripts for Instagram against made-up pages under node. The pages and the cases
 * are JavaScript, in `src/test/resources/live-web-instagram`: `client.js` is the markup, `phone.js` the
 * screen and the finger around the fake browser in `live-web-x`. Here the scripts are written out, one
 * file for each set of switches a case can ask for, and the cases' answers are read back.
 */
internal object LiveWebInstagramPageCases {
    private const val TIMEOUT_SECONDS = 120L
    private const val TOKEN = "t"
    private val folder = File("build/page-scripts/instagram")
    private val cases = File("src/test/resources/live-web-instagram")

    /** A public list's rule that goes by the words of a post. */
    private val listRules = sequenceOf("www.instagram.com##article:has-text(win a prize)")

    private fun script(
        tweaks: Set<SiteTweak>,
        community: CommunityRules = CommunityRules.Empty,
    ): String = requireNotNull(buildSiteScript(LiveWebSite.Instagram, tweaks, bridgeToken = TOKEN, community = community))

    private val written: File by lazy {
        val usual = LiveWebConfig.defaultsFor(LiveWebSite.Instagram).tweaks
        val scripts =
            mapOf(
                "defaults" to script(usual),
                "suggested" to script(setOf(SiteTweak.InstagramSuggested)),
                "videos" to script(setOf(SiteTweak.InstagramHideVideos)),
                "calm" to script(usual + SiteTweak.InstagramHideVideos),
                "ask" to INSTAGRAM_SHOW_SUGGESTED_JS,
                "others" to script(usual - SiteTweak.InstagramSuggested),
                "reels" to script(setOf(SiteTweak.InstagramReels)),
                "noreels" to script(usual - SiteTweak.InstagramReels),
                "tap" to tapToPlayScript(),
                "lists" to script(usual, community = parseCommunityRules(listRules, LiveWebSite.Instagram)),
            )
        folder.mkdirs()
        scripts.forEach { (name, text) -> File(folder, "$name.js").writeText(text) }
        folder
    }

    /** Each case of [file] and what went wrong in it, or null when it holds. */
    fun run(file: String): List<Array<Any?>> {
        val process =
            ProcessBuilder(NodeHarness.require(), File(cases, "run.js").path, written.path, File(cases, file).path)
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
