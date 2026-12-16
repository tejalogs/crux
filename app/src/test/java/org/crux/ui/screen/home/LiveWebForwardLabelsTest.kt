package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/** Runs [forwardLabelScript] under node against a fake page shaped like X's post text. */
class LiveWebForwardLabelsTest {
    private val domains = mapOf("whatwentviraltoday.com" to "tryvolume.app", "outlierposts.com" to "tryvolume.app")

    @Test
    fun noListNoScript() {
        assertNull(forwardLabelScript(emptyMap()))
    }

    @Test
    fun theScriptOnlyLabelsAndNeverActsOnLinks() {
        val js = requireNotNull(forwardLabelScript(domains))
        listOf(".click(", "fetch(", "XMLHttpRequest", ".href=", "location", "removeChild", "innerHTML", "sendBeacon").forEach {
            assertFalse(it, js.contains(it))
        }
        assertFalse(js.contains("crux"))
    }

    @Test
    fun linksShowingAForwardingAddressAreLabelled() {
        val node = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node").firstOrNull { canRun(it) }
        assumeTrue("node is not installed", node != null)
        val js = requireNotNull(forwardLabelScript(domains))
        val attr = PageMarkers.attr("forward")
        val harness =
            """
            globalThis.self = globalThis;
            // A tiny DOM: elements with children, text nodes, closest, getElementsByTagName.
            function Text(t){ return {nodeType:3,data:t,parentNode:null,get isConnected(){return !!this.parentNode&&this.parentNode.isConnected;}}; }
            function El(tag, kids){
              const e={nodeType:1,tagName:tag.toUpperCase(),attrs:{},children:[],parentNode:null,root:false,
                get isConnected(){return this.root||(!!this.parentNode&&this.parentNode.isConnected);},
                get textContent(){return this.children.map(c=>c.nodeType===3?c.data:c.textContent).join('');},
                setAttribute(k,v){this.attrs[k]=String(v);}, getAttribute(k){return k in this.attrs?this.attrs[k]:null;},
                hasAttribute(k){return k in this.attrs;}, removeAttribute(k){delete this.attrs[k];},
                append(c){c.parentNode=this;this.children.push(c);return c;},
                closest(sel){let n=this;while(n&&n.nodeType===1){if(n.tagName==='A'&&n.hasAttribute('href'))return n;n=n.parentNode;}return null;},
                getElementsByTagName(t){const out=[];(function walk(n){for(const c of n.children){if(c.nodeType===1){if(c.tagName===t.toUpperCase())out.push(c);walk(c);}}})(this);return out;},
              };
              (kids||[]).forEach(k=>e.append(typeof k==='string'?Text(k):k));
              return e;
            }
            function A(text){ const a=El('a',[El('span',['https://']),text]); a.setAttribute('href','https://t.co/x'); return a; }
            const html=El('html'); html.root=true; const body=html.append(El('body'));
            const links=[];
            function add(text){ const a=A(text); links.push(a); body.append(El('div',[a])); return a; }
            // 2500 ordinary links first (more than one pass), so later ones only get labelled if the scan is not capped per page.
            for(let i=0;i<2500;i++) body.append(El('div',[El('a',['user'+i])])).children[0].setAttribute('href','/u');
            add('whatwentviraltoday.com'); add('outlierposts.com/'); add('WWW.WhatWentViralToday.com\u2026');
            add('notwhatwentviraltoday.com'); add('read whatwentviraltoday.com now'); add('example.com'); add('hasOwnProperty');
            let observer;
            globalThis.MutationObserver = class { constructor(cb){ observer=cb; } observe(){} };
            globalThis.document = { readyState:'complete', head:{appendChild(s){ globalThis.style=s.textContent; }}, documentElement:html, body,
              createElement(){ return {}; } };
            """.trimIndent()
        val cases =
            """
            const late = add('outlierposts.com');
            const edited = links[0];
            edited.children[1].data = 'whatwentviraltoday.com/blog is great';
            observer([{type:'childList',target:late.parentNode.parentNode,addedNodes:[late.parentNode]},{type:'characterData',target:edited.children[1],addedNodes:[]}]);
            setTimeout(() => {
              console.log(JSON.stringify({ labels: links.map(a => a.getAttribute('$attr') || ''), style: globalThis.style }));
            }, 1500);
            """.trimIndent()
        val dir = kotlin.io.path.createTempDirectory("fwd").toFile()
        try {
            val file = File(dir, "h.js").apply { writeText(harness + "\n" + js + "\n" + cases) }
            val process = ProcessBuilder(node, file.path).redirectErrorStream(true).start()
            val out = process.inputStream.bufferedReader().readText()
            assertTrue(process.waitFor(20, TimeUnit.SECONDS))
            assertEquals(out, 0, process.exitValue())
            val label = "ad address for tryvolume.app"
            val expected = listOf("", label, label, "", "", "", "", label)
            val labels = Regex("\"labels\":\\[(.*?)]").find(out)!!.groupValues[1].split(",").map { it.trim('"') }
            assertEquals(out, expected, labels)
            assertTrue(out, out.contains("::after") && out.contains(attr))
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun canRun(command: String): Boolean =
        runCatching {
            val p = ProcessBuilder(command, "--version").redirectErrorStream(true).start()
            p.inputStream.readBytes()
            p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
        }.getOrDefault(false)
}
