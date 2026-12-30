package com.example.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.model.ComfyImageRef
import com.example.model.ConnectionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

sealed class ComfyWsEvent {
    data class StatusUpdate(val queueRemaining: Int) : ComfyWsEvent()
    data class ExecutionStart(val promptId: String) : ComfyWsEvent()
    data class ExecutionCached(val promptId: String, val cachedNodeIds: Set<String>) : ComfyWsEvent()
    data class ExecutingNode(val promptId: String?, val nodeId: String?) : ComfyWsEvent()
    data class Progress(
        val value: Int,
        val max: Int,
        val promptId: String?,
        val nodeId: String?
    ) : ComfyWsEvent()
    data class NodeExecuted(
        val promptId: String,
        val nodeId: String,
        val images: List<ComfyImageRef>
    ) : ComfyWsEvent()
    data class ExecutionError(
        val promptId: String,
        val nodeId: String,
        val nodeType: String,
        val message: String
    ) : ComfyWsEvent()
    data class ExecutionInterrupted(val promptId: String, val nodeId: String) : ComfyWsEvent()
    data class PreviewFrame(val bitmap: Bitmap) : ComfyWsEvent()
    data class SocketError(val message: String) : ComfyWsEvent()
}

class ComfyWebSocketClient(
    private val apiClient: ComfyApiClient
) {
    val clientId: String = "comfydeck-${UUID.randomUUID().toString().take(12)}"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var currentBaseUrl: String = ""
    private var currentAuthHeader: String = ""
    private var manualDisconnect: Boolean = true
    private var reconnectAttempts: Int = 0

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _events = MutableSharedFlow<ComfyWsEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<ComfyWsEvent> = _events.asSharedFlow()

    fun connect(baseUrl: String, authHeader: String = "") {
        val normalized = apiClient.normalizeBaseUrl(baseUrl)
        if (normalized.isBlank()) {
            _connectionStatus.value = ConnectionStatus.ERROR
            scope.launch { _events.emit(ComfyWsEvent.SocketError("Please enter a valid ComfyUI server URL.")) }
            return
        }

        currentBaseUrl = normalized
        currentAuthHeader = authHeader
        manualDisconnect = false
        reconnectAttempts = 0
        reconnectJob?.cancel()
        openSocket(isReconnect = false)
    }

    fun disconnect() {
        manualDisconnect = true
        reconnectJob?.cancel()
        webSocket?.close(1000, "User disconnected")
        webSocket = null
        _connectionStatus.value = ConnectionStatus.DISCONNECTED
    }

    private fun openSocket(isReconnect: Boolean) {
        webSocket?.cancel()
        webSocket = null

        _connectionStatus.value = if (isReconnect) {
            ConnectionStatus.RECONNECTING
        } else {
            ConnectionStatus.CONNECTING
        }

        val wsUrl = apiClient.buildWebSocketUrl(currentBaseUrl, clientId)
        val requestBuilder = Request.Builder().url(wsUrl)
        val cleanAuth = currentAuthHeader.trim()
        if (cleanAuth.isNotEmpty()) {
            val headerVal = if (cleanAuth.startsWith("Bearer ", true) || cleanAuth.startsWith("Basic ", true)) {
                cleanAuth
            } else {
                "Bearer $cleanAuth"
            }
            requestBuilder.header("Authorization", headerVal)
        }

        val okHttp: OkHttpClient = apiClient.httpClient
        webSocket = okHttp.newWebSocket(requestBuilder.build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempts = 0
                _connectionStatus.value = ConnectionStatus.CONNECTED
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleTextFrame(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleBinaryPreviewFrame(bytes.toByteArray())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!manualDisconnect) {
                    scheduleReconnect()
                } else {
                    _connectionStatus.value = ConnectionStatus.DISCONNECTED
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val errMsg = t.message ?: response?.message ?: "WebSocket connection failed"
                scope.launch { _events.emit(ComfyWsEvent.SocketError(errMsg)) }
                if (!manualDisconnect) {
                    scheduleReconnect()
                } else {
                    _connectionStatus.value = ConnectionStatus.ERROR
                }
            }
        })
    }

    private fun scheduleReconnect() {
        if (manualDisconnect || currentBaseUrl.isBlank()) return
        reconnectJob?.cancel()
        reconnectAttempts++
        if (reconnectAttempts > 6) {
            _connectionStatus.value = ConnectionStatus.ERROR
            return
        }
        _connectionStatus.value = ConnectionStatus.RECONNECTING
        val backoffMs = (1500L * reconnectAttempts).coerceAtMost(10_000L)
        reconnectJob = scope.launch {
            delay(backoffMs)
            if (!manualDisconnect) {
                openSocket(isReconnect = true)
            }
        }
    }

    private fun handleTextFrame(text: String) {
        scope.launch(Dispatchers.Default) {
            runCatching {
                val root = JSONObject(text)
                val type = root.optString("type", "")
                val data = root.optJSONObject("data") ?: JSONObject()

                when (type) {
                    "status" -> {
                        val remaining = data.optJSONObject("status")
                            ?.optJSONObject("exec_info")
                            ?.optInt("queue_remaining", 0) ?: 0
                        _events.emit(ComfyWsEvent.StatusUpdate(remaining))
                    }
                    "execution_start" -> {
                        val promptId = data.optString("prompt_id", "")
                        _events.emit(ComfyWsEvent.ExecutionStart(promptId))
                    }
                    "execution_cached" -> {
                        val promptId = data.optString("prompt_id", "")
                        val nodesArr = data.optJSONArray("nodes")
                        val cached = buildSet {
                            if (nodesArr != null) {
                                for (i in 0 until nodesArr.length()) {
                                    add(nodesArr.optString(i))
                                }
                            }
                        }
                        _events.emit(ComfyWsEvent.ExecutionCached(promptId, cached))
                    }
                    "executing" -> {
                        val promptId = data.optString("prompt_id", "").ifBlank { null }
                        val nodeId = if (data.isNull("node")) null else data.optString("node", "").ifBlank { null }
                        _events.emit(ComfyWsEvent.ExecutingNode(promptId, nodeId))
                    }
                    "progress" -> {
                        val value = data.optInt("value", 0)
                        val max = data.optInt("max", 0)
                        val promptId = data.optString("prompt_id", "").ifBlank { null }
                        val nodeId = data.optString("node", "").ifBlank { null }
                        _events.emit(ComfyWsEvent.Progress(value, max, promptId, nodeId))
                    }
                    "executed" -> {
                        val promptId = data.optString("prompt_id", "")
                        val nodeId = data.optString("node", "")
                        val output = data.optJSONObject("output")
                        val imagesArr = output?.optJSONArray("images")
                        val images = buildList {
                            if (imagesArr != null) {
                                for (i in 0 until imagesArr.length()) {
                                    val obj = imagesArr.optJSONObject(i) ?: continue
                                    val filename = obj.optString("filename", "")
                                    if (filename.isNotEmpty()) {
                                        add(
                                            ComfyImageRef(
                                                filename = filename,
                                                subfolder = obj.optString("subfolder", ""),
                                                type = obj.optString("type", "output"),
                                                nodeId = nodeId,
                                                promptId = promptId
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        _events.emit(ComfyWsEvent.NodeExecuted(promptId, nodeId, images))
                    }
                    "execution_error" -> {
                        _events.emit(
                            ComfyWsEvent.ExecutionError(
                                promptId = data.optString("prompt_id", ""),
                                nodeId = data.optString("node_id", ""),
                                nodeType = data.optString("node_type", ""),
                                message = data.optString("exception_message", "Execution error")
                            )
                        )
                    }
                    "execution_interrupted" -> {
                        _events.emit(
                            ComfyWsEvent.ExecutionInterrupted(
                                promptId = data.optString("prompt_id", ""),
                                nodeId = data.optString("node_id", "")
                            )
                        )
                    }
                }
            }
        }
    }

    /**
     * ComfyUI sends binary preview frames with an 8-byte big-endian header:
     *   bytes 0..3: event type (1 = PREVIEW_IMAGE)
     *   bytes 4..7: format (1 = JPEG, 2 = PNG)
     *   bytes 8..N: encoded image bytes
     * We also fall back to locating JPEG (FF D8) or PNG (89 50 4E 47) magic headers
     * so custom preview nodes or alternate header offsets decode reliably.
     */
    private fun handleBinaryPreviewFrame(rawBytes: ByteArray) {
        if (rawBytes.size <= 8) return
        scope.launch(Dispatchers.Default) {
            runCatching {
                val offset = detectImageOffset(rawBytes)
                if (offset >= 0 && offset < rawBytes.size) {
                    val bitmap = BitmapFactory.decodeByteArray(
                        rawBytes,
                        offset,
                        rawBytes.size - offset
                    )
                    if (bitmap != null) {
                        _events.emit(ComfyWsEvent.PreviewFrame(bitmap))
                    }
                }
            }
        }
    }

    private fun detectImageOffset(bytes: ByteArray): Int {
        // Standard 8-byte ComfyUI PREVIEW_IMAGE header
        if (bytes.size > 12) {
            val headerBuf = ByteBuffer.wrap(bytes, 0, 8).order(ByteOrder.BIG_ENDIAN)
            val eventType = headerBuf.int
            val imageFormat = headerBuf.int
            if (eventType == 1 && (imageFormat == 1 || imageFormat == 2)) {
                return 8
            }
        }
        // Check common offsets for JPEG or PNG magic bytes
        for (candidate in intArrayOf(8, 4, 0)) {
            if (isImageMagicAt(bytes, candidate)) return candidate
        }
        return -1
    }

    private fun isImageMagicAt(bytes: ByteArray, offset: Int): Boolean {
        if (offset + 4 > bytes.size) return false
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        val b2 = bytes[offset + 2].toInt() and 0xFF
        val b3 = bytes[offset + 3].toInt() and 0xFF
        val isJpeg = b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF
        val isPng = b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47
        return isJpeg || isPng
    }
}
