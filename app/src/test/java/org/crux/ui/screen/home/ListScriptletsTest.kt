package org.crux.ui.screen.home

import java.io.File
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading `+js(...)` rules the way uBlock Origin does, and the scriptlets shipped with the app. */
class ListScriptletsTest {
    private val catalog = shippedCatalog()

    @Test
    fun argumentsSplitExactlyAsUblockOriginSplitsThem() {
        // Expected values are what uBlock Origin 1.77.4's own ArglistParser gives for each body.
        val cases =
            mapOf(
                "json-prune, a.b, c" to listOf("json-prune", "a.b", "c"),
                "set, x, 'a, b'" to listOf("set", "x", "a, b"),
                "json-prune, \$.data..[\"entries\"\\,\"items\"][?(@.*)]" to
                    listOf("json-prune", "\$.data..[\"entries\",\"items\"][?(@.*)]"),
                "json-prune-xhr-response, a.b, , propsToMatch, url:/Home" to
                    listOf("json-prune-xhr-response", "a.b", "", "propsToMatch", "url:/Home"),
                "  acs ,  atob  , /x/ " to listOf("acs", "atob", "/x/"),
                "trusted-replace-xhr-response, '/,\"expanded_url\":\"([^\"]+)\",\"url\":\"[^\"]+\"/g', " +
                    "',\"expanded_url\":\"\$1\",\"url\":\"\$1\"', /graphql" to
                    listOf(
                        "trusted-replace-xhr-response",
                        "/,\"expanded_url\":\"([^\"]+)\",\"url\":\"[^\"]+\"/g",
                        ",\"expanded_url\":\"\$1\",\"url\":\"\$1\"",
                        "/graphql",
                    ),
                "prevent-setTimeout, '{e(n,t,r)}', 30000" to listOf("prevent-setTimeout", "{e(n,t,r)}", "30000"),
                "set, a, \"q\\\"uote\"" to listOf("set", "a", "q\"uote"),
                "x, a\\\\, b" to listOf("x", "a\\\\", "b"),
                "x, `a,b`, c" to listOf("x", "a,b", "c"),
                "x, 'unclosed, b" to listOf("x", "'unclosed", "b"),
                "x, 'a' b, c" to listOf("x", "'a' b", "c"),
                "x," to listOf("x"),
                "remove-class" to listOf("remove-class"),
                "" to emptyList(),
            )
        cases.forEach { (body, expected) -> assertEquals(body, expected, parseScriptletArgs(body)) }
    }

    @Test
    fun theShippedCatalogIsUblockOriginsAndComplete() {
        val text = File(ASSET).readText()
        assertTrue(text.contains("\"source\":\"uBlock Origin 1.77.4"))
        assertTrue(text.contains("GPL-3.0"))
        assertEquals("json-prune", catalog.resolve("json-prune")?.name)
        assertEquals("json-prune", catalog.resolve("json-prune.js")?.name)
        assertEquals("abort-current-script", catalog.resolve("acs")?.name)
        assertEquals("set-constant", catalog.resolve("set")?.name)
        assertNull(catalog.resolve("no-such-scriptlet"))
        assertTrue(catalog.resolve("trusted-set-local-storage-item")!!.trusted)
        assertTrue("uBlock Origin 1.77.4 does not flag this one", catalog.resolve("trusted-prevent-xhr")!!.trusted)
        assertTrue(catalog.resolve("rpnt")!!.trusted)
        val names = Regex("\"name\":\"([^\"]+)\"").findAll(text).map { it.groupValues[1] }.filter { it.startsWith("trusted-") }.toList()
        assertTrue(names.size > 30)
        names.forEach { assertTrue(it, catalog.resolve(it)!!.trusted) }
        assertFalse(catalog.resolve("json-edit-fetch-response")!!.trusted)
        // Every scriptlet the lists may name builds into a script on its own.
        listOf("json-prune", "json-edit", "set-constant", "abort-current-script", "remove-class", "prevent-setTimeout")
            .forEach { assertNotNull(it, catalog.script(listOf(ScriptletCall(it, emptyList())))) }
    }

    @Test
    fun trustedScriptletsComeOnlyFromTrustedLists() {
        val body = "trusted-set-local-storage-item, k, \$now\$"
        assertNull(scriptletCallOf(body, catalog, trustedSource = false))
        assertEquals(
            ScriptletCall("trusted-set-local-storage-item", listOf("k", "\$now\$")),
            scriptletCallOf(body, catalog, trustedSource = true),
        )
        assertNull("unknown scriptlet", scriptletCallOf("eval-anything, x", catalog, trustedSource = true))
        assertNull("too long", scriptletCallOf("set, a, " + "x".repeat(2_001), catalog, trustedSource = true))
        assertNull("too many values", scriptletCallOf("set" + ", a".repeat(13), catalog, trustedSource = true))
    }

    @Test
    fun listRulesNameTheSiteAndExceptionsWork() {
        val ubo = ListLines(
            listOf(
                "x.com##+js(json-prune, a.b)",
                "twitter.com,example.org##+js(set, flag, true)",
                "example.org,~x.com##+js(acs, atob)",
                "##+js(set, everywhere, 1)",
                "x.com##+js(trusted-set-local-storage-item, k, 1)",
                "x.com##+js(no-such-scriptlet)",
                "reddit.com##+js(remove-class, lock, body)",
            ),
            trusted = true,
        )
        val other = ListLines(
            listOf(
                "x.com##+js(trusted-set-local-storage-item, j, 1)",
                "x.com#@#+js(set, flag, true)",
            ),
            trusted = false,
        )
        val x = parseListScriptlets(listOf(ubo, other), LiveWebSite.X, catalog)
        assertEquals(
            listOf(
                ScriptletCall("json-prune", listOf("a.b")),
                ScriptletCall("trusted-set-local-storage-item", listOf("k", "1")),
            ),
            x,
        )
        val reddit = parseListScriptlets(listOf(ubo, other), LiveWebSite.Reddit, catalog)
        assertEquals(listOf(ScriptletCall("remove-class", listOf("lock", "body"))), reddit)
        val mobileOnly = ListLines(listOf("x.com,~mobile.x.com##+js(set, d, 1)", "~x.com,example.org##+js(set, e, 1)"), trusted = false)
        assertEquals(
            "an exclusion of one host leaves the others",
            listOf(ScriptletCall("set-constant", listOf("d", "1"))),
            parseListScriptlets(listOf(mobileOnly), LiveWebSite.X, catalog),
        )
        val off = ListLines(listOf("reddit.com#@#+js()"), trusted = false)
        assertTrue(parseListScriptlets(listOf(ubo, off), LiveWebSite.Reddit, catalog).isEmpty())
        // Reddit's switch-off leaves X alone; without the other list's exception, X keeps all three.
        assertEquals(3, parseListScriptlets(listOf(ubo, off), LiveWebSite.X, catalog).size)
    }

    @Test
    fun listsAndCruxsOwnLinesAreReadTogether() {
        val lists = ListLines(listOf("x.com##+js(json-prune, a.b)", "x.com##.ad"), trusted = true)
        val own = ListLines(listOf("x.com#@#+js(json-prune, a.b)", "x.com#@#.ad", "x.com##+js(set, c, 1)"), trusted = false)
        val rules = rulesBySite(listOf(lists, own), catalog).getValue(LiveWebSite.X)
        assertEquals(listOf(ScriptletCall("set-constant", listOf("c", "1"))), rules.scriptlets)
        assertTrue(rules.css.isEmpty())
        assertTrue("no catalog, no scriptlets", rulesBySite(listOf(lists), null).getValue(LiveWebSite.X).scriptlets.isEmpty())
    }

    @Test
    fun cruxsOwnLinesComeFirstSoTheCapNeverDropsThem() {
        val noisy = ListLines((1..120).map { "x.com##+js(set, n$it, 1)" }, trusted = true)
        val own = ListLines(listOf("x.com##+js(set, hotfix, 1)"), trusted = false)
        val calls = rulesBySite(listOf(own, noisy), catalog).getValue(LiveWebSite.X).scriptlets
        assertEquals(80, calls.size)
        assertEquals(ScriptletCall("set-constant", listOf("hotfix", "1")), calls.first())
    }

    @Test
    fun aConfigBuildsItsScriptletScriptOnce() {
        val settings =
            WebPrivacySettings.Default.updateSite(LiveWebSite.X) { it.copy(tweaks = it.tweaks + SiteTweak.XFilterAdData) }
        val config = settings.configFor(LiveWebSite.X, SiteRulesOverlay.Empty, CommunityRules.Empty)
        val first = config.documentStartScripts(LiveWebSite.X, catalog = catalog).first()
        val second = config.documentStartScripts(LiveWebSite.X, catalog = catalog).first()
        assertTrue(first === second)
        assertEquals(config, config.copy())
        assertTrue(config.documentStartScripts(LiveWebSite.X, catalog = null).none { "scriptletGlobals" in it })
    }

    @Test
    fun aScriptHoldsEachFunctionOnceAndCallsInOrder() {
        val calls =
            listOf(
                ScriptletCall("json-prune", listOf("a")),
                ScriptletCall("json-prune-fetch-response", listOf("b")),
                ScriptletCall("json-prune", listOf("c")),
            )
        val script = requireNotNull(catalog.script(calls))
        assertEquals(1, Regex("function safeSelf\\(").findAll(script).count())
        assertEquals(1, Regex("function objectPruneFn\\(").findAll(script).count())
        val first = script.indexOf("jsonPrune(...[\"a\"])")
        val second = script.indexOf("jsonPruneFetchResponse(...[\"b\"])")
        val third = script.indexOf("jsonPrune(...[\"c\"])")
        assertTrue(script, first in 0 until second && second < third)
        assertTrue(script.startsWith("(function(){"))
        assertNull(catalog.script(listOf(ScriptletCall("no-such-scriptlet", emptyList()))))
        assertNull(catalog.script(emptyList()))
    }

    @Test
    fun argumentsReachThePageAsDataNotCode() {
        val script = requireNotNull(catalog.script(listOf(ScriptletCall("set-constant", listOf("a\"]);alert(1);//", "</script>")))))
        assertTrue(script.contains("setConstant(...[\"a\\\"]);alert(1);//\",\"</script>\"]);"))
    }

    @Test
    fun scriptletsRunOnlyForSwitchesThatAreOnOrListsThatAskForThem() {
        val on = setOf(SiteTweak.XFilterAdData)
        val script = requireNotNull(scriptletScript(LiveWebSite.X, on, SiteRulesOverlay.Empty, CommunityRules.Empty, catalog))
        assertTrue(script.contains("function jsonEditFetchResponseFn("))
        assertTrue(script.contains("promoted_metadata"))
        assertNull(scriptletScript(LiveWebSite.X, emptySet(), SiteRulesOverlay.Empty, CommunityRules.Empty, catalog))
        val killed = SiteRulesOverlay("1", mapOf(SiteTweak.XFilterAdData to TweakPatch(disable = true)))
        assertNull(scriptletScript(LiveWebSite.X, on, killed, CommunityRules.Empty, catalog))
        assertNull(scriptletScript(LiveWebSite.X, on, SiteRulesOverlay.Empty, CommunityRules.Empty, catalog = null))
        val listed = CommunityRules(scriptlets = listOf(ScriptletCall("set-constant", listOf("a", "1"))))
        assertNotNull(scriptletScript(LiveWebSite.Reddit, emptySet(), SiteRulesOverlay.Empty, listed, catalog))
    }

    @Test
    fun withTheXDataSwitchOffNoListWrapsXsNetwork() {
        val listed =
            CommunityRules(
                scriptlets = listOf(ScriptletCall("json-prune-fetch-response", listOf("a")), ScriptletCall("set-constant", listOf("b", "1"))),
            )
        val off = requireNotNull(scriptletScript(LiveWebSite.X, emptySet(), SiteRulesOverlay.Empty, listed, catalog))
        assertTrue(off.contains("setConstant(...[\"b\",\"1\"])"))
        assertFalse(off.contains("jsonPruneFetchResponse(..."))
        val on = requireNotNull(scriptletScript(LiveWebSite.X, setOf(SiteTweak.XFilterAdData), SiteRulesOverlay.Empty, listed, catalog))
        assertTrue(on.contains("jsonPruneFetchResponse(...[\"a\"])"))
        // Other sites keep what their lists ask for, as in uBlock Origin.
        val reddit = requireNotNull(scriptletScript(LiveWebSite.Reddit, emptySet(), SiteRulesOverlay.Empty, listed, catalog))
        assertTrue(reddit.contains("jsonPruneFetchResponse(...[\"a\"])"))
    }

    @Test
    fun onXUblocksToStringSettingRunsBeforeAnythingElse() {
        val script = requireNotNull(scriptletScript(LiveWebSite.X, setOf(SiteTweak.XFilterAdData), SiteRulesOverlay.Empty, CommunityRules.Empty, catalog))
        val config = script.indexOf("proxyApplyConfig(...[\"{\\\"skipToString\\\":true}\"])")
        assertTrue(script, config > 0 && config < script.indexOf("jsonEditFetchResponse(..."))
        val reddit = CommunityRules(scriptlets = listOf(ScriptletCall("json-prune", listOf("a"))))
        assertFalse(requireNotNull(scriptletScript(LiveWebSite.Reddit, emptySet(), SiteRulesOverlay.Empty, reddit, catalog)).contains("proxyApplyConfig(..."))
    }

    @Test
    fun theScriptRunsOncePerPage() {
        val script = requireNotNull(catalog.script(listOf(ScriptletCall("json-prune", listOf("a")))))
        val guard = script.indexOf("if(self[ranKey])return;")
        assertTrue(script, guard > 0 && guard < script.indexOf("const scriptletGlobals"))
        // No fixed name a site could look for, and no mark at all when it runs at document start.
        assertFalse(script.contains("crux"))
        assertTrue(script.contains("Symbol.for(\"${PageMarkers.prop("scriptlets")}\")"))
        assertTrue(script.contains("if(document.readyState!=='loading'){try{Object.defineProperty(self,ranKey"))
    }

    @Test
    fun setConstantOnABrowserApiTheWebViewLacksIsSkipped() {
        val script =
            requireNotNull(
                catalog.script(
                    listOf(
                        ScriptletCall("set-constant", listOf("Notification.requestPermission", "noopFunc")),
                        ScriptletCall("set-constant", listOf("window.Notification.permission", "1")),
                        ScriptletCall("set-constant", listOf("_sharedData.ad", "1")),
                    ),
                ),
            )
        assertTrue(script.contains("if(typeof self[\"Notification\"]!=='undefined')try{setConstant(...[\"Notification.requestPermission\""))
        assertTrue(script.contains("if(typeof self[\"Notification\"]!=='undefined')try{setConstant(...[\"window.Notification.permission\""))
        assertTrue("a name the site sets later stays trappable", script.contains("\ntry{setConstant(...[\"_sharedData.ad\""))
    }

    @Test
    fun cruxsOwnFileMayNameOnlyScriptletsThatHideOrEdit() {
        val own =
            ListLines(
                listOf("x.com##+js(set-cookie, a, 1)", "x.com##+js(href-sanitizer, a)", "x.com##+js(json-prune, a)", "x.com##+js(remove-class, ad)"),
                trusted = false,
                ownFile = true,
            )
        val calls = rulesBySite(listOf(own), catalog).getValue(LiveWebSite.X).scriptlets
        assertEquals(listOf("json-prune", "remove-class"), calls.map { it.name })
    }

    @Test
    fun getSiteFixesIsOnByDefaultAsInBrave() {
        assertTrue(SITE_FIXES_DEFAULT_ON)
    }

    @Test
    fun instagramIsNeverToldTheVisitorIsACrawlBot() {
        val lists =
            ListLines(
                listOf(
                    "instagram.com##+js(set, _sharedData.is_whitelisted_crawl_bot, true)",
                    "instagram.com##+js(set-constant, _sharedData.is_whitelisted_crawl_bot, true)",
                    "instagram.com##+js(json-prune, data.xdt_injected_story_units.ad_media_items)",
                    "instagram.com##+js(set-session-storage-item, loggedOutCTAIsShown, 1)",
                ),
                trusted = true,
            )
        val calls = rulesBySite(listOf(lists), catalog).getValue(LiveWebSite.Instagram).scriptlets
        assertEquals(listOf("json-prune", "set-session-storage-item"), calls.map { it.name })
        assertTrue(CRUX_EXCEPTIONS.all { it.startsWith("instagram.com#@#+js(") })
    }

    @Test
    fun instagramAndLinkedInStayHideOnly() {
        val listed =
            CommunityRules(
                scriptlets =
                    listOf(
                        ScriptletCall("prevent-fetch", listOf("/logging/")),
                        ScriptletCall("json-prune", listOf("data.xdt_injected_story_units.ad_media_items")),
                        ScriptletCall("set-constant", listOf("a", "1")),
                    ),
            )
        listOf(LiveWebSite.Instagram, LiveWebSite.LinkedIn).forEach { site ->
            ProtectionLevel.entries.forEach { level ->
                assertNull("$site $level", scriptletScript(site, emptySet(), SiteRulesOverlay.Empty, listed, catalog, level))
            }
        }
    }

    @Test
    fun listsNeverClickWriteCookiesOrStorageOrNavigate() {
        val listed =
            CommunityRules(
                scriptlets =
                    listOf(
                        ScriptletCall("trusted-click-element", listOf("button")),
                        ScriptletCall("set-cookie", listOf("a", "1")),
                        ScriptletCall("trusted-set-cookie-reload", listOf("a", "1")),
                        ScriptletCall("remove-cookie", listOf("a")),
                        ScriptletCall("set-local-storage-item", listOf("a", "1")),
                        ScriptletCall("trusted-set-session-storage-item", listOf("a", "1")),
                        ScriptletCall("prevent-navigation", listOf("/x/")),
                        ScriptletCall("close-window", listOf("/x/")),
                        ScriptletCall("nowebrtc", emptyList()),
                        ScriptletCall("webrtc-if", listOf("x")),
                        ScriptletCall("trusted-create-html", listOf("body", "<b>x</b>")),
                    ),
            )
        ProtectionLevel.entries.forEach { level ->
            assertNull("$level", scriptletScript(LiveWebSite.Reddit, emptySet(), SiteRulesOverlay.Empty, listed, catalog, level))
        }
        listed.scriptlets.forEach { assertTrue(it.toString(), neverRuns(it)) }
        assertFalse(neverRuns(ScriptletCall("remove-class", listOf("blur"))))
    }

    @Test
    fun theShippedScriptletsAreTheReviewedOnes() {
        // Rebuilding with tools/ubo-scriptlets/build.mjs from the pinned commit gives these exact bytes.
        val bytes = File("src/main/assets/ubo-scriptlets.json").readBytes()
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals("943ed02164f3e6072539501749a569b21e724cf7185b1622bfc90e20dce55cce", sha)
    }

    @Test
    fun onlyStrictSitesLetListsBlockRequests() {
        val listed =
            CommunityRules(
                scriptlets =
                    listOf(
                        ScriptletCall("prevent-fetch", listOf("/ads/")),
                        ScriptletCall("set-constant", listOf("fetch", "noopFunc")),
                        ScriptletCall("set-constant", listOf("window.XMLHttpRequest.prototype.send", "noopFunc")),
                        ScriptletCall("remove-class", listOf("blur")),
                    ),
            )
        val standard = requireNotNull(scriptletScript(LiveWebSite.Reddit, emptySet(), SiteRulesOverlay.Empty, listed, catalog, ProtectionLevel.Standard))
        assertTrue(standard.contains("removeClass(...[\"blur\"])"))
        assertFalse(standard.contains("preventFetch(..."))
        assertFalse(standard.contains("setConstant(..."))
        val strict = requireNotNull(scriptletScript(LiveWebSite.Reddit, emptySet(), SiteRulesOverlay.Empty, listed, catalog, ProtectionLevel.Strict))
        assertTrue(strict.contains("preventFetch(...[\"/ads/\"])"))
        assertTrue(strict.contains("setConstant(...[\"fetch\",\"noopFunc\"])"))
        assertTrue(touchesNetwork(ScriptletCall("edit-outbound-object", listOf("a", "b"))))
        listOf(
            ScriptletCall("abort-on-stack-trace", listOf("fetch", "/analytics/")),
            ScriptletCall("abort-on-stack-trace", listOf("XMLHttpRequest.prototype.open", "/tracker/")),
            ScriptletCall("set-constant", listOf("globalThis.fetch", "noopFunc")),
            ScriptletCall("set-constant", listOf("window.self.fetch", "noopFunc")),
            ScriptletCall("set-constant", listOf("top.fetch", "noopFunc")),
            ScriptletCall("set-constant", listOf("document.defaultView.fetch", "noopFunc")),
            ScriptletCall("set-constant", listOf("window.parent.XMLHttpRequest.prototype.send", "noopFunc")),
            ScriptletCall("trusted-suppress-native-method", listOf("Navigator.prototype.sendBeacon")),
            ScriptletCall("call-nothrow", listOf("fetch")),
            ScriptletCall("break-on-call", listOf("WebSocket.prototype.send")),
            ScriptletCall("edit-this-object", listOf("XMLHttpRequest.prototype.open", "a", "b")),
            ScriptletCall("trusted-override-element-method", listOf("Request.prototype.clone")),
            ScriptletCall("json-edit-fetch-request", listOf(".variables.foo")),
            ScriptletCall("trusted-json-edit-xhr-request", listOf(".a")),
        ).forEach { assertTrue(it.toString(), blocksRequests(it) && touchesNetwork(it)) }
        // Names that only start like a network function, data paths and navigator itself are left alone.
        listOf(
            ScriptletCall("set-constant", listOf("requestAnimationFrame", "noopFunc")),
            ScriptletCall("set-constant", listOf("responseText", "1")),
            ScriptletCall("set-constant", listOf("navigatorX.y", "1")),
            ScriptletCall("set-constant", listOf("fetchPriority", "1")),
            ScriptletCall("set-constant", listOf("navigator.webdriver", "false")),
            ScriptletCall("set-constant", emptyList()),
            ScriptletCall("set-constant", listOf("")),
            ScriptletCall("json-prune", listOf("response.ads")),
        ).forEach { assertFalse(it.toString(), blocksRequests(it)) }
        assertEquals("abort-on-stack-trace", requireNotNull(scriptletCallOf("aost, fetch, /x/", catalog, trustedSource = false)).name)
        assertFalse(touchesNetwork(ScriptletCall("set-constant", listOf("_sharedData.ad", "1"))))
    }

    @Test
    fun noListStopsARequestOnXAtAnyLevel() {
        // X shows a notice about ad blockers in the place of "For you" when its own usage requests fail.
        val listed =
            CommunityRules(
                scriptlets =
                    listOf(
                        "prevent-fetch, /session/update.json/",
                        "no-fetch-if, viewer_context.json",
                        "prevent-xhr, viewer_context.json",
                        "no-xhr-if, /1.1/session/update.json",
                        "trusted-prevent-fetch, api.x.com",
                        "trusted-prevent-xhr, api.x.com",
                        "json-edit-fetch-request, .variables",
                        "set-constant, navigator.sendBeacon, noopFunc",
                        "set-constant, fetch, noopFunc",
                        "remove-class, blur",
                    ).map { requireNotNull(scriptletCallOf(it, catalog, trustedSource = true)) { it } },
            )
        ProtectionLevel.entries.forEach { level ->
            val on = setOf(SiteTweak.XFilterAdData)
            val script = requireNotNull(scriptletScript(LiveWebSite.X, on, SiteRulesOverlay.Empty, listed, catalog, level))
            val calls = Regex("""try\{(\w+)\(\.\.\.""").findAll(script).map { it.groupValues[1] }.toSet()
            assertEquals(
                "$level",
                setOf("proxyApplyConfig", "jsonEditFetchResponse", "jsonEditXhrResponse", "jsonEdit", "removeClass"),
                calls,
            )
        }
    }

    @Test
    fun removedAdsAreCountedAtTheOnePlaceAnAdIsTakenOut() {
        // Both places are there exactly once in the shipped uBlock Origin; if a later one differs, look at withAdCount.
        val on = setOf(SiteTweak.XFilterAdData)
        val script = requireNotNull(scriptletScript(LiveWebSite.X, on, SiteRulesOverlay.Empty, CommunityRules.Empty, catalog))
        assertEquals(1, script.split("jsonp.countsAds = adQueries.has(query);").size - 1)
        assertEquals(1, script.split("if ( this.countsAds ) { adRemoved(); }").size - 1)
        assertTrue(script.indexOf("const adRemoved=") in 1 until script.indexOf("class JSONPath"))
        val counted = script.substringAfter("const adQueries=new Set(").substringBefore(");\n")
        assertEquals("ad rows only, never the threads they leave empty", 4, X_AD_ROW_QUERIES.size)
        X_AD_ROW_QUERIES.forEach { assertTrue(it, JsonPrimitive(it).toString() in counted) }
        assertFalse(counted, "items.length==0" in counted)
        INSTAGRAM_FEED_AD_SCRIPTLETS.forEach { feed ->
            val query = JsonPrimitive(parseScriptletArgs(feed)[1]).toString()
            val instagram =
                requireNotNull(
                    scriptletScript(LiveWebSite.Instagram, setOf(SiteTweak.InstagramFeedAdData), SiteRulesOverlay.Empty, CommunityRules.Empty, catalog),
                )
            assertTrue(query, query in instagram.substringAfter("const adQueries=new Set(").substringBefore(");\n"))
        }
    }

    @Test
    fun aFilterThatIsWrittenDifferentlyOnlyStopsCounting() {
        val path = "jsonp.compile(query); return jsonp; obj.splice(key, 1);"
        assertTrue(requireNotNull(withAdCount(path)).contains("adRemoved()"))
        assertNull("a place that is gone", withAdCount(path.replace("splice(key, 1)", "splice(at, 1)")))
        assertNull("a place that is there twice", withAdCount("$path obj.splice(key, 1);"))
        assertNull(withAdCount(""))
        // Nothing to count: a list's own rules bring no counter with them.
        val listed = requireNotNull(catalog.script(listOf(ScriptletCall("json-edit", listOf("$.a.ads")))))
        assertFalse("adRemoved" in listed || "adMessage" in listed)
    }

    @Test
    fun eachPageGetsItsOwnTokenInTheCountMessage() {
        val config = WebPrivacySettings.Default.configFor(LiveWebSite.X, SiteRulesOverlay.Empty, CommunityRules.Empty)
        val (one, two) = listOf("tokenone", "tokentwo").map { config.documentStartScripts(LiveWebSite.X, it, catalog).first() }
        assertTrue(one.contains("const adMessage=${JsonPrimitive(bridgeAdsRemovedPrefix("tokenone") + ":")};"))
        assertTrue(two.contains("const adMessage=${JsonPrimitive(bridgeAdsRemovedPrefix("tokentwo") + ":")};"))
        assertFalse("tokenone" in two)
        assertEquals(one, two.replace("tokentwo", "tokenone"))
    }

    @Test
    fun anExceptionWithOnlySpacesTurnsNothingOff() {
        val lines = ListLines(listOf("x.com##+js(set, a, 1)", "x.com#@#+js( )"), trusted = false)
        assertEquals(1, rulesBySite(listOf(lines), catalog).getValue(LiveWebSite.X).scriptlets.size)
    }

    @Test
    fun theScriptletsGoFirstAndOnlyXsAdSwitchWrapsTheNetworkByDefault() {
        assertTrue("X's ads are removed from its data by default, as in Brave", SiteTweak.XFilterAdData.defaultOn)
        LiveWebSite.entries.filter { it != LiveWebSite.X && it != LiveWebSite.Instagram }.forEach { site ->
            val scripts = WebPrivacySettings.Default.configFor(site, SiteRulesOverlay.Empty, CommunityRules.Empty)
                .documentStartScripts(site, catalog = catalog)
            assertTrue(
                "$site wraps the network by default",
                scripts.none { "XMLHttpRequest" in it || "window.fetch" in it || "scriptletGlobals" in it },
            )
        }
        val settings =
            WebPrivacySettings.Default.updateSite(LiveWebSite.X) { it.copy(tweaks = it.tweaks + SiteTweak.XFilterAdData) }
        val scripts = settings.configFor(LiveWebSite.X, SiteRulesOverlay.Empty, CommunityRules.Empty)
            .documentStartScripts(LiveWebSite.X, catalog = catalog)
        assertTrue(scripts.first().contains("function jsonEditXhrResponseFn("))
        assertFalse("the page engine stays out of the network", scripts.drop(1).any { "XMLHttpRequest" in it })
    }

    @Test
    fun instagramRunsOnlyItsOwnTwoDataRulesAndEachOnlyWhileItsSwitchIsOn() {
        assertTrue("story and Reels ads are removed by default", SiteTweak.InstagramStoryReelAdData.defaultOn)
        assertTrue("feed ads are removed by default", SiteTweak.InstagramFeedAdData.defaultOn)
        val listed =
            CommunityRules(
                scriptlets =
                    listOf(
                        ScriptletCall("prevent-fetch", listOf("/logging/")),
                        ScriptletCall("json-prune", listOf("data.xdt_injected_story_units.ad_media_items")),
                        ScriptletCall("set-constant", listOf("a", "1")),
                    ),
            )
        val both = setOf(SiteTweak.InstagramStoryReelAdData, SiteTweak.InstagramFeedAdData)
        ProtectionLevel.entries.forEach { level ->
            val script = requireNotNull(scriptletScript(LiveWebSite.Instagram, both, SiteRulesOverlay.Empty, listed, catalog, level))
            assertEquals("$level", 3, Regex("""\ntry\{""").findAll(script).count())
            assertTrue(
                "$level",
                script.contains(
                    "try{jsonPrune(...[\"data.xdt_injected_story_units.ad_media_items data.xdt_injected_reels_units.ad_media_items\"]",
                ),
            )
            assertTrue("$level", script.contains("try{jsonEdit(...[\"v2:\$.data.xdt_api__v1__feed__timeline__connection.edges"))
            assertTrue("$level", script.contains("try{jsonEdit(...[\"v2:\$.require[*][*][*].__bbox.require[*][*][*].__bbox.result.data."))
            assertFalse("$level: no list scriptlet runs on Instagram", script.contains("preventFetch(") || script.contains("setConstant("))
            assertNull("$level: LinkedIn stays hide-only", scriptletScript(LiveWebSite.LinkedIn, both, SiteRulesOverlay.Empty, listed, catalog, level))
        }
        mapOf(SiteTweak.InstagramStoryReelAdData to 2, SiteTweak.InstagramFeedAdData to 1).forEach { (tweak, left) ->
            val off = SiteRulesOverlay("1", mapOf(tweak to TweakPatch(disable = true)))
            val script = requireNotNull(scriptletScript(LiveWebSite.Instagram, both, off, listed, catalog))
            assertEquals("a published fix turns off only $tweak", left, Regex("""\ntry\{""").findAll(script).count())
            assertNull("$tweak alone, switched off remotely", scriptletScript(LiveWebSite.Instagram, setOf(tweak), off, listed, catalog))
        }
        assertNull(scriptletScript(LiveWebSite.Instagram, emptySet(), SiteRulesOverlay.Empty, listed, catalog))
    }

    @Test
    fun instagramsDefaultScriptOnlyEditsAdDataAndNeverTouchesRequests() {
        val scripts = WebPrivacySettings.Default.configFor(LiveWebSite.Instagram, SiteRulesOverlay.Empty, CommunityRules.Empty)
            .documentStartScripts(LiveWebSite.Instagram, catalog = catalog)
        assertTrue(scripts.first().contains("function jsonPrune("))
        assertTrue(scripts.first().contains("function jsonEdit("))
        assertFalse("no request is wrapped", scripts.first().contains("try{jsonEditFetchResponse(") || scripts.first().contains("try{jsonEditXhrResponse("))
        assertFalse("the page engine stays out of the network", scripts.drop(1).any { "XMLHttpRequest" in it || "scriptletGlobals" in it })
        assertEquals(
            listOf("json-prune, data.xdt_injected_story_units.ad_media_items data.xdt_injected_reels_units.ad_media_items"),
            INSTAGRAM_STORY_REEL_AD_SCRIPTLETS,
        )
        assertEquals(2, INSTAGRAM_FEED_AD_SCRIPTLETS.size)
        val roots = listOf("v2:\$.data.", "v2:\$.require[*][*][*].__bbox.require[*][*][*].__bbox.result.data.")
        INSTAGRAM_FEED_AD_SCRIPTLETS.zip(roots).forEach { (feed, root) ->
            val call = requireNotNull(scriptletCallOf(feed, catalog, trustedSource = false)) { feed }
            assertEquals("json-edit", call.name)
            assertEquals(listOf("matches", "xdt_api__v1__feed__timeline__connection"), call.args.drop(1))
            val query = call.args[0]
            assertTrue(query, query.startsWith(root))
            assertFalse("never walks the whole tree: $query", "..xdt" in query)
            assertTrue(query, "[?@.node.ad!=null]{,5};" in query && "[?@.xdt_api__v1__feed__timeline__connection.edges[?@.node.ad==null]]" in query)
        }
    }

    @Test
    fun theXRuleReadsBothNamesWithACap() {
        assertEquals(15, X_AD_SCRIPTLETS.size)
        X_AD_SCRIPTLETS.forEach { body ->
            val call = requireNotNull(scriptletCallOf(body, catalog, trustedSource = false)) { body }
            assertTrue(body, call.args[0].contains("{,12};\$"))
            assertTrue(
                body,
                "promotedMetadata\"]!=null" in call.args[0] || "header-image-prompt-ad-" in call.args[0] ||
                    "items.length==0" in call.args[0],
            )
        }
        assertEquals(6, X_AD_SCRIPTLETS.count { "[\"promoted_metadata\",\"promotedMetadata\"]!=null" in it })
        // Threads left empty go right after the ad rows, so a lone reply ad never leaves an empty thread.
        val empty = X_AD_SCRIPTLETS.indexOfFirst { "..entries[?.content.items.length==0]" in it }
        assertTrue(empty > X_AD_SCRIPTLETS.indexOfFirst { "module_items" in it })
        assertTrue(empty < X_AD_SCRIPTLETS.indexOfFirst { "..entries[?..[" in it })
        // Rows inside a thread go first, so a thread with one ad reply keeps its other replies.
        assertTrue(X_AD_SCRIPTLETS.indexOfFirst { "module_items" in it } < X_AD_SCRIPTLETS.indexOfFirst { "..entries[?.." in it })
    }

    companion object {
        const val ASSET = "src/main/assets/ubo-scriptlets.json"

        internal fun shippedCatalog(): ScriptletCatalog = ScriptletCatalog.parse(File(ASSET).readText())
    }
}
