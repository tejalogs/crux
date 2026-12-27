package org.crux.ui.screen.browser

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Browser
import org.crux.ui.common.InternalDeeplinkToken
import org.crux.ui.route.DeeplinkRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What each way of opening a link really starts, on Android 15 and on Android 9. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class LinkWayOpenerTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val page = "https://shop.example.com/item?id=1"

    private fun nextStarted(): Intent? = shadowOf(app).nextStartedActivity

    @Test
    fun cruxsOwnScreensAreReachedThroughAStampedLink() {
        val expected =
            mapOf(
                LinkWay.CruxBrowser(page) to DeeplinkRoute.Browser(page),
                LinkWay.Reader(page) to DeeplinkRoute.Rss.Detail(url = page),
                LinkWay.SiteScreen("https://x.com/a/status/1") to DeeplinkRoute.OpenLinkDirectly("https://x.com/a/status/1"),
            )
        expected.forEach { (way, route) ->
            assertTrue(openFirstWay(app, listOf(way)))
            val started = nextStarted()!!
            assertEquals(route, DeeplinkRoute.parse(started.dataString!!))
            assertEquals("only Crux may receive it", app.packageName, started.`package`)
            assertTrue(InternalDeeplinkToken.isAllowedForIntent(started.dataString!!, started))
        }
    }

    @Test
    fun thePhoneGetsThePlainAddress() {
        assertTrue(openFirstWay(app, listOf(LinkWay.Phone(page))))
        val started = nextStarted()!!
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals(page, started.dataString)
        assertNull(started.`package`)
        assertEquals(app.packageName, started.getStringExtra(Browser.EXTRA_APPLICATION_ID))
        assertFalse("nothing of Crux's own goes along", InternalDeeplinkToken.isTrustedInternalIntent(started))
    }

    @Test
    fun anAddressCruxsBrowserCannotTakeGoesToThePhone() {
        val odd = "https://bad host/page"
        assertTrue(openFirstWay(app, listOf(LinkWay.CruxBrowser(odd))))
        assertEquals(odd, nextStarted()!!.dataString)
    }

    @Test
    fun aNewerAndroidIsAskedForAnAppThatIsNoBrowserAndNeedsNoChooser() {
        assertTrue(openFirstWay(app, listOf(LinkWay.ClaimingApp(page), LinkWay.CruxBrowser(page))))
        val started = nextStarted()!!
        assertEquals(page, started.dataString)
        assertTrue(started.hasCategory(Intent.CATEGORY_BROWSABLE))
        val needed = Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER or Intent.FLAG_ACTIVITY_REQUIRE_DEFAULT
        assertEquals(needed, started.flags and needed)
        assertNull("the first way that opens is the only one", nextStarted())
    }

    @Test
    fun withoutAClaimingAppTheNextWayOpens() {
        shadowOf(app).checkActivities(true)
        install(app.packageName) { addDataScheme("crux") }
        assertTrue(openFirstWay(app, listOf(LinkWay.ClaimingApp(page), LinkWay.CruxBrowser(page))))
        assertEquals(DeeplinkRoute.Browser(page), DeeplinkRoute.parse(nextStarted()!!.dataString!!))
        assertFalse("nothing on this phone opens a web page", openFirstWay(app, listOf(LinkWay.Phone(page))))
    }

    @Test
    @Config(sdk = [28])
    fun anOlderAndroidStartsTheOneAppThatClaimsTheAddress() {
        install("org.browser") { anyPage() }
        install("org.shop") { addDataScheme("https"); addDataAuthority("shop.example.com", null) }
        prefer("org.shop")
        assertTrue(openFirstWay(app, listOf(LinkWay.ClaimingApp(page), LinkWay.CruxBrowser(page))))
        assertEquals("org.shop", nextStarted()!!.`package`)
    }

    @Test
    @Config(sdk = [28])
    fun anOlderAndroidWithOnlyBrowsersOpensCruxsBrowser() {
        install("org.browser") { anyPage() }
        assertTrue(openFirstWay(app, listOf(LinkWay.ClaimingApp(page), LinkWay.CruxBrowser(page))))
        assertEquals(DeeplinkRoute.Browser(page), DeeplinkRoute.parse(nextStarted()!!.dataString!!))
    }

    @Test
    @Config(sdk = [28])
    fun anOlderAndroidThatWouldAskWhichAppNeverShowsThatQuestion() {
        install("org.browser") { anyPage() }
        install("org.shop") { addDataScheme("https"); addDataAuthority("shop.example.com", null) }
        shadowOf(app.packageManager).setShouldShowActivityChooser(true)
        assertTrue(openFirstWay(app, listOf(LinkWay.ClaimingApp(page), LinkWay.CruxBrowser(page))))
        assertEquals(DeeplinkRoute.Browser(page), DeeplinkRoute.parse(nextStarted()!!.dataString!!))
    }

    private fun IntentFilter.anyPage() {
        addDataScheme("http")
        addDataScheme("https")
    }

    private fun viewFilter(data: IntentFilter.() -> Unit) =
        IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
            data()
        }

    private fun install(
        packageName: String,
        data: IntentFilter.() -> Unit,
    ) {
        val activity = ComponentName(packageName, "$packageName.Main")
        val packages = shadowOf(app.packageManager)
        packages.addActivityIfNotPresent(activity)
        packages.addIntentFilterForActivity(activity, viewFilter(data))
    }

    /** What Android does by itself once an app's claim to an address is verified. */
    @Suppress("DEPRECATION")
    private fun prefer(packageName: String) {
        val filter = viewFilter { addDataScheme("https"); addDataAuthority("shop.example.com", null) }
        app.packageManager.addPreferredActivity(filter, IntentFilter.MATCH_CATEGORY_HOST, null, ComponentName(packageName, "$packageName.Main"))
    }
}
