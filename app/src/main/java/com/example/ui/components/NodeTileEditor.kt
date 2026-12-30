package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PromptTemplateEntity
import com.example.model.NodeCategory
import com.example.model.NodeInputValue
import com.example.model.ServerModelCatalog
import com.example.model.WorkflowNode
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.StatusEmerald
import kotlin.math.roundToInt
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkflowNodeTileCard(
    node: WorkflowNode,
    modelCatalog: ServerModelCatalog,
    isExecuting: Boolean,
    isCached: Boolean,
    onUpdateInput: (String, NodeInputValue) -> Unit,
    onOpenTemplatePicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = node.category.accentColor()
    val editableInputs = remember(node.inputs) {
        node.inputs.entries.filter { it.value !is NodeInputValue.LinkVal }
    }
    val linkCount = remember(node.inputs) {
        node.inputs.values.count { it is NodeInputValue.LinkVal }
    }

    var activeDropdownKey by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("node_tile_${node.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isExecuting) 1.75.dp else 1.dp,
            color = if (isExecuting) CyberCyan else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Node header strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = node.category.icon(),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = node.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "#${node.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${node.classType}${if (linkCount > 0) " • $linkCount linked" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isExecuting) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CyberCyan.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "RUNNING",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (isCached) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Cached node",
                        tint = StatusEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                } else if (node.category == NodeCategory.PROMPT) {
                    Surface(
                        onClick = onOpenTemplatePicker,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.testTag("open_templates_from_node_${node.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoFixHigh,
                                contentDescription = "Insert prompt template",
                                tint = CyberCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Templates",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (editableInputs.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Pass-through node (${linkCount} connected socket${if (linkCount == 1) "" else "s"})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(12.dp))

                // Quick aspect ratio presets for EmptyLatentImage
                if (node.inputs.containsKey("width") && node.inputs.containsKey("height")) {
                    val curW = node.intInput("width", 1024L).toInt()
                    val curH = node.intInput("height", 1024L).toInt()
                    val presets = listOf(
                        Triple("1:1", 1024, 1024),
                        Triple("3:4", 832, 1216),
                        Triple("4:3", 1216, 832),
                        Triple("16:9", 1344, 768),
                        Triple("512", 512, 512)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        presets.forEach { (label, w, h) ->
                            val selected = curW == w && curH == h
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onUpdateInput("width", NodeInputValue.IntVal(w.toLong()))
                                    onUpdateInput("height", NodeInputValue.IntVal(h.toLong()))
                                },
                                label = {
                                    Text(
                                        text = "$label ($w×$h)",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = CyberCyan
                                )
                            )
                        }
                    }
                }

                // Live Model Preview Card inside Model / LoRA Loader nodes
                val modelKey = when {
                    node.inputs.containsKey("ckpt_name") -> "ckpt_name"
                    node.inputs.containsKey("lora_name") -> "lora_name"
                    node.inputs.containsKey("vae_name") -> "vae_name"
                    else -> null
                }
                if (modelKey != null) {
                    val selectedModel = node.stringInput(modelKey)
                    val availableList = modelCatalog.optionsFor(node.classType, modelKey)
                    val isVerifiedOnServer = availableList.isNotEmpty() && selectedModel in availableList
                    LiveModelPreviewBanner(
                        modelName = selectedModel,
                        availableCount = availableList.size,
                        isVerifiedOnServer = isVerifiedOnServer,
                        onSelectModel = { activeDropdownKey = modelKey }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    editableInputs.forEach { (key, value) ->
                        // Skip model key if already presented with LiveModelPreviewBanner & picker, unless user wants manual edit
                        if (key == modelKey) return@forEach

                        val options = modelCatalog.optionsFor(node.classType, key)
                        NodeInputFieldRow(
                            nodeId = node.id,
                            inputKey = key,
                            value = value,
                            options = options,
                            onValueChange = { onUpdateInput(key, it) },
                            onOpenSelector = { activeDropdownKey = key }
                        )
                    }
                }
            }
        }
    }

    // Searchable Bottom Sheet Selector for Checkpoints, LoRAs, Samplers, Schedulers, etc.
    val pickerKey = activeDropdownKey
    if (pickerKey != null) {
        val options = modelCatalog.optionsFor(node.classType, pickerKey)
        val currentVal = node.stringInput(pickerKey)
        OptionPickerBottomSheet(
            title = formatInputLabel(pickerKey),
            currentValue = currentVal,
            options = options,
            onSelect = { chosen ->
                onUpdateInput(pickerKey, NodeInputValue.StringVal(chosen))
                activeDropdownKey = null
            },
            onDismiss = { activeDropdownKey = null }
        )
    }
}

@Composable
private fun LiveModelPreviewBanner(
    modelName: String,
    availableCount: Int,
    isVerifiedOnServer: Boolean,
    onSelectModel: () -> Unit
) {
    val arch = inferModelArchitecture(modelName)
    val cleanTitle = modelName.substringAfterLast('/').substringAfterLast('\\')
    val subfolder = modelName.substringBeforeLast('/', "").ifBlank {
        modelName.substringBeforeLast('\\', "")
    }

    Surface(
        onClick = onSelectModel,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ElectricCobalt.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_selector_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = arch.take(4),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = CyberCyan
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = arch,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                    if (availableCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isVerifiedOnServer) StatusEmerald else ElectricCobalt)
                        )
                        Text(
                            text = if (isVerifiedOnServer) {
                                "On Server ($availableCount available)"
                            } else {
                                "$availableCount server models"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = cleanTitle.ifBlank { "Tap to select model" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subfolder.isNotBlank()) {
                    Text(
                        text = subfolder,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = "Choose model",
                tint = CyberCyan
            )
        }
    }
}

@Composable
private fun NodeInputFieldRow(
    nodeId: String,
    inputKey: String,
    value: NodeInputValue,
    options: List<String>,
    onValueChange: (NodeInputValue) -> Unit,
    onOpenSelector: () -> Unit
) {
    val label = formatInputLabel(inputKey)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CyberCyan,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
    )

    when {
        options.isNotEmpty() && value is NodeInputValue.StringVal -> {
            Surface(
                onClick = onOpenSelector,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dropdown_${nodeId}_$inputKey")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = value.value,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "Select $label",
                        tint = CyberCyan
                    )
                }
            }
        }

        inputKey == "steps" && value is NodeInputValue.IntVal -> {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${value.value} steps", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                }
                Slider(
                    value = value.value.toFloat().coerceIn(1f, 80f),
                    onValueChange = { onValueChange(NodeInputValue.IntVal(it.roundToInt().toLong())) },
                    valueRange = 1f..80f,
                    colors = SliderDefaults.colors(
                        thumbColor = CyberCyan,
                        activeTrackColor = ElectricCobalt,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    modifier = Modifier.testTag("slider_${nodeId}_steps")
                )
            }
        }

        inputKey == "cfg" && value is NodeInputValue.FloatVal -> {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("CFG Guidance Scale", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(String.format("%.1f", value.value), style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                }
                Slider(
                    value = value.value.toFloat().coerceIn(1f, 20f),
                    onValueChange = {
                        val snapped = (it * 2f).roundToInt() / 2.0
                        onValueChange(NodeInputValue.FloatVal(snapped))
                    },
                    valueRange = 1f..20f,
                    colors = SliderDefaults.colors(
                        thumbColor = CyberCyan,
                        activeTrackColor = ElectricCobalt,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    modifier = Modifier.testTag("slider_${nodeId}_cfg")
                )
            }
        }

        (inputKey == "denoise" || inputKey.startsWith("strength")) && value is NodeInputValue.FloatVal -> {
            val maxRange = if (inputKey == "denoise") 1f else 2f
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(String.format("%.2f", value.value), style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                }
                Slider(
                    value = value.value.toFloat().coerceIn(0f, maxRange),
                    onValueChange = {
                        val snapped = (it * 20f).roundToInt() / 20.0
                        onValueChange(NodeInputValue.FloatVal(snapped))
                    },
                    valueRange = 0f..maxRange,
                    colors = SliderDefaults.colors(
                        thumbColor = CyberCyan,
                        activeTrackColor = ElectricCobalt,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                )
            }
        }

        inputKey == "seed" && value is NodeInputValue.IntVal -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = value.value.toString(),
                    onValueChange = { text ->
                        text.toLongOrNull()?.let { onValueChange(NodeInputValue.IntVal(it)) }
                    },
                    label = { Text("Seed") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_${nodeId}_seed")
                )
                IconButton(
                    onClick = {
                        onValueChange(NodeInputValue.IntVal(Random.nextLong(1L, 9_999_999_999L)))
                    },
                    modifier = Modifier.testTag("randomize_seed_${nodeId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Casino,
                        contentDescription = stringResource(R.string.cd_randomize_seed),
                        tint = CyberCyan,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        value is NodeInputValue.BoolVal -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Switch(
                    checked = value.value,
                    onCheckedChange = { onValueChange(NodeInputValue.BoolVal(it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = ElectricCobalt
                    )
                )
            }
        }

        value is NodeInputValue.IntVal -> {
            OutlinedTextField(
                value = value.value.toString(),
                onValueChange = { text ->
                    text.toLongOrNull()?.let { onValueChange(NodeInputValue.IntVal(it)) }
                },
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        value is NodeInputValue.FloatVal -> {
            var draft by remember(value.value) { mutableStateOf(value.value.toString()) }
            OutlinedTextField(
                value = draft,
                onValueChange = { text ->
                    draft = text
                    text.toDoubleOrNull()?.let { onValueChange(NodeInputValue.FloatVal(it)) }
                },
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        value is NodeInputValue.StringVal -> {
            val isPromptText = inputKey == "text" || value.value.length > 48
            OutlinedTextField(
                value = value.value,
                onValueChange = { onValueChange(NodeInputValue.StringVal(it)) },
                label = { Text(label) },
                minLines = if (isPromptText) 3 else 1,
                maxLines = if (isPromptText) 6 else 1,
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_${nodeId}_$inputKey")
            )
        }

        else -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionPickerBottomSheet(
    title: String,
    currentValue: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var customEntry by remember(currentValue) { mutableStateOf(currentValue) }

    val filtered = remember(options, searchQuery) {
        if (searchQuery.isBlank()) options
        else options.filter { it.contains(searchQuery, ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Select $title",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (options.isNotEmpty()) {
                    "${options.size} live options fetched from ComfyUI server"
                } else {
                    "Connect to a ComfyUI server to populate live models, or type a filename below"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (options.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search $title...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered) { option ->
                        val selected = option == currentValue
                        Surface(
                            onClick = { onSelect(option) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) CyberCyan else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.substringAfterLast('/').substringAfterLast('\\'),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val arch = inferModelArchitecture(option)
                                    if (title.contains("Checkpoint", true) || title.contains("Lora", true)) {
                                        Text(
                                            text = "$arch • $option",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = CyberCyan
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customEntry,
                    onValueChange = { customEntry = it },
                    label = { Text("Manual value") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    onClick = { if (customEntry.isNotBlank()) onSelect(customEntry.trim()) },
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricCobalt
                ) {
                    Text(
                        text = "Use",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickTemplatePickerSheet(
    templates: List<PromptTemplateEntity>,
    onApply: (PromptTemplateEntity, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Insert Prompt Template",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Replace or append curated positive & negative prompts into your workflow.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(templates, key = { it.id }) { tmpl ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tmpl.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = tmpl.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberCyan
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = tmpl.positivePrompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = { onApply(tmpl, false) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = ElectricCobalt
                                ) {
                                    Text(
                                        text = "Replace Prompt",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                                Surface(
                                    onClick = { onApply(tmpl, true) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "Append",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun formatInputLabel(key: String): String {
    return when (key) {
        "ckpt_name" -> "Checkpoint Model"
        "lora_name" -> "LoRA Model"
        "vae_name" -> "VAE Model"
        "sampler_name" -> "Sampler"
        "scheduler" -> "Scheduler"
        "cfg" -> "CFG Scale"
        "filename_prefix" -> "Filename Prefix"
        "batch_size" -> "Batch Size"
        "strength_model" -> "Model Strength"
        "strength_clip" -> "CLIP Strength"
        "upscale_method" -> "Upscale Method"
        else -> key.split("_").joinToString(" ") { part ->
            part.replaceFirstChar { it.uppercase() }
        }
    }
}
