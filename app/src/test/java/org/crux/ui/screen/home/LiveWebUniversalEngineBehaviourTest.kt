package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Behavioral verification of the Universal Geometry, Computed-Style & Landmark Engine under Node.js.
 * Simulates complete site frontend redesigns where site-specific CSS classes, `data-testid`s,
 * `componentkey`s, `<article>` / `<shreddit-post>` tags, `xpromo-*` shadow tags, and exact nav hrefs
 * have all been removed or renamed.
 */
class LiveWebUniversalEngineBehaviourTest {
    @Test
    fun redesignedXWithoutArticleOrTestIdsExtractsAuthorHandlePermalinkAndCleanProse() {
        val r = runNodeHarness()["xRedesigned"]!!
        assertEquals("NASA", r.str("name"))
        assertEquals("@nasa", r.str("handle"))
        assertEquals("https://pbs.twimg.com/profile_images/1/nasa_av.jpg", r.str("avatar"))
        assertEquals("https://x.com/nasa/status/987654", r.str("url"))
        assertEquals("Artemis II rollout complete.\nAll systems nominal.", r.str("text"))
    }

    @Test
    fun redesignedLinkedInWithoutComponentKeySkipsSocialReactorAndExtractsCleanPost() {
        val r = runNodeHarness()["liRedesigned"]!!
        assertEquals("Asha Rao", r.str("name"))
        assertEquals("https://www.linkedin.com/posts/asharao_distributed-systems-42", r.str("url"))
        assertEquals("Zero-downtime migrations at scale.", r.str("text"))
    }

    @Test
    fun redesignedInstagramRedditAndJsonLdFallbackExtractCleanly() {
        val harness = runNodeHarness()

        val ig = harness["igRedesigned"]!!
        assertEquals("natgeo", ig.str("name"))
        assertEquals("@natgeo", ig.str("handle"))
        assertEquals("https://www.instagram.com/p/IG999/", ig.str("url"))
        assertEquals("Snow leopard spotted in Ladakh.", ig.str("text"))

        val reddit = harness["redditRedesigned"]!!
        assertEquals("u/linus", reddit.str("handle"))
        assertEquals("https://www.reddit.com/r/linux/comments/abc99/kernel_7/", reddit.str("url"))
        assertTrue(reddit.str("text").contains("Kernel 7.0 benchmarks look great."))

        val jsonLd = harness["jsonLdFallback"]!!
        assertEquals("NASA", jsonLd.str("name"))
        assertEquals("Deep space optical telemetry nominal.", jsonLd.str("text"))
        assertEquals("https://x.com/nasa/status/555", jsonLd.str("url"))
    }

    @Test
    fun universalEngineCollapsesVirtualizedSplitSpanAdsProtectsOrganicProseWalksCustomShadowNagsAndHidesCounts() {
        val r = runNodeHarness()["engineRedesigned"]!!
        assertEquals("1px", r.str("virtualAdHeight"))
        assertNotDisplayNone(r.str("virtualAdDisplay"))
        assertFalse("organic post mentioning Promoted/Ad or video badge must stay visible", r.bool("organicHidden"))
        assertEquals("none", r.str("customShadowNagDisplay"))
        assertEquals("none", r.str("metricCountDisplay"))
        assertFalse("action button itself stays clickable/visible", r.str("actionButtonDisplay") == "none")
    }

    @Test
    fun unreadObserverReadsRedesignedAriaButtonsAndParameterizedNavLinksWithoutDoubleCounting() {
        val r = runNodeHarness()["unreadRedesigned"]!!
        assertEquals(7, r.int("count"))
    }

    @Test
    fun videoAdsAreHiddenButAResultListIsNeverTakenForOnePost() {
        val harness = runNodeHarness()
        assertTrue("video ad with its header beside the video", harness["engineRedesigned"]!!.bool("videoAdHidden"))
        assertTrue("video ad scanned before layout", harness["engineRedesigned"]!!.bool("unlaidAdHidden"))
        assertTrue("video ad inside an inline wrapper", harness["engineRedesigned"]!!.bool("inlineWrapperAdHidden"))
        assertFalse("a whole result list vanished", harness["resultList"]!!.bool("hidden"))
    }

    @Test
    fun aMediaOnlyPostQuotesNothingAndDraftsStopAReload() {
        val harness = runNodeHarness()
        assertEquals("", harness["mediaOnly"]!!.str("text"))
        assertTrue(harness["typed"]!!.bool("shadowDraft"))
        assertTrue(harness["typed"]!!.bool("chosenFile"))
        assertFalse(harness["typed"]!!.bool("empty"))
    }

    private fun assertNotDisplayNone(display: String) {
        assertFalse("virtualized cell must collapse to 1px rather than display:none", display == "none")
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.contentOrNull ?: ""

    private fun JsonObject.bool(key: String): Boolean = this[key]?.jsonPrimitive?.booleanOrNull ?: false

    private fun JsonObject.int(key: String): Int = this[key]?.jsonPrimitive?.intOrNull ?: -1

    private fun runNodeHarness(): Map<String, JsonObject> {
        val node = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node").firstOrNull { canRun(it) }
        assumeTrue("node is not installed", node != null)
        val dir = kotlin.io.path.createTempDirectory("universal_engine").toFile()
        try {
            val engineScript =
                requireNotNull(
                    buildSiteScript(
                        site = LiveWebSite.Reddit,
                        enabled = setOf(SiteTweak.RedditPromoted, SiteTweak.RedditNags),
                        hideEngagementCounts = true,
                        bridgeToken = "tok1",
                    ),
                )
            val unreadScript = unreadObserverScript(LiveWebSite.LinkedIn, "tok2")
            val unreadPrefix = bridgeUnreadPrefix("tok2") + ":"
            val jsSource =
                buildHarnessJs(
                    postPartsJs = POST_PARTS_JS,
                    engineScript = engineScript,
                    unreadScript = unreadScript,
                    unreadPrefix = unreadPrefix,
                )
            val file = File(dir, "universal_harness.js").apply { writeText(jsSource) }
            val process = ProcessBuilder(node, file.path).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertTrue("harness timed out", process.waitFor(30, TimeUnit.SECONDS))
            assertEquals("harness failed:\n$output", 0, process.exitValue())
            val root = Json.parseToJsonElement(output.trim().lines().last()).jsonObject
            return root.mapValues { it.value.jsonObject }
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

    private fun quoteJsString(s: String): String =
        "\"" +
            s
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "") +
            "\""

    private fun buildHarnessJs(
        postPartsJs: String,
        engineScript: String,
        unreadScript: String,
        unreadPrefix: String,
    ): String =
        """
        function makeStyle(init) {
          var map = Object.assign({}, init || {});
          var st = {
            setProperty: function(k, v) { map[k] = String(v); st[k] = String(v); },
            removeProperty: function(k) { delete map[k]; delete st[k]; },
            getPropertyValue: function(k) { return map[k] || ''; }
          };
          Object.keys(map).forEach(function(k) { st[k] = String(map[k]); });
          st._map = map;
          return st;
        }

        function createDom(host, path) {
          var origin = 'https://' + host;
          var href = origin + path;
          var pointHits = [];
          function T(txt) {
            return { nodeType: 3, textContent: txt, innerText: txt, parentNode: null, parentElement: null, children: [] };
          }
          function E(tag, attrs, kids, opts) {
            opts = opts || {};
            attrs = Object.assign({}, attrs || {});
            var styleInit = {};
            if (attrs.style) {
              attrs.style.split(';').forEach(function(pair) {
                var kv = pair.split(':');
                if (kv.length === 2) styleInit[kv[0].trim()] = kv[1].trim();
              });
            }
            var el = {
              nodeType: 1,
              tagName: tag.toUpperCase(),
              attrs: attrs,
              style: makeStyle(styleInit),
              childNodes: [],
              children: [],
              parentNode: null,
              parentElement: null,
              isConnected: true,
              shadowRoot: null,
              box: opts.box || { top: 100, bottom: 360, width: 380, height: 260 },
              naturalWidth: opts.w || 0,
              naturalHeight: opts.h || 0,
              width: opts.w || 0,
              height: opts.h || 0,
              clientWidth: (opts.box && opts.box.width) || opts.w || 380,
              clientHeight: (opts.box && opts.box.height) || opts.h || 60,
              offsetHeight: (opts.box && opts.box.height) || opts.h || 60,
              scrollHeight: opts.scrollHeight || 60,
              scrollTop: 0,
              id: attrs.id || '',
              classList: { remove: function() {}, contains: function() { return false; } }
            };
            el.appendChild = function(c) {
              if (!c) return c;
              if (c.parentNode && c.parentNode.removeChild) c.parentNode.removeChild(c);
              c.parentNode = el;
              c.parentElement = el.nodeType === 1 ? el : null;
              el.childNodes.push(c);
              if (c.nodeType === 1) el.children.push(c);
              return c;
            };
            el.removeChild = function(c) {
              var idx = el.childNodes.indexOf(c);
              if (idx >= 0) el.childNodes.splice(idx, 1);
              var cidx = el.children.indexOf(c);
              if (cidx >= 0) el.children.splice(cidx, 1);
              c.parentNode = null;
              c.parentElement = null;
              return c;
            };
            el.replaceChild = function(n, old) {
              var idx = el.childNodes.indexOf(old);
              if (idx < 0) return old;
              n.parentNode = el;
              n.parentElement = el.nodeType === 1 ? el : null;
              el.childNodes[idx] = n;
              var cidx = el.children.indexOf(old);
              if (cidx >= 0) {
                if (n.nodeType === 1) el.children[cidx] = n;
                else el.children.splice(cidx, 1);
              } else if (n.nodeType === 1) {
                el.children.push(n);
              }
              old.parentNode = null;
              old.parentElement = null;
              return old;
            };
            (kids || []).forEach(function(k) {
              if (typeof k === 'string') el.appendChild(T(k));
              else if (k) el.appendChild(k);
            });
            if (opts.text) el.appendChild(T(opts.text));
            Object.defineProperty(el, 'textContent', {
              get: function() {
                return el.childNodes.map(function(c) { return c.nodeType === 3 ? c.textContent : c.textContent; }).join('');
              },
              set: function(v) {
                el.childNodes = v ? [T(String(v))] : [];
                el.children = [];
              }
            });
            Object.defineProperty(el, 'innerText', {
              get: function() {
                return el.childNodes.map(function(c) {
                  if (c.nodeType === 3) return c.textContent;
                  var block = /^(DIV|P|LI|H1|H2|H3|H4|H5|H6|HEADER|FOOTER|SECTION|ARTICLE)$/.test(c.tagName);
                  return block ? (c.innerText + '\n') : c.innerText;
                }).join('');
              }
            });
            Object.defineProperty(el, 'href', {
              get: function() {
                var h = el.attrs.href || '';
                if (!h) return '';
                return h.charAt(0) === '/' ? (origin + h) : h;
              }
            });
            Object.defineProperty(el, 'src', {
              get: function() { return el.attrs.src || ''; }
            });
            Object.defineProperty(el, 'nextElementSibling', {
              get: function() {
                if (!el.parentElement) return null;
                var sibs = el.parentElement.children;
                var i = sibs.indexOf(el);
                return (i >= 0 && i + 1 < sibs.length) ? sibs[i + 1] : null;
              }
            });
            el.getAttribute = function(n) { return Object.prototype.hasOwnProperty.call(el.attrs, n) ? el.attrs[n] : null; };
            el.setAttribute = function(n, v) { el.attrs[n] = String(v); };
            el.hasAttribute = function(n) { return Object.prototype.hasOwnProperty.call(el.attrs, n); };
            el.removeAttribute = function(n) { delete el.attrs[n]; };
            el.getBoundingClientRect = function() {
              return { top: el.box.top, bottom: el.box.bottom, width: el.box.width, height: el.box.bottom - el.box.top };
            };
            el.getClientRects = function() { return el.style.display === 'none' ? [] : [el.getBoundingClientRect()]; };
            el.contains = function(other) {
              for (var u = other; u; u = u.parentNode) { if (u === el) return true; }
              return false;
            };
            el.cloneNode = function(deep) {
              var clonedKids = deep ? el.childNodes.map(function(c) {
                return c.nodeType === 3 ? T(c.textContent) : c.cloneNode(true);
              }) : [];
              return E(el.tagName, el.attrs, clonedKids, { box: el.box, w: el.naturalWidth, h: el.naturalHeight });
            };
            el.attachShadow = function() {
              var sr = E('#shadow-root', {}, []);
              sr.nodeType = 11;
              sr.host = el;
              Object.defineProperty(sr, 'firstElementChild', { get: function() { return sr.children[0] || null; } });
              el.shadowRoot = sr;
              return sr;
            };
            el.getRootNode = function() {
              var n = el;
              while (n.parentNode) n = n.parentNode;
              return n;
            };
            el.all = function() {
              var list = [];
              (function walk(node) {
                for (var i = 0; i < node.children.length; i++) {
                  list.push(node.children[i]);
                  walk(node.children[i]);
                }
              })(el);
              return list;
            };
            el.matches = function(sel) { return matchSelectorList(el, sel); };
            el.querySelectorAll = function(sel) { return el.all().filter(function(c) { return matchSelectorList(c, sel); }); };
            el.querySelector = function(sel) { return el.querySelectorAll(sel)[0] || null; };
            el.closest = function(sel) {
              for (var u = el; u && u.nodeType === 1; u = u.parentElement) {
                if (matchSelectorList(u, sel)) return u;
              }
              return null;
            };
            return el;
          }

          function splitTopCommas(sel) {
            var parts = [], depth = 0, cur = '';
            for (var i = 0; i < sel.length; i++) {
              var ch = sel.charAt(i);
              if (ch === '[' || ch === '(') depth++;
              else if (ch === ']' || ch === ')') depth--;
              if (ch === ',' && depth === 0) { parts.push(cur.trim()); cur = ''; }
              else cur += ch;
            }
            if (cur.trim()) parts.push(cur.trim());
            return parts;
          }

          function matchSimple(el, simple) {
            if (!el || el.nodeType !== 1) return false;
            if (simple === '*') return true;
            // Strip :not(...) and :has(...) safely for mock evaluation
            while (simple.indexOf(':not(') !== -1) {
              var ni = simple.indexOf(':not(');
              var end = simple.indexOf(')', ni);
              if (end < 0) break;
              var inner = simple.slice(ni + 5, end);
              if (matchSimple(el, inner)) return false;
              simple = simple.slice(0, ni) + simple.slice(end + 1);
            }
            if (simple.indexOf(':has(') !== -1 || simple.indexOf(':focus') !== -1) return false;
            var tagMatch = simple.match(/^[a-zA-Z0-9_-]+/);
            if (tagMatch && el.tagName !== tagMatch[0].toUpperCase()) return false;
            var idMatch = simple.match(/#([a-zA-Z0-9_-]+)/);
            if (idMatch && el.id !== idMatch[1]) return false;
            var clsRe = /\.([a-zA-Z0-9_-]+)/g, cm;
            while ((cm = clsRe.exec(simple))) {
              var cls = (el.getAttribute('class') || '').split(/\s+/);
              if (cls.indexOf(cm[1]) < 0) return false;
            }
            var attrRe = /\[([\w-]+)(?:([*^$]?=)"?([^"\]]*?)"?(?:\s+i)?)?\]/g, am;
            while ((am = attrRe.exec(simple))) {
              var av = el.getAttribute(am[1]);
              if (av == null) return false;
              if (!am[2]) continue;
              var target = am[3];
              if (am[2] === '=' && av.toLowerCase() !== target.toLowerCase() && av !== target) return false;
              if (am[2] === '*=' && av.toLowerCase().indexOf(target.toLowerCase()) < 0) return false;
              if (am[2] === '^=' && av.toLowerCase().indexOf(target.toLowerCase()) !== 0) return false;
              if (am[2] === '$=' && av.toLowerCase().slice(-target.length) !== target.toLowerCase()) return false;
            }
            return true;
          }

          function matchCompound(el, sel) {
            var tokens = sel.trim().split(/\s+/);
            if (!matchSimple(el, tokens[tokens.length - 1])) return false;
            var cur = el;
            for (var t = tokens.length - 2; t >= 0; t--) {
              if (tokens[t] === '>') {
                t--;
                cur = cur.parentElement;
                if (!cur || !matchSimple(cur, tokens[t])) return false;
              } else {
                var anc = cur.parentElement, ok = false;
                while (anc) {
                  if (matchSimple(anc, tokens[t])) { ok = true; cur = anc; break; }
                  anc = anc.parentElement;
                }
                if (!ok) return false;
              }
            }
            return true;
          }

          function matchSelectorList(el, sel) {
            if (!sel) return false;
            return splitTopCommas(sel).some(function(s) { return matchCompound(el, s); });
          }

          var html = E('html', {}, []);
          var head = E('head', {}, []);
          var body = E('body', {}, []);
          html.appendChild(head);
          html.appendChild(body);
          var logs = [];
          var timers = [];
          var doc = {
            documentElement: html,
            head: head,
            body: body,
            readyState: 'complete',
            hidden: false,
            activeElement: body,
            createElement: function(tag) { return E(tag, {}, []); },
            createTextNode: function(txt) { return T(txt); },
            getElementById: function(id) { return html.querySelector('#' + id); },
            querySelectorAll: function(sel) { return html.querySelectorAll(sel); },
            querySelector: function(sel) { return html.querySelector(sel); },
            elementsFromPoint: function() { return pointHits; },
            elementFromPoint: function() { return pointHits[0] || body; },
            addEventListener: function() {},
            dispatchEvent: function() {}
          };
          var win = {
            top: null,
            innerWidth: 390,
            innerHeight: 800,
            scrollY: 0,
            pageYOffset: 0,
            devicePixelRatio: 2,
            location: { hostname: host, pathname: path, search: '', origin: origin, href: href },
            document: doc,
            console: { debug: function(m) { logs.push(String(m)); } },
            setTimeout: function(fn) { timers.push(fn); return timers.length; },
            clearTimeout: function() {},
            requestAnimationFrame: function(fn) { timers.push(fn); return timers.length; },
            getComputedStyle: function(el) {
              return {
                position: el.style.position || 'static',
                overflowY: el.style.overflowY || 'visible',
                display: el.style.display || 'block',
                transform: el.style.transform || 'none'
              };
            },
            MutationObserver: function(cb) { win._observerCb = cb; return { observe: function() {} }; },
            addEventListener: function() {},
            CSS: { supports: function() { return false; } }
          };
          win.top = win;
          return { E: E, T: T, doc: doc, win: win, logs: logs, timers: timers, setHits: function(h) { pointHits = h; } };
        }

        function runPostParts(dom) {
          var fn = new Function('window', 'document', 'location', 'innerHeight',
            ${quoteJsString(postPartsJs)} + '\nreturn { discoverUniversalPosts: discoverUniversalPosts, universalPostParts: universalPostParts };'
          );
          return fn(dom.win, dom.doc, dom.win.location, dom.win.innerHeight);
        }

        var results = {};

        // 1. Redesigned X: zero <article>, zero data-testid, pure hashed divs.
        (function() {
          var dom = createDom('x.com', '/home');
          var E = dom.E;
          var prose = E('div', { 'class': '_x_prose', dir: 'auto' }, [
            E('p', {}, ['Artemis II rollout complete.']),
            E('p', {}, ['All systems nominal.'])
          ]);
          var card = E('div', { 'class': '_x_row_hash' }, [
            E('div', { 'class': '_x_hdr' }, [
              E('a', { href: '/nasa' }, [
                E('img', { src: 'https://pbs.twimg.com/profile_images/1/nasa_av.jpg' }, [], { w: 40, h: 40 }),
                E('span', {}, ['NASA'])
              ]),
              E('span', {}, ['@nasa']),
              E('a', { href: '/nasa/status/987654?s=20' }, [E('time', {}, ['2h'])]),
              E('button', {}, ['Follow'])
            ], { box: { top: 210, bottom: 255, width: 380, height: 45 } }),
            prose,
            E('div', { role: 'group' }, [
              E('button', {}, ['Reply']),
              E('button', {}, ['Repost']),
              E('button', {}, ['1.4K likes'])
            ])
          ], { box: { top: 200, bottom: 480, width: 380, height: 280 } });
          var sib = E('div', { 'class': '_x_row_hash' }, [
            E('a', { href: '/esa/status/111' }, [E('time', {}, ['5h'])]),
            E('p', {}, ['Euclid survey update.'])
          ], { box: { top: 500, bottom: 720, width: 380, height: 220 } });
          var main = E('main', {}, [E('div', { 'class': '_x_col' }, [card, sib])]);
          dom.doc.body.appendChild(main);
          dom.setHits([prose, card, main]);
          var api = runPostParts(dom);
          var found = api.discoverUniversalPosts();
          results.xRedesigned = api.universalPostParts(found[0]);
        })();

        // 2. Redesigned LinkedIn: zero componentkey, zero feed-shared-update-v2, social-context reactor preamble.
        (function() {
          var dom = createDom('www.linkedin.com', '/feed/');
          var E = dom.E;
          var bodyDiv = E('div', { 'class': '_li_hashed_body' }, ['Zero-downtime migrations at scale. …more']);
          var card = E('div', { 'class': '_li_hashed_card' }, [
            E('div', {}, [E('a', { href: '/in/janedoe' }, ['Jane Doe']), ' likes this']),
            E('div', {}, [
              E('a', { href: '/in/asharao' }, ['Feed post Asha Rao • 2nd']),
              E('a', { href: '/posts/asharao_distributed-systems-42?utm_source=share' }, [E('time', {}, ['3h'])])
            ], { box: { top: 220, bottom: 265, width: 380, height: 45 } }),
            bodyDiv,
            E('div', {}, ['842 reactions']),
            E('div', { role: 'group' }, [E('button', {}, ['Like']), E('button', {}, ['Comment']), E('button', {}, ['Repost'])])
          ], { box: { top: 200, bottom: 500, width: 380, height: 300 } });
          var main = E('main', {}, [card]);
          dom.doc.body.appendChild(main);
          dom.setHits([bodyDiv, card]);
          var api = runPostParts(dom);
          var found = api.discoverUniversalPosts();
          results.liRedesigned = api.universalPostParts(found[0]);
        })();

        // 3. Redesigned Instagram, Redesigned Reddit, and JSON-LD detail fallback.
        (function() {
          var igDom = createDom('www.instagram.com', '/');
          var igE = igDom.E;
          var igCard = igE('div', { 'class': '_ig_card' }, [
            igE('header', {}, [igE('a', { href: '/natgeo/' }, ['natgeo'])]),
            igE('a', { href: '/p/IG999/' }, [igE('time', {}, ['1d'])]),
            igE('div', {}, ['Snow leopard spotted in Ladakh.']),
            igE('div', {}, ['14,200 likes'])
          ], { box: { top: 180, bottom: 520, width: 380, height: 340 } });
          igDom.doc.body.appendChild(igE('main', {}, [igCard]));
          igDom.setHits([igCard]);
          var igApi = runPostParts(igDom);
          results.igRedesigned = igApi.universalPostParts(igApi.discoverUniversalPosts()[0]);

          var rdDom = createDom('www.reddit.com', '/');
          var rdE = rdDom.E;
          var rdCard = rdE('div', { 'class': '_rd_card' }, [
            rdE('div', {}, [
              rdE('a', { href: '/u/linus' }, ['u/linus']),
              rdE('a', { href: '/r/linux/comments/abc99/kernel_7/' }, [rdE('time', {}, ['4h'])])
            ], { box: { top: 190, bottom: 230, width: 380, height: 40 } }),
            rdE('p', {}, ['Kernel 7.0 benchmarks look great.'])
          ], { box: { top: 180, bottom: 420, width: 380, height: 240 } });
          rdDom.doc.body.appendChild(rdE('main', {}, [rdCard]));
          rdDom.setHits([rdCard]);
          var rdApi = runPostParts(rdDom);
          results.redditRedesigned = rdApi.universalPostParts(rdApi.discoverUniversalPosts()[0]);

          var ldDom = createDom('x.com', '/nasa/status/555');
          var ldE = ldDom.E;
          ldDom.doc.head.appendChild(ldE('link', { rel: 'canonical', href: 'https://x.com/nasa/status/555' }, []));
          ldDom.doc.head.appendChild(ldE('script', { type: 'application/ld+json' }, [
            JSON.stringify({ articleBody: 'Deep space optical telemetry nominal.', author: { name: 'NASA' } })
          ]));
          var emptyMain = ldE('main', {}, []);
          ldDom.doc.body.appendChild(emptyMain);
          results.jsonLdFallback = runPostParts(ldDom).universalPostParts(emptyMain);
        })();

        // 4. Universal ENGINE_JS behavior: virtualized split-span ad, organic prose/video guard, custom shadow nag, calm metrics.
        (function() {
          var dom = createDom('www.reddit.com', '/');
          var E = dom.E;
          var splitBadge = E('span', {}, [E('span', {}, ['S']), E('span', {}, ['ponsored'])]);
          var virtualAdInner = E('div', { role: 'article' }, [
            E('div', {}, [splitBadge]),
            E('a', { href: '/r/ads/comments/ad1/promo/' }, [E('time', {}, ['1h'])]),
            E('p', {}, ['Buy our cloud platform today.'])
          ], { box: { top: 1400, bottom: 1660, width: 380, height: 260 } });
          var virtualCell = E('div', { style: 'position:absolute;transform:translateY(1400px)' }, [virtualAdInner], {
            box: { top: 1400, bottom: 1660, width: 380, height: 260 }
          });

          var countSpan = E('span', {}, ['1.2K']);
          var likeBtn = E('button', {}, [E('span', {}, ['Like']), countSpan]);
          var organicCard = E('div', { role: 'article' }, [
            E('a', { href: '/r/eng/comments/org1/post/' }, [E('time', {}, ['2h'])]),
            E('p', {}, ['We got Promoted after shipping our own Ad analytics engine for 6 months!']),
            E('div', {}, [E('video', {}, [], { box: { top: 300, bottom: 410, width: 360, height: 110 } }), E('span', {}, ['Sponsored'])], { box: { top: 300, bottom: 420, width: 360, height: 120 } }),
            E('div', {}, [likeBtn, E('button', {}, ['Comment']), E('button', {}, ['Share'])])
          ], { box: { top: 200, bottom: 520, width: 380, height: 320 } });

          var customNag = E('reddit-future-upsell', { style: 'position:fixed' }, [], {
            box: { top: 700, bottom: 780, width: 390, height: 80 }
          });
          var sr = customNag.attachShadow();
          sr.appendChild(E('div', {}, [
            E('a', { href: 'https://reddit.onelink.me/xyz' }, ['Switch experience'])
          ], { box: { top: 700, bottom: 780, width: 390, height: 80 } }));

          // A video ad whose "Promoted" header shares a wrapper with the video.
          var videoAd = E('div', { role: 'article' }, [
            E('div', {}, [
              E('div', {}, [E('span', {}, ['Promoted'])]),
              E('video', {}, [], { box: { top: 1760, bottom: 1960, width: 360, height: 200 } })
            ], { box: { top: 1700, bottom: 1960, width: 360, height: 260 } }),
            E('a', { href: '/r/ads/comments/ad2/video/' }, [E('time', {}, ['1h'])])
          ], { box: { top: 1700, bottom: 2040, width: 380, height: 340 } });

          // A height of 0 proves nothing: before layout, and on an inline or custom-element wrapper.
          var heightless = function(id, top, videoHeight) {
            var video = E('video', {}, []);
            video.clientHeight = videoHeight;
            var wrapper = E('div', {}, [E('div', {}, [E('span', {}, ['Promoted'])]), video]);
            wrapper.clientHeight = 0;
            return E('div', { role: 'article' }, [
              wrapper,
              E('a', { href: '/r/ads/comments/' + id + '/video/' }, [E('time', {}, ['1h'])])
            ], { box: { top: top, bottom: top + 300, width: 380, height: 300 } });
          };
          var unlaidAd = heightless('ad3', 2100, 0);
          var inlineWrapperAd = heightless('ad4', 2500, 200);

          var feed = E('main', {}, [organicCard, virtualCell, videoAd, unlaidAd, inlineWrapperAd]);
          dom.doc.body.appendChild(feed);
          dom.doc.body.appendChild(customNag);

          var runEngine = new Function('window', 'document', 'location', 'console', 'getComputedStyle', 'MutationObserver', 'Symbol', 'WeakSet', 'WeakMap', 'Set',
            ${quoteJsString(engineScript)}
          );
          runEngine(dom.win, dom.doc, dom.win.location, dom.win.console, dom.win.getComputedStyle, dom.win.MutationObserver, Symbol, WeakSet, WeakMap, Set);

          results.engineRedesigned = {
            virtualAdHeight: virtualCell.style.height || '',
            virtualAdDisplay: virtualCell.style.display || '',
            organicHidden: organicCard.style.display === 'none' || organicCard.style.visibility === 'hidden' || organicCard.style.height === '1px',
            customShadowNagDisplay: customNag.style.display || '',
            metricCountDisplay: countSpan.style.display || '',
            actionButtonDisplay: likeBtn.style.display || '',
            videoAdHidden: videoAd.style.display === 'none' || videoAd.style.height === '1px',
            unlaidAdHidden: unlaidAd.style.display === 'none' || unlaidAd.style.height === '1px',
            inlineWrapperAdHidden: inlineWrapperAd.style.display === 'none' || inlineWrapperAd.style.height === '1px'
          };
        })();

        // A search or job list with no post elements: one "Promoted" line must not take the whole list.
        (function() {
          var dom = createDom('www.reddit.com', '/search/');
          var E = dom.E;
          var row = function(id, extra) {
            return E('div', { 'class': '_row' }, extra.concat([
              E('a', { href: '/r/eng/comments/' + id + '/result/' }, [E('time', {}, ['2h'])]),
              E('p', {}, ['A result people searched for.'])
            ]), { box: { top: 1400, bottom: 1600, width: 380, height: 200 } });
          };
          var list = E('div', { 'class': '_results' }, [
            row('r1', []),
            row('r2', [E('span', {}, ['Promoted'])])
          ], { box: { top: 1400, bottom: 1800, width: 380, height: 400 } });
          dom.doc.body.appendChild(E('main', {}, [list]));
          var runEngine = new Function('window', 'document', 'location', 'console', 'getComputedStyle', 'MutationObserver', 'Symbol', 'WeakSet', 'WeakMap', 'Set',
            ${quoteJsString(engineScript)}
          );
          runEngine(dom.win, dom.doc, dom.win.location, dom.win.console, dom.win.getComputedStyle, dom.win.MutationObserver, Symbol, WeakSet, WeakMap, Set);
          results.resultList = { hidden: list.style.display === 'none' || list.style.visibility === 'hidden' || list.style.height === '1px' };
        })();

        // A media-only post has no text to quote: not the author's link and not the photo's "ALT".
        (function() {
          var dom = createDom('x.com', '/home');
          var E = dom.E;
          var card = E('div', { 'class': '_x_media' }, [
            E('header', {}, [E('a', { href: '/nasa', role: 'link' }, ['NASA']), E('span', {}, ['@nasa'])]),
            E('a', { href: '/nasa/status/1' }, [E('time', {}, ['2h'])]),
            E('a', { href: '/nasa/status/1/photo/1', role: 'link' }, [E('span', {}, ['ALT'])])
          ], { box: { top: 200, bottom: 520, width: 380, height: 320 } });
          dom.doc.body.appendChild(E('main', {}, [card]));
          results.mediaOnly = { text: runPostParts(dom).universalPostParts(card).text };
        })();

        // A draft in a shadow root or a chosen file stops an unasked reload.
        (function() {
          var check = function(found) {
            var doc = { activeElement: null, querySelectorAll: function() { return found; } };
            return new Function('document', 'return ' + ${quoteJsString(TYPED_TEXT_CHECK_JS)})(doc);
          };
          var shadow = { querySelectorAll: function() { return [{ tagName: 'TEXTAREA', value: 'half a reply' }]; } };
          results.typed = {
            shadowDraft: check([{ tagName: 'DIV', shadowRoot: shadow }]),
            chosenFile: check([{ tagName: 'INPUT', type: 'file', files: [{}] }]),
            empty: check([{ tagName: 'INPUT', type: 'file', files: [] }, { tagName: 'TEXTAREA', value: '' }])
          };
        })();

        // 5. Redesigned Unread Nav Observer: aria-label button + query-string link, zero exact selector match.
        (function() {
          var dom = createDom('www.linkedin.com', '/feed/');
          var E = dom.E;
          var nav = E('nav', {}, [
            E('button', { 'aria-label': 'Notifications, 4 unread' }, []),
            E('a', { href: 'https://www.linkedin.com/messaging/?trk=nav_bar' }, [E('span', {}, ['3'])])
          ]);
          dom.doc.body.appendChild(nav);
          var runUnread = new Function('window', 'document', 'location', 'console', 'getComputedStyle',
            ${quoteJsString(unreadScript)}
          );
          runUnread(dom.win, dom.doc, dom.win.location, dom.win.console, dom.win.getComputedStyle);
          while (dom.timers.length) { var fn = dom.timers.shift(); fn(); }
          var prefix = ${quoteJsString(unreadPrefix)};
          var count = -1;
          dom.logs.forEach(function(m) {
            if (m.indexOf(prefix) === 0) count = parseInt(m.slice(prefix.length), 10);
          });
          results.unreadRedesigned = { count: count };
        })();

        console.log(JSON.stringify(results));
        """.trimIndent()
}
