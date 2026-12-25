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
 * Watches X's page for ads that got past "Remove ads from X's data" (X_AD_SCRIPTLETS). With the data
 * filter working, none is drawn. So every new one is one the filter missed (the page check still hides
 * it). Read only: it counts and reports the number; it never hides, clicks or changes anything.
 *
 * In X's older client each ad cell is wrapped in the marker [X_PROMOTED_CELL]. In the newer one an ad
 * is told the way the page check tells it ([X_NEXT_AD_JS]), and at once: X takes an ad that has no
 * size off its list within a moment and puts the next post in its row, so there an ad counts by its
 * address, once, however often its row comes back.
 */
internal fun xAdLeakScript(bridgeToken: String): String {
    val selector = JsonPrimitive(X_PROMOTED_CELL).toString()
    val message = JsonPrimitive(bridgeAdLeakPrefix(bridgeToken) + ":").toString()
    val ran = JsonPrimitive(PageMarkers.prop("adleak")).toString()
    return """
        (function(){try{
          var ran=Symbol.for($ran);if(self[ran])return;try{Object.defineProperty(self,ran,{value:true});}catch(e){}
          var log=console.log.bind(console),SEL=$selector,MSG=$message,seen=new WeakSet(),timer=null;
          $X_NEXT_LEAKS_JS
          function scan(){
            timer=null;var n=missed,list=[];missed=0;
            try{list=document.querySelectorAll(SEL);}catch(e){}
            for(var i=0;i<list.length;i++){if(!seen.has(list[i])){seen.add(list[i]);n++;}}
            if(n)log(MSG+Math.min(n,$MAX_LEAKS_PER_MESSAGE));
          }
          function later(records){lookAt(changedRows(records));if(!timer)timer=setTimeout(scan,2000);}
          function start(){
            lookAt(document.querySelectorAll(ROW));scan();
            new MutationObserver(later).observe(document.documentElement,{childList:true,subtree:true});
          }
          if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",start,{once:true});else start();
        }catch(e){}})();
        """.trimIndent().let(::stripLineComments)
}

/** The newer client's half of [xAdLeakScript]: `lookAt` adds the ads it finds in some rows to `missed`. */
private val X_NEXT_LEAKS_JS: String =
    """
    var ROW='$X_NEXT_ROW',postSel='$X_NEXT_POST',known=new Set(),missed=0;
    $X_NEXT_SHARED_JS
    $X_NEXT_AD_JS
    function lookAt(rows){
      rows.forEach(function(r){
        var ads=[];
        try{ads=xAds(r);}catch(e){}
        ads.forEach(function(p){
          var k=p.getAttribute(p===r?'data-key':'data-href');
          if(!k||known.has(k))return;
          if(known.size>=$MAX_LEAKS_PER_MESSAGE)known.clear();
          known.add(k);
          missed++;
        });
      });
    }
    function changedRows(records){
      var rows=new Set();
      (records||[]).forEach(function(rec){
        var own=rec.target.closest?rec.target.closest(ROW):null;
        if(own){rows.add(own);return;}
        rec.addedNodes.forEach(function(n){
          if(n.nodeType!==1)return;
          if(n.matches(ROW))rows.add(n);
          else if(n.firstElementChild)n.querySelectorAll(ROW).forEach(function(r){rows.add(r);});
        });
      });
      return rows;
    }
    """.trimIndent()

/**
 * What a site report says about this install and, when it is sent from a site's sheet, about the kind
 * of page it was sent from. Never an address, a name or a word from the page, the account or the feed.
 */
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
    /** Where on the page the ad was, when the person was asked. */
    val spot: AdSpot? = null,
    /** The kind of page it was seen on. */
    val place: SitePlace? = null,
    /** What was hidden on that page so far. */
    val counts: PageReport? = null,
    /** Switches the page engine let rest because the site changed. */
    val paused: Set<SiteTweak> = emptySet(),
    /** How many rules of the public lists are in force on this site; null when unknown. */
    val listRules: Int? = null,
)

/** A report word for word as it leaves the phone, so a screen can show it first. */
internal data class SiteReportText(
    val title: String,
    val body: String,
) {
    /** For the clipboard and other apps, which have no field for a title. */
    val whole: String get() = title + "\n\n" + body
}

/** Written in English on purpose, whatever the phone speaks: it is for the people who fix the rules. */
internal fun siteReportText(info: SiteReportInfo): SiteReportText {
    val what = if (info.spot == AdSpot.Prompt || info.spot == AdSpot.Other) "something still shows" else "I still see ads"
    val body =
        buildString {
            if (info.spot == null) {
                appendLine("**What I saw** (please don't paste names or private posts):")
                appendLine()
                appendLine()
            } else {
                appendLine("What I saw: ${info.spot.reportName}")
                appendLine()
            }
            appendLine("---")
            appendLine("- App: ${info.appVersion} (${info.appVersionCode}), Android API ${info.androidSdk}")
            appendLine("- Site: ${info.site.reportName}, protection ${info.protection.name}")
            info.place?.let { appendLine("- Page: ${it.reportName}") }
            info.counts?.let { appendLine("- On this page so far: ${it.reportLine()}") }
            appendLine("- Switches on: ${info.switchesOn.reportNames()}")
            if (info.paused.isNotEmpty()) appendLine("- Paused switches: ${info.paused.reportNames()}")
            val fixes = if (info.siteFixesOn) "on, ${info.siteFixesVersion.ifEmpty { "none applied yet" }}" else "off"
            appendLine("- Get site fixes: $fixes")
            info.listRules?.let { appendLine("- Rules from public lists: $it") }
            if (info.leaksThisSession > 0) appendLine("- Ads that got past the data filter this session: ${info.leaksThisSession}")
        }
    return SiteReportText(title = "${info.site.reportName}: $what (Crux ${info.appVersion})", body = body.trimEnd())
}

/** A GitHub "new issue" address with the title and body filled in; the person reviews and sends it. */
internal fun siteReportUrl(info: SiteReportInfo): String {
    val text = siteReportText(info)
    return SITE_REPORT_ISSUE_URL + "?title=" + encode(text.title) + "&body=" + encode(text.body)
}

private fun Collection<SiteTweak>.reportNames(): String = sortedBy { it.ordinal }.joinToString(", ") { it.name }.ifEmpty { "none" }

private fun PageReport.reportLine(): String =
    "$adsRemoved ads removed, $adsHidden ads hidden, $extrasHidden other things hidden, $requestsStopped requests stopped"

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
