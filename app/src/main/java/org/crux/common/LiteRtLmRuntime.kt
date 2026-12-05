package org.crux.common

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingMode
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.crux.data.ai.OnDeviceHardwareBackend
import org.crux.data.ai.OnDeviceModelSpec
import org.crux.data.datastore.model.AppSettings
import org.crux.data.repository.SettingsRepository
import org.koin.core.annotation.Provided
import org.koin.core.annotation.Single
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

internal sealed interface LiteRtRuntimeStatus {
    data object Unloaded : LiteRtRuntimeStatus

    data class Loading(
        val modelSpec: OnDeviceModelSpec,
        val backendLabel: String,
    ) : LiteRtRuntimeStatus

    data class Ready(
        val modelSpec: OnDeviceModelSpec,
        val activeBackendLabel: String,
        val initTimeMs: Long,
    ) : LiteRtRuntimeStatus

    data class Failed(
        val modelSpec: OnDeviceModelSpec,
        val message: String,
    ) : LiteRtRuntimeStatus
}

@Single
internal class LiteRtLmRuntime(
    @Provided private val context: Context,
    private val modelManager: OnDeviceModelManager,
    @Provided private val settingsRepository: SettingsRepository,
) {
    private val mutex = Mutex()

    private data class LoadedEngineKey(
        val modelId: String,
        val filePath: String,
        val backendId: String,
        val enableMtp: Boolean,
        val maxNumTokens: Int,
    )

    private var loadedKey: LoadedEngineKey? = null
    private var loadedEngine: Engine? = null
    private var loadedBackendLabel: String = ""

    // Models whose GPU output was garbage on this phone (some int4/int8 files on some GPUs). Kept
    // across restarts, keyed by model and file size, so they load straight on CPU next time.
    private val backendPrefs by lazy { context.getSharedPreferences(BACKEND_PREFS, Context.MODE_PRIVATE) }

    private fun gpuBrokenKey(spec: OnDeviceModelSpec, file: File): String = "${spec.modelId}:${file.length()}"

    private fun isGpuBroken(spec: OnDeviceModelSpec, file: File): Boolean =
        backendPrefs.getStringSet(KEY_GPU_BROKEN, emptySet()).orEmpty().contains(gpuBrokenKey(spec, file))

    private fun markGpuBroken(spec: OnDeviceModelSpec, file: File) {
        val next = backendPrefs.getStringSet(KEY_GPU_BROKEN, emptySet()).orEmpty() + gpuBrokenKey(spec, file)
        backendPrefs.edit().putStringSet(KEY_GPU_BROKEN, next).apply()
    }

    /** The backend to load on: CPU for CPU-only models and for models whose GPU output was garbage. */
    private fun effectiveBackend(
        spec: OnDeviceModelSpec,
        file: File,
        config: AppSettings.AiConfig.Type.OnDevice,
    ): OnDeviceHardwareBackend {
        val requested = OnDeviceHardwareBackend.fromId(config.hardwareBackend)
        return if (requested != OnDeviceHardwareBackend.Cpu && (spec.cpuOnly || isGpuBroken(spec, file))) {
            OnDeviceHardwareBackend.Cpu
        } else {
            requested
        }
    }

    private val _status = MutableStateFlow<LiteRtRuntimeStatus>(LiteRtRuntimeStatus.Unloaded)
    val status: StateFlow<LiteRtRuntimeStatus> = _status.asStateFlow()

    init {
        modelManager.registerBeforeDeleteHook { modelId ->
            unloadIfLoaded(modelId)
        }
    }

    fun hasInstalledModel(): Boolean = modelManager.hasAnyInstalledModel()

    suspend fun activeModelDisplayName(): String? =
        resolveTargetModel()?.first?.displayName

    suspend fun preloadActiveModel(): Result<String> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val resolved =
                    resolveTargetModel()
                        ?: return@withLock Result.failure(
                            IllegalStateException("No downloaded .litertlm model available."),
                        )
                val (spec, file, config) = resolved
                runCatching {
                    ensureEngineLocked(spec, file, config)
                    "$loadedBackendLabel (${spec.displayName})"
                }
            }
        }

    suspend fun unloadAll() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                closeLoadedEngineLocked()
            }
        }
    }

    suspend fun unloadIfLoaded(modelId: String) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (loadedKey?.modelId == modelId) {
                    closeLoadedEngineLocked()
                }
            }
        }
    }

    /**
     * One reply from the active model, or null when no model is installed, it fails to load or it
     * answers with empty text. Every outcome is logged at warn level, which release builds keep, so a
     * missing reply can be traced from logcat.
     *
     * [allowThinking] false (short jobs such as Smart Reply) turns a thinking model's reasoning step
     * off, so it cannot spend the whole [maxOutputTokens] budget before writing the answer.
     * [format] constrains the reply (JSON schema or regex); a backend that refuses constrained
     * decoding is retried as free text (see [generationAttempts]).
     */
    suspend fun generate(
        prompt: String,
        systemPrompt: String? = null,
        maxOutputTokens: Int? = null,
        temperature: Double = DEFAULT_TEMPERATURE,
        allowThinking: Boolean = true,
        format: StructuredFormat? = null,
    ): String? =
        withContext(Dispatchers.IO) {
            if (prompt.isBlank()) return@withContext null
            val job = currentCoroutineContext().job
            mutex.withLock {
                val resolved = resolveTargetModel()
                if (resolved == null) {
                    Log.w(TAG, "No installed .litertlm model found; no reply")
                    return@withContext null
                }
                val (spec, file, config) = resolved
                try {
                    val attempts =
                        generationAttempts(
                            thinkingOff = !allowThinking || spec.disableThinkingTemplate,
                            modelAlwaysThinkingOff = spec.disableThinkingTemplate,
                            format = format,
                        )

                    fun runAttempts(engine: Engine): String {
                        var lastError: Throwable? = null
                        for (attempt in attempts) {
                            job.ensureActive()
                            try {
                                return sendOnce(job, engine, prompt, systemPrompt, temperature, maxOutputTokens, attempt)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                lastError = t
                                Log.w(TAG, "${spec.modelId} attempt $attempt failed; trying the next one", t)
                            }
                        }
                        throw lastError ?: IllegalStateException("No generation attempt ran")
                    }

                    val startMs = System.currentTimeMillis()
                    job.ensureActive()
                    var raw = runAttempts(ensureEngineLocked(spec, file, config))
                    // A cancelled job's partial output must never mark the GPU broken.
                    job.ensureActive()
                    if (looksDegenerate(raw) && loadedBackendLabel != CPU_LABEL) {
                        // Garbage such as "!!!!!" or "0555555": this GPU can't run this file. Remember
                        // it and answer again on CPU.
                        Log.w(TAG, "${spec.modelId} wrote garbage on $loadedBackendLabel; switching it to CPU")
                        markGpuBroken(spec, file)
                        closeLoadedEngineLocked()
                        job.ensureActive()
                        raw = runAttempts(ensureEngineLocked(spec, file, config))
                    }
                    val text = sanitizeModelOutput(raw).takeUnless { looksDegenerate(it) }.orEmpty()
                    val elapsedMs = System.currentTimeMillis() - startMs
                    if (text.isBlank()) {
                        Log.w(TAG, "${spec.modelId} returned empty text after ${elapsedMs}ms (raw ${raw.length} chars)")
                        null
                    } else {
                        Log.w(TAG, "${spec.modelId} answered ${text.length} chars in ${elapsedMs}ms on $loadedBackendLabel")
                        text
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "LiteRT-LM inference failed for ${spec.modelId}", t)
                    null
                }
            }
        }

    @OptIn(InternalCoroutinesApi::class)
    private fun sendOnce(
        job: Job,
        engine: Engine,
        prompt: String,
        systemPrompt: String?,
        temperature: Double,
        maxOutputTokens: Int?,
        attempt: GenerationAttempt,
    ): String {
        val convConfig =
            buildConversationConfig(
                systemPrompt = systemPrompt,
                temperature = temperature,
                thinkingOff = attempt.thinkingOff,
                enableResponseFormat = attempt.format != null,
                maxOutputTokens = maxOutputTokens,
            )
        return engine.createConversation(convConfig).use { conversation ->
            // The native call blocks and ignores coroutine cancellation, so ask it to stop. The flag
            // keeps cancelProcess from ever running on a conversation that is already closed.
            val finished = AtomicBoolean(false)
            val handle: DisposableHandle =
                job.invokeOnCompletion(onCancelling = true) {
                    synchronized(finished) {
                        if (!finished.get()) runCatching { conversation.cancelProcess() }
                    }
                }
            try {
                // cancelProcess only stops work that has started, so a cancel that landed between
                // the loop's check and here would be lost; check again now that the handler is set.
                job.ensureActive()
                val text =
                    conversation
                        .sendMessage(
                            message = Message.user(prompt),
                            extraContext = thinkingExtraContext(attempt.thinkingOff),
                            maxOutputToken = maxOutputTokens,
                            thinkingConfig = thinkingConfigFor(attempt.thinkingOff),
                            responseFormat = attempt.format?.toResponseFormat(),
                        ).toString()
                job.ensureActive()
                text
            } catch (t: Throwable) {
                // A cancelled job surfaces as CancellationException, whatever the native call threw.
                job.ensureActive()
                throw t
            } finally {
                synchronized(finished) { finished.set(true) }
                handle.dispose()
            }
        }
    }

    fun generateStreaming(
        prompt: String,
        systemPrompt: String? = null,
        maxOutputTokens: Int? = null,
        temperature: Double = DEFAULT_TEMPERATURE,
    ): Flow<String> =
        channelFlow {
            if (prompt.isBlank()) return@channelFlow
            mutex.withLock {
                val resolved = resolveTargetModel() ?: return@withLock
                val (spec, file, config) = resolved
                try {
                    val engine = ensureEngineLocked(spec, file, config)
                    val thinkingOff = spec.disableThinkingTemplate
                    val convConfig = buildConversationConfig(systemPrompt, temperature, thinkingOff)
                    val stripFilter = StreamingThinkTagFilter()
                    engine.createConversation(convConfig).use { conversation ->
                        conversation
                            .sendMessageAsync(
                                message = Message.user(prompt),
                                extraContext = thinkingExtraContext(thinkingOff),
                                maxOutputToken = maxOutputTokens,
                                thinkingConfig = thinkingConfigFor(thinkingOff),
                            ).collect { chunk ->
                                val filtered = stripFilter.processChunk(chunk.toString())
                                if (filtered.isNotEmpty()) {
                                    send(filtered)
                                }
                            }
                        val remaining = stripFilter.flush()
                        if (remaining.isNotEmpty()) {
                            send(remaining)
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "LiteRT-LM streaming failed for ${spec.modelId}", t)
                }
            }
        }.flowOn(Dispatchers.IO)

    private suspend fun resolveTargetModel(): Triple<OnDeviceModelSpec, File, AppSettings.AiConfig.Type.OnDevice>? {
        val aiType =
            runCatching {
                settingsRepository.appSettings.first().aiConfig.type as? AppSettings.AiConfig.Type.OnDevice
            }.getOrNull() ?: AppSettings.AiConfig.Type.OnDevice()

        val requestedSpec = OnDeviceModelSpec.findById(aiType.model)
        val requestedFile = modelManager.installedModelFile(requestedSpec)
        if (requestedFile != null) {
            return Triple(requestedSpec, requestedFile, aiType)
        }
        val fallback = modelManager.firstInstalledModel() ?: return null
        return Triple(fallback.first, fallback.second, aiType)
    }

    private fun ensureEngineLocked(
        spec: OnDeviceModelSpec,
        file: File,
        config: AppSettings.AiConfig.Type.OnDevice,
    ): Engine {
        val maxNumTokens =
            minOf(
                config.contextLength.toInt().coerceAtLeast(512),
                spec.contextWindowTokens.toInt().coerceAtLeast(512),
            ).coerceIn(512, 4096)

        val backend = effectiveBackend(spec, file, config)
        val desiredKey =
            LoadedEngineKey(
                modelId = spec.modelId,
                filePath = file.absolutePath,
                backendId = backend.id,
                enableMtp = config.enableMtp && spec.multiTokenPrediction,
                maxNumTokens = maxNumTokens,
            )

        loadedEngine?.let { existing ->
            if (existing.isInitialized() && loadedKey == desiredKey) {
                return existing
            }
        }

        closeLoadedEngineLocked()

        val candidates = backendCandidates(backend)
        val errors = mutableListOf<String>()
        val cacheDir = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }.absolutePath

        for ((label, backend) in candidates) {
            _status.value = LiteRtRuntimeStatus.Loading(spec, label)
            val speculativeModes =
                if (desiredKey.enableMtp) {
                    listOf(SpeculativeDecodingMode.ADAPTIVE, SpeculativeDecodingMode.OFF)
                } else {
                    listOf(SpeculativeDecodingMode.OFF)
                }
            val tokenLimits = listOf<Int?>(maxNumTokens, null)

            for (specMode in speculativeModes) {
                for (tokenLimit in tokenLimits) {
                    val startMs = System.currentTimeMillis()
                    var engine: Engine? = null
                    try {
                        engine =
                            Engine(
                                EngineConfig(
                                    modelPath = file.absolutePath,
                                    backend = backend,
                                    maxNumTokens = tokenLimit,
                                    cacheDir = cacheDir,
                                    speculativeDecodingConfig = SpeculativeDecodingConfig(mode = specMode),
                                ),
                            )
                        engine.initialize()
                        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        loadedKey = desiredKey
                        loadedEngine = engine
                        loadedBackendLabel = label
                        Log.w(TAG, "Loaded ${spec.modelId} on $label in ${elapsedMs}ms")
                        _status.value =
                            LiteRtRuntimeStatus.Ready(
                                modelSpec = spec,
                                activeBackendLabel = label,
                                initTimeMs = elapsedMs,
                            )
                        return engine
                    } catch (t: Throwable) {
                        runCatching { if (engine?.isInitialized() == true) engine.close() }
                        val reason = t.localizedMessage ?: t.javaClass.simpleName
                        errors += "$label($specMode): $reason"
                        Log.w(TAG, "LiteRT-LM init attempt failed on $label ($specMode, maxTokens=$tokenLimit): $reason")
                    }
                }
            }
        }

        val combinedError = errors.firstOrNull() ?: "Failed to initialize LiteRT-LM engine."
        _status.value = LiteRtRuntimeStatus.Failed(spec, combinedError)
        throw IllegalStateException(combinedError)
    }

    private fun closeLoadedEngineLocked() {
        runCatching {
            loadedEngine?.let { engine ->
                if (engine.isInitialized()) {
                    engine.close()
                }
            }
        }
        loadedEngine = null
        loadedKey = null
        loadedBackendLabel = ""
        _status.value = LiteRtRuntimeStatus.Unloaded
    }

    private fun backendCandidates(requested: OnDeviceHardwareBackend): List<Pair<String, Backend>> {
        val cpuThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        val cpu = CPU_LABEL to Backend.CPU(threadCount = cpuThreads)
        val gpu = "GPU" to Backend.GPU()
        val npuDir = context.applicationInfo.nativeLibraryDir.orEmpty()
        val npu = "NPU" to Backend.NPU(nativeLibraryDir = npuDir)

        return when (requested) {
            OnDeviceHardwareBackend.Auto -> listOf(gpu, cpu)
            OnDeviceHardwareBackend.Gpu -> listOf(gpu, cpu)
            OnDeviceHardwareBackend.Npu -> listOf(npu, gpu, cpu)
            OnDeviceHardwareBackend.Cpu -> listOf(cpu)
        }
    }

    private fun buildConversationConfig(
        systemPrompt: String?,
        temperature: Double,
        thinkingOff: Boolean,
        enableResponseFormat: Boolean = false,
        maxOutputTokens: Int? = null,
    ): ConversationConfig =
        ConversationConfig(
            systemInstruction = systemPrompt?.takeIf { it.isNotBlank() }?.let { Contents.of(it) },
            samplerConfig =
                SamplerConfig(
                    topK = DEFAULT_TOP_K,
                    topP = DEFAULT_TOP_P,
                    temperature = temperature.coerceIn(0.0, 2.0),
                ),
            extraContext = thinkingExtraContext(thinkingOff),
            thinkingConfig = thinkingConfigFor(thinkingOff),
            enableResponseFormat = enableResponseFormat,
            maxOutputToken = maxOutputTokens,
        )

    private fun thinkingExtraContext(thinkingOff: Boolean): Map<String, Any> =
        if (thinkingOff) mapOf("enable_thinking" to false) else emptyMap()

    private fun thinkingConfigFor(thinkingOff: Boolean): ThinkingConfig? =
        if (thinkingOff) ThinkingConfig(enableThinking = false) else null

    companion object {
        private const val TAG = "LiteRtLmRuntime"
        private const val CPU_LABEL = "CPU"
        private const val BACKEND_PREFS = "litertlm_backend"
        private const val KEY_GPU_BROKEN = "gpu_broken_models"
        private const val DEFAULT_TOP_K = 40
        private const val DEFAULT_TOP_P = 0.95
        private const val DEFAULT_TEMPERATURE = 0.7

        internal fun sanitizeModelOutput(raw: String): String =
            raw
                .replace(THINK_BLOCK_REGEX, "")
                .replace("<think>", "")
                .replace("</think>", "")
                .trim()

        private val THINK_BLOCK_REGEX = Regex("""<think>[\s\S]*?</think>""")
    }
}

private class StreamingThinkTagFilter {
    private val buffer = StringBuilder()
    private var insideThink = false
    private var prefixResolved = false

    fun processChunk(chunk: String): String {
        if (chunk.isEmpty()) return ""
        if (prefixResolved && !insideThink) return chunk

        buffer.append(chunk)
        while (true) {
            val text = buffer.toString()
            if (!insideThink) {
                val trimmedStart = text.trimStart()
                if (trimmedStart.startsWith("<think>")) {
                    insideThink = true
                    prefixResolved = true
                    val startIdx = text.indexOf("<think>")
                    buffer.delete(0, startIdx + "<think>".length)
                    continue
                }
                if (trimmedStart.length < "<think>".length && "<think>".startsWith(trimmedStart)) {
                    // Wait for a few more characters before deciding whether response starts with <think>.
                    return ""
                }
                prefixResolved = true
                buffer.clear()
                return text
            } else {
                val endIdx = text.indexOf("</think>")
                if (endIdx < 0) {
                    return ""
                }
                insideThink = false
                buffer.delete(0, endIdx + "</think>".length)
                val remainder = buffer.toString().trimStart('\n', '\r')
                buffer.clear()
                return remainder
            }
        }
    }

    fun flush(): String {
        if (insideThink) {
            buffer.clear()
            return ""
        }
        val leftover = buffer.toString()
        buffer.clear()
        return leftover
    }
}

/** One way of asking the model: with or without its thinking step, and with or without a format. */
internal data class GenerationAttempt(
    val thinkingOff: Boolean,
    val format: StructuredFormat?,
)

private fun StructuredFormat.toResponseFormat(): ResponseFormat =
    when (this) {
        is StructuredFormat.JsonSchema -> ResponseFormat.json(schema)
        is StructuredFormat.Pattern -> ResponseFormat.regex(regex)
    }

/**
 * The ways to ask, best first. A format is dropped on retry, because constrained decoding is not
 * offered on every backend (NPU, some GPUs); then the thinking switch is dropped, for a model whose
 * chat template rejects it. Each later attempt only removes a request, never adds one.
 */
internal fun generationAttempts(
    thinkingOff: Boolean,
    modelAlwaysThinkingOff: Boolean,
    format: StructuredFormat?,
): List<GenerationAttempt> =
    buildList {
        add(GenerationAttempt(thinkingOff, format))
        if (format != null) add(GenerationAttempt(thinkingOff, null))
        if (thinkingOff && !modelAlwaysThinkingOff) add(GenerationAttempt(thinkingOff = false, format = null))
    }

/**
 * True for the garbage a model writes on a GPU that can't run its file ("!!!!!!", "0055555…"): a
 * long answer made of at most three different characters, or one character repeated 12+ times.
 * Short answers are never judged.
 */
internal fun looksDegenerate(text: String): Boolean {
    val chars = text.filterNot { it.isWhitespace() }
    if (chars.length < 16) return false
    if (chars.toSet().size <= 3) return true
    var run = 1
    for (i in 1 until chars.length) {
        run = if (chars[i] == chars[i - 1]) run + 1 else 1
        if (run >= 12) return true
    }
    return false
}
