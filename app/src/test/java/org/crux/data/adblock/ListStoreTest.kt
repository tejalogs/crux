package org.crux.data.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class ListStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var store: ListStore

    @Before
    fun setUp() {
        store = ListStore(folder.root, RuntimeEnvironment.getApplication().getSharedPreferences("lists", 0))
    }

    private fun text(
        name: String,
        content: String,
    ) = File(folder.root, name).apply { writeText(content) }

    @Test
    fun `a saved engine only counts for the very same lists, engine and app`() {
        val easy = text("a.txt", "||ads.example^")
        val privacy = text("b.txt", "||stats.example^")
        val lists = listOf(BrowserList.EasyList to easy, BrowserList.EasyPrivacy to privacy)
        val key = engineKey("0.14.0-1.0.0", 59, lists)
        assertTrue(key, Regex("[0-9a-f]{32}").matches(key))
        assertEquals("the order they come in does not matter", key, engineKey("0.14.0-1.0.0", 59, lists.reversed()))

        val others =
            listOf(
                engineKey("0.15.0-1.0.0", 59, lists),
                engineKey("0.14.0-1.0.0", 60, lists),
                engineKey("0.14.0-1.0.0", 59, lists.take(1)),
                engineKey("0.14.0-1.0.0", 59, listOf(BrowserList.EasyList to privacy, BrowserList.EasyPrivacy to easy)),
                engineKey("0.14.0-1.0.0", 59, listOf(BrowserList.EasyList to easy, BrowserList.UboPrivacy to privacy)),
            )
        text("a.txt", "||ads.example^\n")
        val changed = engineKey("0.14.0-1.0.0", 59, lists)
        assertEquals("all differ", others.size + 2, (others + changed + key).toSet().size)
    }

    @Test
    fun `only the engine in use stays, and the lists are never touched`() {
        listOf("engine-old.dat", "engine-new.dat", "engine-new.dat.part", "easylist.txt").forEach { text(it, "x") }
        store.deleteEnginesBut("new")
        val left = folder.root.list().orEmpty()
        assertEquals(setOf("engine-new.dat", "easylist.txt"), left.toSet())
    }

    @Test
    fun `starts without an end are counted for one engine only`() {
        assertEquals(0, store.begin("one"))
        assertEquals(1, store.begin("one"))
        assertEquals(2, store.begin("one"))
        assertEquals(0, store.begin("two"))
        store.end()
        assertEquals(0, store.begin("two"))
    }

    @Test
    fun `a failure is forgotten once the list is current again`() {
        val list = BrowserList.EasyList
        store.markFailed(list, 5L)
        assertEquals(5L, store.failedAtMs(list))
        text("easylist.txt", "x")
        store.confirm(list, 9L)
        assertEquals(0L, store.failedAtMs(list))
        assertEquals(9L, store.confirmedAtMs(list))
        store.file(list).delete()
        assertFalse(store.has(list))
        assertNotEquals(9L, store.confirmedAtMs(list))
    }

    @Test
    fun `a list is due after three days, and never within an hour of a failure`() {
        val hour = 60L * 60 * 1000
        val day = 24 * hour
        val now = 100 * day
        assertTrue("never fetched", isListDue(0, 0, now))
        assertFalse(isListDue(now - 2 * day, 0, now))
        assertTrue(isListDue(now - 3 * day, 0, now))
        assertFalse("it just failed", isListDue(0, now - hour / 2, now))
        assertTrue(isListDue(0, now - hour, now))
        assertFalse(isListDue(now - 9 * day, now - hour / 2, now))
        assertTrue("a stale copy and an old failure", isListDue(now - 3 * day, now - 2 * hour, now))
        assertFalse("a failure makes no copy older than it is", isListDue(now - day, now - 2 * hour, now))
        assertFalse("a clock a little behind", isListDue(now + hour, 0, now))
        assertTrue("a clock that was years ahead", isListDue(now + 900 * day, 0, now))
        assertTrue("a failure noted in the future does not hold it back", isListDue(0, now + 900 * day, now))
    }

    @Test
    fun `each country gets its own lists and everyone the common ones`() {
        val common = BrowserList.forRegions(emptySet())
        assertFalse(BrowserList.IndianList in common)
        assertEquals(common, BrowserList.forRegions(setOf("DE", "US")))
        assertEquals(common + BrowserList.IndianList, BrowserList.forRegions(setOf("DE", "IN")))
        assertEquals("ids name files", BrowserList.entries.size, BrowserList.entries.distinctBy { it.id }.size)
        // Only uBlock Origin's own lists may use the scriptlets kept for trusted sources.
        assertEquals(BrowserList.entries.filter { it.id.startsWith("ubo-") }, BrowserList.entries.filter { it.trusted })
        for (list in BrowserList.entries.filter { it.trusted }) {
            assertTrue(list.url, list.url.startsWith("https://ublockorigin.github.io/uAssetsCDN/filters/"))
        }
    }
}
