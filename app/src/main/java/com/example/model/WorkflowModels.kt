package com.example.model

import android.graphics.Bitmap

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

enum class NodeCategory(val label: String, val sortOrder: Int) {
    MODEL("Model", 0),
    LORA("LoRA", 1),
    PROMPT("Prompt", 2),
    LATENT("Canvas", 3),
    SAMPLER("Sampler", 4),
    VAE("VAE", 5),
    OUTPUT("Output", 6),
    UTILITY("Node", 7)
}

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    PNG("png", "image/png", "PNG (Lossless)"),
    JPEG("jpg", "image/jpeg", "JPEG (95%)"),
    WEBP("webp", "image/webp", "WebP (92%)")
}

sealed class NodeInputValue {
    data class StringVal(val value: String) : NodeInputValue()
    data class IntVal(val value: Long) : NodeInputValue()
    data class FloatVal(val value: Double) : NodeInputValue()
    data class BoolVal(val value: Boolean) : NodeInputValue()
    data class LinkVal(val fromNodeId: String, val outputIndex: Int) : NodeInputValue()

    fun asDisplayString(): String = when (this) {
        is StringVal -> value
        is IntVal -> value.toString()
        is FloatVal -> if (value % 1.0 == 0.0) value.toInt().toString() else String.format("%.2f", value)
        is BoolVal -> if (value) "Enabled" else "Disabled"
        is LinkVal -> "#${fromNodeId} [${outputIndex}]"
    }
}

data class WorkflowNode(
    val id: String,
    val classType: String,
    val title: String,
    val category: NodeCategory,
    val gridX: Float,
    val gridY: Float,
    val inputs: Map<String, NodeInputValue>
) {
    fun stringInput(key: String, default: String = ""): String =
        (inputs[key] as? NodeInputValue.StringVal)?.value ?: default

    fun intInput(key: String, default: Long = 0L): Long =
        (inputs[key] as? NodeInputValue.IntVal)?.value ?: default

    fun floatInput(key: String, default: Double = 0.0): Double =
        (inputs[key] as? NodeInputValue.FloatVal)?.value ?: default

    fun boolInput(key: String, default: Boolean = false): Boolean =
        (inputs[key] as? NodeInputValue.BoolVal)?.value ?: default
}

data class NodeConnection(
    val fromNodeId: String,
    val fromSlotIndex: Int,
    val toNodeId: String,
    val toInputName: String,
    val slotType: String
)

data class WorkflowDocument(
    val id: String,
    val name: String,
    val description: String,
    val nodes: List<WorkflowNode>,
    val connections: List<NodeConnection>,
    val updatedAt: Long = System.currentTimeMillis()
)

data class ServerModelCatalog(
    val checkpoints: List<String> = emptyList(),
    val loras: List<String> = emptyList(),
    val vaes: List<String> = emptyList(),
    val samplers: List<String> = defaultSamplers,
    val schedulers: List<String> = defaultSchedulers,
    val upscalers: List<String> = emptyList(),
    val nodeInputOptions: Map<String, Map<String, List<String>>> = emptyMap(),
    val totalNodeTypes: Int = 0
) {
    fun optionsFor(classType: String, inputName: String): List<String> {
        val exact = nodeInputOptions[classType]?.get(inputName)
        if (!exact.isNullOrEmpty()) return exact
        return when (inputName) {
            "ckpt_name" -> checkpoints
            "lora_name" -> loras
            "vae_name" -> vaes
            "sampler_name" -> samplers
            "scheduler" -> schedulers
            "upscale_method" -> listOf("nearest-exact", "bilinear", "area", "bicubic", "bislerp")
            "crop" -> listOf("disabled", "center")
            else -> emptyList()
        }
    }

    companion object {
        val defaultSamplers = listOf(
            "euler", "euler_ancestral", "dpmpp_2m", "dpmpp_2m_sde",
            "dpmpp_sde", "dpmpp_3m_sde", "heun", "uni_pc", "ddim"
        )
        val defaultSchedulers = listOf(
            "normal", "karras", "exponential", "sgm_uniform", "simple", "ddim_uniform", "beta"
        )
    }
}

data class SystemStats(
    val os: String = "",
    val comfyVersion: String = "",
    val pytorchVersion: String = "",
    val gpuName: String = "",
    val vramTotalBytes: Long = 0L,
    val vramFreeBytes: Long = 0L,
    val ramTotalBytes: Long = 0L,
    val ramFreeBytes: Long = 0L
) {
    val vramUsedFraction: Float
        get() = if (vramTotalBytes > 0L) {
            ((vramTotalBytes - vramFreeBytes).coerceAtLeast(0L).toFloat() / vramTotalBytes.toFloat())
                .coerceIn(0f, 1f)
        } else 0f

    val vramSummary: String
        get() = if (vramTotalBytes > 0L) {
            val usedGb = (vramTotalBytes - vramFreeBytes).coerceAtLeast(0L) / 1_073_741_824.0
            val totalGb = vramTotalBytes / 1_073_741_824.0
            String.format("%.1f / %.1f GB VRAM", usedGb, totalGb)
        } else "VRAM telemetry unavailable"
}

data class ComfyImageRef(
    val filename: String,
    val subfolder: String = "",
    val type: String = "output",
    val nodeId: String = "",
    val promptId: String = ""
)

data class RemoteHistoryEntry(
    val promptId: String,
    val images: List<ComfyImageRef>,
    val positivePrompt: String,
    val negativePrompt: String,
    val checkpointName: String,
    val seed: Long,
    val steps: Int,
    val cfg: Double,
    val samplerName: String,
    val width: Int,
    val height: Int
)

data class ExecutionState(
    val isRunning: Boolean = false,
    val promptId: String? = null,
    val activeNodeId: String? = null,
    val activeNodeTitle: String? = null,
    val step: Int = 0,
    val maxSteps: Int = 0,
    val queueRemaining: Int = 0,
    val cachedNodeIds: Set<String> = emptySet(),
    val errorMessage: String? = null,
    val livePreviewBitmap: Bitmap? = null,
    val liveFrameCount: Int = 0,
    val latestOutputImages: List<ComfyImageRef> = emptyList(),
    val statusHeadline: String = "Idle — Ready to queue"
) {
    val progressFraction: Float
        get() = if (maxSteps > 0) (step.toFloat() / maxSteps.toFloat()).coerceIn(0f, 1f) else 0f

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}
