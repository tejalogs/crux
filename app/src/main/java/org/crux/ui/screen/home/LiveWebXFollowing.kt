package org.crux.ui.screen.home

/**
 * JavaScript that finds the number of the account signed in to X, the way X's own code does: from the
 * cookie X leaves readable for its page. Null when nobody is signed in.
 */
internal const val X_ACCOUNT_ID_JS: String =
    "(function(){var c=/(?:^|;\\s*)twid=([^;]+)/.exec(document.cookie),m=c&&/u=(\\d+)/.exec(decodeURIComponent(c[1]));return m?m[1]:null})()"

/**
 * Makes X open on Following, newest posts first: runs before the page's own code and sets the two
 * choices X's newer client keeps in the page's storage, "Following" and "Recent", exactly as a tap on
 * them would. Nothing is written when they are set already, when nobody is signed in, or in a frame.
 *
 * Only for the first page the app loads when it opens X. After that the person's own choice counts:
 * X saves a tap on "For you" the same way, and it lasts until the app opens X again. If X goes back to
 * "For you" by itself, that too lasts only until then, and its tab shows as long as it is the open one.
 *
 * The older client keeps this choice in a database of its own that is not ready before the page is, and
 * never reads these two. It opens on the tab it showed last: tapping Following once is enough there,
 * and tapping it for the person is not something the app does.
 */
internal fun xOpenOnFollowingScript(): String =
    """
    (function(){
      try{
        if(window.top!==window||!/(^|\.)(x|twitter)\.com$/.test(location.hostname))return;
        var id=$X_ACCOUNT_ID_JS;
        if(!id)return;
        [['home.selectedTimeline.','following'],['home.followingSort.','recent']].forEach(function(v){
          if(localStorage.getItem(v[0]+id)!==v[1])localStorage.setItem(v[0]+id,v[1]);
        });
      }catch(e){}
    })();
    """.trimIndent()

/**
 * What to run before the first page when the app opens [site], or null. It must not run on later
 * pages (see [xOpenOnFollowingScript]), so it is not among [LiveWebConfig.documentStartScripts].
 */
internal fun LiveWebConfig.firstPageScript(site: LiveWebSite): String? =
    xOpenOnFollowingScript().takeIf {
        site == LiveWebSite.X && SiteTweak.XOpenOnFollowing in tweaks && !rulesOverlay.disables(SiteTweak.XOpenOnFollowing)
    }
