package com.example.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.network.DropThingApiService
import com.example.di.DropThingAppContainer
import com.example.ui.screens.DriveScreen
import com.example.ui.screens.FolderDetailScreen
import com.example.ui.screens.QuickDropScreen
import com.example.ui.screens.QuickShareOverlay
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.UnlockScreen
import com.example.ui.theme.DropThingTheme
import com.example.ui.viewmodel.DriveViewModel
import com.example.ui.viewmodel.PendingSharePayload
import com.example.ui.viewmodel.QuickDropViewModel
import com.example.ui.viewmodel.UnlockViewModel
import kotlinx.coroutines.launch

enum class DropThingTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    UNLOCK("Unlock", Icons.Filled.LockOpen, Icons.Outlined.LockOpen, "nav_unlock"),
    QUICK_DROP("Quick Drop", Icons.Filled.Bolt, Icons.Outlined.Bolt, "nav_quick_drop"),
    DRIVE("Drive", Icons.Filled.Cloud, Icons.Outlined.Cloud, "nav_drive")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DropThingApp(
    container: DropThingAppContainer,
    incomingShare: PendingSharePayload?,
    onIncomingShareConsumed: () -> Unit
) {
    val unlockViewModel: UnlockViewModel = viewModel(
        factory = UnlockViewModel.factory(container.repository)
    )
    val quickDropViewModel: QuickDropViewModel = viewModel(
        factory = QuickDropViewModel.factory(container.repository)
    )
    val driveViewModel: DriveViewModel = viewModel(
        factory = DriveViewModel.factory(container.repository)
    )

    val unlockState by unlockViewModel.uiState.collectAsStateWithLifecycle()
    val recentPins by unlockViewModel.recentPins.collectAsStateWithLifecycle()
    val quickDropState by quickDropViewModel.uiState.collectAsStateWithLifecycle()
    val driveState by driveViewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by driveViewModel.themeMode.collectAsStateWithLifecycle()

    LaunchedEffect(incomingShare) {
        if (incomingShare != null && !incomingShare.isEmpty) {
            quickDropViewModel.setPendingShare(incomingShare)
            onIncomingShareConsumed()
        }
    }

    DropThingTheme(themeMode = themeMode) {
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }

        var selectedTab by rememberSaveable { mutableStateOf(DropThingTab.UNLOCK) }
        var showSettings by rememberSaveable { mutableStateOf(false) }

        fun copyWithFeedback(text: String, toast: String) {
            clipboard.setText(AnnotatedString(text))
            scope.launch {
                snackbarHostState.showSnackbar(toast, duration = SnackbarDuration.Short)
            }
        }

        fun sharePinText(code: String) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Unlock my DropThing space with PIN $code on ${DropThingApiService.WEB_APP_URL}"
                )
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share DropThing PIN"))
        }

        // Observe snackbar messages & download-open events across ViewModels
        LaunchedEffect(unlockState.message, unlockState.lastDownloaded) {
            val msg = unlockState.message ?: return@LaunchedEffect
            val downloaded = unlockState.lastDownloaded
            unlockViewModel.consumeMessage()
            if (downloaded != null) {
                unlockViewModel.consumeDownloadedEvent()
                val res = snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = "Open",
                    duration = SnackbarDuration.Long
                )
                if (res == SnackbarResult.ActionPerformed) {
                    runCatching {
                        val openIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(
                                downloaded.uri,
                                downloaded.mimeType ?: "*/*"
                            )
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(openIntent, downloaded.fileName))
                    }
                }
            } else {
                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            }
        }

        LaunchedEffect(quickDropState.message) {
            val msg = quickDropState.message ?: return@LaunchedEffect
            quickDropViewModel.consumeMessage()
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }

        LaunchedEffect(driveState.message) {
            val msg = driveState.message ?: return@LaunchedEffect
            driveViewModel.consumeMessage()
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }

        val activeSpace = unlockState.activeSpace

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 700.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    if (activeSpace == null) {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.WaterDrop,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "DropThing",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { showSettings = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = "Settings"
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                },
                bottomBar = {
                    if (!useNavRail && activeSpace == null) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            DropThingTab.entries.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail && activeSpace == null) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            DropThingTab.entries.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        if (activeSpace != null) {
                            FolderDetailScreen(
                                space = activeSpace,
                                uiState = unlockState,
                                imageLoader = container.imageLoader,
                                onBack = { unlockViewModel.closeActiveSpace() },
                                onRefresh = { unlockViewModel.refreshActiveSpace() },
                                onCopyText = { text, msg -> copyWithFeedback(text, msg) },
                                onSharePin = { code -> sharePinText(code) },
                                onAddText = { title, content ->
                                    unlockViewModel.addTextToActiveSpace(title, content)
                                },
                                onUploadFiles = { files ->
                                    unlockViewModel.uploadFilesToActiveSpace(files)
                                },
                                onDownloadItem = { item -> unlockViewModel.downloadItem(item) },
                                onDeleteItem = { itemId -> unlockViewModel.deleteItem(itemId) },
                                onDeleteFolder = {
                                    unlockViewModel.deleteActiveFolder {
                                        driveViewModel.refreshDashboard()
                                    }
                                }
                            )
                        } else {
                            when (selectedTab) {
                                DropThingTab.UNLOCK -> {
                                    UnlockScreen(
                                        uiState = unlockState,
                                        recentPins = recentPins,
                                        onPinChange = unlockViewModel::onPinChanged,
                                        onUnlock = { code -> unlockViewModel.unlockPin(code) },
                                        onRemoveRecent = unlockViewModel::removeRecentPin
                                    )
                                }

                                DropThingTab.QUICK_DROP -> {
                                    QuickDropScreen(
                                        uiState = quickDropState,
                                        onSpaceNameChange = quickDropViewModel::onSpaceNameChanged,
                                        onTextTitleChange = quickDropViewModel::onTextTitleChanged,
                                        onTextContentChange = quickDropViewModel::onTextContentChanged,
                                        onAddFiles = quickDropViewModel::addSelectedFiles,
                                        onRemoveFile = quickDropViewModel::removeSelectedFile,
                                        onExecuteDrop = {
                                            quickDropViewModel.executeQuickDrop {
                                                if (driveState.isSignedIn) {
                                                    driveViewModel.refreshDashboard()
                                                }
                                            }
                                        },
                                        onCopyPin = { code -> copyWithFeedback(code, "PIN $code copied") },
                                        onSharePin = { code -> sharePinText(code) },
                                        onOpenCreatedSpace = { code ->
                                            selectedTab = DropThingTab.UNLOCK
                                            unlockViewModel.unlockPin(code)
                                        },
                                        onStartNewDrop = quickDropViewModel::startNewDrop
                                    )
                                }

                                DropThingTab.DRIVE -> {
                                    DriveScreen(
                                        uiState = driveState,
                                        onLogin = driveViewModel::login,
                                        onRegister = driveViewModel::register,
                                        onClearAuthError = driveViewModel::clearAuthError,
                                        onRefresh = driveViewModel::refreshDashboard,
                                        onCreatePermanentFolder = { name, code, done ->
                                            driveViewModel.createPermanentFolder(name, code) {
                                                done()
                                            }
                                        },
                                        onClearCreateError = driveViewModel::clearCreateFolderError,
                                        onOpenFolder = { code -> unlockViewModel.unlockPin(code) },
                                        onCopyCode = { code -> copyWithFeedback(code, "PIN $code copied") },
                                        onDeleteFolder = driveViewModel::deleteFolder,
                                        onLogout = driveViewModel::logout
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (quickDropState.pendingShare != null) {
                QuickShareOverlay(
                    uiState = quickDropState,
                    driveFolders = driveState.permanentFolders,
                    onDropToQuickDrop = {
                        quickDropViewModel.shareToQuickDrop {
                            if (driveState.isSignedIn) {
                                driveViewModel.refreshDashboard()
                            }
                        }
                    },
                    onDropToDriveFolder = { target ->
                        quickDropViewModel.shareToExistingFolder(target) {
                            driveViewModel.refreshDashboard()
                        }
                    },
                    onCopyPin = { code -> copyWithFeedback(code, "PIN $code copied") },
                    onSharePin = { code -> sharePinText(code) },
                    onOpenSpace = { code ->
                        selectedTab = DropThingTab.UNLOCK
                        unlockViewModel.unlockPin(code)
                    },
                    onDismiss = quickDropViewModel::dismissShareOverlay
                )
            }

            if (showSettings) {
                SettingsDialog(
                    currentTheme = themeMode,
                    healthStatusText = driveState.healthStatusText,
                    isCheckingHealth = driveState.isCheckingHealth,
                    onThemeSelected = driveViewModel::setThemeMode,
                    onCheckHealth = driveViewModel::checkServerHealth,
                    onClearRecentPins = driveViewModel::clearRecentPins,
                    onDismiss = { showSettings = false }
                )
            }
        }
    }
}
