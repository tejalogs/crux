package org.crux.ui.screen.home

import android.content.Context
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A saved rules file that cannot be applied is dropped, never a crash on every launch. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class SavedRulesRecoveryTest {
    private lateinit var context: Context

    @Before
    fun cleanFiles() {
        context = RuntimeEnvironment.getApplication()
        File(context.filesDir, "site-rules.json").delete()
        File(context.filesDir, "community_lists").deleteRecursively()
        context.getSharedPreferences("crux_community_lists", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("crux_site_rules", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun aSavedListThatBreaksTheBuildIsDeletedAndDueAgain() {
        val list = CommunityList.EasyList
        val dir = File(context.filesDir, "community_lists").apply { mkdirs() }
        val saved = File(dir, "${list.id}.txt").apply { writeText("reddit.com##.ad\n") }
        val nowMs = 10_000_000L
        context.getSharedPreferences("crux_community_lists", Context.MODE_PRIVATE)
            .edit()
            .putLong("fetched_at_${list.id}", nowMs)
            .putLong("last_checked_at_ms", nowMs)
            .commit()

        CommunityRulesStore.load(context) { _, _ -> error("bad line") }

        assertTrue(CommunityRulesStore.rules.value.isEmpty())
        assertFalse(saved.exists())
        val prefs = context.getSharedPreferences("crux_community_lists", Context.MODE_PRIVATE)
        assertEquals(0L, prefs.getLong("fetched_at_${list.id}", 0L))
        assertTrue(isListDue(list, prefs.getLong("fetched_at_${list.id}", 0L), nowMs, metered = false, force = false))
        assertTrue(CommunityListsUpdater.shouldCheck(true, prefs.getLong("last_checked_at_ms", 0L), nowMs, force = false))
    }

    @Test
    fun aSavedListThatBuildsIsKept() {
        val list = CommunityList.EasyList
        val dir = File(context.filesDir, "community_lists").apply { mkdirs() }
        val saved = File(dir, "${list.id}.txt").apply { writeText("reddit.com##.ad\n") }

        CommunityRulesStore.load(context)

        assertTrue(saved.exists())
    }

    @Test
    fun aFixesFileThatCannotBePublishedIsDeletedAndDueAgain() {
        val file = File(context.filesDir, "site-rules.json")
        file.writeText("""{"schema":1,"version":"v1","tweaks":{}}""")
        val nowMs = 10_000_000L
        SiteRulesPrefs.get(context).recordChecked(nowMs)

        SiteRulesStore.load(context) { error("cannot publish") }

        assertFalse(file.exists())
        assertEquals(0L, SiteRulesPrefs.get(context).lastCheckedAtMs)
        assertTrue(SiteRulesUpdater.shouldCheck(true, SiteRulesPrefs.get(context).lastCheckedAtMs, nowMs, force = false))
        assertEquals(SiteRulesOverlay.Empty, SiteRulesStore.overlay.value)
    }

    @Test
    fun aGarbageFixesFileLoadsWithoutThrowing() {
        File(context.filesDir, "site-rules.json").writeText("not json {{{")

        SiteRulesStore.load(context)

        assertEquals(SiteRulesOverlay.Empty, SiteRulesStore.overlay.value)
    }
}
