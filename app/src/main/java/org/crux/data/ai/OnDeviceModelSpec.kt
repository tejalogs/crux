package org.crux.data.ai

/**
 * Hardware accelerator options for on-device model execution.
 */
public enum class OnDeviceHardwareBackend(
    public val id: String,
    public val label: String,
) {
    Auto("auto", "Auto (GPU / NPU Accelerated)"),
    Gpu("gpu", "GPU (OpenCL / Vulkan)"),
    Npu("npu", "NPU / APU (Neural Processing Unit)"),
    Cpu("cpu", "CPU (Multi-Threaded Vector SIMD)"),
    ;

    public companion object {
        public fun fromId(id: String): OnDeviceHardwareBackend = entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: Auto
    }
}

/**
 * Model specification for open-weights `.litertlm` on-device inference models.
 */
public data class OnDeviceModelSpec(
    val modelId: String = "qwen3-0.6b",
    val displayName: String = "Qwen 3 Compact (0.6B)",
    val parameterCount: String = "0.6B",
    val memoryFootprintMb: Int = 650,
    val containerFormat: String = ".litertlm",
    val multiTokenPrediction: Boolean = false,
    val mtpSpeedupMultiplier: Float = 1.0f,
    val contextWindowTokens: Long = 4096L,
    val zeroEgressGuaranteed: Boolean = true,
    val embeddingDimension: Int = 768,
    val fileName: String = "Qwen3-0.6B.litertlm",
    val downloadUrl: String =
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/8d42ab5f1db14cad987fac57aeb17d070f9e180d/Qwen3-0.6B.litertlm?download=true",
    val downloadSizeBytes: Long = 613_722_264L,
    val sha256: String = "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108",
    val licenseName: String = "Apache-2.0",
    val summaryDescription: String =
        "Fastest. Quick Smart Reply drafts and TL;DR summaries (~585 MB)",
    val disableThinkingTemplate: Boolean = true,
    /** Loads on CPU even when GPU is chosen: this file writes garbage on common phone GPUs. */
    val cpuOnly: Boolean = false,
) {
    public fun formattedDownloadSize(): String = formatModelBytes(downloadSizeBytes)

    public companion object {
        public val Qwen3Compact: OnDeviceModelSpec = OnDeviceModelSpec()
        public val Qwen25Instruct: OnDeviceModelSpec =
            OnDeviceModelSpec(
                modelId = "qwen2.5-1.5b",
                displayName = "Qwen 2.5 Instruct (1.5B)",
                parameterCount = "1.5B",
                memoryFootprintMb = 1600,
                fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
                downloadUrl =
                    "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm?download=true",
                downloadSizeBytes = 1_597_922_856L,
                sha256 = "c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e",
                summaryDescription =
                    "Recommended. Natural Smart Reply wording, translation and chat (~1.5 GB)",
                disableThinkingTemplate = false,
            )

        /** Smart Reply's best wording at about 10 s a reply on a mid-range phone (measured Dec 2026). */
        public val Default: OnDeviceModelSpec get() = Qwen25Instruct

        public val SupportedModels: List<OnDeviceModelSpec> =
            listOf(Qwen25Instruct, Qwen3Compact)

        /** Files of models Crux no longer offers (Gemma 4 E2B/E4B were too slow on phones); removed on start. */
        public val RetiredModelFileNames: List<String> =
            listOf("gemma-4-E2B-it.litertlm", "gemma-4-E4B-it.litertlm")

        public fun findById(id: String): OnDeviceModelSpec {
            val normalized = id.trim()
            return SupportedModels.firstOrNull {
                it.modelId.equals(normalized, ignoreCase = true) ||
                    it.displayName.equals(normalized, ignoreCase = true)
            } ?: Default
        }

        public fun formatModelBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val mib = bytes.toDouble() / (1024.0 * 1024.0)
            return if (mib >= 1024.0) {
                val gibTenths = ((mib / 1024.0) * 100.0 + 0.5).toLong()
                val whole = gibTenths / 100L
                val frac = (gibTenths % 100L).toString().padStart(2, '0')
                "$whole.$frac GB"
            } else {
                val wholeMb = (mib + 0.5).toLong().coerceAtLeast(1L)
                "$wholeMb MB"
            }
        }
    }
}
