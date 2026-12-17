package org.crux.ui.screen.home

import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder

/** Where "I still see ads" reports go: a new issue on Crux's own repository, sent by the person. */
internal const val SITE_REPORT_ISSUE_URL = "https://github.com/tejalogs/crux/issues/new"

/** Leak counts above this are treated as made up by the page and ignored. */
private const val MAX_LEAKS_PER_MESSAGE = 500

/** Sent by [xAdLeakScript], followed by ":" and how many new ads it saw. */
internal fun bridgeAdLeakPrefix(bridgeToken: String = ""): String = PageMarkers.bridgeMessage("ad-leak", bridgeToken)

/** How many leaked ads a message from the page reports, or null when it is not a leak message. */
internal fun parseAdLeakMessage(
    message: String?,
    bridgeToken: String,
): Int? {
    val prefix = bridgeAdLeakPrefix(bridgeToken) + ":"
    if (message == null || !message.startsWith(prefix)) return null
    return message.substring(prefix.length).toIntOrNull()?.takeIf { it in 1..MAX_LEAKS_PER_MESSAGE }
}

/**
 * Watches X's page for ads that got past "Remove ads from X's data" (X_AD_SCRIPTLETS). Each ad cell
 * X draws is wrapped in the marker [X_PROMOTED_CELL]; with the data filter working, none is drawn.
 * So every new ad cell is one the filter missed (the page check still hides it). Read only: it
 * counts elements and reports the number; it never hides, clicks or changes anything.
 */
internal fun xAdLeakScript(bridgeToken: String): String {
    val selector = JsonPrimitive(X_PROMOTED_CELL).toString()
    val message = JsonPrimitive(bridgeAdLeakPrefix(bridgeToken) + ":").toString()
    val ran = JsonPrimitive(PageMarkers.prop("adleak")).toString()
    return """
        (function(){try{
          var ran=Symbol.for($ran);if(self[ran])return;try{Object.defineProperty(self,ran,{value:true});}catch(e){}
          var log=console.log.bind(console),SEL=$selector,MSG=$message,seen=new WeakSet(),timer=null;
          function scan(){
            timer=null;var n=0,list;
            try{list=document.querySelectorAll(SEL);}catch(e){return;}
            for(var i=0;i<list.length&&n<$MAX_LEAKS_PER_MESSAGE;i++){if(!seen.has(list[i])){seen.add(list[i]);n++;}}
            if(n)log(MSG+n);
          }
          function later(){if(!timer)timer=setTimeout(scan,2000);}
          function start(){scan();new MutationObserver(later).observe(document.documentElement,{childList:true,subtree:true});}
          if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",start,{once:true});else start();
        }catch(e){}})();
        """.trimIndent()
}

/** What a site report says about this install. Nothing from the page, the account or the feed. */
internal data class SiteReportInfo(
    val site: LiveWebSite,
    val appVersion: String,
    val appVersionCode: Int,
    val androidSdk: Int,
    val protection: ProtectionLevel,
    val switchesOn: List<SiteTweak>,
    val siteFixesOn: Boolean,
    val siteFixesVersion: String,
    val leaksThisSession: Int,
)

/** A GitHub "new issue" address with the title and body filled in; the person reviews and sends it. */
internal fun siteReportUrl(info: SiteReportInfo): String {
    val title = "${info.site.reportName}: I still see ads (Crux ${info.appVersion})"
    val body =
        buildString {
            appendLine("**What I saw** (please don't paste names or private posts):")
            appendLine()
            appendLine()
            appendLine("---")
            appendLine("- App: ${info.appVersion} (${info.appVersionCode}), Android API ${info.androidSdk}")
            appendLine("- Site: ${info.site.reportName}, protection ${info.protection.name}")
            appendLine("- Switches on: ${info.switchesOn.sortedBy { it.ordinal }.joinToString(", ") { it.name }.ifEmpty { "none" }}")
            val fixes = if (info.siteFixesOn) "on, ${info.siteFixesVersion.ifEmpty { "none applied yet" }}" else "off"
            appendLine("- Get site fixes: $fixes")
            if (info.leaksThisSession > 0) appendLine("- Ads that got past the data filter this session: ${info.leaksThisSession}")
        }
    return SITE_REPORT_ISSUE_URL + "?title=" + encode(title) + "&body=" + encode(body.trimEnd())
}

private val LiveWebSite.reportName: String
    get() =
        when (this) {
            LiveWebSite.X -> "X"
            LiveWebSite.Reddit -> "Reddit"
            LiveWebSite.Instagram -> "Instagram"
            LiveWebSite.LinkedIn -> "LinkedIn"
            LiveWebSite.Mastodon -> "Mastodon"
        }

private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
