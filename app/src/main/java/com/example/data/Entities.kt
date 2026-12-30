package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "server_profiles")
data class ServerProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val baseUrl: String,
    val authHeader: String = "",
    val lastConnectedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_workflows")
data class SavedWorkflowEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val apiJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "prompt_templates")
data class PromptTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val category: String,
    val positivePrompt: String,
    val negativePrompt: String,
    val recommendedModel: String = "",
    val isFavorite: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history_images")
data class HistoryImageEntity(
    @PrimaryKey val id: String,
    val promptId: String,
    val filename: String,
    val subfolder: String,
    val imageType: String,
    val serverBaseUrl: String,
    val positivePrompt: String,
    val negativePrompt: String,
    val checkpointName: String,
    val seed: Long,
    val steps: Int,
    val cfg: Double,
    val samplerName: String,
    val width: Int,
    val height: Int,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
