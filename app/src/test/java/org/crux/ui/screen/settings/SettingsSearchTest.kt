package org.crux.ui.screen.settings

import org.crux.ui.route.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    private fun entry(
        id: String,
        title: String,
        path: List<String> = emptyList(),
        route: Route.Settings = Route.Settings.Behavior,
        keywords: List<String> = emptyList(),
    ) = SettingsSearchEntry(id = id, title = title, path = path, route = route, keywords = keywords)

    private fun index(
        sdkInt: Int = 34,
        isDebug: Boolean = true,
        isBigScreen: Boolean = false,
    ) = buildSettingsSearchIndex(text = { "t$it" }, sdkInt = sdkInt, isDebug = isDebug, isBigScreen = isBigScreen)

    private fun List<SettingsSearchEntry>.byId(id: String) = first { it.id == id }

    private fun List<SettingsSearchEntry>.ids() = map { it.id }

    @Test
    fun blankQueryReturnsNoResults() {
        val entries = listOf(entry("a", "Haptic feedback"))
        assertTrue(filterSettingsSearch(entries, "").isEmpty())
        assertTrue(filterSettingsSearch(entries, "   ").isEmpty())
    }

    @Test
    fun matchesTitleIgnoringCase() {
        val entries = listOf(entry("haptics", "Haptic feedback"), entry("other", "Grayscale"))
        assertEquals(listOf("haptics"), filterSettingsSearch(entries, "HAPTIC").ids())
    }

    @Test
    fun allTermsMustMatchAcrossTitlePathAndKeywords() {
        val entries =
            listOf(
                entry("cookies", "Block third-party cookies", path = listOf("Privacy and security")),
                entry("gpc", "Send Global Privacy Control", path = listOf("Privacy and security")),
            )
        assertEquals(listOf("cookies"), filterSettingsSearch(entries, "privacy cookies").ids())
        val withKeyword = listOf(entry("x", "Grayscale", keywords = listOf("calm", "sepia")))
        assertEquals(listOf("x"), filterSettingsSearch(withKeyword, "gray sepia").ids())
    }

    @Test
    fun unmatchedQueryReturnsEmpty() {
        assertTrue(filterSettingsSearch(listOf(entry("a", "Grayscale")), "zzz").isEmpty())
    }

    @Test
    fun titlePrefixRanksFirst() {
        val a = entry("a", "Pure black", path = listOf("Theme and colors"))
        val b = entry("b", "Dark theme")
        val c = entry("c", "Theme color")
        assertEquals(listOf("c", "b", "a"), filterSettingsSearch(listOf(a, b, c), "theme").ids())
    }

    @Test
    fun tiesKeepIndexOrder() {
        val theme = entry("theme", "Theme")
        val color = entry("color", "Theme color")
        assertEquals(listOf("theme", "color"), filterSettingsSearch(listOf(theme, color), "theme").ids())
        assertEquals(listOf("color", "theme"), filterSettingsSearch(listOf(color, theme), "theme").ids())
    }

    @Test
    fun breadcrumbJoinsPathWithSeparator() {
        val e = entry("a", "Title", path = listOf("Appearance and reader", "Theme and colors"))
        assertEquals("Appearance and reader$SETTINGS_BREADCRUMB_SEPARATOR" + "Theme and colors", e.breadcrumb())
    }

    @Test
    fun breadcrumbEmptyForHubEntries() {
        assertEquals("", entry("a", "Title").breadcrumb())
    }

    @Test
    fun indexIdsAreUnique() {
        val ids = index().ids()
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun debugEntriesOnlyInDebug() {
        val release = index(isDebug = false).ids()
        assertFalse("simulate_update" in release)
        assertFalse("color_tokens" in release)
        val debug = index(isDebug = true).ids()
        assertTrue("simulate_update" in debug)
        assertTrue("color_tokens" in debug)
    }

    @Test
    fun noLanguageRowWhileCruxShipsEnglishOnly() {
        assertFalse("app_language" in index(sdkInt = 36).ids())
    }

    @Test
    fun linksFromOtherAppsOnlyOnApi31AndUp() {
        assertFalse("open_links_from_apps" in index(sdkInt = 30).ids())
        assertTrue("open_links_from_apps" in index(sdkInt = 31).ids())
    }

    @Test
    fun dynamicThemeOnlyOnApi31AndUp() {
        assertFalse("dynamic_theme" in index(sdkInt = 30).ids())
        assertTrue("dynamic_theme" in index(sdkInt = 31).ids())
    }

    @Test
    fun appearanceEntriesOpenTheirTab() {
        val tabbed = index().filter { it.initialTab != null }
        assertTrue(tabbed.isNotEmpty())
        tabbed.forEach { e ->
            assertEquals(Route.Settings.AppearanceTheme, e.route)
            assertEquals(appearanceTabRoute(e.initialTab!!), e.destination())
        }
        assertEquals(Route.Settings.AppearanceReader, appearanceTabRoute(AppearanceStudioTab.Reader))
    }

    @Test
    fun movedControlsPointAtNewHomes() {
        val entries = index()
        assertEquals(Route.Settings.Behavior, entries.byId("haptics").destination())
        assertEquals(Route.Settings.Privacy, entries.byId("secure_window").destination())
        assertEquals(Route.Settings.Privacy, entries.byId("clean_links_web").destination())
        assertEquals(Route.Settings.Advanced, entries.byId("hardware_backend").destination())
        assertEquals(Route.Settings.Advanced, entries.byId("clear_database").destination())
        assertEquals(Route.Settings.PrivacyTweaks(), entries.byId("reset_web_tweaks").destination())
        assertEquals(Route.Settings.PrivacyTweaks(), entries.byId("site_fixes").destination())
        assertEquals(Route.Settings.AppLogging, entries.byId("app_logs").destination())
        assertEquals(Route.Settings.HardenedBrowser, entries.byId("in_app_browser").destination())
        assertEquals(Route.Settings.Accounts, entries.byId("web_sessions").destination())
        assertNotNull(entries.byId("replay_tour"))
    }

    @Test
    fun deckModeOnlyOnBigScreens() {
        assertFalse("deck_mode" in index(isBigScreen = false).ids())
        assertTrue("deck_mode" in index(isBigScreen = true).ids())
    }

    @Test
    fun noEntriesForSettingsThatDoNothing() {
        val ids = index(isBigScreen = true).ids()
        listOf("refresh_on_launch", "auto_refresh", "absolute_timestamp", "avatar_shape").forEach {
            assertFalse("$it should not be searchable", it in ids)
        }
    }
}
