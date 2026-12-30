package com.example.data

import com.example.model.StarterWorkflows
import com.example.model.WorkflowDocument
import com.example.model.WorkflowParser
import kotlinx.coroutines.flow.Flow

class ComfyDeckRepository(
    private val database: ComfyDeckDatabase,
    private val preferences: AppPreferences
) {
    val settingsFlow: Flow<UserSettings> = preferences.settingsFlow
    val serverProfilesFlow: Flow<List<ServerProfileEntity>> = database.serverProfileDao().observeAll()
    val savedWorkflowsFlow: Flow<List<SavedWorkflowEntity>> = database.savedWorkflowDao().observeAll()
    val promptTemplatesFlow: Flow<List<PromptTemplateEntity>> = database.promptTemplateDao().observeAll()
    val historyImagesFlow: Flow<List<HistoryImageEntity>> = database.historyImageDao().observeAll()

    suspend fun seedInitialDataIfNeeded() {
        if (database.savedWorkflowDao().count() == 0) {
            StarterWorkflows.all().forEach { wf ->
                database.savedWorkflowDao().upsert(
                    SavedWorkflowEntity(
                        id = wf.id,
                        name = wf.name,
                        description = wf.description,
                        apiJson = WorkflowParser.toComfyApiJson(wf).toString(2),
                        updatedAt = wf.updatedAt
                    )
                )
            }
        }

        if (database.promptTemplateDao().count() == 0) {
            defaultPromptTemplates().forEach { template ->
                database.promptTemplateDao().insert(template)
            }
        }
    }

    suspend fun saveServerConfig(url: String, authHeader: String) {
        preferences.saveServerConfig(url, authHeader)
    }

    suspend fun saveExportFormat(format: com.example.model.ExportFormat) {
        preferences.saveExportFormat(format)
    }

    suspend fun saveAutoRandomizeSeed(enabled: Boolean) {
        preferences.saveAutoRandomizeSeed(enabled)
    }

    suspend fun saveActiveWorkflowId(id: String) {
        preferences.saveActiveWorkflowId(id)
    }

    suspend fun upsertServerProfile(name: String, baseUrl: String, authHeader: String) {
        database.serverProfileDao().upsert(
            ServerProfileEntity(
                name = name.ifBlank { baseUrl.removePrefix("http://").removePrefix("https://") },
                baseUrl = baseUrl.trim(),
                authHeader = authHeader.trim(),
                lastConnectedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteServerProfile(id: Long) {
        database.serverProfileDao().deleteById(id)
    }

    suspend fun saveWorkflow(workflow: WorkflowDocument) {
        database.savedWorkflowDao().upsert(
            SavedWorkflowEntity(
                id = workflow.id,
                name = workflow.name,
                description = workflow.description,
                apiJson = WorkflowParser.toComfyApiJson(workflow).toString(2),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteWorkflow(id: String) {
        database.savedWorkflowDao().deleteById(id)
    }

    suspend fun insertTemplate(template: PromptTemplateEntity) {
        database.promptTemplateDao().insert(template)
    }

    suspend fun updateTemplate(template: PromptTemplateEntity) {
        database.promptTemplateDao().update(template.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun toggleTemplateFavorite(id: Long, favorite: Boolean) {
        database.promptTemplateDao().setFavorite(id, favorite)
    }

    suspend fun deleteTemplate(id: Long) {
        database.promptTemplateDao().deleteById(id)
    }

    suspend fun saveHistoryItems(items: List<HistoryImageEntity>) {
        if (items.isNotEmpty()) {
            database.historyImageDao().insertAllIgnore(items)
        }
    }

    suspend fun upsertHistoryItem(item: HistoryImageEntity) {
        database.historyImageDao().upsert(item)
    }

    suspend fun toggleHistoryFavorite(id: String, favorite: Boolean) {
        database.historyImageDao().setFavorite(id, favorite)
    }

    suspend fun deleteHistoryItem(id: String) {
        database.historyImageDao().deleteById(id)
    }

    private fun defaultPromptTemplates(): List<PromptTemplateEntity> = listOf(
        PromptTemplateEntity(
            title = "Cobalt Architectural Dusk",
            category = "Architecture",
            positivePrompt = "monolithic brutalist glass observatory suspended over deep navy fjord at blue hour, warm interior amber glow, volumetric mist, architectural photography, tilt-shift lens, ultra crisp 8k",
            negativePrompt = "blurry, oversaturated, watermark, lowres, crooked horizon, text, cartoon",
            recommendedModel = "SDXL Base / JuggernautXL",
            isFavorite = true
        ),
        PromptTemplateEntity(
            title = "Neon Rain Editorial Portrait",
            category = "Portrait",
            positivePrompt = "cinematic close-up portrait in midnight rain, electric cyan and cobalt rim lighting reflecting on wet jacket, 85mm f/1.4 shallow depth of field, natural skin texture, film grain",
            negativePrompt = "plastic skin, bad anatomy, extra fingers, deformed eyes, blurry, watermark",
            recommendedModel = "JuggernautXL / RealVisXL",
            isFavorite = true
        ),
        PromptTemplateEntity(
            title = "Isometric Sci-Fi Diorama",
            category = "3D / Game Art",
            positivePrompt = "isometric 3D cutaway of a futuristic robotics laboratory, brushed titanium surfaces, glowing cyan hologram console, clean octane render, global illumination, soft ambient occlusion",
            negativePrompt = "flat shading, noisy, low poly jagged edges, text, messy composition",
            recommendedModel = "SDXL / Pony / Flux",
            isFavorite = false
        ),
        PromptTemplateEntity(
            title = "Studio Product Macro",
            category = "Product",
            positivePrompt = "luxury anodized sapphire headphones resting on matte obsidian slate, dramatic overhead softbox rim light, micro metallic reflections, commercial product photography, hyper sharp",
            negativePrompt = "dust, scratches, cluttered background, harsh flash glare, lowres, watermark",
            recommendedModel = "SDXL / RealVisXL",
            isFavorite = false
        ),
        PromptTemplateEntity(
            title = "Concept Mecha Blueprint",
            category = "Concept Art",
            positivePrompt = "industrial heavy exploration mech docked in underground hangar bay, atmospheric blue spotlights, sparks and steam, detailed mechanical plating, Syd Mead inspired concept art",
            negativePrompt = "blurry, deformed limbs, comic speech bubbles, low contrast, watermark",
            recommendedModel = "SDXL / DreamShaperXL",
            isFavorite = false
        )
    )
}
