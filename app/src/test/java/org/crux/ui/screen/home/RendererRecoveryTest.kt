package org.crux.ui.screen.home

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RendererRecoveryTest {
    private val now = 1_000_000L

    @Test
    fun firstEventRebuilds() {
        assertEquals(RendererRecoveryAction.Rebuild, RendererRecovery.decide(listOf(now), now))
    }

    @Test
    fun twoCrashesInsideTheWindowNeedATap() {
        val times = listOf(now - 10_000L, now)
        assertEquals(RendererRecoveryAction.NeedsTap, RendererRecovery.decide(times, now))
    }

    @Test
    fun aPageThatDiesEveryFewMinutesStillNeedsATap() {
        // A renderer that runs out of memory about 90 s after each load must not reload all day.
        val times = listOf(now - 90_000L, now)
        assertEquals(RendererRecoveryAction.NeedsTap, RendererRecovery.decide(times, now))
    }

    @Test
    fun oldEventsExpire() {
        val times = listOf(now - RendererRecovery.WINDOW_MS - 1, now)
        assertEquals(RendererRecoveryAction.Rebuild, RendererRecovery.decide(times, now))
        assertEquals(listOf(now), RendererRecovery.record(listOf(now - RendererRecovery.WINDOW_MS - 1), now))
    }

    @Test
    fun aSecondSystemKillAlsoNeedsATap() {
        // Only one automatic rebuild, whatever ended the renderer.
        val two = listOf(now - 5_000L, now)
        assertEquals(RendererRecoveryAction.NeedsTap, RendererRecovery.decide(two, now))
    }

    @Test
    fun recordDoesNotChangeItsInput() {
        val before = listOf(now - 1_000L)
        RendererRecovery.record(before, now)
        assertEquals(listOf(now - 1_000L), before)
    }

    @Test
    fun everyWebViewClientHandlesRendererLoss() {
        val root = listOf("app/src/main/java", "../app/src/main/java").map(::File).first { it.isDirectory }
        val clientPattern = Regex("""object\s*:\s*(Accompanist)?WebViewClient\(\)""")
        val handlerPattern = Regex("""override fun onRenderProcessGone""")
        val offenders =
            root.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .mapNotNull { file ->
                    val text = file.readText()
                    val clients = clientPattern.findAll(text).count()
                    val handlers = handlerPattern.findAll(text).count()
                    if (clients > handlers) "${file.name}: $clients clients, $handlers handlers" else null
                }.toList()
        assertTrue("WebViewClients without onRenderProcessGone: $offenders", offenders.isEmpty())
    }
}
