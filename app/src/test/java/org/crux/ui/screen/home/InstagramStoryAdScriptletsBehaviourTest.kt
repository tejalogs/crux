package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Runs the real script of "Remove story ads from Instagram's data" (uBlock Origin's json-prune with
 * [INSTAGRAM_STORY_AD_SCRIPTLETS]) under node, against story data in the shape Instagram's web app
 * reads: people's stories plus the ads it slots between them under data.xdt_injected_story_units.
 */
class InstagramStoryAdScriptletsBehaviourTest {
    private val results: JsonObject by lazy { run() }

    @Test
    fun storyAdsAreRemovedAndPeoplesStoriesKept() {
        assertEquals("reel-1 reel-2|none", results.str("parsed"))
        assertEquals("reel-1 reel-2|none", results.str("fetchedThenParsed"))
    }

    @Test
    fun onlyThatOneFieldGoes() {
        // Other injected units, the same name elsewhere, and data without ads are left as sent.
        assertEquals("reel-1 reel-2|none|keep", results.str("siblingKept"))
        assertEquals("ad-1", results.str("otherPath"))
        assertEquals("reel-1 reel-2|none", results.str("noAds"))
    }

    @Test
    fun theAnswerItselfAndJsonParseStayUntouched() {
        assertEquals("true", results.str("rawHasAds"))
        assertEquals("true", results.str("parseNative"))
        assertEquals("[1,2]", results.str("plain"))
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.content ?: "null"

    private fun run(): JsonObject {
        val node = NodeHarness.require()
        val catalog = ListScriptletsTest.shippedCatalog()
        val script =
            requireNotNull(
                scriptletScript(
                    LiveWebSite.Instagram,
                    setOf(SiteTweak.InstagramStoryAdData),
                    SiteRulesOverlay.Empty,
                    CommunityRules.Empty,
                    catalog,
                ),
            )
        val dir = kotlin.io.path.createTempDirectory("igads").toFile()
        try {
            val file = File(dir, "harness.js").apply { writeText(HARNESS + "\n" + script + "\n" + CASES) }
            val process = ProcessBuilder(node, file.path).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertEquals("harness did not finish", true, process.waitFor(30, TimeUnit.SECONDS))
            assertEquals("harness failed:\n$output", 0, process.exitValue())
            return Json.parseToJsonElement(output.trim().lines().last()).jsonObject
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val HARNESS =
            """
// Fake browser on instagram.com: fetch answers Instagram-shaped story data.
globalThis.self = globalThis;
globalThis.window = globalThis;
globalThis.document = { location: { hostname: 'www.instagram.com', href: 'https://www.instagram.com/' } };
const stories = (extra = {}) => ({ data: {
  xdt_api__v1__feed__reels_media: { reels_media: [{ id: 'reel-1' }, { id: 'reel-2' }] },
  ...extra,
} });
const withAds = () => stories({ xdt_injected_story_units: { ad_media_items: [{ id: 'ad-1' }, { id: 'ad-2' }] } });
// uBlock Origin's helpers keep the browser's own XMLHttpRequest.open; the page never uses it here.
class FakeXHR { open() {} send() {} }
globalThis.XMLHttpRequest = FakeXHR;
globalThis.fetch = async function () {
  return new Response('for (;;);' + JSON.stringify(withAds()), { status: 200 });
};
            """.trimIndent()

        val CASES =
            """
const summary = (o) => {
  const reels = o.data.xdt_api__v1__feed__reels_media.reels_media.map((r) => r.id).join(' ');
  const units = o.data.xdt_injected_story_units;
  const ads = units && units.ad_media_items ? units.ad_media_items.map((a) => a.id).join(' ') : 'none';
  return units && units.other ? reels + '|' + ads + '|' + units.other : reels + '|' + ads;
};
(async () => {
  const out = {};
  out.parsed = summary(JSON.parse(JSON.stringify(withAds())));
  const raw = await (await fetch('https://www.instagram.com/graphql/query')).text();
  out.rawHasAds = String(raw.includes('ad_media_items'));
  out.fetchedThenParsed = summary(JSON.parse(raw.replace('for (;;);', '')));
  const sibling = stories({ xdt_injected_story_units: { ad_media_items: [{ id: 'ad-1' }], other: 'keep' } });
  out.siblingKept = summary(JSON.parse(JSON.stringify(sibling)));
  const elsewhere = { xdt_injected_story_units: { ad_media_items: [{ id: 'ad-1' }] } };
  out.otherPath = JSON.parse(JSON.stringify(elsewhere)).xdt_injected_story_units.ad_media_items.map((a) => a.id).join(' ');
  out.noAds = summary(JSON.parse(JSON.stringify(stories())));
  out.parseNative = String(Function.prototype.toString.call(JSON.parse).includes('[native code]'));
  out.plain = JSON.stringify(JSON.parse('[1,2]'));
  console.log(JSON.stringify(out));
})();
            """.trimIndent()
    }
}
