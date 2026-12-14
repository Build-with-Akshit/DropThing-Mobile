package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AnchoredFolder
import com.example.data.model.ThemeMode
import com.example.data.model.UserDto
import com.example.data.network.ApiError
import com.example.data.network.ApiResult
import com.example.data.repository.DropThingRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DriveUiState(
    val isCheckingSession: Boolean = true,
    val isSignedIn: Boolean = false,
    val user: UserDto? = null,
    val permanentFolders: List<AnchoredFolder> = emptyList(),
    val temporaryFolders: List<AnchoredFolder> = emptyList(),
    val isLoadingAuth: Boolean = false,
    val isRefreshing: Boolean = false,
    val isWakingUp: Boolean = false,
    val authError: ApiError? = null,
    val dashboardError: ApiError? = null,
    val isCreatingFolder: Boolean = false,
    val createFolderError: ApiError? = null,
    val deletingFolderIds: Set<String> = emptySet(),
    val message: String? = null,
    val healthStatusText: String? = null,
    val isCheckingHealth: Boolean = false
)

class DriveViewModel(
    private val repository: DropThingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DriveUiState())
    val uiState: StateFlow<DriveUiState> = _uiState.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = repository.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    init {
        // 1. Fire-and-forget GET /health pre-warm immediately on app launch
        viewModelScope.launch {
            repository.preWarmServer()
        }
        // 2. Hydrate persisted Bearer JWT and load Drive dashboard if signed in
        viewModelScope.launch {
            val token = repository.hydrateAuthToken()
            if (!token.isNullOrBlank()) {
                _uiState.update { it.copy(isSignedIn = true, isCheckingSession = false) }
                refreshDashboard()
            } else {
                _uiState.update { it.copy(isSignedIn = false, isCheckingSession = false) }
            }
        }
    }

    fun login(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _uiState.update {
                it.copy(authError = ApiError.Server("Please enter both email and password."))
            }
            return
        }
        _uiState.update { it.copy(isLoadingAuth = true, authError = null) }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            val result = try {
                repository.login(email, password)
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }

            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoadingAuth = false,
                            isSignedIn = true,
                            user = result.data.user,
                            authError = null,
                            message = "Signed in as ${result.data.user.name ?: result.data.user.email}"
                        )
                    }
                    refreshDashboard()
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isLoadingAuth = false, authError = result.error)
                    }
                }
            }
        }
    }

    fun register(name: String, email: String, password: String) {
        if (name.isBlank() || email.isBlank() || password.length < 6) {
            _uiState.update {
                it.copy(
                    authError = ApiError.Server("Enter name, valid email, and password (6+ characters).")
                )
            }
            return
        }
        _uiState.update { it.copy(isLoadingAuth = true, authError = null) }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            val result = try {
                repository.register(name, email, password)
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }

            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoadingAuth = false,
                            isSignedIn = true,
                            user = result.data.user,
                            authError = null,
                            message = "Welcome to DropThing Drive!"
                        )
                    }
                    refreshDashboard()
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isLoadingAuth = false, authError = result.error)
                    }
                }
            }
        }
    }

    fun refreshDashboard() {
        if (!repository.isSignedInSync()) return
        _uiState.update { it.copy(isRefreshing = true, dashboardError = null) }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            try {
                val meDeferred = async { repository.getMe() }
                val foldersDeferred = async { repository.getMyFolders() }
                val meRes = meDeferred.await()
                val foldersRes = foldersDeferred.await()

                val unauthorized = (meRes is ApiResult.Failure && meRes.error is ApiError.Unauthorized) ||
                    (foldersRes is ApiResult.Failure && foldersRes.error is ApiError.Unauthorized)

                if (unauthorized) {
                    _uiState.update {
                        it.copy(
                            isRefreshing = false,
                            isSignedIn = false,
                            user = null,
                            permanentFolders = emptyList(),
                            temporaryFolders = emptyList(),
                            authError = ApiError.Unauthorized("Session expired. Please sign in again.")
                        )
                    }
                    return@launch
                }

                val updatedUser = (meRes as? ApiResult.Success)?.data ?: _uiState.value.user
                when (foldersRes) {
                    is ApiResult.Success -> {
                        val all = foldersRes.data
                        val permanent = all.filterNot { it.isTemporary }
                        val temporary = all.filter { it.isTemporary }
                        _uiState.update {
                            it.copy(
                                isRefreshing = false,
                                user = updatedUser,
                                permanentFolders = permanent,
                                temporaryFolders = temporary,
                                dashboardError = null
                            )
                        }
                    }
                    is ApiResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isRefreshing = false,
                                user = updatedUser,
                                dashboardError = foldersRes.error
                            )
                        }
                    }
                }
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }
        }
    }

    fun createPermanentFolder(
        name: String,
        customCode: String?,
        onCreated: (AnchoredFolder) -> Unit
    ) {
        val trimmedName = name.trim()
        val trimmedCode = customCode?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }

        if (trimmedName.isEmpty()) {
            _uiState.update {
                it.copy(createFolderError = ApiError.Server("Folder name is required."))
            }
            return
        }
        if (trimmedCode != null && (trimmedCode.length !in 3..10 || !trimmedCode.matches(Regex("^[A-Z0-9_-]+$")))) {
            _uiState.update {
                it.copy(
                    createFolderError = ApiError.Server("Custom PIN must be 3–10 letters or numbers.")
                )
            }
            return
        }

        _uiState.update { it.copy(isCreatingFolder = true, createFolderError = null) }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            val result = try {
                repository.createPermanentFolder(trimmedName, trimmedCode)
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }

            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isCreatingFolder = false,
                            createFolderError = null,
                            message = "Created folder \"${result.data.folder.name}\" (${result.data.folder.code})"
                        )
                    }
                    refreshDashboard()
                    onCreated(result.data)
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isCreatingFolder = false,
                            createFolderError = result.error
                        )
                    }
                }
            }
        }
    }

    fun clearCreateFolderError() {
        _uiState.update { it.copy(createFolderError = null) }
    }

    fun deleteFolder(folder: AnchoredFolder) {
        val id = folder.folder.id
        _uiState.update { it.copy(deletingFolderIds = it.deletingFolderIds + id) }
        viewModelScope.launch {
            when (val result = repository.deleteFolder(id)) {
                is ApiResult.Success -> {
                    repository.removeRecentPin(folder.folder.code)
                    _uiState.update { state ->
                        state.copy(
                            deletingFolderIds = state.deletingFolderIds - id,
                            permanentFolders = state.permanentFolders.filterNot { it.folder.id == id },
                            temporaryFolders = state.temporaryFolders.filterNot { it.folder.id == id },
                            message = "Deleted \"${folder.folder.name ?: folder.folder.code}\""
                        )
                    }
                    refreshDashboard()
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            deletingFolderIds = it.deletingFolderIds - id,
                            message = result.error.message
                        )
                    }
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logoutLocal()
            _uiState.update {
                DriveUiState(
                    isCheckingSession = false,
                    isSignedIn = false,
                    message = "Signed out of Drive"
                )
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun clearRecentPins() {
        viewModelScope.launch {
            repository.clearRecentPins()
            _uiState.update { it.copy(message = "Recent PIN history cleared") }
        }
    }

    fun checkServerHealth() {
        _uiState.update { it.copy(isCheckingHealth = true, healthStatusText = null) }
        viewModelScope.launch {
            val wakeJob = scheduleWakeUpFlag()
            val result = try {
                repository.checkHealth()
            } finally {
                wakeJob.cancel()
                _uiState.update { it.copy(isWakingUp = false) }
            }
            when (result) {
                is ApiResult.Success -> {
                    val status = result.data.status ?: "ok"
                    _uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            healthStatusText = "Online ($status)"
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            healthStatusText = "Unreachable: ${result.error.message}"
                        )
                    }
                }
            }
        }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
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
                    return DriveViewModel(repository) as T
                }
            }
    }
}
