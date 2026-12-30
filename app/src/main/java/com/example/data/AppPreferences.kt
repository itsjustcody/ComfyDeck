package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ExportFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "comfydeck_prefs")

data class UserSettings(
    val serverUrl: String = "http://192.168.1.100:8188",
    val authHeader: String = "",
    val exportFormat: ExportFormat = ExportFormat.PNG,
    val autoRandomizeSeed: Boolean = true,
    val activeWorkflowId: String = "starter_sdxl_txt2img"
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val AUTH_HEADER = stringPreferencesKey("auth_header")
        val EXPORT_FORMAT = stringPreferencesKey("export_format")
        val AUTO_RANDOMIZE_SEED = booleanPreferencesKey("auto_randomize_seed")
        val ACTIVE_WORKFLOW_ID = stringPreferencesKey("active_workflow_id")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val fmtName = prefs[Keys.EXPORT_FORMAT] ?: ExportFormat.PNG.name
        val format = runCatching { ExportFormat.valueOf(fmtName) }.getOrDefault(ExportFormat.PNG)
        UserSettings(
            serverUrl = prefs[Keys.SERVER_URL] ?: "http://192.168.1.100:8188",
            authHeader = prefs[Keys.AUTH_HEADER] ?: "",
            exportFormat = format,
            autoRandomizeSeed = prefs[Keys.AUTO_RANDOMIZE_SEED] ?: true,
            activeWorkflowId = prefs[Keys.ACTIVE_WORKFLOW_ID] ?: "starter_sdxl_txt2img"
        )
    }

    suspend fun saveServerConfig(serverUrl: String, authHeader: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = serverUrl.trim()
            prefs[Keys.AUTH_HEADER] = authHeader.trim()
        }
    }

    suspend fun saveExportFormat(format: ExportFormat) {
        context.dataStore.edit { prefs ->
            prefs[Keys.EXPORT_FORMAT] = format.name
        }
    }

    suspend fun saveAutoRandomizeSeed(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_RANDOMIZE_SEED] = enabled
        }
    }

    suspend fun saveActiveWorkflowId(workflowId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_WORKFLOW_ID] = workflowId
        }
    }
}
