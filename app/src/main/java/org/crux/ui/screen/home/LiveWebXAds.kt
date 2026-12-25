package org.crux.ui.screen.home

/**
 * A post whose author line lacks its age, a link to the post itself: X's new client leaves it out on
 * promoted and boosted posts, and only on those. Finds nothing once X calls that line something else.
 */
private const val X_NEXT_AGELESS = ":has(.x-middot-group):not(:has(.x-middot-group a[href*=\"/status/\"]))"

private val X_NEXT_MORE_ICON = xNextIcon("icon-more-dots-hor")

/**
 * Ads in X's new client, from the first paint, in any language. Each is a post's outer box that holds
 * something only an ad has:
 * - the promoted label. This is EasyList's rule for X (GPL-3.0), held to the box of a post here.
 * - no age in the author line, together with a link right before the post's menu button: the "Ad"
 *   label leads to the advertiser. The other link X can put there starts an advert for one's own post.
 * - no age, together with an advert's click id or X's "boosted by" rocket. The missing age alone would
 *   be too little to hide a post for, and so would the id: people paste links that have it.
 */
internal val X_NEXT_AD_CSS: List<String> =
    listOf(
        ":has([id\$=\"-promoted\"],[data-ad-disclosure])",
        X_NEXT_AGELESS +
            ":has(${X_NEXT_MORE_ICON.split(',').joinToString(",") { "a:not([href*=\"/status/\"]):not([href*=\"quick_promote\"]) + button $it" }})",
        "$X_NEXT_AGELESS:has(a[target=\"_blank\"][href*=\"twclid=\"],${xNextIcon("icon-rocket")})",
    ).map { X_NEXT_POST_BOX + it }

/**
 * The same signs for the row tests, read more closely: only in the post itself, never in one it
 * quotes, and also where a build wraps the label in a box of its own. This is what hides ads on a
 * WebView without `:has()`, and what folds the whole row. Also a row X itself calls promoted, and
 * promoted trends, which carry the promoted icon outside any post. (Inside a post that icon proves
 * nothing: a paid partnership label has it too.)
 */
internal val X_NEXT_AD_JS: String =
    """
    var xMenuButton=function(p){var i=xIn(p,'$X_NEXT_MORE_ICON')[0];return i?i.closest('button'):null};
    var xHasAge=function(p,menu){
      var all=xIn(p,'a[href*="/status/"],button');
      for(var i=0;i<all.length&&all[i]!==menu;i++){
        if(all[i].getAttribute('aria-hidden')!=='true'&&/\/status\/[0-9]+\/?$/.test(xLinkPath(all[i])))return true;
      }
      return false;
    };
    // The label beside the menu button of a post without an age: one link in it, to a profile and nothing
    // else. It leads to who pays, mostly the author, so it is one more link to them after their name, and
    // not that name or handle itself.
    var xAdLabel=function(p,menu){
      var b=menu.previousElementSibling;
      if(!b||b.querySelector('img')||b.closest('[id$="-author"]')||/^\s*@/.test(b.textContent||'')||xHasAge(p,menu))return false;
      var links=b.matches('a[href]')?[b]:xAll(b,'a[href]'),to=links.length===1?xLinkPath(links[0]).toLowerCase():'';
      if(!/^\/[a-z0-9_]{1,15}\/?$/.test(to))return false;
      if(to.replace(/\/$/,'')!=='/'+xIdOf(p).by)return true;
      var all=xIn(p,'a[href]');
      for(var i=0;i<all.length&&all[i]!==links[0];i++){
        if(xLinkPath(all[i]).toLowerCase()===to&&(all[i].textContent||'').trim())return true;
      }
      return false;
    };
    var xIsAd=function(p){
      if(xIn(p,'[id$="-promoted"],[data-ad-disclosure]').length)return true;
      var menu=xMenuButton(p);
      if(!menu)return false;
      if(xAdLabel(p,menu))return true;
      return !xHasAge(p,menu)&&xIn(p,'a[href*="twclid="],${xNextIcon("icon-rocket")}').length>0;
    };
    var xPromotedCards=function(r){
      return xAll(r,'[data-navigation-stop]').filter(function(p){
        return !p.closest('article')&&!p.querySelector('article')&&!!p.querySelector('${xNextIcon("icon-promoted-square-fill")}');
      });
    };
    var xAds=function(r){
      var opened=xBoxes(r).length>xPosts(r).length;
      if(!opened&&/^promoted-/.test(r.getAttribute('data-key')||''))return [r];
      return xPosts(r).filter(xIsAd).concat(xPromotedCards(r));
    };
    """.trimIndent()
