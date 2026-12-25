package org.crux.ui.screen.settings

import java.io.File
import org.crux.ui.route.Route
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchFocusTest {
    @After
    fun reset() = SettingsSearchFocus.clear()

    @Test
    fun aRequestMatchesOnlyItsOwnRowWhileFresh() {
        val request = SettingsFocusRequest("haptics", atMs = 1_000L)
        assertTrue(request.matches("haptics", nowMs = 1_000L))
        assertTrue(request.matches("haptics", nowMs = 1_000L + SETTINGS_FOCUS_TTL_MS))
        assertFalse(request.matches("haptics", nowMs = 1_001L + SETTINGS_FOCUS_TTL_MS))
        assertFalse(request.matches("pinch_zoom", nowMs = 1_000L))
        assertFalse(null.matches("haptics", nowMs = 1_000L))
    }

    @Test
    fun theMatchingRowTakesTheRequestOnce() {
        SettingsSearchFocus.request("haptics", nowMs = 5_000L)
        assertFalse(SettingsSearchFocus.consume("pinch_zoom", nowMs = 5_100L))
        assertEquals("haptics", SettingsSearchFocus.pendingId(nowMs = 5_100L))
        assertTrue(SettingsSearchFocus.consume("haptics", nowMs = 5_200L))
        assertFalse(SettingsSearchFocus.consume("haptics", nowMs = 5_300L))
        assertNull(SettingsSearchFocus.pendingId(nowMs = 5_300L))
    }

    @Test
    fun aStaleRequestNeverFires() {
        SettingsSearchFocus.request("haptics", nowMs = 0L)
        assertNull(SettingsSearchFocus.pendingId(nowMs = SETTINGS_FOCUS_TTL_MS + 1))
        assertFalse(SettingsSearchFocus.consume("haptics", nowMs = SETTINGS_FOCUS_TTL_MS + 1))
    }

    @Test
    fun screensOpenThemselvesAndSettingsScrollToTheirRow() {
        val index = buildSettingsSearchIndex(text = { "t$it" }, sdkInt = 99, isDebug = true)
        val byId = index.associateBy { it.id }
        assertTrue(byId.getValue("haptics").scrollsToRow())
        assertFalse(byId.getValue("browsing").scrollsToRow()) // hub-level screen
        assertFalse(byId.getValue("traffic_log").scrollsToRow()) // opens its own screen
        assertEquals(Route.Settings.PrivacyTrafficLog, byId.getValue("traffic_log").route)
    }

    @Test
    fun aSitesSwitchScrollsToItsRowAndASitesCardComesUpByItself() {
        val byId = buildSettingsSearchIndex(text = { "t$it" }, sdkInt = 99, isDebug = true).associateBy { it.id }
        val switch = byId.getValue("site_instagram_instagramreels")
        assertEquals(Route.Settings.PrivacyTweaks("Instagram"), switch.route)
        assertTrue(switch.scrollsToRow())
        val card = byId.getValue("site_instagram")
        assertEquals(Route.Settings.PrivacyTweaks("Instagram"), card.route)
        assertFalse(card.scrollsToRow())
    }

    /**
     * Every result that scrolls to a row has exactly that row tagged in the settings sources. The rows
     * of the site cards and of the Calm page are named while they are drawn: SiteSettingsScreenTest and
     * the Calm page's own test look for those.
     */
    @Test
    fun everyRowResultHasATaggedRow() {
        val dir = File("src/main/java/org/crux/ui/screen/settings")
        assertTrue("run from the app module: ${dir.absolutePath}", dir.isDirectory)
        val tagRegex = Regex("""settingsSearchTarget\("([a-z0-9_]+)"\)""")
        val tagged =
            dir.listFiles { f -> f.extension == "kt" }.orEmpty()
                .flatMap { f -> tagRegex.findAll(f.readText()).map { it.groupValues[1] }.toList() }
        // Big screen, so the index holds every row that can be shown anywhere (Deck mode is big-screen only).
        val index = buildSettingsSearchIndex(text = { "t$it" }, sdkInt = 99, isDebug = true, isBigScreen = true)
        val expected = index.filter { it.scrollsToRow() && it.id !in SITE_SWITCH_IDS && it.route != Route.Settings.Calm }.map { it.id }.toSet()
        val allIds = index.map { it.id }.toSet()

        assertEquals("rows without a tag", emptySet<String>(), expected - tagged.toSet())
        assertEquals("tags that match no result", emptySet<String>(), tagged.toSet() - allIds)
        assertEquals("ids tagged twice", emptyList<String>(), tagged.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.toList())
    }
}
