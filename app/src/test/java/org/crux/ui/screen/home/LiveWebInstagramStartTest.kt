package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where Instagram opens: first, after a restart, when its tab is tapped again, and from a link. */
class LiveWebInstagramStartTest {
    private val following = setOf(SiteTweak.InstagramOpenOnFollowing, SiteTweak.InstagramReels)
    private val usual = setOf(SiteTweak.InstagramAds)
    private val home = "https://www.instagram.com/"
    private val login = "https://www.instagram.com/accounts/login/"

    @Test
    fun instagramOpensOnTheAccountsThePersonFollows() {
        assertEquals("https://www.instagram.com/?variant=following", instagramStartUrl(following, signedIn = true))
        assertEquals("the switch is off", home, instagramStartUrl(usual, signedIn = true))
        assertEquals("the whole site is shown as it is", home, instagramStartUrl(emptySet(), signedIn = true))
    }

    @Test
    fun signedOutItStillOpensTheSignInPage() {
        assertEquals(login, instagramStartUrl(following, signedIn = false))
        assertEquals(login, instagramStartUrl(usual, signedIn = false))
    }

    @Test
    fun theDefaultSettingsOpenOnFollowing() {
        val tweaks = LiveWebConfig.defaultsFor(LiveWebSite.Instagram).tweaks
        assertEquals(INSTAGRAM_FOLLOWING_URL, instagramStartUrl(tweaks, signedIn = true))
    }

    @Test
    fun theStartAddressCountsAsHomeSoTheTabReloadsItInsteadOfLeavingIt() {
        assertTrue(isAtSiteHomeUrl(LiveWebSite.Instagram, INSTAGRAM_FOLLOWING_URL, signedIn = true))
        assertTrue(LiveWebSite.Instagram.allows("www.instagram.com"))
        // Saved like the usual home feed, and without a scroll offset: the feed is another one by then.
        assertTrue(LiveWebSessionState.isRestorableUrl(LiveWebSite.Instagram, INSTAGRAM_FOLLOWING_URL))
    }

    @Test
    fun afterARestartTheUsualHomeFeedGivesWayToFollowing() {
        listOf(null, "", home, "https://www.instagram.com", "$home?hl=en", "$home?variant=home", "$home?variant=past_posts").forEach {
            assertEquals("$it", INSTAGRAM_FOLLOWING_URL, instagramReopenUrl(it, following, signedIn = true))
        }
    }

    @Test
    fun anyOtherPageOpensAgainWhereItWas() {
        listOf(
            INSTAGRAM_FOLLOWING_URL,
            "$home?variant=favorites",
            "${home}some.potter_1/",
            "${home}p/DAbc-123_x/",
            "${home}explore/search/",
        ).forEach { assertEquals(it, instagramReopenUrl(it, following, signedIn = true)) }
        assertEquals("the switch is off", home, instagramReopenUrl(home, usual, signedIn = true))
        assertEquals("nothing was saved", home, instagramReopenUrl(null, usual, signedIn = true))
        assertEquals("signed out", login, instagramReopenUrl(null, following, signedIn = false))
        assertEquals("signed out, a page was saved", home, instagramReopenUrl(home, following, signedIn = false))
    }

    @Test
    fun aLinkToTheBareReelsPageOpensTheFeedWhileReelsAreOff() {
        assertEquals(INSTAGRAM_FOLLOWING_URL, instagramOpenUrl("${home}reels/", following, signedIn = true))
        assertEquals("Reels are on", "${home}reels/", instagramOpenUrl("${home}reels/", usual, signedIn = true))
        assertEquals("one Reel opens", "${home}reels/DAbc/", instagramOpenUrl("${home}reels/DAbc/", following, signedIn = true))
        assertEquals("${home}reel/DAbc/", instagramOpenUrl("${home}reel/DAbc/", following, signedIn = true))
    }

    @Test
    fun theSiteAnswersForItself() {
        // Unit tests have no cookies, so every site is signed out here.
        assertEquals(login, LiveWebSite.Instagram.startUrlFor(following))
        LiveWebSite.entries.filter { it != LiveWebSite.Instagram }.forEach {
            assertEquals(it.name, it.startUrlForSession(), it.startUrlFor(following))
        }
    }
}
