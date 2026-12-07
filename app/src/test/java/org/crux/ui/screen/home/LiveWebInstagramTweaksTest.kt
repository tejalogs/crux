package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Instagram's Suggested carousel, Explore flag and Meta AI rules. */
class LiveWebInstagramTweaksTest {
    private fun script(tweaks: Set<SiteTweak>): String = requireNotNull(buildSiteScript(LiveWebSite.Instagram, tweaks))

    // Suggested for you

    @Test
    fun suggestedCarouselBetweenPostsIsFoundByItsTitleOrSeeAllLink() {
        val js = script(setOf(SiteTweak.InstagramSuggested))
        assertTrue(js.contains("main.querySelectorAll('a[href^=\"/explore/people\"]')"))
        val title = Regex(labelPattern(IG_SUGGESTED_BLOCK_LABELS), RegexOption.IGNORE_CASE)
        listOf("Suggested for you", "Suggested reels", "Suggested Reels").forEach { assertTrue(it, title.containsMatchIn(it)) }
        assertFalse(title.containsMatchIn("Suggested for you based on your activity today"))
        assertFalse("off by default, so the default script has none of it", script(SiteWebSettings.defaultsFor(LiveWebSite.Instagram).tweaks).contains("igSuggestSeen"))
    }

    @Test
    fun suggestedCarouselClimbsOnlyToTheWrapperBesideTheFeedsPosts() {
        val js = script(setOf(SiteTweak.InstagramSuggested))
        assertTrue("never from inside a post, dialog or nav", js.contains("el.closest('article,[role=\"dialog\"],nav,header,form')"))
        assertTrue(
            "climbs while the parent holds no post",
            js.contains("while(box.parentElement&&box.parentElement!==main&&!box.parentElement.querySelector('article'))box=box.parentElement;"),
        )
        assertTrue("only when the parent holds the feed's posts", js.contains("if(!p||hiddenEls.has(box)||!p.querySelector('article'))return;"))
        assertTrue(
            "never a wrapper with a post, field, dialog or main",
            js.contains("if(box.querySelector('article,input,textarea,form,main,nav,[role=\"dialog\"],[role=\"main\"]'))return;"),
        )
        assertTrue("never taller than a screen and a half", js.contains("if(vh&&(box.offsetHeight||0)>vh*1.5)return;"))
        assertTrue("never on the people page, a sign-in page or a Reel", js.contains("if(isImmersive()||isAuthPage()||/^\\/explore\\/people/i.test(location.pathname||''))return;"))
        assertTrue("checked text is cached", js.contains("var seen=keep.igSuggestSeen||(keep.igSuggestSeen=new WeakSet());"))
    }

    // Explore

    @Test
    fun exploreFlagFollowsNavigationAtOnce() {
        val js = script(setOf(SiteTweak.InstagramExplore))
        assertTrue("registered by the tweak", js.contains("if(!keep.igRouteHook)keep.igRouteHook=function(){"))
        assertTrue(
            "called the moment the path changes",
            Regex("igLastPath=location\\.pathname;\\s*igSyncReel\\(\\);\\s*if\\(keep\\.igRouteHook\\)keep\\.igRouteHook\\(\\);").containsMatchIn(js),
        )
        assertTrue("a tap is re-read after Instagram pushes the new path", js.contains("nLater(igAfterTap,0);nLater(igAfterTap,250);"))
        assertTrue(js.contains("window.addEventListener('popstate',igClampReel,{passive:true});"))
        assertTrue("the flag is removed, never set to an off value", js.contains("r.removeAttribute('${EngineMarks.explore}')"))
    }

    @Test
    fun exploreHidesEveryPostAndReelLinkShapeOnlyOnExploreItself() {
        val css = SiteTweak.InstagramExplore.rule.css
        assertEquals(IG_EXPLORE_GRID_CSS, css)
        css.forEach { assertTrue("$it is scoped to the flag", it.startsWith("html[${EngineMarks.explore}=\"1\"] ")) }
        listOf("a[href^=\"/p/\"]", "a[href^=\"/reel/\"]", "main a[href*=\"/p/\"]", "main a[href*=\"/reel/\"]").forEach { shape ->
            assertTrue("missing $shape", css.any { it.endsWith(" $shape") })
        }
        val js = script(setOf(SiteTweak.InstagramExplore))
        assertTrue("only /explore itself, never tags or search", js.contains("/^\\/explore\\/?$/i.test(location.pathname||'')"))
        val off = script(setOf(SiteTweak.InstagramAds))
        assertFalse("the flag's name never reaches a page whose tweak is off", off.contains(EngineMarks.explore))
    }

    // Meta AI

    @Test
    fun metaAiNeverHidesAFieldFormOrSearch() {
        val css = SiteTweak.InstagramAi.rule.css
        css.filter { it.contains("aria-label*=\"Meta AI\"") }.forEach {
            assertTrue("$it must skip fields", it.endsWith(IG_NOT_A_FIELD))
        }
        assertFalse("no bare aria-label rule", css.contains("[aria-label*=\"Meta AI\"]"))
        listOf(
            ":not(input)",
            ":not(textarea)",
            ":not(form)",
            ":not([role=\"search\"])",
            ":not([role=\"searchbox\"])",
            ":not([contenteditable])",
            ":not(:has(input,textarea,form,",
        ).forEach { assertTrue("missing $it", IG_NOT_A_FIELD.contains(it)) }
        assertFalse("one selector, not a list", IG_NOT_A_FIELD.contains("),"))
        val js = script(setOf(SiteTweak.InstagramAi))
        assertTrue(js.contains("[aria-label*=\\\"Meta AI\\\"]:not(input):not(textarea)"))
    }

    @Test
    fun metaAiPromptBarsNeverClimbPastAField() {
        val js = script(setOf(SiteTweak.InstagramAi))
        // bar() stops at any wrapper holding more than one clickable, and a field counts as one.
        assertTrue(js.contains("var clickable='a,button,input,select,textarea,[role=button],[role=search],[role=navigation]';"))
        assertTrue(js.contains("if(d.querySelector('input,form,textarea,"))
    }

    // Hide Reels

    @Test
    fun hideReelsCoversTheNavLinkInEveryShapeAndTheSuggestedReelsStrip() {
        val css = SiteTweak.InstagramReels.rule.css
        assertTrue(css.contains("nav a[href$=\"/reels/\"]"))
        // A profile's own Reels tab (/someone/reels/) is not a nav entry and must stay.
        assertFalse(css.contains("a[href$=\"/reels/\"]"))
        assertTrue(css.contains("a[href=\"/reels/\"]"))
        assertTrue(css.contains("a[aria-label=\"Reels\"]"))
        css.forEach { assertFalse("$it must be one selector", it.contains("),")) }
        val js = script(setOf(SiteTweak.InstagramReels))
        assertTrue("the strip is looked for by its title", js.contains("igSuggestReelsSeen"))
        assertTrue(Regex(labelPattern(IG_SUGGESTED_REELS_LABELS), RegexOption.IGNORE_CASE).containsMatchIn("Suggested reels"))
    }

    @Test
    fun hideReelsLeavesTheSuggestedPeopleCarouselToItsOwnTweak() {
        val js = script(setOf(SiteTweak.InstagramReels))
        assertFalse(js.contains("a[href^=\"/explore/people\"]"))
        assertFalse("people titles stay", js.contains("Suggested for you"))
        val people = igSuggestedBlockJs(IG_SUGGESTED_BLOCK_LABELS, "igSuggestSeen", includePeopleLinks = true)
        assertTrue(people.contains("main.querySelectorAll('a[href^=\"/explore/people\"]')"))
        val reelsOnly = igSuggestedBlockJs(IG_SUGGESTED_REELS_LABELS, "k", includePeopleLinks = false)
        assertTrue(reelsOnly.contains("var found=[];"))
        assertTrue("same safety checks", reelsOnly.contains("if(vh&&(box.offsetHeight||0)>vh*1.5)return;"))
    }

    // Hide video and Reel posts

    @Test
    fun hideVideosIsOptInAndLastInTheEnum() {
        assertFalse(SiteTweak.InstagramHideVideos.defaultOn)
        assertEquals(LiveWebSite.Instagram, SiteTweak.InstagramHideVideos.site)
        val order = SiteTweak.entries.map { it.name }
        assertTrue("appended after XHideVideos", order.indexOf("InstagramHideVideos") > order.indexOf("XHideVideos"))
        assertFalse(SiteTweak.InstagramHideVideos in SiteWebSettings.defaultsFor(LiveWebSite.Instagram).tweaks)
        assertFalse(script(SiteWebSettings.defaultsFor(LiveWebSite.Instagram).tweaks).contains("a[href*=\"/reel/\"]"))
    }

    @Test
    fun hideVideosHidesPostsWithVideoOrReelLinksButNeverOnAnOpenedPostOrReel() {
        val js = script(setOf(SiteTweak.InstagramHideVideos))
        assertTrue(js.contains("a.querySelector('video,a[href*=\"/reel/\"]')"))
        assertTrue("skips an opened post's page", js.contains("postDetailId()!==null"))
        assertTrue("skips the Reels pages", js.contains("isImmersive()"))
        assertTrue(js.contains("reels?"))
        assertTrue("home feed only", js.contains("if((location.pathname||'')!=='/')return;"))
        assertTrue("never a post inside a dialog", js.contains("a.closest('[role=\"dialog\"]')"))
        assertTrue(js.contains("if(hide(a,true))hiddenEls.add(a);"))
        assertTrue("no CSS rule, so an opened post is never matched by a selector", SiteTweak.InstagramHideVideos.rule.css.isEmpty())
    }

    @Test
    fun instagramPostDetailPatternCoversOpenedPostsAndReels() {
        val rx = Regex(IG_POST_DETAIL_PATTERN, RegexOption.IGNORE_CASE)
        listOf("/p/abc/", "/reel/abc/", "/someone/p/abc/", "/someone/reel/abc/").forEach { assertTrue(it, rx.containsMatchIn(it)) }
        listOf("/", "/someone/", "/explore/").forEach { assertFalse(it, rx.containsMatchIn(it)) }
    }
}
