package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AnchoredFolder
import com.example.data.network.ApiError
import com.example.data.network.ApiResult
import com.example.data.repository.DropThingRepository
import com.example.data.repository.FileUploadProgress
import com.example.data.transfer.FileTransferHelper
import com.example.data.transfer.SelectedFile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingSharePayload(
    val text: String = "",
    val subject: String = "",
    val files: List<SelectedFile> = emptyList()
) {
    val isEmpty: Boolean get() = text.isBlank() && files.isEmpty()
}

data class QuickDropUiState(
    val spaceName: String = "",
    val textTitle: String = "",
    val textContent: String = "",
    val selectedFiles: List<SelectedFile> = emptyList(),
    val isDropping: Boolean = false,
    val isWakingUp: Boolean = false,
    val stepDescription: String = "",
    val uploadProgress: FileUploadProgress? = null,
    val createdFolder: AnchoredFolder? = null,
    val uploadedSummary: String? = null,
    val error: ApiError? = null,
    val message: String? = null,
    // Share Sheet overlay state
    val pendingShare: PendingSharePayload? = null,
    val isShareUploading: Boolean = false,
    val shareStepDescription: String = "",
    val shareUploadProgress: FileUploadProgress? = null,
    val shareResultFolder: AnchoredFolder? = null,
    val shareError: ApiError? = null
)

class QuickDropViewModel(
    private val repository: DropThingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickDropUiState())
    val uiState: StateFlow<QuickDropUiState> = _uiState.asStateFlow()

    fun onSpaceNameChanged(value: String) {
        _uiState.update { it.copy(spaceName = value.take(60), error = null) }
    }

    fun onTextTitleChanged(value: String) {
        _uiState.update { it.copy(textTitle = value.take(100), error = null) }
    }

    fun onTextContentChanged(value: String) {
        _uiState.update { it.copy(textContent = value, error = null) }
    }

    fun addSelectedFiles(files: List<SelectedFile>) {
        _uiState.update { state ->
            val combined = (state.selectedFiles + files)
                .distinctBy { it.uri }
                .take(MAX_FILES_PER_DROP)
            val msg = if (state.selectedFiles.size + files.size > MAX_FILES_PER_DROP) {
                "Maximum $MAX_FILES_PER_DROP files per drop"
            } else {
                state.message
            }
            state.copy(selectedFiles = combined, error = null, message = msg)
        }
    }

    fun removeSelectedFile(file: SelectedFile) {
        _uiState.update { state ->
            state.copy(selectedFiles = state.selectedFiles.filterNot { it.uri == file.uri })
        }
    }

    /**
     * Exact verified 2-step Quick Drop flow:
     * Step 1: POST /folders/quick-drop -> returns folder.id, folder.code, expires_at, time_left_seconds
     * Step 2: POST /items/text (if text present) + sequential POST /items/upload (one file at a time)
     */
    fun executeQuickDrop(onFolderCreated: () -> Unit) {
        val snapshot = _uiState.value
        if (snapshot.isDropping) return

        _uiState.update {
            it.copy(
                isDropping = true,
                error = null,
                stepDescription = "Creating 24h Quick Drop space…",
                uploadProgress = null
            )
        }

        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            try {
                // Step 1: Create the temporary folder
                val folderRes = repository.createQuickDrop(snapshot.spaceName)
                val anchored = when (folderRes) {
                    is ApiResult.Success -> folderRes.data
                    is ApiResult.Failure -> {
                        _uiState.update {
                            it.copy(isDropping = false, error = folderRes.error, stepDescription = "")
                        }
                        return@launch
                    }
                }

                var uploadedCount = 0
                val warnings = mutableListOf<String>()

                // Step 2a: Add text snippet if provided
                if (snapshot.textContent.isNotBlank()) {
                    _uiState.update { it.copy(stepDescription = "Saving note to ${anchored.folder.code}…") }
                    when (
                        val textRes = repository.addTextItem(
                            folderId = anchored.folder.id,
                            title = snapshot.textTitle.ifBlank { null },
                            textContent = snapshot.textContent.trim()
                        )
                    ) {
                        is ApiResult.Success -> uploadedCount += 1
                        is ApiResult.Failure -> warnings.add("Note failed: ${textRes.error.message}")
                    }
                }

                // Step 2b: Upload files sequentially one-by-one
                if (snapshot.selectedFiles.isNotEmpty()) {
                    _uiState.update {
                        it.copy(stepDescription = "Uploading ${snapshot.selectedFiles.size} file(s)…")
                    }
                    val uploadRes = repository.uploadFilesSequentially(
                        folderId = anchored.folder.id,
                        files = snapshot.selectedFiles
                    ) { progress ->
                        _uiState.update {
                            it.copy(
                                uploadProgress = progress,
                                stepDescription = "Uploading ${progress.currentFileIndex + 1} of ${progress.totalFiles}: ${progress.fileName}"
                            )
                        }
                    }
                    uploadedCount += uploadRes.uploadedItems.size
                    if (uploadRes.failedFileNames.isNotEmpty()) {
                        warnings.add("${uploadRes.failedFileNames.size} file(s) failed to upload")
                    }
                }

                val summary = when {
                    warnings.isNotEmpty() -> warnings.joinToString(" • ")
                    uploadedCount == 0 -> "Empty 24h space ready — open it anytime to add items"
                    else -> "$uploadedCount item(s) ready to pick up on dropthing.cv"
                }

                _uiState.update {
                    it.copy(
                        isDropping = false,
                        stepDescription = "",
                        uploadProgress = null,
                        createdFolder = anchored,
                        uploadedSummary = summary,
                        spaceName = "",
                        textTitle = "",
                        textContent = "",
                        selectedFiles = emptyList()
                    )
                }
                onFolderCreated()
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }
        }
    }

    fun startNewDrop() {
        _uiState.update {
            it.copy(
                createdFolder = null,
                uploadedSummary = null,
                error = null,
                stepDescription = "",
                uploadProgress = null
            )
        }
    }

    // --- Android Share Sheet Overlay ---

    fun setPendingShare(payload: PendingSharePayload) {
        if (payload.isEmpty) return
        _uiState.update {
            it.copy(
                pendingShare = payload,
                isShareUploading = false,
                shareStepDescription = "",
                shareUploadProgress = null,
                shareResultFolder = null,
                shareError = null
            )
        }
    }

    fun dismissShareOverlay() {
        val oldFiles = _uiState.value.pendingShare?.files.orEmpty()
        FileTransferHelper.cleanupStagedFiles(oldFiles)
        _uiState.update {
            it.copy(
                pendingShare = null,
                isShareUploading = false,
                shareStepDescription = "",
                shareUploadProgress = null,
                shareResultFolder = null,
                shareError = null
            )
        }
    }

    fun shareToQuickDrop(onComplete: () -> Unit) {
        val payload = _uiState.value.pendingShare ?: return
        if (_uiState.value.isShareUploading) return

        _uiState.update {
            it.copy(
                isShareUploading = true,
                shareError = null,
                shareStepDescription = "Creating 24h Quick Drop…",
                shareUploadProgress = null
            )
        }

        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            try {
                val created = when (val res = repository.createQuickDrop(payload.subject.ifBlank { null })) {
                    is ApiResult.Success -> res.data
                    is ApiResult.Failure -> {
                        _uiState.update {
                            it.copy(isShareUploading = false, shareError = res.error)
                        }
                        return@launch
                    }
                }
                uploadSharePayloadIntoFolder(created, payload, onComplete)
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }
        }
    }

    fun shareToExistingFolder(targetFolder: AnchoredFolder, onComplete: () -> Unit) {
        val payload = _uiState.value.pendingShare ?: return
        if (_uiState.value.isShareUploading) return

        _uiState.update {
            it.copy(
                isShareUploading = true,
                shareError = null,
                shareStepDescription = "Uploading to ${targetFolder.folder.name ?: targetFolder.folder.code}…",
                shareUploadProgress = null
            )
        }

        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            try {
                uploadSharePayloadIntoFolder(targetFolder, payload, onComplete)
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }
        }
    }

    private suspend fun uploadSharePayloadIntoFolder(
        folder: AnchoredFolder,
        payload: PendingSharePayload,
        onComplete: () -> Unit
    ) {
        var firstError: ApiError? = null

        if (payload.text.isNotBlank()) {
            _uiState.update { it.copy(shareStepDescription = "Saving shared text…") }
            val textRes = repository.addTextItem(
                folderId = folder.folder.id,
                title = payload.subject.ifBlank { null },
                textContent = payload.text.trim()
            )
            if (textRes is ApiResult.Failure) {
                firstError = textRes.error
            }
        }

        if (payload.files.isNotEmpty()) {
            val uploadRes = repository.uploadFilesSequentially(
                folderId = folder.folder.id,
                files = payload.files.take(MAX_FILES_PER_DROP)
            ) { progress ->
                _uiState.update {
                    it.copy(
                        shareUploadProgress = progress,
                        shareStepDescription = "Uploading ${progress.currentFileIndex + 1} of ${progress.totalFiles}: ${progress.fileName}"
                    )
                }
            }
            if (uploadRes.firstError != null && firstError == null) {
                firstError = uploadRes.firstError
            }
        }

        FileTransferHelper.cleanupStagedFiles(payload.files)

        _uiState.update {
            it.copy(
                isShareUploading = false,
                shareStepDescription = "",
                shareUploadProgress = null,
                shareResultFolder = folder,
                shareError = firstError
            )
        }
        onComplete()
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun scheduleWakeUpFlag(): Job = viewModelScope.launch {
        delay(3000L)
        _uiState.update { it.copy(isWakingUp = true) }
    }

    companion object {
        const val MAX_FILES_PER_DROP = 20

        fun factory(repository: DropThingRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return QuickDropViewModel(repository) as T
                }
            }
    }
}
