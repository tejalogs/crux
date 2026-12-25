package org.crux.ui.screen.home

import org.crux.data.datastore.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveWebUnreadTest {
    @Test
    fun titleCountIsReadFromTheStart() {
        assertEquals(3, parseTitleUnreadCount("(3) Home / X"))
        assertEquals(12, parseTitleUnreadCount("(12+) Instagram"))
        assertEquals(1, parseTitleUnreadCount("(1) Feed | LinkedIn"))
        assertEquals(7, parseTitleUnreadCount("  (7) Reddit"))
    }

    @Test
    fun titlesWithoutALeadingCountHaveNone() {
        assertNull(parseTitleUnreadCount(null))
        assertNull(parseTitleUnreadCount(""))
        assertNull(parseTitleUnreadCount("Home / X"))
        assertNull(parseTitleUnreadCount("Best of (3) things"))
        assertNull(parseTitleUnreadCount("(0) Home / X"))
        assertNull(parseTitleUnreadCount("(3)Home"))
    }

    @Test
    fun yearsAndLargeNumbersAreNotCounts() {
        assertNull(parseTitleUnreadCount("(2024) Year in review"))
        assertNull(parseTitleUnreadCount("(12345) Something"))
        assertNull(parseTitleUnreadCount("(abc) Home"))
    }

    @Test
    fun badgeLabelCapsAt99() {
        assertNull(unreadBadgeLabel(0))
        assertNull(unreadBadgeLabel(-2))
        assertEquals("1", unreadBadgeLabel(1))
        assertEquals("99", unreadBadgeLabel(99))
        assertEquals("99+", unreadBadgeLabel(100))
    }

    @Test
    fun bridgeMessageIsTokenScopedAndParsed() {
        val msg = bridgeUnreadPrefix("t0k") + ":5"
        assertEquals(5, parseUnreadBridgeMessage(msg, "t0k"))
        assertNull(parseUnreadBridgeMessage(msg, "other"))
        assertNull(parseUnreadBridgeMessage("hello", "t0k"))
        assertNull(parseUnreadBridgeMessage(bridgeUnreadPrefix("t0k") + ":x", "t0k"))
        assertNull(parseUnreadBridgeMessage(null, "t0k"))
        assertEquals(9_999, parseUnreadBridgeMessage(bridgeUnreadPrefix("t0k") + ":999999", "t0k"))
    }

    @Test
    fun observerScriptCarriesEachSitesSelectorsAndTheThrottle() {
        LiveWebSite.entries.forEach { site ->
            val js = unreadObserverScript(site, "t0k")
            unreadNavSelectors(site).forEach { sel ->
                assertTrue("$site misses $sel", js.contains(sel.replace("\\", "\\\\")))
            }
            assertTrue(js.contains("${UNREAD_SCAN_THROTTLE_MS}"))
            assertTrue(js.contains("MutationObserver") || js.contains("Obs"))
            assertTrue(js.contains(bridgeUnreadPrefix("t0k")))
        }
        val x = unreadObserverScript(LiveWebSite.X)
        assertTrue(x.contains("a[href=\"/notifications\"]"))
        assertTrue(x.contains("a[href=\"/messages\"]"))
        assertTrue(unreadObserverScript(LiveWebSite.Instagram).contains("a[href=\"/direct/inbox/\"]"))
    }

    @Test
    fun selectorsAreExactNavLinksAndTitleCountsSkipUserTextSites() {
        LiveWebSite.entries.flatMap { unreadNavSelectors(it) }.forEach {
            assertFalse(it, it.contains("^=") || it.contains("*="))
        }
        assertTrue(siteTitleCarriesUnread(LiveWebSite.X))
        assertFalse(siteTitleCarriesUnread(LiveWebSite.Reddit))
        assertFalse(siteTitleCarriesUnread(LiveWebSite.Mastodon))
        assertTrue(unreadObserverScript(LiveWebSite.LinkedIn).contains("shareActive="))
    }

    @Test
    fun observerScriptOnlyReadsAndNeverActs() {
        LiveWebSite.entries.forEach { site ->
            val js = unreadObserverScript(site)
            assertFalse(js.contains(".click("))
            assertFalse(js.contains("fetch("))
            assertFalse(js.contains("XMLHttpRequest"))
            assertFalse(js.contains("location.href="))
            assertFalse(js.contains("crux", ignoreCase = true))
        }
    }

    @Test
    fun everySiteGetsTheObserverAtDocumentStart() {
        LiveWebSite.entries.forEach {
            val scripts = WebPrivacySettings.Default.configFor(it).documentStartScripts(it)
            assertTrue(scripts.any { s -> s.contains(bridgeUnreadPrefix()) })
        }
    }

    @Test
    fun unreadNumbersAreOffUntilSomeoneAsksForThem() {
        assertFalse(AppSettings(version = "").unreadDotsOnTabs)
        assertFalse(AppSettings.default.unreadDotsOnTabs)
    }
}
