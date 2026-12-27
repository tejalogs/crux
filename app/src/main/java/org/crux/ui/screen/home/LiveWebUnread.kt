package org.crux.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.crux.data.model.tab.UiTimelineTabItem
import org.crux.data.repository.SettingsRepository
import org.crux.di.koinInject

/*
 * Unread dots read only what a site's own page, already open in Crux, shows: the count in its
 * title and the badges on its own nav links. Nothing is requested, loaded, clicked or marked read.
 */

/** The most a count is shown as; above it the dot reads "99+". */
internal const val UNREAD_DISPLAY_MAX = 99

private const val UNREAD_TITLE_DIGITS_MAX = 3
private val TITLE_COUNT_REGEX = Regex("^\\s*\\((\\d{1,$UNREAD_TITLE_DIGITS_MAX})\\+?\\)(?=\\s)")

/**
 * The unread count a site puts first in its page title, as in "(3) Home / X" or "(12+) Instagram".
 * Null when there is none: no leading count, a year such as "(2024) Recap", or a count of zero.
 */
internal fun parseTitleUnreadCount(title: String?): Int? =
    title
        ?.let { TITLE_COUNT_REGEX.find(it)?.groupValues?.get(1)?.toIntOrNull() }
        ?.takeIf { it > 0 }

/** Console message the page observer posts: this prefix, a colon, then the count. */
internal fun bridgeUnreadPrefix(bridgeToken: String = ""): String = PageMarkers.bridgeMessage("unread", bridgeToken)

/** The count in [message] when it is the unread bridge message of this page, else null. */
internal fun parseUnreadBridgeMessage(
    message: String?,
    bridgeToken: String = "",
): Int? {
    val prefix = bridgeUnreadPrefix(bridgeToken) + ":"
    if (message == null || !message.startsWith(prefix)) return null
    return message.removePrefix(prefix).toIntOrNull()?.coerceIn(0, UNREAD_BADGE_SUM_MAX)
}

private const val UNREAD_BADGE_SUM_MAX = 9_999

/** "7", or "99+" above [UNREAD_DISPLAY_MAX]; null for nothing to show. */
internal fun unreadBadgeLabel(count: Int): String? =
    when {
        count <= 0 -> null
        count > UNREAD_DISPLAY_MAX -> "$UNREAD_DISPLAY_MAX+"
        else -> count.toString()
    }

/** Whether [site] puts its unread count first in its page titles; Reddit and Mastodon titles are user text. */
internal fun siteTitleCarriesUnread(site: LiveWebSite): Boolean =
    when (site) {
        LiveWebSite.X, LiveWebSite.Instagram, LiveWebSite.LinkedIn -> true
        LiveWebSite.Reddit, LiveWebSite.Mastodon -> false
    }

/**
 * The nav links whose badges count as unread, as CSS selectors, for [site]. Exact links only, so
 * a link inside page content (a post, a conversation row) never matches.
 */
internal fun unreadNavSelectors(site: LiveWebSite): List<String> =
    when (site) {
        LiveWebSite.X -> {
            // The newer client's messages are at /i/chat. A site's message links count once, whichever it shows.
            listOf("a[href=\"/notifications\"]", "a[href=\"/messages\"]", "a[href=\"/i/chat\"]")
        }

        LiveWebSite.Instagram -> {
            listOf("a[href=\"/notifications/\"]", "a[href=\"/direct/inbox/\"]")
        }

        LiveWebSite.LinkedIn -> {
            listOf(
                "a[href=\"/notifications/\"]",
                "a[href=\"https://www.linkedin.com/notifications/\"]",
                "a[href=\"/messaging/\"]",
                "a[href=\"https://www.linkedin.com/messaging/\"]",
            )
        }

        LiveWebSite.Reddit -> {
            listOf("a[href=\"/notifications\"]", "a[href=\"/message/inbox\"]", "a[href=\"/message/unread\"]")
        }

        LiveWebSite.Mastodon -> {
            listOf("a.column-link[href=\"/notifications\"]")
        }
    }

/** At most one read of the page per this long, however often it changes. */
internal const val UNREAD_SCAN_THROTTLE_MS = 2_000

private fun quoteJs(value: String): String = "'" + value.replace("\\", "\\\\").replace("'", "\\'") + "'"

/**
 * A document-start script that sums the badge counts (one per nav link) on [site]'s own nav links and posts the sum
 * when it changes. It only reads: no clicks, no requests, no writes to the page. It stays out of
 * other hosts, frames and composers, and says nothing until it has found the nav. The console and the
 * timer are bound at the start, and the message stands outside the functions that use it: whatever the
 * page replaces later, it never gets to see the message's secret.
 */
internal fun unreadObserverScript(
    site: LiveWebSite,
    bridgeToken: String = "",
): String {
    val hosts = site.allowedHosts.joinToString(",") { quoteJs(it) }
    val selectors = unreadNavSelectors(site).joinToString(",") { quoteJs(it) }
    val post = quoteJs(bridgeUnreadPrefix(bridgeToken) + ":")
    return """
        (function(){
          try{
            if(window.top!==window)return;
            var hosts=[$hosts],h=location.hostname.toLowerCase();
            if(!hosts.some(function(x){return h===x||h.endsWith('.'+x)}))return;
            var sels=[$selectors];
            var say=console.debug.bind(console),wait=window.setTimeout.bind(window),Obs=window.MutationObserver,msg=$post;
            if(!Obs)return;
            var labelRx=/(\d{1,3})\+?\s+(unread|new|notifications?|messages?)/i,altLabelRx=/^(?:notifications?|messages?|messaging|direct|inbox|chat)\b[^0-9]{1,14}(\d{1,3})\+?(?:\s|$|\))/i,leafRx=/^\d{1,3}\+?$/;
            var notifPathRx=/^\/(?:i\/)?notifications$/i,msgPathRx=/^\/(?:messages|messaging|direct|direct\/inbox|message\/inbox|message\/unread|i\/chat)$/i;
            var notifAriaRx=/^\s*(?:notifications?)(?:\b|[,:(])/i,msgAriaRx=/^\s*(?:messages?|messaging|direct(?:\s+messages?)?|inbox|chat)(?:\b|[,:(])/i;
            var composerRx=/\/(compose|submit|share|intent)(\/|${'$'})|\/i\/flow\/|\/direct\/t\/|\/messaging\/thread\/|shareActive=/;
            var last=-1,timer=0;
            var cleanNavPath=function(href){
              if(!href)return '';
              return String(href).replace(/^https?:\/\/[^\/]+/i,'').replace(/[?#].*$/,'').replace(/\/+$/,'');
            };
            var parseAriaCount=function(a){
              if(!a)return 0;
              var m=labelRx.exec(a)||altLabelRx.exec(a);
              return m?parseInt(m[1],10):0;
            };
            var countIn=function(el){
              var n=parseAriaCount(el.getAttribute&&el.getAttribute('aria-label'));
              if(n>0)return n;
              var all=el.querySelectorAll('*');
              for(var i=0;i<all.length;i++){
                var c=all[i],ac=parseAriaCount(c.getAttribute('aria-label')),t=(c.children.length===0&&c.textContent||'').trim();
                if(ac>0){n=Math.max(n,ac);continue}
                if(leafRx.test(t))n=Math.max(n,parseInt(t,10));
              }
              return n;
            };
            var kindOfNav=function(el){
              var p=cleanNavPath(el.getAttribute&&el.getAttribute('href'));
              if(p){
                if(notifPathRx.test(p))return 'n';
                if(msgPathRx.test(p))return 'm';
              }
              var a=(el.getAttribute&&el.getAttribute('aria-label'))||'';
              if(a&&!/settings|preferences|filter/i.test(a)){
                if(notifAriaRx.test(a))return 'n';
                if(msgAriaRx.test(a))return 'm';
              }
              return '';
            };
            var inNavChrome=function(el){
              if(!el||!el.closest)return false;
              if(el.closest('main,article,shreddit-post,form,[contenteditable],[role="dialog"],[role="article"],[role="feed"]'))return false;
              if(el.closest('nav,header,[role="navigation"],[role="banner"],[role="tablist"]'))return true;
              for(var u=el;u&&u!==document.body&&u!==document.documentElement;u=u.parentElement){
                try{
                  var pos=getComputedStyle(u).position;
                  if(pos==='fixed'||pos==='sticky')return (u.clientHeight||0)<=140;
                }catch(e){break}
              }
              return false;
            };
            var scan=function(){
              timer=0;
              if(composerRx.test(location.pathname+location.search))return;
              var found=false,notifBest=0,msgBest=0,otherSum=0;
              for(var s=0;s<sels.length;s++){
                var els=document.querySelectorAll(sels[s]),best=0,kind='';
                if(els.length)found=true;
                for(var i=0;i<els.length;i++){
                  var el=els[i];
                  if(el.closest&&el.closest('form,[contenteditable],[role="dialog"]'))continue;
                  if(!kind)kind=kindOfNav(el);
                  best=Math.max(best,countIn(el));
                }
                if(kind==='n')notifBest=Math.max(notifBest,best);
                else if(kind==='m')msgBest=Math.max(msgBest,best);
                else otherSum+=best;
              }
              var navItems=document.querySelectorAll('nav a[href],nav button[aria-label],nav [role="button"][aria-label],nav [role="link"][aria-label],nav [role="tab"][aria-label],[role="navigation"] a[href],[role="navigation"] button[aria-label],[role="navigation"] [role="button"][aria-label],[role="navigation"] [role="link"][aria-label],[role="tablist"] a[href],[role="tablist"] [role="tab"][aria-label],header a[href],header button[aria-label],a[href*="notification"],a[href*="message"],a[href*="messaging"],a[href*="direct"]');
              for(var j=0;j<navItems.length;j++){
                var ni=navItems[j];
                if(!inNavChrome(ni))continue;
                var nk=kindOfNav(ni);
                if(!nk)continue;
                found=true;
                var nc=countIn(ni);
                if(nk==='n')notifBest=Math.max(notifBest,nc);
                else if(nk==='m')msgBest=Math.max(msgBest,nc);
              }
              var sum=notifBest+msgBest+otherSum;
              if(!found||sum===last)return;
              last=sum;
              try{say(msg+sum)}catch(e){}
            };
            var later=function(){if(!timer)timer=wait(scan,$UNREAD_SCAN_THROTTLE_MS)};
            new Obs(later).observe(document.documentElement,{childList:true,subtree:true,characterData:true});
            later();
          }catch(e){}
        })();
        """.trimIndent()
}

/** Each site's unread count, for the dock; sites without a page are simply absent. */
internal class LiveWebUnreadCounts {
    private val counts = MutableStateFlow<Map<LiveWebSite, Int>>(emptyMap())
    val flow: StateFlow<Map<LiveWebSite, Int>> get() = counts

    fun set(
        site: LiveWebSite,
        count: Int,
    ) {
        counts.value = if (count > 0) counts.value + (site to count) else counts.value - site
    }

    fun clear(site: LiveWebSite) = set(site, 0)
}

/** For the dock: the unread count of a tab's site, or 0 when the setting is off or it has none. */
@Composable
internal fun rememberDockUnreadFor(): (UiTimelineTabItem) -> Int {
    val pages = LocalLiveWebPages.current
    val repository by koinInject<SettingsRepository>()
    val enabledFlow = remember(repository) { repository.appSettings.map { it.unreadDotsOnTabs }.distinctUntilChanged() }
    val enabled by enabledFlow.collectAsState(initial = false)
    val countsFlow: StateFlow<Map<LiveWebSite, Int>> =
        remember(pages) { pages?.unreadCounts ?: MutableStateFlow<Map<LiveWebSite, Int>>(emptyMap()) }
    val counts by countsFlow.collectAsState()
    if (!enabled) return NO_UNREAD
    return { tab -> tab.liveWebSite()?.let { counts[it] } ?: 0 }
}

private val NO_UNREAD: (UiTimelineTabItem) -> Int = { 0 }
