package org.crux.data.adblock

import kotlinx.coroutines.flow.MutableStateFlow
import org.crux.ui.screen.home.LiveWebSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdblockPageBlockerTest {
    private val page = "https://news.example/story"
    private var used = 0

    private fun blocker(
        engine: CurrentEngine,
        hostList: (String) -> Boolean = { it == "known.example" },
    ) = AdblockPageBlocker(engine, MutableStateFlow(BlockerStatus(BlockerKind.HostList)), hostList, { used++ })

    private fun request(
        url: String,
        vararg kinds: RequestKind = arrayOf(RequestKind.Script),
        from: String = page,
    ) = PageRequest(url, from, kinds.toList())

    /** The real engine with [list]. */
    private fun engineOf(
        list: String,
        trusted: Boolean = false,
    ): CurrentEngine {
        val library = RealEngine.require()
        return CurrentEngine(library).also { it.replace(library.buildFrom(list to trusted, scriptlets = shippedScriptlets)) }
    }

    @Test
    fun `without an engine the built-in host list decides`() {
        val blocker = blocker(CurrentEngine(FakeEngineLibrary()))
        assertTrue(blocker.blocks(request("https://known.example/a.js")))
        assertFalse(blocker.blocks(request("https://news.example/a.js")))
        val cosmetics = blocker.cosmetics(page)
        assertTrue("ins.adsbygoogle" in cosmetics.css && cosmetics.css.endsWith("{display:none!important}"))
        assertEquals("", cosmetics.script)
        assertTrue(cosmetics.skipGeneral)
        assertEquals("", blocker.moreCss(listOf("ad"), listOf("ad"), emptySet()))
    }

    @Test
    fun `with an engine the lists decide and the host list is not asked`() {
        val blocker = blocker(engineOf("||ads.example^${'$'}script"), hostList = { error("not needed") })
        assertTrue(blocker.blocks(request("https://ads.example/a.js")))
        assertFalse(blocker.blocks(request("https://ads.example/a.png", RequestKind.Image)))
        assertFalse(blocker.blocks(request("https://known.example/a.js")))
        assertTrue("either guess", blocker.blocks(request("https://ads.example/a", RequestKind.Fetch, RequestKind.Script)))
        assertTrue(used > 0)
    }

    @Test
    fun `the page itself always loads`() {
        val blocker = blocker(engineOf("||ads.example^\n||ads.example^${'$'}document"), hostList = { true })
        assertFalse(blocker.blocks(request("https://ads.example/", RequestKind.Document, from = "https://ads.example/")))
        assertFalse(blocker.blocks(request("https://ads.example/", RequestKind.Document, RequestKind.Frame, from = "")))
        assertTrue(blocker.blocks(request("https://ads.example/", RequestKind.Frame)))
    }

    @Test
    fun `the five signed-in sites are left alone whatever the lists say`() {
        val blocker = blocker(engineOf("*${'$'}script\n##.post\nx.com##.post\ninstagram.com##+js(set, a, 1)"), hostList = { true })
        LiveWebSite.entries.forEach { site ->
            assertFalse(site.name, blocker.blocks(request("https://ads.example/a.js", from = site.homeUrl)))
            assertEquals(site.name, PageCosmetics.None, blocker.cosmetics(site.homeUrl))
        }
        listOf(
            "https://mobile.twitter.com/a/status/1",
            "https://old.reddit.com/r/a/",
            "https://X.COM/",
            "https://www.instagram.com:443/p/1",
        ).forEach {
            assertTrue(it, isLeftAlone(it))
        }
        listOf("https://notx.com/", "https://x.com.evil.example/", "https://news.example/?from=x.com", "").forEach {
            assertFalse(it, isLeftAlone(it))
        }
        // Elsewhere what a page takes from those sites is judged like anything else.
        assertTrue(blocker.blocks(request("https://platform.twitter.com/widgets.js")))
    }

    @Test
    fun `hiding rules reach the page and exceptions travel along`() {
        val blocker = blocker(engineOf("news.example##.sponsored\n##.ad-slot\n##.house-ad\nnews.example#@#.house-ad"))
        val cosmetics = blocker.cosmetics(page)
        assertTrue(".sponsored" in cosmetics.css)
        assertEquals(setOf(".house-ad"), cosmetics.exceptions)
        assertFalse(cosmetics.skipGeneral)
        val more = blocker.moreCss(listOf("ad-slot", "house-ad", "story"), emptyList(), cosmetics.exceptions)
        assertTrue(more, ".ad-slot" in more && ".house-ad" !in more && ".story" !in more)
        assertEquals("", blocker.moreCss(emptyList(), emptyList(), emptySet()))
    }

    @Test
    fun `a page that makes up names without end is cut short`() {
        val blocker = blocker(engineOf("##.ad-slot"))
        val endless = generateSequence(0) { it + 1 }.map { "made-up-$it" }.take(200_000).toList()
        assertTrue(".ad-slot" in blocker.moreCss(listOf("ad-slot") + endless, endless, emptySet()))
    }

    @Test
    fun `nothing that goes wrong inside reaches the page`() {
        val said = mutableListOf<String>()
        val library = FakeEngineLibrary().apply { beforeCheck = { error("fell over") } }
        val engine = CurrentEngine(library).also { it.replace(library.add("ads")) }
        val blocker = AdblockPageBlocker(engine, MutableStateFlow(BlockerStatus(BlockerKind.Brave)), { false }, {}, { said += it })
        assertFalse(blocker.blocks(request("https://ads/")))
        assertTrue(said.single().contains("fell over"))

        val none = AdblockPageBlocker(CurrentEngine(FakeEngineLibrary()), blocker.status, { error("no host list") }, {})
        assertFalse(none.blocks(request("https://known.example/a.js")))
        val badUse = AdblockPageBlocker(engine, blocker.status, { true }, { error("no thread left") })
        assertEquals(PageCosmetics.None, badUse.cosmetics(page))
    }

    @Test
    fun `the host is found in addresses java itself refuses`() {
        assertEquals("ads.example", hostIn("https://ads.example/x?a={b}|c d"))
        assertEquals("ads.example", hostIn("HTTPS://user:pass@ADS.example.:8443?x=http://other.example/"))
        assertEquals("ads.example", hostIn("https://ads.example#a@b"))
        assertEquals("", hostIn("about:blank"))
        assertEquals("", hostIn(""))
    }

    @Test
    fun `a stopped request is answered by the stand-in its rule names`() {
        val standIns =
            RequestStandIns(
                engineOf(
                    "||ads.example/a.js${'$'}script,redirect=noopjs\n||ads.example/b.gif${'$'}image,redirect=1x1.gif\n" +
                        "||ads.example/c.txt${'$'}xhr,redirect=nooptext\n||ads.example/d.js",
                ),
            )
        val script = requireNotNull(standIns.answerFor(request("https://ads.example/a.js")))
        assertEquals("application/javascript", script.mimeType)
        assertEquals("(function(){})();", script.body.decodeToString())
        val picture = requireNotNull(standIns.answerFor(request("https://ads.example/b.gif", RequestKind.Image)))
        assertEquals("image/gif", picture.mimeType)
        assertEquals("GIF89a", picture.body.decodeToString(endIndex = 6))
        assertEquals(0, standIns.answerFor(request("https://ads.example/c.txt", RequestKind.Fetch))?.body?.size)
        assertNull(standIns.answerFor(request("https://ads.example/d.js")))
        assertNull(RequestStandIns(CurrentEngine(FakeEngineLibrary())).answerFor(request("https://ads.example/a.js")))
    }
}
