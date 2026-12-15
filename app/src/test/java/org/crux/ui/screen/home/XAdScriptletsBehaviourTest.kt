package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Runs the real script of "Remove ads from X's data" (uBlock Origin's json-edit scriptlets with
 * [X_AD_SCRIPTLETS]) under node, against a fake fetch, XMLHttpRequest and JSON.parse fed answers in
 * the shapes X's old and new web apps send: ad rows, ad replies inside a thread (as seen on a phone,
 * December 2026: item.itemContent.promotedMetadata, often alone in its own thread, which goes with it;
 * a thread that only starts with an ad keeps its real replies),
 * replies added to a thread later, header image
 * ads that carry no mark, and ordinary posts whose ad mark is null.
 */
class XAdScriptletsBehaviourTest {
    private val results: JsonObject by lazy { run() }

    @Test
    fun fetchDropsAdRowsAndAdRepliesInBothNamings() {
        assertEquals(KEPT, results.str("fetchNew"))
        assertEquals(KEPT, results.str("fetchOld"))
        assertEquals(KEPT, results.str("fetchText"))
    }

    @Test
    fun xhrIsFilteredTheSameWay() {
        assertEquals(KEPT, results.str("xhrText"))
        assertEquals(KEPT, results.str("xhrJson"))
    }

    @Test
    fun dataThePageReadsFromItsOwnHtmlIsFilteredToo() {
        assertEquals(KEPT, results.str("parsePage"))
        assertEquals("{\"a\":[1,2,{\"promoted_metadata\":null}]}", results.str("parsePlain"))
        assertEquals("true", results.str("parseNative"))
    }

    @Test
    fun otherAddressesAndAnswersFullOfAdsAreLeftWhole() {
        assertEquals(ALL, results.str("fetchOther"))
        assertEquals(ALL, results.str("xhrOther"))
        assertEquals("20", results.str("fetchMany"))
        // A thread full of ad replies is left whole too, rather than dropped with its real replies.
        assertEquals("23", results.str("threadMany"))
        // An empty module X sends itself, outside a post's replies, is kept, however the page reads it.
        listOf("homeEmptyModule", "homeEmptyModuleXhr", "homeEmptyModuleParse").forEach {
            assertEquals(it, "tweet-1 who-to-follow-1 cursor-bottom-1", results.str(it))
        }
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.content ?: "null"

    private fun run(): JsonObject {
        val node = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node").firstOrNull { canRun(it) }
        assumeTrue("node is not installed", node != null)
        val catalog = ListScriptletsTest.shippedCatalog()
        val script =
            requireNotNull(scriptletScript(LiveWebSite.X, setOf(SiteTweak.XFilterAdData), SiteRulesOverlay.Empty, CommunityRules.Empty, catalog))
        val dir = kotlin.io.path.createTempDirectory("xads").toFile()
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

    private fun canRun(command: String): Boolean =
        runCatching {
            val p = ProcessBuilder(command, "--version").redirectErrorStream(true).start()
            p.inputStream.readBytes()
            p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
        }.getOrDefault(false)

    private companion object {
        const val KEPT = "tweet-1 conversationthread-5 c-1 old-1 conversationthread-6 c-3 conversationthread-8 c-7 m-1"
        const val ALL =
            "tweet-1 promoted-tweet-9 rtb-image-ad-7 conversationthread-5 c-1 c-2 old-1 promoted-tweet-old conversationthread-6 c-3 c-4 " +
                "conversationthread-7 c-5 conversationthread-8 c-6 c-7 conversationthread-10 c-8 header-image-prompt-ad-ab header-image-prompt-ad-cd m-1 m-2"

        val HARNESS =
            """
// Fake browser: fetch, XMLHttpRequest and JSON.parse, fed X-shaped answers.
globalThis.self = globalThis;
globalThis.window = globalThis;
globalThis.document = { location: { hostname: 'x.com', href: 'https://x.com/' } };
const answers = {};
// A browser's Response.json() and xhr.response never call the page's JSON.parse; node's do.
const pristineParse = JSON.parse;
Response.prototype.json = async function () { return pristineParse(await this.text()); };
const realFetch = globalThis.fetch;
globalThis.fetch = async function (input) {
  const url = typeof input === 'string' ? input : input.url;
  return new Response(answers[url] ?? '{}', { status: 200, headers: { 'content-type': 'application/json' } });
};
class FakeXHR extends EventTarget {
  open(method, url) { this._url = url; this.readyState = 1; }
  send() { this.readyState = 4; this.status = 200; this._body = answers[this._url] ?? '{}'; }
  get response() { return this.responseType === 'json' ? pristineParse(this._body) : this._body; }
  get responseText() { return this._body; }
}
FakeXHR.prototype.responseType = '';
globalThis.XMLHttpRequest = FakeXHR;
            """.trimIndent()

        val CASES =
            """
const T = (id, extra = {}) => ({ entry_id: id, content: { __typename: 'TimelineTimelineItem', content: { __typename: 'TimelineTweet', tweet_results: { result: { rest_id: id } }, promoted_metadata: null, ...extra } } });
const O = (id, extra = {}) => ({ entryId: id, content: { itemContent: { tweet_results: { result: { rest_id: id } }, ...extra } } });
const answer = () => JSON.stringify({ data: { threaded_conversation_with_injections_v2: { instructions: [{ entries: [
  T('tweet-1'), T('promoted-tweet-9', { promoted_metadata: { impression_id: 'z' } }),
  { entry_id: 'rtb-image-ad-7', content: { __typename: 'TimelineTimelineItem', content: { __typename: 'RtbImageAd', promoted_metadata: { a: 1 } } } },
  { entry_id: 'conversationthread-5', content: { items: [
    { entry_id: 'c-1', item: { content: { __typename: 'TimelineTweet', promoted_metadata: null } } },
    { entry_id: 'c-2', item: { content: { __typename: 'TimelineTweet', promoted_metadata: { b: 1 } } } }] } },
  O('old-1'), O('promoted-tweet-old', { promotedMetadata: { c: 1 } }),
  { entryId: 'conversationthread-6', content: { items: [{ entryId: 'c-3', item: { itemContent: {} } }, { entryId: 'c-4', item: { __typename: 'TimelineTimelineItem', itemContent: { __typename: 'TimelineTweet', promotedMetadata: { adMetadataContainer: {}, promotion: {} } } } }] } },
  { entryId: 'conversationthread-7', content: { entryType: 'TimelineTimelineModule', items: [{ entryId: 'c-5', item: { itemContent: { __typename: 'TimelineTweet', promotedMetadata: { adMetadataContainer: {}, promotion: {} } } } }] } },
  { entry_id: 'conversationthread-8', content: { items: [{ entry_id: 'c-6', item: { content: { promoted_metadata: { e: 1 } } } }, { entry_id: 'c-7', item: { content: { promoted_metadata: null } } }] } },
  { entry_id: 'conversationthread-10', content: { items: [{ entry_id: 'c-8', item: { content: { __typename: 'TimelineTweet', promoted_metadata: { f: 1 } } } }] } },
  { entry_id: 'header-image-prompt-ad-ab', content: { __typename: 'TimelineTimelineItem', content: { __typename: 'TimelineMessagePrompt' } } },
  { entryId: 'header-image-prompt-ad-cd', content: { itemContent: { __typename: 'TimelineMessagePrompt' } } },
] }, { type: 'TimelineAddToModule', module_items: [
  { entry_id: 'm-1', item: { content: { __typename: 'TimelineTweet', promoted_metadata: null } } },
  { entry_id: 'm-2', item: { content: { __typename: 'TimelineTweet', promoted_metadata: { d: 1 } } } }] }] } } });
const threadMany = () => JSON.stringify({ data: { t: { instructions: [{ entries: [T('tweet-1'), { entry_id: 'conversationthread-9', content: { items: [
  { entry_id: 'r-0', item: { content: { promoted_metadata: null } } },
  ...Array.from({ length: 20 }, (_, i) => ({ entry_id: 'r-ad' + i, item: { content: { promoted_metadata: { i } } } }))] } }] }] } } });
const homeEmptyModule = () => JSON.stringify({ data: { home: { instructions: [{ entries: [O('tweet-1'), O('promoted-home', { promotedMetadata: { h: 1 } }), { entryId: 'who-to-follow-1', content: { items: [] } }, { entryId: 'cursor-bottom-1', content: { value: 'x' } }] }] } } });
const manyAds = () => JSON.stringify({ data: { a: { instructions: [{ entries: Array.from({ length: 20 }, (_, i) => T('t' + i, { promoted_metadata: { i } })) }] } } });
const ids = o => (JSON.stringify(o).match(/"(?:entry_id|entryId)":"[^"]+"/g) || []).map(s => s.split('":"')[1].slice(0, -1)).join(' ');
const G = 'https://api.x.com/graphql/abc/TweetDetail', OLDG = 'https://x.com/i/api/graphql/abc/TweetDetail', OTHER = 'https://x.com/other.json', MANY = 'https://api.x.com/graphql/m/HomeTimeline', THREAD = 'https://api.x.com/graphql/t/TweetDetail', HOME = 'https://api.x.com/graphql/h/HomeTimeline';
answers[G] = answer(); answers[OLDG] = answer(); answers[OTHER] = answer(); answers[MANY] = manyAds(); answers[THREAD] = threadMany(); answers[HOME] = homeEmptyModule();
const xhr = (url, type = '') => { const x = new XMLHttpRequest(); x.responseType = type; x.open('GET', url); x.send(); return type === 'json' ? x.response : pristineParse(x.responseText); };
(async () => {
  const out = {};
  out.fetchNew = ids(await (await fetch(G)).json());
  out.fetchOld = ids(await (await fetch(OLDG)).json());
  out.fetchText = ids(pristineParse(await (await fetch(G)).text()));
  out.fetchOther = ids(await (await fetch(OTHER)).json());
  out.fetchMany = ids(await (await fetch(MANY)).json()).split(' ').length;
  out.threadMany = ids(await (await fetch(THREAD)).json()).split(' ').length;
  out.homeEmptyModule = ids(await (await fetch(HOME)).json());
  out.homeEmptyModuleXhr = ids(xhr(HOME));
  out.homeEmptyModuleParse = ids(JSON.parse(homeEmptyModule()));
  out.xhrText = ids(xhr(G));
  out.xhrJson = ids(xhr(OLDG, 'json'));
  out.xhrOther = ids(xhr(OTHER));
  out.parsePage = ids(JSON.parse(answer()));
  out.parsePlain = JSON.stringify(JSON.parse('{"a":[1,2,{"promoted_metadata":null}]}'));
  out.parseNative = String(JSON.parse).includes('[native code]');
  console.log(JSON.stringify(out));
})().catch(e => { console.error(e); process.exit(1); });
            """.trimIndent()
    }
}
