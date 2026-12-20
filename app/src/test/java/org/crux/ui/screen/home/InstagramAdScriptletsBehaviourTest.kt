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
 * Runs the real script of Instagram's two data switches together, as a page gets them by default
 * (uBlock Origin's json-prune with [INSTAGRAM_STORY_REEL_AD_SCRIPTLETS] and json-edit with
 * [INSTAGRAM_FEED_AD_SCRIPTLETS]), under node, against data in the shapes Instagram's web app reads:
 * stories and Reels with their separate ad lists, and feed batches whose posts carry "ad": null
 * while ads carry an object, both in a later answer and inside the page's own HTML.
 */
class InstagramAdScriptletsBehaviourTest {
    private val results: JsonObject by lazy { run() }

    @Test
    fun storyAndReelsAdsAreRemovedAndPeoplesStoriesAndReelsKept() {
        assertEquals("reel-1 reel-2|none", results.str("stories"))
        assertEquals("reel-1 reel-2|none", results.str("fetchedThenParsed"))
        assertEquals("clip-1 clip-2|none", results.str("reels"))
    }

    @Test
    fun onlyThoseTwoAdListsGo() {
        // Other injected units, the same name elsewhere, and data without ads are left as sent.
        assertEquals("reel-1 reel-2|none|keep", results.str("siblingKept"))
        assertEquals("ad-1", results.str("otherPath"))
        assertEquals("reel-1 reel-2|none", results.str("noAds"))
    }

    @Test
    fun feedAdsGoAndPeoplesPostsAndPagingStay() {
        assertEquals("p1 p2 p3|c", results.str("feed"))
        assertEquals("p1 p2|c", results.str("feedInPageHtml"))
        // Exactly the cap is still removed.
        assertEquals("p1", results.str("fiveAds"))
        assertEquals("clip-1|kept", results.str("reelsSibling"))
    }

    @Test
    fun eachBatchIsJudgedOnItsOwn() {
        // Two batches read at once: ads leave the one with people's posts; the ads-only one stays whole.
        assertEquals("p1|a2 a3", results.str("twoBatches"))
    }

    @Test
    fun onlyTextNamingTheFeedAndOnlyTheKnownPlacesAreRead() {
        // The key spelled with an escape: the text does not name the feed, so it is left as sent.
        assertEquals("p1 a1", results.str("noNeedle"))
        // A feed-shaped object anywhere else is left as sent.
        assertEquals("p1 a1", results.str("elsewhereFeed"))
    }

    @Test
    fun anUnusualFeedBatchIsLeftWhole() {
        // No post marked "ad": null, so never empty a batch or take a post with no ad field for an ad.
        assertEquals("a1 a2", results.str("onlyAds"))
        assertEquals("p1 a1 p2", results.str("noAdField"))
        // More marked posts than the cap: the mark changed meaning.
        assertEquals("p1 a0 a1 a2 a3 a4 a5", results.str("tooManyAds"))
        // A post with no ad field next to ones with "ad": null is kept.
        assertEquals("p1 p2", results.str("mixedFields"))
    }

    @Test
    fun theAnswerItselfAndJsonParseStayUntouched() {
        assertEquals("true", results.str("rawHasAds"))
        assertEquals("true", results.str("parseNative"))
        assertEquals("[1,2]", results.str("plain"))
        assertEquals("""{"edges":[{"node":{"id":"z","ad":{"ad_id":1}}}]}""", results.str("otherJson"))
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.content ?: "null"

    private fun run(): JsonObject {
        val node = NodeHarness.require()
        val catalog = ListScriptletsTest.shippedCatalog()
        val script =
            requireNotNull(
                scriptletScript(
                    LiveWebSite.Instagram,
                    setOf(SiteTweak.InstagramStoryReelAdData, SiteTweak.InstagramFeedAdData),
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
// uBlock Origin's helpers keep the browser's own XMLHttpRequest.open; the page never uses it here.
class FakeXHR { open() {} send() {} }
globalThis.XMLHttpRequest = FakeXHR;
const stories = (extra = {}) => ({ data: {
  xdt_api__v1__feed__reels_media: { reels_media: [{ id: 'reel-1' }, { id: 'reel-2' }] },
  ...extra,
} });
const withAds = () => stories({ xdt_injected_story_units: { ad_media_items: [{ id: 'ad-1' }, { id: 'ad-2' }] } });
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
const P = (o) => JSON.parse(JSON.stringify(o));
const E = (id, ad) => (ad === undefined ? { node: { id } } : { node: { id, ad } });
const AD = (n) => ({ ad_id: 'x' + n, items: [{ pk: 'm' + n }] });
const feed = (edges) => ({ data: { xdt_api__v1__feed__timeline__connection: { edges, page_info: { end_cursor: 'c', has_next_page: true } } } });
const posts = (o) => o.data.xdt_api__v1__feed__timeline__connection.edges.map((e) => e.node.id).join(' ');
(async () => {
  const out = {};
  out.stories = summary(P(withAds()));
  const raw = await (await fetch('https://www.instagram.com/graphql/query')).text();
  out.rawHasAds = String(raw.includes('ad_media_items'));
  out.fetchedThenParsed = summary(JSON.parse(raw.replace('for (;;);', '')));
  const reels = P({ data: {
    xdt_api__v1__clips__home__connection_v2: { edges: [{ node: { id: 'clip-1' } }, { node: { id: 'clip-2' } }] },
    xdt_injected_reels_units: { ad_media_items: [{ id: 'rad-1' }] },
  } });
  const injected = reels.data.xdt_injected_reels_units;
  out.reels = reels.data.xdt_api__v1__clips__home__connection_v2.edges.map((e) => e.node.id).join(' ') + '|' +
    (injected && injected.ad_media_items ? 'ads' : 'none');
  const sibling = stories({ xdt_injected_story_units: { ad_media_items: [{ id: 'ad-1' }], other: 'keep' } });
  out.siblingKept = summary(P(sibling));
  const elsewhere = { xdt_injected_story_units: { ad_media_items: [{ id: 'ad-1' }] } };
  out.otherPath = P(elsewhere).xdt_injected_story_units.ad_media_items.map((a) => a.id).join(' ');
  out.noAds = summary(P(stories()));
  const f = P(feed([E('p1', null), E('a1', AD(1)), E('p2', null), E('a2', AD(2)), E('p3', null)]));
  out.feed = posts(f) + '|' + f.data.xdt_api__v1__feed__timeline__connection.page_info.end_cursor;
  const page = P({ require: [['ScheduledServerJS', 'handle', null, [{ __bbox: { require: [['RelayPrefetchedStreamCache', 'next', [],
    ['k', { __bbox: { result: feed([E('p1', null), E('a1', AD(1)), E('p2', null)]) } }]]] } }]]] });
  const inner = page.require[0][3][0].__bbox.require[0][3][1].__bbox.result;
  out.feedInPageHtml = posts(inner) + '|' + inner.data.xdt_api__v1__feed__timeline__connection.page_info.end_cursor;
  out.onlyAds = posts(P(feed([E('a1', AD(1)), E('a2', AD(2))])));
  out.noAdField = posts(P(feed([E('p1'), E('a1', AD(1)), E('p2')])));
  out.tooManyAds = posts(P(feed([E('p1', null), ...Array.from({ length: 6 }, (_, i) => E('a' + i, AD(i)))])));
  out.mixedFields = posts(P(feed([E('p1', null), E('p2'), E('a1', AD(1))])));
  out.fiveAds = posts(P(feed([E('p1', null), ...[0, 1, 2, 3, 4].map((i) => E('a' + i, AD(i)))])));
  const twin = P({ require: [['ScheduledServerJS', 'handle', null, [{ __bbox: { require: [
    ['RelayPrefetchedStreamCache', 'next', [], ['k1', { __bbox: { result: feed([E('p1', null), E('a1', AD(1))]) } }]],
    ['RelayPrefetchedStreamCache', 'next', [], ['k2', { __bbox: { result: feed([E('a2', AD(2)), E('a3', AD(3))]) } }]],
  ] } }]]] });
  out.twoBatches = twin.require[0][3][0].__bbox.require.map((r) => posts(r[3][1].__bbox.result)).join('|');
  const C = 'xdt_api__v1__feed__timeline__connection';
  out.noNeedle = posts(JSON.parse(JSON.stringify(feed([E('p1', null), E('a1', AD(1))])).replace(C, C.slice(0, -1) + '\\u006e')));
  out.elsewhereFeed = posts(P({ x: feed([E('p1', null), E('a1', AD(1))]) }).x);
  const rs = P({ data: { xdt_api__v1__clips__home__connection_v2: { edges: [{ node: { id: 'clip-1' } }] },
    xdt_injected_reels_units: { ad_media_items: [{ id: 'rad-1' }], tracking: 'kept' } } });
  out.reelsSibling = rs.data.xdt_api__v1__clips__home__connection_v2.edges.map((e) => e.node.id).join(' ') + '|' + rs.data.xdt_injected_reels_units.tracking;
  out.otherJson = JSON.stringify(JSON.parse('{"edges":[{"node":{"id":"z","ad":{"ad_id":1}}}]}'));
  out.parseNative = String(Function.prototype.toString.call(JSON.parse).includes('[native code]'));
  out.plain = JSON.stringify(JSON.parse('[1,2]'));
  console.log(JSON.stringify(out));
})();
            """.trimIndent()
    }
}
