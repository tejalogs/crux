package org.crux.ui.screen.home

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Crux steps back from Instagram's pages after a notice about the account, and for how long. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class LiveWebInstagramCareTest {
    private val hour = 60 * 60 * 1000L
    private var now = 1_800_000_000_000L
    private lateinit var prefs: SharedPreferences
    private val warning = "https://www.instagram.com/accounts/scraping_warning/"
    private val check = "https://www.instagram.com/challenge/AbC123/"
    private val home = "https://www.instagram.com/"

    @Before
    fun freshPrefs() {
        prefs = RuntimeEnvironment.getApplication().getSharedPreferences("care-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    private fun store() = InstagramCareStore(prefs) { now }

    @Test
    fun ordinaryPagesChangeNothing() {
        val store = store()
        listOf(home, INSTAGRAM_FOLLOWING_URL, "${home}accounts/login/", "${home}direct/inbox/", null).forEach {
            assertFalse("$it", store.onPage(it, signedIn = true))
        }
        assertNull(store.state.value)
    }

    @Test
    fun aWarningAboutAutomationIsThreeDaysOfRest() {
        val store = store()
        assertTrue(store.onPage(warning, signedIn = true))
        assertEquals(InstagramCare(InstagramNotice.Automation, now + 72 * hour), store.state.value)
    }

    @Test
    fun aCheckIsOneDay() {
        val store = store()
        assertTrue(store.onPage(check, signedIn = true))
        assertEquals(InstagramCare(InstagramNotice.Check, now + 24 * hour), store.state.value)
    }

    @Test
    fun aCheckWhileSigningInIsNoReasonToStepBack() {
        // A new phone is asked who it is on its first sign-in. That says nothing about Crux.
        val store = store()
        assertFalse(store.onPage(check, signedIn = false))
        assertNull(store.state.value)
        assertTrue("a warning counts either way", store.onPage(warning, signedIn = false))
    }

    @Test
    fun itEndsByItselfOnlyWhenAskedAfterTheTime() {
        val store = store()
        store.onPage(check, signedIn = true)
        now += 24 * hour - 1
        assertFalse(store.endIfDue())
        now += 1
        assertTrue(store.endIfDue())
        assertNull(store.state.value)
        assertFalse(store.endIfDue())
    }

    @Test
    fun itOutlivesTheApp() {
        store().onPage(warning, signedIn = true)
        now += 10 * hour
        assertEquals(InstagramCare(InstagramNotice.Automation, now + 62 * hour), store().state.value)
        now += 62 * hour
        assertNull("over while the app was closed", store().state.value)
    }

    @Test
    fun nothingOfItIsKeptOnceItIsOver() {
        store().onPage(warning, signedIn = true)
        val running = store()
        assertFalse(running.endIfDue())
        assertEquals("kept while it counts", 2, prefs.all.size)
        now += 72 * hour
        val later = store()
        assertFalse("nothing changes for the page", later.endIfDue())
        assertEquals(emptyMap<String, Any>(), prefs.all)
        store().onPage(check, signedIn = true)
        assertEquals("a new notice is kept", 2, prefs.all.size)
    }

    @Test
    fun aClockThatWasSetBackNeverMakesItLonger() {
        store().onPage(warning, signedIn = true)
        now -= 1000 * hour
        assertEquals(InstagramCare(InstagramNotice.Automation, now + 72 * hour), store().state.value)
    }

    @Test
    fun thePersonCanEndItAndTheSamePageDoesNotStartItAgain() {
        val store = store()
        store.onPage(warning, signedIn = true)
        store.endNow()
        assertNull(store.state.value)
        assertNull("also after a restart", store().state.value)
        assertFalse("the same page reports itself again", store.onPage(warning, signedIn = true))
        assertNull(store.state.value)
        store.onPage(home, signedIn = true)
        assertTrue("a new notice counts", store.onPage(warning, signedIn = true))
    }

    @Test
    fun theLongerRestWins() {
        val store = store()
        store.onPage(warning, signedIn = true)
        val end = now + 72 * hour
        store.onPage(home, signedIn = true)
        now += hour
        assertFalse("a check adds nothing to a longer rest", store.onPage(check, signedIn = true))
        assertEquals(InstagramCare(InstagramNotice.Automation, end), store.state.value)
    }

    @Test
    fun aWarningDuringAShorterRestTakesOver() {
        val store = store()
        store.onPage(check, signedIn = true)
        now += hour
        assertTrue("from one notice straight to the next", store.onPage(warning, signedIn = true))
        assertEquals(InstagramCare(InstagramNotice.Automation, now + 72 * hour), store.state.value)
    }

    @Test
    fun unknownOrBrokenEntriesAreIgnored() {
        prefs.edit().putString("notice", "SomethingNew").putLong("until", now + hour).commit()
        assertNull(store().state.value)
        prefs.edit().putString("notice", InstagramNotice.Check.name).putLong("until", 0L).commit()
        assertNull(store().state.value)
    }

    @Test
    fun onlyWarningsTurnTheDataFiltersOff() {
        assertEquals(
            setOf(InstagramNotice.Automation, InstagramNotice.Suspended, InstagramNotice.Disabled),
            InstagramNotice.entries.filter { it.turnsDataFiltersOff }.toSet(),
        )
        val before = WebPrivacySettings.Default
        val after = before.withoutInstagramDataFilters()
        assertFalse(after.site(LiveWebSite.Instagram).isOn(SiteTweak.InstagramStoryReelAdData))
        assertFalse(after.site(LiveWebSite.Instagram).isOn(SiteTweak.InstagramFeedAdData))
        assertEquals(
            "nothing else changes",
            before.site(LiveWebSite.Instagram).tweaks - setOf(SiteTweak.InstagramStoryReelAdData, SiteTweak.InstagramFeedAdData),
            after.site(LiveWebSite.Instagram).tweaks,
        )
        assertEquals(before.sites - LiveWebSite.Instagram, after.sites - LiveWebSite.Instagram)
    }

    @Test
    fun steppedBackMeansInstagramAsItIs() {
        val usual =
            LiveWebConfig
                .defaultsFor(LiveWebSite.Instagram)
                .copy(protection = ProtectionLevel.Strict, hideEngagementCounts = true, sendGpc = true, allowPinchZoom = true)
        val config = usual.steppedBack()
        assertEquals(emptySet<SiteTweak>(), config.tweaks)
        assertTrue(config.communityRules.isEmpty)
        assertEquals(ProtectionLevel.Standard, config.protection)
        assertFalse(config.hideEngagementCounts)
        assertFalse(config.sendGpc)
        assertFalse(config.allowPinchZoom)
        assertFalse("no request is refused", config.blocks(LiveWebSite.Instagram, "connect.facebook.net"))
        assertEquals("the phone's own rule for videos stays", usual.blockAutoplay, config.blockAutoplay)
        assertEquals(usual.cleanLinks, config.cleanLinks)
        assertTrue("usually there are some", usual.documentStartScripts(LiveWebSite.Instagram, "token").isNotEmpty())
        assertEquals("no script of Crux runs in the page", emptyList<String>(), config.documentStartScripts(LiveWebSite.Instagram, "token"))
    }
}
