package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AnchoredFolder
import com.example.data.network.ApiError
import com.example.data.transfer.FileTransferHelper
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.HeroAmbientGlowBox
import com.example.ui.components.LiveCountdownBadge
import com.example.ui.components.PinCodePill
import com.example.ui.components.ServerWakeUpBanner
import com.example.ui.theme.DropThingTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.DriveUiState

@Composable
fun DriveScreen(
    uiState: DriveUiState,
    onLogin: (email: String, password: String) -> Unit,
    onRegister: (name: String, email: String, password: String) -> Unit,
    onClearAuthError: () -> Unit,
    onRefresh: () -> Unit,
    onCreatePermanentFolder: (name: String, customCode: String?, onDone: () -> Unit) -> Unit,
    onClearCreateError: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onDeleteFolder: (AnchoredFolder) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.isCheckingSession) {
        Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize()) {
            CircularProgressIndicator()
        }
        return
    }

    if (!uiState.isSignedIn) {
        DriveAuthView(
            uiState = uiState,
            onLogin = onLogin,
            onRegister = onRegister,
            onClearAuthError = onClearAuthError,
            modifier = modifier
        )
    } else {
        DriveDashboardView(
            uiState = uiState,
            onRefresh = onRefresh,
            onCreatePermanentFolder = onCreatePermanentFolder,
            onClearCreateError = onClearCreateError,
            onOpenFolder = onOpenFolder,
            onCopyCode = onCopyCode,
            onDeleteFolder = onDeleteFolder,
            onLogout = onLogout,
            modifier = modifier
        )
    }
}

@Composable
private fun DriveAuthView(
    uiState: DriveUiState,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit,
    onClearAuthError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = DropThingTheme.extended
    var isRegisterMode by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    HeroAmbientGlowBox(modifier = modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "DropThing Drive",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Sign in to manage permanent custom-PIN folders and track your active 24-hour Quick Drop spaces.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = !isRegisterMode,
                            onClick = {
                                isRegisterMode = false
                                onClearAuthError()
                            },
                            label = { Text("Sign In") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("drive_tab_login")
                        )
                        FilterChip(
                            selected = isRegisterMode,
                            onClick = {
                                isRegisterMode = true
                                onClearAuthError()
                            },
                            label = { Text("Create Account") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("drive_tab_register")
                        )
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = extended.cardSurface,
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            if (isRegisterMode) {
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = { Text("Full Name") },
                                    singleLine = true,
                                    enabled = !uiState.isLoadingAuth,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("drive_name_input")
                                )
                            }

                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email") },
                                singleLine = true,
                                enabled = !uiState.isLoadingAuth,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("drive_email_input")
                            )

                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Password") },
                                singleLine = true,
                                enabled = !uiState.isLoadingAuth,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showPassword = !showPassword },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = if (showPassword) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("drive_password_input")
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Button(
                                onClick = {
                                    if (isRegisterMode) {
                                        onRegister(name, email, password)
                                    } else {
                                        onLogin(email, password)
                                    }
                                },
                                enabled = !uiState.isLoadingAuth,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("drive_auth_submit")
                            ) {
                                if (uiState.isLoadingAuth) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(if (isRegisterMode) "Creating Account…" else "Signing In…")
                                } else {
                                    Text(if (isRegisterMode) "Create Drive Account" else "Sign In to Drive")
                                }
                            }
                        }
                    }
                }

                item {
                    ServerWakeUpBanner(visible = uiState.isWakingUp)
                }

                uiState.authError?.let { err ->
                    item {
                        ErrorStateCard(error = err)
                    }
                }
            }
        }
    }
}

@Composable
private fun DriveDashboardView(
    uiState: DriveUiState,
    onRefresh: () -> Unit,
    onCreatePermanentFolder: (name: String, customCode: String?, onDone: () -> Unit) -> Unit,
    onClearCreateError: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onDeleteFolder: (AnchoredFolder) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = DropThingTheme.extended
    var showCreateDialog by remember { mutableStateOf(false) }
    var folderPendingDelete by remember { mutableStateOf<AnchoredFolder?>(null) }

    Box(contentAlignment = Alignment.TopCenter, modifier = modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Account & Storage header card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = extended.cardSurface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.user?.name?.takeIf { it.isNotBlank() } ?: "Drive Account",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                uiState.user?.email?.let { email ->
                                    Text(
                                        text = email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = onRefresh,
                                enabled = !uiState.isRefreshing,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("drive_refresh_button")
                            ) {
                                if (uiState.isRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = "Refresh Drive"
                                    )
                                }
                            }
                            IconButton(
                                onClick = onLogout,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("drive_logout_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = "Sign out",
                                    tint = extended.rose
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StatTile(
                                label = "Folders",
                                value = (uiState.user?.folderCount
                                    ?: (uiState.permanentFolders.size + uiState.temporaryFolders.size).toLong()).toString(),
                                modifier = Modifier.weight(1f)
                            )
                            StatTile(
                                label = "Storage Used",
                                value = FileTransferHelper.formatByteSize(uiState.user?.totalStorage),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = {
                                onClearCreateError()
                                showCreateDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("drive_new_folder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CreateNewFolder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("New Permanent Folder")
                        }
                    }
                }
            }

            item {
                ServerWakeUpBanner(visible = uiState.isWakingUp)
            }

            uiState.dashboardError?.let { err ->
                item {
                    ErrorStateCard(error = err, onRetry = onRefresh)
                }
            }

            // Section 1: Permanent Folders
            item {
                SectionHeader(
                    icon = Icons.Outlined.Folder,
                    title = "Permanent Folders",
                    count = uiState.permanentFolders.size,
                    tint = extended.emerald
                )
            }

            if (uiState.permanentFolders.isEmpty() && !uiState.isRefreshing) {
                item {
                    EmptySectionHint("No permanent folders yet. Create one above with your own custom 3–10 character PIN.")
                }
            } else {
                items(uiState.permanentFolders, key = { it.folder.id }) { anchored ->
                    DriveFolderCard(
                        anchored = anchored,
                        isDeleting = uiState.deletingFolderIds.contains(anchored.folder.id),
                        onOpen = { onOpenFolder(anchored.folder.code) },
                        onCopyCode = { onCopyCode(anchored.folder.code) },
                        onDelete = { folderPendingDelete = anchored }
                    )
                }
            }

            // Section 2: Active 24h Temporary Spaces
            item {
                Spacer(modifier = Modifier.height(6.dp))
                SectionHeader(
                    icon = Icons.Outlined.Timer,
                    title = "Active 24h Spaces",
                    count = uiState.temporaryFolders.size,
                    tint = extended.amber
                )
            }

            if (uiState.temporaryFolders.isEmpty() && !uiState.isRefreshing) {
                item {
                    EmptySectionHint("No active 24-hour Quick Drops right now. Any Quick Drop created while signed in appears here with a live countdown.")
                }
            } else {
                items(uiState.temporaryFolders, key = { it.folder.id }) { anchored ->
                    DriveFolderCard(
                        anchored = anchored,
                        isDeleting = uiState.deletingFolderIds.contains(anchored.folder.id),
                        onOpen = { onOpenFolder(anchored.folder.code) },
                        onCopyCode = { onCopyCode(anchored.folder.code) },
                        onDelete = { folderPendingDelete = anchored }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePermanentFolderDialog(
            isCreating = uiState.isCreatingFolder,
            error = uiState.createFolderError,
            onDismiss = {
                if (!uiState.isCreatingFolder) showCreateDialog = false
            },
            onCreate = { name, code ->
                onCreatePermanentFolder(name, code) {
                    showCreateDialog = false
                }
            }
        )
    }

    folderPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { folderPendingDelete = null },
            title = { Text("Delete Folder?") },
            text = {
                Text("Permanently delete \"${target.folder.name ?: target.folder.code}\" (${target.folder.code}) and all its files?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        folderPendingDelete = null
                        onDeleteFolder(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = extended.rose)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { folderPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, DropThingTheme.extended.cardBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    count: Int,
    tint: androidx.compose.ui.graphics.Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "($count)",
            fontFamily = JetBrainsMono,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptySectionHint(text: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DropThingTheme.extended.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun DriveFolderCard(
    anchored: AnchoredFolder,
    isDeleting: Boolean,
    onOpen: () -> Unit,
    onCopyCode: () -> Unit,
    onDelete: () -> Unit
) {
    val extended = DropThingTheme.extended
    val folder = anchored.folder
    val itemCount = folder.itemCount ?: 0L
    val totalSize = FileTransferHelper.formatByteSize(folder.totalSizeBytes)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = extended.cardSurface,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .testTag("drive_folder_${folder.code}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.name?.takeIf { it.isNotBlank() } ?: "Space ${folder.code}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$itemCount item${if (itemCount == 1L) "" else "s"} • $totalSize",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onDelete,
                    enabled = !isDeleting,
                    modifier = Modifier.size(48.dp)
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete ${folder.name ?: folder.code}",
                            tint = extended.rose
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                PinCodePill(
                    code = folder.code,
                    onCopy = onCopyCode
                )
                LiveCountdownBadge(anchoredFolder = anchored)
            }
        }
    }
}

@Composable
private fun CreatePermanentFolderDialog(
    isCreating: Boolean,
    error: ApiError?,
    onDismiss: () -> Unit,
    onCreate: (name: String, customCode: String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var customCode by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Permanent Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Folder Name") },
                    placeholder = { Text("e.g. Portfolio, Notes") },
                    singleLine = true,
                    enabled = !isCreating,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_folder_name_input")
                )

                OutlinedTextField(
                    value = customCode,
                    onValueChange = { raw ->
                        customCode = raw.replace(Regex("[^A-Za-z0-9_-]"), "").uppercase().take(10)
                    },
                    label = { Text("Custom PIN (optional, 3–10 chars)") },
                    placeholder = { Text("Leave blank for auto PIN") },
                    singleLine = true,
                    enabled = !isCreating,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_folder_pin_input")
                )

                error?.let {
                    Text(
                        text = it.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = DropThingTheme.extended.rose
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, customCode.ifBlank { null }) },
                enabled = !isCreating && name.isNotBlank(),
                modifier = Modifier.testTag("create_folder_confirm")
            ) {
                if (isCreating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Create")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isCreating
            ) {
                Text("Cancel")
            }
        }
    )
}
