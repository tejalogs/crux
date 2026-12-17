package org.crux.ui.screen.home

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

class LiveWebSiteReportsTest {
    @After
    fun clear() = SiteRuleHealth.reset()

    @Test
    fun leakMessagesNeedThePageTokenAndASaneCount() {
        val prefix = bridgeAdLeakPrefix("tok") + ":"
        assertEquals(3, parseAdLeakMessage(prefix + "3", "tok"))
        assertNull(parseAdLeakMessage(prefix + "3", "other"))
        assertNull(parseAdLeakMessage(prefix + "0", "tok"))
        assertNull(parseAdLeakMessage(prefix + "100000", "tok"))
        assertNull(parseAdLeakMessage(prefix + "x", "tok"))
        assertNull(parseAdLeakMessage(null, "tok"))
    }

    @Test
    fun leaksAddUpPerSite() {
        SiteRuleHealth.reportLeaks(LiveWebSite.X, 2)
        SiteRuleHealth.reportLeaks(LiveWebSite.X, 1)
        SiteRuleHealth.reportLeaks(LiveWebSite.X, 0)
        assertEquals(mapOf(LiveWebSite.X to 3), SiteRuleHealth.leaks.value)
    }

    @Test
    fun theWatcherRunsOnlyOnXWithTheDataFilterOn() {
        val on = LiveWebConfig.defaultsFor(LiveWebSite.X)
        assertTrue(SiteTweak.XFilterAdData in on.tweaks)
        val marker = PageMarkers.prop("adleak")
        assertTrue(on.documentStartScripts(LiveWebSite.X, catalog = null).any { marker in it })
        val off = on.copy(tweaks = on.tweaks - SiteTweak.XFilterAdData)
        assertFalse(off.documentStartScripts(LiveWebSite.X, catalog = null).any { marker in it })
        // Without the page check the ad was not hidden, so the note's "still covered" would be wrong.
        val noPageCheck = on.copy(tweaks = on.tweaks - SiteTweak.XPromoted)
        assertFalse(noPageCheck.documentStartScripts(LiveWebSite.X, catalog = null).any { marker in it })
        val reddit = LiveWebConfig.defaultsFor(LiveWebSite.Reddit)
        assertFalse(reddit.documentStartScripts(LiveWebSite.Reddit, catalog = null).any { marker in it })
    }

    @Test
    fun theReportCarriesOnlyAppSettings() {
        val url =
            siteReportUrl(
                SiteReportInfo(
                    site = LiveWebSite.X,
                    appVersion = "2.3.1",
                    appVersionCode = 39,
                    androidSdk = 35,
                    protection = ProtectionLevel.Standard,
                    switchesOn = listOf(SiteTweak.XFilterAdData, SiteTweak.XPromoted),
                    siteFixesOn = true,
                    siteFixesVersion = "2026-12-16.1",
                    leaksThisSession = 4,
                ),
            )
        assertTrue(url.startsWith("https://github.com/tejalogs/crux/issues/new?title="))
        assertFalse(url.contains('+'))
        val decoded = URLDecoder.decode(url, "UTF-8")
        assertTrue(decoded.contains("X: I still see ads (Crux 2.3.1)"))
        assertTrue(decoded.contains("Switches on: XPromoted, XFilterAdData"))
        assertTrue(decoded.contains("Get site fixes: on, 2026-12-16.1"))
        assertTrue(decoded.contains("this session: 4"))
        assertTrue(url.length < 2_000)
    }

    @Test
    fun theWatcherCountsEachNewAdOnce() {
        val node = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node").firstOrNull { canRun(it) }
        assumeTrue("node is not installed", node != null)
        val js = xAdLeakScript("tok")
        val harness =
            """
            globalThis.self = globalThis;
            const logs = [];
            console.log = (m) => logs.push(m);
            let cells = [{}, {}];
            let observer;
            globalThis.MutationObserver = class { constructor(cb){ observer = cb; } observe(){} };
            globalThis.document = { readyState: 'complete', documentElement: {}, querySelectorAll: () => cells };
            """.trimIndent()
        val cases =
            """
            cells = cells.concat([{}]); observer(); observer();
            setTimeout(() => { process.stdout.write(JSON.stringify(logs)); }, 2300);
            """.trimIndent()
        val dir = kotlin.io.path.createTempDirectory("leak").toFile()
        try {
            val file = File(dir, "h.js").apply { writeText(harness + "\n" + js + "\n" + cases) }
            val process = ProcessBuilder(node, file.path).redirectErrorStream(true).start()
            val out = process.inputStream.bufferedReader().readText()
            assertTrue(process.waitFor(20, TimeUnit.SECONDS))
            val prefix = bridgeAdLeakPrefix("tok")
            assertEquals(out, "[\"$prefix:2\",\"$prefix:1\"]", out)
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
