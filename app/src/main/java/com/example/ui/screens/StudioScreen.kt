package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PromptTemplateEntity
import com.example.model.ComfyImageRef
import com.example.model.NodeInputValue
import com.example.ui.components.LiveExecutionPreviewCard
import com.example.ui.components.QuickTemplatePickerSheet
import com.example.ui.components.WorkflowNodeTileCard
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCobalt
import com.example.viewmodel.ComfyDeckUiState

@Composable
fun StudioScreen(
    uiState: ComfyDeckUiState,
    latestImageUrl: String?,
    latestImageRef: ComfyImageRef?,
    onRunWorkflow: () -> Unit,
    onInterrupt: () -> Unit,
    onUpdateNodeInput: (String, String, NodeInputValue) -> Unit,
    onOpenWorkflowSheet: () -> Unit,
    onOpenServerSheet: () -> Unit,
    onSwitchToGraphView: () -> Unit,
    onRefreshModels: () -> Unit,
    onToggleAutoSeed: (Boolean) -> Unit,
    onApplyTemplate: (PromptTemplateEntity, Boolean) -> Unit,
    onExportLatest: () -> Unit,
    onExportLivePreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showTemplatePicker by remember { mutableStateOf(false) }

    val orderedNodes = remember(uiState.activeWorkflow.nodes) {
        uiState.activeWorkflow.nodes.sortedWith(
            compareBy({ it.category.sortOrder }, { it.id.toIntOrNull() ?: Int.MAX_VALUE })
        )
    }

    val activeModelName = remember(uiState.activeWorkflow.nodes) {
        uiState.activeWorkflow.nodes
            .firstOrNull { it.inputs.containsKey("ckpt_name") }
            ?.stringInput("ckpt_name")
            .orEmpty()
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("studio_node_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live WebSocket Preview + Execution Progress Monitor
            item(key = "live_preview") {
                LiveExecutionPreviewCard(
                    executionState = uiState.executionState,
                    connectionStatus = uiState.connectionStatus,
                    latestImageUrl = latestImageUrl,
                    latestImageRef = latestImageRef,
                    activeModelName = activeModelName,
                    onRunClick = onRunWorkflow,
                    onInterruptClick = onInterrupt,
                    onExportLatest = onExportLatest,
                    onExportLivePreview = onExportLivePreview,
                    onOpenServerSettings = onOpenServerSheet
                )
            }

            // Active Workflow Strip + Quick Graph Switch + Auto Seed toggle
            item(key = "workflow_bar") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                onClick = onOpenWorkflowSheet,
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("studio_load_workflow_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FolderOpen,
                                        contentDescription = stringResource(R.string.cd_workflow_import),
                                        tint = CyberCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = uiState.activeWorkflow.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${uiState.activeWorkflow.nodes.size} nodes • Tap to load/import",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Surface(
                                onClick = onSwitchToGraphView,
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, ElectricCobalt.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("switch_to_graph_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AccountTree,
                                        contentDescription = "Open full grid workflow view",
                                        tint = CyberCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Full Grid",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Memory,
                                    contentDescription = null,
                                    tint = CyberCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (uiState.modelCatalog.checkpoints.isNotEmpty()) {
                                        "${uiState.modelCatalog.checkpoints.size} checkpoints • ${uiState.modelCatalog.loras.size} LoRAs live"
                                    } else {
                                        "Live server catalog offline"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    onClick = { onToggleAutoSeed(!uiState.settings.autoRandomizeSeed) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (uiState.settings.autoRandomizeSeed) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier.testTag("toggle_auto_seed_chip")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Shuffle,
                                            contentDescription = "Auto randomize seed",
                                            tint = if (uiState.settings.autoRandomizeSeed) CyberCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (uiState.settings.autoRandomizeSeed) "Auto Seed" else "Fixed Seed",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onRefreshModels,
                                    modifier = Modifier.testTag("refresh_models_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Refresh live models from ComfyUI",
                                        tint = CyberCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section Title
            item(key = "tiles_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Workflow Node Tiles",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Simplified View",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                }
            }

            // Interactive Node Tiles
            items(orderedNodes, key = { it.id }) { node ->
                WorkflowNodeTileCard(
                    node = node,
                    modelCatalog = uiState.modelCatalog,
                    isExecuting = uiState.executionState.isRunning && uiState.executionState.activeNodeId == node.id,
                    isCached = node.id in uiState.executionState.cachedNodeIds,
                    onUpdateInput = { key, value -> onUpdateNodeInput(node.id, key, value) },
                    onOpenTemplatePicker = { showTemplatePicker = true }
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showTemplatePicker) {
        QuickTemplatePickerSheet(
            templates = uiState.promptTemplates,
            onApply = { tmpl, append ->
                onApplyTemplate(tmpl, append)
                showTemplatePicker = false
            },
            onDismiss = { showTemplatePicker = false }
        )
    }
}
