package org.crux.data.adblock

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.crux.ui.screen.home.NodeHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64
import java.util.concurrent.TimeUnit

class EngineScriptletsTest {
    private val resources: List<JsonObject> = Json.parseToJsonElement(shippedScriptlets.decodeToString()).jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun JsonObject.texts(key: String) = this[key]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }

    private fun JsonObject.source() = Base64.getDecoder().decode(text("content")).decodeToString()

    private val JsonObject.isScriptlet get() = getValue("kind").jsonObject.text("mime") == "application/javascript"

    @Test
    fun `every scriptlet has what it needs, under names the engine accepts`() {
        val names = resources.flatMap { listOf(it.text("name")) + it.texts("aliases") }
        assertEquals("the engine drops a name it has already", names.size, names.toSet().size)
        val scriptlets = resources.filter { it.isScriptlet }
        assertTrue("${scriptlets.size}", scriptlets.size > 75)
        scriptlets.forEach { scriptlet ->
            val name = scriptlet.text("name")
            assertTrue(name, (scriptlet.texts("aliases") + name).all { it.endsWith(".js") })
            assertTrue("$name is called by its function's name", Regex("^function\\s+\\w+\\s*\\(").containsMatchIn(scriptlet.source()))
            assertEquals("$name lacks a helper", emptyList<String>(), scriptlet.texts("dependencies") - names.toSet())
        }
    }

    @Test
    fun `the ones that click, navigate or write cookies and storage are not there`() {
        val names = resources.filter { it.isScriptlet }.flatMap { listOf(it.text("name")) + it.texts("aliases") }
        listOf("click", "cookie", "storage-item", "close-window", "prevent-navigation", "webrtc", "create-html").forEach { part ->
            assertEquals(part, emptyList<String>(), names.filter { part in it })
        }
        listOf("set-constant.js", "set.js", "abort-on-property-read.js", "aopr.js", "json-prune.js", "prevent-fetch.js").forEach {
            assertTrue(it, it in names)
        }
    }

    @Test
    fun `those kept for trusted sources carry the permission, no other does`() {
        resources.forEach { resource ->
            val trusted = resource.text("name").startsWith("trusted-")
            if (trusted) assertEquals(resource.text("name"), 1, resource["permission"]?.jsonPrimitive?.int)
        }
        val open = resources.filter { it.isScriptlet && "permission" !in it }.map { it.text("name") }
        assertTrue("set-constant.js" in open && "prevent-fetch.js" in open)
        assertFalse(open.any { it.startsWith("trusted-") })
    }

    /** Lines as they stand in uBlock Origin's own lists today, on made-up sites. */
    @Test
    fun `a rule from a list runs in the page and does its job`() {
        val script =
            scriptFor(
                """
                news.example##+js(set, adsAreBlocked, false)
                news.example##+js(set-constant.js, player.config.ads, undefined)
                news.example##+js(aopr, popUnder)
                news.example##+js(json-prune, adSlots playerAds)
                news.example##+js(no-fetch-if, ads.example)
                news.example##+js(nostif, detect, 500)
                """.trimIndent(),
            )
        val said =
            runInPage(
                script,
                """
                const out = {};
                out.constant = window.adsAreBlocked;
                window.adsAreBlocked = true;
                out.stays = window.adsAreBlocked;
                window.player = { config: { ads: ['one'], volume: 5 } };
                out.deep = window.player.config.ads === undefined && window.player.config.volume === 5;
                try { window.popUnder; out.stopped = false; } catch (e) { out.stopped = e instanceof ReferenceError; }
                out.pruned = Object.keys(JSON.parse('{"adSlots":[1],"playerAds":2,"title":"x"}'));
                setTimeout(function detect() { out.detector = true; }, 500);
                setTimeout(function fine() { out.timer = true; }, 500);
                out.names = Object.getOwnPropertyNames(window).filter(n => !before.has(n));
                Promise.all([
                    fetch('https://ads.example/a.json').then(r => r.text()).then(t => { out.ad = t; }),
                    fetch('https://news.example/b.json').then(r => r.text()).then(t => { out.story = t; }),
                    new Promise(done => realSetTimeout(done, 600)),
                ]).then(() => console.log(JSON.stringify(out)));
                """.trimIndent(),
            )
        val out = Json.parseToJsonElement(said).jsonObject
        assertEquals("false", out.text("constant"))
        assertEquals("the page cannot turn it back", "false", out.text("stays"))
        assertEquals("true", out.text("deep"))
        assertEquals("true", out.text("stopped"))
        assertEquals(listOf("title"), out.texts("pruned"))
        assertEquals("the advert's answer is empty", "", out.text("ad"))
        assertEquals("from the network: https://news.example/b.json", out.text("story"))
        assertEquals("true", out.text("timer"))
        assertFalse("detector" in out)
        // Beside the page's own names there is only the error handler uBlock Origin's aopr sets, too.
        assertEquals(setOf("adsAreBlocked", "player", "popUnder", "onerror"), out.texts("names").toSet())
    }

    @Test
    fun `a trusted scriptlet runs for uBlock Origin's lists only`() {
        val rule = "news.example##+js(trusted-set-constant, secret, {\"value\": 7})"
        assertEquals("", scriptFor(rule, trusted = false))
        assertTrue("secret" in scriptFor(rule, trusted = true))
    }

    @Test
    fun `rules that would act for the person give no script`() {
        val rules =
            """
            news.example##+js(set-cookie, consent, true)
            news.example##+js(trusted-click-element, button.accept-all)
            news.example##+js(set-local-storage-item, consent, true)
            news.example##+js(trusted-set-cookie, consent, all)
            news.example##+js(remove-cookie, consent)
            news.example##+js(close-window)
            news.example##+js(no-such-scriptlet, a)
            """.trimIndent()
        assertEquals("", scriptFor(rules, trusted = true))
    }

    private fun scriptFor(
        rules: String,
        trusted: Boolean = true,
    ): String {
        val library = RealEngine.require()
        val engine = library.buildFrom(rules to trusted, scriptlets = shippedScriptlets)
        return requireNotNull(library.cosmetics(engine, "https://news.example/story"))[1].also { library.drop(engine) }
    }

    /** Runs [script] and then the page's own [code] in a made-up page in node, and gives what it printed. */
    private fun runInPage(
        script: String,
        code: String,
    ): String {
        val node = NodeHarness.require()
        val file = File.createTempFile("scriptlets", ".js").apply { deleteOnExit() }
        file.writeText(
            """
            const vm = require('vm');
            const realFetch = async (what) => new Response('from the network: ' + (what.url || what));
            const window = vm.createContext({
                console, URL, Response, Request, Headers, TextEncoder, TextDecoder, setTimeout, clearTimeout,
                setInterval, clearInterval, queueMicrotask, performance, Event, EventTarget, structuredClone,
                BroadcastChannel, XMLHttpRequest: class { open() {} send() {} }, fetch: realFetch,
                realSetTimeout: setTimeout,
                location: new URL('https://news.example/story'),
                navigator: { userAgent: 'Mozilla/5.0 (Linux; Android 15) Chrome/140 Mobile' },
                document: { readyState: 'loading', addEventListener() {}, removeEventListener() {}, currentScript: null,
                    documentElement: null, querySelectorAll: () => [], location: { hostname: 'news.example' } },
                addEventListener() {}, removeEventListener() {},
            });
            for (const name of ['window', 'self', 'top', 'parent']) window[name] = window;
            window.before = new Set();
            window.before = new Set(vm.runInContext('Object.getOwnPropertyNames(window)', window));
            vm.runInContext(${Json.encodeToString(script)}, window);
            vm.runInContext(${Json.encodeToString(code)}, window);
            """.trimIndent(),
        )
        val process = ProcessBuilder(node, file.path).redirectErrorStream(true).start()
        val said = process.inputStream.bufferedReader().readText()
        assertTrue("node did not finish: $said", process.waitFor(30, TimeUnit.SECONDS))
        assertEquals(said, 0, process.exitValue())
        return said.trim()
    }
}
