package com.example.network

import com.example.model.ComfyImageRef
import com.example.model.RemoteHistoryEntry
import com.example.model.ServerModelCatalog
import com.example.model.SystemStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class QueuePromptResponse(
    val promptId: String,
    val queueNumber: Int,
    val nodeErrorSummary: String? = null
)

class ComfyApiClient(
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().removeSuffix("/")
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    fun buildWebSocketUrl(baseUrl: String, clientId: String): String {
        val normalized = normalizeBaseUrl(baseUrl)
        val wsBase = when {
            normalized.startsWith("https://", ignoreCase = true) ->
                "wss://" + normalized.removePrefix("https://").removePrefix("HTTPS://")
            normalized.startsWith("http://", ignoreCase = true) ->
                "ws://" + normalized.removePrefix("http://").removePrefix("HTTP://")
            else -> "ws://$normalized"
        }
        return "$wsBase/ws?clientId=${URLEncoder.encode(clientId, "UTF-8")}"
    }

    fun buildViewUrl(baseUrl: String, imageRef: ComfyImageRef): String {
        val normalized = normalizeBaseUrl(baseUrl)
        val fileEnc = URLEncoder.encode(imageRef.filename, "UTF-8")
        val subEnc = URLEncoder.encode(imageRef.subfolder, "UTF-8")
        val typeEnc = URLEncoder.encode(imageRef.type.ifBlank { "output" }, "UTF-8")
        return "$normalized/view?filename=$fileEnc&subfolder=$subEnc&type=$typeEnc"
    }

    private fun Request.Builder.applyAuth(authHeader: String): Request.Builder {
        val clean = authHeader.trim()
        if (clean.isNotEmpty()) {
            val value = if (clean.startsWith("Bearer ", true) || clean.startsWith("Basic ", true)) {
                clean
            } else {
                "Bearer $clean"
            }
            header("Authorization", value)
        }
        return this
    }

    suspend fun fetchSystemStats(baseUrl: String, authHeader: String = ""): Result<SystemStats> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${normalizeBaseUrl(baseUrl)}/system_stats"
                val request = Request.Builder().url(url).applyAuth(authHeader).get().build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Server returned HTTP ${response.code}")
                    }
                    val body = response.body?.string().orEmpty()
                    val root = JSONObject(body)
                    val sys = root.optJSONObject("system") ?: JSONObject()
                    val devices = root.optJSONArray("devices") ?: JSONArray()
                    val primaryGpu = if (devices.length() > 0) devices.optJSONObject(0) else null
                    SystemStats(
                        os = sys.optString("os", ""),
                        comfyVersion = sys.optString("comfyui_version", ""),
                        pytorchVersion = sys.optString("pytorch_version", ""),
                        gpuName = primaryGpu?.optString("name", "") ?: "",
                        vramTotalBytes = primaryGpu?.optLong("vram_total", 0L) ?: 0L,
                        vramFreeBytes = primaryGpu?.optLong("vram_free", 0L) ?: 0L,
                        ramTotalBytes = sys.optLong("ram_total", 0L),
                        ramFreeBytes = sys.optLong("ram_free", 0L)
                    )
                }
            }
        }

    suspend fun fetchObjectInfo(baseUrl: String, authHeader: String = ""): Result<ServerModelCatalog> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${normalizeBaseUrl(baseUrl)}/object_info"
                val request = Request.Builder().url(url).applyAuth(authHeader).get().build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Failed to fetch /object_info (HTTP ${response.code})")
                    }
                    val body = response.body?.string().orEmpty()
                    parseObjectInfo(JSONObject(body))
                }
            }
        }

    private fun parseObjectInfo(root: JSONObject): ServerModelCatalog {
        val nodeOptions = mutableMapOf<String, Map<String, List<String>>>()
        val nodeNames = root.keys().asSequence().toList()

        for (nodeName in nodeNames) {
            val nodeDef = root.optJSONObject(nodeName) ?: continue
            val inputObj = nodeDef.optJSONObject("input") ?: continue
            val required = inputObj.optJSONObject("required")
            val optional = inputObj.optJSONObject("optional")
            val fieldMap = mutableMapOf<String, List<String>>()

            listOfNotNull(required, optional).forEach { section ->
                section.keys().asSequence().forEach { inputKey ->
                    val spec = section.optJSONArray(inputKey)
                    val firstItem = spec?.opt(0)
                    if (firstItem is JSONArray) {
                        val options = buildList {
                            for (i in 0 until firstItem.length()) {
                                val entry = firstItem.optString(i, "")
                                if (entry.isNotEmpty()) add(entry)
                            }
                        }
                        if (options.isNotEmpty()) {
                            fieldMap[inputKey] = options
                        }
                    }
                }
            }

            if (fieldMap.isNotEmpty()) {
                nodeOptions[nodeName] = fieldMap
            }
        }

        val checkpoints = nodeOptions["CheckpointLoaderSimple"]?.get("ckpt_name")
            ?: nodeOptions["CheckpointLoader"]?.get("ckpt_name")
            ?: emptyList()
        val loras = nodeOptions["LoraLoader"]?.get("lora_name")
            ?: nodeOptions["LoraLoaderModelOnly"]?.get("lora_name")
            ?: emptyList()
        val vaes = nodeOptions["VAELoader"]?.get("vae_name") ?: emptyList()
        val samplers = nodeOptions["KSampler"]?.get("sampler_name")
            ?.ifEmpty { ServerModelCatalog.defaultSamplers }
            ?: ServerModelCatalog.defaultSamplers
        val schedulers = nodeOptions["KSampler"]?.get("scheduler")
            ?.ifEmpty { ServerModelCatalog.defaultSchedulers }
            ?: ServerModelCatalog.defaultSchedulers
        val upscalers = nodeOptions["UpscaleModelLoader"]?.get("model_name") ?: emptyList()

        return ServerModelCatalog(
            checkpoints = checkpoints,
            loras = loras,
            vaes = vaes,
            samplers = samplers,
            schedulers = schedulers,
            upscalers = upscalers,
            nodeInputOptions = nodeOptions,
            totalNodeTypes = nodeNames.size
        )
    }

    suspend fun queuePrompt(
        baseUrl: String,
        authHeader: String,
        promptGraph: JSONObject,
        clientId: String
    ): Result<QueuePromptResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("prompt", promptGraph)
                put("client_id", clientId)
            }
            val url = "${normalizeBaseUrl(baseUrl)}/prompt"
            val request = Request.Builder()
                .url(url)
                .applyAuth(authHeader)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = runCatching {
                        val errJson = JSONObject(text)
                        errJson.optJSONObject("error")?.optString("message")
                            ?: errJson.optString("error")
                            ?: "HTTP ${response.code}"
                    }.getOrDefault("HTTP ${response.code}: $text")
                    throw IOException(errMsg)
                }
                val json = JSONObject(text)
                val promptId = json.optString("prompt_id", "")
                val number = json.optInt("number", 0)
                val nodeErrors = json.optJSONObject("node_errors")
                val errSummary = if (nodeErrors != null && nodeErrors.length() > 0) {
                    "Node validation warning on ${nodeErrors.length()} node(s)"
                } else null
                QueuePromptResponse(promptId, number, errSummary)
            }
        }
    }

    suspend fun interrupt(baseUrl: String, authHeader: String = ""): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${normalizeBaseUrl(baseUrl)}/interrupt"
                val request = Request.Builder()
                    .url(url)
                    .applyAuth(authHeader)
                    .post("{}".toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Interrupt failed (HTTP ${response.code})")
                    }
                }
            }
        }

    suspend fun clearQueue(baseUrl: String, authHeader: String = ""): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${normalizeBaseUrl(baseUrl)}/queue"
                val request = Request.Builder()
                    .url(url)
                    .applyAuth(authHeader)
                    .post("""{"clear":true}""".toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Clear queue failed (HTTP ${response.code})")
                    }
                }
            }
        }

    suspend fun fetchHistory(
        baseUrl: String,
        authHeader: String = "",
        promptId: String? = null
    ): Result<List<RemoteHistoryEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val suffix = if (promptId.isNullOrBlank()) "/history?max_items=60" else "/history/$promptId"
            val url = "${normalizeBaseUrl(baseUrl)}$suffix"
            val request = Request.Builder().url(url).applyAuth(authHeader).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("History fetch failed (HTTP ${response.code})")
                }
                val body = response.body?.string().orEmpty()
                parseHistoryJson(JSONObject(body))
            }
        }
    }

    private fun parseHistoryJson(root: JSONObject): List<RemoteHistoryEntry> {
        val entries = mutableListOf<RemoteHistoryEntry>()
        val ids = root.keys().asSequence().toList()
        for (pId in ids) {
            val record = root.optJSONObject(pId) ?: continue
            val outputs = record.optJSONObject("outputs") ?: continue
            val images = mutableListOf<ComfyImageRef>()

            outputs.keys().asSequence().forEach { nodeId ->
                val nodeOut = outputs.optJSONObject(nodeId) ?: return@forEach
                val imgsArr = nodeOut.optJSONArray("images") ?: return@forEach
                for (i in 0 until imgsArr.length()) {
                    val imgObj = imgsArr.optJSONObject(i) ?: continue
                    val fname = imgObj.optString("filename", "")
                    if (fname.isNotEmpty()) {
                        images += ComfyImageRef(
                            filename = fname,
                            subfolder = imgObj.optString("subfolder", ""),
                            type = imgObj.optString("type", "output"),
                            nodeId = nodeId,
                            promptId = pId
                        )
                    }
                }
            }

            if (images.isEmpty()) continue

            // Extract prompt parameters from record.prompt[2]
            val promptTuple = record.optJSONArray("prompt")
            val promptGraph = promptTuple?.optJSONObject(2)
            val meta = extractPromptMetadata(promptGraph)

            entries += RemoteHistoryEntry(
                promptId = pId,
                images = images,
                positivePrompt = meta.positivePrompt,
                negativePrompt = meta.negativePrompt,
                checkpointName = meta.checkpointName,
                seed = meta.seed,
                steps = meta.steps,
                cfg = meta.cfg,
                samplerName = meta.samplerName,
                width = meta.width,
                height = meta.height
            )
        }
        return entries
    }

    private data class ExtractedMeta(
        val positivePrompt: String = "",
        val negativePrompt: String = "",
        val checkpointName: String = "",
        val seed: Long = 0L,
        val steps: Int = 20,
        val cfg: Double = 7.0,
        val samplerName: String = "",
        val width: Int = 1024,
        val height: Int = 1024
    )

    private fun extractPromptMetadata(graph: JSONObject?): ExtractedMeta {
        if (graph == null) return ExtractedMeta()
        var ckpt = ""
        var pos = ""
        var neg = ""
        var seed = 0L
        var steps = 20
        var cfg = 7.0
        var sampler = ""
        var width = 1024
        var height = 1024
        val clipTexts = mutableListOf<Pair<String, String>>()

        graph.keys().asSequence().forEach { nodeId ->
            val node = graph.optJSONObject(nodeId) ?: return@forEach
            val type = node.optString("class_type", "")
            val inputs = node.optJSONObject("inputs") ?: return@forEach
            val title = node.optJSONObject("_meta")?.optString("title", "").orEmpty()

            when {
                type.contains("CheckpointLoader", true) -> {
                    ckpt = inputs.optString("ckpt_name", ckpt)
                }
                type.contains("KSampler", true) -> {
                    seed = inputs.optLong("seed", seed)
                    steps = inputs.optInt("steps", steps)
                    cfg = inputs.optDouble("cfg", cfg)
                    sampler = inputs.optString("sampler_name", sampler)
                }
                type.contains("EmptyLatent", true) -> {
                    width = inputs.optInt("width", width)
                    height = inputs.optInt("height", height)
                }
                type.contains("CLIPTextEncode", true) -> {
                    val txt = inputs.optString("text", "")
                    if (txt.isNotEmpty()) {
                        clipTexts += title to txt
                    }
                }
            }
        }

        clipTexts.forEach { (title, txt) ->
            if (title.contains("neg", true)) {
                neg = txt
            } else if (pos.isEmpty()) {
                pos = txt
            } else if (neg.isEmpty()) {
                neg = txt
            }
        }

        return ExtractedMeta(pos, neg, ckpt, seed, steps, cfg, sampler, width, height)
    }

    suspend fun downloadImageBytes(
        baseUrl: String,
        authHeader: String,
        imageRef: ComfyImageRef
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildViewUrl(baseUrl, imageRef)
            val request = Request.Builder().url(url).applyAuth(authHeader).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Failed to download image (HTTP ${response.code})")
                }
                response.body?.bytes() ?: throw IOException("Empty image response")
            }
        }
    }
}
