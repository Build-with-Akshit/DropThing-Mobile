package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.example.data.local.AppPreferences
import com.example.data.model.AnchoredFolder
import com.example.data.model.AnchoredFolderContents
import com.example.data.model.AuthResponse
import com.example.data.model.CreateTextItemRequest
import com.example.data.model.HealthResponse
import com.example.data.model.ItemDto
import com.example.data.model.LoginRequest
import com.example.data.model.PermanentFolderRequest
import com.example.data.model.QuickDropRequest
import com.example.data.model.RecentPinEntry
import com.example.data.model.RegisterRequest
import com.example.data.model.ThemeMode
import com.example.data.model.UserDto
import com.example.data.network.ApiError
import com.example.data.network.ApiResult
import com.example.data.network.DropThingNetworkClient
import com.example.data.transfer.FileTransferHelper
import com.example.data.transfer.SelectedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

data class FileUploadProgress(
    val currentFileIndex: Int,
    val totalFiles: Int,
    val fileName: String,
    val fileFraction: Float
) {
    val overallFraction: Float
        get() {
            if (totalFiles <= 0) return 0f
            return ((currentFileIndex.toFloat() + fileFraction.coerceIn(0f, 1f)) / totalFiles.toFloat())
                .coerceIn(0f, 1f)
        }
}

data class SequentialUploadResult(
    val uploadedItems: List<ItemDto>,
    val failedFileNames: List<String>,
    val firstError: ApiError?
)

class DropThingRepository(
    private val context: Context,
    private val networkClient: DropThingNetworkClient,
    private val preferences: AppPreferences
) {
    private val api = networkClient.apiService

    val authTokenFlow: Flow<String?> = preferences.authTokenFlow
    val themeModeFlow: Flow<ThemeMode> = preferences.themeModeFlow
    val recentPinsFlow: Flow<List<RecentPinEntry>> = preferences.recentPinsFlow

    suspend fun hydrateAuthToken(): String? = preferences.hydrateToken()

    fun isSignedInSync(): Boolean = !preferences.getCachedToken().isNullOrBlank()

    suspend fun setThemeMode(mode: ThemeMode) = preferences.setThemeMode(mode)

    suspend fun clearRecentPins() = preferences.clearRecentPins()

    suspend fun removeRecentPin(code: String) = preferences.removeRecentPin(code)

    /**
     * Fire-and-forget pre-warm called on app launch so Render free-tier wakes up
     * while the user is typing their PIN or selecting files.
     */
    suspend fun preWarmServer() = withContext(Dispatchers.IO) {
        try {
            api.health()
        } catch (_: Exception) {
            // Silently ignore pre-warm failures
        }
    }

    suspend fun checkHealth(): ApiResult<HealthResponse> = withContext(Dispatchers.IO) {
        networkClient.safeCall { api.health() }
    }

    suspend fun register(name: String, email: String, password: String): ApiResult<AuthResponse> =
        withContext(Dispatchers.IO) {
            val result = networkClient.safeCall {
                api.register(RegisterRequest(name.trim(), email.trim(), password))
            }
            if (result is ApiResult.Success) {
                preferences.saveAuthToken(result.data.token)
            }
            result
        }

    suspend fun login(email: String, password: String): ApiResult<AuthResponse> =
        withContext(Dispatchers.IO) {
            val result = networkClient.safeCall {
                api.login(LoginRequest(email.trim(), password))
            }
            if (result is ApiResult.Success) {
                preferences.saveAuthToken(result.data.token)
            }
            result
        }

    suspend fun getMe(): ApiResult<UserDto> = withContext(Dispatchers.IO) {
        when (val result = networkClient.safeCall { api.getMe() }) {
            is ApiResult.Success -> ApiResult.Success(result.data.user)
            is ApiResult.Failure -> {
                if (result.error is ApiError.Unauthorized) {
                    preferences.clearAuthToken()
                }
                result
            }
        }
    }

    /**
     * Express backend has NO logout endpoint: logout deletes the JWT locally.
     */
    suspend fun logoutLocal() {
        preferences.clearAuthToken()
    }

    suspend fun createQuickDrop(name: String?): ApiResult<AnchoredFolder> =
        withContext(Dispatchers.IO) {
            val cleanName = name?.trim()?.takeIf { it.isNotEmpty() }
            when (val result = networkClient.safeCall { api.createQuickDrop(QuickDropRequest(cleanName)) }) {
                is ApiResult.Success -> {
                    val anchored = AnchoredFolder(result.data.folder, SystemClock.elapsedRealtime())
                    preferences.recordRecentPin(
                        code = anchored.folder.code,
                        label = anchored.folder.name,
                        isTemporary = true
                    )
                    ApiResult.Success(anchored)
                }
                is ApiResult.Failure -> result
            }
        }

    suspend fun createPermanentFolder(name: String, customCode: String?): ApiResult<AnchoredFolder> =
        withContext(Dispatchers.IO) {
            val cleanCode = customCode?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            when (
                val result = networkClient.safeCall {
                    api.createPermanentFolder(PermanentFolderRequest(name.trim(), cleanCode))
                }
            ) {
                is ApiResult.Success -> {
                    val anchored = AnchoredFolder(result.data.folder, SystemClock.elapsedRealtime())
                    preferences.recordRecentPin(
                        code = anchored.folder.code,
                        label = anchored.folder.name,
                        isTemporary = false
                    )
                    ApiResult.Success(anchored)
                }
                is ApiResult.Failure -> result
            }
        }

    suspend fun getMyFolders(): ApiResult<List<AnchoredFolder>> = withContext(Dispatchers.IO) {
        when (val result = networkClient.safeCall { api.getMyFolders() }) {
            is ApiResult.Success -> {
                val now = SystemClock.elapsedRealtime()
                ApiResult.Success(result.data.folders.map { AnchoredFolder(it, now) })
            }
            is ApiResult.Failure -> {
                if (result.error is ApiError.Unauthorized) {
                    preferences.clearAuthToken()
                }
                result
            }
        }
    }

    suspend fun unlockFolder(rawCode: String): ApiResult<AnchoredFolderContents> =
        withContext(Dispatchers.IO) {
            val normalizedCode = rawCode.trim().uppercase()
            when (val result = networkClient.safeCall { api.getFolderByCode(normalizedCode) }) {
                is ApiResult.Success -> {
                    val anchored = AnchoredFolder(result.data.folder, SystemClock.elapsedRealtime())
                    preferences.recordRecentPin(
                        code = anchored.folder.code,
                        label = anchored.folder.name,
                        isTemporary = anchored.isTemporary
                    )
                    ApiResult.Success(
                        AnchoredFolderContents(
                            anchoredFolder = anchored,
                            items = result.data.items
                        )
                    )
                }
                is ApiResult.Failure -> result
            }
        }

    suspend fun deleteFolder(folderId: String): ApiResult<Unit> = withContext(Dispatchers.IO) {
        networkClient.safeCall { api.deleteFolder(folderId) }
    }

    suspend fun addTextItem(folderId: String, title: String?, textContent: String): ApiResult<ItemDto> =
        withContext(Dispatchers.IO) {
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
            when (
                val result = networkClient.safeCall {
                    api.addTextItem(
                        CreateTextItemRequest(
                            folderId = folderId,
                            title = cleanTitle,
                            textContent = textContent
                        )
                    )
                }
            ) {
                is ApiResult.Success -> ApiResult.Success(result.data.item)
                is ApiResult.Failure -> result
            }
        }

    /**
     * Uploads files sequentially one-by-one to POST /items/upload (field "folderId" + part "files")
     * so Render free-tier servers don't time out under parallel multi-file load.
     */
    suspend fun uploadFilesSequentially(
        folderId: String,
        files: List<SelectedFile>,
        onProgress: (FileUploadProgress) -> Unit
    ): SequentialUploadResult = withContext(Dispatchers.IO) {
        val uploaded = mutableListOf<ItemDto>()
        val failedNames = mutableListOf<String>()
        var firstError: ApiError? = null

        val folderIdBody = folderId.toRequestBody("text/plain".toMediaType())

        files.forEachIndexed { index, file ->
            onProgress(
                FileUploadProgress(
                    currentFileIndex = index,
                    totalFiles = files.size,
                    fileName = file.displayName,
                    fileFraction = 0f
                )
            )
            val streamingBody = FileTransferHelper.createStreamingRequestBody(
                context = context,
                file = file
            ) { written, total ->
                val fraction = if (total > 0L) (written.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0.5f
                onProgress(
                    FileUploadProgress(
                        currentFileIndex = index,
                        totalFiles = files.size,
                        fileName = file.displayName,
                        fileFraction = fraction
                    )
                )
            }
            val safeUploadName = FileTransferHelper.sanitizeFilename(file.displayName)
            val part = MultipartBody.Part.createFormData("files", safeUploadName, streamingBody)

            when (val res = networkClient.safeCall { api.uploadFile(folderIdBody, part) }) {
                is ApiResult.Success -> {
                    uploaded.addAll(res.data.items)
                    onProgress(
                        FileUploadProgress(
                            currentFileIndex = index,
                            totalFiles = files.size,
                            fileName = file.displayName,
                            fileFraction = 1f
                        )
                    )
                }
                is ApiResult.Failure -> {
                    failedNames.add(file.displayName)
                    if (firstError == null) firstError = res.error
                }
            }
        }

        SequentialUploadResult(
            uploadedItems = uploaded,
            failedFileNames = failedNames,
            firstError = firstError
        )
    }

    suspend fun downloadItemToDownloads(
        item: ItemDto,
        onProgress: (Float) -> Unit
    ): ApiResult<Uri> = withContext(Dispatchers.IO) {
        val responseResult = networkClient.safeCall { api.downloadItem(item.id) }
        when (responseResult) {
            is ApiResult.Failure -> responseResult
            is ApiResult.Success -> {
                try {
                    val fileName = item.fileName?.takeIf { it.isNotBlank() }
                        ?: item.title?.takeIf { it.isNotBlank() }
                        ?: "dropthing_${item.id}"
                    val savedUri = FileTransferHelper.saveResponseToDownloads(
                        context = context,
                        body = responseResult.data,
                        rawFileName = fileName,
                        mimeType = item.mimeType,
                        expectedSizeBytes = item.fileSize,
                        onProgress = onProgress
                    )
                    ApiResult.Success(savedUri)
                } catch (e: Exception) {
                    ApiResult.Failure(
                        ApiError.Server(e.message ?: "Failed to save downloaded file.")
                    )
                }
            }
        }
    }

    suspend fun deleteItem(itemId: String): ApiResult<Unit> = withContext(Dispatchers.IO) {
        networkClient.safeCall { api.deleteItem(itemId) }
    }
}
