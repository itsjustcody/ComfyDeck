package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PromptTemplateEntity
import com.example.model.NodeInputValue
import com.example.model.WorkflowNode
import com.example.ui.components.QuickTemplatePickerSheet
import com.example.ui.components.WorkflowNodeTileCard
import com.example.ui.components.accentColor
import com.example.ui.components.icon
import com.example.ui.components.slotTypeColor
import com.example.ui.theme.BlueprintOutlineSubtle
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.viewmodel.ComfyDeckUiState
import kotlin.math.roundToInt

private const val NODE_CARD_WIDTH_DP = 236f
private const val NODE_CARD_HEIGHT_DP = 152f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphGridScreen(
    uiState: ComfyDeckUiState,
    onRunWorkflow: () -> Unit,
    onInterrupt: () -> Unit,
    onUpdateNodeInput: (String, String, NodeInputValue) -> Unit,
    onMoveNode: (String, Float, Float) -> Unit,
    onAutoLayout: () -> Unit,
    onOpenWorkflowSheet: () -> Unit,
    onApplyTemplate: (PromptTemplateEntity, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableFloatStateOf(0.88f) }
    var panOffset by remember { mutableStateOf(Offset(24f, 40f)) }
    var inspectedNodeId by remember { mutableStateOf<String?>(null) }
    var showTemplatePicker by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val workflow = uiState.activeWorkflow
    val execution = uiState.executionState
    val nodeLookup = remember(workflow.nodes) { workflow.nodes.associateBy { it.id } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightVoid)
            .clipToBounds()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(0.45f, 1.85f)
                    scale = newScale
                    panOffset += pan
                }
            }
            .testTag("full_grid_graph_canvas")
    ) {
        // 1. Blueprint Grid Background + Cubic Bezier Node Connections
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minorStep = 36f * scale
            val majorStep = minorStep * 4f
            if (minorStep >= 10f) {
                val startX = panOffset.x % minorStep
                var x = startX
                while (x < size.width) {
                    drawLine(
                        color = BlueprintOutlineSubtle.copy(alpha = 0.45f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1f
                    )
                    x += minorStep
                }
                val startY = panOffset.y % minorStep
                var y = startY
                while (y < size.height) {
                    drawLine(
                        color = BlueprintOutlineSubtle.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += minorStep
                }
            }

            if (majorStep >= 40f) {
                val startX = panOffset.x % majorStep
                var x = startX
                while (x < size.width) {
                    drawLine(
                        color = ElectricCobalt.copy(alpha = 0.16f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.5f
                    )
                    x += majorStep
                }
                val startY = panOffset.y % majorStep
                var y = startY
                while (y < size.height) {
                    drawLine(
                        color = ElectricCobalt.copy(alpha = 0.16f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.5f
                    )
                    y += majorStep
                }
            }

            // Draw Bezier noodles between connected nodes
            val cardWidthPx = with(density) { NODE_CARD_WIDTH_DP.dp.toPx() }
            val cardHeightPx = with(density) { NODE_CARD_HEIGHT_DP.dp.toPx() }

            workflow.connections.forEachIndexed { idx, conn ->
                val src = nodeLookup[conn.fromNodeId] ?: return@forEachIndexed
                val dst = nodeLookup[conn.toNodeId] ?: return@forEachIndexed

                val srcX = with(density) { src.gridX.dp.toPx() } * scale + panOffset.x + cardWidthPx * scale
                val srcY = with(density) { src.gridY.dp.toPx() } * scale + panOffset.y +
                    (cardHeightPx * (0.38f + (conn.fromSlotIndex % 3) * 0.18f)) * scale

                val dstX = with(density) { dst.gridX.dp.toPx() } * scale + panOffset.x
                val dstY = with(density) { dst.gridY.dp.toPx() } * scale + panOffset.y +
                    (cardHeightPx * (0.35f + (idx % 4) * 0.14f)) * scale

                val controlSpan = ((dstX - srcX).coerceAtLeast(90f * scale)) * 0.52f
                val path = Path().apply {
                    moveTo(srcX, srcY)
                    cubicTo(
                        srcX + controlSpan, srcY,
                        dstX - controlSpan, dstY,
                        dstX, dstY
                    )
                }

                val isHot = execution.isRunning &&
                    (execution.activeNodeId == conn.toNodeId || execution.activeNodeId == conn.fromNodeId)
                val wireColor = slotTypeColor(conn.slotType)

                // Soft glow under active link
                if (isHot) {
                    drawPath(
                        path = path,
                        color = wireColor.copy(alpha = 0.35f),
                        style = Stroke(width = 8f * scale, cap = StrokeCap.Round)
                    )
                }
                drawPath(
                    path = path,
                    color = wireColor.copy(alpha = if (isHot) 1f else 0.72f),
                    style = Stroke(width = (if (isHot) 3.4f else 2.2f) * scale, cap = StrokeCap.Round)
                )
                drawCircle(color = wireColor, radius = 4.5f * scale, center = Offset(srcX, srcY))
                drawCircle(color = wireColor, radius = 4.5f * scale, center = Offset(dstX, dstY))
            }
        }

        // 2. Positioned & Draggable Graph Node Cards
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    translationX = panOffset.x,
                    translationY = panOffset.y,
                    scaleX = scale,
                    scaleY = scale,
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                )
        ) {
            workflow.nodes.forEach { node ->
                val isExecuting = execution.isRunning && execution.activeNodeId == node.id
                val isCached = node.id in execution.cachedNodeIds
                val pxX = with(density) { node.gridX.dp.toPx() }.roundToInt()
                val pxY = with(density) { node.gridY.dp.toPx() }.roundToInt()

                GraphNodeTile(
                    node = node,
                    isExecuting = isExecuting,
                    isCached = isCached,
                    progressFraction = if (isExecuting) execution.progressFraction else 0f,
                    stepText = if (isExecuting && execution.maxSteps > 0) {
                        "${execution.step}/${execution.maxSteps} (${execution.progressPercent}%)"
                    } else null,
                    onClick = { inspectedNodeId = node.id },
                    onDragDelta = { dxDp, dyDp ->
                        onMoveNode(node.id, node.gridX + dxDp, node.gridY + dyDp)
                    },
                    modifier = Modifier.offset { IntOffset(pxX, pxY) }
                )
            }
        }

        // 3. Floating Top Workflow Pill & Controls
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onOpenWorkflowSheet,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.testTag("graph_workflow_pill")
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
                    Column {
                        Text(
                            text = workflow.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${workflow.nodes.size} nodes • Tap node to edit • Drag to arrange",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 4. Floating Live Preview PiP Overlay when WebSocket streams frames
        if (execution.isRunning || execution.livePreviewBitmap != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, if (execution.isRunning) CyberCyan else MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
                    .width(156.dp)
                    .testTag("graph_live_pip")
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    val bmp = execution.livePreviewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_live_preview),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Text(
                        text = if (execution.isRunning && execution.maxSteps > 0) {
                            "LIVE ${execution.progressPercent}% (${execution.step}/${execution.maxSteps})"
                        } else {
                            execution.statusHeadline
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (execution.isRunning && execution.maxSteps > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { execution.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = CyberCyan,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    }
                }
            }
        }

        // 5. Floating Canvas Viewport Controls + Run FAB
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { scale = (scale * 1.18f).coerceAtMost(1.85f) },
                        modifier = Modifier.testTag("graph_zoom_in")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_zoom_in), tint = CyberCyan)
                    }
                    IconButton(
                        onClick = { scale = (scale / 1.18f).coerceAtLeast(0.45f) },
                        modifier = Modifier.testTag("graph_zoom_out")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.cd_zoom_out), tint = CyberCyan)
                    }
                    IconButton(
                        onClick = {
                            scale = 0.85f
                            panOffset = Offset(24f, 40f)
                        },
                        modifier = Modifier.testTag("graph_reset_view")
                    ) {
                        Icon(Icons.Filled.CenterFocusStrong, contentDescription = stringResource(R.string.cd_reset_view), tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(
                        onClick = onAutoLayout,
                        modifier = Modifier.testTag("graph_auto_layout")
                    ) {
                        Icon(Icons.Filled.AutoAwesomeMosaic, contentDescription = stringResource(R.string.cd_auto_layout), tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            FloatingActionButton(
                onClick = if (execution.isRunning) onInterrupt else onRunWorkflow,
                containerColor = if (execution.isRunning) StatusRose else ElectricCobalt,
                contentColor = if (execution.isRunning) Color.White else MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("graph_run_fab")
            ) {
                Icon(
                    imageVector = if (execution.isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.action_run_workflow)
                )
            }
        }
    }

    // Node Inspector Bottom Sheet when tapping any node on the full grid
    val activeInspectedNode = workflow.nodes.find { it.id == inspectedNodeId }
    if (activeInspectedNode != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { inspectedNodeId = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp)
            ) {
                Text(
                    text = "Node Inspector",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
                Spacer(modifier = Modifier.height(8.dp))
                WorkflowNodeTileCard(
                    node = activeInspectedNode,
                    modelCatalog = uiState.modelCatalog,
                    isExecuting = execution.isRunning && execution.activeNodeId == activeInspectedNode.id,
                    isCached = activeInspectedNode.id in execution.cachedNodeIds,
                    onUpdateInput = { key, value -> onUpdateNodeInput(activeInspectedNode.id, key, value) },
                    onOpenTemplatePicker = { showTemplatePicker = true }
                )
            }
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

@Composable
private fun GraphNodeTile(
    node: WorkflowNode,
    isExecuting: Boolean,
    isCached: Boolean,
    progressFraction: Float,
    stepText: String?,
    onClick: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = node.category.accentColor()
    val density = LocalDensity.current
    val previewParams = remember(node.inputs) {
        node.inputs.entries
            .filter { it.value !is NodeInputValue.LinkVal }
            .take(3)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isExecuting) 2.dp else 1.2.dp,
            color = when {
                isExecuting -> CyberCyan
                isCached -> StatusEmerald.copy(alpha = 0.7f)
                else -> accent.copy(alpha = 0.55f)
            }
        ),
        shadowElevation = if (isExecuting) 10.dp else 4.dp,
        modifier = modifier
            .width(NODE_CARD_WIDTH_DP.dp)
            .height(NODE_CARD_HEIGHT_DP.dp)
            .pointerInput(node.id) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val dxDp = with(density) { dragAmount.x.toDp().value }
                    val dyDp = with(density) { dragAmount.y.toDp().value }
                    onDragDelta(dxDp, dyDp)
                }
            }
            .testTag("graph_node_${node.id}")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Colored header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accent.copy(alpha = 0.22f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = node.category.icon(),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = node.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "#${node.id}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (previewParams.isEmpty()) {
                    Text(
                        text = node.classType,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    previewParams.forEach { (k, v) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = k.replace("_", " "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = v.asDisplayString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (isExecuting) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    if (stepText != null) {
                        Text(
                            text = stepText,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan
                        )
                    }
                    LinearProgressIndicator(
                        progress = { if (progressFraction > 0f) progressFraction else 0.35f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = CyberCyan,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isCached) StatusEmerald else accent.copy(alpha = 0.7f))
                    )
                    Text(
                        text = "Tap to configure",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
