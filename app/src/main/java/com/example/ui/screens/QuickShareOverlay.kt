package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AnchoredFolder
import com.example.data.transfer.FileTransferHelper
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LiveCountdownBadge
import com.example.ui.components.PinCodePill
import com.example.ui.components.ServerWakeUpBanner
import com.example.ui.theme.DropThingTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.QuickDropUiState

@Composable
fun QuickShareOverlay(
    uiState: QuickDropUiState,
    driveFolders: List<AnchoredFolder>,
    onDropToQuickDrop: () -> Unit,
    onDropToDriveFolder: (AnchoredFolder) -> Unit,
    onCopyPin: (String) -> Unit,
    onSharePin: (String) -> Unit,
    onOpenSpace: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val payload = uiState.pendingShare ?: return
    val extended = DropThingTheme.extended

    Dialog(
        onDismissRequest = { if (!uiState.isShareUploading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("quick_share_overlay")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (uiState.shareResultFolder != null) "Dropped Successfully" else "Drop with DropThing",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    if (!uiState.isShareUploading) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close share sheet")
                        }
                    }
                }

                val resultFolder = uiState.shareResultFolder
                if (resultFolder != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Drop Complete",
                            tint = extended.emerald,
                            modifier = Modifier.size(40.dp)
                        )
                        PinCodePill(
                            code = resultFolder.folder.code,
                            onCopy = { onCopyPin(resultFolder.folder.code) },
                            large = true
                        )
                        LiveCountdownBadge(anchoredFolder = resultFolder)
                        uiState.shareError?.let { warning ->
                            Text(
                                text = "Partial warning: ${warning.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.amber,
                                textAlign = TextAlign.Center
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { onSharePin(resultFolder.folder.code) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share PIN")
                            }
                            Button(
                                onClick = {
                                    val code = resultFolder.folder.code
                                    onDismiss()
                                    onOpenSpace(code)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open")
                            }
                        }
                    }
                } else {
                    // Summary of incoming shared items
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = extended.cardSurface,
                        border = BorderStroke(1.dp, extended.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            if (payload.text.isNotBlank()) {
                                Text(
                                    text = payload.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (payload.files.isNotEmpty()) {
                                val totalBytes = payload.files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                                Text(
                                    text = "${payload.files.size} file(s) ready • ${FileTransferHelper.formatByteSize(totalBytes)}",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                payload.files.take(3).forEach { file ->
                                    Text(
                                        text = "• ${file.displayName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (payload.files.size > 3) {
                                    Text(
                                        text = "+${payload.files.size - 3} more",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    ServerWakeUpBanner(visible = uiState.isWakingUp)

                    if (uiState.isShareUploading) {
                        val progress = uiState.shareUploadProgress
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = uiState.shareStepDescription.ifBlank { "Uploading…" },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (progress != null) {
                                LinearProgressIndicator(
                                    progress = { progress.overallFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                )
                            }
                        }
                    }

                    uiState.shareError?.let { err ->
                        ErrorStateCard(error = err)
                    }

                    Button(
                        onClick = onDropToQuickDrop,
                        enabled = !uiState.isShareUploading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("share_quick_drop_button")
                    ) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Instant Quick Drop (24h PIN)", fontWeight = FontWeight.SemiBold)
                    }

                    if (driveFolders.isNotEmpty()) {
                        Text(
                            text = "Or upload to a Drive Folder",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.heightIn(max = 180.dp)
                        ) {
                            items(driveFolders, key = { it.folder.id }) { folder ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = extended.cardSurface,
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !uiState.isShareUploading) {
                                            onDropToDriveFolder(folder)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Folder,
                                            contentDescription = null,
                                            tint = extended.emerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = folder.folder.name ?: folder.folder.code,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = folder.folder.code,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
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
}
