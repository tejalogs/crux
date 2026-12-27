package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AdGuard's three lists: which of their real lines Crux takes, and that each follows a switch. */
class SwitchedListsTest {
    private val adguard = readTestResource("rules/adguard-lines-snapshot.txt").lines()

    private fun parse(
        site: LiveWebSite,
        vararg lines: String,
    ): CommunityRules = parseCommunityRules(lines.asSequence(), site)

    private fun taken(site: LiveWebSite): Map<SiteTweak, List<String>> =
        parseCommunityRules(adguard.asSequence(), site).bySwitch.mapValues { (_, rules) ->
            rules.css + rules.procedural.map { it.base }
        }

    @Test
    fun linkedInGetsAppPromptsAndLearningCourses() {
        assertEquals(
            mapOf(
                SiteTweak.LinkedInAppPrompts to
                    listOf(
                        ".upsell-bottom > .upsell-content:has(> a[href^=\"https://www.linkedinmobileapp.com/?appType=\"])",
                        ".cta-modal.windows-app-upsell",
                        ".promo-bottom-sheet",
                        ".base-promo",
                        ".apptivation-promo",
                        "#smartbanner-wormhole",
                        "div[data-tracking-id=\"get_app_omni_bottom\"]",
                    ),
                SiteTweak.LinkedInSuggested to listOf("div[data-id^=\"urn:li:lyndaCourse:\"]"),
                SiteTweak.LinkedInPromoted to listOf("ol.feed-container > li.feed-item:has(> article[data-is-sponsored])"),
            ),
            taken(LiveWebSite.LinkedIn),
        )
    }

    @Test
    fun instagramGetsOnlyPromptsThatNameAnAppShop() {
        val taken = taken(LiveWebSite.Instagram)
        assertEquals(setOf(SiteTweak.InstagramAppPrompts), taken.keys)
        val prompts = taken.getValue(SiteTweak.InstagramAppPrompts)
        assertEquals(4, prompts.size)
        // The fifth looks for the shop's address anywhere in a link, and finds what people share as well.
        assertTrue(prompts.none { it.contains("[href*=\"play.google.com\"]") })
        assertTrue(prompts.all { Regex("applink\\.instagram|play\\.google|itunes\\.apple|/store/apps").containsMatchIn(it) })
    }

    @Test
    fun xGetsAppPromptsAndUpsellsButNoRuleForAPost() {
        val taken = taken(LiveWebSite.X)
        assertEquals(setOf(SiteTweak.XAppPrompts, SiteTweak.XPremiumGrok), taken.keys)
        assertEquals(
            listOf(
                "div[aria-label=\"Trending\"] > div div:has(>aside[aria-label=\"Subscribe to Premium\"])",
                "div[data-testid=\"profileAnalyticsUpsell\"]",
                "div[data-testid=\"verified_profile_upsell\"]",
            ),
            taken.getValue(SiteTweak.XPremiumGrok),
        )
        val prompts = taken.getValue(SiteTweak.XAppPrompts)
        assertTrue(prompts.toString(), prompts.size == 10)
        assertTrue(prompts.none { it.contains("article") })
        assertTrue(".one-col\\:hidden > .flex > a[href^=\"https://m.x.com/\"][href*=\"?launch_app_store=true\"]" in prompts)
    }

    @Test
    fun redditGetsNothingNearItsGates() {
        val taken = taken(LiveWebSite.Reddit)
        assertEquals(setOf(SiteTweak.RedditNags, SiteTweak.RedditPromoted), taken.keys)
        val all = taken.values.flatten()
        assertTrue(all.none { Regex("xpromo|nsfw|blocking|barrier|blurred", RegexOption.IGNORE_CASE).containsMatchIn(it) })
        assertTrue("advertise-button" in taken.getValue(SiteTweak.RedditPromoted))
        assertTrue("span[data-part=\"get-app-btn\"]" in taken.getValue(SiteTweak.RedditNags))
        assertEquals(8, taken.getValue(SiteTweak.RedditNags).size)
        assertEquals(7, taken.getValue(SiteTweak.RedditPromoted).size)
    }

    @Test
    fun noLineIsTakenForMastodonAndNoneAppliesWithoutItsSwitch() {
        assertTrue(taken(LiveWebSite.Mastodon).isEmpty())
        LiveWebSite.entries.forEach { site ->
            val rules = parseCommunityRules(adguard.asSequence(), site)
            assertTrue("$site", rules.css.isEmpty() && rules.procedural.isEmpty())
            assertTrue("$site", rules.forSwitches(emptySet()).isEmpty)
        }
    }

    @Test
    fun aSuggestionRuleFollowsThePersonsSwitchWhicheverListItIsOn() {
        val rules =
            parse(
                LiveWebSite.LinkedIn,
                "linkedin.com##.ad-banner",
                "linkedin.com##.recommended-people-card",
                "!~ adguard-other-annoyances linkedin.com##div[data-id^=\"urn:li:lyndaCourse:\"]",
            )
        val on = rules.forSwitches(setOf(SiteTweak.LinkedInSuggested))
        assertEquals(listOf(".ad-banner", ".recommended-people-card", "div[data-id^=\"urn:li:lyndaCourse:\"]"), on.css)
        assertTrue(on.bySwitch.isEmpty())
        assertEquals(listOf(".ad-banner"), rules.forSwitches(setOf(SiteTweak.LinkedInPromoted)).css)
    }

    /** A rule finds its box by the heading as often as by a name, and that heading is all that tells. */
    @Test
    fun aSuggestionRuleIsKnownByTheTextItReadsToo() {
        fun switchOf(
            site: LiveWebSite,
            line: String,
        ): Set<SiteTweak>? =
            parse(site, line).let { rules ->
                assertTrue("$line must not always apply", rules.css.isEmpty() && rules.procedural.isEmpty())
                rules.bySwitch.keys.takeIf { it.isNotEmpty() }
            }
        listOf(
            "instagram.com##article:has-text(Suggested for you)",
            "instagram.com##article:has(span:has-text(/^Suggested$/))",
            "instagram.com##div.some-box:has-text(/People\\syou\\smay\\sknow/)",
        ).forEach { assertEquals(it, setOf(SiteTweak.InstagramSuggested), switchOf(LiveWebSite.Instagram, it)) }
        listOf(
            "linkedin.com##.feed-shared-update-v2:has-text(Suggested)",
            "linkedin.com##.feed-shared-update-v2:has-text(/^Suggested|Recommended/)",
        ).forEach { assertEquals(it, setOf(SiteTweak.LinkedInSuggested), switchOf(LiveWebSite.LinkedIn, it)) }
        listOf(
            "x.com##aside[aria-label=\"Who to follow\"]",
            "x.com##aside.side-box:has-text(Who to follow)",
            "x.com##a[href=\"/i/connect_people\"]",
            "!~ adguard-other-annoyances x.com##aside[aria-label=\"Who to follow\"]",
        ).forEach { assertEquals(it, setOf(SiteTweak.XWhoToFollow), switchOf(LiveWebSite.X, it)) }
        assertEquals(setOf(SiteTweak.XDiscoverMore), switchOf(LiveWebSite.X, "x.com##section[aria-labelledby]:has-text(Discover more)"))
        // No switch of the person's is about these, so nobody could bring them back.
        assertNull(switchOf(LiveWebSite.X, "x.com##div[data-testid=\"cellInnerDiv\"]:has-text(Suggested for you)"))
        assertNull(switchOf(LiveWebSite.X, "x.com##[aria-label=\"You might like\"]"))
        assertNull(switchOf(LiveWebSite.Mastodon, "mastodon.social##.follow-suggestions-box"))
    }

    @Test
    fun aLongRowOfAdvertLabelsIsStillAboutAdverts() {
        val rules = parse(LiveWebSite.LinkedIn, "linkedin.com##.feed-shared-update-v2:has-text(/Promoted|Anzeige|Recommended|推荐|Uitgelicht/)")
        assertEquals(1, rules.procedural.size)
        assertTrue(rules.bySwitch.isEmpty())
    }

    @Test
    fun aRuleNoSwitchSpeaksForIsLeftOut() {
        assertTrue(
            parse(
                LiveWebSite.Reddit,
                "!~ adguard-other-annoyances reddit.com##shreddit-async-loader[bundlename=\"feed_announcement\"]",
                "!~ some-later-list reddit.com##.some-banner-thing",
            ).isEmpty,
        )
        // LinkedIn's notices about search and message limits carry the same box as its adverts for Premium.
        assertTrue(parse(LiveWebSite.LinkedIn, "!~ adguard-other-annoyances linkedin.com##.premium-upsell-link").isEmpty)
        // X marks posts of topics the person follows with this link.
        assertTrue(parse(LiveWebSite.X, "!~ adguard-other-annoyances x.com##article:has(a[href^=\"/i/topics\"])").isEmpty)
    }

    @Test
    fun theirExceptionsOnlyReachTheirOwnRules() {
        val rules =
            parse(
                LiveWebSite.LinkedIn,
                "linkedin.com##.ad-banner",
                "!~ adguard-mobile-ads linkedin.com##.phone-ad",
                "!~ adguard-mobile-ads linkedin.com#@#.phone-ad",
                "!~ adguard-mobile-ads linkedin.com#@#.ad-banner",
            )
        assertEquals(CommunityRules(css = listOf(".ad-banner")), rules)
        // Crux's own file, and the main lists, can switch any rule off.
        assertTrue(parse(LiveWebSite.LinkedIn, "!~ adguard-app-banners linkedin.com##.base-promo", "linkedin.com#@#.base-promo").isEmpty)
    }

    @Test
    fun theyNeverRunAScriptAndOnlyAPlainHideStyleCounts() {
        val catalog = ListScriptletsTest.shippedCatalog()
        val line = "!~ adguard-app-banners reddit.com##+js(remove-class, m-blurred, .m-blurred)"
        assertTrue(rulesBySite(listOf(ListLines(listOf(line), trusted = true)), catalog).isEmpty())
        val rules =
            parse(
                LiveWebSite.LinkedIn,
                "!~ adguard-app-banners linkedin.com##.promo-bottom-sheet:style(display: none !important;)",
                "!~ adguard-app-banners linkedin.com##.core-nav:style(margin-top:0px!important;)",
                "!~ adguard-app-banners linkedin.com##.some-thing:style(display: none; color: red)",
            )
        assertEquals(listOf(".promo-bottom-sheet"), rules.forSwitches(setOf(SiteTweak.LinkedInAppPrompts)).css)
    }

    @Test
    fun aBareEndingNamesNoSite() {
        assertTrue(parse(LiveWebSite.X, "!~ adguard-app-banners com,jp##.header__banner[href^=\"https://play.google.com/\"]").isEmpty)
        assertFalse(isForOurSites("com##.header__banner"))
    }

    @Test
    fun theMirrorKeepsTheirLinesAndStillNeedsEnoughOfTheMainOnes() {
        val main = (1..ListMirror.MIN_LINES).map { "x.com##.r$it" }
        val head = listOf("! Crux list mirror", "! Generated-At: 1798156800")
        val marked = listOf("!~ adguard-app-banners linkedin.com##.base-promo", "!~ adguard-app-banners example.com##.base-promo")
        val kept = CommunityListsUpdater.mirrorLines((head + main + marked).asSequence())
        assertEquals(head + main + marked.first(), kept)
        assertTrue(runCatching { CommunityListsUpdater.mirrorLines((head + adguard).asSequence()) }.isFailure)
    }

    @Test
    fun anOlderCruxSeesOnlyComments() {
        // The two tests it puts every line of the mirror through: a rule names a site, and starts no comment.
        val line = Regex("^([^#\\s]*)(#@?\\??#)(.+)$")
        adguard.filter { it.isNotBlank() }.forEach {
            assertNull(it, line.matchEntire(it.trim()))
            assertTrue(it, it.startsWith("!"))
        }
    }
}
