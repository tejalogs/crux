package org.crux.data.adblock

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class ListFetcherTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = ListServer()
    private lateinit var directory: File
    private lateinit var store: ListStore
    private var now = 1_000L

    private val list = BrowserList.UboQuickFixes
    private val text = madeUpList(list, "||ads.example^")

    @Before
    fun setUp() {
        directory = File(folder.root, "lists")
        store = ListStore(directory, RuntimeEnvironment.getApplication().getSharedPreferences("lists", 0))
    }

    @After
    fun tearDown() = server.close()

    private fun fetcher(allowed: (URL) -> Boolean = { true }) = ListFetcher(store, { now }, server::connect, allowed)

    private fun failure(allowed: (URL) -> Boolean = { true }): String =
        assertThrows(Exception::class.java) { fetcher(allowed).fetch(list) }.message.orEmpty()

    /** What the folder holds: a half-written file must never stay behind. */
    private fun files() = directory.list().orEmpty().toList()

    @Test
    fun `a new list is saved with its mark and time`() {
        server.answer = { Answer(200, text.toByteArray(), mapOf("ETag" to "\"v1\"")) }
        fetcher().fetch(list)
        assertEquals(text, store.file(list).readText())
        assertEquals("\"v1\"", store.etag(list))
        assertEquals(1_000L, store.confirmedAtMs(list))
        assertEquals(listOf("${list.id}.txt"), files())
    }

    @Test
    fun `an unchanged list is only confirmed`() {
        server.answer = { Answer(200, text.toByteArray(), mapOf("ETag" to "W/\"v1\"")) }
        fetcher().fetch(list)
        now = 2_000L
        server.answer = { Answer(if (it.headers["if-none-match"] == "W/\"v1\"") 304 else 500) }
        fetcher().fetch(list)
        assertEquals(text, store.file(list).readText())
        assertEquals(2_000L, store.confirmedAtMs(list))
    }

    @Test
    fun `the request says nothing about the phone or the person`() {
        server.answer = { Answer(200, text.toByteArray()) }
        fetcher().fetch(list)
        val headers = server.asked.single().headers
        assertEquals("Crux-Android-App", headers["user-agent"])
        assertEquals(setOf("user-agent", "host", "connection", "accept"), headers.keys)
        assertEquals("/uAssetsCDN/filters/quick-fixes.min.txt", server.asked.single().path)
    }

    @Test
    fun `anything that is not the list leaves the good copy alone`() {
        server.answer = { Answer(200, text.toByteArray(), mapOf("ETag" to "\"v1\"")) }
        fetcher().fetch(list)
        val page = "<!DOCTYPE html>\n" + "<p>not here</p>\n".repeat(500)
        val bad =
            mapOf(
                "an error page with code 200" to Answer(200, page.toByteArray(), mapOf("ETag" to "\"v2\"")),
                "a stub" to Answer(200, "! Title: short\n||a^\n".toByteArray()),
                "nothing" to Answer(200),
                "a broken connection" to Answer(200, text.toByteArray(), cutShort = true),
                "a redirect" to Answer(302, headers = mapOf("Location" to "https://elsewhere.example/list.txt")),
                "gone" to Answer(404),
                "a server fault" to Answer(503),
            )
        bad.forEach { (name, answer) ->
            server.answer = { answer }
            failure()
            assertEquals(name, text, store.file(list).readText())
            assertEquals(name, "\"v1\"", store.etag(list))
            assertEquals(name, listOf("${list.id}.txt"), files())
        }
    }

    @Test
    fun `a host that is not reached is told apart from one that answers badly`() {
        val nobody = ListFetcher(store, { now }, { nobodyThere() }) { true }
        assertThrows(HostUnreachable::class.java) { nobody.fetch(list) }
        val badly = listOf(Answer(404), Answer(200), Answer(200, text.toByteArray(), cutShort = true))
        badly.forEach { answer ->
            server.answer = { answer }
            val problem = assertThrows(Exception::class.java) { fetcher().fetch(list) }
            assertFalse("${answer.code}: $problem", problem is HostUnreachable)
        }
        assertEquals(emptyList<String>(), files())
    }

    @Test
    fun `a list without end is cut off`() {
        val line = "||ads-without-end.example^\n"
        server.answer = { Answer(200, ("! Title: large\n" + line.repeat(500_000)).toByteArray()) }
        assertEquals("List is too large", failure())
        assertFalse(store.has(list))
        assertEquals(emptyList<String>(), files())
    }

    @Test
    fun `without a saved text no mark is sent and an unasked for 304 is refused`() {
        server.answer = { Answer(200, text.toByteArray(), mapOf("ETag" to "\"v1\"")) }
        fetcher().fetch(list)
        store.file(list).delete()
        assertNull(store.etag(list))
        assertEquals(0L, store.confirmedAtMs(list))
        server.answer = { Answer(304) }
        failure()
        assertFalse("if-none-match" in server.asked.last().headers)
    }

    @Test
    fun `only the publishers' own encrypted addresses are read`() {
        BrowserList.entries.forEach { assertTrue(it.url, isListAddress(URL(it.url))) }
        listOf(
            "http://ublockorigin.github.io/uAssetsCDN/filters/filters.min.txt",
            "https://ublockorigin.github.io.evil.example/x",
            "https://evil.example/ublockorigin.github.io",
            "https://ublockorigin.github.io:8443/x",
            "https://ublockorigin.github.io@evil.example/x",
        ).forEach { assertFalse(it, isListAddress(URL(it))) }

        // The rule holds for the address asked and for the one that answered.
        assertEquals("Not a list's address", failure { false })
        assertTrue(server.asked.isEmpty())
        server.answer = { Answer(200, text.toByteArray()) }
        assertEquals("Answered by another address", failure(::isListAddress))
        assertFalse(store.has(list))
    }
}
