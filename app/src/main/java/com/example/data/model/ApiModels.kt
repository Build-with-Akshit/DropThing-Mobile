package com.example.data.model

import android.os.SystemClock
import com.example.data.network.LenientBoolean
import com.example.data.network.LenientLong
import com.squareup.moshi.Json
import java.time.Instant

data class HealthResponse(
    val status: String? = null,
    val service: String? = null,
    val timestamp: String? = null
)

data class ErrorResponse(
    val error: String? = null
)

data class RegisterRequest(
    val name: String,
    val email: String,
    val password: String
)

data class LoginRequest(
    val email: String,
    val password: String
)

data class QuickDropRequest(
    val name: String? = null
)

data class PermanentFolderRequest(
    val name: String,
    val customCode: String? = null
)

data class CreateTextItemRequest(
    val folderId: String,
    val title: String? = null,
    val textContent: String
)

data class UserDto(
    val id: String,
    val name: String? = null,
    val email: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "folder_count") @LenientLong val folderCount: Long? = null,
    @Json(name = "total_storage") @LenientLong val totalStorage: Long? = null
)

data class AuthResponse(
    val token: String,
    val user: UserDto
)

data class MeResponse(
    val user: UserDto
)

data class FolderDto(
    val id: String,
    val code: String,
    val name: String? = null,
    @Json(name = "is_temporary") @LenientBoolean val isTemporary: Boolean? = null,
    @Json(name = "expires_at") val expiresAt: String? = null,
    @Json(name = "time_left_seconds") @LenientLong val timeLeftSeconds: Long? = null,
    @Json(name = "item_count") @LenientLong val itemCount: Long? = null,
    @Json(name = "total_size_bytes") @LenientLong val totalSizeBytes: Long? = null,
    @Json(name = "is_owner") @LenientBoolean val isOwner: Boolean? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

data class ItemDto(
    val id: String,
    @Json(name = "folder_id") val folderId: String? = null,
    @Json(name = "item_type") val itemType: String = "file",
    val title: String? = null,
    @Json(name = "text_content") val textContent: String? = null,
    @Json(name = "file_name") val fileName: String? = null,
    @Json(name = "file_size") @LenientLong val fileSize: Long? = null,
    @Json(name = "mime_type") val mimeType: String? = null,
    val category: String? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

data class SingleFolderResponse(
    val folder: FolderDto
)

data class MyFoldersResponse(
    val folders: List<FolderDto> = emptyList()
)

data class FolderContentsResponse(
    val folder: FolderDto,
    val items: List<ItemDto> = emptyList()
)

data class SingleItemResponse(
    val item: ItemDto
)

data class UploadItemsResponse(
    val items: List<ItemDto> = emptyList()
)

/**
 * Anchors a server FolderDto with the device's monotonic elapsedRealtime at response receipt
 * so countdowns stay strictly synced to server-supplied expires_at / time_left_seconds.
 */
data class AnchoredFolder(
    val folder: FolderDto,
    val fetchedAtRealtimeMs: Long = SystemClock.elapsedRealtime()
) {
    val isTemporary: Boolean
        get() = folder.isTemporary == true || folder.expiresAt != null

    /**
     * Computes remaining seconds strictly from server expires_at or time_left_seconds.
     * Returns null for permanent folders with no expiry.
     */
    fun remainingSeconds(nowRealtimeMs: Long = SystemClock.elapsedRealtime()): Long? {
        if (!isTemporary) return null

        val serverTimeLeft = folder.timeLeftSeconds
        if (serverTimeLeft != null) {
            val elapsedSec = ((nowRealtimeMs - fetchedAtRealtimeMs) / 1000L).coerceAtLeast(0L)
            return (serverTimeLeft - elapsedSec).coerceAtLeast(0L)
        }

        val expiresIso = folder.expiresAt ?: return null
        return try {
            val expiryEpochSec = Instant.parse(expiresIso).epochSecond
            val nowEpochSec = Instant.now().epochSecond
            (expiryEpochSec - nowEpochSec).coerceAtLeast(0L)
        } catch (_: Exception) {
            null
        }
    }
}

data class AnchoredFolderContents(
    val anchoredFolder: AnchoredFolder,
    val items: List<ItemDto>
)

data class RecentPinEntry(
    val code: String,
    val label: String,
    val isTemporary: Boolean,
    val timestampMs: Long
)

enum class ThemeMode(val storageKey: String, val displayLabel: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}
