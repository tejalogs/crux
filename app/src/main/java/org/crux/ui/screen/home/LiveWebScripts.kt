package org.crux.ui.screen.home

import java.security.SecureRandom
import java.util.Random

/**
 * Every name the page engine leaves where a site can see it: attributes, window property keys,
 * event types and the console bridge prefix. Each name is drawn on its own from a SecureRandom the
 * first time it is asked for and then kept for the process, so a script built for one tab and the
 * CSS or Kotlin that reads its marks always agree.
 *
 * Nothing links one name to another or to what it is for: no shared token, no hash of a public
 * string a site could recompute, and no fixed layout (lengths and the number of word parts vary).
 * No name contains "cx" or "crux", none starts with 'x' or ends with 'c' (so none spells "cx" next
 * to the text around it), and no two are the same.
 */
internal object PageMarkers {
    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz"
    private const val PART_MIN = 4
    private const val PART_MAX = 8
    private const val PROP_MIN = 6
    private const val PROP_MAX = 12

    private val random = SecureRandom()
    private val names = HashMap<String, String>()
    private val taken = HashSet<String>()

    /** A page attribute for [name], for example `data-qorvel` or `data-tibmo-akrusen`. */
    fun attr(name: String): String = nameFor("attr|$name") { newAttrName(random) }

    /** A window property key, element id or event type for [name]: a plain lowercase identifier. */
    fun prop(name: String): String = nameFor("prop|$name") { newPropName(random) }

    /** Start of every console bridge message, followed by the page's bridge token. */
    val consolePrefix: String = prop("console")

    /**
     * The console message for one bridge [kind]. Kotlin compares a received message only with this,
     * so the page token keeps another page's script from posting it.
     */
    fun bridgeMessage(
        kind: String,
        bridgeToken: String,
    ): String {
        val tail = prop("bridge|$kind")
        return if (bridgeToken.isEmpty()) "$consolePrefix:$tail" else "$consolePrefix:$bridgeToken:$tail"
    }

    /** `data-` and one or two random lowercase parts of 4 to 8 letters, joined by '-'. */
    internal fun newAttrName(random: Random): String {
        val parts = 1 + random.nextInt(2)
        return "data-" + (0 until parts).joinToString("-") { letters(random, PART_MIN, PART_MAX) }
    }

    /** 6 to 12 random lowercase letters. */
    internal fun newPropName(random: Random): String = letters(random, PROP_MIN, PROP_MAX)

    /** True when [name] can be used: it never spells cx or crux, alone or next to other text. */
    internal fun isClean(name: String): Boolean {
        val word = name.removePrefix("data-")
        return !name.contains("cx", ignoreCase = true) &&
            !name.contains("crux", ignoreCase = true) &&
            !word.startsWith("x") &&
            !word.endsWith("c")
    }

    @Synchronized
    private fun nameFor(
        key: String,
        make: () -> String,
    ): String =
        names.getOrPut(key) {
            generateSequence { make() }.first { isClean(it) && it !in taken }.also { taken += it }
        }

    private fun letters(
        random: Random,
        min: Int,
        max: Int,
    ): String {
        val length = min + random.nextInt(max - min + 1)
        return buildString { repeat(length) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }
    }
}

/** The engine's own marks, built once from [PageMarkers] so CSS and JS use the same names. */
internal object EngineMarks {
    /**
     * On html: "1" while the URL is a sign-in, sign-up or recovery page. Set only on a page whose
     * script reads it (some Instagram and Reddit CSS), never on the other sites.
     */
    val auth: String = PageMarkers.attr("auth")

    /** On html (Instagram): "1" on /explore itself. */
    val explore: String = PageMarkers.attr("explore")

    /** On html (Instagram): "1" on a Reel. */
    val reels: String = PageMarkers.attr("reels")

    /** On a row of a re-used list, or a post in one, that a switch hides: "1" folds it away, "2" only blanks it. */
    val row: String = PageMarkers.attr("row")

    /** On a Reddit NSFW gate or overlay the NSFW tweak dismissed. */
    val nsfwDismissed: String = PageMarkers.attr("nsfw-dismissed")

    /** On html (Reddit): "1" while posts are loaded outside any gate. */
    val nsfwContent: String = PageMarkers.attr("nsfw-content")

    /** On a Reddit blurred container the NSFW tweak revealed. */
    val unblurred: String = PageMarkers.attr("unblurred")

    /**
     * Key passed to Symbol.for for the guard that keeps the engine from running twice in a document.
     * It is set only when the script runs after the page loaded (the evaluateJavascript fallback);
     * a document-start script runs once per document and leaves nothing on window.
     */
    val guard: String = PageMarkers.prop("engine")

    /** Event the bookmark script dispatches to ask the engine for the post tapped last. */
    val tapEvent: String = PageMarkers.prop("tap")
}

/**
 * What one tweak hides. Selectors become `display:none` rules and text matches hide an element.
 * [scriptlets] edit the site's own data before the page draws it, with uBlock Origin's code shipped
 * in the app; they never change, add or block a request, so the site sees the same traffic.
 */
internal data class TweakRule(
    /** Selectors hidden with display:none, one rule each so one bad selector cannot drop the rest. */
    val css: List<String> = emptyList(),
    /** Complete CSS rules applied when this tweak is on (for layout or unblur rules other than display:none). */
    val rawCss: List<String> = emptyList(),
    /** Short texts that mark a whole post (or timeline cell) as unwanted, e.g. "Sponsored". */
    val postLabels: List<String> = emptyList(),
    /** Module headings; the module around a matching heading is hidden. */
    val headingLabels: List<String> = emptyList(),
    /** Tabs (role=tab) hidden by their label. */
    val tabLabels: List<String> = emptyList(),
    /** Button or link labels that mean "use the app"; their dialog or banner is hidden. */
    val promptLabels: List<String> = emptyList(),
    /**
     * Upsell button or link labels. Only the button itself is hidden, never its dialog or bar, and
     * never one whose own text, card (up to four levels up) or dialog mentions a limit, payment or billing
     * ([ACCOUNT_NOTICE_PATTERN]), so account warnings keep their explanation and action.
     */
    val buttonLabels: List<String> = emptyList(),
    val js: String = "",
    /**
     * For a list that re-uses its rows ([SiteScriptProfile.rowSelector]): a JavaScript expression over
     * the row element `r`: true when this switch hides that row, 2 when the row goes but keeps its
     * height, or a list of the elements in it that go. It runs again whenever the row changes, and a
     * mark comes off as soon as the answer changes, so a re-used row never stays hidden ([ROW_MARKS_JS]).
     */
    val rowTest: String = "",
    /** Helper functions only this switch's [rowTest] uses, beside the site's own ([SiteScriptProfile.rowJs]). */
    val rowJs: String = "",
    /**
     * Selectors for the site's newer client, hidden and checked just like [css]. Kept apart so that
     * each client's set can be read and tested by itself.
     */
    val nextCss: List<String> = emptyList(),
    /** uBlock Origin scriptlet rules, written as inside `+js(...)`; see [scriptletScript]. */
    val scriptlets: List<String> = emptyList(),
)

/** How the generic engine finds posts and modules on one site. */
internal data class SiteScriptProfile(
    val postSelector: String,
    /** Wrapper hidden instead of the post itself, when the site lists posts inside cells. */
    val cellSelector: String? = null,
    /**
     * Rows of a list that puts another post into the same element as the person scrolls (X's new web
     * client). Such a row is never hidden with inline styles or by label: only a switch's
     * [TweakRule.rowTest] marks it, and the mark is checked again whenever the row changes.
     */
    val rowSelector: String = "",
    /** The posts and other single things inside one such row, each told apart by its own address. */
    val rowUnitSelector: String = "",
    /** Helper functions the site's row tests share. Added only while a switch with a row test is on. */
    val rowJs: String = "",
    /** Nearest ancestors treated as one module when its heading matches. */
    val moduleSelector: String = "section,aside",
    /** The box that holds the posts. It is never taken for one of its own rows, not even while it is still empty. */
    val listSelector: String = "[role=\"feed\"]",
    /** Text inside these is never treated as a label, so a post's own words cannot hide it. */
    val labelExcludeSelector: String = "",
    /** Complete CSS rules always applied (layout fixes, not hiding). */
    val baseRules: List<String> = emptyList(),
    val baseJs: String = "",
    /** Script that runs immediately at document start before anything else. */
    val initJs: String = "",
    /**
     * Regex source (plain syntax, matched case-insensitively against the URL path) for the page of
     * one opened post. On such a page post labels never hide the opened post. When the pattern has a
     * capture group it captures that post's id: the other posts there (replies) are still checked
     * and only the opened one is skipped. Without a group no post on the page is label-checked.
     */
    val postDetailPattern: String = "",
    /** Regex source for the URL paths where [TweakRule.tabLabels] apply; empty means every page. */
    val tabPathPattern: String = "",
    /**
     * Regex source for the URL paths of pages that are about the very things [TweakRule.headingLabels]
     * name, such as LinkedIn's "My network". Whoever opens one asked for it, so it is shown as it is.
     */
    val askedForPathPattern: String = "",
    /**
     * JavaScript boolean expression over the candidate button `b`: true keeps an upsell button
     * ([TweakRule.buttonLabels]) the site uses for something else, such as a creator's own
     * Subscribe button. Re-checked on every scan, since the page around a button can change.
     */
    val upsellKeepJs: String = "false",
)

/**
 * Regex source for sign-in, sign-up, 2FA and account-recovery URL paths on every site. Shared by
 * the page engine's isAuthPage (JavaScript) and LiveWebSessionState (Kotlin), so the two lists
 * cannot drift. Plain syntax only (no lookbehind, no named groups, no backslashes) so the same
 * text is valid in both engines; match it case-insensitively against the URL path.
 */
internal const val AUTH_PATH_PATTERN: String =
    "(^|/)(i/flow|login|signin|sign-in|logout|signup|register|authwall|checkpoint|challenge|" +
        "uas/login|uas/login-submit|uas/request-password-reset|" +
        "accounts/login|accounts/onetap|accounts/password|accounts/emailsignup|accounts/suspended|" +
        "auth_platform|two_step|two_factor|account/access|account/login_verification|" +
        "sign_in|sign_up|sign_out|auth/password|auth/confirmation|oauth/authorize)(/|$)"

/** Attribute names, or type/reason values, that mark a Reddit community-barrier as NSFW. */
internal const val NSFW_BARRIER_ATTR_PATTERN: String = "nsfw|over-?18|over_18|mature"

/**
 * Value of an NSFW-named flag attribute that means "on": present with no value, "true" or "1". A
 * gate that renders `nsfw="false"` or `is-nsfw="0"` is not an NSFW gate.
 */
internal const val NSFW_FLAG_ON_PATTERN: String = "^(|true|1)$"

/** NSFW words in a free-form source or data-testid value; the bare word "mature" is not enough. */
internal const val NSFW_ID_VALUE_PATTERN: String = "nsfw|over-?18|over_18"

/** Barrier kinds that always keep their explanation, even when the value also says nsfw or mature. */
internal const val NON_NSFW_BARRIER_PATTERN: String = "quarantin|private|banned|gated|suspended"

/**
 * Heading or button text on an NSFW community-barrier. Every phrase has a space or "+", which a
 * Reddit community name cannot contain, so a name like r/maturegamers never matches.
 */
internal const val NSFW_BARRIER_TEXT_PATTERN: String = "18[+]|over 18|mature content|adult content"

/**
 * Words that mark an account notice (a limit, payment, billing or subscription warning). An upsell
 * button next to these words is left alone. Plain syntax so it is valid in Kotlin and JavaScript.
 */
internal const val ACCOUNT_NOTICE_PATTERN: String =
    "limit|payment|billing|billed|subscription|invoice|credit|card"

// Instagram: the page is a React app with hashed class names, so selectors use hrefs, roles and
// the visible labels Instagram itself shows ("Sponsored", "Suggested for you").
// Only hide the recommended grid on /explore itself — keep explicit user searches (/explore/tags/, /explore/search/).
// The tweak registers the flag as a route hook: Instagram's init script calls it the moment the path
// changes (tap, back, scroll, touch), so the flag never waits for a debounced scan, and a page whose
// tweak is off never carries the flag's name at all.
private val IG_EXPLORE_FLAG_JS =
    "if(!keep.igRouteHook)keep.igRouteHook=function(){var r=document.documentElement;if(!r)return;" +
        "if(/^\\/explore\\/?${'$'}/i.test(location.pathname||'')){if(r.getAttribute('${EngineMarks.explore}')!=='1')r.setAttribute('${EngineMarks.explore}','1');}" +
        "else if(r.hasAttribute('${EngineMarks.explore}'))r.removeAttribute('${EngineMarks.explore}');};" +
        "keep.igRouteHook();"

/**
 * X's trend rows and trends box, everywhere but Explore: a person opens that page to see them, and
 * with them gone it is blank.
 */
private val X_TREND_CELL = "html:not([${EngineMarks.explore}=\"1\"]) [data-testid=\"trend\"]"
private val X_TREND_BOX = "html:not([${EngineMarks.explore}=\"1\"]) [aria-label*=\"Timeline: Trending\"]"
private val X_EXPLORE_FLAG_JS =
    "(function(){var r=document.documentElement;if(!r)return;" +
        "if(/^\\/explore(\\/|${'$'})/i.test(location.pathname||'')){if(r.getAttribute('${EngineMarks.explore}')!=='1')r.setAttribute('${EngineMarks.explore}','1');}" +
        "else if(r.hasAttribute('${EngineMarks.explore}'))r.removeAttribute('${EngineMarks.explore}');})();"

/** Post and Reel links on Explore, in every shape Instagram uses: /p/, /reel/, /reels/, /username/p/, /username/reel/. */
internal val IG_EXPLORE_GRID_CSS: List<String> =
    listOf(
        "html[${EngineMarks.explore}=\"1\"] a[href^=\"/p/\"]",
        "html[${EngineMarks.explore}=\"1\"] a[href^=\"/reel/\"]",
        "html[${EngineMarks.explore}=\"1\"] main a[href*=\"/p/\"]",
        "html[${EngineMarks.explore}=\"1\"] main a[href*=\"/reel/\"]",
        "html[${EngineMarks.explore}=\"1\"] main a[href^=\"/reels/\"]",
    )

/**
 * One opened Instagram post or reel (/p/abc/, /p/abc/comments/, /user/reel/abc/). No group: no post
 * on that page is label-checked, so a "Sponsored" or "Paid partnership" post the person opened
 * is never blanked under them.
 */
internal const val IG_POST_DETAIL_PATTERN: String = "^/(?:[^/]+/)?(?:p|reel)/[^/]+"

private val INSTAGRAM_PROFILE =
    SiteScriptProfile(
        postSelector = "article",
        rowSelector = INSTAGRAM_POST,
        rowJs = INSTAGRAM_ROW_JS,
        labelExcludeSelector = "h1,textarea,[contenteditable]",
        postDetailPattern = IG_POST_DETAIL_PATTERN,
        baseRules =
            listOf(
                "html,body{overflow-x:clip!important;max-width:100%!important;overscroll-behavior-x:none!important;-webkit-tap-highlight-color:transparent!important}",
                "html,body,button,a,[role=\"button\"],input,textarea{touch-action:manipulation!important}",
                // Lock Reels to vertical panning so tapping an expanded Reel caption and swiping up
                // never shifts the viewport left into blank horizontal overflow space.
                "html[${EngineMarks.reels}=\"1\"],html[${EngineMarks.reels}=\"1\"] body{overflow-x:clip!important;max-width:100vw!important;touch-action:pan-y!important;overscroll-behavior-x:none!important}",
                "html[${EngineMarks.reels}=\"1\"] [id^=\"mount_0_0\"]{overflow-x:clip!important;max-width:100vw!important;touch-action:pan-y!important}",
                "html[${EngineMarks.reels}=\"1\"] main,html[${EngineMarks.reels}=\"1\"] section,html[${EngineMarks.reels}=\"1\"] article,html[${EngineMarks.reels}=\"1\"] button,html[${EngineMarks.reels}=\"1\"] a,html[${EngineMarks.reels}=\"1\"] [role=\"button\"]{max-width:100vw!important;touch-action:pan-y!important}",
                "html[${EngineMarks.reels}=\"1\"] main,html[${EngineMarks.reels}=\"1\"] section,html[${EngineMarks.reels}=\"1\"] article,html[${EngineMarks.reels}=\"1\"] [role=\"presentation\"]:not(:has(ul)),html[${EngineMarks.reels}=\"1\"] [role=\"dialog\"]{overflow-x:clip!important;max-width:100vw!important}",
                "html[${EngineMarks.reels}=\"1\"] span[dir=\"auto\"],html[${EngineMarks.reels}=\"1\"] h1,html[${EngineMarks.reels}=\"1\"] p{overflow-wrap:anywhere!important;max-width:100%!important}",
                "div._aagw{pointer-events:none!important}",
                "img{-webkit-user-select:auto!important;user-select:auto!important;pointer-events:auto!important}",
                "html,body{-webkit-font-smoothing:antialiased!important;-moz-osx-font-smoothing:grayscale!important}",
            ),
        // Runs once per document inside the engine, so its state lives in the engine's closure.
        initJs =
            """
            var igIsReel=function(){return /^\/reels?(\/|${'$'})|^\/[^\/]+\/reel(\/|${'$'})/i.test(location.pathname||'')};
            var igSyncReel=function(){
              var on=igIsReel();
              var flag=on?'1':null;
              if(document.documentElement&&document.documentElement.getAttribute('${EngineMarks.reels}')!==flag){
                if(flag)document.documentElement.setAttribute('${EngineMarks.reels}',flag);
                else document.documentElement.removeAttribute('${EngineMarks.reels}');
              }
              if(on&&(window.scrollX||0)!==0){
                var se=document.scrollingElement||document.documentElement;
                if(se)se.scrollLeft=0;
                if(document.body)document.body.scrollLeft=0;
                try{window.scrollTo(0,window.scrollY||0);}catch(e){}
              }
            };
            igSyncReel();
            var igLastPath='';
            var igClampReel=function(ev){
              if(location.pathname!==igLastPath){
                igLastPath=location.pathname;
                igSyncReel();
                if(keep.igRouteHook)keep.igRouteHook();
              }else if(igIsReel()){
                igSyncReel();
              }
              if(!igIsReel())return;
              var t=ev&&ev.target;
              if(t&&t.nodeType===1&&t!==document.documentElement&&t!==document.body&&(t.scrollLeft||0)>0){
                // Never a dialog, a row of tabs or pictures side by side, which move sideways on purpose.
                if(!t.closest||!(t.closest('[role="dialog"],[role="tablist"],ul')||t.querySelector(':scope > ul,:scope > div > ul'))){
                  t.scrollLeft=0;
                }
              }
            };
            window.addEventListener('scroll',igClampReel,{capture:true,passive:true});
            window.addEventListener('touchstart',igClampReel,{capture:true,passive:true});
            window.addEventListener('touchend',igClampReel,{capture:true,passive:true});
            // A tap is seen before Instagram pushes the new path, so the path is read again just after.
            var igAfterTap=function(){igClampReel(null)};
            window.addEventListener('click',function(ev){igClampReel(ev);nLater(igAfterTap,0);nLater(igAfterTap,250);},{capture:true,passive:true});
            window.addEventListener('popstate',igClampReel,{passive:true});
            window.addEventListener('hashchange',igClampReel,{passive:true});
            """.trimIndent(),
        baseJs = "if(igSyncReel)igSyncReel();\n$INSTAGRAM_STEP_ASIDE_JS",
    )

/**
 * One post in LinkedIn's signed-in mobile feed. That markup uses hashed class names; the stable
 * handles are the list item role and its componentkey ("update-card-focus-..."), inside
 * div[role=list][data-testid="mainFeed"].
 */
internal const val LINKEDIN_MOBILE_POST_SELECTOR: String = "div[role=\"listitem\"][componentkey^=\"update-card\"]"

/** An element whose view tracking scope LinkedIn marks "sponsored" (its transporterKeys), in any language. */
internal const val LINKEDIN_SPONSORED_SCOPE: String = "[data-view-tracking-scope*='transporterKeys\":[\"sponsored\"]']"

/** The post's own words in LinkedIn's signed-in mobile feed; never read as a label. */
internal const val LINKEDIN_MOBILE_POST_TEXT_SELECTOR: String = "[data-testid=\"expandable-text-box\"]"

private val LINKEDIN_PROFILE =
    SiteScriptProfile(
        // The desktop and guest selectors stay for the pages that still render them.
        postSelector =
            "div.feed-shared-update-v2,div[data-id*=\"activity\"],div[data-urn*=\"activity\"],article,$LINKEDIN_MOBILE_POST_SELECTOR",
        moduleSelector = "aside,div.feed-shared-news-module,div.feed-shared-update-v2,$LINKEDIN_MOBILE_POST_SELECTOR",
        listSelector = "[role=\"feed\"],[data-testid=\"mainFeed\"],.feeds,#feed-container,.scaffold-finite-scroll__content",
        askedForPathPattern = "^/(mynetwork|jobs|games|news)(/|$)",
        labelExcludeSelector =
            ".update-components-text,.feed-shared-text,[data-test-id=\"main-feed-activity-card__commentary\"],$LINKEDIN_MOBILE_POST_TEXT_SELECTOR",
        baseRules =
            listOf(
                "html,body{overflow-x:clip!important;max-width:100%!important;overscroll-behavior-x:none!important;-webkit-tap-highlight-color:transparent!important}",
                "html,body,button,a,[role=\"button\"],input,textarea{touch-action:manipulation!important}",
                "html,body{-webkit-font-smoothing:antialiased!important;-moz-osx-font-smoothing:grayscale!important}",
                "div.feed-shared-update-v2:active{background-color:rgba(128,128,128,0.04)!important}",
                "$LINKEDIN_MOBILE_POST_SELECTOR:active{background-color:rgba(128,128,128,0.04)!important}",
            ),
        // A submitted sign-in form is remembered for the rest of the document in the engine's closure.
        initJs = "var liSubmitted=false;document.addEventListener('submit',function(){liSubmitted=true},true);",
        baseJs =
            """
            if(!liSubmitted&&/^\/(uas\/)?login/.test(location.pathname)){
              document.querySelectorAll('[role="alert"],.artdeco-toast-item,#artdeco-global-alert-container,.toast,div,section').forEach(function(el){
                if(el.children.length>3||el.querySelector('input,form,main'))return;
                var h=el.clientHeight||0;
                if(h>160)return;
                var txt=(el.textContent||'').replace(/\s+/g,' ').trim();
                if(/^An unexpected error has occurred\.\s*Please try again\b/i.test(txt)){
                  el.style.setProperty('display','none','important');
                }
              });
            }
            """.trimIndent(),
    )

/**
 * Parts of an X post whose words are never read as a label: the post's text, the links of its
 * author line (display name, handle, time), and its media, cards and polls. A video pre-roll inside
 * an organic post carries its own small "Ad" badge in the player, which must never hide the post
 * around it. The author line itself is not excluded, only its links: X may put the "Ad" label in
 * that line, and a person's name is always a link there, so a name like "Ad" is never read. The last
 * part is the same for X's new client ([X_NEXT_TEXT]).
 */
internal const val X_LABEL_EXCLUDE_SELECTOR: String =
    "[data-testid=\"tweetText\"],[data-testid=\"User-Name\"] a,[data-testid=\"videoPlayer\"],[data-testid=\"videoComponent\"]," +
        "[data-testid=\"tweetPhoto\"],[data-testid=\"card.wrapper\"],[data-testid=\"cardPoll\"],$X_NEXT_TEXT"

/**
 * The end of an X post path: the post itself or its photo or video viewer, never the lists hung
 * off it (/retweets, /likes, /quotes, /retweets/with_comments), whose rows are their content.
 */
private const val X_POST_PATH_END: String = "(?:/(?:photo|video)/[0-9]+)?/?$"

/** One opened X post (/user/status/123, /i/web/status/123); the group captures the post's id. */
internal const val X_POST_DETAIL_PATTERN: String = "^/(?:i/web|[^/]+)/status/([0-9]+)$X_POST_PATH_END"

/**
 * X timelines where a module's rows follow its heading as sibling cells and are never what the
 * person came for: home and a post's page. Never followers, following, search or connect pages,
 * where account rows are the content.
 */
internal const val X_MODULE_WALK_PATTERN: String = "^/home/?$|^/(?:i/web|[^/]+)/status/[0-9]+$X_POST_PATH_END"

/** X's tab labels are hidden only on the home timeline (never Explore's own "For You"). */
internal const val X_TAB_PATH_PATTERN: String = "^/home/?$"

/**
 * Upsell buttons X uses for something else stay: anything inside a post, anything on a creator
 * subscriptions page, and on a profile page any "Subscribe" outside the menu that is not a link
 * to Premium itself (a creator's own Subscribe button). X's new client marks no page as a profile, but
 * its own Subscribe button always is such a link, so there the link decides on every page.
 */
private const val X_UPSELL_KEEP_JS =
    "b.closest('article')||/(^|\\/)creator-subscriptions(\\/|$)|^\\/i\\/(monetization|subscriptions)(\\/|$)/i.test(location.pathname||'')||" +
        "(!!(document.querySelector('[data-testid=\"UserName\"]')||document.querySelector('[data-app-frame]'))&&!b.closest('nav,[role=\"navigation\"]')&&" +
        "!/\\/i\\/premium|premium_sign_up|\\/i\\/verified/i.test(b.getAttribute('href')||''))"

/**
 * When a reply is opened on its own page, X scrolls the reply to the top and leaves the post it
 * answers just above the screen, so it looks as if there were none. Once per opened post, while the
 * reply still sits where X put it (the person has not scrolled yet), this scrolls back up just far
 * enough to show the post right above it under X's top bar. Display only: it never taps anything.
 */
internal const val X_SHOW_PARENT_JS: String =
    """
    try{
      var xpId=postDetailId();
      if(xpId&&keep.xParentFor!==location.pathname){
        var xpOpen=document.querySelector('article[tabindex="-1"]');
        var xpCell=xpOpen&&xpOpen.closest('div[data-testid="cellInnerDiv"]');
        if(xpCell){
          keep.xParentFor=location.pathname;
          var xpPrev=xpCell.previousElementSibling;
          while(xpPrev&&xpPrev.getBoundingClientRect().height<2)xpPrev=xpPrev.previousElementSibling;
          var xpBar=document.querySelector('[data-testid="TopNavBar"]')||document.querySelector('header[role="banner"]');
          var xpTop=xpBar?Math.max(0,Math.round(xpBar.getBoundingClientRect().bottom)):53;
          var xpOpenTop=xpCell.getBoundingClientRect().top;
          var xpPr=xpPrev&&xpPrev.querySelector('article')?xpPrev.getBoundingClientRect():null;
          if(touchedPath!==(location.pathname||'')&&xpPr&&xpOpenTop>=xpTop-8&&xpOpenTop<=xpTop+160&&xpPr.top<xpTop){
            window.scrollBy(0,Math.round(xpPr.top-xpTop));
          }
        }
      }
    }catch(e){}
    """

private val X_PROFILE =
    SiteScriptProfile(
        // The older client's post, then the one of the client X has been moving people to (LiveWebXNext.kt).
        postSelector = "article[data-testid=\"tweet\"],$X_NEXT_POST",
        cellSelector = "div[data-testid=\"cellInnerDiv\"]",
        rowSelector = X_NEXT_ROW,
        rowUnitSelector = X_NEXT_UNIT,
        rowJs = X_NEXT_SHARED_JS,
        moduleSelector = "div[data-testid=\"cellInnerDiv\"],aside,section",
        labelExcludeSelector = X_LABEL_EXCLUDE_SELECTOR,
        postDetailPattern = X_POST_DETAIL_PATTERN,
        tabPathPattern = X_TAB_PATH_PATTERN,
        upsellKeepJs = X_UPSELL_KEEP_JS,
        baseRules =
            listOf(
                "html,body{overflow-x:clip!important;max-width:100%!important;overscroll-behavior-x:none!important;overflow-anchor:none!important}",
                "html,body,button,a,[role=\"button\"],input,textarea{touch-action:manipulation!important;-webkit-tap-highlight-color:transparent!important}",
                "html,body{-webkit-font-smoothing:antialiased!important;-moz-osx-font-smoothing:grayscale!important}",
            ),
    )

/**
 * Reddit's app nags and in-post NSFW prompts: never a modal the person has to answer. The generic
 * "View in Reddit App" sheet is a plain div (id xpromo-bottom-sheet, class rpl-bottom-sheet,
 * display:contents), not the xpromo-bottom-sheet element.
 */
internal val REDDIT_NAG_SHEET_SELECTOR: String =
    "#xpromo-bottom-sheet,[id=\"xpromo-bottom-sheet\"],xpromo-bottom-sheet,xpromo-app-selector,xpromo-nsfw-blocking-container,[${EngineMarks.nsfwDismissed}]"

/** Links that open the Reddit app (AppsFlyer onelink or Branch app.link). */
internal const val REDDIT_APP_LINK_SELECTOR: String = "a[href*=\"onelink.me\"],a[href*=\"app.link\"]"

/**
 * A bottom sheet that asks for input (sign-in, account, report) is never an app nag, even when it
 * also offers the app.
 */
internal const val REDDIT_SHEET_FORM_SELECTOR: String = "input,form,faceplate-text-input,[type=\"password\"]"

/** A bottom sheet with no input in it: only such a sheet may be hidden as an app nag. */
internal const val REDDIT_APP_SHEET_GUARD: String =
    ".rpl-bottom-sheet:not(:has(input)):not(:has(form)):not(:has(faceplate-text-input))"

/** Attribute the Reddit script sets on html while no genuine modal is open; CSS then lets body scroll. */
internal val REDDIT_SCROLL_FREE_ATTR: String = PageMarkers.attr("scroll-free")

/** Attribute on a post's media box whose NSFW embed Reddit withheld; the empty box is collapsed. */
internal val REDDIT_NSFW_EMPTY_ATTR: String = PageMarkers.attr("nsfw-empty")

/**
 * How long a gated NSFW media box may stay empty before it counts as withheld, so a player that is
 * still loading is not collapsed.
 */
internal const val REDDIT_NSFW_EMPTY_GRACE_MS: Int = 2500

/**
 * JS expression: true while a Reddit dialog the person still has to answer is open, so page scroll
 * and inert are left as Reddit set them. Reddit's NSFW gate and quarantine notice (#blocking-modal,
 * #nsfw-qr-dialog) count while they are visible; only one the NSFW tweak dismissed
 * ([EngineMarks.nsfwDismissed]) does not, so with the tweak off the page behind the gate never scrolls free.
 * Alert dialogs, aria-modal elements, faceplate-dialog and any other visible rpl-bottom-sheet (share,
 * sort, report, sign-in) are genuine. App nags are not: the generic "View in Reddit App" sheet
 * (#xpromo-bottom-sheet, or an rpl-bottom-sheet that links to the app and asks for no input), the
 * in-post NSFW media prompt and anything inside a gate the tweak dismissed, also when the dialog
 * sits in one of their shadow roots.
 */
internal val REDDIT_OPEN_OVERLAY_JS: String =
    "(function(){" +
        "var nag=function(n){while(n){if(n.closest){if(n.closest('$REDDIT_NAG_SHEET_SELECTOR'))return true;" +
        "var b=n.closest('.rpl-bottom-sheet');if(b&&b.querySelector('$REDDIT_APP_LINK_SELECTOR')&&!b.querySelector('$REDDIT_SHEET_FORM_SELECTOR'))return true;}" +
        "var r=n.getRootNode&&n.getRootNode();n=r&&r.host;}return false;};" +
        // display:contents has no box of its own: its light or shadow children show whether it is up.
        "var vis=function(e){if(e.getClientRects().length)return true;" +
        "try{if(getComputedStyle(e).display!=='contents')return false;}catch(x){return false;}" +
        "var k=[].slice.call(e.children).concat(e.shadowRoot?[].slice.call(e.shadowRoot.children):[]);" +
        "for(var j=0;j<k.length;j++){if(k[j].getClientRects().length)return true;}return false;};" +
        "var o=document.querySelectorAll('[role=\"dialog\"]:not([${EngineMarks.nsfwDismissed}]),[role=\"alertdialog\"]:not([${EngineMarks.nsfwDismissed}]),[aria-modal=\"true\"]:not([${EngineMarks.nsfwDismissed}]),dialog[open]:not([${EngineMarks.nsfwDismissed}]),faceplate-dialog:not([${EngineMarks.nsfwDismissed}]),faceplate-modal[open]:not([${EngineMarks.nsfwDismissed}]),#blocking-modal:not([${EngineMarks.nsfwDismissed}]),#nsfw-qr-dialog:not([${EngineMarks.nsfwDismissed}]),.rpl-bottom-sheet:not([${EngineMarks.nsfwDismissed}]),reddit-search-large[open],reddit-search-large:focus-within');" +
        "for(var i=0;i<o.length;i++){var e=o[i];" +
        "if(hiddenEls.has(e)||nag(e))continue;" +
        // An open search counts as it is; any other candidate only while it is on screen and not
        // inside a gate the NSFW tweak dismissed.
        "if(e.tagName!=='REDDIT-SEARCH-LARGE'&&(!vis(e)||(e.closest&&e.closest('[${EngineMarks.nsfwDismissed}]'))))continue;" +
        "return true;}" +
        "return false;})()"

/**
 * Reddit withholds the player of an NSFW post on mobile web unless the signed-in account has its
 * own "Show mature content" setting on; xpromo-nsfw-blocking-container then wraps an empty embed and
 * an app prompt. Display only: the empty media box is collapsed, never the gate host itself, and the
 * app is told once per URL so it can explain the setting. Nothing is rendered in the embed's place.
 */
private val REDDIT_NSFW_MEDIA_JS =
    """
    if(hasShadowDom){
      var qSized=function(e){var r=e.getBoundingClientRect();return r.width>2&&r.height>2;};
      // Media that is really there: a sized iframe, video or image (a 1x1 pixel or a hidden poster
      // is not). Nothing in a box this script collapsed has a size, so there only a loaded player
      // counts: an iframe with a real src, or a video with frames.
      var qIsMedia=function(e,collapsed){
        var t=e.tagName;
        if(t==='IFRAME'){var src=e.getAttribute('src')||'';return collapsed?(!!src&&!/^about:/i.test(src)):qSized(e);}
        if(t==='VIDEO')return (e.videoWidth||0)>2||(!collapsed&&qSized(e));
        if(t==='IMG')return !collapsed&&qSized(e)&&!(e.complete&&(e.naturalWidth||0)<=2);
        if(t==='SHREDDIT-PLAYER-2'||t==='SHREDDIT-PLAYER'||t==='GALLERY-CAROUSEL'||t==='SHREDDIT-EMBED'){
          return !!(e.getAttribute('src')||e.getAttribute('packaged-media-json')||(!collapsed&&qSized(e)));
        }
        return false;
      };
      // Media inside the gate's default slot, or in a component's shadow root. Light children
      // assigned to a named slot (the view-in-app button) are not media.
      var qDeepMedia=function(root,d,collapsed){
        var all=root.querySelectorAll('*');
        for(var i=0;i<all.length;i++){
          var e=all[i];
          if(d===0){var s=e.closest('[slot]');if(s&&s!==root&&root.contains(s)&&s.getAttribute('slot'))continue;}
          if(qIsMedia(e,collapsed))return true;
          if(e.shadowRoot&&d<3&&qDeepMedia(e.shadowRoot,d+1,collapsed))return true;
        }
        return false;
      };
      // Reddit reuses the container for posts it lets through; it gates one only while its shadow
      // prompt is up. The class is read, not the computed display: with the NSFW tweak on, the
      // engine hides the prompt itself.
      var qGatedNow=function(c){
        var p=c.shadowRoot?c.shadowRoot.querySelectorAll('.prompt'):[];
        for(var i=0;i<p.length;i++){if(!p[i].classList.contains('hidden'))return true;}
        return false;
      };
      var qInView=function(el){
        var r=el.getBoundingClientRect(),vh=window.innerHeight||document.documentElement.clientHeight||0;
        return r.height>0&&r.bottom>0&&r.top<vh;
      };
      // The box to collapse: the post's media container, or else the nearest wrapper that holds only
      // the media. Never the gate host itself, and never anything holding the post or its text.
      var qMediaBox=function(c){
        var box=c.closest('[slot="post-media-container"]');
        if(box)return box;
        var w=c.closest('div[id${'$'}="-aspect-ratio"],shreddit-aspect-ratio')||c.parentElement;
        if(!w||w===document.body||w===document.documentElement)return null;
        if(w.matches('shreddit-post,article,[slot="text-body"],[slot="title"]'))return null;
        if(w.querySelector('shreddit-post,[slot="text-body"],[slot="title"],shreddit-post-text-body'))return null;
        return w;
      };
      var qSeen=keep.nsfwSeen||(keep.nsfwSeen=new WeakMap());
      var qHealed=keep.nsfwHealed||(keep.nsfwHealed=new WeakSet());
      var qNow=Date.now(),qCollapsed=false,qWait=false,qOff=false;
      document.querySelectorAll('xpromo-nsfw-blocking-container').forEach(function(c){
        var box=qMediaBox(c);
        var was=!!(box&&box.hasAttribute('$REDDIT_NSFW_EMPTY_ATTR'));
        var gated=qGatedNow(c);
        if(!gated||qDeepMedia(c,0,was)){
          // Reddit let the media through, or the player showed up: the box comes back, and one that
          // came back with a player is never collapsed again.
          if(was){box.removeAttribute('$REDDIT_NSFW_EMPTY_ATTR');if(gated)qHealed.add(c);}
          qSeen.delete(c);
          return;
        }
        if(!box||qHealed.has(c))return;
        if(was){qCollapsed=true;return;}
        // The grace period starts only once the box is on screen, so a player that loads on view
        // gets its chance.
        var first=qSeen.get(c);
        if(first===undefined){
          if(!qInView(box)){qOff=true;return;}
          first=qNow;qSeen.set(c,first);
        }
        if(qNow-first<$REDDIT_NSFW_EMPTY_GRACE_MS){qWait=true;return;}
        box.setAttribute('$REDDIT_NSFW_EMPTY_ATTR','1');
        qCollapsed=true;
      });
      if(qWait&&!keep.nsfwRecheck){
        keep.nsfwRecheck=nLater(function(){keep.nsfwRecheck=0;schedule();},${REDDIT_NSFW_EMPTY_GRACE_MS + 100});
      }
      if(qOff&&!keep.nsfwScrollHook){
        keep.nsfwScrollHook=1;
        try{nListen('scroll',function(){schedule();},{capture:true,passive:true});}catch(e){}
      }
      if(qCollapsed&&keep.nsfwNoteUrl!==location.href){
        keep.nsfwNoteUrl=location.href;
        nPost(nSay.nsfw);
      }
    }
    """.trimIndent()

private val REDDIT_PROFILE =
    SiteScriptProfile(
        postSelector = "shreddit-post,[data-testid=\"ad-post\"],[data-adclicklocation]",
        // A comments page is never label-checked at all, as before.
        postDetailPattern = "/comments/",
        baseRules =
            listOf(
                // Keep document root scrolling on Chromium's compositor thread; setting overflow-y:auto
                // on both html and body creates nested scroll containers and lags Reddit feed scrolling.
                "html{overflow-x:clip!important;overscroll-behavior-x:none!important;-webkit-tap-highlight-color:transparent!important}",
                "html,body,button,a,[role=\"button\"]{touch-action:manipulation!important}",
                "shreddit-post{-webkit-tap-highlight-color:transparent!important}",
                "[slot=\"post-media-container\"] .relative{height:100%!important}",
                // Reddit locks body (rpl-scroll-lock) for its app sheet and NSFW prompt too; while no
                // genuine modal is open the script sets the flag and the page keeps scrolling.
                "html[$REDDIT_SCROLL_FREE_ATTR=\"1\"] body.rpl-scroll-lock{overflow:visible!important}",
                // A media box whose NSFW player Reddit withheld shows nothing but an app prompt.
                "[slot=\"post-media-container\"][$REDDIT_NSFW_EMPTY_ATTR]{display:none!important}",
                // A post without a media container collapses the wrapper around its gate; the gate host
                // itself is never hidden.
                "[$REDDIT_NSFW_EMPTY_ATTR]:not(xpromo-nsfw-blocking-container){display:none!important}",
            ),
        initJs =
            """
            // Reddit's search moves the caret back to 0 after a keystroke, sometimes late (its
            // debounced typeahead re-renders) and sometimes by swapping in a new <input>, so the
            // next letter lands in front ("abc" reads "cba"). The guard works by value, not by
            // element or timing: it remembers the text and caret after each edit, and when the
            // focused field still holds that text but the caret sits at 0, it puts the caret back.
            // It never moves a caret while the keyboard is composing, and a tap, a click or a
            // cursor key in the last moment counts as the person moving the caret on purpose.
            var rsMem=null,rsPre=null,rsComposing=false,rsCompStart=-1,rsTouchAt=0,rsInputAt=0,rsLoopOn=false;
            var rsWatched=new WeakSet();
            var rsNow=function(){return Date.now()};
            var rsDeep=function(){
              var a=document.activeElement;
              while(a&&a.shadowRoot&&a.shadowRoot.activeElement){a=a.shadowRoot.activeElement;}
              return a;
            };
            var rsIsField=function(el){
              if(!el||el.tagName!=='INPUT')return false;
              var t=String(el.type||'text').toLowerCase();
              return t==='text'||t==='search';
            };
            var rsField=function(ev){
              var path=ev&&ev.composedPath?ev.composedPath():null;
              var el=(path&&path[0])||(ev&&ev.target);
              if(rsIsField(el))return el;
              el=rsDeep();
              return rsIsField(el)?el:null;
            };
            var rsRemember=function(el){
              if(!el||typeof el.selectionStart!=='number')return;
              rsMem={val:el.value||'',pos:el.selectionStart,fromEdit:true};
            };
            // mode: '' (within 5 s of the last edit), 'backstop' (the next key, caret well along),
            // 'fresh' (a node that just appeared with the same text: the person cannot have put the
            // caret there, so no time limit). A caret the person has moved since the edit (a handle
            // drag or the keyboard's cursor control passes through other positions first) is left.
            var rsRepair=function(el,mode){
              if(!el||!rsMem||rsComposing||!rsMem.fromEdit)return false;
              var now=rsNow();
              if(now-rsTouchAt<400)return false;
              var recent=now-rsInputAt<5000;
              if(!recent&&mode!=='fresh'&&!(mode==='backstop'&&rsMem.pos>1))return false;
              // From 1, a move to 0 looks the same as Reddit's reset; after a second it is the
              // person's (one step of the keyboard's cursor control or a handle drag).
              if(rsMem.pos===1&&mode!=='fresh'&&now-rsInputAt>=1000)return false;
              var v=el.value||'';
              if(v!==rsMem.val||rsMem.pos<=0||rsMem.pos>v.length)return false;
              if(el.selectionStart!==0||el.selectionEnd!==0)return false;
              try{el.setSelectionRange(rsMem.pos,rsMem.pos);}catch(e){return false;}
              return true;
            };
            var rsCheckActive=function(){var el=rsDeep();if(rsIsField(el))rsRepair(el,'');};
            var rsLoop=function(){
              if(rsLoopOn)return;
              rsLoopOn=true;
              var tick=function(){
                rsCheckActive();
                if(rsNow()-rsInputAt<2500){nFrame(tick);}else{rsLoopOn=false;}
              };
              nFrame(tick);
            };
            var rsWatch=function(el){
              if(!el||rsWatched.has(el))return false;
              rsWatched.add(el);
              // selectionchange inside a shadow root is fired on the input, not on document.
              el.addEventListener('selectionchange',function(){
                if(rsComposing||el!==rsDeep())return;
                if(rsRepair(el,''))return;
                var v=el.value||'';
                if(rsMem&&v===rsMem.val&&typeof el.selectionStart==='number'&&el.selectionStart>0&&el.selectionStart!==rsMem.pos){
                  rsMem.pos=el.selectionStart;rsMem.fromEdit=false;
                }else if(rsNow()-rsTouchAt<400){rsRemember(el);if(rsMem)rsMem.fromEdit=false;}
              });
              return true;
            };
            var rsTouched=function(){
              rsTouchAt=rsNow();
              nLater(function(){var el=rsDeep();if(rsIsField(el)&&!rsComposing){rsRemember(el);if(rsMem)rsMem.fromEdit=false;}},60);
            };
            document.addEventListener('touchstart',rsTouched,{capture:true,passive:true});
            document.addEventListener('touchend',rsTouched,{capture:true,passive:true});
            document.addEventListener('click',rsTouched,true);
            document.addEventListener('keydown',function(ev){
              var k=ev.key;
              if(k==='ArrowLeft'||k==='ArrowRight'||k==='ArrowUp'||k==='ArrowDown'||k==='Home'||k==='End')rsTouched();
            },true);
            document.addEventListener('focusin',function(ev){
              nLater(function(){
                var el=rsDeep();
                if(!rsIsField(el))return;
                rsRepair(el,rsWatch(el)?'fresh':'');
              },0);
            },true);
            document.addEventListener('selectionchange',function(){if(rsLoopOn&&!rsComposing)rsCheckActive();},true);
            document.addEventListener('compositionstart',function(ev){
              var el=rsField(ev);
              // compositionstart comes before the word goes in at the caret, so a reset is undone
              // here (the backstop) and the word starts where the person was typing.
              if(el&&!rsComposing){rsWatch(el);rsRepair(el,'backstop');}
              rsCompStart=el&&typeof el.selectionStart==='number'?el.selectionStart:-1;
              rsComposing=true;
            },true);
            document.addEventListener('compositionend',function(ev){
              rsComposing=false;
              var el=rsField(ev);
              if(!el)return;
              var start=rsCompStart,data=typeof ev.data==='string'?ev.data:'';
              rsCompStart=-1;
              nLater(function(){
                if(rsComposing)return;
                var v=el.value||'';
                // A reset during the word left the caret at 0: it goes back to the caret the word
                // last had (the composing input recorded it), else after the composed word when the
                // word went in further along. A cancelled word changes nothing.
                var memAt=rsMem&&rsMem.fromEdit&&rsMem.val===v&&rsMem.pos>0?rsMem.pos:-1;
                if(el===rsDeep()&&(memAt>0||(start>0&&data.length>0))&&el.selectionStart===0&&el.selectionEnd===0&&rsNow()-rsTouchAt>=400){
                  var at=memAt>0?memAt:Math.min(start+data.length,v.length);
                  try{el.setSelectionRange(at,at);}catch(e){}
                }
                rsRemember(el);
                rsInputAt=rsNow();
                rsLoop();
              },0);
            },true);
            document.addEventListener('beforeinput',function(ev){
              var el=rsField(ev);
              if(!el)return;
              rsWatch(el);
              var moved=!ev.isComposing&&!rsComposing&&rsRepair(el,'backstop');
              if(ev.inputType==='insertText'&&!ev.isComposing&&!rsComposing&&typeof el.selectionStart==='number'){
                rsPre={val:el.value||'',start:el.selectionStart,end:el.selectionEnd,moved:moved};
              }else{
                rsPre=null;
              }
            },true);
            document.addEventListener('input',function(ev){
              var el=rsField(ev);
              if(!el)return;
              var pre=rsPre;
              rsPre=null;
              var composing=ev.isComposing||rsComposing;
              // Last resort, before Reddit's own listeners see the edit: the letter went in at 0
              // although the caret was further along, so it is put where the caret was.
              if(pre&&!composing&&ev.inputType==='insertText'&&typeof ev.data==='string'&&ev.data.length>0&&pre.start>0&&rsNow()-rsTouchAt>=400){
                var v=el.value||'';
                var want=pre.val.slice(0,pre.start)+ev.data+pre.val.slice(pre.end);
                var at=pre.start+ev.data.length;
                if(v!==want&&v===ev.data+pre.val){
                  try{el.value=want;el.setSelectionRange(at,at);}catch(e){}
                }else if(v===want&&el.selectionStart!==at){
                  // The letter went in at the right place but the caret did not follow it (the
                  // keyboard's commit moves it from where it read it before beforeinput, or the
                  // letter went in at 0 next to the same letter), so it is put after the letter.
                  try{el.setSelectionRange(at,at);}catch(e){}
                }
              }
              rsInputAt=rsNow();
              if(!composing)rsRemember(el);
              else if(typeof el.selectionStart==='number'&&el.selectionStart>0)rsRemember(el);
              nMicro(function(){rsRepair(el,'');});
              nLater(function(){rsRepair(el,'');},0);
              rsLoop();
            },true);
            """.trimIndent(),
        baseJs =
            """
            var hasOpenOverlay=isEditableFocused()||$REDDIT_OPEN_OVERLAY_JS;
            if(!hasOpenOverlay){
              document.querySelectorAll('html,body,shreddit-app,main').forEach(function(el){
                if(el.hasAttribute('inert'))el.removeAttribute('inert');
                if(el.getAttribute('aria-hidden')==='true')el.removeAttribute('aria-hidden');
              });
              if(document.documentElement.style.overflow==='hidden')document.documentElement.style.overflow='';
              if(document.body){
                if(document.body.style.overflow==='hidden')document.body.style.overflow='';
                if(document.body.style.position==='fixed')document.body.style.position='';
                document.body.classList.remove('scroll-disabled','no-scroll');
              }
            }
            var qRoot=document.documentElement;
            if(qRoot){
              var qFree=qRoot.getAttribute('$REDDIT_SCROLL_FREE_ATTR')==='1';
              if(hasOpenOverlay){if(qFree)qRoot.removeAttribute('$REDDIT_SCROLL_FREE_ATTR');}
              else if(!qFree)qRoot.setAttribute('$REDDIT_SCROLL_FREE_ATTR','1');
            }
            """.trimIndent() + "\n" + REDDIT_NSFW_MEDIA_JS,
    )

internal fun LiveWebSite.scriptProfile(): SiteScriptProfile =
    when (this) {
        LiveWebSite.Instagram -> INSTAGRAM_PROFILE
        LiveWebSite.LinkedIn -> LINKEDIN_PROFILE
        LiveWebSite.X -> X_PROFILE
        LiveWebSite.Reddit -> REDDIT_PROFILE
        LiveWebSite.Mastodon -> MASTODON_PROFILE
    }

// Mastodon: one article per status; no ads or promoted posts to hide.
private val MASTODON_PROFILE =
    SiteScriptProfile(
        postSelector = "article,.status",
        labelExcludeSelector = ".status__content",
    )

// Never on sign-in pages, and never a dialog with a field in it: a code-entry or 2FA step that also
// shows "Get the app" badges must stay visible.
private const val IG_APP_PROMPT_JS =
    "if(!isAuthPage())document.querySelectorAll('div[role=dialog]').forEach(function(d){" +
        "if(d.querySelector('input,form,textarea'))return;" +
        "if(d.querySelector('a[href*=\"play.google.com\"],a[href*=\"apps.apple.com\"],a[href*=\"instagram://\"],a[href*=\"onelink.me\"]')){" +
        "d.style.setProperty('display','none','important');" +
        "if(document.body)document.body.style.overflow='';}});" +
        "if(!isAuthPage()){var igBs=keep.igPromptSeen||(keep.igPromptSeen=new WeakSet());" +
        "document.querySelectorAll('a,button,[role=\"button\"]').forEach(function(b){" +
        "if(igBs.has(b)||hiddenEls.has(b))return;" +
        "var raw=b.textContent;if(!raw||raw.length>32){igBs.add(b);return;}" +
        "var t=clean(raw);" +
        "if(!t||t.length>24||!/^(Use the app|Open app|Open Instagram)$/i.test(t)){igBs.add(b);return;}" +
        "var p=b.parentElement;" +
        "for(var i=0;p&&i<4&&p!==document.body;i++){" +
        "if((p.clientHeight||0)>96||p.querySelector('article,input,form,textarea,nav,[role=\"navigation\"]'))break;" +
        "if(p.querySelectorAll('a,button,[role=\"button\"]').length<=2&&hide(p,false)){hiddenEls.add(p);hiddenEls.add(b);break;}" +
        "p=p.parentElement;}});}"

/** Appended to an Instagram selector: never a field, form or search box, nor anything holding one. */
internal const val IG_NOT_A_FIELD: String =
    ":not(input):not(textarea):not(form):not([role=\"search\"]):not([role=\"searchbox\"]):not([role=\"combobox\"])" +
        ":not([role=\"textbox\"]):not([contenteditable]):not(:has(input,textarea,form,[role=\"search\"],[role=\"searchbox\"]," +
        "[role=\"combobox\"],[role=\"textbox\"],[contenteditable]))"

/** Titles of the people and Reels carousels Instagram puts between feed posts. */
internal val IG_SUGGESTED_BLOCK_LABELS = listOf("Suggested for you", "Suggested reels")

private const val IG_PEOPLE_LINKS_JS: String = "[].slice.call(main.querySelectorAll('a[href^=\"/explore/people\"]'))"

/**
 * The "Suggested for you" profile carousel (and "Suggested reels" strip) between feed posts. It
 * sits outside any article, so post labels never reach it. From its title or its "See all" link
 * the script climbs to the largest wrapper that holds no post, and hides that wrapper only when
 * its parent holds the feed's posts, it holds no field, dialog, nav or main, and it is no taller
 * than one and a half screens. Never on Instagram's own people page, a sign-in page or a Reel.
 */
internal fun igSuggestedBlockJs(
    labels: List<String>,
    seenKey: String,
    includePeopleLinks: Boolean,
): String =
    """
    (function(){
      if(isImmersive()||isAuthPage()||/^\/explore\/people/i.test(location.pathname||''))return;
      var main=document.querySelector('main,[role="main"]');
      if(!main)return;
      var seen=keep.$seenKey||(keep.$seenKey=new WeakSet());
      var lx=new RegExp(${escapeJs(labelPattern(labels))},'i');
      var found=${if (includePeopleLinks) IG_PEOPLE_LINKS_JS else "[]"};
      main.querySelectorAll('span,h2,h3,h4,[role="heading"]').forEach(function(s){
        if(seen.has(s))return;
        if(s.children.length){seen.add(s);return;}
        var txt=clean(s.textContent);
        if(txt&&txt.length<=40&&lx.test(txt))found.push(s);else seen.add(s);
      });
      var vh=window.innerHeight||0;
      found.forEach(function(el){
        if(hiddenEls.has(el)||el.closest('article,[role="dialog"],nav,header,form'))return;
        var box=el;
        while(box.parentElement&&box.parentElement!==main&&!box.parentElement.querySelector('article'))box=box.parentElement;
        var p=box.parentElement;
        if(!p||hiddenEls.has(box)||!p.querySelector('article'))return;
        if(box.querySelector('article,input,textarea,form,main,nav,[role="dialog"],[role="main"]'))return;
        if(vh&&(box.offsetHeight||0)>vh*1.5)return;
        if(hide(box,false)){hiddenEls.add(box);hiddenEls.add(el);}
      });
    })();
    """.trimIndent()

private val IG_SUGGESTED_BLOCK_JS = igSuggestedBlockJs(IG_SUGGESTED_BLOCK_LABELS, "igSuggestSeen", includePeopleLinks = true)

/** The Reels-only variant: just the "Suggested reels" strip, none of the people carousel. */
internal val IG_SUGGESTED_REELS_LABELS = listOf("Suggested reels")

private val IG_SUGGESTED_REELS_JS = igSuggestedBlockJs(IG_SUGGESTED_REELS_LABELS, "igSuggestReelsSeen", includePeopleLinks = false)

/** Instagram app-prompt dialog: never on a sign-in page and never one holding a field. */
private fun igAppDialog(has: String): String =
    "html:not([${EngineMarks.auth}=\"1\"]) div[role=\"dialog\"]:not(:has(input,form,textarea)):has($has)"

/**
 * Reddit's own Log In / Sign Up controls are hidden only in the page chrome. Inside a dialog (the
 * auth modal a signed-out tap opens) they stay, so nobody gets stuck in the sign-up sheet.
 */
private const val OUTSIDE_DIALOGS =
    ":not(dialog *):not([role=\"dialog\"] *):not([aria-modal=\"true\"] *):not(faceplate-modal *):not(faceplate-dialog *)"

/**
 * Hides X's header "Subscribe" / "Get Premium" button by its own text. Only the link or button
 * itself is hidden, never a wrapper, so a header that holds the menu or search stays.
 */
internal val X_PREMIUM_BUTTON_LABELS = listOf("Subscribe", "Get Premium", "Subscribe to Premium", "Try Premium")

/**
 * Every X Premium or verification link the guarded scan looks at. Outside the menus none of these
 * goes by CSS: a Premium link can be the action of a limit or payment notice.
 */
internal const val X_PREMIUM_LINK_SELECTOR: String =
    "a[href*=\"/i/premium\"],a[href*=\"premium_sign_up\"],a[href*=\"/i/verified\"],a[href*=\"/verified-orgs-signup\"]," +
        "a[aria-label=\"Get Premium\"],[data-testid=\"premium-signup-tab\"]"

/**
 * A timeline cell that holds an ad: X wraps a promoted post's whole article in its placementTracking
 * element, while on an organic post placementTracking sits inside the article around a video or
 * button, never around the article itself. The wrapper is there when the cell mounts and stays for
 * the cell's life, so the cell is 1px from its first layout and X never sees its height change.
 *
 * Never key this on the impression pixels: X removes and re-adds them while the ad is on screen,
 * so a :has() on a pixel flips the cell between 1px and full height, and X moves every later row
 * and corrects the scroll position each time (the scroll jump measured on the phone in Nov 2026).
 *
 * The post opened on its own page (X renders it with tabindex -1) is left, so an ad the person
 * opened stays readable.
 */
internal const val X_PROMOTED_CELL: String =
    "div[data-testid=\"cellInnerDiv\"]:has([data-testid=\"placementTracking\"] > article):not(:has(article[tabindex=\"-1\"]))"

/**
 * A timeline cell whose post holds a video or GIF (X renders both with its video player), its own or
 * one inside a quoted post. The player is part of the post from the cell's first layout, so the cell
 * is hidden before X measures it, the same way as [X_PROMOTED_CELL]. The post opened on its own page
 * (tabindex -1) stays, so a video the person opens from a link still plays.
 */
internal const val X_VIDEO_CELL: String =
    "div[data-testid=\"cellInnerDiv\"]:has([data-testid=\"videoPlayer\"],[data-testid=\"videoComponent\"]):not(:has(article[tabindex=\"-1\"]))"

/**
 * Promoted Trend Spotlight / hero banners on X's Explore tabs ("Promoted by <Brand>"). These are
 * not tweet articles, so neither [X_PROMOTED_CELL] nor postLabels reaches them. Scoped strictly to
 * `/explore`, leaf spans only, WeakSet-cached, and never hides a cell holding an article or form.
 */
internal val X_PROMOTED_SPOTLIGHT_JS =
    """
    (function(){
      if(!/^\/explore(\/|${'$'})/i.test(location.pathname||''))return;
      var seen=keep.xPromoSpotSeen||(keep.xPromoSpotSeen=new WeakSet());
      var cs='$X_CELL';
      document.querySelectorAll(cs+' span,[data-testid="eventHero"] span,[data-testid="trend"] span').forEach(function(s){
        if(seen.has(s)||s.children.length)return;
        var raw=s.textContent;
        if(!raw||raw.length>80){seen.add(s);return;}
        var txt=clean(raw);
        if(!/^Promoted by\b/i.test(txt)){seen.add(s);return;}
        if(s.closest('article'))return;
        var c=s.closest(cs)||s.closest('[data-testid="eventHero"],[data-testid="trend"]');
        if(!c||hiddenEls.has(c)||c.querySelector('article,input,form,textarea'))return;
        if(hide(c,false)){hiddenEls.add(c);hiddenEls.add(s);}
      });
    })();
    """.trimIndent()

/**
 * X's current ad markers, which the generic label scan misses: the card line "Ad from amazon.in"
 * (an organic card says "From itsfoss.com"; X writes it, a poster cannot), and an "Ad" that X puts
 * where the time goes, in the author line. In that line only the profile links are skipped, so a
 * person named "Ad" never matches, while an "Ad" link to X's ad page does. Never inside the post's
 * text or a quoted post, and never on the post opened on its own page.
 */
internal val X_AD_MARKER_JS =
    """
    (function(){
      var detail=postDetailId();
      if(detail==='')return;
      var lens=keep.xAdLens||(keep.xAdLens=new WeakMap());
      var adFrom=/^Ad from [a-z0-9.-]+\.[a-z]{2,}${'$'}/i;
      var profile=/^\/[A-Za-z0-9_]{1,15}\/?${'$'}/;
      document.querySelectorAll('article[data-testid="tweet"]').forEach(function(p){
        if(hiddenEls.has(p))return;
        if(detail&&isOpenedPost(p,detail))return;
        var len=(p.textContent||'').length;
        if(lens.get(p)===len)return;
        lens.set(p,len);
        var name=p.querySelector('[data-testid="User-Name"]');
        var found=false;
        var leaves=p.querySelectorAll('span,div');
        for(var i=0;i<leaves.length&&!found;i++){
          var el=leaves[i];
          if(el.children.length)continue;
          var raw=el.textContent;
          if(!raw||raw.length>60)continue;
          var txt=clean(raw);
          if(el.closest('[data-testid="tweetText"],[data-testid="cardPoll"]'))continue;
          var quote=el.closest('div[role="link"]');
          if(quote&&p.contains(quote)&&quote.querySelector('[data-testid="User-Name"]'))continue;
          if(adFrom.test(txt)){found=true;break;}
          if(txt==='Ad'&&name&&name.contains(el)){
            var a=el.closest('a');
            if(a&&profile.test(a.getAttribute('href')||''))continue;
            found=true;
          }
        }
        if(!found)return;
        var cell=(cellSel&&p.closest(cellSel))||virtualUnitOf(p)||p;
        if(hide(cell,true)){hiddenEls.add(cell);hiddenEls.add(p);}
      });
    })();
    """.trimIndent()

/**
 * Replies on a post's page that pitch something: a messaging, adult or bio-link address, "link in
 * bio" wording, or a crypto contract address. Only strong signs, because these come from ordinary
 * accounts and carry no ad label. Read from the reply's own words, card and display name, never
 * from a post it quotes. Only posts newer than the opened one are read, so the post itself and
 * everything it answers stay, and so do its author's replies and your own.
 */
internal val X_PROMO_REPLY_JS =
    """
    (function(){
      var detail=postDetailId();
      // A post's own page only. The photo and video viewer has a post's address too, over the timeline.
      var at=detail&&/^\/([A-Za-z0-9_]{1,15}|i\/web)\/status\/[0-9]+\/?${'$'}/.exec(location.pathname||'');
      if(!at)return;
      var lens=keep.xPromoLens||(keep.xPromoLens=new WeakMap());
      var authors=keep.xPromoAuthors||(keep.xPromoAuthors={});
      var link=$X_PROMO_LINK_RX;
      var pitch=$X_PROMO_PITCH_RX;
      var coin=$X_PROMO_COIN_RX;
      var statusId=function(p){var t=p.querySelector('time'),a=t&&t.closest('a'),m=a&&/\/status\/([0-9]+)/.exec(a.getAttribute('href')||'');return m?m[1]:''};
      var handleOf=function(href){var m=/^\/([A-Za-z0-9_]{1,15})(\/|${'$'})/.exec(href||'');return m?m[1].toLowerCase():''};
      var own=function(p,el){var q=el.closest('div[role="link"]');return !(q&&p.contains(q)&&q.querySelector('[data-testid="User-Name"]'))};
      var nameOf=function(p){
        var all=p.querySelectorAll('[data-testid="User-Name"]');
        for(var n=0;n<all.length;n++){if(own(p,all[n]))return all[n];}
        return null;
      };
      var handleIn=function(p){var n=nameOf(p),a=n&&n.querySelector('a');return a?handleOf(a.getAttribute('href')):''};
      var mine=document.querySelector('[data-testid="AppTabBar_Profile_Link"]');
      var me=mine?handleOf(mine.getAttribute('href')):'';
      if(!me){
        var av=document.querySelector('[data-testid="SideNav_AccountSwitcher_Button"] [data-testid^="UserAvatar-Container-"],[data-testid="DashButton_ProfileIcon_Link"] [data-testid^="UserAvatar-Container-"]');
        if(av)me=(av.getAttribute('data-testid')||'').slice(21).toLowerCase();
      }
      if(me)keep.xPromoMe=me;else me=keep.xPromoMe||'';
      // Somebody is signed in and nothing here says who: any reply could be their own.
      if(!me&&$X_ACCOUNT_ID_JS)return;
      var posts=Array.from(document.querySelectorAll('article[data-testid="tweet"]'));
      // An /i/ address names no author, so take it from the opened post and remember it.
      var author=at[1]==='i'||at[1]==='i/web'?authors[detail]||'':at[1].toLowerCase();
      if(!author){
        posts.forEach(function(p){if(!author&&statusId(p)===detail)author=handleIn(p);});
        if(!author)return;
        authors[detail]=author;
      }
      posts.forEach(function(p){
        if(hiddenEls.has(p))return;
        var id=statusId(p);
        // Status ids grow with time: replies are newer than the opened post, what it answers is older.
        if(!id||id.length<detail.length||(id.length===detail.length&&id<=detail))return;
        var handle=handleIn(p);
        if(handle&&(handle===author||handle===me))return;
        var len=(p.textContent||'').length;
        if(lens.get(p)===len)return;
        lens.set(p,len);
        var el=nameOf(p),name=el?el.textContent||'':'';
        // X draws emoji as images, so their characters are only in the alt text.
        if(el)el.querySelectorAll('img[alt]').forEach(function(i){name+=i.getAttribute('alt')||''});
        var words='';
        p.querySelectorAll('[data-testid="tweetText"],[data-testid="card.wrapper"]').forEach(function(t){
          if(own(p,t))words+=' '+(t.textContent||'');
        });
        if(!(link.test(words)||pitch.test(words)||coin.test(words)||pitch.test(name)||/🔞/.test(name)))return;
        var cell=(cellSel&&p.closest(cellSel))||virtualUnitOf(p)||p;
        if(hide(cell,true)){hiddenEls.add(cell);hiddenEls.add(p);}
      });
    })();
    """.trimIndent()

/**
 * Links to X Premium or verification outside the menus. Each goes only by itself, never inside a
 * post, never when its own words or its card mention a limit, payment, billing or subscription
 * ([ACCOUNT_NOTICE_PATTERN]), and never in messages or on X's settings, Premium or monetization pages, so a
 * payment-failed or lapsed-subscription notice keeps its action. A link once found inside a post is
 * not read again.
 */
private val X_PREMIUM_LINK_JS =
    """
    (function(){
      if(isMessages()||/^\/(settings|i\/premium|i\/verified|i\/monetization)(\/|_|${'$'})/i.test(location.pathname||''))return;
      var seen=keep.xPremiumSeen||(keep.xPremiumSeen=new WeakSet());
      document.querySelectorAll('$X_PREMIUM_LINK_SELECTOR').forEach(function(a){
        if(seen.has(a)||hiddenEls.has(a))return;
        if(a.closest('article')||a.closest(userTextSel)){seen.add(a);return;}
        if(accountNotice){
          if(accountNotice.test(clean(a.textContent)))return;
          var ctx=noticeCtx(a);
          if(ctx&&accountNotice.test(clean(ctx.textContent)))return;
        }
        if(hide(a,false))hiddenEls.add(a);
      });
    })();
    """.trimIndent()

/** Headings of X's account-suggestion modules in the timeline. */
internal val X_WHO_TO_FOLLOW_LABELS = listOf("Who to follow", "Relevant people", "Topics to follow", "Creators for you")

/** A timeline cell of X's: the rows of a module are separate sibling cells after the heading's. */
private const val X_CELL = "div[data-testid=\"cellInnerDiv\"]"

/** Appended to an X app-prompt selector: never a sheet or layer that holds a field or form. */
internal const val X_NO_FIELD: String = ":not(:has(input,form))"

/** The same for what somebody wrote: nothing in a post or a message, and nothing that holds one. */
private const val X_NOT_SAID =
    ":not(:has(article,[data-testid=\"messageEntry\"])):not(article *):not([data-testid=\"messageEntry\"] *)"

/** A cell that ends a module: a post, a separator, or anything with a field. */
internal const val X_MODULE_END_SELECTOR: String = "article[data-testid=\"tweet\"],[role=\"separator\"],input,form,textarea"

/** A cell that is one of a suggestion module's rows: an account, its "Show more" link or a topic. */
internal const val X_SUGGESTION_ROW_SELECTOR: String =
    "[data-testid=\"UserCell\"],a[href^=\"/i/connect_people\"],a[href*=\"/i/topics/\"]"

/**
 * X's mobile timeline renders "Who to follow" as a heading cell followed by separate cells for each
 * account and the "Show more" link. Once the engine has hidden the heading's cell, this hides the
 * following sibling cells while each is a suggestion row, and stops at the first cell that is a
 * post, a separator, a field or anything else. Only on home and a post's page
 * ([X_MODULE_WALK_PATTERN]), never on followers, following or people search.
 */
private val X_WHO_TO_FOLLOW_ROWS_JS =
    """
    (function(){
      var wx=keep.xWalkRx||(keep.xWalkRx=new RegExp(${escapeJs(X_MODULE_WALK_PATTERN)},'i'));
      if(!wx.test(location.pathname||''))return;
      var hx=keep.xFollowRx||(keep.xFollowRx=new RegExp(${escapeJs(labelPattern(X_WHO_TO_FOLLOW_LABELS))},'i'));
      var cs='$X_CELL';
      document.querySelectorAll(cs+' h2,'+cs+' [role="heading"]').forEach(function(h){
        if(h.closest('article'))return;
        var txt=clean(h.textContent);
        if(!txt||txt.length>40||!hx.test(txt))return;
        var c=h.closest(cs);
        if(!c||!hiddenEls.has(c))return;
        for(var n=c.nextElementSibling;n&&n.matches&&n.matches(cs);n=n.nextElementSibling){
          if(hiddenEls.has(n))continue;
          if(n.querySelector('$X_MODULE_END_SELECTOR'))break;
          if(!n.querySelector('$X_SUGGESTION_ROW_SELECTOR'))break;
          if(hide(n,false))hiddenEls.add(n);else break;
        }
      });
    })();
    """.trimIndent()

/** Heading of the recommendations X adds under a post once its replies end. */
internal val X_DISCOVER_MORE_LABELS = listOf("Discover more*", "Sourced from across X")

/** One opened X post's page, where "Discover more" appears. */
internal const val X_POST_PAGE_PATTERN: String = "^/(?:i/web|[^/]+)/status/[0-9]+$X_POST_PATH_END"

/**
 * How many recommendation cells one post's page collapses. X loads the next page of its list when
 * the end of the list comes near the screen, and collapsed cells take no room, so collapsing every
 * one would keep the end in view and make X fetch page after page while the person reads. Up to
 * this many collapse, so a short run ends the page cleanly; every later one only turns invisible
 * and keeps its height, so the end moves away and X fetches no more than it would with the tweak
 * off, only as the person scrolls.
 */
internal const val X_DISCOVER_MORE_MAX_COLLAPSED: Int = 10

/**
 * On a post's page, X ends the replies with a "Discover more" heading ("Sourced from across X")
 * and then recommended posts from strangers, each in its own sibling cell. This hides the
 * heading's cell and the run of cells after it; the replies above it are never touched.
 *
 * The run takes only a cell with exactly one post, a cell that is only X's loading spinner, and
 * steps over empty spacer cells. Any other cell ends it: a "Show more replies" or "Retry" cell, a
 * button outside a post, a separator, a field, or a cell with two or more posts. The first
 * [X_DISCOVER_MORE_MAX_COLLAPSED] cells collapse; later ones keep their height but are invisible
 * (visibility, plus opacity so a child X marks visible stays unseen) and take no taps.
 * Display only: nothing is clicked or loaded.
 *
 * X's list unmounts cells far above the screen, the heading's among them, so the last cell the run
 * reached is remembered for this post's path and the next scan carries on from it while it is still
 * on the page.
 */
internal val X_DISCOVER_MORE_JS =
    """
    (function(){
      var path=location.pathname||'';
      var px=keep.xPostRx||(keep.xPostRx=new RegExp(${escapeJs(X_POST_PAGE_PATTERN)},'i'));
      if(!px.test(path))return;
      var dx=keep.xDiscoverRx||(keep.xDiscoverRx=new RegExp(${escapeJs(labelPattern(X_DISCOVER_MORE_LABELS))},'i'));
      var cs='$X_CELL';
      var last=keep.xDiscoverLast;
      if(!last||last.path!==path)last=keep.xDiscoverLast={path:path,cell:null,collapsed:0};
      var c=null;
      var hs=document.querySelectorAll(cs+' h2,'+cs+' [role="heading"]');
      for(var i=0;i<hs.length;i++){
        var h=hs[i];
        if(h.closest('article'))continue;
        var txt=clean(h.textContent);
        if(!txt||txt.length>60||!dx.test(txt))continue;
        var hc=h.closest(cs);
        if(!hc)continue;
        if(!hiddenEls.has(hc)){
          if(hc.querySelector('input,form,textarea')||!hide(hc,false))continue;
          hiddenEls.add(hc);
        }
        c=hc;
        break;
      }
      if(!c&&last.cell&&last.cell.isConnected&&hiddenEls.has(last.cell))c=last.cell;
      if(!c)return;
      var buttonOutsidePost=function(n){
        var b=n.querySelectorAll('button,[role="button"]');
        for(var j=0;j<b.length;j++){if(!b[j].closest('article'))return true;}
        return false;
      };
      var reached=c;
      for(var n=c.nextElementSibling;n&&n.matches&&n.matches(cs);n=n.nextElementSibling){
        if(hiddenEls.has(n)){reached=n;continue;}
        if(n.querySelector('input,form,textarea,[role="separator"]')||buttonOutsidePost(n))break;
        var posts=n.querySelectorAll('article[data-testid="tweet"]').length;
        if(posts===0){
          if(!n.querySelector('[role="progressbar"]')){
            if(!clean(n.textContent)&&!n.querySelector('a,img,video'))continue;
            break;
          }
        }else if(posts>1)break;
        if(!canHide(n,true))break;
        if(last.collapsed<$X_DISCOVER_MORE_MAX_COLLAPSED){
          hide(n,true);
          last.collapsed++;
        }else{
          n.style.setProperty('visibility','hidden','important');
          n.style.setProperty('opacity','0','important');
          n.style.setProperty('pointer-events','none','important');
        }
        hiddenEls.add(n);
        reached=n;
      }
      last.cell=reached;
    })();
    """.trimIndent()

/**
 * Instagram's "Sponsored" label in the languages uBlock Origin's Instagram rule lists (uAssets
 * filters, GPL-3.0). The engine matches a label only as a whole line outside the caption and media,
 * so a word in a caption never hides a post.
 */
private val INSTAGRAM_SPONSORED_LABELS =
    listOf(
        "Anzeige", "Gesponsert", "Geborg", "Maksettu kumppanuus", "Sponzorováno", "Sponsoreret", "Χορηγούμενη",
        "Publicidad", "Sponsoroitu", "Sponsorisé", "Bersponsor", "Sponsorizzato", "広告", "광고", "Ditaja", "Sponset",
        "Gesponsord", "Sponsorowane", "Patrocinado", "Реклама", "Sponsrad", "ได้รับการสนับสนุน", "May Sponsor",
        "Sponsorlu", "赞助内容", "贊助", "প্রযোজিত", "પ્રાયોજિત", "स्पॉन्सर्ड", "Sponzorirano", "ಪ್ರಾಯೋಜಿತ",
        "സ് പോൺസർ ചെയ് തത്", "पुरस् कृत", "प्रायोजित", "ਪ੍ਰਾਯੋਜਿਤ", "Sponzorované", "விளம்பரதாரர்கள்", "స్పాన్సర్ చేసింది",
        "Được tài trợ", "Спонсорирано", "Commandité", "Sponsorizat", "Спонзорисано",
    )

private val USE_APP_LABELS =
    listOf("Use the app", "Use app", "Open app", "Open in app", "Get the app", "Open the app", "Continue in app")

/** The rule each tweak contributes. Selectors are the least obfuscated handles the sites expose. */
internal val SiteTweak.rule: TweakRule
    get() =
        when (this) {
            SiteTweak.InstagramAds -> {
                TweakRule(
                    css = listOf("article:has(a[href*=\"/ads/\"])", "article:has(a[href*=\"ig_redirect\"])"),
                    postLabels = listOf("Sponsored", "Paid partnership") + INSTAGRAM_SPONSORED_LABELS,
                    rowTest = "igAd(r)",
                )
            }

            SiteTweak.InstagramStoryReelAdData -> {
                // Data only, like XFilterAdData: no selector and no page-engine script.
                TweakRule(scriptlets = INSTAGRAM_STORY_REEL_AD_SCRIPTLETS)
            }

            SiteTweak.InstagramFeedAdData -> {
                TweakRule(scriptlets = INSTAGRAM_FEED_AD_SCRIPTLETS)
            }

            SiteTweak.InstagramSuggested -> {
                TweakRule(
                    css = listOf("aside:has(a[href*=\"/explore/people/\"])"),
                    rawCss = INSTAGRAM_FEED_END_CSS,
                    postLabels = IG_SUGGESTED_LABELS,
                    js = IG_SUGGESTED_BLOCK_JS + "\n" + INSTAGRAM_FEED_END_JS,
                    rowTest = "igSuggested(r)",
                )
            }

            SiteTweak.InstagramAppPrompts -> {
                TweakRule(
                    css =
                        listOf(
                            igAppDialog("a[href*=\"play.google.com\"]"),
                            igAppDialog("a[href*=\"apps.apple.com\"]"),
                            igAppDialog("a[href*=\"instagram://\"]"),
                            igAppDialog("a[href*=\"onelink.me\"]"),
                            "header a[href*=\"instagram.com/download/\"]",
                        ),
                    promptLabels = USE_APP_LABELS + listOf("Open Instagram"),
                    js = IG_APP_PROMPT_JS,
                )
            }

            SiteTweak.InstagramReels -> {
                TweakRule(
                    css =
                        listOf(
                            // The Reels page itself, never one Reel: a Reel somebody the person follows
                            // posted is a link to /reels/<code>/ around the whole video.
                            "a[href=\"/reels/\"]",
                            "a[href=\"/reels\"]",
                            "a[href^=\"/reels/?\"]",
                            "a[href^=\"/reels/audio/\"]",
                            "nav a[href\$=\"/reels/\"]",
                            "div[role=\"navigation\"] a[href\$=\"/reels/\"]",
                            "a[aria-label=\"Reels\"]",
                            "a[aria-label^=\"Reels\"]",
                        ),
                    rawCss = INSTAGRAM_REELS_HOLD_CSS,
                    js = IG_SUGGESTED_REELS_JS + "\n" + INSTAGRAM_REELS_HOLD_JS,
                )
            }

            SiteTweak.InstagramHideVideos -> {
                // On the home feed only, so a video the person opened is never blanked.
                TweakRule(rowTest = "igVideoPost(r)")
            }

            SiteTweak.InstagramExplore -> {
                // The Search tab is kept; only the recommended grid on /explore is hidden.
                TweakRule(
                    css = IG_EXPLORE_GRID_CSS,
                    js = IG_EXPLORE_FLAG_JS,
                )
            }

            SiteTweak.InstagramAi -> {
                // Never a field, form or search box, nor anything holding one: Instagram labels its
                // search and message fields "Ask Meta AI or Search", and those must stay.
                TweakRule(
                    css =
                        listOf(
                            "a[href*=\"meta.ai\"]",
                            "[aria-label*=\"Meta AI\"]$IG_NOT_A_FIELD",
                            "div[role=\"button\"]:has(svg[aria-label*=\"Meta AI\"])$IG_NOT_A_FIELD",
                        ),
                    promptLabels = listOf("Ask Meta AI", "Meta AI"),
                )
            }

            SiteTweak.InstagramStories -> {
                TweakRule(
                    css =
                        listOf(
                            "[data-pagelet=\"story_tray\"]",
                            "div[role=\"menu\"]:has(button[aria-label*=\"Story by\"])",
                            "ul:has(button[aria-label*=\"Story by\"])",
                            "[aria-label=\"Stories\"]",
                        ),
                )
            }

            SiteTweak.XPromoted -> {
                // An ad is a cell whose article sits directly inside X's placementTracking wrapper
                // (X_PROMOTED_CELL). X also puts placementTracking around organic video players and
                // profile buttons, but inside the article, so a bare placementTracking is never a
                // marker. The "Ad" / "Promoted" label scan is the fallback; the label is never read
                // from the post's text, author line, media, cards or polls (X_LABEL_EXCLUDE_SELECTOR),
                // so a pre-roll badge inside an organic video cannot match, and the post opened on
                // its own page is never hidden.
                TweakRule(
                    css = listOf(X_PROMOTED_CELL),
                    postLabels = listOf("Ad", "Promoted"),
                    js = X_PROMOTED_SPOTLIGHT_JS + "\n" + X_AD_MARKER_JS,
                    nextCss = X_NEXT_AD_CSS,
                    rowTest = "xWhole(r,xAds(r))",
                    rowJs = X_NEXT_AD_JS,
                )
            }

            SiteTweak.XFilterAdData -> {
                // Data only: no selector, and no script in the page engine. See X_AD_SCRIPTLETS.
                TweakRule(scriptlets = X_AD_SCRIPTLETS)
            }

            SiteTweak.XWhoToFollow -> {
                TweakRule(
                    css =
                        listOf(
                            "aside[aria-label*=\"Who to follow\"]",
                            "aside[aria-label*=\"Relevant people\"]",
                            "aside[aria-label*=\"Topics to follow\"]",
                        ),
                    headingLabels = X_WHO_TO_FOLLOW_LABELS,
                    js = X_WHO_TO_FOLLOW_ROWS_JS,
                    rowTest = "xFollowRow(r)",
                    rowJs = X_NEXT_FOLLOW_JS,
                )
            }

            SiteTweak.XTrends -> {
                TweakRule(
                    css = listOf(X_TREND_CELL, X_TREND_BOX),
                    headingLabels = listOf("What's happening", "Trends for you"),
                    js = X_EXPLORE_FLAG_JS,
                    rowTest = "xTrendRow(r)",
                    rowJs = X_NEXT_TREND_JS,
                )
            }

            SiteTweak.XPremiumGrok -> {
                TweakRule(
                    css =
                        listOf(
                            "[data-testid=\"GrokDrawer\"]",
                            "[data-testid=\"AppTabBar_Grok_Link\"]",
                            "[data-testid=\"grokImgGen\"]",
                            X_GROK_LINK,
                            "a[aria-label=\"Grok\"]",
                            "button[aria-label*=\"Grok\"]",
                            "[aria-label*=\"Ask Grok\"]",
                            // Premium links go at once only in the menus and the drawer, where no
                            // account notice lives; anywhere else X_PREMIUM_LINK_JS hides them with
                            // the account-notice guard. A Subscribe button is never hidden by
                            // aria-label or test id: creators use the same button.
                            "nav a[href*=\"/i/premium\"]",
                            "[role=\"navigation\"] a[href*=\"/i/premium\"]",
                            "nav a[href*=\"/i/verified\"]",
                            "[role=\"navigation\"] a[href*=\"/i/verified\"]",
                            "nav a[aria-label=\"Get Premium\"]",
                            "[role=\"navigation\"] a[aria-label=\"Get Premium\"]",
                            "nav [data-testid=\"premium-signup-tab\"]",
                            "[role=\"navigation\"] [data-testid=\"premium-signup-tab\"]",
                            "nav a[href*=\"/verified-orgs-signup\"]",
                            "[role=\"navigation\"] a[href*=\"/verified-orgs-signup\"]",
                            "aside[aria-label*=\"Subscribe to Premium\"]",
                        ),
                    headingLabels = listOf("Subscribe to Premium"),
                    // The engine's upsell scan: only the button goes, it is skipped next to a limit,
                    // payment or billing notice, inside a post and for creator subscriptions
                    // (X_UPSELL_KEEP_JS), and each button is read once.
                    buttonLabels = X_PREMIUM_BUTTON_LABELS,
                    js = X_PREMIUM_LINK_JS + "\n" + X_NEXT_CALLOUT_JS,
                    nextCss = X_NEXT_GROK_CSS,
                    rowTest = "xUpsellRow(r)",
                    rowJs = X_NEXT_UPSELL_JS,
                )
            }

            SiteTweak.XSpaces -> {
                TweakRule(
                    css =
                        listOf(
                            "[data-testid=\"spacesBar\"]",
                            "[data-testid=\"fleetline\"]",
                            "[data-testid=\"AudioSpacePill\"]",
                            "nav:has([data-testid=\"pill-contents-container\"])",
                            "[aria-label=\"Spaces\"]",
                            "[aria-label*=\"Audio Space\"]",
                            // Not in the new client, whose links are all .x-link: there the picture
                            // of anyone who is live leads to their Space, in every post they write.
                            "a[href^=\"/i/spaces/\"]:not(.x-link)",
                            "a[href*=\"/i/broadcasts/\"]:not(.x-link)",
                        ),
                    nextCss = listOf(X_NEXT_LIVE_BAR),
                    rowTest = "xWhole(r,xLiveBars(r))",
                    rowJs = X_NEXT_LIVE_JS,
                )
            }

            SiteTweak.XAppPrompts -> {
                TweakRule(
                    css =
                        listOf(
                            "div[data-testid=\"inline_prompt\"]",
                            // The cheap child-link test comes first, so the subtree test for a field
                            // runs only on the few divs that hold an app link; one :has for both
                            // field kinds instead of two walks. Same elements as before.
                            "#layers div:has(> a[href*=\"app.link\"])$X_NO_FIELD$X_NOT_SAID",
                            "#layers div:has(> a[href*=\"play.google.com\"])$X_NO_FIELD$X_NOT_SAID",
                            "div[data-testid=\"sheetDialog\"]:has(a[href*=\"play.google.com\"])$X_NO_FIELD$X_NOT_SAID",
                            "div[data-testid=\"sheetDialog\"]:has(a[href*=\"apps.apple.com\"])$X_NO_FIELD$X_NOT_SAID",
                        ),
                    promptLabels = USE_APP_LABELS + listOf("Download app", "Switch to the app"),
                    nextCss = listOf(X_NEXT_APP_ADVERT),
                    rowTest = "xAppRow(r)",
                    rowJs = X_NEXT_APP_JS,
                )
            }

            SiteTweak.XHideForYou -> {
                // Only on /home (X_TAB_PATH_PATTERN) and only while another tab is selected: when X
                // falls back to For you the tab shows again, so the feed is never unlabelled.
                TweakRule(
                    tabLabels = listOf("For you"),
                    nextCss = listOf(X_NEXT_FOR_YOU_TAB),
                )
            }

            SiteTweak.XPaidPartnerships -> {
                X_PAID_PARTNERSHIP_RULE
            }

            SiteTweak.XVideoViewer -> {
                X_VIDEO_VIEWER_RULE
            }

            // Start pages only (see startUrlForSession and the script that opens X on Following).
            SiteTweak.XOpenOnFollowing, SiteTweak.InstagramOpenOnFollowing -> {
                TweakRule()
            }

            SiteTweak.XPromoReplies -> {
                TweakRule(js = X_PROMO_REPLY_JS, rowTest = "xWhole(r,xPromos(r))", rowJs = X_NEXT_PROMO_JS)
            }

            SiteTweak.XDiscoverMore -> {
                // Both tidy a post's own page: strangers' posts go after the replies, and an opened
                // reply shows the post it answers instead of leaving it just above the screen.
                TweakRule(
                    js = X_DISCOVER_MORE_JS + "\n" + X_SHOW_PARENT_JS.trimIndent(),
                    rowTest = "xDiscover(r)",
                    rowJs = X_NEXT_DISCOVER_JS,
                )
            }

            SiteTweak.XHideVideos -> {
                TweakRule(
                    css = listOf(X_VIDEO_CELL),
                    nextCss = listOf(X_NEXT_VIDEO_POST),
                    rowTest = "xWhole(r,xVideos(r))",
                    rowJs = X_NEXT_VIDEOS_JS,
                )
            }

            SiteTweak.LinkedInPromoted -> {
                TweakRule(
                    css =
                        listOf(
                            "div[data-urn*=\"sponsored\"]",
                            "div.feed-shared-update-v2__sponsored-content",
                            ".ad-banner-container",
                            ".feed-shared-ad",
                            // The feed marks an ad's tracking scope "sponsored" whatever the label's language.
                            // From AdGuard Base (GPL-3.0, www.linkedin.com fix #223396), for the feed LinkedIn
                            // renders on the server; the forms after it cover the phone feed's list items.
                            "div[data-testid=\"mainFeed\"] > div$LINKEDIN_SPONSORED_SCOPE",
                            "$LINKEDIN_MOBILE_POST_SELECTOR$LINKEDIN_SPONSORED_SCOPE",
                            "$LINKEDIN_MOBILE_POST_SELECTOR:has($LINKEDIN_SPONSORED_SCOPE)",
                            // The older phone feed: the whole list item, not only the ad inside it, so no gap
                            // is left (AdGuard Mobile and AdGuard Base, GPL-3.0).
                            "ol.feed-container > li.feed-item:has(> article[data-is-sponsored])",
                            ".feeds > ol#feed-container > li[data-sponsored-sequence-number]",
                        ),
                    // "Promoted by <Company>" marks Thought Leader ads.
                    postLabels = listOf("Promoted", "Sponsored", "Promoted by*"),
                )
            }

            SiteTweak.LinkedInSuggested -> {
                TweakRule(
                    css = listOf(".feed-shared-celebration-card"),
                    postLabels = listOf("Suggested", "Recommended for you"),
                    // "Videos for you" opens a feed that swipes from one stranger's video to the next.
                    headingLabels = listOf("People you may know", "More suggestions for you", "Videos for you"),
                )
            }

            SiteTweak.LinkedInPremium -> {
                // Only the upsell button or link itself goes ("Try Premium for $0"), never a dialog,
                // bar, card or post: LinkedIn's search, InMail and commercial-use limit notices carry
                // the same button. Win-back labels ("Retry", "Reactivate Premium") stay, since they
                // sit on the person's own lapsed-subscription notices.
                TweakRule(
                    buttonLabels = listOf("Try Premium*"),
                )
            }

            SiteTweak.LinkedInAppPrompts -> {
                TweakRule(
                    css =
                        listOf(
                            ".app-upsell-banner",
                            ".modal-upsell",
                            ".app-banner",
                            "div[data-tracking-control-name=\"mobile_app_upsell\"]",
                            "div[data-tracking-control-name=\"app_interstitial\"]",
                        ),
                    promptLabels = USE_APP_LABELS,
                )
            }

            SiteTweak.LinkedInNews -> {
                TweakRule(
                    css = listOf(".feed-shared-news-module", "aside[aria-label*=\"LinkedIn News\"]"),
                    headingLabels = listOf("LinkedIn News", "Today's news and views", "Add to your feed"),
                )
            }

            SiteTweak.LinkedInAi -> {
                TweakRule(
                    css =
                        listOf(
                            "[data-view-name*=\"ai-coach\"]",
                            "[data-view-name*=\"collaborative-article\"]",
                            "button[aria-label*=\"Rewrite with AI\"]",
                            "button[aria-label*=\"Draft with AI\"]",
                            "button[aria-label*=\"Get key takeaways\"]",
                            // Anchored to LinkedIn's own paths so an external article whose URL has
                            // /advice/ in it stays.
                            "a[href^=\"/advice/\"]",
                            "a[href^=\"https://www.linkedin.com/advice/\"]",
                        ),
                    headingLabels = listOf("Collaborative articles", "Explore collaborative articles"),
                    promptLabels = listOf("Rewrite with AI", "Draft with AI", "Get key takeaways", "Try Coach"),
                )
            }

            SiteTweak.LinkedInJobsAndGames -> {
                TweakRule(
                    css =
                        listOf(
                            "a[href^=\"/games/\"]",
                            "a[href^=\"https://www.linkedin.com/games/\"]",
                            "aside:has(a[href^=\"/games/\"])",
                            "aside:has(a[href^=\"https://www.linkedin.com/games/\"])",
                            "aside:has(a[href^=\"/jobs/collections/\"])",
                            "aside:has(a[href^=\"https://www.linkedin.com/jobs/collections/\"])",
                        ),
                    headingLabels =
                        listOf(
                            "Today's puzzles",
                            "Games",
                            "Jobs recommended for you",
                            "Jobs you may be interested in",
                            "Recommended jobs",
                        ),
                )
            }

            SiteTweak.RedditPromoted -> {
                TweakRule(
                    css =
                        listOf(
                            "shreddit-ad-post",
                            "shreddit-comments-page-ad",
                            // The empty ad slot before each top-level comment, and the templates that fill it.
                            "shreddit-comment-tree-ad",
                            "shreddit-comment-tree-ads",
                            "[data-testid=\"ad-post\"]",
                            // A promoted post in the right rail carries only Reddit's ad tracker, no ad tag.
                            "reddit-pdp-right-rail-post:has(ad-event-tracker)",
                            "ad-event-tracker",
                            // The divider Reddit draws before an ad post would be left doubled.
                            "hr:has(+ shreddit-ad-post)",
                        ),
                    postLabels = listOf("Promoted", "Sponsored"),
                )
            }

            SiteTweak.RedditNags -> {
                TweakRule(
                    css =
                        listOf(
                            // Reddit's NSFW gate reuses the xpromo ids and bundles; it stays unless
                            // the person turned on the NSFW tweak.
                            "configured-xpromo-modal:not([id*=nsfw])",
                            "[id^=configured-xpromo]:not([id*=nsfw])",
                            "xpromo-app-selector",
                            "xpromo-bottom-sheet",
                            // The generic "View in Reddit App" sheet is a plain div with this id.
                            "div#xpromo-bottom-sheet",
                            "[id=\"xpromo-bottom-sheet\"]",
                            // Any other bottom sheet only when it links to the app.
                            // A sheet that asks for input (sign-in, account) stays even if it offers the app.
                            "$REDDIT_APP_SHEET_GUARD:has(a[href*=\"onelink.me\"])",
                            "$REDDIT_APP_SHEET_GUARD:has(a[href*=\"app.link\"])",
                            "xpromo-bottom-bar",
                            // community-barrier is never hidden here: it also explains private,
                            // banned and quarantined communities.
                            "xpromo-floating-pill",
                            "shreddit-async-loader[bundlename*=\"xpromo\"]:not([bundlename*=\"nsfw\"])",
                            "shreddit-async-loader[bundlename=\"bottom_sheet\"]",
                            // faceplate-banner also carries removed, locked and archived notices, so
                            // only a banner that links to the app goes.
                            "faceplate-banner:has(a[href*=\"app.link\"])",
                            "faceplate-banner:has(a[href*=\"onelink\"])",
                            "faceplate-banner:has(a[href^=\"intent:\"])",
                            "faceplate-banner:has(a[href*=\"xpromo\"])",
                            "[slot=\"bottom-banner\"]",
                            "a[href*=onelink]",
                            "a[href*=\"reddit.app.link\"]",
                            "a[href*=\"apps.apple.com\"][href*=\"reddit\"]",
                            "a[href*=\"play.google.com/store/apps/details?id=com.reddit\"]",
                            "shreddit-app-rating",
                            "html:not([${EngineMarks.auth}=\"1\"]) #login-button$OUTSIDE_DIALOGS",
                            "html:not([${EngineMarks.auth}=\"1\"]) #signup-button$OUTSIDE_DIALOGS",
                            "html:not([${EngineMarks.auth}=\"1\"]) a[href^=\"/login\"]$OUTSIDE_DIALOGS",
                            "html:not([${EngineMarks.auth}=\"1\"]) a[href^=\"/register\"]$OUTSIDE_DIALOGS",
                        ),
                    promptLabels =
                        USE_APP_LABELS +
                            listOf("Open in Reddit", "View in Reddit App", "Continue in Reddit App", "Use Reddit App", "View in app"),
                    js =
                        "if(!isEditableFocused()&&!$REDDIT_OPEN_OVERLAY_JS&&document.body&&document.body.style.overflow==='hidden')document.body.style.overflow='';",
                )
            }

            SiteTweak.RedditRecommended -> {
                TweakRule(
                    css = listOf("shreddit-post[view-type=\"recommendation\"]", "community-recommendation"),
                    postLabels =
                        listOf("Recommended", "Popular near you", "Because you visited*", "Because you've shown interest*"),
                )
            }

            SiteTweak.RedditAi -> {
                TweakRule(
                    css =
                        listOf(
                            "reddit-answers",
                            "shreddit-ai-summary",
                            "[data-testid*=\"reddit-answers\"]",
                            "a[href^=\"/answers\"]",
                            "[id*=\"reddit-answers\"]",
                        ),
                    headingLabels = listOf("Reddit Answers", "Ask Reddit Answers"),
                )
            }

            SiteTweak.MastodonTrending -> {
                TweakRule(
                    css =
                        listOf(
                            ".getting-started__trends",
                            ".trends",
                            ".explore__links",
                            "a[href=\"/explore/tags\"]",
                            "a[href=\"/explore/links\"]",
                        ),
                    headingLabels = listOf("Trending now", "Trending hashtags", "News"),
                )
            }

            SiteTweak.RedditTrending -> {
                TweakRule(
                    css =
                        listOf(
                            "trending-carousel",
                            "[data-testid=\"trending-posts\"]",
                            "aside[aria-label*=\"Trending\"]",
                        ),
                    headingLabels = listOf("Trending Today"),
                )
            }

            SiteTweak.RedditUnblurNsfw -> {
                TweakRule(
                    rawCss =
                        listOf(
                            "shreddit-blurred-container:not([reason=\"spoiler\"]) [slot=\"revealed\"]{display:block!important;filter:none!important;-webkit-filter:none!important;opacity:1!important;visibility:visible!important}",
                            "shreddit-blurred-container:not([reason=\"spoiler\"]) > :not([slot=\"blurred\"]):not([slot=\"blur-toggle\"]){filter:none!important;-webkit-filter:none!important;opacity:1!important;visibility:visible!important}",
                            "faceplate-img.thumbnail-blur{filter:none!important;-webkit-filter:none!important}",
                        ),
                    css =
                        listOf(
                            "[slot=\"nsfw-banner\"]",
                            // Blocking overlays go only once the script has marked them
                            // as dismissed: Reddit has loaded posts behind them and the overlay
                            // itself is explicitly about NSFW. Any other modal or backdrop stays, and
                            // so does the gate on an empty page, so the person can answer Reddit's
                            // own age question.
                            "#blocking-modal[${EngineMarks.nsfwDismissed}]",
                            "#nsfw-qr-dialog[${EngineMarks.nsfwDismissed}]",
                            "[role=\"dialog\"][${EngineMarks.nsfwDismissed}]",
                            // Marked only when it holds no media (qWrapsMedia).
                            "#configured-xpromo-blocking_xpromo_nsfw_blocking[${EngineMarks.nsfwDismissed}]",
                            "#configured-xpromo-blocking_xpromo_nsfw_blocking_desktop[${EngineMarks.nsfwDismissed}]",
                            "#configured-xpromo-blocking_xpromo_nsfw_blocking_desktop_cms[${EngineMarks.nsfwDismissed}]",
                            "body > div[${EngineMarks.nsfwDismissed}]",
                            "shreddit-blurred-container[${EngineMarks.unblurred}] [slot=\"blurred\"]",
                            "shreddit-blurred-container[${EngineMarks.unblurred}] [slot=\"blur-toggle\"]",
                            // Only marked parts inside the in-post gate go, never the gate host: its
                            // default slot holds the post's media.
                            "xpromo-nsfw-blocking-container [${EngineMarks.nsfwDismissed}]",
                            "community-barrier[${EngineMarks.nsfwDismissed}]",
                            "faceplate-tracker[source*=\"nsfw\"][${EngineMarks.nsfwDismissed}]",
                            "shreddit-async-loader[bundlename*=\"nsfw_blocking\"][${EngineMarks.nsfwDismissed}]",
                            "shreddit-async-loader[bundlename*=\"nsfw-blocking\"][${EngineMarks.nsfwDismissed}]",
                            "shreddit-async-loader[bundlename*=\"nsfw_modal\"][${EngineMarks.nsfwDismissed}]",
                        ),
                    // Display only: reveals what Reddit already loaded. It never presses Reddit's own
                    // age, consent or "View Community" buttons and never writes Reddit's preferences,
                    // so a signed-in account's settings are only ever changed by the person.
                    js =
                        """
                        // NSFW only on explicit signals: a barrier attribute, or heading/button text.
                        // Community names and descriptions are never read, so a private community
                        // called r/maturegamers keeps its explanation.
                        // An nsfw-named flag counts only when it is on (nsfw="false" is not NSFW); a kind
                        // or id value counts only when it does not also name a quarantine, private or
                        // banned barrier; free-form source and testid values need nsfw or over-18.
                        var qIsNsfwAttr=function(an,av){
                          av=(av||'').trim();
                          if(/${NSFW_BARRIER_ATTR_PATTERN}/i.test(an))return /${NSFW_FLAG_ON_PATTERN}/i.test(av);
                          if(/${NON_NSFW_BARRIER_PATTERN}/i.test(av))return false;
                          if(/^(type|reason|barrier-type|variant|kind)$/i.test(an))return /${NSFW_BARRIER_ATTR_PATTERN}/i.test(av);
                          if(/^(source|data-testid)$/i.test(an))return /${NSFW_ID_VALUE_PATTERN}/i.test(av);
                          return false;
                        };
                        var qIsNsfwBarrier=function(h){
                          var at=h.attributes||[];
                          for(var a=0;a<at.length;a++){
                            if(qIsNsfwAttr(at[a].name||'',at[a].value))return true;
                          }
                          var roots=h.shadowRoot?[h,h.shadowRoot]:[h];
                          for(var r=0;r<roots.length;r++){
                            var els=roots[r].querySelectorAll('h1,h2,h3,[slot="title"],[slot="heading"],button,[role="button"]');
                            for(var i=0;i<els.length;i++){
                              if(/${NSFW_BARRIER_TEXT_PATTERN}/i.test(els[i].textContent||''))return true;
                            }
                          }
                          return false;
                        };
                        // Only dismiss a barrier or blocking dialog when Reddit has already loaded
                        // posts outside it; an empty page keeps Reddit's own button to continue.
                        var qHasLoadedPosts=function(){
                          var ps=document.querySelectorAll('shreddit-post,[slot="text-body"],shreddit-post-text-body');
                          for(var i=0;i<ps.length;i++){
                            if(!ps[i].closest('community-barrier,#blocking-modal,#nsfw-qr-dialog,[role="dialog"],dialog'))return true;
                          }
                          return false;
                        };
                        var qLoaded=qHasLoadedPosts();
                        if(qLoaded)document.documentElement.setAttribute('${EngineMarks.nsfwContent}','1');
                        else document.documentElement.removeAttribute('${EngineMarks.nsfwContent}');
                        var qHideNow=function(e){
                          if(e&&e.style){if(e.style.setProperty)e.style.setProperty('display','none','important');else e.style.display='none';}
                        };
                        // A gate counts as NSFW only on an explicit signal: its own tag, an id, source or
                        // bundle name that says nsfw, or an NSFW heading or button (qIsNsfwBarrier).
                        var qNsfwInside='xpromo-nsfw-blocking-container,#nsfw-qr-dialog,[id^="configured-xpromo"][id*="nsfw"],faceplate-tracker[source*="nsfw"],shreddit-async-loader[bundlename*="nsfw"]';
                        var qIsNsfwGate=function(h){
                          if(!h||!h.getAttribute)return false;
                          if(h.tagName==='XPROMO-NSFW-BLOCKING-CONTAINER')return true;
                          if(/nsfw/i.test(h.id||'')||/nsfw/i.test(h.getAttribute('source')||'')||/nsfw/i.test(h.getAttribute('bundlename')||''))return true;
                          if(qIsNsfwBarrier(h))return true;
                          return !!(h.querySelector&&h.querySelector(qNsfwInside));
                        };
                        // qDismissed and qNew cover only gates newly dismissed in this scan: an older,
                        // already hidden gate never lets a later, unrelated backdrop go.
                        var qDismissed=false;
                        var qNew=[];
                        // An element that holds the post's media (or the in-post gate around it) is
                        // never marked: hiding it would leave an empty box where the media goes.
                        var qWrapsMedia=function(h){
                          if(h.matches&&h.matches('[slot="post-media-container"]'))return true;
                          return !!(h.querySelector&&h.querySelector('xpromo-nsfw-blocking-container,[slot="post-media-container"],shreddit-embed,shreddit-player,shreddit-player-2,shreddit-aspect-ratio,gallery-carousel,video,iframe'));
                        };
                        var qMark=function(e){e.setAttribute('${EngineMarks.nsfwDismissed}','1');qNew.push(e);qDismissed=true;};
                        if(qLoaded)document.querySelectorAll('community-barrier,xpromo-nsfw-blocking-container,faceplate-tracker[source*="nsfw"],#blocking-modal,#nsfw-qr-dialog,[id^="configured-xpromo"][id*="nsfw"],shreddit-async-loader[bundlename*="nsfw"],shreddit-async-loader[bundlename*="barrier"]').forEach(function(h){
                          if(h.getAttribute('${EngineMarks.nsfwDismissed}'))return;
                          if(h.tagName==='XPROMO-NSFW-BLOCKING-CONTAINER'){
                            // The gate wraps the post itself: only its overlay goes, and the wrapped
                            // content is shown through a slot.
                            if(h.shadowRoot){
                              if(!h.shadowRoot.querySelector('slot')){
                                try{h.shadowRoot.appendChild(document.createElement('slot'));}catch(e){}
                              }
                              h.shadowRoot.querySelectorAll('.prompt,.overlay,.bg-scrim,.viewInApp').forEach(function(o){
                                // A wrapper around the default slot holds the media itself.
                                if(o.querySelector('slot:not([name])'))return;
                                o.setAttribute('${EngineMarks.nsfwDismissed}','1');
                                qHideNow(o);
                              });
                            }
                            h.querySelectorAll('.prompt,.overlay,.bg-scrim,.viewInApp').forEach(function(o){
                              if(!o.querySelector('shreddit-post,[slot="text-body"]')&&!qWrapsMedia(o))o.setAttribute('${EngineMarks.nsfwDismissed}','1');
                            });
                          }
                          var hasUi=h.children.length>0||(h.shadowRoot&&h.shadowRoot.children.length>0);
                          if(!hasUi)return;
                          if(h.id==='blocking-modal'||h.id==='nsfw-qr-dialog'){
                            var dlg=h.closest('[role="dialog"]')||h;
                            // Reddit also uses #blocking-modal for quarantine and other notices.
                            if(!qIsNsfwGate(h)&&!qIsNsfwGate(dlg))return;
                            if(!dlg.querySelector('shreddit-post,[slot="text-body"]')){
                              qMark(dlg);
                              qHideNow(dlg);
                            }
                          }else if(h.tagName==='COMMUNITY-BARRIER'){
                            // A private, banned or quarantined community keeps its explanation.
                            if(!qIsNsfwBarrier(h))return;
                            qMark(h);
                            qHideNow(h);
                          }else if(h.tagName==='XPROMO-NSFW-BLOCKING-CONTAINER'){
                            // The host stays: only its shadow prompt went above.
                          }else if(qIsNsfwGate(h)&&!h.querySelector('shreddit-post,[slot="text-body"]')&&!qWrapsMedia(h)){
                            qMark(h);
                          }
                        });
                        // A modal the person still has to answer: visible, not one this tweak dismissed,
                        // and not itself an NSFW gate.
                        var qOpenModalSel='dialog[open],[role="dialog"],[role="alertdialog"],[aria-modal="true"],faceplate-dialog,faceplate-modal[open],#blocking-modal,#nsfw-qr-dialog';
                        var qIsOpenModal=function(m){
                          if(m.getAttribute('${EngineMarks.nsfwDismissed}')||(m.closest&&m.closest('[${EngineMarks.nsfwDismissed}]')))return false;
                          if(!m.getClientRects().length)return false;
                          return !qIsNsfwGate(m);
                        };
                        // True when the backdrop wraps, or sits right next to, a gate dismissed in this scan.
                        var qNextToNew=function(d){
                          for(var j=0;j<qNew.length;j++){
                            var g=qNew[j],top=g;
                            while(top.parentElement&&top.parentElement!==document.body)top=top.parentElement;
                            if(d.contains(g)||d.nextElementSibling===top||d.previousElementSibling===top)return true;
                          }
                          return false;
                        };
                        // A blurred backdrop goes only with an NSFW gate: it holds one, or it wraps or sits
                        // next to a gate dismissed in this scan. It never goes while it, or the page, still
                        // shows another open modal (login, report, share, quarantine).
                        if(qLoaded)document.querySelectorAll('body > div[style*="backdrop-filter"],body > div[style*="blur(4px)"]').forEach(function(d){
                          if(d.getAttribute('${EngineMarks.nsfwDismissed}')||d.querySelector('shreddit-post,[slot="text-body"]'))return;
                          var inner=d.querySelectorAll(qOpenModalSel);
                          for(var k=0;k<inner.length;k++){if(qIsOpenModal(inner[k]))return;}
                          var ownGate=qIsNsfwGate(d);
                          if(!ownGate){
                            if(!qDismissed)return;
                            if(!qNextToNew(d))return;
                            var open=document.querySelectorAll(qOpenModalSel);
                            for(var i=0;i<open.length;i++){if(qIsOpenModal(open[i]))return;}
                          }
                          d.setAttribute('${EngineMarks.nsfwDismissed}','1');
                        });
                        // Reveal through attributes and inline styles only: no component property or
                        // method of Reddit's is written or called.
                        var qRevSeen=keep.nsfwRevSeen||(keep.nsfwRevSeen=new WeakSet());
                        document.querySelectorAll('shreddit-post[nsfw],shreddit-post [slot="text-body"],shreddit-post-text-body,[data-post-click-location="text-body"]').forEach(function(p){
                          if(p.tagName==='SHREDDIT-POST'){
                            p.removeAttribute('nsfw');
                            p.removeAttribute('blurred');
                            p.removeAttribute('is-blurred');
                            p.removeAttribute('embed-obscured');
                          }else{
                            var isHidden=p.hasAttribute&&p.hasAttribute('hidden');
                            if(!isHidden&&qRevSeen.has(p)&&(!p.style||p.style.display!=='none'))return;
                            if(isHidden)p.removeAttribute('hidden');
                            qRevSeen.add(p);
                          }
                          if(p.style){
                            if(p.style.display==='none')p.style.display='';
                            p.style.filter='none';
                            p.style.webkitFilter='none';
                            p.style.opacity='1';
                            p.style.visibility='visible';
                          }
                        });
                        document.querySelectorAll('shreddit-blurred-container:not([reason="spoiler"])').forEach(function(p){
                          if(p.getAttribute('${EngineMarks.unblurred}')==='1'&&p.getAttribute('mode')==='revealed'&&!p.hasAttribute('blurred')&&!p.hasAttribute('is-blurred'))return;
                          p.removeAttribute('nsfw');
                          p.removeAttribute('blurred');
                          p.removeAttribute('is-blurred');
                          p.removeAttribute('embed-obscured');
                          p.setAttribute('mode','revealed');
                          p.setAttribute('${EngineMarks.unblurred}','1');
                          var rev=p.querySelector('[slot="revealed"],[slot="text-body"],shreddit-post-text-body,[data-post-click-location="text-body"],[property="schema:articleBody"]');
                          if(!rev){
                            for(var i=0;i<p.children.length;i++){
                              var c=p.children[i];
                              var sl=c.getAttribute&&c.getAttribute('slot');
                              if(sl!=='blurred'&&sl!=='blur-toggle'&&c.tagName!=='TEMPLATE'){rev=c;break;}
                            }
                          }
                          if(rev){
                            if(rev.hasAttribute&&rev.hasAttribute('hidden'))rev.removeAttribute('hidden');
                            if(rev.style){
                              rev.style.setProperty('display','block','important');
                              rev.style.setProperty('filter','none','important');
                              rev.style.setProperty('opacity','1','important');
                              rev.style.setProperty('visibility','visible','important');
                            }
                          }
                          var blr=p.querySelector('[slot="blurred"]');
                          if(blr&&blr.style){blr.style.setProperty('display','none','important');}
                          if(p.shadowRoot){
                            p.shadowRoot.querySelectorAll('.blurred,[class*="blur"],slot').forEach(function(s){
                              if(s.style){s.style.filter='none';s.style.webkitFilter='none';s.style.backdropFilter='none';}
                              if(s.tagName==='SLOT'){
                                var sn=s.getAttribute('name');
                                if(sn==='blurred'||sn==='blur-toggle'){s.style.display='none';}
                                else if(!sn||sn==='revealed'){s.style.display='block';}
                              }
                            });
                          }
                          if(p.style){p.style.filter='none';p.style.webkitFilter='none';}
                        });
                        document.querySelectorAll('faceplate-img.thumbnail-blur').forEach(function(img){
                          img.classList.remove('thumbnail-blur');
                          if(img.style){img.style.filter='none';img.style.webkitFilter='none';}
                        });
                        document.querySelectorAll('community-highlight-card').forEach(function(c){
                          c.removeAttribute('is-blurred');
                        });
                        document.querySelectorAll('devvit2-blur-gate').forEach(function(g){
                          g.removeAttribute('blur');
                        });
                        """.trimIndent(),
                )
            }
        }

private fun escapeJs(text: String): String =
    buildString {
        append('"')
        text.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("")
                else -> append(ch)
            }
        }
        append('"')
    }

/** Regex source matching the whole text, whichever apostrophe the site uses; a trailing `*` means "starts with". */
internal fun labelPattern(labels: List<String>): String {
    if (labels.isEmpty()) return ""
    val body =
        labels.joinToString("|") { label ->
            val prefix = label.endsWith("*")
            val escaped =
                label
                    .removeSuffix("*")
                    .replace(Regex("[.*+?^$()|\\[\\]\\\\{}]")) { "\\" + it.value }
                    .replace("'", "['’]")
            if (prefix) "$escaped.*" else escaped
        }
    return "^[·•\\s]*(?:$body)[·•\\s]*$"
}

/**
 * A finger with no touch event for this long counts as lifted, so a touchend the page never got
 * cannot hold the engine's scans back for good.
 */
internal const val ENGINE_TOUCH_LOST_MS: Int = 2500

/**
 * How long after the person's last touch or wheel event a fling can still be coasting. Scroll
 * events after that come from the page itself and no longer hold a scan back, so a page that keeps
 * scrolling on its own is still scanned.
 */
internal const val ENGINE_FLING_MAX_MS: Int = 5000

/**
 * Once pull-to-refresh is off (the page is scrolled down), the way back to the top is checked only
 * after scrolling has been still for this long, instead of on every scroll event.
 */
internal const val ENGINE_PTR_SETTLE_MS: Int = 150

/**
 * At most this many hides wait for their element to leave the screen. Beyond that an element is
 * hidden at once, as every element was before hides could wait.
 */
internal const val ENGINE_PENDING_HIDES_MAX: Int = 32

/** A switch whose script throws this many times on one page is paused for that page. */
internal const val RULE_FAILS_MAX: Int = 3

/** The over-match check runs at most this often, so a busy feed pays for it rarely. */
internal const val RULE_GUARD_GAP_MS: Int = 8000

/** Below this many posts on screen, a switch hiding most of them proves nothing. */
internal const val RULE_GUARD_MIN_POSTS: Int = 6

/**
 * Switches whose job is to hide many posts (a whole feed, every video), so only the structural
 * check applies to them: they are paused for hiding the page itself, never for hiding most posts.
 */
internal val RULE_GUARD_LENIENT: Set<SiteTweak> =
    setOf(
        SiteTweak.XHideForYou,
        SiteTweak.XHideVideos,
        SiteTweak.XDiscoverMore,
        SiteTweak.InstagramHideVideos,
        SiteTweak.InstagramSuggested,
        SiteTweak.InstagramExplore,
    )

private val ENGINE_JS =
    """
    (function(){
      // A document-start script runs once per document and leaves nothing on window. Only the
      // fallback that runs after load (where it may run again) keeps a guard, under a symbol key.
      var guard=Symbol.for('${EngineMarks.guard}');
      if(window[guard])return;
      if(document.readyState!=='loading'){try{Object.defineProperty(window,guard,{value:true})}catch(e){}}
      // Page scripts may later wrap console, timers or listeners (error reporters, zone.js); the
      // engine keeps the originals so its bridge messages and callbacks never pass through them. They
      // are bound here, once: a later .call or .apply is a function the page can replace as well.
      var nDebug=console.debug.bind(console);
      var nPost=function(m){try{nDebug(m)}catch(e){}};
      // The messages carry a secret of this page. They stand here and not in the functions that send
      // them, because a page can read the text of a function that calls one of its own.
      var nSay={stats:__BRIDGE_STATS__,paused:__BRIDGE_PAUSED__,stale:__BRIDGE_STALE__,ptrOn:__BRIDGE_PTR_1__,ptrOff:__BRIDGE_PTR_0__,saved:__BRIDGE_BM_TAP__,nsfw:__BRIDGE_NSFW_NOTE__};
      var nLater=window.setTimeout.bind(window);
      var nFrame=window.requestAnimationFrame?window.requestAnimationFrame.bind(window):function(f){return nLater(f,16)};
      var nIdle=window.requestIdleCallback?window.requestIdleCallback.bind(window):null;
      var nMicro=window.queueMicrotask?window.queueMicrotask.bind(window):function(f){Promise.resolve().then(f)};
      var nListen=window.addEventListener.bind(window);
      var NObserver=window.MutationObserver;
      // State that has to outlive one scan (site scripts keep theirs here, never on window).
      var keep={};
      // Elements the engine hid, so later scans skip them; nothing is written on the element.
      var hiddenEls=new WeakSet();
      // Hides that wait for their element to leave the screen (see hide below). They already count
      // as hidden for every scan; the set is bounded and drops an element once it is disconnected.
      var pendingHides=new Set();
      // Blanked elements above the screen (see hideNow), removed once they are below it.
      var blankedAbove=new Set();
      // What this page has shown and lost so far, as five numbers for the app: ads hidden (a), other
      // things hidden (x), posts seen (p), swipes to a next video stopped (s), and whether everything
      // left in the feed is hidden (e). Never an address or a word of the page.
      var counts={a:0,x:0,p:0,s:0,e:0},sentStats='0,0,0,0,0',statsTimer=0;
      var report=function(){
        if(statsTimer)return;
        statsTimer=nLater(function(){
          statsTimer=0;
          var m=[counts.a,counts.x,counts.p,counts.s,counts.e].join(',');
          if(m===sentStats)return;
          sentStats=m;
          nPost(nSay.stats+':'+m);
        },900);
      };
      var swipeStopped=function(){counts.s++;report();};
      var setCaughtUp=function(on){var v=on?1:0;if(counts.e!==v){counts.e=v;report();}};
      // Whether each waiting element may be a whole post, for the safety check run again before it hides.
      var pendingAllow=new WeakMap();
      try{
    __INIT_JS__
      }catch(e){}
      // Each switch's stylesheet is kept apart, so a switch can be paused without the others.
      var baseCss=__CSS__,ruleCss=__RULECSS__,ruleSel=__RULESEL__,ruleIds=__RULEIDS__,ruleLenient=__RULELENIENT__;
      // Per rule: 'a' for an ad switch, 'x' for any other, 'l' for a public list's rule.
      var ruleKinds=__RULEKINDS__;
      // Shadow-root styles are held weakly, so a removed shadow tree is never kept alive by this list.
      var paused={},ruleFails={},shadowStyleRefs=[],lastGuard=0;
      __PROCEDURAL_JS__
      var NWeakRef=window.WeakRef;
      var buildCss=function(){
        var out=baseCss;
        for(var ci=0;ci<ruleCss.length;ci++){if(!paused[ci]&&ruleCss[ci])out+=(out?' ':'')+ruleCss[ci];}
        return out;
      };
      var css=buildCss();
      var postSel=__POSTSEL__,cellSel=__CELLSEL__,moduleSel=__MODULESEL__,listSel=__LISTSEL__,excludeSel=__EXCLUDESEL__;
      // Rows of a list that re-uses its elements, and each switch's test for them: [rule, test].
      var rowSel=__ROWSEL__,rowUnitSel=__ROWUNITSEL__,rowTests=__ROWTESTS__;
      var hideMetrics=__HIDEMETRICS__;
      var rx=function(s){return s?new RegExp(s,'i'):null};
      var postLabels=rx(__POSTLABELS__),adLabels=rx(__ADLABELS__),headingLabels=rx(__HEADINGLABELS__),tabLabels=rx(__TABLABELS__),prompts=rx(__PROMPTS__),buttons=rx(__BUTTONS__);
      var accountNotice=rx(__ACCOUNTNOTICE__);
      var styleEl=null;
      // The site's own code failed to load: it shipped new files and removed the ones this page
      // still asks for, so taps that need them do nothing. Reported once; the app reloads the page.
      try{
        var codeRx=new RegExp(__CODEHOSTRX__,'i'),staleSent=false;
        var reportStale=function(){if(staleSent||navigator.onLine===false)return;staleSent=true;nPost(nSay.stale);};
        nListen('error',function(ev){
          try{var t=ev.target;if(t&&t.tagName==='SCRIPT'&&codeRx.test(t.src||''))reportStale();}catch(e){}
        },true);
        nListen('unhandledrejection',function(ev){
          try{
            var r=ev.reason,m=r?((r.name||'')+' '+(r.message||'')):'';
            if(/ChunkLoadError|Loading (CSS )?chunk \S+ failed|dynamically imported module|Importing a module script failed/i.test(m))reportStale();
          }catch(e){}
        },true);
      }catch(e){}
      // A site redesign must cost one switch, never the page: a switch whose script keeps throwing,
      // or whose selectors start matching the page itself or most of the feed, is paused for this
      // page and reported, and every other switch keeps working.
      var pauseRule=function(i){
        if(paused[i])return;
        paused[i]=1;
        css=buildCss();
        try{if(styleEl)styleEl.textContent=css;}catch(e){}
        shadowStyleRefs=shadowStyleRefs.filter(function(r){
          var st=r.deref();
          if(!st||!st.isConnected)return false;
          try{st.textContent=css}catch(e){}
          return true;
        });
        nPost(nSay.paused+':'+ruleIds[i]);
      };
      var ruleFail=function(i){
        ruleFails[i]=(ruleFails[i]||0)+1;
        if(ruleFails[i]>=$RULE_FAILS_MAX)pauseRule(i);
      };
      // The page itself, or a wrapper around its main content (an app root, say).
      var isPageRoot=function(el){
        if(el===document.body||el===document.documentElement||/^(MAIN|BODY|HTML)$/.test(el.tagName)||el.getAttribute('role')==='main')return true;
        return !!(el.querySelector&&el.querySelector('main,[role="main"]'));
      };
      // What people wrote or typed. A public-list rule that would hide any of it is dropped.
      var userTextSel='[data-testid="tweetText"],[data-testid="User-Name"],[data-testid="UserDescription"],$X_NEXT_TEXT,[slot="title"],[slot="text-body"],shreddit-post-text-body,shreddit-comment,.update-components-text,.feed-shared-text,.comments-comment-item,.status__content,textarea,[contenteditable]';
      var holdsMostOfMain=function(el){
        var main=document.querySelector('main,[role="main"]');
        if(!main||!main.contains(el))return false;
        var all=(main.textContent||'').length;
        return all>400&&(el.textContent||'').length>=all*0.8;
      };
      // A built-in selector is tested with the app; one from a public list is held to more.
      var unsafeListMatch=function(found){
        for(var k=0;k<found.length;k++){
          if(found[k].closest(userTextSel)||holdsMostOfMain(found[k]))return true;
        }
        return false;
      };
      var overMatches=function(found,posts,lenient){
        var withPosts=0;
        for(var k=0;k<found.length;k++){
          var el=found[k];
          if(isPageRoot(el))return true;
          if(lenient||!postSel)continue;
          var inner=el.matches(postSel)?1:el.querySelectorAll(postSel).length;
          if(posts>=4&&inner>=3&&inner*2>=posts)return true;
          withPosts+=inner;
        }
        return !lenient&&posts>=$RULE_GUARD_MIN_POSTS&&withPosts*5>=posts*4;
      };
      // On full-screen and sign-in pages only the page-root half applies (there is no feed to count).
      // Nothing is checked, and the gap is not used up, until the page has a body to look at.
      var guardRules=function(structuralOnly){
        var now=Date.now();
        if(!ruleSel.length||!document.body||now-lastGuard<$RULE_GUARD_GAP_MS)return;
        lastGuard=now;
        var posts=postSel&&!structuralOnly?document.querySelectorAll(postSel).length:0;
        for(var i=0;i<ruleSel.length;i++){
          if(paused[i])continue;
          for(var j=0;j<ruleSel[i].length;j++){
            // A selector this browser cannot parse is skipped here, as the stylesheet skips it.
            var found;
            try{found=document.querySelectorAll(ruleSel[i][j])}catch(e){continue}
            if(overMatches(found,posts,structuralOnly||!!ruleLenient[i])||(ruleIds[i]<0&&unsafeListMatch(found))){pauseRule(i);break}
            for(var f=0;f<found.length;f++)note(ruleKinds[i],found[f]);
          }
        }
      };
      var hasShadowDom=/(^|\.)reddit\.com$/.test(location.hostname);
      var isVirtualized=/(^|\.)(x|twitter)\.com$/.test(location.hostname);
      var foldsFeed=/(^|\.)instagram\.com$/.test(location.hostname);
      var seenVirtual=isVirtualized;
      // Full-screen video viewers (Reels, Stories, Shorts-style pages) and direct messages have no feed posts to filter,
      // and their DOM churns as each clip/message loads, so they only get the stylesheet and, except in messages, the prompt checks.
      var isImmersive=function(){return /^\/(reels?|stories|direct|messages|messaging|chat|shorts)(\/|$)|^\/[^\/]+\/reel(\/|$)|^\/i\/(chat|messages|mediaviewer)(\/|$)|^\/[^\/]+\/status\/\d+\/mediaviewer(\/|$)/i.test(location.pathname)};
      // Direct messages: whatever a link or a button there leads to, somebody sent it.
      var isMessages=function(){return /^\/(direct|messages|messaging|chat)(\/|$)|^\/i\/(chat|messages)(\/|$)/i.test(location.pathname||'')};
      // On one opened post's page: null elsewhere, '' where no post is label-checked, else the
      // opened post's id, so only that post is skipped and the replies are still checked.
      var detailRx=rx(__DETAILRX__);
      var postDetailId=function(){var m=detailRx&&detailRx.exec(location.pathname||'');return m?(m[1]||''):null};
      var isOpenedPost=function(p,id){
        if(p.getAttribute&&p.getAttribute('tabindex')==='-1')return true;
        return !!(p.querySelector&&p.querySelector('a[href${'$'}="/'+id+'"],a[href*="/'+id+'/"],a[href*="/'+id+'?"]'));
      };
      var tabPathRx=rx(__TABPATHRX__),askedRx=rx(__ASKEDRX__);
      var keepUpsell=function(b){try{return !!(__KEEPUPSELL__)}catch(e){return true}};
      var authRx=new RegExp(__AUTHRX__,'i');
      var isAuthPage=function(){return authRx.test(location.pathname||'')};
      // Only a page whose CSS or script reads the sign-in mark gets it on html.
      var authAttr=__AUTHATTR__;
      var syncAuthAttr=function(){
        if(!authAttr)return;
        try{
          var root=document.documentElement;
          if(!root)return;
          if(isAuthPage())root.setAttribute('${EngineMarks.auth}','1');
          else if(root.hasAttribute('${EngineMarks.auth}'))root.removeAttribute('${EngineMarks.auth}');
        }catch(e){}
      };
      syncAuthAttr();
      var deepActiveElement=function(){
        var a=document.activeElement;
        while(a&&a.shadowRoot&&a.shadowRoot.activeElement){a=a.shadowRoot.activeElement;}
        return a;
      };
      var isEditableFocused=function(){
        var a=deepActiveElement();
        if(!a)return false;
        if(a.isContentEditable)return true;
        var t=a.tagName;
        return t==='INPUT'||t==='TEXTAREA'||t==='SELECT';
      };
      var lastScroll=0;
      // The person's own input: whether a finger is on the screen, when the last touch or wheel
      // event came, and the path of the page the last touch began on.
      var touching=false,lastTouch=0,lastInput=0,touchedPath=null;
      var lastScan=0;
      var lastPtrState=null;
      var tapPost=null,tapAt=0;
      var checkedPrompts=new WeakSet();
      var checkedButtons=new WeakSet();
      var checkedHeadings=new WeakSet();
      // Each tab that went, with the words of the whole row of tabs it was in.
      var hiddenTabs=new WeakMap();
      // What went for its heading, with that heading (see showListsAgain).
      var headingBoxes=new Map();
      // On a page that names its list in a way we do not know, the list looks like a row as long as
      // it holds nothing else. Once a post turns up in such a box, it comes back and its heading is
      // looked at again, this time with the posts around it.
      var showListsAgain=function(){
        headingBoxes.forEach(function(h,box){
          if(!box.isConnected){headingBoxes.delete(box);return;}
          if(!postSel||!box.querySelector(postSel))return;
          headingBoxes.delete(box);
          pendingHides.delete(box);
          blankedAbove.delete(box);
          hiddenEls.delete(box);
          hiddenEls.delete(h);
          ['display','visibility','opacity','pointer-events'].forEach(function(p){box.style.removeProperty(p);});
        });
      };
      var checkedShadowHosts=new WeakSet();
      // The style the engine added to each shadow root, kept here instead of an id on the element.
      var shadowStyles=new WeakMap();
      var scannedPosts=new WeakMap();
      var markScroll=function(){lastScroll=Date.now()};
      // touchstart and touchmove mean a finger is down; touchend and touchcancel lift it unless
      // another finger stays. A touchmove also catches a finger whose touchstart was missed.
      var markTouch=function(ev){
        lastTouch=lastInput=Date.now();
        var type=ev.type;
        touching=type==='touchstart'||type==='touchmove'||!!(ev.touches&&ev.touches.length);
        if(type==='touchstart')touchedPath=location.pathname||'';
      };
      var markWheel=function(){lastInput=Date.now()};
      // Pull-to-refresh bridge. Some sites scroll an inner element, not the document (LinkedIn's
      // feed scrolls main#workspace many levels above the post text), so the scroller is found on
      // the whole event path, through shadow roots, with no depth cap.
      var ptrScrollers=[],ptrKnown=[],ptrBase=null,ptrRaf=0;
      var ptrNotMain=new WeakSet();
      var postPtr=function(allow){
        if(lastPtrState===allow)return;
        lastPtrState=allow;
        nPost(allow?nSay.ptrOn:nSay.ptrOff);
      };
      var docTop=function(){
        var se=document.scrollingElement||document.documentElement;
        return window.scrollY||window.pageYOffset||(se&&se.scrollTop)||(document.body&&document.body.scrollTop)||0;
      };
      var isDocScroller=function(n){return n===document||n===document.documentElement||n===document.body||n===document.scrollingElement};
      // A vertical scroll container that is currently scrolled down: checking scrollTop first avoids
      // forcing synchronous layout (scrollHeight/clientHeight/getComputedStyle) on every touchstart.
      var isVScroller=function(n){
        try{
          if((n.scrollTop||0)<=1)return false;
          var oy=getComputedStyle(n).overflowY;
          return oy==='auto'||oy==='scroll'||oy==='overlay';
        }catch(e){return false}
      };
      var eventPath=function(ev){
        var path=ev.composedPath?ev.composedPath():[];
        if(path&&path.length)return path;
        path=[];
        var n=ev.target;
        while(n){path.push(n);n=n.assignedSlot||n.parentNode||n.host;}
        return path;
      };
      // A scroller big enough to be the page's feed, still on screen. Once one leaves the top it is
      // remembered, so a touch on a fixed bar, nav or pill outside it never reports top while the
      // feed is mid-scroll.
      var ptrIsMain=function(n){
        try{
          if(!n.isConnected)return false;
          var r=n.getBoundingClientRect(),vh=window.innerHeight||0;
          return r.height>=vh*0.4&&r.bottom>0&&r.top<vh;
        }catch(e){return false}
      };
      var ptrRemember=function(n){
        if(ptrKnown.indexOf(n)>=0||ptrNotMain.has(n))return;
        if(!ptrIsMain(n)){ptrNotMain.add(n);return;}
        ptrKnown=ptrKnown.concat([n]).slice(-6);
      };
      var ptrAtTop=function(){
        if(docTop()>1)return false;
        for(var i=0;i<ptrScrollers.length;i++){if((ptrScrollers[i].scrollTop||0)>1)return false;}
        ptrKnown=ptrKnown.filter(ptrIsMain);
        for(var j=0;j<ptrKnown.length;j++){if((ptrKnown[j].scrollTop||0)>1)return false;}
        return true;
      };
      try{
        window.addEventListener('touchstart',function(ev){
          try{
            var base=!isAuthPage()&&!isImmersive();
            if(!base||docTop()>1){ptrBase=base;ptrScrollers=[];postPtr(false);return;}
            var path=eventPath(ev),scrollers=[];
            for(var i=0;i<path.length;i++){
              var n=path[i];
              if(!n||n.nodeType!==1||isDocScroller(n))continue;
              if(base&&n.matches&&n.matches('[role="dialog"],[aria-modal="true"],reddit-search-large'))base=false;
              if(isVScroller(n)){scrollers.push(n);if((n.scrollTop||0)>1)ptrRemember(n);}
            }
            // A touch on a fixed bar or pill has no scroller on its path: look up any inner scroller
            // under the middle of the screen once if not yet known (works on LinkedIn and any site
            // that adopts an inner scroll container).
            if(!scrollers.length&&!ptrKnown.length&&document.elementFromPoint){
              var mid=document.elementFromPoint((window.innerWidth||0)/2,(window.innerHeight||0)/2);
              while(mid&&!isDocScroller(mid)){
                if(mid.nodeType===1&&isVScroller(mid))ptrRemember(mid);
                mid=mid.nodeType===11?mid.host:(mid.assignedSlot||mid.parentNode);
              }
            }
            ptrScrollers=scrollers;
            ptrBase=base;
            postPtr(base&&ptrAtTop());
          }catch(e){}
        },{capture:true,passive:true});
        // Element scroll events do not bubble, so this listens in the capture phase: leaving the top
        // turns pull-to-refresh off at once, and it comes back on (once a frame) only when the
        // scrollers under the last touch, the remembered feed scrollers and the document are all at
        // the top again.
        //
        // Reading a scroller's position forces a layout when the page changed since the last frame,
        // and LinkedIn's feed changes on nearly every frame of a scroll. So the move away from the top
        // is checked on every event (pull-to-refresh must turn off at once), but once it is off, the
        // way back to the top is checked only when scrolling settles, which is before the next pull.
        var PTR_SETTLE_MS=$ENGINE_PTR_SETTLE_MS;
        var ptrTarget=null,ptrSettling=false;
        var ptrCheck=function(t){
          var top=isDocScroller(t)?docTop():((t&&t.scrollTop)||0);
          if(top>1){if(!isDocScroller(t)&&t&&t.nodeType===1)ptrRemember(t);postPtr(false);return;}
          if(lastPtrState!==false||ptrBase!==true||ptrRaf)return;
          ptrRaf=nFrame(function(){
            ptrRaf=0;
            try{if(ptrBase===true&&!isAuthPage()&&!isImmersive()&&ptrAtTop())postPtr(true);}catch(e){}
          });
        };
        var ptrSettle=function(){
          var wait=PTR_SETTLE_MS-(Date.now()-lastScroll);
          if(wait>0){nLater(ptrSettle,wait);return}
          ptrSettling=false;
          try{if(ptrTarget&&ptrTarget.isConnected!==false)ptrCheck(ptrTarget);}catch(e){}
        };
        document.addEventListener('scroll',function(ev){
          try{
            if(lastPtrState===false){
              ptrTarget=ev.target;
              if(!ptrSettling){ptrSettling=true;nLater(ptrSettle,PTR_SETTLE_MS);}
              return;
            }
            ptrCheck(ev.target);
          }catch(e){}
        },{capture:true,passive:true});
        window.addEventListener('scroll',markScroll,{capture:true,passive:true});
        window.addEventListener('touchmove',markScroll,{capture:true,passive:true});
        window.addEventListener('wheel',markScroll,{capture:true,passive:true});
        ['touchstart','touchmove','touchend','touchcancel'].forEach(function(t){nListen(t,markTouch,{capture:true,passive:true});});
        nListen('wheel',markWheel,{capture:true,passive:true});
        // A hide waiting for its element to leave the screen gets a scan once scrolling pauses.
        nListen('scroll',function(){if(pendingHides.size||blankedAbove.size)schedule();},{capture:true,passive:true});
        window.addEventListener('focusout',function(){schedule();},{capture:true,passive:true});
        // :has() is left out where the WebView cannot parse it, so a click never throws into the
        // page's error reporters.
        var hasSel=false;
        try{hasSel=!!(window.CSS&&CSS.supports&&CSS.supports('selector(:has(a))'));}catch(e){}
        var tapPostSel='article[data-testid="tweet"],shreddit-post,div.feed-shared-update-v2,div[data-id*="activity"],article,[role="article"],div[role="listitem"][componentkey^="update-card"]';
        var bmSel='[data-testid="bookmark"],button[aria-label="Save" i],button[aria-label="Bookmark" i],$X_NEXT_BOOKMARK_BUTTON,'+(hasSel?'div[role="button"]:has(svg[aria-label="Save" i]),':'')+'shreddit-post [slot*="save"]';
        var uPermalinkPathRx=/\/status\/\d+(?:[\/?#]|$)|^\/(?:[A-Za-z0-9._]+\/)?(?:p|reels?|tv)\/(?!audio\/)[A-Za-z0-9_-]+\/?$|^\/feed\/update\/urn:li:[A-Za-z_]+:\d+|^\/posts\/[^\/?#]+|\/comments\/[a-z0-9]+|^\/@[A-Za-z0-9_.-]+(?:\/post)?\/[A-Za-z0-9]+\/?$|^\/users\/[^\/]+\/statuses\/\d+/i;
        var uSaveLabelRx=/^(?:(?:\d[\d,.]*\s*[KMBkmb]?\s+bookmarks?[.,]?\s*)?(?:bookmark|save)(?:\s+(?:post|for later|to bookmarks))?)$/i;
        var resolveTapCard=function(start){
          var pick=null,vw=window.innerWidth||360,vh=window.innerHeight||800;
          for(var u=start;u&&u.nodeType===1;u=u.parentElement){
            var tag=u.tagName||'';
            if(/^(MAIN|BODY|HTML|NAV|HEADER|FOOTER|FORM)$/i.test(tag))break;
            var role=u.getAttribute&&u.getAttribute('role');
            if(role==='main'||role==='feed'||role==='navigation'||role==='banner'||role==='dialog')break;
            var times=u.querySelectorAll?u.querySelectorAll('time').length:0;
            if(times>2)break;
            var r=u.getBoundingClientRect();
            if(r.width>=Math.min(180,vw*0.5)&&r.height>=44&&r.height<=Math.max(1600,vh*2.5)){
              if(times>=1||role==='listitem'||role==='article'){pick=u;continue;}
              var as=u.querySelectorAll?u.querySelectorAll('a[href]'):[];
              for(var i=0;i<as.length;i++){
                var hp=(as[i].getAttribute('href')||'').replace(/^https?:\/\/[^\/]+/i,'').replace(/[?#].*$/,'');
                if(uPermalinkPathRx.test(hp)){pick=u;break;}
              }
            }
          }
          return pick;
        };
        var resolveSaveControl=function(start){
          var btn=start.closest?start.closest('button,[role="button"],[role="menuitem"]'):null;
          if(!btn||(btn.closest&&btn.closest('form')))return null;
          var lbl=(btn.getAttribute&&btn.getAttribute('aria-label'))||(btn.getAttribute&&btn.getAttribute('title'))||'';
          if(lbl&&uSaveLabelRx.test(lbl.trim()))return btn;
          var svg=btn.querySelector&&btn.querySelector('svg[aria-label]');
          if(svg&&uSaveLabelRx.test((svg.getAttribute('aria-label')||'').trim()))return btn;
          if(btn.getAttribute&&btn.getAttribute('role')==='menuitem'){
            var mt=(btn.textContent||'').replace(/\s+/g,' ').trim();
            if(mt&&mt.length<=24&&uSaveLabelRx.test(mt))return btn;
          }
          return null;
        };
        nListen('click',function(ev){
          try{
            if(!ev.isTrusted)return;
            var t=ev.target;
            if(!t||!t.closest)return;
            var p=t.closest(tapPostSel)||resolveTapCard(t);
            if(p){tapPost=p;tapAt=Date.now();}
            var bm=t.closest(bmSel)||resolveSaveControl(t);
            if(bm){nPost(nSay.saved);}
          }catch(e){}
        },{capture:true,passive:true});
        // On window in the capture phase, added at document start, so it is the first listener on
        // the event's path; the event then stops, so no page listener sees it or can answer it.
        nListen('${EngineMarks.tapEvent}',function(ev){
          try{
            var d=ev.detail;
            if(d&&typeof d==='object'&&tapPost&&tapPost.isConnected&&Date.now()-tapAt<6000)d.el=tapPost;
            ev.stopImmediatePropagation();
          }catch(e){}
        },true);
      }catch(e){}
      var ensureStyle=function(){
        try{
          if(!css||(styleEl&&styleEl.isConnected))return;
          styleEl=document.createElement('style');
          styleEl.textContent=css;
          (document.head||document.documentElement).appendChild(styleEl);
        }catch(e){}
      };
      var canHide=function(e,allowPost){
        if(!e||!e.style||e===document.body||e===document.documentElement)return false;
        if(/^(MAIN|BODY|HTML|HEADER|NAV|FOOTER)$/i.test(e.tagName))return false;
        var role=e.getAttribute&&e.getAttribute('role');
        if(role==='main'||role==='navigation'||role==='banner'||role==='contentinfo'||e.id==='main-content')return false;
        if(e.querySelector&&e.querySelector('[slot="text-body"],shreddit-post-text-body'))return false;
        if(!allowPost&&postSel&&e.querySelector&&e.querySelector(postSel))return false;
        if(allowPost&&postSel&&e.querySelectorAll&&e.querySelectorAll(postSel).length>1)return false;
        return true;
      };
      // True only when the element was actually hidden; callers mark the element hidden only then, so a
      // refused element is looked at again on a later scan.
      var collapseBox=function(el){
        el.style.setProperty('height','1px','important');
        el.style.setProperty('min-height','1px','important');
        el.style.setProperty('max-height','1px','important');
        el.style.setProperty('padding','0','important');
        el.style.setProperty('margin','0','important');
        el.style.setProperty('border','0','important');
        el.style.setProperty('overflow','hidden','important');
        el.style.setProperty('opacity','0','important');
        el.style.setProperty('pointer-events','none','important');
      };
      var collapseCell=function(e){
        collapseBox(e);
        for(var k=0;k<e.children.length;k++){
          var ch=e.children[k];
          collapseBox(ch);
          for(var g=0;g<ch.children.length;g++)ch.children[g].style.setProperty('display','none','important');
        }
      };
      var blankBox=function(el){
        el.style.setProperty('visibility','hidden','important');
        el.style.setProperty('opacity','0','important');
        el.style.setProperty('pointer-events','none','important');
      };
      // What a thing is, told by the post or the place it leads to; '' when it leads nowhere.
      var thingKey=function(el){
        if(!el||!el.querySelector)return '';
        var a=el.querySelector('a[href*="/status/"]');
        if(a)return 's:'+(a.getAttribute('href')||'');
        var links=el.querySelectorAll('a[href]');
        for(var li=0;li<links.length;li++){
          var lh=(links[li].getAttribute('href')||'').replace(/^https?:\/\/[^\/]+/i,'').replace(/[?#].*$/,'');
          if(uPermalinkPathRx.test(lh))return 'p:'+lh;
        }
        var h=el.querySelector('h2,[role="heading"]');
        if(h&&!h.closest('article')){var t=clean(h.textContent);if(t&&t.length<=60)return 'h:'+t.toLowerCase();}
        var u=el.querySelector('a[href^="/"]');
        if(u&&!el.querySelector('article'))return 'l:'+(u.getAttribute('href')||'');
        return '';
      };
      // The key something is counted by. A post, and any advert, is the same one under every address of
      // this page, since a site gives a photo or a menu over the feed an address of its own. A heading
      // or another link only says what it is on its own page.
      var countKey=function(k,isAd){return !k||isAd||/^[sp]:/.test(k)?k:(location.pathname||'')+'|'+k};
      // Remember path-scoped keys of X cells we collapsed so that if X's VirtualScroller unmounts
      // and later remounts them above the viewport while scrolling up, we re-collapse them in the
      // MutationObserver microtask before ResizeObserver sees a 1px -> 400px jump.
      var collapsedKeys=isVirtualized?new Set():null;
      var cellKey=function(el){var k=thingKey(el);return k?(location.pathname||'')+'|'+k:''};
      // Universal virtualized-row detection by inline/computed positioning physics, so scroll-safe
      // 1px collapse + in-viewport blanking works even if cellInnerDiv is renamed or another site
      // adopts a virtualized feed list.
      var isVirtualUnit=function(e){
        if(!e||e.nodeType!==1)return false;
        if(isVirtualized&&cellSel&&e.matches&&e.matches(cellSel))return true;
        var st=e.style;
        if(!st||(!st.transform&&!st.top&&st.position!=='absolute'))return false;
        if(e.closest&&e.closest('[role=dialog],[role=alertdialog],[aria-modal="true"],dialog,nav,header,footer'))return false;
        try{
          var cs=getComputedStyle(e);
          if(cs.position!=='absolute')return false;
          if((e.clientWidth||0)<180)return false;
          seenVirtual=true;
          if(!collapsedKeys)collapsedKeys=new Set();
          return true;
        }catch(x){return false}
      };
      var virtualUnitOf=function(e){
        if(!e||e.nodeType!==1)return null;
        if(cellSel&&e.closest){var fast=e.closest(cellSel);if(fast)return fast;}
        for(var u=e,d=0;u&&u.nodeType===1&&d<5;u=u.parentElement,d++){
          if(/^(MAIN|BODY|HTML)$/i.test(u.tagName))break;
          if(isVirtualUnit(u)){
            if(postSel&&u.querySelectorAll&&u.querySelectorAll(postSel).length>1)return null;
            return u;
          }
        }
        return null;
      };
      // The next element out, crossing shadow roots.
      var upOf=function(n){return n.parentElement||(n.getRootNode&&n.getRootNode().host)||null;};
      // An element the person can scroll up and down right now.
      var scrollsY=function(cs,n){return (cs.overflowY==='auto'||cs.overflowY==='scroll'||cs.overflowY==='overlay')&&n.scrollHeight>n.clientHeight;};
      // A top bar, bottom sheet or prompt in a dialog, or in a fixed or sticky layer, stays where it
      // is while the feed scrolls, so hiding it moves nothing the person is reading. The walk stops
      // at the element's own scroll container: content inside a scroller moves with it, however the
      // scroller itself is placed. LinkedIn's feed scrolls inside main#workspace, so a fixed shell
      // around that scroller must never make a post on screen count as a layer.
      var inLayer=function(e){
        if(e.closest&&e.closest('[role=dialog],[role=alertdialog],[aria-modal="true"],dialog'))return true;
        var own=getComputedStyle(e).position;
        if(own==='fixed'||own==='sticky')return true;
        for(var n=upOf(e);n&&n.nodeType===1&&n!==document.body&&n!==document.documentElement;n=upOf(n)){
          var cs=getComputedStyle(n);
          if(scrollsY(cs,n))return false;
          if(cs.position==='fixed'||cs.position==='sticky')return true;
        }
        return false;
      };
      // Hiding an element in the page's flow moves everything after it. That is unseen while the
      // element is fully below the screen, and while it is fully above, the browser's scroll
      // anchoring keeps the view still (only X's stylesheet turns overflow-anchor off). One on
      // screen would make the post being read jump, so it has to wait. It need not wait when it has
      // no size (already display:none, say), sits in a layer (see inLayer), or the person has not
      // touched this page yet (a new document, or a new path in a single-page site), so the first
      // screen still loads as clean as before.
      var movesView=function(e){
        if(touchedPath!==(location.pathname||''))return false;
        var r=e.getBoundingClientRect();
        if(r.width<=0||r.height<=0)return false;
        var vh=window.innerHeight||document.documentElement.clientHeight||0;
        if(r.bottom<=0||r.top>=vh)return false;
        return !inLayer(e);
      };
      // Instagram's list goes by where the things in it stand, so what goes from there keeps one pixel
      // in its place (see INSTAGRAM_FOLDS_POSTS). Everything else leaves the page.
      var keepsPlace=function(e){return foldsFeed&&!!e.closest('main,[role="main"]')&&!e.closest('nav,header,[role="dialog"]')};
      // Once the person has scrolled, an element that is fully above the screen (or, on X, above
      // its bottom) keeps its height and is only blanked: display:none above scrollTop shrinks the
      // content, so scroll anchoring would relayout at the moment the scroll comes to rest. Below
      // the screen and before the first touch it is still removed. A blanked element is removed
      // later, once scrolling back up has left it fully below the screen (see flushPending).
      var hideNow=function(e){
        pendingHides.delete(e);
        try{
          var moved=touchedPath===(location.pathname||'')||(window.scrollY||0)>40;
          var r=moved?e.getBoundingClientRect():null;
          if(r&&r.width>0&&r.height>0&&!inLayer(e)){
            var vh=window.innerHeight||document.documentElement.clientHeight||0;
            if((isVirtualized&&cellSel)||seenVirtual){
              if(r.top<vh){blankBox(e);return;}
            }else if(r.bottom<=0&&blankedAbove.size<$ENGINE_PENDING_HIDES_MAX){
              blankBox(e);
              blankedAbove.add(e);
              return;
            }
          }
        }catch(x){}
        if(keepsPlace(e)){collapseCell(e);return;}
        e.style.setProperty('display','none','important');
      };
      // Hides the waiting elements that have left the screen; a disconnected one is dropped. Every
      // position is read before anything is hidden, so the flush forces layout only once.
      var flushPending=function(){
        if(blankedAbove.size){
          var vhB=window.innerHeight||document.documentElement.clientHeight||0;
          var below=[];
          blankedAbove.forEach(function(e){
            if(!e.isConnected){blankedAbove.delete(e);return;}
            try{if(e.getBoundingClientRect().top>=vhB)below.push(e);}catch(x){}
          });
          below.forEach(function(e){
            blankedAbove.delete(e);
            if(keepsPlace(e))collapseCell(e);
            else e.style.setProperty('display','none','important');
          });
        }
        if(!pendingHides.size)return;
        var gone=[];
        pendingHides.forEach(function(e){
          if(!e.isConnected){pendingHides.delete(e);return;}
          try{if(movesView(e))return;}catch(x){}
          gone.push(e);
        });
        // The page may have changed the element since it was queued, so the safety checks run again;
        // one that fails is left alone and forgotten, so a later scan can look at it afresh.
        gone.forEach(function(e){
          if(!canHide(e,pendingAllow.get(e))){pendingHides.delete(e);hiddenEls.delete(e);return;}
          hideNow(e);
        });
      };
      var hide=function(e,allowPost){
        // In a list that re-uses its rows a style would stay behind for the next post, so a mark goes on.
        var ok=rowSel&&e&&e.closest&&e.closest(rowSel)?hideInRow(e,allowPost):hideEl(e,allowPost);
        if(ok)note(curKind,e);
        return ok;
      };
      var hideEl=function(e,allowPost){
        if(!canHide(e,allowPost))return false;
        var hideVirtual=function(){
          try{
            var cr=e.getBoundingClientRect();
            var vh=window.innerHeight||document.documentElement.clientHeight||0;
            if(cr.height>4&&(cr.top<-4||((window.scrollY||0)>40&&cr.top<vh))){
              blankBox(e);
              return true;
            }
          }catch(x){}
          collapseCell(e);
          if(collapsedKeys){
            var ck=cellKey(e);
            if(ck){
              if(collapsedKeys.size>200)collapsedKeys.clear();
              collapsedKeys.add(ck);
            }
          }
          return true;
        };
        if(isVirtualized&&cellSel&&e.matches&&e.matches(cellSel)){
          return hideVirtual();
        }
        if(isVirtualUnit(e))return hideVirtual();
        // Everything else, once the person has touched this page: queue it. The flush at the end of
        // the scan reads every queued position first and then hides the ones off screen, so a scan
        // never forces a layout per hide. One on screen keeps waiting and goes on a later scan, once
        // it has left the screen. It counts as hidden at once, so callers mark it as before. Before
        // the first touch, or when the queue is full, the element hides now, as before.
        if(touchedPath===(location.pathname||'')&&(pendingHides.has(e)||pendingHides.size<$ENGINE_PENDING_HIDES_MAX)){
          pendingHides.add(e);
          pendingAllow.set(e,!!allowPost);
          return true;
        }
        hideNow(e);
        return true;
      };
      // Counts one hidden thing once, however often a scan or a remounted copy comes by it again, and
      // answers whether it counted now. A part of a post counts as its post. A list's rule counts as
      // an ad when it hides a post. A re-used row counts again only once it holds something else.
      var noted=new WeakMap(),notedKeys=new Set(),curKind='x';
      var note=function(kind,e){
        try{
          if(!kind||!e||e.nodeType!==1)return false;
          var unit=(rowSel&&((rowUnitSel&&e.closest(rowUnitSel))||e.closest(rowSel)))||(cellSel&&e.closest(cellSel))||(postSel&&(e.closest(postSel)||e.querySelector(postSel)))||null;
          var el=unit||e,inRow=!!(rowSel&&el.closest(rowSel));
          if(kind==='l')kind=unit?'a':'x';
          var k=thingKey(el);
          if(!k&&inRow){k=rowKeyOf(el);if(k)k='r:'+k;}
          if(inRow?noted.get(el)===kind+k:noted.has(el))return false;
          noted.set(el,kind+k);
          if(k){
            k=kind+countKey(k,kind==='a');
            if(notedKeys.has(k))return false;
            if(notedKeys.size>3000)notedKeys.clear();
            notedKeys.add(k);
          }else if(inRow)return false;
          counts[kind]++;
          report();
          return true;
        }catch(x){return false}
      };
      // Lists that re-use their rows: which rows, or posts in them, a switch hides (LiveWebRowMarks.kt).
    __ROWMARKS_JS__
      // Feed posts that have been in the middle of the screen, each counted once. Not on one post's
      // own page, in messages, in a full-screen video or while signing in.
      var postEye=null,eyed=new WeakSet(),seenKeys=new Set();
      var countsPosts=function(){return !isImmersive()&&!isAuthPage()&&postDetailId()===null};
      var watchPosts=function(posts){
        if(!window.IntersectionObserver)return;
        if(!postEye){
          postEye=new IntersectionObserver(function(entries){
            for(var i=0;i<entries.length;i++){
              var p=entries[i].target;
              if(!entries[i].isIntersecting||hiddenEls.has(p)||entries[i].boundingClientRect.height<40)continue;
              if(rowMark&&p.closest('['+rowMark+']'))continue;
              // A re-used row keeps being watched, since the next post in it is another post.
              var inRow=!!(rowSel&&p.closest(rowSel)),k=countKey(thingKey(p));
              if(!inRow||!k)postEye.unobserve(p);
              // A row that is still empty is looked at again by the next scan.
              if(inRow&&!k){eyed.delete(p);continue;}
              if(k){
                if(seenKeys.has(k))continue;
                if(seenKeys.size>3000)seenKeys.clear();
                seenKeys.add(k);
              }
              counts.p++;
              report();
            }
          },{rootMargin:'-30% 0px -30% 0px',threshold:0});
        }
        posts.forEach(function(p){
          // A post inside another one is a part of it.
          if(eyed.has(p)||(postSel&&p.parentElement&&p.parentElement.closest(postSel)))return;
          eyed.add(p);
          postEye.observe(p);
        });
      };
      // The posts among what the site just added, at once: a scan waits for the scrolling to rest, and
      // by then a post can have come and gone. Asks for no position, so it costs the scrolling nothing.
      var watchAdded=function(records){
        if(!postSel||!countsPosts())return;
        var found=[];
        records.forEach(function(rec){
          [].forEach.call(rec.addedNodes||[],function(n){
            if(!n||n.nodeType!==1)return;
            if(n.matches(postSel))found.push(n);
            if(n.firstElementChild)[].push.apply(found,n.querySelectorAll(postSel));
          });
        });
        if(found.length)watchPosts(found);
      };
      var clean=function(t){return (t||'').replace(/[\u200B-\u200D\uFEFF\u00A0]/g,' ').trim()};
      var bar=function(e){
        // Climb only through wrappers that hold nothing else clickable: a site header that also has
        // the menu or search must stay, so stop at it.
        var clickable='a,button,input,select,textarea,[role=button],[role=search],[role=navigation]';
        while(e.parentElement&&e.parentElement!==document.body&&(e.parentElement.clientHeight||0)<=120&&!/^(HEADER|NAV|FOOTER)$/.test(e.parentElement.tagName)&&!/header|footer|nav/i.test(e.parentElement.tagName)&&e.parentElement.getAttribute('role')!=='navigation'&&!e.parentElement.querySelector('nav,header,footer,[role="navigation"]')&&e.parentElement.querySelectorAll(clickable).length<=1){e=e.parentElement}
        return e;
      };
      // Notices that also explain something to the person (Reddit's community barrier and its NSFW
      // gate): an app prompt inside one hides only its own button.
      var noticeSel='community-barrier,xpromo-nsfw-blocking-container,#blocking-modal,#nsfw-qr-dialog,[id*="nsfw"],shreddit-async-loader[bundlename*="nsfw"],shreddit-async-loader[bundlename*="barrier"]';
      // Walks out through every shadow root, so a banner nested in a gate's shadow root counts too.
      var inNotice=function(b,host,d){
        try{
          var chain=[b,host];
          for(var c=0;c<chain.length;c++){
            var n=chain[c];
            while(n){
              if(n.closest&&n.closest(noticeSel))return true;
              var r=n.getRootNode&&n.getRootNode();
              n=r&&r.host;
            }
          }
          return !!(d&&d.querySelector(noticeSel));
        }catch(e){return true}
      };
      var uAppHrefRx=/^(?:intent|market|itms-apps):\/\/|play\.google\.com\/store\/apps|apps\.apple\.com\/|(?:^|\.)(?:onelink\.me|app\.link|adjust\.com|branch\.io)(?:\/|$)/i;
      var scanPromptsInRoot=function(root,host){
        if(!prompts||isMessages())return;
        root.querySelectorAll('button,a,[role=button]').forEach(function(b){
          if(checkedPrompts.has(b)||hiddenEls.has(b))return;
          // A row of a re-used list is up to the switch's own row test.
          if(rowSel&&b.closest&&b.closest(rowSel))return;
          var rawP=b.textContent;
          var href=(b.getAttribute&&b.getAttribute('href'))||'';
          var isAppDest=!!(href&&uAppHrefRx.test(href));
          var matchesText=!!(rawP&&rawP.length<=50&&prompts.test(clean(rawP)));
          if(!matchesText&&!isAppDest){checkedPrompts.add(b);return;}
          // In a post, also one that is shown in a dialog, but not in a dialog inside a post.
          var inPost=isAppDest&&!matchesText&&b.closest&&b.closest('article,[role="article"]');
          if(inPost&&!inPost.contains(b.closest('[role=dialog]'))){checkedPrompts.add(b);return;}
          if(isAppDest&&!matchesText&&b.closest&&b.closest(userTextSel)){checkedPrompts.add(b);return;}
          var done=false;
          var d=b.closest('[role=dialog]');
          if(inNotice(b,host,d)){done=hide(b,false)}
          else if(d&&!matchesText){done=hide(b,false)}
          else if(d){
            if(d.querySelector('input,form,textarea,[data-testid*="login"],[data-testid*="Login"],[data-testid*="auth"]'))return;
            done=hide(d,false);
            if(done&&document.body)document.body.style.overflow='';
          }
          else if(host&&bar(b)===b.getRootNode().firstElementChild){done=hide(host,false)}
          else if(!isAppDest||inLayer(b)){done=hide(bar(b),false)}
          if(done)hiddenEls.add(b);
        });
      };
      // The block an upsell button belongs to: its dialog, else the nearest card-like ancestor within
      // a few levels (a limit card keeps its heading in a sibling block), stopping before the feed,
      // main or body so one word elsewhere on the page never counts.
      var cardSel='section,article,aside,li,[role=article],[class*=card],[class*=paywall],[class*=upsell],[class*=banner]';
      var noticeCtx=function(b){
        var dlg=b.closest('[role=dialog],[role=alertdialog],[role=alert],[role=status],dialog,[aria-modal="true"]');
        if(dlg)return dlg;
        var e=b.parentElement,ctx=e;
        for(var i=0;e&&i<4;i++){
          if(/^(MAIN|BODY|HTML)$/.test(e.tagName))break;
          var role=e.getAttribute&&e.getAttribute('role');
          if(role==='main'||role==='feed'||e.id==='main-content')break;
          ctx=e;
          if(e.matches&&e.matches(cardSel)&&clean(e.textContent)!==clean(b.textContent))break;
          e=e.parentElement;
        }
        return ctx;
      };
      // Upsell buttons: only the button goes, never its dialog or bar, and never one next to a
      // limit, payment or billing notice.
      var scanButtons=function(){
        if(!buttons)return;
        document.querySelectorAll('button,a,[role=button]').forEach(function(b){
          if(checkedButtons.has(b)||hiddenEls.has(b))return;
          var t=clean(b.textContent);
          if(!buttons.test(t)){checkedButtons.add(b);return;}
          if(accountNotice&&accountNotice.test(t)){checkedButtons.add(b);return;}
          // Not cached: the same button can sit on a profile now and in the home header later.
          if(keepUpsell(b))return;
          var ctx=noticeCtx(b);
          if(accountNotice&&ctx&&accountNotice.test(clean(ctx.textContent)))return;
          if(hide(b,false))hiddenEls.add(b);
        });
      };
      var shadowBannerSel='configured-xpromo-modal,xpromo-app-selector,xpromo-bottom-sheet,xpromo-bottom-bar,xpromo-nsfw-blocking-container,community-barrier,shreddit-blurred-container,faceplate-banner,shreddit-async-loader[bundlename*="xpromo"],shreddit-async-loader[bundlename="bottom_sheet"],shreddit-async-loader[bundlename*="nsfw_blocking"],shreddit-async-loader[bundlename*="nsfw-blocking"],shreddit-async-loader[bundlename*="nsfw_modal"],shreddit-async-loader[bundlename*="barrier"]';
      var visitShadowHost=function(el,depth){
        if(!el||!el.shadowRoot||depth>4)return;
        var sr=el.shadowRoot,own=shadowStyles.get(sr);
        if(css&&!(own&&own.parentNode===sr)){
          try{
            var s=document.createElement('style');s.textContent=css;sr.appendChild(s);shadowStyles.set(sr,s);
            if(NWeakRef&&ruleCss.length){
              if(shadowStyleRefs.length>300)shadowStyleRefs=shadowStyleRefs.filter(function(r){var x=r.deref();return !!(x&&x.isConnected)});
              shadowStyleRefs.push(new NWeakRef(s));
            }
          }catch(e){}
        }
        if(!checkedShadowHosts.has(el)){
          checkedShadowHosts.add(el);
          scanPromptsInRoot(sr,el);
        }
        walkShadowRoots(sr,depth+1);
      };
      var walkShadowRoots=function(root,depth){
        var d=depth||0;
        if(hasShadowDom)root.querySelectorAll(shadowBannerSel).forEach(function(el){visitShadowHost(el,d);});
        // Universal W3C Custom Elements check: every custom element tag name contains '-'.
        // Inspect any open shadowRoot on custom elements outside organic posts so renamed Web
        // Component banners or sheets on any site are caught automatically.
        var all=root.querySelectorAll('*');
        for(var i=0,seenCustom=0;i<all.length&&seenCustom<80;i++){
          var ce=all[i];
          if(!ce.shadowRoot||ce.tagName.indexOf('-')<0)continue;
          seenCustom++;
          if(ce.tagName==='SHREDDIT-POST')continue;
          visitShadowHost(ce,d);
        }
      };
      var uScanFeedCards=function(){
        var found=[],seen=new Set();
        var push=function(n){if(n&&!seen.has(n)){seen.add(n);found.push(n);}};
        if(postSel)document.querySelectorAll(postSel).forEach(push);
        if(found.length)return found;
        var scope=document.querySelector('main,[role="main"],[role="feed"]')||document.body;
        if(!scope)return found;
        scope.querySelectorAll('article,[role="article"],[role="listitem"]').forEach(function(el){
          if((el.clientHeight||0)>=44&&(el.clientWidth||0)>=180&&el.querySelectorAll('time').length<=2)push(el);
        });
        return found;
      };
      var uInBodyOrMedia=function(el,post){
        if(!el||!el.closest)return false;
        if(el.closest('video,audio,figure,blockquote,pre,code'))return true;
        for(var u=el.parentElement;u&&u!==post;u=u.parentElement){
          // A wrapper the size of its video. One that also holds the ad's header is not media. A
          // height of 0 (not laid out yet, or an inline wrapper) proves nothing, so look further up.
          var vid=u.querySelector&&u.querySelector('video');
          if(vid&&u.clientHeight>0&&vid.clientHeight>0&&u.clientHeight<=vid.clientHeight*1.2)return true;
          var tag=u.tagName||'';
          if(tag==='P'||(u.getAttribute&&u.getAttribute('dir')==='auto')){
            var ut=((u.textContent)||'').trim();
            if(ut.length>36)return true;
          }
        }
        return false;
      };
      var uBadgeText=function(el){
        if(!el)return '';
        if(el.children.length===0)return el.textContent||'';
        var aria=el.getAttribute&&el.getAttribute('aria-label');
        if(aria&&aria.length<=60)return aria;
        // Defeat split-span disclosure obfuscation (e.g. <span>S</span><span>ponsored</span>).
        if(el.children.length<=12){
          var raw=el.textContent||'';
          if(raw.length>0&&raw.length<=32){
            for(var c=0;c<el.children.length;c++){
              var ct=el.children[c].tagName;
              if(ct!=='SPAN'&&ct!=='B'&&ct!=='I'&&ct!=='EM')return '';
            }
            return raw;
          }
        }
        return '';
      };
      var uModuleOf=function(h){
        if(moduleSel&&h.closest){var m=h.closest(moduleSel);if(m)return m;}
        var v=virtualUnitOf(h);
        if(v)return v;
        var pick=null,vh=window.innerHeight||800;
        for(var u=h.parentElement,d=0;u&&u.nodeType===1&&d<6;u=u.parentElement,d++){
          if(/^(MAIN|BODY|HTML|NAV|HEADER|FOOTER)$/i.test(u.tagName))break;
          var role=u.getAttribute&&u.getAttribute('role');
          if(role==='main'||role==='navigation'||u.matches(listSel))break;
          if(u.querySelector&&u.querySelector('article,shreddit-post,time,input,form,textarea'))break;
          if((u.clientHeight||0)>vh*1.5)break;
          // A row that lies between posts ends where the list of posts begins.
          if(pick&&postSel&&u.querySelector(postSel))break;
          pick=u;
        }
        return pick;
      };
      var countNumRx=/^\d[\d,.]*\s*[KMBkmb]?$/;
      var countLineRx=/^\d[\d,.]*\s*[KMBkmb]?\s*(?:likes?|comments?|replies|reposts?|retweets?|quotes?|reactions?|views?|upvotes?|bookmarks?)$/i;
      var checkedMetricNodes=hideMetrics?new WeakSet():null;
      var scanMetrics=function(){
        if(!hideMetrics)return;
        var hideCountSpans=function(scope){
          if(scope.closest&&scope.closest('nav,header,form,[role="navigation"],[role="dialog"]'))return;
          scope.querySelectorAll('button span,[role="button"] span,a span,span').forEach(function(sp){
            if(checkedMetricNodes.has(sp)||hiddenEls.has(sp)||sp.children.length)return;
            var tx=clean(sp.textContent);
            if(!tx||tx.length>32){checkedMetricNodes.add(sp);return;}
            var inBtn=sp.closest&&sp.closest('button,[role="button"]');
            if((inBtn&&countNumRx.test(tx))||countLineRx.test(tx)){
              sp.style.setProperty('display','none','important');
              hiddenEls.add(sp);
            }
            checkedMetricNodes.add(sp);
          });
        };
        document.querySelectorAll('article footer,[role="article"] footer,[role="listitem"] footer,article [role="group"],[role="article"] [role="group"],[role="listitem"] [role="group"],[role="toolbar"]').forEach(hideCountSpans);
        // Universal fallback for post cards whose action row is a plain div with 3+ sibling buttons and no footer/group role.
        uScanFeedCards().forEach(function(card){
          var btns=card.querySelectorAll('button,[role="button"]');
          if(btns.length<3)return;
          for(var bi=0;bi<btns.length;bi++){
            var row=btns[bi].parentElement;
            if(row&&row!==card&&row.querySelectorAll('button,[role="button"]').length>=3)hideCountSpans(row);
          }
        });
      };
      var scan=function(){
        ensureStyle();
        syncAuthAttr();
        if(isEditableFocused())return;
        lastScan=Date.now();
        try{flushPending();}catch(e){}
        var auth=isAuthPage();
        var immersive=isImmersive()||auth;
        try{markRows();}catch(e){}
        curKind='x';
        try{
          var detailId=postDetailId();
          if(postLabels&&postSel&&!immersive&&detailId!==''){
            uScanFeedCards().forEach(function(p){
              if(hiddenEls.has(p)||(rowSel&&p.closest(rowSel)))return;
              if(detailId&&isOpenedPost(p,detailId))return;
              var len=(p.textContent||'').length;
              var prevLen=scannedPosts.get(p);
              if(prevLen!==undefined&&Math.abs(len-prevLen)<25)return;
              scannedPosts.set(p,len);
              var t=p.querySelectorAll('span,div,a,p');
              for(var i=0;i<t.length;i++){
                var el=t[i];
                var raw=uBadgeText(el);
                if(!raw||raw.length>70)continue;
                var txt=clean(raw);
                if(txt&&txt.length<=60&&postLabels.test(txt)&&!(excludeSel&&el.closest(excludeSel))&&!uInBodyOrMedia(el,p)){
                  var cell=(cellSel&&p.closest(cellSel))||virtualUnitOf(p)||p;
                  curKind=adLabels&&adLabels.test(txt)?'a':'x';
                  if(hide(cell,true)){
                    hiddenEls.add(cell);
                    hiddenEls.add(p);
                  }
                  curKind='x';
                  break;
                }
              }
            });
          }
          if(headingLabels&&!immersive&&!(askedRx&&askedRx.test(location.pathname||''))){
            showListsAgain();
            document.querySelectorAll('h1,h2,h3,h4,[role="heading"]').forEach(function(h){
              if(checkedHeadings.has(h)||hiddenEls.has(h)||(rowSel&&h.closest(rowSel)))return;
              var txt=clean(h.textContent);
              if(txt&&txt.length<=40&&headingLabels.test(txt)){
                var m=uModuleOf(h);
                // X's main column is one section holding the whole page, so a heading that matches
                // there names the page. Hiding it would leave the page blank.
                if(m&&m.tagName==='SECTION'&&m.closest&&m.closest('[data-testid="primaryColumn"]')){checkedHeadings.add(h);return;}
                if(m&&rowSel&&m.querySelector(rowSel))return;
                if(m&&!m.querySelector('input,form,[data-testid*="login"],[data-testid*="Login"]')&&hide(m,false)){
                  hiddenEls.add(m);
                  hiddenEls.add(h);
                  if(!isVirtualUnit(m)&&!keepsPlace(m))headingBoxes.set(m,h);
                }
              }else{
                checkedHeadings.add(h);
              }
            });
          }
          if(tabLabels&&!auth){
            var tabsHere=!tabPathRx||tabPathRx.test(location.pathname||'');
            document.querySelectorAll('[role="tab"]').forEach(function(t){
              var w=t.closest('[role="presentation"]')||t;
              // The selected tab always shows, so the person can see which feed they are reading,
              // and so does every tab off the pages the labels are scoped to.
              var open=t.getAttribute('aria-selected')==='true',keepTab=!tabsHere||open;
              // The same tabs behind a photo or the composer, whose address is another one, stay as they are.
              var row=t.closest('[role="tablist"]'),words=row&&row.textContent;
              if(hiddenEls.has(t)){
                if(open||(keepTab&&!(words&&hiddenTabs.get(t)===words))){
                  pendingHides.delete(w);
                  w.style.removeProperty('display');
                  hiddenEls.delete(w);
                  hiddenEls.delete(t);
                }
                return;
              }
              if(keepTab)return;
              if(tabLabels.test(clean(t.textContent))){
                if(hide(w,false)){
                  hiddenEls.add(w);
                  hiddenEls.add(t);
                  hiddenTabs.set(t,words);
                }
              }
            });
          }
          if(prompts&&!auth){
            scanPromptsInRoot(document,null);
            if(hasShadowDom)walkShadowRoots(document);
          }
          if(typeof scanProc==='function'&&!immersive){curKind='l';scanProc();curKind='x';}
          if(buttons&&!auth)scanButtons();
          if(hideMetrics&&!auth&&!immersive)scanMetrics();
        }catch(e){}
        try{guardRules(immersive);}catch(e){}
    __JS__
        curKind='x';
        // The hides queued by this scan: the ones off screen go now, in one read-then-write pass.
        try{flushPending();}catch(e){}
        try{if(countsPosts())watchPosts(uScanFeedCards());}catch(e){}
      };
      var timer=0;
      // Scans wait until scrolling and typing pause, with a minimum gap so feeds scroll smoothly.
      // On virtualized timelines (X), a shorter idle window catches newly-mounted cells while they
      // are still below the viewport buffer, where collapsing to 1px causes zero scroll jump.
      var SCROLL_IDLE_MS=isVirtualized?350:420;
      var MIN_SCAN_GAP_MS=isVirtualized?500:(hasShadowDom?550:350);
      // No scan runs while a finger is on the screen or the person's scroll is still moving. A
      // finger with no touch event for TOUCH_LOST_MS counts as lifted, in case its touchend never
      // came. A fling has coasted to a stop within FLING_MAX_MS of the last touch or wheel event,
      // so scroll events after that come from the page itself and no longer hold a scan back.
      var TOUCH_LOST_MS=$ENGINE_TOUCH_LOST_MS;
      var FLING_MAX_MS=$ENGINE_FLING_MAX_MS;
      // How long a scan still has to wait from now; 0 when it may run.
      var holdFor=function(now){
        if(touching&&now-lastTouch<TOUCH_LOST_MS)return SCROLL_IDLE_MS;
        var sinceScroll=now-lastScroll;
        if(sinceScroll<SCROLL_IDLE_MS&&now-lastInput<FLING_MAX_MS)return SCROLL_IDLE_MS-sinceScroll;
        return 0;
      };
      // The idle callback can come up to half a second after it was asked for, by when the next
      // touch may have begun, so fire checks again and waits once more instead of scanning. The
      // timer stays set (-1) while the callback is pending, so no second wait is armed meanwhile.
      var fire=function(){
        var wait=holdFor(Date.now());
        if(wait>0){timer=nLater(run,wait);return}
        timer=0;
        scan();
      };
      var run=function(){
        var now=Date.now();
        var wait=holdFor(now);
        if(wait>0){timer=nLater(run,wait);return}
        if(isEditableFocused()){timer=0;return}
        var sinceScan=now-lastScan;
        if(sinceScan<MIN_SCAN_GAP_MS){timer=nLater(run,MIN_SCAN_GAP_MS-sinceScan);return}
        timer=-1;
        if(nIdle){
          nIdle(fire,{timeout:500});
        }else{
          nFrame(fire);
        }
      };
      var schedule=function(records){
        // The first records can come before the first scan; rows and ads must not show until then.
        ensureStyle();
        if(records&&records.length){
          try{markChanged(records);}catch(e){}
          try{watchAdded(records);}catch(e){}
          for(var si=0;si<records.length&&!hasShadowDom;si++){
            var sa=records[si].addedNodes;
            for(var sj=0;sa&&sj<sa.length;sj++){
              var sn=sa[sj];
              if(sn&&sn.nodeType===1&&(sn.shadowRoot||(sn.tagName&&sn.tagName.indexOf('-')>0))){hasShadowDom=true;break;}
            }
          }
        }
        if(collapsedKeys&&collapsedKeys.size&&records&&records.length){
          try{
            for(var i=0;i<records.length;i++){
              var added=records[i].addedNodes;
              if(!added||!added.length)continue;
              for(var j=0;j<added.length;j++){
                var nd=added[j];
                if(!nd||nd.nodeType!==1||(rowSel&&nd.matches(rowSel))||(nd.getAttribute('data-testid')!=='cellInnerDiv'&&!isVirtualUnit(nd)))continue;
                if(nd.querySelector&&nd.querySelector('article[tabindex="-1"]'))continue;
                var ck=cellKey(nd);
                if(ck&&collapsedKeys.has(ck)){
                  collapseCell(nd);
                  hiddenEls.add(nd);
                }
              }
            }
          }catch(x){}
        }
        if(timer)return;
        // A tab in the background does no work; one catch-up scan runs when it is shown again.
        if(document.hidden)return;
        // On X a scan's own changes (and the cells X mounts after a stop) would set off scan after
        // scan, so mutations within 1500 ms of a scan wait for that window to pass, unless a new
        // touch has come since.
        if(isVirtualized&&records&&records.length&&lastInput<=lastScan){
          var sinceLast=Date.now()-lastScan;
          if(sinceLast<1500){timer=nLater(run,1500-sinceLast);return;}
        }
        timer=nLater(run,320);
      };
      // The first scans run at once and soon after load, unless a gesture is already under way:
      // then they leave it to the scheduler, which waits for the gesture to end.
      var startScan=function(){if(holdFor(Date.now())>0)schedule();else scan();};
      startScan();
      nLater(startScan,400);
      nLater(startScan,1500);
      // A page whose content a switch blanked may never mutate again, so the guard also runs on
      // its own clock, once the page has rendered and again later.
      var timedGuard=function(){try{lastGuard=0;guardRules(isImmersive()||isAuthPage());}catch(e){}};
      nLater(timedGuard,2500);
      nLater(timedGuard,2500+$RULE_GUARD_GAP_MS);
      try{
        document.addEventListener('visibilitychange',function(){if(!document.hidden)schedule();},{passive:true});
      }catch(e){}
      // A re-used row may also get its next post by new addresses alone.
      if(rowSel)new NObserver(schedule).observe(document,{childList:true,subtree:true,attributes:true,attributeFilter:['data-key','data-href']});
      else new NObserver(schedule).observe(document,{childList:true,subtree:true});
    })();
    """.trimIndent()

/** The count inside an X action button; the button itself stays so it can still be tapped. */
private const val X_COUNT_TEXT = "[data-testid=\"app-text-transition-container\"]"

/**
 * X swaps an action button's test id once the person acts on the post (like becomes unlike, retweet
 * becomes unretweet, bookmark becomes removeBookmark), so every state is listed. The stat links on a
 * post's own page are scoped to /status/ so the profile's Likes tab link stays.
 */
internal val X_CALM_METRICS_CSS: List<String> =
    listOf("like", "unlike", "retweet", "unretweet", "reply", "bookmark", "removeBookmark")
        .map { "[data-testid=\"$it\"] $X_COUNT_TEXT" } +
        listOf(
            "a[href\$=\"/analytics\"]",
            "a[href*=\"/status/\"][href\$=\"/retweets\"]:not([role=\"tab\"])",
            "a[href*=\"/status/\"][href\$=\"/quotes\"]:not([role=\"tab\"])",
            "a[href*=\"/status/\"][href\$=\"/likes\"]:not([role=\"tab\"])",
        )

/** Mastodon's focal post: the boost and favourite links in its meta line, label and number together. */
internal val MASTODON_CALM_METRICS_CSS: List<String> =
    listOf(
        ".status__action-bar .icon-button__counter",
        ".detailed-status__meta a.detailed-status__link[href\$=\"/reblogs\"]",
        ".detailed-status__meta a.detailed-status__link[href\$=\"/favourites\"]",
        ".detailed-status__meta .detailed-status__link:has(.animated-number)",
    )

private val UNIVERSAL_CALM_METRICS_CSS: List<String> =
    listOf(
        "a[href\$=\"/likes\"]:not([role=\"tab\"])",
        "a[href\$=\"/liked_by/\"]",
        "a[href\$=\"/retweets\"]:not([role=\"tab\"])",
        "a[href\$=\"/quotes\"]:not([role=\"tab\"])",
        "a[href\$=\"/reblogs\"]:not([role=\"tab\"])",
        "a[href\$=\"/favourites\"]:not([role=\"tab\"])",
        "a[href\$=\"/analytics\"]:not([role=\"tab\"])",
    )

private fun calmMetricsCss(site: LiveWebSite): List<String> =
    (
        when (site) {
            LiveWebSite.Instagram -> {
                listOf("a[href$=\"/liked_by/\"]", "section span:has(> a[href$=\"/liked_by/\"])")
            }

            LiveWebSite.X -> {
                X_CALM_METRICS_CSS + X_NEXT_METRICS_CSS
            }

            LiveWebSite.LinkedIn -> {
                listOf(".social-details-social-counts")
            }

            LiveWebSite.Reddit -> {
                listOf("[data-testid=\"vote-count\"]", "faceplate-number")
            }

            LiveWebSite.Mastodon -> {
                MASTODON_CALM_METRICS_CSS
            }
        } + UNIVERSAL_CALM_METRICS_CSS
    ).distinct()

internal fun bridgeBookmarkMessage(bridgeToken: String = ""): String = PageMarkers.bridgeMessage("bm-tap", bridgeToken)

/**
 * Posted once per URL by the Reddit script when an NSFW post's media box is empty because Reddit
 * withheld its player; the app answers with a native note about Reddit's own setting.
 */
internal fun bridgeRedditNsfwNoteMessage(bridgeToken: String = ""): String = PageMarkers.bridgeMessage("nsfw-note", bridgeToken)

internal fun bridgePtrMessage(
    allow: Boolean,
    bridgeToken: String = "",
): String = PageMarkers.bridgeMessage(if (allow) "ptr-1" else "ptr-0", bridgeToken)

/**
 * Drops whole-line `//` comments, so notes written for this code never reach a page (a page can
 * read a callback's source once it holds a reference to it). Code lines are left exactly as written.
 */
internal fun stripLineComments(js: String): String =
    js.lineSequence().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")

/**
 * Builds the one page script for [site] from the tweaks that are on, or null when there is
 * nothing to do. Pure within a process: the same inputs always give the same script, and every
 * name it leaves in the page comes from [PageMarkers], so nothing in it says Crux.
 */
/** The CSS rules that hide one selector on [site]. */
private fun hideRules(
    site: LiveWebSite,
    profile: SiteScriptProfile,
    selector: String,
): List<String> {
    val collapsed =
        "height:1px!important;min-height:1px!important;max-height:1px!important;padding:0!important;margin:0!important;border:0!important;overflow:hidden!important;opacity:0!important;pointer-events:none!important"
    val inCell = profile.cellSelector?.split(',').orEmpty().any { selector.startsWith(it.trim()) }
    return if (site == LiveWebSite.X && inCell) {
        listOf(
            "$selector{$collapsed}",
            "$selector > *{$collapsed}",
            "$selector > * > *{display:none!important}",
        )
    } else if (site == LiveWebSite.X && X_NEXT_ROW_RULE.containsMatchIn(selector)) {
        // A public list's rule for a whole row of the new client: the row keeps its one pixel too.
        foldedRowCss(selector)
    } else if (site == LiveWebSite.X && (selector == "div[data-testid=\"inline_prompt\"]" || selector == X_TREND_CELL)) {
        // Keep in-cell X prompts/trends at 1px rather than display:none so their
        // enclosing cellInnerDiv never collapses to 0px and triggers VirtualScroller resets.
        listOf("$selector{$collapsed}")
    } else if (site == LiveWebSite.Instagram && picksInstagramPosts(selector)) {
        instagramHiddenPostCss(selector)
    } else {
        listOf("$selector{display:none!important}")
    }
}

private fun jsArray(items: List<String>): String = items.joinToString(",", prefix = "[", postfix = "]")

/**
 * One switch's script, run on its own: an error in it counts against that switch only (see
 * pauseRule in the engine), and a paused switch's script no longer runs on this page.
 */
private fun isolatedRuleJs(
    index: Int,
    js: String,
): String = "if(!paused[$index]){curKind=ruleKinds[$index];try{\n$js\n}catch(e){ruleFail($index)}}"

/** The code for a list that re-uses its rows, with the helpers of the switches that are on. */
private fun rowMarksJs(
    profile: SiteScriptProfile,
    rules: List<TweakRule>,
): String {
    val testing = rules.filter { it.rowTest.isNotBlank() }
    val helpers = if (testing.isEmpty()) emptyList() else listOf(profile.rowJs) + testing.map { it.rowJs }
    return (listOf(ROW_MARKS_JS) + helpers).filter { it.isNotBlank() }.distinct().joinToString("\n")
}

/** Every selector a switch hides by stylesheet, for either client of its site. */
private val TweakRule.hidden: List<String> get() = (css + nextCss).distinct()

/** How the engine counts what a switch hides: as an ad, or as one of the other things. */
private val SiteTweak.countKind: String
    get() = if (group == TweakGroup.Ads) "'a'" else "'x'"

/** Sent by the engine when the page's own code files failed to load (the site shipped new code). */
internal fun bridgeStaleCodeMessage(bridgeToken: String = ""): String = PageMarkers.bridgeMessage("stale-code", bridgeToken)

/**
 * Where each site serves its own app code. Only a failure there means the page is out of date; a
 * tracker or ad script refused in Strict mode never counts.
 */
internal fun siteCodeUrlPattern(site: LiveWebSite): String =
    when (site) {
        // The older client and the one X has been moving people to since autumn 2026.
        LiveWebSite.X -> "^https://abs\\.twimg\\.com/(responsive-web|x-web)/"
        LiveWebSite.Instagram -> "^https://static\\.cdninstagram\\.com/rsrc\\.php/"
        LiveWebSite.Reddit -> "^https://www\\.redditstatic\\.com/"
        LiveWebSite.LinkedIn -> "^https://static\\.licdn\\.com/"
        LiveWebSite.Mastodon -> "^https://mastodon\\.social/packs/"
    }

/** Sent by the engine, followed by ":" and the switch's ordinal, when it pauses a switch. */
internal fun bridgeRulePausedPrefix(bridgeToken: String = ""): String = PageMarkers.bridgeMessage("rule-paused", bridgeToken)

/** The switch named by a pause message from [site]'s page, or null when the message is not one. */
internal fun parseRulePausedMessage(
    message: String?,
    bridgeToken: String,
    site: LiveWebSite,
): SiteTweak? {
    val prefix = bridgeRulePausedPrefix(bridgeToken) + ":"
    if (message == null || !message.startsWith(prefix)) return null
    val ordinal = message.substring(prefix.length).toIntOrNull() ?: return null
    return SiteTweak.entries.getOrNull(ordinal)?.takeIf { it.site == site }
}

/**
 * Every selector the engine hides with a stylesheet rule on [site] for the given switches: the
 * calm-metrics ones, each switch's own, and the list's plain selectors. Read-only and for tests, so
 * a page skeleton can be checked against what really gets hidden. It never changes the script.
 */
internal fun siteHideSelectors(
    site: LiveWebSite,
    enabled: Set<SiteTweak>,
    hideEngagementCounts: Boolean = false,
    overlay: SiteRulesOverlay = SiteRulesOverlay.Empty,
    community: CommunityRules = CommunityRules.Empty,
): List<String> {
    val tweaks = SiteTweak.forSite(site).filter { it in enabled && !overlay.disables(it) }
    val tweakSelectors = tweaks.flatMap { it.rule.withPatch(overlay.patchFor(it)).hidden }
    val metricSelectors = if (hideEngagementCounts) calmMetricsCss(site) else emptyList()
    return (metricSelectors + tweakSelectors + community.css).distinct()
}

internal fun buildSiteScript(
    site: LiveWebSite,
    enabled: Set<SiteTweak>,
    hideEngagementCounts: Boolean = false,
    bridgeToken: String = "",
    overlay: SiteRulesOverlay = SiteRulesOverlay.Empty,
    community: CommunityRules = CommunityRules.Empty,
): String? {
    val profile = site.scriptProfile()
    val tweaks = SiteTweak.forSite(site).filter { it in enabled && !overlay.disables(it) }
    val rules = tweaks.map { it.rule.withPatch(overlay.patchFor(it)) }
    val metricRules = if (hideEngagementCounts) calmMetricsCss(site) else emptyList()
    val baseRules = if (site == LiveWebSite.X && rules.isEmpty() && metricRules.isEmpty()) emptyList() else profile.baseRules
    val hideCss = { selector: String -> hideRules(site, profile, selector) }
    val rowTests = rules.mapIndexedNotNull { i, rule -> rule.rowTest.takeIf { it.isNotBlank() }?.let { "[$i,function(r){return $it}]" } }
    val marksRows = profile.rowSelector.isNotBlank() && (rowTests.isNotEmpty() || !community.isEmpty)
    val rowCss = if (marksRows) rowMarkCss(profile.rowSelector) else emptyList()
    val baseCss = (baseRules + rowCss + metricRules.distinct().flatMap(hideCss)).joinToString(" ")
    val ruleCss = rules.map { rule -> (rule.rawCss.distinct() + rule.hidden.flatMap(hideCss)).joinToString(" ") }
    // Community selectors get a slot each, so the guard can drop one bad rule without the rest.
    val communityCss = community.css.map { hideCss(it).joinToString(" ") }
    val css = (listOf(baseCss) + ruleCss + communityCss).joinToString(" ")
    val postLabels = rules.flatMap { it.postLabels }.distinct()
    val adLabels = tweaks.zip(rules).filter { (tweak, _) -> tweak.group == TweakGroup.Ads }.flatMap { (_, rule) -> rule.postLabels }.distinct()
    val headingLabels = rules.flatMap { it.headingLabels }.distinct()
    val tabLabels = rules.flatMap { it.tabLabels }.distinct()
    val promptLabels = rules.flatMap { it.promptLabels }.distinct()
    val buttonLabels = rules.flatMap { it.buttonLabels }.distinct()
    val js =
        (
            listOf(profile.baseJs.takeIf { it.isNotBlank() }?.let { "try{\n$it\n}catch(e){}" }) +
                rules.mapIndexed { i, rule -> rule.js.takeIf { it.isNotBlank() }?.let { isolatedRuleJs(i, it) } }
        ).filterNotNull().joinToString("\n")
    val nothingToDo =
        css.isBlank() && postLabels.isEmpty() && headingLabels.isEmpty() && tabLabels.isEmpty() &&
            promptLabels.isEmpty() && buttonLabels.isEmpty() && js.isBlank() && profile.initJs.isBlank() &&
            community.css.isEmpty() && community.procedural.isEmpty()
    if (nothingToDo) return null
    val usesAuthAttr = listOf(css, js, profile.initJs).any { it.contains(EngineMarks.auth) }
    // Code goes in first; then every data value is filled in one pass, so text that came from a
    // label or a published selector is never scanned again for a placeholder.
    val withCode =
        ENGINE_JS
            .replace("__INIT_JS__", profile.initJs)
            // The keep test runs only inside the upsell scan, so a page with no upsell labels never carries it.
            .replace("__KEEPUPSELL__", profile.upsellKeepJs.takeIf { buttonLabels.isNotEmpty() }?.ifBlank { null } ?: "false")
            .replace("__ROWMARKS_JS__", if (marksRows) rowMarksJs(profile, rules) else NO_ROW_MARKS_JS)
            .replace("__ROWTESTS__", jsArray(rowTests))
            .replace("__JS__", js)
            .replace("__PROCEDURAL_JS__", if (community.procedural.isEmpty()) "" else PROCEDURAL_JS)
    val values =
        mapOf(
            "__AUTHRX__" to escapeJs(AUTH_PATH_PATTERN),
            "__AUTHATTR__" to if (usesAuthAttr) "true" else "false",
            "__CSS__" to escapeJs(baseCss),
            "__RULECSS__" to jsArray((ruleCss + communityCss).map(::escapeJs)),
            "__RULESEL__" to
                jsArray(
                    rules.map { rule -> jsArray(rule.hidden.map(::escapeJs)) } +
                        community.css.map { jsArray(listOf(escapeJs(it))) },
                ),
            "__RULEIDS__" to jsArray(tweaks.map { it.ordinal.toString() } + community.css.map { "-1" }),
            "__RULEKINDS__" to jsArray(tweaks.map { it.countKind } + community.css.map { "'l'" }),
            "__RULELENIENT__" to
                jsArray(tweaks.map { if (it in RULE_GUARD_LENIENT) "1" else "0" } + community.css.map { "0" }),
            "__PROCEDURAL__" to proceduralJson(community.procedural),
            "__BRIDGE_PAUSED__" to escapeJs(bridgeRulePausedPrefix(bridgeToken)),
            "__HIDEMETRICS__" to if (hideEngagementCounts) "true" else "false",
            "__POSTSEL__" to escapeJs(profile.postSelector),
            "__CELLSEL__" to (profile.cellSelector?.let(::escapeJs) ?: "null"),
            "__ROWSEL__" to escapeJs(profile.rowSelector.takeIf { marksRows }.orEmpty()),
            "__ROWUNITSEL__" to escapeJs(profile.rowUnitSelector),
            "__MODULESEL__" to escapeJs(profile.moduleSelector),
            "__LISTSEL__" to escapeJs(profile.listSelector),
            "__EXCLUDESEL__" to escapeJs(profile.labelExcludeSelector),
            "__DETAILRX__" to escapeJs(profile.postDetailPattern),
            "__TABPATHRX__" to escapeJs(profile.tabPathPattern),
            "__ASKEDRX__" to escapeJs(profile.askedForPathPattern),
            "__POSTLABELS__" to escapeJs(labelPattern(postLabels)),
            "__ADLABELS__" to escapeJs(labelPattern(adLabels)),
            "__HEADINGLABELS__" to escapeJs(labelPattern(headingLabels)),
            "__TABLABELS__" to escapeJs(labelPattern(tabLabels)),
            "__PROMPTS__" to escapeJs(labelPattern(promptLabels)),
            "__BUTTONS__" to escapeJs(labelPattern(buttonLabels)),
            "__ACCOUNTNOTICE__" to escapeJs(ACCOUNT_NOTICE_PATTERN),
            "__BRIDGE_BM_TAP__" to escapeJs(bridgeBookmarkMessage(bridgeToken)),
            "__BRIDGE_PTR_0__" to escapeJs(bridgePtrMessage(allow = false, bridgeToken = bridgeToken)),
            "__BRIDGE_PTR_1__" to escapeJs(bridgePtrMessage(allow = true, bridgeToken = bridgeToken)),
            "__BRIDGE_NSFW_NOTE__" to escapeJs(bridgeRedditNsfwNoteMessage(bridgeToken)),
            "__BRIDGE_STALE__" to escapeJs(bridgeStaleCodeMessage(bridgeToken)),
            "__BRIDGE_STATS__" to escapeJs(bridgeStatsPrefix(bridgeToken)),
            "__CODEHOSTRX__" to escapeJs(siteCodeUrlPattern(site)),
        )
    return ENGINE_PLACEHOLDER.replace(withCode) { match -> values[match.value] ?: match.value }.let(::stripLineComments)
}

private val ENGINE_PLACEHOLDER = Regex("__[A-Z][A-Z0-9_]*?__")
