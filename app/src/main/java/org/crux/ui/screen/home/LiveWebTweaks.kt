package org.crux.ui.screen.home

import java.util.concurrent.ConcurrentHashMap

/**
 * How aggressively a site's WebView is locked down.
 *
 * [Standard] hides what is displayed (CSS and label hiding) and never blocks a request; on X, Reddit
 * and mastodon.social, uBlock Origin's scriptlets (lists, X's ad data switch) can also edit what the
 * site sends.
 * [Strict] also refuses requests to known tracker and ad hosts, and (not on Instagram or LinkedIn)
 * lets list scriptlets stop the site's own ad requests, which on a signed-in account can
 * look like a modified client, so it is opt-in there.
 */
internal enum class ProtectionLevel {
    Standard,
    Strict,
}

/**
 * A tweak the person can switch on or off for one site. All hide things, except [XFilterAdData],
 * [InstagramStoryReelAdData] and [InstagramFeedAdData], which edit the site's data.
 */
internal enum class SiteTweak(
    val site: LiveWebSite,
    val defaultOn: Boolean = true,
) {
    InstagramAds(LiveWebSite.Instagram),
    InstagramStoryReelAdData(LiveWebSite.Instagram),
    InstagramFeedAdData(LiveWebSite.Instagram),
    InstagramSuggested(LiveWebSite.Instagram),
    InstagramAppPrompts(LiveWebSite.Instagram),
    InstagramReels(LiveWebSite.Instagram),
    InstagramExplore(LiveWebSite.Instagram),
    InstagramAi(LiveWebSite.Instagram),
    InstagramStories(LiveWebSite.Instagram, defaultOn = false),

    XPromoted(LiveWebSite.X),
    XWhoToFollow(LiveWebSite.X),
    XTrends(LiveWebSite.X),
    XPremiumGrok(LiveWebSite.X),
    XSpaces(LiveWebSite.X),
    XAppPrompts(LiveWebSite.X),
    XHideForYou(LiveWebSite.X),

    LinkedInPromoted(LiveWebSite.LinkedIn),
    LinkedInSuggested(LiveWebSite.LinkedIn),
    LinkedInPremium(LiveWebSite.LinkedIn),
    LinkedInAppPrompts(LiveWebSite.LinkedIn),
    LinkedInNews(LiveWebSite.LinkedIn),
    LinkedInAi(LiveWebSite.LinkedIn),
    LinkedInJobsAndGames(LiveWebSite.LinkedIn),

    RedditPromoted(LiveWebSite.Reddit),
    RedditNags(LiveWebSite.Reddit),
    RedditRecommended(LiveWebSite.Reddit),
    RedditAi(LiveWebSite.Reddit),
    RedditTrending(LiveWebSite.Reddit),
    // Opt-in: mature content stays behind Reddit's own blur unless the person chooses otherwise.
    RedditUnblurNsfw(LiveWebSite.Reddit, defaultOn = false),

    MastodonTrending(LiveWebSite.Mastodon),

    // Appended, never inserted: entries keep their order for anything that stored them by position.
    // On a post's page, the "Discover more" run of strangers' posts that starts once the replies end.
    XDiscoverMore(LiveWebSite.X),
    // Opt-in: every timeline post that carries a video or GIF, including one inside a quoted post.
    XHideVideos(LiveWebSite.X, defaultOn = false),
    // Opt-in: feed posts that hold a video or a Reel. Never on an opened post or a Reel page.
    InstagramHideVideos(LiveWebSite.Instagram, defaultOn = false),
    // On by default, as in Brave: takes ads (reply ads too) out of X's own data with uBlock Origin's
    // scriptlets. The only switch that wraps a page's network functions, which X could notice.
    XFilterAdData(LiveWebSite.X),
    // Opt-in: replies from ordinary accounts that pitch something. They carry no ad label.
    XPromoReplies(LiveWebSite.X, defaultOn = false),
    // X's own "Paid partnership" mark on ordinary posts. The ads X places are the two switches above.
    XPaidPartnerships(LiveWebSite.X),
    // The full-screen video viewer stays on the video that was opened instead of swiping on to the next.
    XVideoViewer(LiveWebSite.X),
    // Start pages: posts from the accounts the person follows, newest first, instead of the ranked feed.
    XOpenOnFollowing(LiveWebSite.X),
    InstagramOpenOnFollowing(LiveWebSite.Instagram),
    ;

    companion object {
        fun forSite(site: LiveWebSite): List<SiteTweak> = entries.filter { it.site == site }
    }
}

/** What one site is configured to do. */
internal data class SiteWebSettings(
    val protection: ProtectionLevel,
    val tweaks: Set<SiteTweak>,
    /** True keeps WebView's own rule that media only plays after a tap. */
    val blockAutoplay: Boolean,
    /** The site's one big switch. Off shows the site as it is, and every other choice is kept for later. */
    val hiding: Boolean = true,
) {
    fun isOn(tweak: SiteTweak): Boolean = tweak in tweaks

    fun withHiding(on: Boolean): SiteWebSettings = copy(hiding = on)

    fun withProtection(level: ProtectionLevel): SiteWebSettings = copy(protection = level)

    fun withTweak(
        tweak: SiteTweak,
        on: Boolean,
    ): SiteWebSettings = copy(tweaks = if (on) tweaks + tweak else tweaks - tweak)

    fun withBlockAutoplay(on: Boolean): SiteWebSettings = copy(blockAutoplay = on)

    companion object {
        fun defaultsFor(site: LiveWebSite): SiteWebSettings =
            SiteWebSettings(
                protection = site.defaultProtection,
                tweaks = SiteTweak.forSite(site).filter { it.defaultOn }.toSet(),
                // Feed videos wait for a tap on every site, so scrolling stays calm and light on data.
                // Only the default: a value the person saved for a site is read first and wins.
                blockAutoplay = true,
            )
    }
}

/** Everything the Privacy & Tweaks screen edits. */
internal data class WebPrivacySettings(
    val sites: Map<LiveWebSite, SiteWebSettings>,
    /** Unwrap tracking redirects and drop tracking parameters on links that leave a site. */
    val cleanOutgoingLinks: Boolean = true,
    /** Open shared article links inside Crux's built-in reader instead of an external browser. */
    val openLinksInReader: Boolean = false,
    /** Open links that leave a site in Crux's own browser, which blocks ads, instead of the phone's. */
    val openLinksInCrux: Boolean = true,
    /** Refuses third-party cookies inside site WebViews. */
    val blockThirdPartyCookies: Boolean = false,
    /** Remembers each tab's last same-site URL and vertical scroll offset across process death. */
    val rememberTabPosition: Boolean = true,
    /** Hides like, repost, upvote, and view numbers across feeds. */
    val hideEngagementCounts: Boolean = false,
    /** FLAG_SECURE on the main window: no screenshots and a blank recents thumbnail. */
    val secureWindow: Boolean = false,
    /** Sends navigator.globalPrivacyControl, but only on sites set to Strict. */
    val sendGlobalPrivacyControl: Boolean = false,
    /** Two-finger zoom on site pages, overriding sites that turn zoom off. Off by default so feeds feel like the apps. */
    val allowPinchZoom: Boolean = false,
    /** Reaction to a tap on a site's own bookmark or save button. Not part of [LiveWebConfig]: no page rebuild. */
    val nativeBookmarkMode: NativeBookmarkMode = NativeBookmarkMode.Default,
) {
    fun site(site: LiveWebSite): SiteWebSettings = sites[site] ?: SiteWebSettings.defaultsFor(site)

    fun updateSite(
        site: LiveWebSite,
        transform: (SiteWebSettings) -> SiteWebSettings,
    ): WebPrivacySettings = copy(sites = sites + (site to transform(site(site))))

    fun configFor(
        site: LiveWebSite,
        rulesOverlay: SiteRulesOverlay = SiteRulesStore.overlay.value,
        communityRules: CommunityRules = CommunityRulesStore.rules.value[site] ?: CommunityRules.Empty,
        shown: ShownForNow? = ShowForNow.on(site),
        care: InstagramCare? = null,
    ): LiveWebConfig {
        val config = configOf(site, rulesOverlay, communityRules, shown)
        // After a notice about the account, nothing of Crux runs in Instagram's pages.
        return if (site == LiveWebSite.Instagram && care != null) config.steppedBack() else config
    }

    private fun configOf(
        site: LiveWebSite,
        rulesOverlay: SiteRulesOverlay,
        communityRules: CommunityRules,
        shown: ShownForNow?,
    ): LiveWebConfig {
        val settings = site(site)
        // The whole-site switch and "Show everything" both show the site as it is: no rules, no lists
        // and no blocked requests. The person's own switches stay saved and come back afterwards.
        val hiding = settings.hiding && (shown == null || shown.tweaks != null)
        val tweaks = if (hiding) settings.tweaks - shown?.tweaks.orEmpty() else emptySet()
        return LiveWebConfig(
            rulesOverlay = rulesOverlay,
            // Turning every switch off for a site turns the public lists off there too.
            communityRules =
                if (tweaks.isEmpty()) {
                    CommunityRules.Empty
                } else {
                    communityRules.forSwitches(tweaks.filterNotTo(HashSet()) { rulesOverlay.disables(it) })
                },
            protection = if (hiding) settings.protection else ProtectionLevel.Standard,
            tweaks = tweaks,
            blockAutoplay = settings.blockAutoplay,
            cleanLinks = cleanOutgoingLinks,
            blockThirdPartyCookies = blockThirdPartyCookies,
            rememberTabPosition = rememberTabPosition,
            hideEngagementCounts = hiding && hideEngagementCounts,
            sendGpc = sendGlobalPrivacyControl,
            allowPinchZoom = allowPinchZoom,
        )
    }

    companion object {
        val Default: WebPrivacySettings =
            WebPrivacySettings(sites = LiveWebSite.entries.associateWith { SiteWebSettings.defaultsFor(it) })
    }
}

/**
 * The settings one WebView is built from. Comparing two of these tells whether a site's page has
 * to be recreated: scripts and request blocking are fixed when the WebView is created. So nothing
 * belongs here that can be read later, such as where a tapped link opens.
 */
internal data class LiveWebConfig(
    val protection: ProtectionLevel,
    val tweaks: Set<SiteTweak>,
    val blockAutoplay: Boolean,
    val cleanLinks: Boolean,
    val blockThirdPartyCookies: Boolean = false,
    val rememberTabPosition: Boolean = true,
    val hideEngagementCounts: Boolean = false,
    val sendGpc: Boolean,
    val allowPinchZoom: Boolean = false,
    /** Published rule fixes; a new overlay gives a new config, so open pages are rebuilt with it. */
    val rulesOverlay: SiteRulesOverlay = SiteRulesOverlay.Empty,
    /** Rules from the public lists and Crux's own published ones, while "Get site fixes" is on (the default). */
    val communityRules: CommunityRules = CommunityRules.Empty,
    /** No script of Crux runs in the page at all, see [steppedBack]. */
    val leavesPageAlone: Boolean = false,
) {
    fun blocks(
        site: LiveWebSite,
        host: String?,
    ): Boolean = shouldBlockHost(site, protection, host)

    /** A scriptlet script as built for any page of a site, and as filled in for the page with [bridgeToken]. */
    private class BuiltScriptlets(
        val catalog: ScriptletCatalog?,
        val script: String,
        val bridgeToken: String,
        val forPage: String,
    )

    /** The scriptlet script can run to a few hundred KB, so each config builds it once per site and catalog. */
    private val scriptletScripts = ConcurrentHashMap<LiveWebSite, BuiltScriptlets>()

    private fun scriptletScriptFor(
        site: LiveWebSite,
        catalog: ScriptletCatalog?,
        bridgeToken: String,
    ): String? {
        val known = scriptletScripts[site]?.takeIf { it.catalog === catalog }
        val built =
            known?.takeIf { it.bridgeToken == bridgeToken } ?: run {
                val script = known?.script ?: scriptletScript(site, tweaks, rulesOverlay, communityRules, catalog, protection).orEmpty()
                BuiltScriptlets(catalog, script, bridgeToken, withAdsRemovedBridge(script, bridgeToken))
                    .also { scriptletScripts[site] = it }
            }
        return built.forPage.ifEmpty { null }
    }

    /**
     * Scripts to run at document start, in order. uBlock Origin's scriptlets go first, so they wrap
     * the browser's own functions before the site's code or the engine can use them.
     */
    fun documentStartScripts(
        site: LiveWebSite,
        bridgeToken: String = "",
        catalog: ScriptletCatalog? = ScriptletCatalogStore.catalog,
    ): List<String> {
        if (leavesPageAlone) return emptyList()
        return listOfNotNull(
            scriptletScriptFor(site, catalog, bridgeToken),
            buildSiteScript(site, tweaks, hideEngagementCounts, bridgeToken, rulesOverlay, communityRules),
            forwardLabelScript(KNOWN_FORWARDING_DOMAINS + rulesOverlay.forwardingDomains),
            xAdLeakScript(bridgeToken).takeIf {
                site == LiveWebSite.X &&
                    listOf(SiteTweak.XFilterAdData, SiteTweak.XPromoted).all { it in tweaks && !rulesOverlay.disables(it) }
            },
            gpcScript().takeIf { protection == ProtectionLevel.Strict && sendGpc },
            pinchZoomViewportScript().takeIf { allowPinchZoom },
            tapToPlayScript().takeIf { blockAutoplay },
            unreadObserverScript(site, bridgeToken),
        )
    }

    companion object {
        fun defaultsFor(site: LiveWebSite): LiveWebConfig = WebPrivacySettings.Default.configFor(site)
    }
}

/**
 * Sites like X and Instagram lock the viewport (user-scalable=no, maximum-scale=1), and WebView obeys
 * that even with zoom controls on. This strips those limits. It only writes when the content really
 * changes, so a site that rewrites its own tag cannot start a loop. It watches <html> until <head>
 * exists, then <head> only, to stay cheap on busy feeds.
 */
internal fun pinchZoomViewportScript(): String =
    """
    (function(){
      try{
        var fix=function(){
          var metas=document.querySelectorAll('meta[name=viewport]');
          for(var i=0;i<metas.length;i++){
            var m=metas[i];
            var parts=(m.getAttribute('content')||'').split(',').map(function(p){return p.trim();}).filter(function(p){
              return p&&!/^(user-scalable|maximum-scale)\s*=/i.test(p);
            });
            parts.push('maximum-scale=5','user-scalable=yes');
            var next=parts.join(',');
            if(m.getAttribute('content')!==next)m.setAttribute('content',next);
          }
        };
        fix();
        var watchHead=function(head){
          new MutationObserver(fix).observe(head,{subtree:true,childList:true,attributes:true,attributeFilter:['content']});
        };
        var root=document.documentElement;
        if(document.head){watchHead(document.head);return;}
        if(!root)return;
        var waiting=new MutationObserver(function(){
          if(document.head){waiting.disconnect();fix();watchHead(document.head);}
        });
        waiting.observe(root,{childList:true});
      }catch(e){}
    })();
    """.trimIndent()

internal fun gpcScript(): String =
    """
    (function(){
      try{
        Object.defineProperty(Navigator.prototype,'globalPrivacyControl',{get:function(){return true},configurable:true});
      }catch(e){}
    })();
    """.trimIndent()

/** This many times in a row a video nobody asked for is paused on Instagram; then it is left alone. */
private const val PAUSES_IN_A_ROW = 3

/** A start this soon after the last one is the page insisting, not the person scrolling back to it. */
private const val PLAY_AGAIN_MS = 2_000

/**
 * Blocks muted feed-video autoplay that Chromium still allows under mediaPlaybackRequiresUserGesture.
 * Allows playback as soon as the user performs a real tap (not a scroll fling) or keypress. What a
 * person opened on Instagram plays however long it takes to load, and stories run on by themselves.
 *
 * On Instagram none of the browser's functions is replaced, because the page could read that: a video
 * nobody asked for is paused as soon as it starts. Elsewhere it is refused before it starts, which also
 * saves loading it.
 */
internal fun tapToPlayScript(): String =
    """
    (function(){
      try{
        var proto=window.HTMLMediaElement&&window.HTMLMediaElement.prototype;
        if(!proto||typeof proto.play!=='function')return;
        var allowed=new WeakSet();
        var lastTap=0,tx=0,ty=0,moved=false;
        // Instagram: a story runs by itself once it was opened. A Reel, a post or a video in a chat
        // opens through a new page or layer that may take longer than three seconds to load, and one
        // opened from a link has no tap in this page at all, so there the large video may start.
        var onInstagram=/(^|\.)instagram\.com$/i.test(location.hostname||'');
        // The code of what is open, which stays when Instagram turns /reel/ in the address into /reels/.
        var openedCode=function(){
          var m=/^\/(?:[^\/]+\/)?(?:p|reels?|tv)\/(?!audio(?:\/|$))([^\/]+)/i.exec(location.pathname||'');
          return m?m[1]:'';
        };
        var landed=onInstagram?openedCode():'';
        var wasOpened=function(v){
          if(!onInstagram)return false;
          var path=location.pathname||'',code=openedCode();
          if(/^\/stories\//i.test(path))return true;
          if(!code&&!/^\/direct\//i.test(path))return false;
          if((!code||landed!==code)&&Date.now()-lastTap>=20000)return false;
          var r=v.getBoundingClientRect(),w=window.innerWidth||0,h=window.innerHeight||0;
          return r.width>=w*0.8&&Math.min(r.bottom,h)-Math.max(r.top,0)>=h*0.25;
        };
        var markTap=function(ev){if(ev&&ev.isTrusted)lastTap=Date.now();};
        window.addEventListener('touchstart',function(ev){
          var t=ev.touches&&ev.touches[0];
          if(t){tx=t.clientX;ty=t.clientY;moved=false;}
        },{capture:true,passive:true});
        window.addEventListener('touchmove',function(ev){
          if(moved)return;
          var t=ev.touches&&ev.touches[0];
          if(t&&(Math.abs(t.clientX-tx)>12||Math.abs(t.clientY-ty)>12)){moved=true;lastTap=0;landed='';}
        },{capture:true,passive:true});
        window.addEventListener('touchend',function(ev){if(!moved)markTap(ev);},{capture:true,passive:true});
        window.addEventListener('click',markTap,{capture:true,passive:true});
        window.addEventListener('keydown',markTap,{capture:true,passive:true});
        var mayPlay=function(v){
          if(!allowed.has(v)&&(Date.now()-lastTap<3000||wasOpened(v)))allowed.add(v);
          return allowed.has(v);
        };
        // A page that starts a video again each time it is paused would go on for ever. After a few
        // times in a row the video is left to it.
        var starts=new WeakMap();
        var insists=function(v){
          var now=Date.now(),s=starts.get(v),n=s&&now-s.at<$PLAY_AGAIN_MS?s.n+1:1;
          starts.set(v,{n:n,at:now});
          return n>$PAUSES_IN_A_ROW;
        };
        document.addEventListener('play',function(ev){
          var v=ev&&ev.target;
          if(!v||v.tagName!=='VIDEO'||mayPlay(v)||v.paused||insists(v))return;
          try{v.autoplay=false;v.pause();}catch(e){}
        },true);
        if(onInstagram)return;
        // Videos already refused once: a repeat play() from the page's own retry gets the same
        // rejected promise with no pause() or attribute write, so a stopped feed stays quiet.
        var origPlay=proto.play;
        var refused=new WeakMap();
        var refuse=function(v){
          var rp=refused.get(v);
          if(rp)return rp;
          try{v.autoplay=false;v.preload='none';if(!v.paused)v.pause();}catch(e){}
          rp=Promise.reject(new DOMException('Playback requires user interaction','NotAllowedError'));
          try{rp.catch(function(){});}catch(e){}
          refused.set(v,rp);
          return rp;
        };
        proto.play=function(){
          if(this&&this.tagName==='VIDEO'){
            if(!mayPlay(this))return refuse(this);
            refused.delete(this);
          }
          return origPlay.apply(this,arguments);
        };
      }catch(e){}
    })();
    """.trimIndent()
