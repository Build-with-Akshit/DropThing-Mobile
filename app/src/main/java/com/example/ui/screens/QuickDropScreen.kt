package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.transfer.FileTransferHelper
import com.example.data.transfer.SelectedFile
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.HeroAmbientGlowBox
import com.example.ui.components.LiveCountdownBadge
import com.example.ui.components.PinCodePill
import com.example.ui.components.SelectedFileRow
import com.example.ui.components.ServerWakeUpBanner
import com.example.ui.theme.DropThingTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.viewmodel.QuickDropUiState
import com.example.ui.viewmodel.QuickDropViewModel

@Composable
fun QuickDropScreen(
    uiState: QuickDropUiState,
    onSpaceNameChange: (String) -> Unit,
    onTextTitleChange: (String) -> Unit,
    onTextContentChange: (String) -> Unit,
    onAddFiles: (List<SelectedFile>) -> Unit,
    onRemoveFile: (SelectedFile) -> Unit,
    onExecuteDrop: () -> Unit,
    onCopyPin: (String) -> Unit,
    onSharePin: (String) -> Unit,
    onOpenCreatedSpace: (String) -> Unit,
    onStartNewDrop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val extended = DropThingTheme.extended

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(QuickDropViewModel.MAX_FILES_PER_DROP)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddFiles(uris.map { FileTransferHelper.resolveSelectedFile(context, it) })
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddFiles(uris.map { FileTransferHelper.resolveSelectedFile(context, it) })
        }
    }

    HeroAmbientGlowBox(modifier = modifier.fillMaxSize()) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
            ) {
                val created = uiState.createdFolder
                if (created != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = extended.cardSurface,
                            border = BorderStroke(1.dp, extended.emerald.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_drop_success_card")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.padding(22.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Quick Drop Ready",
                                    tint = extended.emerald,
                                    modifier = Modifier.size(42.dp)
                                )
                                Text(
                                    text = "Quick Drop Ready",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Enter this PIN on dropthing.cv to download your files or copy your note.",
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                PinCodePill(
                                    code = created.folder.code,
                                    onCopy = { onCopyPin(created.folder.code) },
                                    large = true,
                                    modifier = Modifier.testTag("created_pin_pill")
                                )

                                LiveCountdownBadge(anchoredFolder = created)

                                uiState.uploadedSummary?.let { summary ->
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = { onSharePin(created.folder.code) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Share")
                                    }

                                    Button(
                                        onClick = { onOpenCreatedSpace(created.folder.code) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                            .testTag("open_created_space_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open Space")
                                    }
                                }

                                TextButton(
                                    onClick = onStartNewDrop,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("start_new_drop_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Create Another Drop")
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Quick Drop",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Instant 24-hour self-destruct PIN space. Push files, photos, or links from your phone to any PC.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = extended.cardSurface,
                            border = BorderStroke(1.dp, extended.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                OutlinedTextField(
                                    value = uiState.spaceName,
                                    onValueChange = onSpaceNameChange,
                                    label = { Text("Space name (optional)") },
                                    placeholder = { Text("e.g. Lab Report, Resume") },
                                    singleLine = true,
                                    enabled = !uiState.isDropping,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_drop_name_input")
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Text or Link",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    TextButton(
                                        onClick = {
                                            val pasted = clipboard.getText()?.text.orEmpty()
                                            if (pasted.isNotBlank()) {
                                                onTextContentChange(pasted)
                                            }
                                        },
                                        enabled = !uiState.isDropping,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentPaste,
                                            contentDescription = "Paste clipboard text",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Paste")
                                    }
                                }

                                if (uiState.textContent.isNotBlank() || uiState.textTitle.isNotBlank()) {
                                    OutlinedTextField(
                                        value = uiState.textTitle,
                                        onValueChange = onTextTitleChange,
                                        label = { Text("Note title (optional)") },
                                        singleLine = true,
                                        enabled = !uiState.isDropping,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                OutlinedTextField(
                                    value = uiState.textContent,
                                    onValueChange = onTextContentChange,
                                    placeholder = { Text("Paste a long URL, code snippet, or note…") },
                                    minLines = 3,
                                    maxLines = 7,
                                    enabled = !uiState.isDropping,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_drop_text_input")
                                )
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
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
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Files & Media",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${uiState.selectedFiles.size} / ${QuickDropViewModel.MAX_FILES_PER_DROP}",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            photoPicker.launch(
                                                PickVisualMediaRequest(
                                                    ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                                )
                                            )
                                        },
                                        enabled = !uiState.isDropping && uiState.selectedFiles.size < QuickDropViewModel.MAX_FILES_PER_DROP,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                            .testTag("quick_drop_pick_media")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoLibrary,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Photos")
                                    }

                                    OutlinedButton(
                                        onClick = { filePicker.launch(arrayOf("*/*")) },
                                        enabled = !uiState.isDropping && uiState.selectedFiles.size < QuickDropViewModel.MAX_FILES_PER_DROP,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                            .testTag("quick_drop_pick_files")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AttachFile,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Any File")
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.selectedFiles.isNotEmpty()) {
                        items(uiState.selectedFiles, key = { it.uri.toString() }) { file ->
                            SelectedFileRow(
                                file = file,
                                onRemove = { onRemoveFile(file) }
                            )
                        }
                    }

                    item {
                        ServerWakeUpBanner(visible = uiState.isWakingUp)
                    }

                    if (uiState.isDropping) {
                        item {
                            val progress = uiState.uploadProgress
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Text(
                                        text = uiState.stepDescription.ifBlank { "Creating Quick Drop…" },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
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
                        }
                    }

                    uiState.error?.let { err ->
                        item {
                            ErrorStateCard(
                                error = err,
                                onRetry = onExecuteDrop
                            )
                        }
                    }

                    item {
                        val hasContent = uiState.textContent.isNotBlank() || uiState.selectedFiles.isNotEmpty()
                        Button(
                            onClick = onExecuteDrop,
                            enabled = !uiState.isDropping,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("quick_drop_submit_button")
                        ) {
                            if (uiState.isDropping) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Dropping…")
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (hasContent) "Drop & Generate PIN" else "Generate Instant 24h PIN",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
