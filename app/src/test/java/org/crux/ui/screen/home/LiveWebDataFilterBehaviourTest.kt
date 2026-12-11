package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Runs the real [DATA_FILTER_JS] under node against a fake XMLHttpRequest and fetch, fed a sample
 * X timeline answer. Skipped when node is not installed.
 */
class LiveWebDataFilterBehaviourTest {
    @Test
    fun xhrTextDropsAdRowsAndAdAccountsButKeepsPostsAndCursors() {
        assertEquals("tweet-1,tweet-3,who-4,cursor-5|u1", results().str("xhrText"))
    }

    @Test
    fun xhrJsonAndFetchAreFilteredTheSameWay() {
        assertEquals("tweet-1,tweet-3,who-4,cursor-5|u1", results().str("xhrJson"))
        assertEquals("tweet-1,tweet-3,who-4,cursor-5|u1", results().str("fetchJson"))
        assertEquals("tweet-1,tweet-3,who-4,cursor-5|u1", results().str("fetchText"))
    }

    @Test
    fun otherAddressesPausedSwitchesAndBrokenDataPassThroughUntouched() {
        val r = results()
        assertEquals("same", r.str("otherUrl"))
        assertEquals("same", r.str("paused"))
        assertEquals("same", r.str("broken"))
    }

    @Test
    fun anArrayThatWouldLoseEveryItemIsKeptWhole() {
        assertEquals("3", results().str("allAds"))
        // Cursor rows are not posts: leaving only them would be an empty feed.
        assertEquals("5", results().str("allAdsWithCursors"))
    }

    @Test
    fun onlyValidConditionsAndAddressesReachThePage() {
        assertTrue(isValidDropCondition("entryId^=promoted-"))
        assertTrue(isValidDropCondition("content.itemContent.promotedMetadata"))
        assertFalse(isValidDropCondition("entryId^="))
        assertFalse(isValidDropCondition(""))
        assertFalse(isValidDropCondition("a..b"))
        assertFalse(isValidDropCondition("a b"))
        val json = dataFiltersJson(listOf(TweakRule(dataFilters = listOf(DataFilter("(", listOf("a")), DataFilter("x", listOf("a^="))))))
        assertEquals("[]", json)
        val script = requireNotNull(buildSiteScript(LiveWebSite.X, setOf(SiteTweak.XFilterAdData), bridgeToken = "t"))
        assertTrue(script.contains("promotedMetadata"))
        assertFalse(script.contains("__DATAFILTER"))
        val noAds = requireNotNull(buildSiteScript(LiveWebSite.X, setOf(SiteTweak.XPromoted), bridgeToken = "t"))
        assertFalse("filters ship only with the switch that owns them", noAds.contains("XMLHttpRequest"))
    }

    @Test
    fun noDefaultSetupWrapsAnyPagesNetworkFunctions() {
        assertFalse(SiteTweak.XFilterAdData.defaultOn)
        LiveWebSite.entries.forEach { site ->
            val js = buildSiteScript(site, SiteWebSettings.defaultsFor(site).tweaks).orEmpty()
            assertFalse("$site wraps the network by default", js.contains("XMLHttpRequest") || js.contains("window.fetch"))
        }
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.content ?: "null"

    private fun results(): JsonObject {
        val node = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node").firstOrNull { canRun(it) }
        assumeTrue("node is not installed", node != null)
        val filters = dataFiltersJson(listOf(TweakRule(dataFilters = listOf(X_PROMOTED_DATA_FILTER))))
        val dir = kotlin.io.path.createTempDirectory("datafilter").toFile()
        try {
            val body = HARNESS_HEAD + "\n" + DATA_FILTER_JS.replace("__DATAFILTERS__", filters) + "\n" + CASES
            val file = File(dir, "harness.js").apply { writeText(body) }
            val process = ProcessBuilder(node, file.path).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertTrue("harness did not finish", process.waitFor(30, TimeUnit.SECONDS))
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
        const val HARNESS_HEAD = """
var paused={};
var BODY=JSON.stringify({data:{home:{home_timeline_urt:{instructions:[{type:'TimelineAddEntries',entries:[
  {entryId:'tweet-1',content:{itemContent:{tweet_results:{}}}},
  {entryId:'promoted-tweet-2-abc',content:{itemContent:{promotedMetadata:{advertiser_results:{}}}}},
  {entryId:'tweet-3',content:{itemContent:{promotedMetadata:null}}},
  {entryId:'who-4',content:{items:[{entryId:'u1',item:{itemContent:{user_results:{}}}},{entryId:'u2',item:{itemContent:{promotedMetadata:{}}}}]}},
  {entryId:'cursor-5',content:{value:'c'}}
]}]}}}});
function FakeXHR(){this.readyState=4;this.responseType='';}
FakeXHR.prototype.open=function(m,u){this._u=u;};
Object.defineProperty(FakeXHR.prototype,'responseText',{configurable:true,get:function(){return this._t;}});
Object.defineProperty(FakeXHR.prototype,'response',{configurable:true,get:function(){return this.responseType==='json'?JSON.parse(this._t):this._t;}});
var window={XMLHttpRequest:FakeXHR,fetch:function(u){return Promise.resolve({url:u,text:function(){return Promise.resolve(BODY);}});}};
var location={href:'https://x.com/home'};
"""
        const val CASES = """
var G='https://x.com/i/api/graphql/abc/HomeTimeline?variables=1';
function ids(o){var e=o.data.home.home_timeline_urt.instructions[0].entries;var m=e.filter(function(x){return x.entryId==='who-4'})[0];
  return e.map(function(x){return x.entryId}).join(',')+'|'+(m?m.content.items.map(function(x){return x.entryId}).join(','):'');}
function xhr(url,type,body){var x=new FakeXHR();x.open('GET',url);x.responseType=type;x._t=body;return x;}
var out={};
out.xhrText=ids(JSON.parse(xhr(G,'',BODY).responseText));
out.xhrJson=ids(xhr(G,'json',BODY).response);
var other=xhr('https://x.com/i/api/1.1/other.json','',BODY);out.otherUrl=other.responseText===BODY?'same':'changed';
var bad='{"entryId":"promoted-1",';out.broken=xhr(G,'',bad).responseText===bad?'same':'changed';
var all=JSON.stringify({a:[{entryId:'promoted-1'},{entryId:'promoted-2'},{entryId:'promoted-3'}]});
out.allAds=String(JSON.parse(xhr(G,'',all).responseText).a.length);
var rows=JSON.stringify({a:[{entryId:'promoted-1'},{entryId:'promoted-2'},{entryId:'promoted-3'},{entryId:'cursor-top-1'},{entryId:'cursor-bottom-1'}]});
out.allAdsWithCursors=String(JSON.parse(xhr(G,'',rows).responseText).a.length);
paused[0]=true;out.paused=xhr(G,'',BODY).responseText===BODY?'same':'changed';paused[0]=false;
window.fetch(G).then(function(r){return r.json();}).then(function(j){out.fetchJson=ids(j);return window.fetch(G);})
  .then(function(r){return r.text();}).then(function(t){out.fetchText=ids(JSON.parse(t));console.log(JSON.stringify(out));})
  .catch(function(e){console.log('ERR '+e);process.exit(1);});
"""
    }
}
