package org.crux.ui.screen.home

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The label shown after a link to a known forwarding address, before the target site. */
internal const val FORWARD_LABEL_PREFIX = "ad address for "

/**
 * Forwarding addresses known when this version was built, so labels work with "Get site fixes" off.
 * The fixes file ([SiteRulesOverlay.forwardingDomains]) adds new ones between releases.
 */
internal val KNOWN_FORWARDING_DOMAINS: Map<String, String> =
    listOf(
        "whatwentviraltoday.com",
        "outlierposts.com",
        "whypostsgoviral.com",
        "viralpostexamples.com",
        "viralformatexamples.com",
        "viralhookexamples.com",
        "winningadexamples.com",
    ).associateWith { "tryvolume.app" }

/** Links checked per pass; the rest wait for the next pass, 400 ms later. */
private const val FORWARD_LABEL_MAX_LINKS = 2_000

internal fun forwardLabelScript(domains: Map<String, String>): String? {
    if (domains.isEmpty()) return null
    val map = JsonObject(domains.mapValues { JsonPrimitive(it.value) }).toString()
    val attr = PageMarkers.attr("forward")
    val ran = JsonPrimitive(PageMarkers.prop("forward")).toString()
    val prefix = JsonPrimitive(FORWARD_LABEL_PREFIX).toString()
    return """
        (function(){try{
          var ran=Symbol.for($ran);if(self[ran])return;try{Object.defineProperty(self,ran,{value:true});}catch(e){}
          var M=$map,A="$attr",P=$prefix,has=Object.prototype.hasOwnProperty;
          function hostOf(t){
            t=(t||"").trim().toLowerCase();
            if(!t||t.length>120||/\s/.test(t))return null;
            t=t.replace(/^https?:\/\//,"").replace(/^www\./,"").replace(/(\u2026|\.)+${'$'}/,"");
            var i=t.search(/[\/?#:]/);if(i>=0)t=t.slice(0,i);
            return t;
          }
          function check(a){
            var h=hostOf(a.textContent),to=h&&has.call(M,h)?P+M[h]:null;
            if(to){if(a.getAttribute(A)!==to)a.setAttribute(A,to);}
            else if(a.hasAttribute(A))a.removeAttribute(A);
          }
          // Links waiting to be checked. Only new subtrees are walked; a change inside a link checks that link.
          var pend=new Set(),queued=false;
          function linkOf(n){
            if(n&&n.nodeType===3)n=n.parentNode;
            return n&&n.nodeType===1&&n.closest?n.closest("a[href]"):null;
          }
          function addTree(n){
            if(!n||n.nodeType!==1)return void (n&&linkOf(n)&&pend.add(linkOf(n)));
            var up=linkOf(n);if(up)pend.add(up);
            if(n.tagName==="A")return;
            var list=n.getElementsByTagName("a");
            for(var i=0;i<list.length;i++)if(list[i].hasAttribute("href"))pend.add(list[i]);
          }
          function flush(){
            queued=false;var done=0;
            for(var a of pend){
              if(done>=$FORWARD_LABEL_MAX_LINKS)break;
              pend.delete(a);done++;
              if(a.isConnected)try{check(a);}catch(e){}
            }
            if(pend.size)later();
          }
          function later(){if(queued)return;queued=true;setTimeout(flush,400);}
          function start(){
            var s=document.createElement("style");
            s.textContent="a["+A+"]::after{content:\" \\00b7  \" attr("+A+");font-size:.85em;font-weight:400;opacity:.75;}";
            (document.head||document.documentElement).appendChild(s);
            addTree(document.body||document.documentElement);flush();
            new MutationObserver(function(records){
              for(var i=0;i<records.length;i++){
                var r=records[i],up=linkOf(r.target);
                if(up)pend.add(up);
                if(r.type==="childList")for(var k=0;k<r.addedNodes.length;k++)addTree(r.addedNodes[k]);
              }
              if(pend.size)later();
            }).observe(document.documentElement,{childList:true,subtree:true,characterData:true});
          }
          if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",start,{once:true});else start();
        }catch(e){}})();
        """.trimIndent()
}
