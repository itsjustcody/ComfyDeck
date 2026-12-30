package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferences
import com.example.data.ComfyDeckDatabase
import com.example.data.ComfyDeckRepository
import com.example.data.HistoryImageEntity
import com.example.data.ImageExporter
import com.example.data.PromptTemplateEntity
import com.example.data.SavedWorkflowEntity
import com.example.data.ServerProfileEntity
import com.example.data.UserSettings
import com.example.model.ComfyImageRef
import com.example.model.ConnectionStatus
import com.example.model.ExecutionState
import com.example.model.ExportFormat
import com.example.model.NodeInputValue
import com.example.model.ServerModelCatalog
import com.example.model.StarterWorkflows
import com.example.model.SystemStats
import com.example.model.WorkflowDocument
import com.example.model.WorkflowParser
import com.example.network.ComfyApiClient
import com.example.network.ComfyWebSocketClient
import com.example.network.ComfyWsEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class MainTab(val route: String) {
    STUDIO("studio"),
    GRAPH("graph"),
    HISTORY("history"),
    TEMPLATES("templates")
}

data class ComfyDeckUiState(
    val selectedTab: MainTab = MainTab.STUDIO,
    val settings: UserSettings = UserSettings(),
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val connectionError: String? = null,
    val systemStats: SystemStats? = null,
    val modelCatalog: ServerModelCatalog = ServerModelCatalog(),
    val activeWorkflow: WorkflowDocument = StarterWorkflows.sdxlTextToImage(),
    val savedWorkflows: List<SavedWorkflowEntity> = emptyList(),
    val executionState: ExecutionState = ExecutionState(),
    val historyImages: List<HistoryImageEntity> = emptyList(),
    val promptTemplates: List<PromptTemplateEntity> = emptyList(),
    val serverProfiles: List<ServerProfileEntity> = emptyList(),
    val isSyncingServer: Boolean = false,
    val isSyncingHistory: Boolean = false,
    val isExporting: Boolean = false,
    val testConnectionResult: String? = null
)

sealed class UiEffect {
    data class ShowMessage(val text: String) : UiEffect()
    data class LaunchShareIntent(val intent: Intent) : UiEffect()
}

class ComfyDeckViewModel(application: Application) : AndroidViewModel(application) {

    private val database = ComfyDeckDatabase.getInstance(application)
    private val preferences = AppPreferences(application)
    private val repository = ComfyDeckRepository(database, preferences)
    private val apiClient = ComfyApiClient()
    private val webSocketClient = ComfyWebSocketClient(apiClient)
    private val imageExporter = ImageExporter(application)

    private val _uiState = MutableStateFlow(ComfyDeckUiState())
    val uiState: StateFlow<ComfyDeckUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<UiEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<UiEffect> = _effects.asSharedFlow()

    init {
        observeLocalData()
        observeWebSocket()
        viewModelScope.launch {
            repository.seedInitialDataIfNeeded()
            val initialSettings = repository.settingsFlow.first()
            _uiState.update { it.copy(settings = initialSettings) }
        }
    }

    private fun observeLocalData() {
        viewModelScope.launch {
            repository.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            repository.savedWorkflowsFlow.collect { list ->
                _uiState.update { state ->
                    val currentId = state.activeWorkflow.id
                    val matching = list.find { it.id == state.settings.activeWorkflowId }
                        ?: list.find { it.id == currentId }
                    val hydrated = if (state.savedWorkflows.isEmpty() && matching != null) {
                        WorkflowParser.parseWorkflowJson(matching.apiJson, matching.name, matching.id)
                            .getOrDefault(state.activeWorkflow)
                    } else {
                        state.activeWorkflow
                    }
                    state.copy(savedWorkflows = list, activeWorkflow = hydrated)
                }
            }
        }
        viewModelScope.launch {
            repository.promptTemplatesFlow.collect { templates ->
                _uiState.update { it.copy(promptTemplates = templates) }
            }
        }
        viewModelScope.launch {
            repository.historyImagesFlow.collect { history ->
                _uiState.update { it.copy(historyImages = history) }
            }
        }
        viewModelScope.launch {
            repository.serverProfilesFlow.collect { profiles ->
                _uiState.update { it.copy(serverProfiles = profiles) }
            }
        }
    }

    private fun observeWebSocket() {
        viewModelScope.launch {
            webSocketClient.connectionStatus.collect { status ->
                val previous = _uiState.value.connectionStatus
                _uiState.update {
                    it.copy(
                        connectionStatus = status,
                        connectionError = if (status == ConnectionStatus.CONNECTED) null else it.connectionError
                    )
                }
                if (status == ConnectionStatus.CONNECTED && previous != ConnectionStatus.CONNECTED) {
                    refreshServerMetadata(silent = true)
                }
            }
        }

        viewModelScope.launch {
            webSocketClient.events.collect { event ->
                handleWebSocketEvent(event)
            }
        }
    }

    private fun handleWebSocketEvent(event: ComfyWsEvent) {
        when (event) {
            is ComfyWsEvent.StatusUpdate -> {
                _uiState.update { state ->
                    state.copy(
                        executionState = state.executionState.copy(
                            queueRemaining = event.queueRemaining
                        )
                    )
                }
            }

            is ComfyWsEvent.ExecutionStart -> {
                _uiState.update { state ->
                    state.copy(
                        executionState = state.executionState.copy(
                            isRunning = true,
                            promptId = event.promptId,
                            step = 0,
                            maxSteps = 0,
                            errorMessage = null,
                            cachedNodeIds = emptySet(),
                            statusHeadline = "Executing workflow..."
                        )
                    )
                }
            }

            is ComfyWsEvent.ExecutionCached -> {
                _uiState.update { state ->
                    state.copy(
                        executionState = state.executionState.copy(
                            cachedNodeIds = event.cachedNodeIds
                        )
                    )
                }
            }

            is ComfyWsEvent.ExecutingNode -> {
                val finished = event.nodeId == null
                if (finished) {
                    val finishedPromptId = event.promptId ?: _uiState.value.executionState.promptId
                    _uiState.update { state ->
                        state.copy(
                            executionState = state.executionState.copy(
                                isRunning = false,
                                activeNodeId = null,
                                activeNodeTitle = null,
                                statusHeadline = "Generation complete"
                            )
                        )
                    }
                    if (!finishedPromptId.isNullOrBlank()) {
                        fetchAndPersistPromptHistory(finishedPromptId)
                    }
                } else {
                    val nodeTitle = _uiState.value.activeWorkflow.nodes
                        .find { it.id == event.nodeId }?.title ?: "Node #${event.nodeId}"
                    _uiState.update { state ->
                        state.copy(
                            executionState = state.executionState.copy(
                                isRunning = true,
                                activeNodeId = event.nodeId,
                                activeNodeTitle = nodeTitle,
                                statusHeadline = "Running $nodeTitle"
                            )
                        )
                    }
                }
            }

            is ComfyWsEvent.Progress -> {
                val activeNodeTitle = event.nodeId?.let { id ->
                    _uiState.value.activeWorkflow.nodes.find { it.id == id }?.title ?: "Node #$id"
                } ?: _uiState.value.executionState.activeNodeTitle ?: "Sampling"
                _uiState.update { state ->
                    state.copy(
                        executionState = state.executionState.copy(
                            isRunning = true,
                            activeNodeId = event.nodeId ?: state.executionState.activeNodeId,
                            activeNodeTitle = activeNodeTitle,
                            step = event.value,
                            maxSteps = event.max,
                            statusHeadline = "$activeNodeTitle • Step ${event.value}/${event.max}"
                        )
                    )
                }
            }

            is ComfyWsEvent.PreviewFrame -> {
                _uiState.update { state ->
                    state.copy(
                        executionState = state.executionState.copy(
                            livePreviewBitmap = event.bitmap,
                            liveFrameCount = state.executionState.liveFrameCount + 1
                        )
                    )
                }
            }

            is ComfyWsEvent.NodeExecuted -> {
                if (event.images.isNotEmpty()) {
                    _uiState.update { state ->
                        state.copy(
                            executionState = state.executionState.copy(
                                latestOutputImages = event.images
                            )
                        )
                    }
                    persistOutputImages(event.promptId, event.images)
                }
            }

            is ComfyWsEvent.ExecutionError -> {
                val msg = "Node #${event.nodeId} (${event.nodeType}): ${event.message}"
                _uiState.update { state ->
                    state.copy(
                        executionState = state.executionState.copy(
                            isRunning = false,
                            activeNodeId = event.nodeId,
                            errorMessage = msg,
                            statusHeadline = "Execution error"
                        )
                    )
                }
                emitMessage(msg)
            }

            is ComfyWsEvent.ExecutionInterrupted -> {
                _uiState.update { state ->
                    state.copy(
                        executionState = state.executionState.copy(
                            isRunning = false,
                            activeNodeId = null,
                            statusHeadline = "Interrupted by user"
                        )
                    )
                }
                emitMessage("Workflow interrupted")
            }

            is ComfyWsEvent.SocketError -> {
                _uiState.update { it.copy(connectionError = event.message) }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun connectToServer(rawUrl: String, authHeader: String, profileName: String = "") {
        val normalized = apiClient.normalizeBaseUrl(rawUrl)
        if (normalized.isBlank()) {
            emitMessage("Enter a valid ComfyUI server address (e.g. http://192.168.1.50:8188)")
            return
        }
        viewModelScope.launch {
            repository.saveServerConfig(normalized, authHeader)
            repository.upsertServerProfile(profileName, normalized, authHeader)
            _uiState.update { it.copy(connectionError = null, testConnectionResult = null) }
            webSocketClient.connect(normalized, authHeader)
        }
    }

    fun disconnectServer() {
        webSocketClient.disconnect()
        _uiState.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                connectionError = null
            )
        }
        emitMessage("Disconnected from ComfyUI server")
    }

    fun testServerConnection(rawUrl: String, authHeader: String) {
        val normalized = apiClient.normalizeBaseUrl(rawUrl)
        if (normalized.isBlank()) {
            _uiState.update { it.copy(testConnectionResult = "Enter a valid URL first.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingServer = true, testConnectionResult = "Testing $normalized...") }
            val result = apiClient.fetchSystemStats(normalized, authHeader)
            result.fold(
                onSuccess = { stats ->
                    val gpuInfo = stats.gpuName.ifBlank { "ComfyUI Ready" }
                    _uiState.update {
                        it.copy(
                            isSyncingServer = false,
                            systemStats = stats,
                            testConnectionResult = "Reachable • $gpuInfo (${stats.vramSummary})"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSyncingServer = false,
                            testConnectionResult = "Connection failed: ${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun deleteServerProfile(id: Long) {
        viewModelScope.launch { repository.deleteServerProfile(id) }
    }

    fun refreshServerMetadata(silent: Boolean = false) {
        val settings = _uiState.value.settings
        val baseUrl = apiClient.normalizeBaseUrl(settings.serverUrl)
        if (baseUrl.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingServer = true) }
            val statsRes = apiClient.fetchSystemStats(baseUrl, settings.authHeader)
            val catalogRes = apiClient.fetchObjectInfo(baseUrl, settings.authHeader)

            _uiState.update { state ->
                val newCatalog = catalogRes.getOrElse { state.modelCatalog }
                val updatedWorkflow = alignWorkflowModelsWithServer(state.activeWorkflow, newCatalog)
                state.copy(
                    isSyncingServer = false,
                    systemStats = statsRes.getOrElse { state.systemStats },
                    modelCatalog = newCatalog,
                    activeWorkflow = updatedWorkflow
                )
            }

            if (!silent) {
                catalogRes.fold(
                    onSuccess = { cat ->
                        emitMessage("Synced ${cat.checkpoints.size} checkpoints & ${cat.totalNodeTypes} node definitions")
                    },
                    onFailure = { err ->
                        emitMessage("Sync error: ${err.message}")
                    }
                )
            }
            syncHistoryFromServer(silent = true)
        }
    }

    private fun alignWorkflowModelsWithServer(
        workflow: WorkflowDocument,
        catalog: ServerModelCatalog
    ): WorkflowDocument {
        if (catalog.checkpoints.isEmpty() && catalog.loras.isEmpty()) return workflow
        var changed = false
        val updatedNodes = workflow.nodes.map { node ->
            val inputs = node.inputs.toMutableMap()
            val ckpt = (inputs["ckpt_name"] as? NodeInputValue.StringVal)?.value
            if (ckpt != null && catalog.checkpoints.isNotEmpty() && ckpt !in catalog.checkpoints) {
                inputs["ckpt_name"] = NodeInputValue.StringVal(catalog.checkpoints.first())
                changed = true
            }
            val lora = (inputs["lora_name"] as? NodeInputValue.StringVal)?.value
            if (lora != null && catalog.loras.isNotEmpty() && lora !in catalog.loras) {
                inputs["lora_name"] = NodeInputValue.StringVal(catalog.loras.first())
                changed = true
            }
            node.copy(inputs = inputs)
        }
        return if (changed) workflow.copy(nodes = updatedNodes) else workflow
    }

    fun updateNodeInput(nodeId: String, inputKey: String, newValue: NodeInputValue) {
        _uiState.update { state ->
            val updatedNodes = state.activeWorkflow.nodes.map { node ->
                if (node.id == nodeId) {
                    node.copy(inputs = node.inputs + (inputKey to newValue))
                } else {
                    node
                }
            }
            state.copy(
                activeWorkflow = state.activeWorkflow.copy(
                    nodes = updatedNodes,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        viewModelScope.launch {
            repository.saveWorkflow(_uiState.value.activeWorkflow)
        }
    }

    fun updateNodePosition(nodeId: String, newX: Float, newY: Float) {
        _uiState.update { state ->
            val updatedNodes = state.activeWorkflow.nodes.map { node ->
                if (node.id == nodeId) node.copy(gridX = newX, gridY = newY) else node
            }
            state.copy(activeWorkflow = state.activeWorkflow.copy(nodes = updatedNodes))
        }
    }

    fun autoLayoutActiveWorkflow() {
        _uiState.update { state ->
            val laidOut = WorkflowParser.autoLayoutNodes(
                state.activeWorkflow.nodes,
                state.activeWorkflow.connections
            )
            state.copy(activeWorkflow = state.activeWorkflow.copy(nodes = laidOut))
        }
        emitMessage("Workflow nodes arranged on grid")
    }

    fun randomizeAllSeeds() {
        _uiState.update { state ->
            val updatedNodes = state.activeWorkflow.nodes.map { node ->
                if (node.inputs.containsKey("seed")) {
                    val freshSeed = Random.nextLong(1L, 9_999_999_999L)
                    node.copy(inputs = node.inputs + ("seed" to NodeInputValue.IntVal(freshSeed)))
                } else {
                    node
                }
            }
            state.copy(activeWorkflow = state.activeWorkflow.copy(nodes = updatedNodes))
        }
    }

    fun runActiveWorkflow() {
        val state = _uiState.value
        val baseUrl = apiClient.normalizeBaseUrl(state.settings.serverUrl)
        if (baseUrl.isBlank()) {
            emitMessage("Configure your ComfyUI server endpoint first.")
            return
        }

        if (state.settings.autoRandomizeSeed) {
            randomizeAllSeeds()
        }

        // Ensure WebSocket is connected so live previews & progress stream immediately
        if (state.connectionStatus == ConnectionStatus.DISCONNECTED ||
            state.connectionStatus == ConnectionStatus.ERROR
        ) {
            webSocketClient.connect(baseUrl, state.settings.authHeader)
        }

        val workflowToRun = _uiState.value.activeWorkflow
        val promptJson = WorkflowParser.toComfyApiJson(workflowToRun)

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    executionState = it.executionState.copy(
                        isRunning = true,
                        errorMessage = null,
                        step = 0,
                        maxSteps = 0,
                        statusHeadline = "Queuing prompt..."
                    )
                )
            }

            val result = apiClient.queuePrompt(
                baseUrl = baseUrl,
                authHeader = state.settings.authHeader,
                promptGraph = promptJson,
                clientId = webSocketClient.clientId
            )

            result.fold(
                onSuccess = { response ->
                    _uiState.update {
                        it.copy(
                            executionState = it.executionState.copy(
                                isRunning = true,
                                promptId = response.promptId,
                                statusHeadline = "Queued (#${response.queueNumber}) — Waiting for GPU",
                                errorMessage = response.nodeErrorSummary
                            )
                        )
                    }
                    emitMessage("Workflow queued (ID ${response.promptId.take(8)})")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            executionState = it.executionState.copy(
                                isRunning = false,
                                errorMessage = err.message ?: "Failed to queue prompt",
                                statusHeadline = "Queue failed"
                            )
                        )
                    }
                    emitMessage("Failed to queue: ${err.message}")
                }
            )
        }
    }

    fun interruptExecution() {
        val settings = _uiState.value.settings
        val baseUrl = apiClient.normalizeBaseUrl(settings.serverUrl)
        if (baseUrl.isBlank()) return
        viewModelScope.launch {
            apiClient.interrupt(baseUrl, settings.authHeader).fold(
                onSuccess = { emitMessage("Interrupt signal sent to ComfyUI") },
                onFailure = { emitMessage("Interrupt failed: ${it.message}") }
            )
        }
    }

    fun clearServerQueue() {
        val settings = _uiState.value.settings
        val baseUrl = apiClient.normalizeBaseUrl(settings.serverUrl)
        if (baseUrl.isBlank()) return
        viewModelScope.launch {
            apiClient.clearQueue(baseUrl, settings.authHeader).fold(
                onSuccess = { emitMessage("Server queue cleared") },
                onFailure = { emitMessage("Could not clear queue: ${it.message}") }
            )
        }
    }

    fun selectSavedWorkflow(entity: SavedWorkflowEntity) {
        WorkflowParser.parseWorkflowJson(entity.apiJson, entity.name, entity.id).fold(
            onSuccess = { doc ->
                val aligned = alignWorkflowModelsWithServer(doc, _uiState.value.modelCatalog)
                _uiState.update { it.copy(activeWorkflow = aligned) }
                viewModelScope.launch { repository.saveActiveWorkflowId(doc.id) }
                emitMessage("Loaded workflow: ${doc.name}")
            },
            onFailure = { err ->
                emitMessage("Failed to parse workflow: ${err.message}")
            }
        )
    }

    fun importWorkflowJson(rawJson: String, name: String) {
        val cleanName = name.ifBlank { "Imported Workflow" }.removeSuffix(".json")
        WorkflowParser.parseWorkflowJson(rawJson, cleanName).fold(
            onSuccess = { doc ->
                val aligned = alignWorkflowModelsWithServer(doc, _uiState.value.modelCatalog)
                _uiState.update { it.copy(activeWorkflow = aligned) }
                viewModelScope.launch {
                    repository.saveWorkflow(aligned)
                    repository.saveActiveWorkflowId(aligned.id)
                }
                emitMessage("Imported \"${aligned.name}\" (${aligned.nodes.size} nodes)")
            },
            onFailure = { err ->
                emitMessage("Invalid workflow JSON: ${err.message}")
            }
        )
    }

    fun deleteSavedWorkflow(id: String) {
        viewModelScope.launch {
            repository.deleteWorkflow(id)
            emitMessage("Workflow removed")
        }
    }

    fun applyPromptTemplate(template: PromptTemplateEntity, append: Boolean = false, switchToStudio: Boolean = true) {
        _uiState.update { state ->
            val promptNodes = state.activeWorkflow.nodes.filter {
                it.classType.contains("CLIPTextEncode", ignoreCase = true) ||
                    it.inputs.containsKey("text")
            }
            val posNode = promptNodes.firstOrNull { !it.title.contains("neg", ignoreCase = true) }
                ?: promptNodes.firstOrNull()
            val negNode = promptNodes.firstOrNull {
                it.id != posNode?.id && it.title.contains("neg", ignoreCase = true)
            } ?: promptNodes.firstOrNull { it.id != posNode?.id }

            val updatedNodes = state.activeWorkflow.nodes.map { node ->
                when (node.id) {
                    posNode?.id -> {
                        val existing = node.stringInput("text")
                        val next = if (append && existing.isNotBlank()) {
                            "$existing, ${template.positivePrompt}"
                        } else {
                            template.positivePrompt
                        }
                        node.copy(inputs = node.inputs + ("text" to NodeInputValue.StringVal(next)))
                    }
                    negNode?.id -> {
                        if (template.negativePrompt.isNotBlank()) {
                            val existing = node.stringInput("text")
                            val next = if (append && existing.isNotBlank()) {
                                "$existing, ${template.negativePrompt}"
                            } else {
                                template.negativePrompt
                            }
                            node.copy(inputs = node.inputs + ("text" to NodeInputValue.StringVal(next)))
                        } else node
                    }
                    else -> node
                }
            }
            state.copy(
                selectedTab = if (switchToStudio) MainTab.STUDIO else state.selectedTab,
                activeWorkflow = state.activeWorkflow.copy(
                    nodes = updatedNodes,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        viewModelScope.launch { repository.saveWorkflow(_uiState.value.activeWorkflow) }
        emitMessage("Applied template \"${template.title}\"")
    }

    fun savePromptTemplate(
        existingId: Long = 0L,
        title: String,
        category: String,
        positivePrompt: String,
        negativePrompt: String,
        recommendedModel: String,
        isFavorite: Boolean = false
    ) {
        if (title.isBlank() || positivePrompt.isBlank()) {
            emitMessage("Title and positive prompt are required")
            return
        }
        viewModelScope.launch {
            val entity = PromptTemplateEntity(
                id = existingId,
                title = title.trim(),
                category = category.ifBlank { "General" }.trim(),
                positivePrompt = positivePrompt.trim(),
                negativePrompt = negativePrompt.trim(),
                recommendedModel = recommendedModel.trim(),
                isFavorite = isFavorite,
                updatedAt = System.currentTimeMillis()
            )
            if (existingId > 0L) {
                repository.updateTemplate(entity)
                emitMessage("Template updated")
            } else {
                repository.insertTemplate(entity)
                emitMessage("Template saved")
            }
        }
    }

    fun toggleTemplateFavorite(template: PromptTemplateEntity) {
        viewModelScope.launch {
            repository.toggleTemplateFavorite(template.id, !template.isFavorite)
        }
    }

    fun deletePromptTemplate(id: Long) {
        viewModelScope.launch {
            repository.deleteTemplate(id)
            emitMessage("Template deleted")
        }
    }

    fun syncHistoryFromServer(silent: Boolean = false) {
        val settings = _uiState.value.settings
        val baseUrl = apiClient.normalizeBaseUrl(settings.serverUrl)
        if (baseUrl.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingHistory = true) }
            apiClient.fetchHistory(baseUrl, settings.authHeader).fold(
                onSuccess = { entries ->
                    val entities = entries.flatMap { entry ->
                        entry.images.map { img ->
                            HistoryImageEntity(
                                id = "${entry.promptId}_${img.filename}",
                                promptId = entry.promptId,
                                filename = img.filename,
                                subfolder = img.subfolder,
                                imageType = img.type,
                                serverBaseUrl = baseUrl,
                                positivePrompt = entry.positivePrompt,
                                negativePrompt = entry.negativePrompt,
                                checkpointName = entry.checkpointName,
                                seed = entry.seed,
                                steps = entry.steps,
                                cfg = entry.cfg,
                                samplerName = entry.samplerName,
                                width = entry.width,
                                height = entry.height
                            )
                        }
                    }
                    repository.saveHistoryItems(entities)
                    _uiState.update { it.copy(isSyncingHistory = false) }
                    if (!silent) emitMessage("Synced ${entities.size} images from server history")
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSyncingHistory = false) }
                    if (!silent) emitMessage("History sync failed: ${err.message}")
                }
            )
        }
    }

    private fun fetchAndPersistPromptHistory(promptId: String) {
        val settings = _uiState.value.settings
        val baseUrl = apiClient.normalizeBaseUrl(settings.serverUrl)
        if (baseUrl.isBlank()) return

        viewModelScope.launch {
            apiClient.fetchHistory(baseUrl, settings.authHeader, promptId).onSuccess { entries ->
                val allImages = entries.flatMap { it.images }
                if (allImages.isNotEmpty()) {
                    _uiState.update { state ->
                        state.copy(
                            executionState = state.executionState.copy(
                                latestOutputImages = allImages
                            )
                        )
                    }
                }
                val entities = entries.flatMap { entry ->
                    entry.images.map { img ->
                        HistoryImageEntity(
                            id = "${entry.promptId}_${img.filename}",
                            promptId = entry.promptId,
                            filename = img.filename,
                            subfolder = img.subfolder,
                            imageType = img.type,
                            serverBaseUrl = baseUrl,
                            positivePrompt = entry.positivePrompt,
                            negativePrompt = entry.negativePrompt,
                            checkpointName = entry.checkpointName,
                            seed = entry.seed,
                            steps = entry.steps,
                            cfg = entry.cfg,
                            samplerName = entry.samplerName,
                            width = entry.width,
                            height = entry.height,
                            createdAt = System.currentTimeMillis()
                        )
                    }
                }
                repository.saveHistoryItems(entities)
            }
        }
    }

    private fun persistOutputImages(promptId: String, images: List<ComfyImageRef>) {
        val state = _uiState.value
        val baseUrl = apiClient.normalizeBaseUrl(state.settings.serverUrl)
        val wf = state.activeWorkflow
        val ckpt = wf.nodes.firstOrNull { it.inputs.containsKey("ckpt_name") }?.stringInput("ckpt_name").orEmpty()
        val samplerNode = wf.nodes.firstOrNull { it.classType.contains("KSampler", true) }
        val latentNode = wf.nodes.firstOrNull { it.inputs.containsKey("width") && it.inputs.containsKey("height") }
        val promptNodes = wf.nodes.filter { it.classType.contains("CLIPTextEncode", true) }
        val posText = promptNodes.firstOrNull { !it.title.contains("neg", true) }?.stringInput("text").orEmpty()
        val negText = promptNodes.firstOrNull { it.title.contains("neg", true) }?.stringInput("text").orEmpty()

        viewModelScope.launch {
            images.forEach { img ->
                repository.upsertHistoryItem(
                    HistoryImageEntity(
                        id = "${promptId}_${img.filename}",
                        promptId = promptId,
                        filename = img.filename,
                        subfolder = img.subfolder,
                        imageType = img.type,
                        serverBaseUrl = baseUrl,
                        positivePrompt = posText,
                        negativePrompt = negText,
                        checkpointName = ckpt,
                        seed = samplerNode?.intInput("seed") ?: 0L,
                        steps = (samplerNode?.intInput("steps") ?: 25L).toInt(),
                        cfg = samplerNode?.floatInput("cfg") ?: 7.0,
                        samplerName = samplerNode?.stringInput("sampler_name").orEmpty(),
                        width = (latentNode?.intInput("width") ?: 1024L).toInt(),
                        height = (latentNode?.intInput("height") ?: 1024L).toInt(),
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun toggleHistoryFavorite(item: HistoryImageEntity) {
        viewModelScope.launch {
            repository.toggleHistoryFavorite(item.id, !item.isFavorite)
        }
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch {
            repository.deleteHistoryItem(id)
            emitMessage("Removed from local history")
        }
    }

    fun reuseHistorySettings(item: HistoryImageEntity) {
        _uiState.update { state ->
            val promptNodes = state.activeWorkflow.nodes.filter {
                it.classType.contains("CLIPTextEncode", ignoreCase = true)
            }
            val posId = promptNodes.firstOrNull { !it.title.contains("neg", true) }?.id
            val negId = promptNodes.firstOrNull { it.id != posId }?.id

            val updatedNodes = state.activeWorkflow.nodes.map { node ->
                val inputs = node.inputs.toMutableMap()
                if (item.checkpointName.isNotBlank() && inputs.containsKey("ckpt_name")) {
                    inputs["ckpt_name"] = NodeInputValue.StringVal(item.checkpointName)
                }
                if (node.id == posId && item.positivePrompt.isNotBlank()) {
                    inputs["text"] = NodeInputValue.StringVal(item.positivePrompt)
                }
                if (node.id == negId && item.negativePrompt.isNotBlank()) {
                    inputs["text"] = NodeInputValue.StringVal(item.negativePrompt)
                }
                if (node.classType.contains("KSampler", true)) {
                    if (item.seed > 0L) inputs["seed"] = NodeInputValue.IntVal(item.seed)
                    if (item.steps > 0) inputs["steps"] = NodeInputValue.IntVal(item.steps.toLong())
                    if (item.cfg > 0.0) inputs["cfg"] = NodeInputValue.FloatVal(item.cfg)
                    if (item.samplerName.isNotBlank()) inputs["sampler_name"] = NodeInputValue.StringVal(item.samplerName)
                }
                if (node.classType.contains("EmptyLatent", true)) {
                    if (item.width > 0) inputs["width"] = NodeInputValue.IntVal(item.width.toLong())
                    if (item.height > 0) inputs["height"] = NodeInputValue.IntVal(item.height.toLong())
                }
                node.copy(inputs = inputs)
            }
            state.copy(
                selectedTab = MainTab.STUDIO,
                activeWorkflow = state.activeWorkflow.copy(nodes = updatedNodes)
            )
        }
        emitMessage("Loaded settings from image into Studio")
    }

    fun setExportFormat(format: ExportFormat) {
        viewModelScope.launch { repository.saveExportFormat(format) }
    }

    fun setAutoRandomizeSeed(enabled: Boolean) {
        viewModelScope.launch { repository.saveAutoRandomizeSeed(enabled) }
    }

    fun buildImageUrl(imageRef: ComfyImageRef, overrideBaseUrl: String? = null): String {
        val base = overrideBaseUrl?.ifBlank { null } ?: _uiState.value.settings.serverUrl
        return apiClient.buildViewUrl(base, imageRef)
    }

    fun buildHistoryImageUrl(item: HistoryImageEntity): String {
        val base = item.serverBaseUrl.ifBlank { _uiState.value.settings.serverUrl }
        return apiClient.buildViewUrl(
            base,
            ComfyImageRef(item.filename, item.subfolder, item.imageType)
        )
    }

    fun exportHistoryImageToGallery(item: HistoryImageEntity, format: ExportFormat = _uiState.value.settings.exportFormat) {
        exportImageRefToGallery(
            imageRef = ComfyImageRef(item.filename, item.subfolder, item.imageType),
            baseUrl = item.serverBaseUrl.ifBlank { _uiState.value.settings.serverUrl },
            format = format
        )
    }

    fun exportImageRefToGallery(
        imageRef: ComfyImageRef,
        baseUrl: String = _uiState.value.settings.serverUrl,
        format: ExportFormat = _uiState.value.settings.exportFormat
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val auth = _uiState.value.settings.authHeader
            val bytesResult = apiClient.downloadImageBytes(baseUrl, auth, imageRef)
            bytesResult.fold(
                onSuccess = { bytes ->
                    imageExporter.exportBytesToGallery(bytes, imageRef.filename, format).fold(
                        onSuccess = { res -> emitMessage("Saved to ${res.displayPath}") },
                        onFailure = { err -> emitMessage("Export failed: ${err.message}") }
                    )
                },
                onFailure = { err ->
                    emitMessage("Could not download image from server: ${err.message}")
                }
            )
            _uiState.update { it.copy(isExporting = false) }
        }
    }

    fun exportLivePreviewToGallery(format: ExportFormat = _uiState.value.settings.exportFormat) {
        val bmp = _uiState.value.executionState.livePreviewBitmap
        if (bmp == null) {
            emitMessage("No live preview frame available to export yet")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            imageExporter.exportBitmapToGallery(bmp, "ComfyDeck_LivePreview", format).fold(
                onSuccess = { res -> emitMessage("Preview saved to ${res.displayPath}") },
                onFailure = { err -> emitMessage("Export failed: ${err.message}") }
            )
            _uiState.update { it.copy(isExporting = false) }
        }
    }

    fun exportHistoryImageToCustomUri(item: HistoryImageEntity, uri: Uri, format: ExportFormat = _uiState.value.settings.exportFormat) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val base = item.serverBaseUrl.ifBlank { _uiState.value.settings.serverUrl }
            val auth = _uiState.value.settings.authHeader
            val ref = ComfyImageRef(item.filename, item.subfolder, item.imageType)
            apiClient.downloadImageBytes(base, auth, ref).fold(
                onSuccess = { bytes ->
                    imageExporter.exportBytesToUri(bytes, uri, format).fold(
                        onSuccess = { emitMessage("Exported image to chosen location") },
                        onFailure = { emitMessage("Write failed: ${it.message}") }
                    )
                },
                onFailure = { emitMessage("Download failed: ${it.message}") }
            )
            _uiState.update { it.copy(isExporting = false) }
        }
    }

    fun shareHistoryImage(item: HistoryImageEntity, format: ExportFormat = _uiState.value.settings.exportFormat) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val base = item.serverBaseUrl.ifBlank { _uiState.value.settings.serverUrl }
            val auth = _uiState.value.settings.authHeader
            val ref = ComfyImageRef(item.filename, item.subfolder, item.imageType)
            apiClient.downloadImageBytes(base, auth, ref).fold(
                onSuccess = { bytes ->
                    imageExporter.createShareIntent(bytes, item.filename, format).fold(
                        onSuccess = { intent -> _effects.emit(UiEffect.LaunchShareIntent(intent)) },
                        onFailure = { emitMessage("Share failed: ${it.message}") }
                    )
                },
                onFailure = { emitMessage("Could not fetch image to share: ${it.message}") }
            )
            _uiState.update { it.copy(isExporting = false) }
        }
    }

    private fun emitMessage(text: String) {
        viewModelScope.launch { _effects.emit(UiEffect.ShowMessage(text)) }
    }

    override fun onCleared() {
        webSocketClient.disconnect()
        super.onCleared()
    }
}
