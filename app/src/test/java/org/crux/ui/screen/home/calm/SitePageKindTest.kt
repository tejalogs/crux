package org.crux.ui.screen.home.calm

import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.calm.PageKind.Compose
import org.crux.ui.screen.home.calm.PageKind.Feed
import org.crux.ui.screen.home.calm.PageKind.Messages
import org.crux.ui.screen.home.calm.PageKind.Other
import org.crux.ui.screen.home.calm.PageKind.Post
import org.crux.ui.screen.home.calm.PageKind.SignIn
import org.crux.ui.screen.home.calm.PageKind.Video
import org.crux.ui.screen.home.instagramNeedsAnAnswer
import org.crux.ui.screen.home.messagesUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Addresses in the shape the sites really use, with made-up names and numbers. */
class SitePageKindTest {
    private fun check(
        site: LiveWebSite,
        base: String,
        vararg pages: Pair<PageKind, List<String>>,
    ) = pages.forEach { (kind, paths) ->
        paths.forEach { path ->
            val url = if (path.startsWith("http")) path else base + path
            assertEquals(url, kind, sitePageKind(site, url))
        }
    }

    @Test
    fun instagram() =
        check(
            LiveWebSite.Instagram,
            "https://www.instagram.com",
            Feed to
                listOf(
                    "",
                    "/",
                    "/?variant=following",
                    "/?variant=past_posts",
                    "/?hl=en",
                    "/explore/",
                    "/explore/search/",
                    "/explore/tags/pottery/",
                    "/explore/locations/213385402/some-town/",
                    "/some.potter_1/",
                    "/some.potter_1",
                    "/some.potter_1/reels/",
                    "/some.potter_1/tagged/",
                    "/reels/audio/1234567890/",
                    "/reelsfan/",
                    "/storiesfromnowhere/",
                ),
            Video to
                listOf(
                    "/reels",
                    "/reels/",
                    "/reels/?next=1",
                    "/reels/DAbc-123_x/",
                    "/reel/DAbc-123_x/?igsh=MWx5",
                    "/some.potter_1/reel/DAbc-123_x/",
                    "/tv/DAbc-123_x/",
                    "/stories/some.potter_1/3141592653589793238/",
                    "/stories/highlights/17900000000000000/",
                    "/some.potter_1/live/",
                ),
            Post to
                listOf(
                    "/p/DAbc-123_x/",
                    "/some.potter_1/p/DAbc-123_x/",
                    "/p/DAbc-123_x/liked_by/",
                    "/p/DAbc-123_x/comments/",
                    "/some.potter_1/p/DAbc-123_x/c/18000000000000000/",
                ),
            Messages to listOf("/direct/inbox/", "/direct/t/110000000000/", "/direct/new/", "/direct/requests/"),
            Compose to listOf("/create/select/", "/create/style/", "/create/details/"),
            SignIn to
                listOf(
                    "/accounts/login/?next=%2F",
                    "/accounts/onetap/?next=%2F",
                    "/accounts/scraping_warning/",
                    "/accounts/suspended/",
                    "/accounts/disabled/",
                    "/accounts/update_risky_contactpoint/",
                    "/accounts/edit/",
                    "/accounts/privacy_and_security/",
                    "/challenge/AbC123/",
                    "/checkpoint/1501092823525282/",
                    "/consent/?flow=ad_free",
                    "/privacy/consent/",
                    "/terms/unblock/",
                    "/auth_platform/codeentry/",
                    "https://accountscenter.instagram.com/ad_preferences/",
                    "https://auth.meta.com/",
                    "https://www.facebook.com/login.php?next=x",
                ),
            Other to
                listOf(
                    "/some.potter_1/saved/all-posts/",
                    "/some.potter_1/followers/",
                    "/some.potter_1/following/",
                    "/your_activity/interactions/likes/",
                    "/notifications/",
                    "/archive/stories/",
                    "/legal/privacy/",
                    "https://help.instagram.com/581066165581870",
                ),
        )

    @Test
    fun x() =
        check(
            LiveWebSite.X,
            "https://x.com",
            Feed to
                listOf(
                    "/",
                    "/home",
                    "/home/",
                    "/explore",
                    "/explore/tabs/for-you",
                    "/search?q=pottery&src=typed_query&f=live",
                    "/search?q=clay|glaze",
                    "/hashtag/pottery?src=hashtag_click",
                    "/some_potter",
                    "/some_potter/with_replies",
                    "/some_potter/media",
                    "/some_potter/highlights",
                    "/some_potter/articles",
                    "/i/lists/1234567890",
                    "/i/communities/1234567890",
                    "/some_potter/communities",
                    "/i/trending/1234567890",
                    "https://mobile.twitter.com/some_potter",
                    // Accounts whose names look like the site's own pages.
                    "/homeboy",
                    "/login_expert",
                    "/challenge",
                    "/reels",
                ),
            Video to
                listOf(
                    "/some_potter/status/1234567890123456789/video/1",
                    "/some_potter/status/1234567890123456789/mediaviewer",
                    "/some_potter/status/1234567890123456789/mediaViewer?currentTweet=1234567890123456789",
                    "/i/mediaviewer/some_potter/1234567890123456789",
                    "/i/broadcasts/1OwGWYkgNkyGQ",
                ),
            Post to
                listOf(
                    "/some_potter/status/1234567890123456789",
                    "/some_potter/status/1234567890123456789?s=20&t=AbC",
                    "/some_potter/status/1234567890123456789/photo/1",
                    "/some_potter/status/1234567890123456789/quotes",
                    "/i/status/1234567890123456789",
                    "/i/web/status/1234567890123456789",
                    "/some_potter/article/1234567890123456789",
                    "/register/status/1234567890123456789",
                ),
            Messages to listOf("/messages", "/messages/123-456", "/i/chat", "/i/chat/123-456", "/i/messages"),
            Compose to listOf("/compose/post", "/compose/tweet", "/intent/post?text=hi", "/intent/tweet?url=x", "/share?url=x"),
            SignIn to
                listOf(
                    "/i/flow/login",
                    "/i/flow/signup",
                    "/login",
                    "/logout",
                    "/account/access",
                    "/settings/account",
                    "/settings/privacy_and_safety",
                    "https://accounts.google.com/o/oauth2/v2/auth?client_id=1",
                    "https://appleid.apple.com/auth/authorize",
                ),
            Other to
                listOf(
                    "/notifications",
                    "/notifications/mentions",
                    "/i/bookmarks",
                    "/i/grok",
                    "/i/premium_sign_up",
                    "/i/connect_people",
                    "/i/spaces/1OwGWYkgNkyGQ",
                    "/some_potter/followers",
                    "/some_potter/verified_followers",
                    "/some_potter/following",
                    "/some_potter/lists",
                    "/jobs",
                    "/tos",
                    "https://help.x.com/en/managing-your-account",
                ),
        )

    @Test
    fun linkedIn() =
        check(
            LiveWebSite.LinkedIn,
            "https://www.linkedin.com",
            Feed to
                listOf(
                    "/",
                    "/feed/",
                    "/feed",
                    "/feed/?trk=nav",
                    "/feed/hashtag/pottery/",
                    "/in/some-potter-12ab/",
                    "/in/some-potter-12ab/recent-activity/all/",
                    "/company/some-kiln/",
                    "/company/some-kiln/posts/?feedView=all",
                    "/company/register/",
                    "/in/messaging-expert/",
                    "/school/some-college/",
                    "/showcase/some-line/",
                    "/groups/1234567/",
                    "/search/results/all/?keywords=pottery",
                    "/search/results/content/?keywords=%23pottery",
                    "https://in.linkedin.com/in/some-potter-12ab",
                ),
            Video to listOf("/video/live/urn:li:ugcPost:7100000000000000000/", "/video/event/urn:li:ugcPost:7100000000000000000/"),
            Post to
                listOf(
                    "/feed/update/urn:li:activity:7100000000000000000/",
                    "/posts/some-potter-12ab_pottery-activity-7100000000000000000-AbCd",
                    "/pulse/how-to-glaze-some-potter-abcde/",
                    "/feed/?highlightedUpdateUrns=urn%3Ali%3Aactivity%3A7100000000000000000",
                ),
            Messages to listOf("/messaging/", "/messaging/thread/2-abc/"),
            Compose to
                listOf(
                    "/post/new/",
                    "/sharing/share-offsite/?url=x",
                    "/feed/?shareActive=true&text=hi",
                    "/article/new/",
                ),
            SignIn to
                listOf(
                    "/login",
                    "/uas/login?session_redirect=x",
                    "/checkpoint/lg/login-submit",
                    "/checkpoint/challenge/AbC",
                    "/authwall?trk=x",
                    "/signup/cold-join",
                    "/mypreferences/d/categories/ads",
                    "/psettings/data-privacy/",
                    "/in/some-potter-12ab/edit/intro/",
                ),
            Other to
                listOf(
                    "/jobs/",
                    "/jobs/view/4000000000/",
                    "/mynetwork/",
                    "/notifications/",
                    "/learning/",
                    "/games/queens/",
                    "/my-items/saved-posts/",
                    "/company/some-kiln/admin/dashboard/",
                    "https://business.linkedin.com/marketing-solutions",
                ),
        )

    @Test
    fun reddit() =
        check(
            LiveWebSite.Reddit,
            "https://www.reddit.com",
            Feed to
                listOf(
                    "/",
                    "/?feed=home",
                    "/new/",
                    "/hot/",
                    "/best/",
                    "/top/?t=week",
                    "/rising/",
                    "/explore/",
                    "/r/popular/",
                    "/r/Pottery/",
                    "/r/Pottery",
                    "/r/Pottery/top/?t=all",
                    "/r/Pottery/search/?q=glaze",
                    "/r/chat/",
                    "/r/submit/",
                    "/r/challenge/",
                    "/search/?q=glaze",
                    "/user/some_potter/",
                    "/u/some_potter",
                    "/user/some_potter/comments/",
                    "/user/some_potter/submitted/",
                    "/user/some_potter/m/ceramics/",
                    "https://old.reddit.com/r/Pottery/",
                    "https://sh.reddit.com/r/Pottery/",
                ),
            Post to
                listOf(
                    "/r/Pottery/comments/1abcde/my_first_bowl/",
                    "/r/Pottery/comments/1abcde/comment/k9xyz12/",
                    "/r/Pottery/comments/1abcde/messages_from_space/",
                    "/user/some_potter/comments/1abcde/my_first_bowl/",
                    "/comments/1abcde",
                    "/gallery/1abcde",
                ),
            Messages to
                listOf("/chat/", "/chat/room/abc", "https://chat.reddit.com/room/abc", "https://old.reddit.com/message/inbox/"),
            Compose to listOf("/submit", "/submit?type=TEXT", "/r/Pottery/submit/?type=IMAGE", "/user/some_potter/submit"),
            SignIn to listOf("/login/", "/register/", "/settings/privacy", "/settings/preferences", "https://old.reddit.com/prefs/"),
            Other to
                listOf(
                    "/notifications/",
                    "/answers/",
                    "/user/some_potter/saved/",
                    "/user/some_potter/hidden/",
                    "/r/Pottery/wiki/index/",
                    "/r/Pottery/about/rules/",
                    "/premium",
                    "/policies/content-policy",
                    "https://i.redd.it/abc.jpg",
                    // Share links: the post comes with the next address.
                    "/r/Pottery/s/AbCdEfGhIj",
                    "https://redd.it/1abcde",
                ),
        )

    @Test
    fun mastodon() =
        check(
            LiveWebSite.Mastodon,
            "https://mastodon.social",
            Feed to
                listOf(
                    "/",
                    "/home",
                    "/explore",
                    "/explore/links",
                    "/public",
                    "/public/local",
                    "/tags/pottery",
                    "/lists/12345",
                    "/links/https%3A%2F%2Fexample.org%2Fa",
                    "/search?q=glaze",
                    "/@some_potter",
                    "/@some_potter@example.org",
                    "/@some_potter/with_replies",
                    "/@some_potter/media",
                    "/deck/home",
                ),
            Post to
                listOf(
                    "/@some_potter/113000000000000001",
                    "/@some_potter@example.org/113000000000000001",
                    "/@some_potter/113000000000000001/media/1",
                    "/users/some_potter/statuses/113000000000000001",
                    "/ap/users/115000000000000001/statuses/115000000000000002",
                    "/deck/@some_potter/113000000000000001",
                ),
            Messages to listOf("/conversations", "/deck/conversations"),
            Compose to listOf("/publish", "/share?text=hi"),
            SignIn to listOf("/auth/sign_in", "/auth/edit", "/settings/profile", "/settings/privacy", "/oauth/authorize?client_id=x"),
            Other to
                listOf(
                    "/notifications",
                    "/bookmarks",
                    "/favourites",
                    "/lists",
                    "/about",
                    "/follow_requests",
                    "/@some_potter/followers",
                    "/@some_potter/following",
                ),
        )

    @Test
    fun whatIsNotAPageOfTheSiteIsOther() {
        val odd =
            listOf(
                null,
                "",
                "   ",
                "about:blank",
                "not a url %%",
                "javascript:alert(1)//instagram.com/reels/",
                "file:///www.instagram.com/reels/A/",
                "https://notinstagram.com/reels/A/",
                "https://instagram.com.example.org/",
                "https://example.org/",
            )
        LiveWebSite.entries.forEach { site -> odd.forEach { assertEquals("$site $it", Other, sitePageKind(site, it)) } }
        assertEquals("another site's page", Other, sitePageKind(LiveWebSite.X, "https://www.instagram.com/"))
    }

    @Test
    fun everySiteStartsOnItsFeedAndSignsInOnASignInPage() {
        LiveWebSite.entries.forEach { site ->
            assertEquals(site.homeUrl, Feed, sitePageKind(site, site.homeUrl))
            assertEquals(site.loginUrl, SignIn, sitePageKind(site, site.loginUrl))
            assertEquals(site.aiPrivacyUrl, SignIn, sitePageKind(site, site.aiPrivacyUrl))
        }
    }

    /** A warning, a check or a code: nothing of Crux may lie over it, whatever the address looks like. */
    @Test
    fun aPageWhereInstagramWaitsForAnAnswerIsNeverCovered() {
        val waiting =
            listOf("accounts/scraping_warning", "accounts/disabled", "accounts/suspended", "accounts/update_risky_contactpoint") +
                listOf("accounts/login/two_factor", "two_factor", "two_step", "auth_platform", "challenge", "checkpoint") +
                listOf("consent", "privacy/consent", "terms/unblock")
        waiting.flatMap { listOf("/$it", "/$it/", "/$it/AbC123/?next=%2F") }.forEach { path ->
            val url = "https://www.instagram.com$path"
            assertTrue("not a page of this kind any more: $url", instagramNeedsAnAnswer(url))
            assertEquals(url, SignIn, sitePageKind(LiveWebSite.Instagram, url))
        }
    }

    /** The covers offer the way to messages, so it must not lead to another cover. */
    @Test
    fun theWayToMessagesLeadsToMessages() {
        LiveWebSite.entries.forEach { site ->
            val inbox = site.messagesUrl
            assertNotNull("$site has messages, and no rule holds them up", inbox)
            assertEquals(inbox, Messages, sitePageKind(site, inbox))
        }
    }

    /** What the site's own buttons lead to is no page somebody was sent. */
    @Test
    fun aSitesOwnFeedsAreToldFromThePagesOfPeopleAndCommunities() {
        LiveWebSite.entries.forEach { assertTrue(it.homeUrl, isSitesOwnFeed(it.homeUrl)) }
        listOf(
            "https://www.instagram.com/?variant=following",
            "https://www.instagram.com/explore/search/",
            "https://www.instagram.com/reels/",
            "https://x.com/home",
            "https://x.com/search?q=clay|glaze",
            "https://www.linkedin.com/feed",
            "https://www.linkedin.com/search/results/all/?keywords=clay",
            "https://www.reddit.com/r/popular/",
            "https://mastodon.social/deck/home",
            "https://mastodon.social/public/local",
        ).forEach { assertTrue(it, isSitesOwnFeed(it)) }
        listOf(
            "https://www.instagram.com/some_potter/",
            "https://www.instagram.com/reel/DAbc123/",
            "https://x.com/some_potter",
            "https://www.linkedin.com/in/some-potter/",
            "https://www.reddit.com/r/pottery/",
            "https://mastodon.social/@some_potter",
        ).forEach { assertFalse(it, isSitesOwnFeed(it)) }
        assertFalse(isSitesOwnFeed(null))
    }

    @Test
    fun onePageHasOneKeyHoweverItIsWritten() {
        assertSamePage(LiveWebSite.X, "https://twitter.com/some_potter?s=20", "https://x.com/some_potter/#top")
        assertSamePage(LiveWebSite.Reddit, "https://www.reddit.com/u/some_potter", "https://www.reddit.com/user/some_potter/")
        assertEquals("/", calmPageKey(LiveWebSite.Instagram, "https://www.instagram.com"))
        assertNull(calmPageKey(LiveWebSite.Instagram, "about:blank"))
        assertNull(calmPageKey(LiveWebSite.Instagram, null))
    }

    @Test
    fun aPostIsTheSamePageAtEveryAddressItHas() {
        assertSamePage(
            LiveWebSite.Instagram,
            "https://www.instagram.com/p/DAbc/",
            "https://www.instagram.com/reel/DAbc/",
            "https://www.instagram.com/reels/DAbc/?next=1",
            "https://www.instagram.com/some.potter_1/reel/DAbc/",
            "https://www.instagram.com/tv/DAbc/",
        )
        assertSamePage(
            LiveWebSite.X,
            "https://x.com/i/status/314159",
            "https://x.com/i/web/status/314159",
            "https://x.com/some_potter/status/314159?s=20",
            "https://x.com/some_potter/status/314159/video/1",
            "https://x.com/some_potter/status/314159/mediaviewer",
        )
        assertSamePage(
            LiveWebSite.Reddit,
            "https://www.reddit.com/comments/1abc2de",
            "https://www.reddit.com/r/pottery/comments/1abc2de/first_bowls_out_of_the_kiln/",
        )
    }

    @Test
    fun anotherPostIsAnotherPage() {
        assertOtherPage(LiveWebSite.Instagram, "https://www.instagram.com/reel/DAbc/", "https://www.instagram.com/reel/DXyz/")
        assertOtherPage(LiveWebSite.Instagram, "https://www.instagram.com/reels/audio/11/", "https://www.instagram.com/reels/audio/12/")
        assertOtherPage(LiveWebSite.X, "https://x.com/some_potter/status/314159", "https://x.com/some_potter/status/314160")
        assertOtherPage(LiveWebSite.X, "https://x.com/some_potter/status/314159", "https://x.com/some_potter")
        // r/tv is a community and not Instagram's old video address.
        assertOtherPage(LiveWebSite.Reddit, "https://www.reddit.com/r/tv/comments/1abc", "https://www.reddit.com/r/tv/comments/1abd")
    }

    @Test
    fun aLinkThatOnlyLeadsOnIsNoPageYet() {
        val links =
            mapOf(
                LiveWebSite.Instagram to
                    listOf(
                        "https://www.instagram.com/share/reel/BAxyz_12/",
                        "https://www.instagram.com/share/BAxyz_12?igsh=abc",
                        "https://www.instagram.com/s/aGlnaGxpZ2h0OjE3OQ?story_media_id=1",
                        "https://www.instagram.com/_u/some.potter_1",
                    ),
                LiveWebSite.LinkedIn to listOf("https://www.linkedin.com/comm/in/some-potter?trk=eml"),
                LiveWebSite.Reddit to listOf("https://www.reddit.com/r/pottery/s/aBcDeF1234", "https://redd.it/1abc2de"),
            )
        links.forEach { (site, urls) -> urls.forEach { assertNull(it, calmPageKey(site, it)) } }
        assertEquals(PageKind.Other, sitePageKind(LiveWebSite.Instagram, "https://www.instagram.com/share/reel/BAxyz_12/"))
        assertEquals(PageKind.Other, sitePageKind(LiveWebSite.Instagram, "https://www.instagram.com/share/BAxyz_12"))
        assertEquals(PageKind.Other, sitePageKind(LiveWebSite.LinkedIn, "https://www.linkedin.com/comm/in/some-potter"))
        // A person may well be called "share".
        assertEquals(PageKind.Feed, sitePageKind(LiveWebSite.Instagram, "https://www.instagram.com/share/"))
        assertEquals("/share", calmPageKey(LiveWebSite.Instagram, "https://www.instagram.com/share/"))
    }

    private fun assertSamePage(
        site: LiveWebSite,
        vararg urls: String,
    ) {
        val key = calmPageKey(site, urls.first())
        assertNotNull(urls.first(), key)
        urls.forEach { assertEquals(it, key, calmPageKey(site, it)) }
    }

    private fun assertOtherPage(
        site: LiveWebSite,
        one: String,
        other: String,
    ) = assertNotEquals("$one $other", calmPageKey(site, one), calmPageKey(site, other))

    @Test
    fun onlyStoriesAreStories() {
        assertTrue(isStoryPage("https://www.instagram.com/stories/some.potter_1/314159/"))
        assertTrue(isStoryPage("https://www.instagram.com/stories/highlights/179/"))
        assertFalse(isStoryPage("https://www.instagram.com/storiesfromnowhere/"))
        assertFalse(isStoryPage("https://www.instagram.com/reels/DAbc/"))
        assertFalse(isStoryPage("https://x.com/stories"))
        assertFalse(isStoryPage(null))
    }
}
