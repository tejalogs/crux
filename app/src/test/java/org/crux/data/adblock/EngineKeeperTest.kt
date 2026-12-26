package org.crux.data.adblock

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class EngineKeeperTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = ListServer()
    private val library = FakeEngineLibrary()
    private val background = SupervisorJob()
    private val said = CopyOnWriteArrayList<String>()

    private var now = 1_000_000_000_000L
    private var network = NetworkCost.Free
    private var mayFetch = true
    private var regions = emptySet<String>()
    private var appVersion = 59
    private var connect: (String) -> HttpURLConnection = server::connect

    private val notes: SharedPreferences get() = RuntimeEnvironment.getApplication().getSharedPreferences("lists", 0)

    /** What each publisher has; a list missing here answers 404. */
    private val published = ConcurrentHashMap<BrowserList, String>()

    init {
        BrowserList.entries.forEach { publish(it, "ads-of-${it.id}") }
        server.answer = { asked ->
            val list = BrowserList.entries.single { URL(it.url).path == asked.path }
            val text = published[list]
            val tag = "\"${text.hashCode()}\""
            when {
                text == null -> Answer(404)
                asked.headers["if-none-match"] == tag -> Answer(304)
                else -> Answer(200, text.toByteArray(), mapOf("ETag" to tag))
            }
        }
    }

    @After
    fun tearDown() {
        background.cancel()
        server.close()
    }

    private fun publish(
        list: BrowserList,
        vararg rules: String,
    ) {
        published[list] = madeUpList(list, *rules)
    }

    /** A keeper as after a start of the app: same files, nothing remembered. */
    private fun start(): EngineKeeper {
        val store = ListStore(File(folder.root, "lists"), notes)
        return EngineKeeper(
            library = library,
            store = store,
            fetcher = ListFetcher(store, { now }, { connect(it) }) { true },
            scope = CoroutineScope(background + Dispatchers.Default),
            around =
                Surroundings(
                    appVersion = appVersion,
                    regions = { regions },
                    network = { network },
                    mayFetch = { mayFetch },
                    scriptlets = { ByteArray(0) },
                    titleOf = { it.id },
                    log = { said += it },
                    now = { now },
                ),
        )
    }

    private fun EngineKeeper.blocks(word: String) =
        engine.blocks(PageRequest("https://$word/", "https://news.example/", listOf(RequestKind.Script)))

    private fun waitForBackground() = runBlocking { background.children.toList().forEach { job: Job -> job.join() } }

    private fun files() = File(folder.root, "lists").list().orEmpty().toSet()

    private val common = BrowserList.forRegions(emptySet())

    @Test
    fun `the first time nothing is there and nothing is fetched until the browser is used`() {
        val keeper = start()
        runBlocking { keeper.prepare() }
        assertEquals(BlockerStatus(BlockerKind.HostList), keeper.status.value)
        assertTrue(server.asked.isEmpty())

        keeper.used()
        waitForBackground()
        assertEquals(common.size, server.asked.size)
        assertEquals(BlockerStatus(BlockerKind.Brave, now, common.map { it.id }), keeper.status.value)
        assertEquals(true, keeper.blocks("ads-of-easylist"))
        assertEquals(false, keeper.blocks("news"))
    }

    @Test
    fun `the next start reads the saved engine and asks nobody`() {
        runBlocking { start().refresh(byHand = false) }
        server.asked.clear()
        library.built.clear()

        val keeper = start()
        runBlocking { keeper.prepare() }
        assertEquals(true, keeper.blocks("ads-of-ubo-filters"))
        assertEquals(1, library.loaded.size)
        assertTrue(library.built.isEmpty() && server.asked.isEmpty())
        assertEquals(now, keeper.status.value.listsUpdatedAtMs)
    }

    @Test
    fun `only uBlock Origin's own lists are built as trusted`() {
        runBlocking { start().refresh(byHand = false) }
        val built = library.built.single()
        assertEquals(common.map { "${it.id}.txt" to it.trusted }, built)
    }

    @Test
    fun `Data Saver and the person's switch hold back what Crux does by itself, not what they ask for`() {
        val keeper = start()
        network = NetworkCost.Saving
        runBlocking { assertFalse(keeper.refresh(byHand = false)) }
        network = NetworkCost.Free
        mayFetch = false
        runBlocking { assertFalse(keeper.refresh(byHand = false)) }
        assertTrue(server.asked.isEmpty())

        network = NetworkCost.Saving
        runBlocking { assertTrue(keeper.refresh(byHand = true)) }
        assertEquals(common.size, server.asked.size)
        assertEquals(BlockerKind.Brave, keeper.status.value.kind)
    }

    @Test
    fun `a phone that only has mobile data gets the lists too, but renews them every two weeks`() {
        val keeper = start()
        network = NetworkCost.Metered
        runBlocking { assertTrue(keeper.refresh(byHand = false)) }
        assertEquals("the first time there is no engine without them", common.size, server.asked.size)
        assertEquals(BlockerKind.Brave, keeper.status.value.kind)

        now += 13 * DAY
        runBlocking { keeper.refresh(byHand = false) }
        assertEquals(common.size, server.asked.size)
        now += DAY
        runBlocking { keeper.refresh(byHand = false) }
        assertEquals(2 * common.size, server.asked.size)
    }

    @Test
    fun `lists are asked for again after three days and only a changed one means building`() {
        val keeper = start()
        runBlocking { keeper.refresh(byHand = false) }
        now += 2 * DAY
        runBlocking { keeper.refresh(byHand = false) }
        assertEquals(common.size, server.asked.size)

        now += DAY
        runBlocking { keeper.refresh(byHand = false) }
        assertEquals(2 * common.size, server.asked.size)
        assertEquals("nothing changed, nothing built", 1, library.built.size)
        assertEquals(now, keeper.status.value.listsUpdatedAtMs)

        publish(BrowserList.UboQuickFixes, "a-fresh-fix")
        now += 3 * DAY
        runBlocking { keeper.refresh(byHand = false) }
        assertEquals(2, library.built.size)
        assertEquals(true, keeper.blocks("a-fresh-fix"))
        assertEquals("the engine before is let go", 1, library.living)
        assertEquals("and its file is gone", 1, files().count { it.startsWith("engine-") })
    }

    @Test
    fun `using the browser looks now and then, not on every request`() {
        val keeper = start()
        repeat(1_000) { keeper.used() }
        waitForBackground()
        assertEquals(common.size, server.asked.size)
        now += 4 * DAY
        keeper.used()
        waitForBackground()
        assertEquals(2 * common.size, server.asked.size)
    }

    @Test
    fun `a list that cannot be fetched is done without and tried alone an hour later`() {
        published.remove(BrowserList.BraveUnbreak)
        val keeper = start()
        runBlocking { assertTrue(keeper.refresh(byHand = false)) }
        assertEquals(common.map { it.id } - "brave-unbreak", keeper.status.value.lists)

        publish(BrowserList.BraveUnbreak, "ads-of-brave")
        server.asked.clear()
        runBlocking { keeper.refresh(byHand = false) }
        assertTrue(server.asked.isEmpty())
        now += HOUR
        runBlocking { keeper.refresh(byHand = false) }
        assertEquals(1, server.asked.size)
        assertEquals(common.map { it.id }, keeper.status.value.lists)
    }

    @Test
    fun `without a list it needs there is no engine, and the person is told`() {
        published.remove(BrowserList.UboUnbreak)
        val keeper = start()
        runBlocking { assertFalse(keeper.refresh(byHand = true)) }
        assertEquals(BlockerStatus(BlockerKind.HostList), keeper.status.value)
        assertNull(keeper.blocks("ads-of-easylist"))
    }

    @Test
    fun `a failed refresh keeps the engine and the last good lists`() {
        val keeper = start()
        runBlocking { keeper.refresh(byHand = false) }
        val fetchedAt = now
        published.clear()
        now += 5 * DAY
        runBlocking { assertFalse(keeper.refresh(byHand = true)) }
        assertEquals(true, keeper.blocks("ads-of-easylist"))
        assertEquals(BlockerKind.Brave, keeper.status.value.kind)
        assertEquals("the date stays the honest one", fetchedAt, keeper.status.value.listsUpdatedAtMs)
        assertFalse(keeper.status.value.updating)
    }

    @Test
    fun `a host that cannot be reached is called once, and the other hosts all the same`() {
        val called = CopyOnWriteArrayList<String>()
        connect = { url ->
            called += URL(url).host
            if ("ublockorigin" in url) nobodyThere() else server.connect(url)
        }
        val keeper = start()
        runBlocking { assertFalse(keeper.refresh(byHand = true)) }
        assertEquals(common.map { URL(it.url).host }.distinct(), called)
        assertFalse(keeper.status.value.updating)

        // Each of them counts as failed, so an hour later all are tried and no sooner.
        connect = server::connect
        server.asked.clear()
        runBlocking { assertFalse(keeper.refresh(byHand = false)) }
        assertTrue(server.asked.isEmpty())
        now += HOUR
        runBlocking { assertTrue(keeper.refresh(byHand = false)) }
        assertEquals(common.map { it.id }, keeper.status.value.lists)
    }

    @Test
    fun `a list that failed on Wi-Fi waits for its two weeks on mobile data`() {
        val keeper = start()
        runBlocking { keeper.refresh(byHand = false) }
        val answer = server.answer
        server.answer = { Answer(500) }
        now += 3 * DAY
        runBlocking { keeper.refresh(byHand = false) }
        server.answer = answer
        server.asked.clear()

        now += 2 * HOUR
        network = NetworkCost.Metered
        runBlocking { keeper.refresh(byHand = false) }
        assertTrue("three days old is not two weeks old", server.asked.isEmpty())
        network = NetworkCost.Free
        runBlocking { assertTrue(keeper.refresh(byHand = false)) }
        assertEquals("on Wi-Fi it is tried again", common.size, server.asked.size)
    }

    @Test
    fun `when a list is due`() {
        fun due(confirmedAgo: Long?, failedAgo: Long?, after: Long) =
            isListDue(confirmedAgo?.let { now - it } ?: 0L, failedAgo?.let { now - it } ?: 0L, now, after)
        assertFalse(due(3 * DAY, 2 * HOUR, 14 * DAY))
        assertTrue(due(3 * DAY, 2 * HOUR, 3 * DAY))
        assertFalse("not before an hour has passed", due(3 * DAY, HOUR / 2, 3 * DAY))
        assertTrue("without it there is no engine", due(null, 2 * HOUR, 14 * DAY))
        assertTrue(due(null, null, 14 * DAY))
    }

    @Test
    fun `an app update builds again from the saved lists without the network`() {
        runBlocking { start().refresh(byHand = false) }
        server.asked.clear()
        appVersion = 60
        val keeper = start()
        runBlocking { keeper.prepare() }
        assertEquals(2, library.built.size)
        assertTrue(server.asked.isEmpty())
        assertEquals(true, keeper.blocks("ads-of-easylist"))
    }

    @Test
    fun `a damaged saved engine is built anew`() {
        runBlocking { start().refresh(byHand = false) }
        val saved = File(folder.root, "lists").listFiles().orEmpty().single { it.name.startsWith("engine-") }
        saved.writeText("rubbish")
        val keeper = start()
        runBlocking { keeper.prepare() }
        assertEquals(2, library.built.size)
        assertEquals(true, keeper.blocks("ads-of-easylist"))
        assertTrue(said.single().contains("a made-up reason"))
        runBlocking { start().prepare() }
        assertEquals("and saved again", 2, library.built.size)
    }

    @Test
    fun `an engine that cannot be saved still works`() {
        library.refuseToSave = true
        val keeper = start()
        runBlocking { assertTrue(keeper.refresh(byHand = false)) }
        assertEquals(true, keeper.blocks("ads-of-easylist"))
        assertFalse(files().any { it.startsWith("engine-") })
    }

    @Test
    fun `a build that fails leaves the engine before in place`() {
        val keeper = start()
        runBlocking { keeper.refresh(byHand = false) }
        library.refuseToBuild = true
        publish(BrowserList.EasyList, "something-new")
        now += 3 * DAY
        runBlocking { keeper.refresh(byHand = false) }
        assertEquals(true, keeper.blocks("ads-of-easylist"))
        library.refuseToBuild = false
        runBlocking { keeper.refresh(byHand = false) }
        assertEquals("tried again at the next look", true, keeper.blocks("something-new"))
    }

    @Test
    fun `an engine that fails inside is replaced by a fresh one, a few times`() {
        runBlocking { start().refresh(byHand = false) }
        val ofThatStart = library.living
        val keeper = start()
        library.brokenFromNowOn = true
        runBlocking { keeper.prepare() }
        assertEquals("the request goes through", false, keeper.blocks("ads-of-easylist"))
        waitForBackground()
        assertEquals("a fresh one is there", 2, library.loaded.size)

        repeat(10) {
            keeper.blocks("ads-of-easylist")
            waitForBackground()
        }
        assertEquals("it does not go on for ever", 4, library.loaded.size)
        now += HOUR
        keeper.used()
        waitForBackground()
        assertEquals("nor begin again later", 4, library.loaded.size)

        assertEquals(BlockerStatus(BlockerKind.HostList), keeper.status.value)
        assertEquals("no broken one is kept", ofThatStart, library.living)

        library.brokenFromNowOn = false
        runBlocking { assertTrue("but it does when the person asks", keeper.refresh(byHand = true)) }
        assertEquals(BlockerKind.Brave, keeper.status.value.kind)
    }

    @Test
    fun `an engine that takes the app down is built anew once and then left alone`() {
        runBlocking { start().refresh(byHand = false) }
        library.built.clear()

        // A crash in native code ends the app at once: nothing written after it reaches the disk.
        class AppIsGone : Error()

        fun startThatEndsTheApp() {
            val onDisk = mutableMapOf<String, Any?>()
            library.beforeWork = {
                onDisk += notes.all
                throw AppIsGone()
            }
            val ended = runCatching { runBlocking { start().prepare() } }.exceptionOrNull()
            assertTrue("$ended", ended is AppIsGone)
            val began = onDisk.filterKeys { it.startsWith("began_") }
            assertEquals(setOf("began_key", "began_count"), began.keys)
            notes
                .edit()
                .putString("began_key", began["began_key"] as String)
                .putInt("began_count", began["began_count"] as Int)
                .commit()
        }
        startThatEndsTheApp()
        assertEquals("the saved engine was read", 1, library.loaded.size)
        startThatEndsTheApp()
        assertEquals("not read a second time", 1, library.loaded.size)
        startThatEndsTheApp()

        library.beforeWork = { throw AppIsGone() }
        val keeper = start()
        runBlocking { keeper.prepare() }
        assertEquals("left alone, so the app starts", BlockerKind.HostList, keeper.status.value.kind)

        // New lists, or the person asking, are a reason to try again.
        library.beforeWork = {}
        runBlocking { assertTrue(keeper.refresh(byHand = true)) }
        assertEquals(BlockerKind.Brave, keeper.status.value.kind)
    }

    @Test
    fun `a mistake of our own is not taken for a crash`() {
        runBlocking { start().refresh(byHand = false) }
        library.beforeWork = { error("no scriptlets") }
        repeat(5) { runBlocking { start().prepare() } }
        library.beforeWork = {}
        val keeper = start()
        runBlocking { keeper.prepare() }
        assertEquals(BlockerKind.Brave, keeper.status.value.kind)
    }

    @Test
    fun `building without fetching is shown too, and the end of it comes in one piece`() {
        runBlocking { start().refresh(byHand = false) }
        appVersion = 60
        val keeper = start()
        var whileBuilding: BlockerStatus? = null
        library.beforeWork = { whileBuilding = keeper.status.value }
        val seen = CopyOnWriteArrayList<BlockerStatus>()
        val watching = CoroutineScope(background + Dispatchers.Unconfined).launch { keeper.status.collect { seen += it } }
        runBlocking { keeper.prepare() }
        watching.cancel()
        assertEquals(BlockerStatus(BlockerKind.HostList, updating = true), whileBuilding)
        assertEquals(listOf(false, true, false), seen.map { it.updating })
        assertEquals(BlockerKind.Brave, seen.last().kind)
    }

    @Test
    fun `a phone in India gets the list for India, and one that arrives there too`() {
        val keeper = start()
        runBlocking { keeper.refresh(byHand = false) }
        assertFalse("indianlist" in keeper.status.value.lists)
        regions = setOf("IN")
        runBlocking { keeper.refresh(byHand = false) }
        assertEquals("only the new one is fetched", common.size + 1, server.asked.size)
        assertTrue("indianlist" in keeper.status.value.lists)
        assertEquals(true, keeper.blocks("ads-of-indianlist"))
    }

    @Test
    fun `a build without the library fetches nothing and stays on the host list`() {
        library.ready = false
        val keeper = start()
        runBlocking {
            keeper.prepare()
            assertFalse(keeper.refresh(byHand = true))
        }
        assertTrue(server.asked.isEmpty())
        assertEquals("nobody waits for lists it cannot read", BlockerStatus(BlockerKind.HostList, engineMissing = true), keeper.status.value)
    }

    @Test
    fun `an app that lost its library says so instead of promising the saved lists`() {
        runBlocking { assertTrue(start().refresh(byHand = true)) }
        library.ready = false
        val keeper = start()
        runBlocking { keeper.prepare() }
        assertEquals(BlockerStatus(BlockerKind.HostList, engineMissing = true), keeper.status.value)
    }

    @Test
    fun `updating is shown while the lists come in and never stays on`() {
        val keeper = start()
        val seen = ConcurrentHashMap.newKeySet<Boolean>()
        val answer = server.answer
        server.answer = {
            seen += keeper.status.value.updating
            answer(it)
        }
        runBlocking { keeper.refresh(byHand = true) }
        assertEquals(setOf(true), seen.toSet())
        assertFalse(keeper.status.value.updating)
        assertNotNull(keeper.status.value.listsUpdatedAtMs)
    }

    private companion object {
        const val HOUR = 60L * 60 * 1000
        const val DAY = 24 * HOUR
    }
}
