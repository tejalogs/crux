package org.crux.data.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class CurrentEngineTest {
    private fun request(
        url: String,
        vararg kinds: RequestKind = arrayOf(RequestKind.Script),
    ) = PageRequest(url, "https://news.example/", kinds.toList())

    @Test
    fun `without an engine there is no answer`() {
        val engine = CurrentEngine(FakeEngineLibrary())
        assertFalse(engine.present)
        assertNull(engine.blocks(request("https://ads.example/a.js")))
        assertNull(engine.cosmetics("https://news.example/"))
        assertNull(engine.moreCss(listOf("a"), emptyList(), emptyList()))
        assertNull(engine.standIn(request("https://ads.example/a.js")))
    }

    @Test
    fun `a new engine takes over and the old one is let go`() {
        val library = FakeEngineLibrary()
        val engine = CurrentEngine(library)
        engine.replace(library.add(blocks = "one"))
        assertEquals(true, engine.blocks(request("https://one/")))
        engine.replace(library.add(blocks = "two"))
        assertEquals(false, engine.blocks(request("https://one/")))
        assertEquals(true, engine.blocks(request("https://two/")))
        assertEquals(1, library.living)
        engine.replace(EngineLibrary.NONE)
        assertEquals(0, library.living)
        assertNull(engine.blocks(request("https://two/")))
    }

    @Test
    fun `a question that comes a moment too late goes to the new engine`() {
        val library = FakeEngineLibrary()
        val engine = CurrentEngine(library)
        engine.replace(library.add(blocks = "old"))
        val next = library.add(blocks = "new")
        // The swap happens after this thread took the old number and before the library looks it up.
        library.beforeCheck = {
            library.beforeCheck = {}
            engine.replace(next)
        }
        assertEquals(true, engine.blocks(request("https://new/")))
    }

    @Test
    fun `a broken engine is let go once, and the request goes through`() {
        val library = FakeEngineLibrary()
        val told = AtomicInteger()
        val engine = CurrentEngine(library) { told.incrementAndGet() }
        engine.replace(library.add(blocks = "ads", broken = true))
        assertEquals(false, engine.blocks(request("https://ads/")))
        assertFalse(engine.present)
        assertNull(engine.blocks(request("https://ads/")))
        assertEquals(1, told.get())
        assertEquals(0, library.living)
    }

    @Test
    fun `many threads meeting one broken engine tell about it once`() {
        val library = FakeEngineLibrary()
        val told = AtomicInteger()
        val engine = CurrentEngine(library) { told.incrementAndGet() }
        engine.replace(library.add(blocks = "ads", broken = true))
        inParallel(8) { repeat(200) { engine.blocks(request("https://ads/")) } }
        assertEquals(1, told.get())
    }

    @Test
    fun `a long address is read to its end, an endless one only in part`() {
        val library = FakeEngineLibrary()
        val engine = CurrentEngine(library)
        engine.replace(library.add(blocks = "ads.example"))
        assertEquals(true, engine.blocks(request("https://ads.example/".padEnd(16_000, 'a'))))
        assertEquals(16_000, library.longestAddress)
        val endless = request("https://ads.example/".padEnd(1_000_000, 'a'))
        assertEquals(true, engine.blocks(endless))
        engine.standIn(endless)
        assertEquals(32_000, library.longestAddress)
    }

    @Test
    fun `two guesses go to the engine line by line, and a beacon is a POST even when nobody said so`() {
        assertEquals("script\nxmlhttprequest", request("u", RequestKind.Script, RequestKind.Fetch).engineKinds())
        assertEquals("other", PageRequest("u", "p", emptyList()).engineKinds())
        assertEquals("", request("u", RequestKind.Fetch).engineMethod())
        assertEquals("POST", request("u", RequestKind.Ping).engineMethod())
        assertEquals("GET", request("u", RequestKind.Fetch).copy(method = "GET").engineMethod())
        assertEquals("PUT", request("u", RequestKind.Fetch, RequestKind.Ping).copy(method = "PUT").engineMethod())
    }

    @Test
    fun `a rule for one method stops that method only`() {
        val engine = CurrentEngine(RealEngine.require())
        engine.replace(RealEngine.require().buildFrom("||stats.example^\$xhr,method=post" to false))
        val call = request("https://stats.example/count", RequestKind.Fetch)
        assertEquals(true, engine.blocks(call.copy(method = "POST")))
        assertEquals(false, engine.blocks(call.copy(method = "GET")))
        assertEquals("an unknown method fits no rule that names one", false, engine.blocks(call))
        engine.replace(EngineLibrary.NONE)
    }

    @Test
    fun `network threads get right answers while real engines are swapped under them`() {
        val library = RealEngine.require()
        val engine = CurrentEngine(library)

        // Both block ads.example; each has a rule of its own, so a mix-up would show.
        fun next(turn: Int) = library.buildFrom("||ads.example^\n||only-${turn % 2}.example^\nnews.example##.sponsored" to false)
        engine.replace(next(0))
        val swapping = AtomicBoolean(true)
        val asked = AtomicInteger()
        val swapper =
            Thread {
                repeat(300) { engine.replace(next(it + 1)) }
                swapping.set(false)
            }
        swapper.start()
        inParallel(6) {
            while (swapping.get()) {
                assertEquals(true, engine.blocks(request("https://ads.example/${asked.incrementAndGet()}.js")))
                assertEquals(false, engine.blocks(request("https://fine.example/a.js")))
                val first = engine.blocks(request("https://only-0.example/a.js"))
                val second = engine.blocks(request("https://only-1.example/a.js"))
                assertTrue(first != null && second != null)
                assertTrue(".sponsored" in requireNotNull(engine.cosmetics("https://news.example/")).first())
            }
        }
        swapper.join()
        assertTrue("asked only ${asked.get()} times", asked.get() > 300)
        engine.replace(EngineLibrary.NONE)
    }

    private fun inParallel(
        threads: Int,
        work: () -> Unit,
    ) {
        val pool = Executors.newFixedThreadPool(threads)
        try {
            pool.invokeAll(List(threads) { Callable { work() } }).forEach { it.get(60, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
    }
}
