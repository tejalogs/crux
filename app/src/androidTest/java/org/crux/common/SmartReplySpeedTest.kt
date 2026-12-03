package org.crux.common

import android.util.Log
import kotlinx.coroutines.runBlocking
import org.crux.data.ai.scribe.SmartReplyAngle
import org.crux.data.ai.scribe.SmartReplyEngine
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.koin.core.context.GlobalContext

/**
 * Times Smart Reply on a real phone with whatever model is installed in the debug app. Skipped when
 * no model is installed (CI). Run by hand and read `adb logcat -s SmartReplySpeed LiteRtLmRuntime`.
 */
class SmartReplySpeedTest {
    private val posts =
        listOf(
            "Moved our CI to self-hosted runners. Build time went from 14 min to 3.",
            "Hot take: most startups don't need Kubernetes. A single VM and a cron job go further than you think.",
            "Just shipped dark mode after 2 years of requests. The hardest part was the charts.",
        )

    @Test
    fun smartReplyAnswersQuickly() {
        val koin = GlobalContext.get()
        val runtime = koin.get<LiteRtLmRuntime>()
        assumeTrue("No on-device model installed", runtime.hasInstalledModel())
        val ai = koin.get<OnDeviceAI>()
        // `-e mode free` times the same prompt without the constrained pattern, to see what it costs.
        val freeText = InstrumentationRegistry.getArguments().getString("mode") == "free"
        runBlocking {
            posts.flatMap { post -> SmartReplyAngle.entries.map { post to it } }.forEachIndexed { index, (post, angle) ->
                val start = System.currentTimeMillis()
                val raw =
                    if (freeText) {
                        ai.generate(SmartReplyEngine.buildReplyPrompt(postText = post, angle = angle))
                    } else {
                        ai.generateStructured(
                        prompt = SmartReplyEngine.buildReplyPrompt(postText = post, angle = angle),
                        systemPrompt = null,
                        format = SmartReplyEngine.replyFormat(angle),
                        maxOutputTokens = SmartReplyEngine.maxOutputTokens(angle),
                    )
                    }
                val elapsed = System.currentTimeMillis() - start
                val option = SmartReplyEngine.parseReply(raw, angle)
                Log.w(TAG, "run $index $angle: ${elapsed}ms, ${raw?.length ?: 0} chars")
                Log.w(TAG, "run $index reply: ${option?.replyText}")
                assertNotNull("No reply on run $index", option)
            }
        }
    }

    private companion object {
        const val TAG = "SmartReplySpeed"
    }
}
