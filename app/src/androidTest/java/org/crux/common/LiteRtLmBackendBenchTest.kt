package org.crux.common

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.runBlocking
import org.crux.data.ai.scribe.SmartReplyAngle
import org.crux.data.ai.scribe.SmartReplyEngine
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Splits Smart Reply time into prompt reading (time to the first chunk) and writing (chunks after
 * it), on GPU and CPU, for the model file named by `-e model <file>`. Skipped when the file is missing.
 */
class LiteRtLmBackendBenchTest {
    private val post = "Moved our CI to self-hosted runners. Build time went from 14 min to 3."

    @Test
    fun benchBackends() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = InstrumentationRegistry.getArguments().getString("model") ?: "Qwen3-0.6B.litertlm"
        val file = File(context.filesDir, "litertlm_models/$name")
        assumeTrue("Missing $file", file.isFile)
        val cache = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }.absolutePath
        val prompt = SmartReplyEngine.buildReplyPrompt(postText = post, angle = SmartReplyAngle.Insight)
        Log.w(TAG, "$name prompt ${prompt.length} chars")
        val only = InstrumentationRegistry.getArguments().getString("backend")
        val backends =
            listOf("GPU" to Backend.GPU(), "CPU" to Backend.CPU(threadCount = 6))
                .filter { only == null || it.first.equals(only, ignoreCase = true) }
        for ((label, backend) in backends) {
            val loadStart = System.currentTimeMillis()
            val engine = runCatching {
                Engine(EngineConfig(modelPath = file.absolutePath, backend = backend, maxNumTokens = 2048, cacheDir = cache))
                    .also { it.initialize() }
            }.getOrElse {
                Log.w(TAG, "$label load failed", it)
                continue
            }
            Log.w(TAG, "$label loaded in ${System.currentTimeMillis() - loadStart}ms")
            engine.use {
                repeat(InstrumentationRegistry.getArguments().getString("runs")?.toIntOrNull() ?: 2) { run ->
                    it.createConversation(ConversationConfig()).use { conversation ->
                        val start = System.currentTimeMillis()
                        var first = 0L
                        var chunks = 0
                        val text = StringBuilder()
                        runBlocking {
                            conversation
                                .sendMessageAsync(
                                    message = Message.user(prompt),
                                    extraContext = mapOf("enable_thinking" to false),
                                    maxOutputToken = SmartReplyEngine.maxOutputTokens(SmartReplyAngle.Insight),
                                ).collect { chunk ->
                                    if (chunks == 0) first = System.currentTimeMillis() - start
                                    chunks++
                                    text.append(chunk.toString())
                                }
                        }
                        val total = System.currentTimeMillis() - start
                        val writeMs = (total - first).coerceAtLeast(1)
                        Log.w(
                            TAG,
                            "$label run $run: first chunk ${first}ms, total ${total}ms, $chunks chunks, " +
                                "${chunks * 1000 / writeMs} chunks/s, ${text.length} chars",
                        )
                        Log.w(TAG, "$label run $run text: ${text.toString().replace('\n', ' ').take(400)}")
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "LiteRtBench"
    }
}
