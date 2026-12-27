package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Runs X's and Instagram's ad filters under node as a page gets them, and reads what they tell the
 * app: one for every ad taken out, however the page reads the answer. A thread that was only left
 * empty, an answer left whole, and the lists Instagram's story and Reels switch drops say nothing.
 */
class XAdCountBehaviourTest {
    @Test
    fun everyAdTakenOutOfXsAnswersIsCountedOnce() {
        val told = run(LiveWebSite.X, setOf(SiteTweak.XFilterAdData), X_CASES)
        // Two ad rows, a reply ad beside a real reply, one alone in its thread (which goes too), a late one, a header ad.
        listOf("fetched", "asText", "xhr", "xhrJson", "inPage").forEach { assertEquals(it, "6", told.str(it)) }
        assertEquals("the page's own reading of a filtered answer adds nothing", "6", told.str("readAgain"))
        assertEquals("one message for ads that go together", "12", told.str("two"))
        assertEquals("nothing to tell", "", told.str("noAds"))
        assertEquals("an answer full of marks is left whole", "", told.str("tooMany"))
    }

    @Test
    fun instagramsFeedAdsAreCountedAndItsStoryListsAreNot() {
        val on = setOf(SiteTweak.InstagramStoryReelAdData, SiteTweak.InstagramFeedAdData)
        val told = run(LiveWebSite.Instagram, on, INSTAGRAM_CASES)
        assertEquals("2", told.str("feed"))
        assertEquals("1", told.str("inPage"))
        assertEquals("", told.str("stories"))
        assertEquals("", told.str("onlyAds"))
    }

    @Test
    fun aPageThatBreaksItsConsoleOrClockNoticesNothing() {
        val told = run(LiveWebSite.X, setOf(SiteTweak.XFilterAdData), BROKEN_CASES)
        assertEquals("t-1", told.str("ids"))
        assertEquals("the browser's own console from before the page's code is used", "1", told.str("told"))
        assertEquals("nothing with a name of ours is left on the page", "", told.str("names"))
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.content ?: "null"

    private fun run(
        site: LiveWebSite,
        tweaks: Set<SiteTweak>,
        cases: String,
    ): JsonObject {
        val node = NodeHarness.require()
        val built = requireNotNull(scriptletScript(site, tweaks, SiteRulesOverlay.Empty, CommunityRules.Empty, ListScriptletsTest.shippedCatalog()))
        val script = withAdsRemovedBridge(built, TOKEN)
        val dir = kotlin.io.path.createTempDirectory("adcount").toFile()
        try {
            val prefix = "const PREFIX = ${JsonPrimitive(bridgeAdsRemovedPrefix(TOKEN) + ":")};\n"
            val file = File(dir, "harness.js").apply { writeText(prefix + HARNESS + "\n" + script + "\n" + cases) }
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
        const val TOKEN = "tok"

        val HARNESS =
            """
globalThis.self = globalThis;
globalThis.window = globalThis;
globalThis.document = { location: { hostname: 'x.com', href: 'https://x.com/' }, readyState: 'loading' };
// A browser's Response.json() and xhr.response never call the page's JSON.parse; node's do.
const ownParse = JSON.parse;
Response.prototype.json = async function () { return ownParse(await this.text()); };
const answers = {};
globalThis.fetch = async (input) => new Response(answers[typeof input === 'string' ? input : input.url] ?? '{}', { status: 200 });
class FakeXHR extends EventTarget {
  open(method, url) { this.at = url; this.readyState = 1; }
  send() { this.readyState = 4; this.status = 200; this.body = answers[this.at] ?? '{}'; }
  get response() { return this.responseType === 'json' ? ownParse(this.body) : this.body; }
  get responseText() { return this.body; }
}
FakeXHR.prototype.responseType = '';
globalThis.XMLHttpRequest = FakeXHR;
// What the app would hear: the timer runs when a case asks, so nothing waits.
const heard = [], timers = [], print = console.log;
console.debug = (line) => { heard.push(line); };
globalThis.setTimeout = (run) => { timers.push(run); return timers.length; };
const told = () => {
  timers.splice(0).forEach((run) => run());
  return heard.splice(0).map((line) => (line.startsWith(PREFIX) ? line.slice(PREFIX.length) : 'not ours: ' + line)).join(' ');
};
            """.trimIndent()

        val X_CASES =
            """
const post = (id, ad = null) => ({ entry_id: id, content: { __typename: 'TimelineTimelineItem', content: { __typename: 'TimelineTweet', promoted_metadata: ad } } });
const reply = (id, ad = null) => ({ entry_id: id, item: { content: { __typename: 'TimelineTweet', promoted_metadata: ad } } });
const answer = () => JSON.stringify({ data: { threaded_conversation_with_injections_v2: { instructions: [
  { entries: [
    post('t-1'), post('ad-1', { a: 1 }), { entryId: 'ad-2', content: { itemContent: { promotedMetadata: { b: 1 } } } },
    { entry_id: 'conversationthread-1', content: { items: [reply('r-1'), reply('ad-3', { c: 1 })] } },
    { entry_id: 'conversationthread-2', content: { items: [reply('ad-4', { d: 1 })] } },
    { entry_id: 'header-image-prompt-ad-ab', content: { content: { __typename: 'TimelineMessagePrompt' } } },
  ] },
  { type: 'TimelineAddToModule', module_items: [reply('r-2'), reply('ad-5', { e: 1 })] },
] } } });
const plain = () => JSON.stringify({ data: { home: { instructions: [{ entries: [post('t-1'), post('t-2')] }] } } });
const many = () => JSON.stringify({ data: { home: { instructions: [{ entries: Array.from({ length: 20 }, (_, i) => post('ad-' + i, { i })) }] } } });
const at = (name) => 'https://api.x.com/graphql/' + name + '/TweetDetail';
answers[at('a')] = answer(); answers[at('b')] = answer(); answers[at('plain')] = plain(); answers[at('many')] = many();
const xhr = (url, type = '') => { const x = new XMLHttpRequest(); x.responseType = type; x.open('GET', url); x.send(); return type === 'json' ? x.response : x.responseText; };
(async () => {
  const out = {};
  await (await fetch(at('a'))).json(); out.fetched = told();
  const text = await (await fetch(at('a'))).text(); out.asText = told();
  await (await fetch(at('a'))).json(); JSON.parse(text); out.readAgain = told();
  xhr(at('a')); out.xhr = told();
  xhr(at('a'), 'json'); out.xhrJson = told();
  JSON.parse(answer()); out.inPage = told();
  await (await fetch(at('a'))).json(); await (await fetch(at('b'))).json(); out.two = told();
  await (await fetch(at('plain'))).json(); out.noAds = told();
  await (await fetch(at('many'))).json(); out.tooMany = told();
  print(JSON.stringify(out));
})().catch((e) => { console.error(e); process.exit(1); });
            """.trimIndent()

        val INSTAGRAM_CASES =
            """
const E = (id, ad) => ({ node: { id, ad } });
const feed = (edges) => ({ data: { xdt_api__v1__feed__timeline__connection: { edges, page_info: { end_cursor: 'c' } } } });
const read = (o) => JSON.parse(JSON.stringify(o));
const out = {};
read(feed([E('p1', null), E('a1', { ad_id: 1 }), E('p2', null), E('a2', { ad_id: 2 })])); out.feed = told();
read({ require: [['ScheduledServerJS', 'handle', null, [{ __bbox: { require: [['RelayPrefetchedStreamCache', 'next', [],
  ['k', { __bbox: { result: feed([E('p1', null), E('a1', { ad_id: 1 })]) } }]]] } }]]] }); out.inPage = told();
read({ data: { reels: [{ id: 'r-1' }], xdt_injected_story_units: { ad_media_items: [{ id: 'a-1' }, { id: 'a-2' }] } } }); out.stories = told();
read(feed([E('a1', { ad_id: 1 }), E('a2', { ad_id: 2 })])); out.onlyAds = told();
print(JSON.stringify(out));
            """.trimIndent()

        // The page's own code runs after the filter: it swaps the console and the clock for ones that throw.
        val BROKEN_CASES =
            """
const before = heard.push.bind(heard);
console.debug = () => { throw new Error('page'); };
globalThis.setTimeout = () => { throw new Error('page'); };
const parsed = JSON.parse(JSON.stringify({ entries: [{ entry_id: 't-1', content: {} }, { entry_id: 'ad-1', content: { promoted_metadata: { a: 1 } } }] }));
const own = Object.getOwnPropertyNames(globalThis).filter((n) => /crux|adQuer|adRemov|countsAds/i.test(n));
print(JSON.stringify({ ids: parsed.entries.map((e) => e.entry_id).join(' '), told: told(), names: own.join(' ') }));
            """.trimIndent()
    }
}
