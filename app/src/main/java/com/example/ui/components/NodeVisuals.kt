package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subject
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ComfyImageRef
import com.example.model.ConnectionStatus
import com.example.model.ExecutionState
import com.example.model.NodeCategory
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.SlotClipAmber
import com.example.ui.theme.SlotConditioningCyan
import com.example.ui.theme.SlotGenericSlate
import com.example.ui.theme.SlotImageEmerald
import com.example.ui.theme.SlotLatentViolet
import com.example.ui.theme.SlotModelBlue
import com.example.ui.theme.SlotVaeRose
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberContainer
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldContainer
import com.example.ui.theme.StatusRose
import com.example.ui.theme.StatusRoseContainer

fun NodeCategory.accentColor(): Color = when (this) {
    NodeCategory.MODEL -> SlotModelBlue
    NodeCategory.LORA -> SlotClipAmber
    NodeCategory.PROMPT -> SlotConditioningCyan
    NodeCategory.LATENT -> SlotLatentViolet
    NodeCategory.SAMPLER -> ElectricCobalt
    NodeCategory.VAE -> SlotVaeRose
    NodeCategory.OUTPUT -> SlotImageEmerald
    NodeCategory.UTILITY -> SlotGenericSlate
}

fun NodeCategory.icon(): ImageVector = when (this) {
    NodeCategory.MODEL -> Icons.Filled.Memory
    NodeCategory.LORA -> Icons.Filled.Layers
    NodeCategory.PROMPT -> Icons.Filled.Subject
    NodeCategory.LATENT -> Icons.Outlined.AspectRatio
    NodeCategory.SAMPLER -> Icons.Filled.Tune
    NodeCategory.VAE -> Icons.Filled.Grain
    NodeCategory.OUTPUT -> Icons.Filled.Image
    NodeCategory.UTILITY -> Icons.Filled.Hub
}

fun slotTypeColor(slotType: String): Color = when (slotType.uppercase()) {
    "MODEL" -> SlotModelBlue
    "CLIP" -> SlotClipAmber
    "VAE" -> SlotVaeRose
    "CONDITIONING" -> SlotConditioningCyan
    "LATENT" -> SlotLatentViolet
    "IMAGE" -> SlotImageEmerald
    else -> SlotGenericSlate
}

fun inferModelArchitecture(modelFilename: String): String {
    val lower = modelFilename.lowercase()
    return when {
        "flux" in lower -> "FLUX"
        "sd3" in lower -> "SD 3.5"
        "xl" in lower || "juggernaut" in lower || "pony" in lower || "realvis" in lower -> "SDXL"
        "v1-5" in lower || "1.5" in lower || "dreamshaper_8" in lower -> "SD 1.5"
        "cascade" in lower -> "Cascade"
        "lora" in lower -> "LoRA"
        else -> "Checkpoint"
    }
}

@Composable
fun ConnectionStatusPill(
    status: ConnectionStatus,
    serverUrl: String,
    queueRemaining: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dotColor by animateColorAsState(
        targetValue = when (status) {
            ConnectionStatus.CONNECTED -> StatusEmerald
            ConnectionStatus.CONNECTING, ConnectionStatus.RECONNECTING -> StatusAmber
            ConnectionStatus.ERROR -> StatusRose
            ConnectionStatus.DISCONNECTED -> SlotGenericSlate
        },
        label = "conn_dot"
    )
    val bgColor = when (status) {
        ConnectionStatus.CONNECTED -> StatusEmeraldContainer.copy(alpha = 0.75f)
        ConnectionStatus.CONNECTING, ConnectionStatus.RECONNECTING -> StatusAmberContainer.copy(alpha = 0.75f)
        ConnectionStatus.ERROR -> StatusRoseContainer.copy(alpha = 0.75f)
        ConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val statusText = when (status) {
        ConnectionStatus.CONNECTED -> if (queueRemaining > 0) "WS Live • Q:$queueRemaining" else "WS Live"
        ConnectionStatus.CONNECTING -> stringResource(R.string.status_connecting)
        ConnectionStatus.RECONNECTING -> stringResource(R.string.status_reconnecting)
        ConnectionStatus.ERROR -> stringResource(R.string.status_error)
        ConnectionStatus.DISCONNECTED -> stringResource(R.string.status_disconnected)
    }
    val shortHost = serverUrl
        .removePrefix("http://")
        .removePrefix("https://")
        .substringBefore("/")
        .ifBlank { "Set Server" }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = bgColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
        modifier = modifier.testTag("server_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = shortHost,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (status == ConnectionStatus.CONNECTED) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                contentDescription = stringResource(R.string.cd_server_settings),
                tint = dotColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun LiveExecutionPreviewCard(
    executionState: ExecutionState,
    connectionStatus: ConnectionStatus,
    latestImageUrl: String?,
    latestImageRef: ComfyImageRef?,
    activeModelName: String,
    onRunClick: () -> Unit,
    onInterruptClick: () -> Unit,
    onExportLatest: () -> Unit,
    onExportLivePreview: () -> Unit,
    onOpenServerSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = executionState.progressFraction,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "ws_progress"
    )
    val pulseTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    val previewPlaceholder = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_canvas_1798606639881)
    } else null

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_preview_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (executionState.isRunning) 1.5.dp else 1.dp,
            color = if (executionState.isRunning) {
                CyberCyan.copy(alpha = pulseAlpha)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Live Preview Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                val liveBmp = executionState.livePreviewBitmap
                when {
                    executionState.isRunning && liveBmp != null -> {
                        Image(
                            bitmap = liveBmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_live_preview),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    latestImageUrl != null -> {
                        AsyncImage(
                            model = latestImageUrl,
                            contentDescription = stringResource(R.string.cd_live_preview),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    liveBmp != null -> {
                        Image(
                            bitmap = liveBmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_live_preview),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        AsyncImage(
                            model = R.drawable.img_studio_canvas_1798606639881,
                            contentDescription = null,
                            placeholder = previewPlaceholder,
                            error = previewPlaceholder,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0x66060B16),
                                            Color(0xCC060B16)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (connectionStatus == ConnectionStatus.CONNECTED) {
                                    "Live WebSocket Preview Ready"
                                } else {
                                    "Connect Your ComfyUI Server"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (connectionStatus == ConnectionStatus.CONNECTED) {
                                    "Intermediate latent frames stream here in real time while sampling."
                                } else {
                                    "Tap the server pill above to connect via WebSocket & REST API."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (connectionStatus != ConnectionStatus.CONNECTED) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    onClick = onOpenServerSettings,
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    border = BorderStroke(1.dp, ElectricCobalt.copy(alpha = 0.5f)),
                                    modifier = Modifier.testTag("preview_configure_server_btn")
                                ) {
                                    Text(
                                        text = "Configure Endpoint",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Top overlay badges: Live Stream Telemetry + Active Model Preview badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xCC060B16),
                        border = BorderStroke(
                            1.dp,
                            if (executionState.isRunning) CyberCyan else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            executionState.isRunning -> CyberCyan.copy(alpha = pulseAlpha)
                                            executionState.errorMessage != null -> StatusRose
                                            latestImageUrl != null -> StatusEmerald
                                            else -> SlotGenericSlate
                                        }
                                    )
                            )
                            Text(
                                text = when {
                                    executionState.isRunning && executionState.maxSteps > 0 ->
                                        "LIVE ${executionState.progressPercent}% • ${executionState.step}/${executionState.maxSteps}"
                                    executionState.isRunning -> "STREAMING"
                                    latestImageRef != null -> "OUTPUT READY"
                                    else -> "LIVE MONITOR"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (activeModelName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xCC0F1A30),
                            border = BorderStroke(1.dp, SlotModelBlue.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = inferModelArchitecture(activeModelName),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = CyberCyan
                                )
                                Text(
                                    text = activeModelName.substringAfterLast('/').substringAfterLast('\\')
                                        .removeSuffix(".safetensors").removeSuffix(".ckpt"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(96.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom gradient telemetry bar when running
                if (executionState.isRunning || executionState.errorMessage != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color(0xE6060B16))
                                )
                            )
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = executionState.errorMessage ?: executionState.statusHeadline,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (executionState.errorMessage != null) StatusRose else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (executionState.maxSteps > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${executionState.progressPercent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyberCyan
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        if (executionState.isRunning) {
                            if (executionState.maxSteps > 0) {
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = CyberCyan,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = ElectricCobalt,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                            }
                        }
                    }
                }
            }

            // Action strip below viewport
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = if (executionState.isRunning) onInterruptClick else onRunClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (executionState.isRunning) StatusRose else ElectricCobalt,
                        contentColor = if (executionState.isRunning) Color.White else MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("run_workflow_button")
                ) {
                    Icon(
                        imageVector = if (executionState.isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (executionState.isRunning) {
                            stringResource(R.string.action_interrupt)
                        } else {
                            stringResource(R.string.action_run_workflow)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (latestImageRef != null || executionState.livePreviewBitmap != null) {
                    FilledTonalIconButton(
                        onClick = if (latestImageRef != null) onExportLatest else onExportLivePreview,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = CyberCyan
                        ),
                        modifier = Modifier.testTag("export_latest_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = stringResource(R.string.action_export_device),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
