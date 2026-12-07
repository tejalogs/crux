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
            listOf("a[href=\"/notifications\"]", "a[href=\"/messages\"]")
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
 * other hosts, frames and composers, and says nothing until it has found the nav.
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
            var dbg=console.debug,con=console,setT=window.setTimeout,Obs=window.MutationObserver;
            if(!Obs)return;
            var labelRx=/(\d{1,3})\+?\s+(unread|new)/i,leafRx=/^\d{1,3}\+?$/;
            var composerRx=/\/(compose|submit|share|intent)(\/|${'$'})|\/i\/flow\/|\/direct\/t\/|\/messaging\/thread\/|shareActive=/;
            var last=-1,timer=0;
            var countIn=function(el){
              var n=0,m=el.getAttribute&&labelRx.exec(el.getAttribute('aria-label')||'');
              if(m)return parseInt(m[1],10);
              var all=el.querySelectorAll('*');
              for(var i=0;i<all.length;i++){
                var c=all[i],a=c.getAttribute('aria-label'),t=(c.children.length===0&&c.textContent||'').trim();
                m=a&&labelRx.exec(a);
                if(m){n=Math.max(n,parseInt(m[1],10));continue}
                if(leafRx.test(t))n=Math.max(n,parseInt(t,10));
              }
              return n;
            };
            var scan=function(){
              timer=0;
              if(composerRx.test(location.pathname+location.search))return;
              var found=false,sum=0;
              for(var s=0;s<sels.length;s++){
                var els=document.querySelectorAll(sels[s]),best=0;
                if(els.length)found=true;
                for(var i=0;i<els.length;i++){
                  var el=els[i];
                  if(el.closest&&el.closest('form,[contenteditable],[role="dialog"]'))continue;
                  best=Math.max(best,countIn(el));
                }
                sum+=best;
              }
              if(!found||sum===last)return;
              last=sum;
              try{dbg.call(con,$post+sum)}catch(e){}
            };
            var later=function(){if(!timer)timer=setT.call(window,scan,$UNREAD_SCAN_THROTTLE_MS)};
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
    val enabled by enabledFlow.collectAsState(initial = true)
    val countsFlow: StateFlow<Map<LiveWebSite, Int>> =
        remember(pages) { pages?.unreadCounts ?: MutableStateFlow<Map<LiveWebSite, Int>>(emptyMap()) }
    val counts by countsFlow.collectAsState()
    if (!enabled) return NO_UNREAD
    return { tab -> tab.liveWebSite()?.let { counts[it] } ?: 0 }
}

private val NO_UNREAD: (UiTimelineTabItem) -> Int = { 0 }
