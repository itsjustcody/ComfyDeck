package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.screens.GraphGridScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.sheets.ServerConnectionBottomSheet
import com.example.ui.sheets.WorkflowManagerBottomSheet
import com.example.ui.theme.ComfyDeckTheme
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.MidnightVoid
import com.example.viewmodel.ComfyDeckViewModel
import com.example.viewmodel.MainTab
import com.example.viewmodel.UiEffect

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            ComfyDeckTheme {
                ComfyDeckApp()
            }
        }
    }
}

private data class NavItemSpec(
    val tab: MainTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun ComfyDeckApp(
    viewModel: ComfyDeckViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showServerSheet by remember { mutableStateOf(false) }
    var showWorkflowSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is UiEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.text)
                }
                is UiEffect.LaunchShareIntent -> {
                    val chooser = Intent.createChooser(effect.intent, "Share ComfyUI Render")
                    context.startActivity(chooser)
                }
            }
        }
    }

    BackHandler(enabled = uiState.selectedTab != MainTab.STUDIO) {
        viewModel.selectTab(MainTab.STUDIO)
    }

    val navItems = remember {
        listOf(
            NavItemSpec(MainTab.STUDIO, R.string.nav_studio, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
            NavItemSpec(MainTab.GRAPH, R.string.nav_graph, Icons.Filled.AccountTree, Icons.Outlined.AccountTree),
            NavItemSpec(MainTab.HISTORY, R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
            NavItemSpec(MainTab.TEMPLATES, R.string.nav_templates, Icons.Filled.AutoFixHigh, Icons.Outlined.AutoFixHigh)
        )
    }

    val latestOutputRef = uiState.executionState.latestOutputImages.firstOrNull()
    val latestOutputUrl = remember(latestOutputRef, uiState.settings.serverUrl) {
        latestOutputRef?.let { viewModel.buildImageUrl(it) }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightVoid)
    ) {
        val useNavRail = maxWidth >= 720.dp

        Scaffold(
            containerColor = MidnightVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                ComfyDeckTopBar(
                    connectionStatus = uiState.connectionStatus,
                    serverUrl = uiState.settings.serverUrl,
                    queueRemaining = uiState.executionState.queueRemaining,
                    onServerClick = { showServerSheet = true }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = DeepNavySurface,
                        tonalElevation = 0.dp
                    ) {
                        navItems.forEach { item ->
                            val selected = uiState.selectedTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyberCyan,
                                    selectedTextColor = CyberCyan,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${item.tab.route}")
                            )
                        }
                    }
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        actionColor = CyberCyan,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = DeepNavySurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { item ->
                            val selected = uiState.selectedTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyberCyan,
                                    selectedTextColor = CyberCyan,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_rail_${item.tab.route}")
                            )
                        }
                    }
                }

                Crossfade(
                    targetState = uiState.selectedTab,
                    animationSpec = tween(durationMillis = 180),
                    label = "tab_crossfade",
                    modifier = Modifier.weight(1f)
                ) { activeTab ->
                    when (activeTab) {
                        MainTab.STUDIO -> StudioScreen(
                            uiState = uiState,
                            latestImageUrl = latestOutputUrl,
                            latestImageRef = latestOutputRef,
                            onRunWorkflow = viewModel::runActiveWorkflow,
                            onInterrupt = viewModel::interruptExecution,
                            onUpdateNodeInput = viewModel::updateNodeInput,
                            onOpenWorkflowSheet = { showWorkflowSheet = true },
                            onOpenServerSheet = { showServerSheet = true },
                            onSwitchToGraphView = { viewModel.selectTab(MainTab.GRAPH) },
                            onRefreshModels = { viewModel.refreshServerMetadata(silent = false) },
                            onToggleAutoSeed = viewModel::setAutoRandomizeSeed,
                            onApplyTemplate = { tmpl, append ->
                                viewModel.applyPromptTemplate(tmpl, append = append, switchToStudio = false)
                            },
                            onExportLatest = {
                                latestOutputRef?.let { viewModel.exportImageRefToGallery(it) }
                            },
                            onExportLivePreview = { viewModel.exportLivePreviewToGallery() }
                        )

                        MainTab.GRAPH -> GraphGridScreen(
                            uiState = uiState,
                            onRunWorkflow = viewModel::runActiveWorkflow,
                            onInterrupt = viewModel::interruptExecution,
                            onUpdateNodeInput = viewModel::updateNodeInput,
                            onMoveNode = viewModel::updateNodePosition,
                            onAutoLayout = viewModel::autoLayoutActiveWorkflow,
                            onOpenWorkflowSheet = { showWorkflowSheet = true },
                            onApplyTemplate = { tmpl, append ->
                                viewModel.applyPromptTemplate(tmpl, append = append, switchToStudio = false)
                            }
                        )

                        MainTab.HISTORY -> HistoryScreen(
                            uiState = uiState,
                            buildImageUrl = viewModel::buildHistoryImageUrl,
                            onSyncHistory = { viewModel.syncHistoryFromServer(silent = false) },
                            onToggleFavorite = viewModel::toggleHistoryFavorite,
                            onDeleteItem = viewModel::deleteHistoryItem,
                            onReuseSettings = viewModel::reuseHistorySettings,
                            onExportToGallery = viewModel::exportHistoryImageToGallery,
                            onExportToCustomUri = viewModel::exportHistoryImageToCustomUri,
                            onShareImage = viewModel::shareHistoryImage
                        )

                        MainTab.TEMPLATES -> TemplatesScreen(
                            uiState = uiState,
                            onApplyTemplate = { tmpl, append ->
                                viewModel.applyPromptTemplate(tmpl, append = append, switchToStudio = true)
                            },
                            onSaveTemplate = viewModel::savePromptTemplate,
                            onToggleFavorite = viewModel::toggleTemplateFavorite,
                            onDeleteTemplate = viewModel::deletePromptTemplate
                        )
                    }
                }
            }
        }
    }

    if (showServerSheet) {
        ServerConnectionBottomSheet(
            uiState = uiState,
            onConnect = { url, auth, name ->
                viewModel.connectToServer(url, auth, name)
            },
            onDisconnect = viewModel::disconnectServer,
            onTestConnection = viewModel::testServerConnection,
            onDeleteProfile = viewModel::deleteServerProfile,
            onClearQueue = viewModel::clearServerQueue,
            onSelectExportFormat = viewModel::setExportFormat,
            onDismiss = { showServerSheet = false }
        )
    }

    if (showWorkflowSheet) {
        WorkflowManagerBottomSheet(
            uiState = uiState,
            onSelectWorkflow = viewModel::selectSavedWorkflow,
            onImportWorkflowJson = viewModel::importWorkflowJson,
            onDeleteWorkflow = viewModel::deleteSavedWorkflow,
            onDismiss = { showWorkflowSheet = false }
        )
    }
}

@Composable
private fun ComfyDeckTopBar(
    connectionStatus: com.example.model.ConnectionStatus,
    serverUrl: String,
    queueRemaining: Int,
    onServerClick: () -> Unit
) {
    Surface(
        color = DeepNavySurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(listOf(ElectricCobalt, CyberCyan))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountTree,
                        contentDescription = null,
                        tint = MidnightVoid,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "ComfyUI Mobile Studio",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                }
            }

            ConnectionStatusPill(
                status = connectionStatus,
                serverUrl = serverUrl,
                queueRemaining = queueRemaining,
                onClick = onServerClick
            )
        }
    }
}
