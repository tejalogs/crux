package org.crux.ui.screen.home

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteRulesOverlayTest {
    private fun file(
        tweaks: String = "{}",
        extra: String = "",
        version: String = "\"2026-12-10.1\"",
    ) = """{"schema":1,"version":$version,$extra"tweaks":$tweaks}"""

    private fun parse(
        json: String,
        code: Int = 40,
    ) = parseSiteRulesOverlay(json, code)

    private fun ok(json: String): SiteRulesOverlay = (parse(json) as OverlayParseResult.Ok).overlay

    private fun assertRejected(json: String, code: Int = 40) {
        assertTrue(json, parse(json, code) is OverlayParseResult.Rejected)
    }

    private fun patchWith(field: String) = file("""{"XPromoted":{$field}}""")

    @Test
    fun validFileParses() {
        val overlay =
            ok(
                file(
                    """{"XPromoted":{"addCss":["div.a"],"removeCss":["div.b"],"addPostLabels":[" Ad "],"disable":false}}""",
                    extra = """"minAppVersionCode":34,"maxAppVersionCode":99,""",
                ),
            )
        assertEquals("2026-12-10.1", overlay.version)
        val patch = overlay.patchFor(SiteTweak.XPromoted)!!
        assertEquals(listOf("div.a"), patch.addCss)
        assertEquals(listOf("div.b"), patch.removeCss)
        assertEquals(listOf("Ad"), patch.addPostLabels)
        assertNull(overlay.patchFor(SiteTweak.InstagramAds))
        assertFalse(overlay.disables(SiteTweak.XPromoted))
    }

    @Test
    fun listRulesInUblockSyntaxAreReadAndChecked() {
        val overlay =
            ok(
                file(
                    extra =
                        """"listRules":["x.com##+js(json-edit, '..items[?..ad!=null]')"," reddit.com#@#+js(acs, atob) ",""" +
                            """"x.com##div.ad"],""",
                ),
            )
        assertEquals(
            listOf("x.com##+js(json-edit, '..items[?..ad!=null]')", "reddit.com#@#+js(acs, atob)", "x.com##div.ad"),
            overlay.listRules,
        )
        assertTrue(ok(file()).listRules.isEmpty())
        assertRejected(file(extra = """"listRules":["##+js(set, a, 1)"],"""))
        assertRejected(file(extra = """"listRules":["example.com##+js(set, a, 1)"],"""))
        assertRejected(file(extra = """"listRules":"x.com##.a","""))
        assertRejected(file(extra = """"listRules":[1],"""))
        assertRejected(file(extra = """"listRules":["x.com##.${"a".repeat(2_000)}"],"""))
        val many = (1..201).joinToString(",") { "\"x.com##.a$it\"" }
        assertRejected(file(extra = """"listRules":[$many],"""))
    }

    @Test
    fun disableFlagIsReported() {
        assertTrue(ok(patchWith(""""disable":true""")).disables(SiteTweak.XPromoted))
    }

    @Test
    fun emptyTweaksAndMissingTweaksAreFine() {
        assertTrue(ok(file()).patches.isEmpty())
        assertTrue(ok("""{"schema":1,"version":"a"}""").patches.isEmpty())
    }

    @Test
    fun schemaAndVersionRules() {
        assertRejected("""{"schema":2,"version":"a"}""")
        assertRejected("""{"version":"a"}""")
        assertRejected("""{"schema":"1","version":"a"}""")
        assertRejected("""{"schema":1}""")
        assertRejected(file(version = "\"\""))
        assertRejected(file(version = "\"has space\""))
        assertRejected(file(version = "\"${"a".repeat(41)}\""))
        assertTrue(parse(file(version = "\"${"a".repeat(40)}\"")) is OverlayParseResult.Ok)
    }

    @Test
    fun notJsonOrNotObjectIsRejected() {
        assertRejected("nope")
        assertRejected("[]")
        assertRejected("")
    }

    @Test
    fun versionRangeIsEnforced() {
        val range = """"minAppVersionCode":34,"maxAppVersionCode":99,"""
        assertRejected(file(extra = range), code = 33)
        assertRejected(file(extra = range), code = 100)
        assertTrue(parse(file(extra = range), code = 34) is OverlayParseResult.Ok)
        assertTrue(parse(file(extra = range), code = 99) is OverlayParseResult.Ok)
        val rejected = parse(file(extra = range), code = 1) as OverlayParseResult.Rejected
        assertEquals("not for this app version", rejected.reason)
        assertRejected(file(extra = """"minAppVersionCode":"x","""))
    }

    @Test
    fun unknownTweakAndUnknownFieldAreRejected() {
        assertRejected(file("""{"NoSuchTweak":{}}"""))
        assertRejected(file("""{"xpromoted":{}}"""))
        assertRejected(patchWith(""""addJs":["alert(1)"]"""))
        assertRejected(patchWith(""""rawCss":["a{}"]"""))
    }

    @Test
    fun fieldTypesAreChecked() {
        assertRejected(patchWith(""""disable":"true""""))
        assertRejected(patchWith(""""addCss":"div""""))
        assertRejected(patchWith(""""addCss":[1]"""))
        assertRejected(file("""{"XPromoted":[]}"""))
    }

    @Test
    fun badSelectorsAreRejected() {
        listOf("a}", "a{", "a<b", "@import", "a;b", "a\\\\b", "a`b", "URL(x)", "x:expression(1)", "JavaScript:1", "a\\nb", "")
            .forEach { assertRejected(patchWith(""""addCss":["$it"]""")) }
        assertRejected(patchWith(""""removeCss":["a}"]"""))
        assertRejected(patchWith(""""addCss":["${"a".repeat(301)}"]"""))
        assertTrue(parse(patchWith(""""addCss":["div[data-testid=\"x\"] span:not([hidden])"]""")) is OverlayParseResult.Ok)
        // The child combinator is ordinary CSS: X's own ad cell needs it.
        assertTrue(parse(patchWith(""""addCss":["[data-testid=\"placementTracking\"] > article"]""")) is OverlayParseResult.Ok)
    }

    @Test
    fun badLabelsAreRejected() {
        assertRejected(patchWith(""""addPostLabels":["   "]"""))
        assertRejected(patchWith(""""addTabLabels":["${"a".repeat(61)}"]"""))
        assertRejected(patchWith(""""addButtonLabels":["a\nb"]"""))
        assertTrue(parse(patchWith(""""addHeadingLabels":["${"a".repeat(60)}"]""")) is OverlayParseResult.Ok)
    }

    @Test
    fun listsAreCappedAtFortyEntries() {
        fun list(n: Int) = (1..n).joinToString(",") { "\"p$it\"" }
        assertTrue(parse(patchWith(""""addPostLabels":[${list(40)}]""")) is OverlayParseResult.Ok)
        assertRejected(patchWith(""""addPostLabels":[${list(41)}]"""))
    }

    @Test
    fun tweakCountIsCapped() {
        val names = SiteTweak.values().map { it.name }
        assertTrue(names.size < 100)
        assertTrue(parse(file(names.joinToString(",", "{", "}") { "\"$it\":{}" })) is OverlayParseResult.Ok)
    }

    @Test
    fun fileOverSixtyFourKibIsRejected() {
        val pad = " ".repeat(64 * 1024)
        assertRejected(file() + pad)
        val atCap = file()
        assertTrue(parse(atCap + " ".repeat(64 * 1024 - atCap.length)) is OverlayParseResult.Ok)
    }

    @Test
    fun withPatchAddsRemovesAndKeepsJsAndRawCss() {
        val rule =
            TweakRule(
                css = listOf("a", "b"),
                rawCss = listOf("x{y:z}"),
                postLabels = listOf("Ad"),
                js = "run()",
            )
        val patched =
            rule.withPatch(
                TweakPatch(
                    addCss = listOf("c", "a"),
                    removeCss = listOf("b", "missing"),
                    addPostLabels = listOf("Ad", "Promoted"),
                    addButtonLabels = listOf("Upgrade"),
                ),
            )
        assertEquals(listOf("a", "c"), patched.css)
        assertEquals(listOf("Ad", "Promoted"), patched.postLabels)
        assertEquals(listOf("Upgrade"), patched.buttonLabels)
        assertEquals(rule.rawCss, patched.rawCss)
        assertEquals("run()", patched.js)
    }

    @Test
    fun aFixCanTakeBackARuleForXsNewClientToo() {
        val patched = TweakRule(css = listOf("a"), nextCss = listOf("n", "m")).withPatch(TweakPatch(removeCss = listOf("n")))
        assertEquals(listOf("a"), patched.css)
        assertEquals(listOf("m"), patched.nextCss)
    }

    @Test
    fun withPatchNullOrEmptyChangesNothing() {
        val rule = TweakRule(css = listOf("a"), tabLabels = listOf("T"))
        assertEquals(rule, rule.withPatch(null))
        assertEquals(rule, rule.withPatch(TweakPatch()))
    }

    @Test
    fun forwardingDomainsAreReadAndChecked() {
        val overlay = ok(file(extra = "\"forwardingDomains\":{\"WWW.WhatWentViralToday.com\":\"tryvolume.app\"},"))
        assertEquals(mapOf("whatwentviraltoday.com" to "tryvolume.app"), overlay.forwardingDomains)
        listOf(
            "{\"a.com\":\"a.com\"}",
            "{\"www.a.com\":\"shop.a.com\"}",
            "{\"a.com\":\"b.com</style>\"}",
            "{\"a.com\":\"b.com\\\"}\"}",
            "{\"localhost\":\"b.com\"}",
            "{\"a.com\":1}",
            "[\"a.com\"]",
        ).forEach { bad ->
            assertTrue(bad, parse(file(extra = "\"forwardingDomains\":$bad,")) is OverlayParseResult.Rejected)
        }
    }

    @Test
    fun publishedRulesFileIsValid() {
        val published = File("../web/rules/site-rules.json")
        assertTrue("missing ${published.absolutePath}", published.isFile)
        val result = parseSiteRulesOverlay(published.readText(), appVersionCode = 10_000)
        assertTrue("published file rejected: $result", result is OverlayParseResult.Ok)
        assertEquals("tryvolume.app", (result as OverlayParseResult.Ok).overlay.forwardingDomains["whatwentviraltoday.com"])
    }

    @Test
    fun shouldCheckHonoursSwitchIntervalAndForce() {
        val every = SiteRulesUpdater.CHECK_INTERVAL_MS
        assertFalse(SiteRulesUpdater.shouldCheck(false, 0L, 1_000L, force = false))
        assertFalse(SiteRulesUpdater.shouldCheck(false, 0L, 1_000L, force = true))
        assertTrue(SiteRulesUpdater.shouldCheck(true, 0L, 1_000L, force = false))
        assertFalse(SiteRulesUpdater.shouldCheck(true, 1_000L, 1_000L + every - 1, force = false))
        assertTrue(SiteRulesUpdater.shouldCheck(true, 1_000L, 1_000L + every, force = false))
        assertTrue(SiteRulesUpdater.shouldCheck(true, 1_000L, 1_001L, force = true))
        assertFalse(SiteRulesUpdater.shouldCheck(true, 5_000L, 1_000L, force = false))
        // More than one interval ahead: the clock moved back, so a check is due.
        assertTrue(SiteRulesUpdater.shouldCheck(true, 1_000L + every + 1, 1_000L, force = false))
        assertFalse(SiteRulesUpdater.shouldCheck(false, 1_000L + every + 1, 1_000L, force = false))
    }

    @Test
    fun communityListsCheckRecoversAfterAClockMovedBack() {
        val every = CommunityListsUpdater.CHECK_INTERVAL_MS
        assertTrue(CommunityListsUpdater.shouldCheck(true, 1_000L + every + 1, 1_000L, force = false))
        assertFalse(CommunityListsUpdater.shouldCheck(true, 5_000L, 1_000L, force = false))
        assertFalse(CommunityListsUpdater.shouldCheck(false, 1_000L + every + 1, 1_000L, force = false))
    }

    @Test
    fun aLabelThatWouldMatchEveryPostIsRejected() {
        listOf("*", "a*", " * ").forEach { label ->
            val json = """{"schema":1,"version":"v1","tweaks":{"XPromoted":{"addPostLabels":["$label"]}}}"""
            assertTrue(label, parseSiteRulesOverlay(json, 100) is OverlayParseResult.Rejected)
        }
    }

    @Test
    fun selectorsThatCouldBreakOtherSwitchesOrTheScriptAreRejected() {
        listOf(
            "a[href=\"x",
            "div:has(a",
            "div)",
            "a[x]]",
            "div /* note */",
            "[data-x=\"__JS__\"]",
            "body",
            "div, main",
        ).forEach { sel ->
            val item = kotlinx.serialization.json.JsonPrimitive(sel).toString()
            val json = """{"schema":1,"version":"v1","tweaks":{"XPromoted":{"addCss":[$item]}}}"""
            assertTrue(sel, parseSiteRulesOverlay(json, 100) is OverlayParseResult.Rejected)
        }
        val ok = """{"schema":1,"version":"v1","tweaks":{"XPromoted":{"addCss":["article:has(a[href*=\"/ads/\"])"]}}}"""
        assertTrue(parseSiteRulesOverlay(ok, 100) is OverlayParseResult.Ok)
    }

    @Test
    fun aLabelWithAPlaceholderIsRejected() {
        val json = """{"schema":1,"version":"v1","tweaks":{"XPromoted":{"addPostLabels":["__JS__"]}}}"""
        assertTrue(parseSiteRulesOverlay(json, 100) is OverlayParseResult.Rejected)
    }

    @Test
    fun balanceCheck() {
        assertTrue(isBalanced("a[title=\"(x\"]:not([y])"))
        assertFalse(isBalanced("a[title=\"x]"))
        assertFalse(isBalanced("([)]"))
    }
}
