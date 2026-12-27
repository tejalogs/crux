package org.crux.ui.screen.home

/*
 * X's new web client. X has been moving signed-in people to it since autumn 2026, can move them back,
 * and sends a page the new client lacks to the old one, so every rule for either is on every X page.
 *
 * Its feed is one list that re-uses its rows: `li[data-index]`, one row for one entry, where an entry
 * may be a whole thread or a box such as "Who to follow". Its class names are made by a compiler and
 * change; what is used here are the names its own code asks for.
 */

/** One row of the new client's list. */
internal const val X_NEXT_ROW: String = "li[data-index]"

/**
 * The outer box of a post, a trend, an account or a quoted post in that list, told apart by the
 * address it leads to. The post the person opened has no address, so no rule here ever finds it.
 */
internal const val X_NEXT_UNIT: String = "[data-navigation-stop][data-href]"

/** A post quoted inside another one. */
internal const val X_NEXT_QUOTE: String = "[data-slot=\"embedded-tweet-frame\"],.embedded-tweet"

/** A post in the new client, never one that is quoted. Plain, so that every WebView can read it. */
internal const val X_NEXT_POST: String =
    "[data-navigation-stop]:not([data-slot=\"embedded-tweet-frame\"]):not(.embedded-tweet)>article"

/**
 * What the stylesheet may hide of the new client's list: the outer box of a post. Never a quoted post,
 * which goes or stays with the post around it. And never one that is marked as only blanked: the sign
 * came after it was drawn, so it keeps its height (see [ROW_MARKS_JS]).
 */
internal val X_NEXT_POST_BOX: String =
    "$X_NEXT_UNIT:not([data-slot=\"embedded-tweet-frame\"]):not(.embedded-tweet)" +
        ":not([${EngineMarks.row}=\"2\"]):not([${EngineMarks.row}=\"2\"] *)"

/** A selector, from a public list say, whose subject is a whole row of the new client's list. */
internal val X_NEXT_ROW_RULE: Regex = Regex("""(?:^|[\s>])li(?:\[[^\]]*]|:(?:has|not)\(.*\))*$""")

/** What the author wrote, and the card, pictures and author line under and above it. */
internal const val X_NEXT_TEXT: String =
    "[data-navigation-stop] [id\$=\"-text\"],[data-navigation-stop] [id\$=\"-attachments\"]," +
        "[data-navigation-stop] [id\$=\"-author\"],[data-navigation-stop] [dir=\"auto\"],[data-immersive-viewer] [dir=\"auto\"],[data-slot=\"embedded-tweet-frame\"]"

/** A post's Save button while the post is not saved yet. */
internal const val X_NEXT_BOOKMARK_BUTTON: String =
    "[data-engagement-action=\"bookmark\"] button:not([aria-pressed=\"true\"])"

/** The "For you" tab of the new client's Home, in any language, while another tab is the selected one. */
internal const val X_NEXT_FOR_YOU_TAB: String =
    "[role=\"tab\"][data-pinned-timeline=\"for-you\"]:not([aria-selected=\"true\"])"

/** The numbers beside the new client's action icons; the icon stays, so it can still be tapped. */
internal val X_NEXT_METRICS_CSS: List<String> =
    listOf(
        "[data-engagement-action] svg + span",
        "a[href*=\"/status/\"][href\$=\"/reposts\"]:not([role=\"tab\"])",
    )

/** Either form in which the new client draws one of its icons. */
internal fun xNextIcon(name: String): String = "[href=\"#$name\"],[data-icon=\"$name\"]"

/**
 * What the row tests of X's switches share: how to tell the posts in a row apart, and which parts
 * belong to a post itself and not to one it quotes. Runs inside the engine's closure, after
 * [ROW_MARKS_JS], so it can use the engine's own helpers (clean, keep, postSel and so on).
 */
internal val X_NEXT_SHARED_JS: String =
    """
    var xAll=function(e,sel){return [].slice.call(e.querySelectorAll(sel))};
    var xText=function(e){return e?clean(e.textContent):''};
    var xHolds=function(r,sel){return !!r.querySelector(sel)};
    var xIsForm=function(r){return xHolds(r,'input,textarea,form,[contenteditable]')};
    // Home and a post's page, the two places where a box of X's own is never what the person came for.
    var xFeedRx=/^\/home\/?$|^\/(?:i\/web|[^\/]+)\/status\/[0-9]+\/?$/;
    // The address of the page a row belongs to. X lays photos, videos, the composer and more over a page
    // and gives each an address of its own, while the list behind it stays as it is. So a list first seen
    // on Home or a post's page still counts as that page for as long as one of its rows holds what it held.
    var xLists=new WeakMap(),xHeld=new WeakMap();
    var xPath=function(r){
      var now=location.pathname||'',list=r.parentElement,was=list&&xLists.get(list);
      if(xFeedRx.test(now)){if(list)xLists.set(list,now);xHeld.set(r,rowKeyOf(r));return now;}
      if(!was)return now;
      if([].some.call(list.children,function(l){return xHeld.has(l)&&xHeld.get(l)===rowKeyOf(l)})){xHeld.set(r,rowKeyOf(r));return was;}
      xLists.delete(list);
      return now;
    };
    var xOnFeed=function(r){return xFeedRx.test(xPath(r))};
    // Messages, notices, settings and what a person pays for: a link there is part of what they came to read.
    var xIsPersonal=function(){return /^\/(settings|notifications|messages|i\/(premium|verified|monetization|chat|messages))(\/|_|$)/i.test(location.pathname||'')};
    var xLinkPath=function(a){return (a.getAttribute('href')||'').replace(/^https?:\/\/[^\/]+/i,'').replace(/[?#].*$/,'')};
    var xOwns=function(p,e){
      var q=e.closest('$X_NEXT_QUOTE'),a=e.closest('article');
      var outer=a&&a.parentElement&&a.parentElement.closest('article');
      return !(q&&q!==p&&p.contains(q))&&!(outer&&p.contains(outer));
    };
    var xIn=function(p,sel){return xAll(p,sel).filter(function(e){return xOwns(p,e)})};
    // The box around every post in a row, the opened one too.
    var xBoxes=function(r){
      return xAll(r,postSel).map(function(a){return a.closest('[data-navigation-stop]')}).filter(function(p){
        return p&&!(p.parentElement&&p.parentElement.closest('article'));
      });
    };
    // The posts in a row a switch may look at: every one but the opened post.
    var xPosts=function(r){return xBoxes(r).filter(function(p){return p.hasAttribute('data-href')})};
    // The author and the number of a post, from its address.
    var xIdOf=function(p){
      var m=/^(?:https?:\/\/[^\/]+)?\/([A-Za-z0-9_]{1,15})\/status\/([0-9]+)/.exec(p.getAttribute('data-href')||'');
      return m?{by:m[1].toLowerCase(),id:m[2]}:{by:'',id:''};
    };
    // The heading of a row that is not one post: the first one outside every post.
    var xHead=function(r){return xText(xAll(r,'h1,h2,[role="heading"]').filter(function(h){return !h.closest('article')})[0])};
    // The signed-in person's own handle: from the profile link of the older client's menu, or their
    // picture on the account button in either one's top bar. Empty until a page with one of them was open.
    var xMe=function(){
      if(!keep.xMe){
        var a=document.querySelector('a[data-testid="AppTabBar_Profile_Link"]');
        var i=document.querySelector('button[aria-label="Account menu"] img[alt^="@"],header button img[alt^="@"]');
        var o=document.querySelector('[data-testid="DashButton_ProfileIcon_Link"] [data-testid^="UserAvatar-Container-"]');
        var name=a?xLinkPath(a):i?i.getAttribute('alt'):o?o.getAttribute('data-testid').slice(21):'';
        keep.xMe=(name||'').replace(/^[\/@]|\/$/g,'').toLowerCase();
      }
      return keep.xMe;
    };
    // The whole row when nothing in it but what was found can be read or tapped, else only that.
    var xWhole=function(r,found){
      if(!found.length)return null;
      var rest=xAll(r,'[data-navigation-stop],a[href],button,h1,h2,[role="heading"]').some(function(e){
        return !found.some(function(p){return p.contains(e)});
      });
      return rest?found:true;
    };
    """.trimIndent()
