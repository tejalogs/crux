package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which Instagram addresses are the bare Reels page, and which ones Crux leaves alone. Names and codes are made up. */
class LiveWebInstagramPagesTest {
    private val site = "https://www.instagram.com"

    @Test
    fun onlyTheBareReelsPageIsTheReelsPage() {
        listOf("/reels", "/reels/", "/reels/?next=1", "/reels?hl=en", "/reels/#top", "/REELS/").forEach {
            assertTrue(it, isInstagramReelsPage(site + it))
        }
        assertTrue(isInstagramReelsPage("https://instagram.com/reels/"))
        assertTrue(isInstagramReelsPage("https://m.instagram.com/reels/"))
        assertTrue(isInstagramReelsPage(INSTAGRAM_REELS_URL))
    }

    @Test
    fun oneReelAProfilesReelsAndASoundAreNotTheReelsPage() {
        listOf(
            "/",
            "/reels/DAbc-123_x/",
            "/reel/DAbc-123_x/?igsh=MWx5",
            "/some.potter_1/reels/",
            "/some.potter_1/reel/DAbc-123_x/",
            "/reels/audio/1234567890/",
            "/reelsfan/",
            "/accounts/login/?next=/reels/",
        ).forEach { assertFalse(it, isInstagramReelsPage(site + it)) }
        assertFalse("another site", isInstagramReelsPage("https://example.org/reels/"))
        assertFalse("another site in front", isInstagramReelsPage("https://www.instagram.com.example.org/reels/"))
        assertFalse("a name before the host", isInstagramReelsPage("https://www.instagram.com@example.org/reels/"))
        assertFalse("Instagram's own pages about Reels", isInstagramReelsPage("https://about.instagram.com/reels/"))
        listOf(null, "", "  ", "about:blank", "/reels/").forEach { assertFalse("$it", isInstagramReelsPage(it)) }
    }

    @Test
    fun instagramsNoticesAreRecognisedByTheirAddress() {
        val pages =
            mapOf(
                "/accounts/scraping_warning/" to InstagramNotice.Automation,
                "/accounts/scraping_warning/?next=%2F" to InstagramNotice.Automation,
                "/accounts/suspended/" to InstagramNotice.Suspended,
                "/accounts/disabled/" to InstagramNotice.Disabled,
                "/accounts/disabled" to InstagramNotice.Disabled,
                "/accounts/update_risky_contactpoint/" to InstagramNotice.Check,
                "/challenge/" to InstagramNotice.Check,
                "/challenge/AbC123/x9/" to InstagramNotice.Check,
                "/checkpoint/1501092823525282/?next=x" to InstagramNotice.Check,
            )
        pages.forEach { (path, notice) -> assertEquals(path, notice, instagramAccountNotice(site + path)) }
        assertEquals(InstagramNotice.Check, instagramAccountNotice("https://i.instagram.com/challenge/AbC123/"))
    }

    @Test
    fun ordinaryPagesAndSigningInAreNoNotice() {
        listOf(
            "/",
            "/?variant=following",
            "/accounts/login/?next=/challenge/",
            "/accounts/onetap/",
            "/accounts/edit/",
            "/accounts/suspended_animation/",
            "/some.potter_1/",
            "/challenge.accepted/",
            "/consent/?flow=ad_free",
            "/p/DAbc-123_x/",
            "/direct/t/110000000000/",
        ).forEach { assertNull(it, instagramAccountNotice(site + it)) }
        assertNull(instagramAccountNotice(null))
        assertNull(instagramAccountNotice("https://www.linkedin.com/checkpoint/challenge/AbC"))
        assertNull(instagramAccountNotice("https://example.org/challenge/"))
    }

    @Test
    fun pagesThatNeedAnAnswerAreLeftAlone() {
        val handsOff =
            listOf(
                "/accounts/scraping_warning/",
                "/accounts/disabled/",
                "/accounts/suspended/",
                "/accounts/update_risky_contactpoint/",
                "/challenge/AbC123/",
                "/checkpoint/1501092823525282/",
                "/consent/?flow=ad_free",
                "/privacy/consent/",
                "/terms/unblock/",
                "/auth_platform/codeentry/",
                "/accounts/login/two_factor?next=%2F",
                "/two_factor/two_step_verification/",
            )
        handsOff.forEach {
            assertTrue(it, instagramNeedsAnAnswer(site + it))
            assertTrue(it, isInstagramHandsOffPage(site + it))
        }
        listOf("/accounts/login/", "/accounts/onetap/?next=%2F", "/accounts/password/reset/", "/accounts/emailsignup/").forEach {
            assertTrue("signing in: $it", isInstagramHandsOffPage(site + it))
            assertFalse("a signed-in person may be taken on from: $it", instagramNeedsAnAnswer(site + it))
        }
        listOf("/", "/consentingadults/", "/terms/", "/privacy/", "/accounts/edit/", "/some.potter_1/", "/direct/inbox/").forEach {
            assertFalse(it, isInstagramHandsOffPage(site + it))
        }
        assertFalse(isInstagramHandsOffPage("https://x.com/account/access"))
        assertFalse(isInstagramHandsOffPage(null))
    }

    @Test
    fun anAddressWithSignsThatAreNotEscapedIsStillRead() {
        assertTrue(isInstagramReelsPage("$site/reels/?q=a b|c"))
        assertEquals(InstagramNotice.Automation, instagramAccountNotice("$site/accounts/scraping_warning/?next=/a b|c"))
    }

    @Test
    fun theListWorksInThePageScriptToo() {
        // The page reads the same list as a JavaScript regex, so it holds no Kotlin-only syntax.
        assertFalse(INSTAGRAM_ANSWER_PATH_PATTERN.contains("\\"))
        assertFalse(INSTAGRAM_ANSWER_PATH_PATTERN.contains("(?"))
    }
}
