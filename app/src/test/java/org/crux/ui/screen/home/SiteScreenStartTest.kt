package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class SiteScreenStartTest {
    private fun start(
        site: LiveWebSite,
        url: String? = null,
        forSignIn: Boolean = false,
        signedIn: Boolean = true,
    ) = siteScreenStart(site, url, forSignIn, signedIn)

    @Test
    fun aLinkGetsAPageOfItsOwnSoTheHomeTabKeepsItsPlace() {
        LiveWebSite.entries.forEach { site ->
            val link = site.homeUrl.trimEnd('/') + "/some/post"
            val start = start(site, link)
            assertEquals(link, start.url)
            assertTrue("$site", start.ownsPage)
            assertTrue("$site", start.fromLink)
            assertFalse("$site", start.closesOnSignIn)
        }
    }

    @Test
    fun withoutALinkTheHomeTabsPageIsShown() {
        LiveWebSite.entries.forEach { site ->
            listOf(null, "", "   ").forEach { nothing ->
                val start = start(site, nothing)
                assertEquals(site.startUrlForSession(), start.url)
                assertFalse("$site", start.ownsPage)
            }
        }
    }

    @Test
    fun anAddressOfAnotherSiteIsDropped() {
        val start = start(LiveWebSite.Instagram, "https://example.org/p/abc/")
        assertEquals(LiveWebSite.Instagram.startUrlForSession(), start.url)
        assertFalse(start.ownsPage)
        assertFalse(start(LiveWebSite.X, "javascript:alert(1)").ownsPage)
        assertFalse(start(LiveWebSite.LinkedIn, "file:///etc/hosts").ownsPage)
    }

    @Test
    fun anUnencryptedLinkIsOpenedEncrypted() {
        assertEquals("https://www.instagram.com/natgeo/", start(LiveWebSite.Instagram, "http://www.instagram.com/natgeo/").url)
    }

    @Test
    fun signingInUsesTheSharedPageAndClosesByItself() {
        LiveWebSite.entries.forEach { site ->
            val start = start(site, site.loginUrl, forSignIn = true, signedIn = false)
            assertEquals(site.loginUrl, start.url)
            assertFalse("$site", start.ownsPage)
            assertTrue("$site", start.closesOnSignIn)
        }
    }

    @Test
    fun aSignInLinkClosesByItselfOnlyWhenSignedOut() {
        val login = "https://www.instagram.com/accounts/login/"
        assertTrue(start(LiveWebSite.Instagram, login, signedIn = false).closesOnSignIn)
        assertFalse(start(LiveWebSite.Instagram, login, signedIn = true).closesOnSignIn)
    }

    @Test
    fun theArrowClosesAVideoThenWalksThePageThenLeaves() {
        assertEquals(SiteScreenArrow.ExitVideo, siteScreenArrow(videoShowing = true, pageCanGoBack = true, onExternalSignInPage = true, signingIn = false))
        assertEquals(SiteScreenArrow.ExitVideo, siteScreenArrow(videoShowing = true, pageCanGoBack = false, onExternalSignInPage = false, signingIn = true))
        assertEquals(SiteScreenArrow.PageBack, siteScreenArrow(videoShowing = false, pageCanGoBack = true, onExternalSignInPage = false, signingIn = false))
        assertEquals(SiteScreenArrow.Leave, siteScreenArrow(videoShowing = false, pageCanGoBack = false, onExternalSignInPage = false, signingIn = false))
    }

    @Test
    fun underAPauseOrAStopTheArrowLeaves() =
        assertEquals(
            SiteScreenArrow.Leave,
            siteScreenArrow(videoShowing = false, pageCanGoBack = true, onExternalSignInPage = false, signingIn = false, covered = true),
        )

    @Test
    fun whileSigningInTheArrowLeavesAtOnceExceptFromAnotherCompanysPage() {
        assertEquals(SiteScreenArrow.Leave, siteScreenArrow(videoShowing = false, pageCanGoBack = true, onExternalSignInPage = false, signingIn = true))
        // A Google sign-in page opened with location.replace has no history to go back to, yet the
        // arrow must return to the site's own sign-in page, not close the screen.
        assertEquals(SiteScreenArrow.PageBack, siteScreenArrow(videoShowing = false, pageCanGoBack = false, onExternalSignInPage = true, signingIn = true))
    }
}
