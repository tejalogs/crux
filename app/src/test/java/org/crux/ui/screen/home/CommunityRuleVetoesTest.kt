package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What no public list may hide, and that refusing it costs none of the rules already in use. */
class CommunityRuleVetoesTest {
    private fun refused(
        site: LiveWebSite,
        vararg rules: String,
    ) = rules.forEach { assertTrue("$site should refuse $it", isRefusedListRule(it, site)) }

    private fun allowed(
        site: LiveWebSite,
        vararg rules: String,
    ) = rules.forEach { assertFalse("$site should allow $it", isRefusedListRule(it, site)) }

    @Test
    fun noRuleInUseBeforeTheVetoesWereWidenedIsLost() {
        val before = readTestResource("rules/list-rules-kept-20-dec.txt").lines().filter { it.isNotBlank() }
        val now =
            LiveWebSite.entries.flatMap { site ->
                val rules = ListSnapshot.communityRules(site)
                assertTrue("$site: the four main lists hold nothing that belongs to a switch", rules.bySwitch.isEmpty())
                rules.css.map { "$site css $it" } + rules.procedural.map { "$site proc ${proceduralJson(listOf(it))}" }
            }
        assertEquals(before, now)
        assertTrue(before.size > 70)
    }

    @Test
    fun signInFormsAndAccountNoticesStay() {
        LiveWebSite.entries.forEach { site ->
            refused(
                site,
                "form.main-form",
                "div:has(> input[name=\"username\"])",
                "#login-modal",
                "[data-testid=\"LoginForm\"]",
                "a[href=\"/accounts/login/\"]",
                ".sign-in-modal",
                "[data-testid=\"signin_banner\"]",
                ".account-status-banner",
                "[aria-label=\"Account warning\"]",
                "div[data-testid=\"suspended-notice\"]",
                "a[href*=\"/challenge/\"]",
                ".security-checkup",
                ".captcha-box",
                "div:has(> [data-testid=\"password\"]):has-text(Get the app)",
            )
        }
        // Google's bubble over the page is an advert for its sign-in, and is hidden today.
        allowed(LiveWebSite.Reddit, "#credential_picker_container", "#credential_picker_iframe")
    }

    @Test
    fun consentAndWarningPagesStay() {
        refused(
            LiveWebSite.Instagram,
            "[data-testid=\"cookie-policy-manage-dialog\"]",
            "#consent-page",
            "div:has(> a[href=\"/privacy/consent/\"])",
            ".sensitive-media-warning",
        )
        refused(LiveWebSite.X, "[data-testid=\"ageGate\"]", "div[data-testid=\"sensitive-warning\"]")
    }

    @Test
    fun messagesStayUnlessARuleReadsAnAdsOwnLabel() {
        refused(
            LiveWebSite.LinkedIn,
            ".msg-overlay-list-bubble",
            ".msg-conversation-listitem__link",
            ".msg-overlay-list-bubble__conversations-list:has-text(Sponsored)",
        )
        refused(LiveWebSite.X, "[data-testid=\"conversation\"]", "div[data-testid=\"messageEntry\"]")
        refused(LiveWebSite.Instagram, "div:has(> a[href^=\"/direct/t/\"])", "[aria-label=\"Messages\"]")
        refused(LiveWebSite.X, "[data-testid=\"tweetTextarea_0\"]", "div[contenteditable=\"true\"]", "[role=\"textbox\"]")
        allowed(LiveWebSite.LinkedIn, ".msg-conversation-listitem__link:has-text(Sponsored)")
    }

    /** The names the sites themselves use, none of which said "message", "login" or "warning". */
    @Test
    fun chatPostingNotificationsAndDialogsStayUnderTheSitesOwnNames() {
        refused(
            LiveWebSite.X,
            "[data-testid=\"DMDrawer\"]",
            "[data-testid=\"DmScrollerContainer\"]",
            "[data-testid=\"sendDMFromProfile\"]",
            "[data-testid=\"chat-panel\"]",
            "a[href=\"/i/chat\"]",
            "a[href=\"/compose/post\"]",
            "[data-testid=\"tweetButton\"]",
            "[data-testid=\"SideNav_NewTweet_Button\"]",
            "[data-testid=\"FloatingActionButtons_Tweet_Button\"]",
            "a[href=\"/notifications\"]",
            "[data-testid=\"notification\"]",
            "[data-testid=\"confirmationSheetDialog\"]",
            "[data-testid=\"sheetDialog\"]",
            "a[href^=\"/i/flow/\"]",
        )
        refused(
            LiveWebSite.Reddit,
            "reddit-chat",
            "[href^=\"https://chat.reddit.com\"]",
            "notification-item",
            "[slot=\"notifications\"]",
            "rpl-dialog",
            "rpl-modal",
            "faceplate-dialog",
            "faceplate-alert",
            ".bottom-sheet",
            "shreddit-forbidden",
            "auth-flow-manager",
            "shreddit-async-loader[bundlename=\"auth_flow\"]",
            "create-post-entry-point-wrapper",
        )
        refused(
            LiveWebSite.LinkedIn,
            ".authwall",
            ".authentication-outlet",
            ".nt-card",
            "a[href*=\"/notifications/\"]",
            ".share-box",
            ".share-box-feed-entry__wrapper",
            ".artdeco-modal",
            ".artdeco-modal-overlay",
            ".artdeco-global-alert",
        )
        refused(LiveWebSite.Mastodon, ".compose-form", ".media-spoiler", ".status__content__spoiler-link", ".notification")
        refused(
            LiveWebSite.Instagram,
            "[aria-label=\"Direct\"]",
            "[aria-label=\"Notifications\"]",
            "a[href=\"/accounts/activity/\"]",
            "svg[aria-label=\"New post\"]:upward(3)",
        )
    }

    @Test
    fun aDialogGoesOnlyWhenTheRuleNamesTheAdvertInIt() {
        refused(
            LiveWebSite.X,
            "div[role=\"dialog\"][aria-label=\"Delete post?\"]",
            "div:has(> [role=\"dialog\"] .content-box)",
            "[aria-modal=\"true\"] .title-box:upward(4)",
            ".ad-banner, [data-testid=\"sheetDialog\"]",
            "div[role=\"dialog\"]:has-text(Your account)",
        )
        allowed(
            LiveWebSite.X,
            "div[role=\"dialog\"]:has(a[href^=\"https://apps.apple.com/app\"])",
            "div[role=\"dialog\"]:has(.promoted-account)",
            "div[role=\"dialog\"]:has-text(Sponsored)",
            "button.bg-modal:has(> img[src^=\"https://abs.twimg.com/scan-qr\"])",
            // Something inside a dialog is not the dialog.
            "[role=\"dialog\"] .upsell-banner",
        )
        allowed(LiveWebSite.X, "a[href=\"/snapchat-offer\"]", "a[aria-label=\"Directions\"]", ".adm-banner", "[data-author-box=\"1\"]")
    }

    /** `l.instagram.com/?u=https%3A%2F%2Fplay.google.com...` is a link somebody put in their profile. */
    @Test
    fun aLinkToAnAppShopCountsOnlyByHowItBegins() {
        refused(
            LiveWebSite.Instagram,
            ".x1t2pt76 > div.html-div:has(> div[tabindex=\"-1\"] > div.x1iyjqo2 div.xjbqb8w > a[href*=\"play.google.com\"])",
            "div:has(> a[href*=\"apps.apple.com\"])",
        )
        allowed(LiveWebSite.Instagram, "div:has(> a[href^=\"https://play.google.com/\"])")
        allowed(LiveWebSite.X, "a[href^=\"https://m.x.com/\"][href*=\"?launch_app_store=true\"]")
    }

    @Test
    fun thePageAndItsMainColumnStay() {
        refused(
            LiveWebSite.X,
            "main:has(.promoted-account)",
            "#react-root > main[data-testid=\"x-main\"]",
            "div[data-testid=\"primaryColumn\"]",
            "[data-testid=\"primaryColumn\"]:has(a[href*=\"promoted\"])",
            "#layers",
            ".upsell, div[role=\"main\"]",
            "a[href*=\"promoted\"]:upward(main)",
            "a[href*=\"promoted\"]:upward([data-testid=\"primaryColumn\"])",
        )
        refused(LiveWebSite.Reddit, "shreddit-app", "shreddit-feed", "shreddit-app > div.sidebar-grid.pdp", "#AppRouter-main-content")
        refused(LiveWebSite.LinkedIn, ".scaffold-layout__main", "div[data-testid=\"mainFeed\"]", "ol.feed-container")
        // Something inside the column, or an element that holds a link found in it, is not the column.
        allowed(LiveWebSite.X, "[data-testid=\"primaryColumn\"] .promoted-account", "div.upsell:has(main)")
        allowed(LiveWebSite.LinkedIn, "ol.feed-container > li.feed-item:has(> article[data-is-sponsored])")
    }

    @Test
    fun redditsAgeAndCommunityGatesStay() {
        refused(
            LiveWebSite.Reddit,
            ".XPromoBlockingModal",
            "xpromo-new-nsfw-blocking-modal",
            // The spelling the old check missed.
            "#configured-xpromo-blocking_xpromo_nsfw_blocking",
            "[id^=\"xpromo-\"]",
            "shreddit-async-loader[bundlename=\"bottom_bar_xpromo\"]",
            "community-barrier",
            "shreddit-experience-tree",
            "#over18-interstitial",
            ".quarantine-notice",
            ".m-blurred",
            ".v2 > shreddit-async-loader",
            "#nsfw-qr-dialog:contains(Scan this QR code to download the app now)",
        )
        allowed(LiveWebSite.Reddit, "xpromo-top-button", "shreddit-ad-post", "shreddit-async-loader[bundlename=\"comments_ad\"]")
    }

    @Test
    fun everydayClassNamesOnTheirOwnAreRefused() {
        refused(LiveWebSite.LinkedIn, ".overlay", ".promo", "div.modal", ".Banner", ".ad-banner, .overlay")
        allowed(LiveWebSite.LinkedIn, ".ad-banner", ".base-promo", ".promo-bottom-sheet", ".cta-modal.windows-app-upsell")
        allowed(LiveWebSite.X, ".tweet:has(.promo)", ".promotion")
    }

    @Test
    fun selectorsMadeOnlyOfGeneratedNamesOrShapesAreRefused() {
        refused(
            LiveWebSite.Instagram,
            "section._aa41",
            "._aagw:empty",
            "main[role=\"main\"] .APQi1",
            "main ~ nav > div > section.x1rozsjd",
            "div.xeuugli",
            "main ~ div:not([style]) > div[class] > div[style=\"width: 100%;\"]",
            "div[style*=\"opacity\"] > div > div[class]:has(> div[class] > div[style] > div[aria-labelledby] > div[class]:last-child > button)",
        )
        refused(
            LiveWebSite.X,
            "header[role=\"banner\"] > ._3oxnid3o._3f2NsD-H",
            "div[class=\"css-1dbjc4n r-l5o3uw r-97e31f\"]",
            "div[class^=\"css-\"][class*=\" r-\"]",
            "div:not([data-testid=\"tweet\"]) > div",
            "div:not(:has(.promo-box))",
            "div:not(:is(.a-box, :not(.b-box))) > div",
            "[data-testid]",
        )
        allowed(LiveWebSite.Instagram, "div[style=\"max-height: inherit;\"]:has(span:has-text(Paid partnership with ))")
        refused(LiveWebSite.LinkedIn, "[data-view-name]")
        allowed(LiveWebSite.LinkedIn, "div.promo-box:not(:has(.other-box))")
        allowed(LiveWebSite.LinkedIn, "iframe[height=\"250\"][width=\"300\"]", "[data-sponsored-tracking-url]")
        allowed(LiveWebSite.Reddit, ".BannerAd__320x50", "[id^=\"t3\"].promotedlink:upward(.rpBJOHq2PR60pnwJlUyP0 > div)")
        allowed(LiveWebSite.X, ".one-col\\:hidden > .flex > a[href*=\"?launch_app_store=true\"]", "div[role=\"article\"]:has([id\$=\"-promoted\"])")
    }

    @Test
    fun onXAnIconAloneNeverHidesAPostAndPremiumStaysWithCruxsSwitch() {
        refused(
            LiveWebSite.X,
            "article[data-testid=\"tweet\"]:has(path[d\$=\"10H8.996V8h7v7z\"])",
            "aside[role=\"complementary\"]:has(> a[href=\"/i/premium_sign_up\"])",
            "[data-testid\$=\"-impression-pixel\"]",
        )
        allowed(LiveWebSite.X, "div[data-testid=\"UserCell\"]:has(path[d\$=\"10H8.996V8h7v7z\"])")
    }

    @Test
    fun aSelectorIsReadAsTheBrowserReadsIt() {
        assertEquals(listOf(".a:is(.b, .c)", ".d[title=\"x, y\"]"), selectorParts(".a:is(.b, .c), .d[title=\"x, y\"]"))
        assertEquals("li.x:has(> a)", selectorSubject("ol > li.x:has(> a)"))
        assertEquals("a[title=\"x > y\"]", selectorSubject("div > a[title=\"x > y\"]"))
        assertEquals("b", selectorSubject(".one-col\\:hidden+b"))
        assertEquals("div:has-text()", withoutTextArguments("div:has-text(/a (b)|login\\)/)"))
        assertEquals("div:has(p:has-text())", withoutTextArguments("div:has(p:has-text(Promoted))"))
    }
}
