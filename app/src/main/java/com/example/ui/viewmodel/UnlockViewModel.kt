package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AnchoredFolderContents
import com.example.data.model.ItemDto
import com.example.data.model.RecentPinEntry
import com.example.data.network.ApiError
import com.example.data.network.ApiResult
import com.example.data.repository.DropThingRepository
import com.example.data.repository.FileUploadProgress
import com.example.data.transfer.SelectedFile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DownloadedFileEvent(
    val uri: Uri,
    val fileName: String,
    val mimeType: String?
)

data class UnlockUiState(
    val pinInput: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isWakingUp: Boolean = false,
    val error: ApiError? = null,
    val activeSpace: AnchoredFolderContents? = null,
    val downloadingProgress: Map<String, Float> = emptyMap(),
    val isUploading: Boolean = false,
    val uploadProgress: FileUploadProgress? = null,
    val isAddingText: Boolean = false,
    val deletingItemIds: Set<String> = emptySet(),
    val isDeletingFolder: Boolean = false,
    val message: String? = null,
    val lastDownloaded: DownloadedFileEvent? = null
)

class UnlockViewModel(
    private val repository: DropThingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(UnlockUiState())
    val uiState: StateFlow<UnlockUiState> = _uiState.asStateFlow()

    val recentPins: StateFlow<List<RecentPinEntry>> = repository.recentPinsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onPinChanged(raw: String) {
        val cleaned = raw.replace(Regex("[^A-Za-z0-9_-]"), "").uppercase().take(12)
        _uiState.update { it.copy(pinInput = cleaned, error = null) }
    }

    fun unlockPin(codeOverride: String? = null) {
        val code = (codeOverride ?: _uiState.value.pinInput).trim().uppercase()
        if (code.isEmpty()) {
            _uiState.update {
                it.copy(error = ApiError.InvalidPin("Please enter a PIN code first."))
            }
            return
        }
        _uiState.update { it.copy(pinInput = code, isLoading = true, error = null) }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            val result = try {
                repository.unlockFolder(code)
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = null,
                            activeSpace = result.data
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = result.error
                        )
                    }
                }
            }
        }
    }

    fun refreshActiveSpace() {
        val code = _uiState.value.activeSpace?.anchoredFolder?.folder?.code ?: return
        _uiState.update { it.copy(isRefreshing = true, error = null) }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            val result = try {
                repository.unlockFolder(code)
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isRefreshing = false, activeSpace = result.data) }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isRefreshing = false, message = result.error.message)
                    }
                }
            }
        }
    }

    fun closeActiveSpace() {
        _uiState.update {
            it.copy(
                activeSpace = null,
                error = null,
                isLoading = false,
                isRefreshing = false
            )
        }
    }

    fun addTextToActiveSpace(title: String?, textContent: String) {
        val folderId = _uiState.value.activeSpace?.anchoredFolder?.folder?.id ?: return
        if (textContent.isBlank()) return
        _uiState.update { it.copy(isAddingText = true) }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            val result = try {
                repository.addTextItem(folderId, title, textContent.trim())
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isAddingText = false, message = "Note added to space") }
                    refreshActiveSpace()
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isAddingText = false, message = result.error.message) }
                }
            }
        }
    }

    fun uploadFilesToActiveSpace(files: List<SelectedFile>) {
        val folderId = _uiState.value.activeSpace?.anchoredFolder?.folder?.id ?: return
        if (files.isEmpty()) return
        val capped = files.take(20)
        _uiState.update { it.copy(isUploading = true, uploadProgress = null) }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            val res = try {
                repository.uploadFilesSequentially(folderId, capped) { progress ->
                    _uiState.update { it.copy(uploadProgress = progress) }
                }
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }

            val summary = when {
                res.failedFileNames.isEmpty() -> "Uploaded ${res.uploadedItems.size} file(s)"
                res.uploadedItems.isNotEmpty() ->
                    "Uploaded ${res.uploadedItems.size} file(s); ${res.failedFileNames.size} failed"
                else -> res.firstError?.message ?: "Upload failed"
            }
            _uiState.update {
                it.copy(
                    isUploading = false,
                    uploadProgress = null,
                    message = summary
                )
            }
            refreshActiveSpace()
        }
    }

    fun downloadItem(item: ItemDto) {
        if (_uiState.value.downloadingProgress.containsKey(item.id)) return
        _uiState.update {
            it.copy(downloadingProgress = it.downloadingProgress + (item.id to 0f))
        }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            val result = try {
                repository.downloadItemToDownloads(item) { progress ->
                    _uiState.update { state ->
                        state.copy(downloadingProgress = state.downloadingProgress + (item.id to progress))
                    }
                }
            } finally {
                wakeJob.cancel()
                _uiState.update {
                    it.copy(
                        isWakingUp = false,
                        downloadingProgress = it.downloadingProgress - item.id
                    )
                }
            }

            when (result) {
                is ApiResult.Success -> {
                    val fileName = item.fileName ?: item.title ?: "file"
                    _uiState.update {
                        it.copy(
                            lastDownloaded = DownloadedFileEvent(
                                uri = result.data,
                                fileName = fileName,
                                mimeType = item.mimeType
                            ),
                            message = "Saved \"$fileName\" to Downloads/DropThing"
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(message = result.error.message) }
                }
            }
        }
    }

    fun deleteItem(itemId: String) {
        _uiState.update { it.copy(deletingItemIds = it.deletingItemIds + itemId) }
        viewModelScope.launch {
            when (val result = repository.deleteItem(itemId)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        val updated = state.activeSpace?.let { space ->
                            space.copy(items = space.items.filterNot { it.id == itemId })
                        }
                        state.copy(
                            deletingItemIds = state.deletingItemIds - itemId,
                            activeSpace = updated,
                            message = "Item deleted"
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            deletingItemIds = it.deletingItemIds - itemId,
                            message = result.error.message
                        )
                    }
                }
            }
        }
    }

    fun deleteActiveFolder(onDeleted: () -> Unit) {
        val folder = _uiState.value.activeSpace?.anchoredFolder?.folder ?: return
        if (folder.isOwner != true) return
        _uiState.update { it.copy(isDeletingFolder = true) }
        viewModelScope.launch {
            when (val result = repository.deleteFolder(folder.id)) {
                is ApiResult.Success -> {
                    repository.removeRecentPin(folder.code)
                    _uiState.update {
                        it.copy(
                            isDeletingFolder = false,
                            activeSpace = null,
                            message = "Folder deleted"
                        )
                    }
                    onDeleted()
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isDeletingFolder = false,
                            message = result.error.message
                        )
                    }
                }
            }
        }
    }

    fun removeRecentPin(code: String) {
        viewModelScope.launch { repository.removeRecentPin(code) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun consumeDownloadedEvent() {
        _uiState.update { it.copy(lastDownloaded = null) }
    }

    private fun scheduleWakeUpFlag(): Job = viewModelScope.launch {
        delay(3000L)
        _uiState.update { it.copy(isWakingUp = true) }
    }

    companion object {
        fun factory(repository: DropThingRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return UnlockViewModel(repository) as T
                }
            }
    }
}
