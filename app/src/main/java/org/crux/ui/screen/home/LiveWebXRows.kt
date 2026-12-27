package org.crux.ui.screen.home

// The signs of a promo reply, shared by the rules for both of X's clients. Each is a JavaScript
// regular expression: a messaging, adult or bio-link address; "link in bio" wording; a crypto
// contract address.
internal const val X_PROMO_LINK_RX: String =
    """/(^|[^a-z0-9.-])(t\.me|telegram\.me|wa\.me|chat\.whatsapp\.com|discord\.gg|onlyfans\.com|fansly\.com|linktr\.ee|beacons\.ai|allmylinks\.com)\/[a-z0-9_+@]/i"""
internal const val X_PROMO_PITCH_RX: String =
    """/\b(link|vids?|videos?|pics?|content) (is )?in (my )?bio\b|\bmore in my bio\b|\b(check|see|visit|open|tap)( out)? my (bio|pinned|profile)\b|\bjoin (my|our) (telegram|whatsapp|signal|discord)( group| channel)?\b/i"""
internal const val X_PROMO_COIN_RX: String =
    """/\b0x[0-9a-fA-F]{40}\b|\bCA ?: ?[1-9A-HJ-NP-Za-km-z]{32,44}\b/"""

/** A video, or the picture that stands in for one until its player has loaded. */
internal const val X_NEXT_VIDEO: String = "video,img[src*=\"video_thumb/\"]"

/** The bar of live Spaces and broadcasts above the new client's feed, all of it. Never a link in a post. */
internal const val X_NEXT_LIVE_BAR: String =
    "[role=\"list\"]:has(> [role=\"listitem\"] > a[href^=\"/i/spaces/\"],> [role=\"listitem\"] > a[href^=\"/i/broadcasts/\"])"

/**
 * A post of the new client that holds a video or GIF, its own or one it quotes. A video is a picture
 * until its player has loaded, and X takes that picture from an address of its own. The post opened on
 * its page has no address, so a video opened from a link still plays.
 */
internal val X_NEXT_VIDEO_POST: String = "$X_NEXT_POST_BOX:has($X_NEXT_VIDEO)"

/*
 * Rows of X's new client that are a box of X's own and hold no post: accounts to follow, trends,
 * prompts to buy or to use the app, and live audio. Each is known by where its links lead, which is
 * the same in every language; a heading is read only where X gives the box no such link. Each block
 * is the TweakRule.rowJs of one switch and uses the helpers of X_NEXT_SHARED_JS.
 */

/**
 * "Who to follow" and its kin. Never on the page that is this list, which a person opens to see it,
 * and never in messages.
 */
internal val X_NEXT_FOLLOW_JS: String =
    """
    var xFollowRow=function(r){
      if(xBoxes(r).length||xIsForm(r)||/^\/(i\/(connect_people|chat|messages)|messages)/.test(location.pathname||''))return false;
      if(/^who-to-(follow|subscribe)/.test(r.getAttribute('data-key')||''))return true;
      if(!xHolds(r,'.x-avatar,img[alt^="@"]'))return false;
      if(xHolds(r,'a[href^="/i/connect_people"]'))return true;
      return xOnFeed(r)&&/^(who to follow|relevant people|creators for you)$/i.test(xHead(r));
    };
    """.trimIndent()

/** Trends stay on Explore and in search, where a person goes to see them. */
internal val X_NEXT_TREND_JS: String =
    """
    var xTrendRow=function(r){
      if(!xOnFeed(r)||xBoxes(r).length||xIsForm(r))return false;
      return xHolds(r,'[data-navigation-stop][data-href^="/i/trending/"],[data-navigation-stop][data-href^="/search?"],a[href^="/i/trends"]');
    };
    """.trimIndent()

/** A box that sells Premium or Grok, never one about a limit, a payment or the account. */
internal val X_NEXT_UPSELL_JS: String =
    """
    var xUpsellRow=function(r){
      if(xBoxes(r).length||xIsForm(r)||xIsPersonal())return false;
      if(!xHolds(r,'a[href*="/i/premium"],a[href*="premium_sign_up"],a[href*="/i/verified"],a[href*="/verified-orgs-signup"],$X_GROK_LINK'))return false;
      return !accountNotice.test(xText(r));
    };
    """.trimIndent()

/** A box that asks to use X's app. Never a message, which may link to an app store itself. */
internal val X_NEXT_APP_JS: String =
    """
    var xAppRow=function(r){
      if(xBoxes(r).length||xIsForm(r)||xIsPersonal()||accountNotice.test(xText(r)))return false;
      return xAll(r,'a,button').some(function(b){
        return uAppHrefRx.test(b.getAttribute('href')||'')||!!(prompts&&prompts.test(xText(b)));
      });
    };
    """.trimIndent()

/** [X_NEXT_LIVE_BAR] for the row tests, which need no `:has()`. */
internal val X_NEXT_LIVE_JS: String =
    """
    var xLiveBars=function(r){
      return xAll(r,'[role="list"]').filter(function(l){
        return !l.closest('article')&&[].some.call(l.children,function(i){
          return i.firstElementChild&&/^\/i\/(spaces|broadcasts)\//.test(i.firstElementChild.getAttribute('href')||'');
        });
      });
    };
    """.trimIndent()

/** Posts with a video ([X_NEXT_VIDEO_POST]) for the row tests. */
internal const val X_NEXT_VIDEOS_JS: String =
    "var xVideos=function(r){return xPosts(r).filter(function(p){return xHolds(p,'$X_NEXT_VIDEO')})};"

/**
 * Promo replies on a post's own page (see [X_PROMO_REPLY_JS]). Ids grow with time, so only what is
 * newer than the opened post is read, and never its author's replies or one's own: while somebody is
 * signed in and it is not known who, no reply goes.
 */
internal val X_NEXT_PROMO_JS: String =
    """
    // Who wrote the opened post: in the address, or, on an /i/ address, in the post itself.
    var xOpenedBy=function(who,id){
      if(who!=='i'&&who!=='i/web')return who.toLowerCase();
      var known=keep.xOpenedBy||(keep.xOpenedBy={});
      if(!known[id]){
        var box=xBoxes(document).filter(function(p){return !p.hasAttribute('data-href')})[0];
        var a=box&&xIn(box,'a[href]').filter(function(l){return /^\/[A-Za-z0-9_]{1,15}\/?$/.test(xLinkPath(l))})[0];
        if(a)known[id]=xLinkPath(a).replace(/\//g,'').toLowerCase();
      }
      return known[id]||'';
    };
    // The name people see, with the emoji X draws as pictures. The author's own picture is not part of it.
    var xNameOf=function(p,by){
      var line=xIn(p,'[id$="-author"]')[0]||(xIn(p,'a[href="/'+by+'" i]').filter(function(a){return !a.querySelector('img[alt^="@"]')})[0]);
      if(!line)return '';
      return xText(line)+xAll(line,'img[alt]').map(function(i){var t=i.getAttribute('alt')||'';return t.charAt(0)==='@'?'':t}).join('');
    };
    var xPitches=function(p,by){
      var words=xIn(p,'[id$="-text"],[id$="-attachments"],[dir="auto"],a[target="_blank"]').map(function(e){return e.textContent||''}).join(' ');
      if($X_PROMO_LINK_RX.test(words)||$X_PROMO_PITCH_RX.test(words)||$X_PROMO_COIN_RX.test(words))return true;
      var name=xNameOf(p,by);
      return $X_PROMO_PITCH_RX.test(name)||/🔞/.test(name);
    };
    var xPromos=function(r){
      var at=/^\/([A-Za-z0-9_]{1,15}|i\/web)\/status\/([0-9]+)\/?$/.exec(xPath(r));
      if(!at||(!xMe()&&$X_ACCOUNT_ID_JS))return [];
      return xPosts(r).filter(function(p){
        var w=xIdOf(p),id=at[2];
        if(!w.id||w.id.length<id.length||(w.id.length===id.length&&w.id<=id)||!xPitches(p,w.by))return false;
        var by=xOpenedBy(at[1],id);
        return !!by&&w.by!==by&&w.by!==xMe();
      });
    };
    """.trimIndent()
