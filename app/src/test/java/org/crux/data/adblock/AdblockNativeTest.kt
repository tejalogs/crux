package org.crux.data.adblock

import org.crux.ui.screen.settings.BUNDLED_DATA_CREDITS
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The real library through JNI: every function, and what each does with things it cannot use. */
class AdblockNativeTest {
    private lateinit var library: EngineLibrary

    @Before
    fun load() {
        library = RealEngine.require()
    }

    private val page = "https://news.example/story"

    private fun check(
        number: Long,
        url: String,
        kinds: String = "script",
        method: String = "",
        from: String = page,
    ) = library.check(number, url, from, kinds, method)

    @Test
    fun `a rule blocks, an exception takes it back and important stands above it`() {
        val engine =
            library.buildFrom(
                """
                [Adblock Plus 2.0]
                ! Title: made up
                ||ads.example^
                @@||ads.example/player.js${'$'}script,domain=news.example
                ||tracker.example^${'$'}important
                @@||tracker.example^
                """.trimIndent() to false,
            )
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://ads.example/banner.js"))
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://cdn.ads.example/banner.js"))
        assertEquals(EngineLibrary.LET_THROUGH, check(engine, "https://ads.example/player.js"))
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://tracker.example/t.js"))
        assertEquals(EngineLibrary.LET_THROUGH, check(engine, "https://news.example/app.js"))
    }

    @Test
    fun `third party and the kind of request count`() {
        val engine =
            library.buildFrom(
                "||widget.example^${'$'}third-party\n||media.example^${'$'}image\n||api.example^${'$'}xmlhttprequest\n" +
                    "||stats.example^${'$'}xhr,method=post" to false,
            )
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://cdn.widget.example/w.js"))
        assertEquals(EngineLibrary.LET_THROUGH, check(engine, "https://cdn.widget.example/w.js", from = "https://www.widget.example/"))
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://media.example/p", "image"))
        assertEquals(EngineLibrary.LET_THROUGH, check(engine, "https://media.example/p", "script"))
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://api.example/x", "script\nxmlhttprequest"))
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://stats.example/x", "xmlhttprequest", "POST"))
        assertEquals(EngineLibrary.LET_THROUGH, check(engine, "https://stats.example/x", "xmlhttprequest", "GET"))
    }

    @Test
    fun `the page may be given as a bare origin`() {
        val engine = library.buildFrom("||ads.example^${'$'}domain=news.example\n||widget.example^${'$'}third-party" to false)
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://ads.example/a.js", from = "https://news.example"))
        assertEquals(EngineLibrary.LET_THROUGH, check(engine, "https://ads.example/a.js", from = "https://other.example:8443"))
        assertEquals(EngineLibrary.LET_THROUGH, check(engine, "https://widget.example/a.js", from = "https://widget.example"))
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://widget.example/a.js", from = "http://127.0.0.1"))
    }

    @Test
    fun `hiding rules, their exceptions and names seen later`() {
        val engine =
            library.buildFrom(
                """
                news.example##.sponsored
                news.example###promo
                ##.ad-slot
                ##.banner > .box
                ###side-ad
                news.example#@#.ad-slot
                @@||quiet.example^${'$'}generichide
                """.trimIndent() to false,
            )
        val (css, script, exceptions, skip) = requireNotNull(library.cosmetics(engine, page))
        assertTrue(css, ".sponsored" in css && "#promo" in css && "display:none!important" in css.replace(" ", ""))
        assertEquals("", script)
        assertEquals(".ad-slot", exceptions)
        assertEquals("", skip)
        assertFalse(".ad-slot" in requireNotNull(library.moreCss(engine, "ad-slot\nplain", "side-ad", exceptions)))
        assertTrue("#side-ad" in requireNotNull(library.moreCss(engine, "ad-slot\nplain", "side-ad", exceptions)))
        assertTrue(".ad-slot" in requireNotNull(library.moreCss(engine, "ad-slot", "", "")))
        assertEquals("", library.moreCss(engine, "plain", "", ""))
        assertEquals("1", requireNotNull(library.cosmetics(engine, "https://quiet.example/")).last())
    }

    @Test
    fun `a stand-in comes back with its type`() {
        val engine = library.buildFrom("||ads.example/a.js${'$'}script,redirect=noopjs\n||ads.example/b.js" to false)
        val address = library.standIn(engine, "https://ads.example/a.js", page, "script", "").orEmpty()
        assertTrue(address, address.startsWith("data:application/javascript;base64,"))
        assertNull(library.standIn(engine, "https://ads.example/b.js", page, "script", ""))
    }

    @Test
    fun `broken lines are left out and the rest of the list works`() {
        val engine =
            library.buildFrom(
                "||ads.example^\n||${'$'}${'$'}${'$'}\n##\n#@#\n/[/\n||x^${'$'}nonsense=1\n\u0000\u0001\n~~##:has(\n||more.example^\n" +
                    "<!DOCTYPE html><p>no list</p>" to false,
            )
        assertNotEquals(EngineLibrary.NONE, engine)
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://ads.example/a.js"))
        assertEquals(EngineLibrary.BLOCK, check(engine, "https://more.example/a.js"))
    }

    @Test
    fun `an engine is saved and read back`() {
        val folder = Files.createTempDirectory("engine").toFile().apply { deleteOnExit() }
        val file = File(folder, "engine-1.dat")
        val built = library.buildFrom("||ads.example^\nnews.example##.sponsored" to false)
        assertTrue(library.save(built, file.path))
        assertArrayEquals("nothing but the engine is left", arrayOf("engine-1.dat"), folder.list())
        library.drop(built)

        val read = library.load(file.path, ByteArray(0))
        assertNotEquals(EngineLibrary.NONE, read)
        assertEquals(EngineLibrary.BLOCK, check(read, "https://ads.example/a.js"))
        assertTrue(".sponsored" in requireNotNull(library.cosmetics(read, page)).first())
    }

    @Test
    fun `a damaged saved engine is refused with a reason`() {
        val file = File.createTempFile("engine", ".dat").apply { deleteOnExit() }
        val built = library.buildFrom("||ads.example^" to false)
        assertTrue(library.save(built, file.path))
        val whole = file.readBytes()
        val damaged =
            listOf(
                ByteArray(0),
                "not an engine".toByteArray(),
                whole.copyOf(whole.size / 2),
                whole.clone().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() },
            )
        damaged.forEach { bytes ->
            file.writeBytes(bytes)
            assertEquals(EngineLibrary.NONE, library.load(file.path, ByteArray(0)))
            assertTrue(library.lastError().orEmpty().isNotEmpty())
        }
        assertEquals(EngineLibrary.NONE, library.load("/nowhere/engine.dat", ByteArray(0)))
    }

    @Test
    fun `an engine that is gone says so and nothing falls over`() {
        val engine = library.buildFrom("||ads.example^" to false)
        library.drop(engine)
        library.drop(engine)
        library.drop(987_654)
        assertEquals(EngineLibrary.GONE, check(engine, "https://ads.example/a.js"))
        assertNull(library.cosmetics(engine, page))
        assertNull(library.moreCss(engine, "a", "b", ""))
        assertNull(library.standIn(engine, "https://ads.example/a.js", page, "script", ""))
        assertFalse(library.save(engine, "/nowhere/x"))
    }

    @Test
    fun `the licence page names the engine's version`() {
        val credit = BUNDLED_DATA_CREDITS.single { it.id == "native:adblock" }
        val version = library.version().orEmpty()
        assertTrue("$version, credited as ${credit.version}", version.startsWith(credit.version + "-"))
    }

    @Test
    fun `odd addresses and names are answered, not refused`() {
        val engine = library.buildFrom("||ads.example^\n##.ad-slot" to false)
        listOf(
            "",
            "about:blank",
            "data:text/html,x",
            "blob:https://news.example/1",
            "https://",
            "\u0000",
            "https://ads.example/\uD800",
        ).forEach {
            val answer = check(engine, it)
            assertTrue("$it: $answer", answer == EngineLibrary.LET_THROUGH || answer == EngineLibrary.BLOCK)
        }
        assertEquals(EngineLibrary.LET_THROUGH, check(engine, "https://ads.example/a.js", kinds = ""))
        assertEquals("", library.moreCss(engine, "\n\n\uD83D\uDE00\n\uD800", "\"}{*/", "\n"))
    }
}
