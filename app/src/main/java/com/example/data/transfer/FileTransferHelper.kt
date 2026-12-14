package com.example.data.transfer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okio.BufferedSink
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

data class SelectedFile(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val stagedFile: File? = null
)

object FileTransferHelper {

    private const val BUFFER_SIZE = 32 * 1024

    fun resolveSelectedFile(context: Context, uri: Uri): SelectedFile {
        val contentResolver = context.contentResolver
        var name = "file_${System.currentTimeMillis()}"
        var size = -1L

        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                }
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }

        val mime = contentResolver.getType(uri)
            ?: guessMimeFromName(name)
            ?: "application/octet-stream"

        return SelectedFile(
            uri = uri,
            displayName = name,
            sizeBytes = size,
            mimeType = mime
        )
    }

    /**
     * Copies a shared content:// URI into an app cache file immediately while the Share Sheet
     * temporary URI read grant is active, preventing SecurityException if the user waits before tapping Upload.
     */
    suspend fun stageSharedUri(context: Context, uri: Uri): SelectedFile? = withContext(Dispatchers.IO) {
        try {
            val resolved = resolveSelectedFile(context, uri)
            val cacheDir = File(context.cacheDir, "shared_staging").apply { mkdirs() }
            val safeName = sanitizeFilename(resolved.displayName)
            val dest = File(cacheDir, "${System.currentTimeMillis()}_$safeName")

            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output, BUFFER_SIZE)
                }
            } ?: return@withContext null

            resolved.copy(
                sizeBytes = if (dest.length() > 0) dest.length() else resolved.sizeBytes,
                stagedFile = dest
            )
        } catch (_: Exception) {
            null
        }
    }

    fun cleanupStagedFiles(files: List<SelectedFile>) {
        files.forEach { selected ->
            try {
                selected.stagedFile?.delete()
            } catch (_: Exception) {
                // Ignore cleanup failure
            }
        }
    }

    /**
     * Streams a file directly from ContentResolver (or staged cache file) without buffering into RAM.
     */
    fun createStreamingRequestBody(
        context: Context,
        file: SelectedFile,
        onProgress: (bytesWritten: Long, totalBytes: Long) -> Unit
    ): RequestBody {
        val appContext = context.applicationContext
        val contentType = file.mimeType.toMediaTypeOrNull() ?: "application/octet-stream".toMediaTypeOrNull()

        return object : RequestBody() {
            override fun contentType(): MediaType? = contentType

            override fun contentLength(): Long {
                val staged = file.stagedFile
                return when {
                    staged != null && staged.exists() -> staged.length()
                    file.sizeBytes >= 0L -> file.sizeBytes
                    else -> -1L
                }
            }

            override fun writeTo(sink: BufferedSink) {
                val total = contentLength()
                val staged = file.stagedFile
                val inputStream = if (staged != null && staged.exists()) {
                    FileInputStream(staged)
                } else {
                    appContext.contentResolver.openInputStream(file.uri)
                        ?: throw IOException("Unable to read selected file: ${file.displayName}")
                }

                inputStream.use { input ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var written = 0L
                    var lastReportMs = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        sink.write(buffer, 0, read)
                        written += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 80L || (total > 0 && written >= total)) {
                            lastReportMs = now
                            onProgress(written, total)
                        }
                    }
                    onProgress(written, if (total > 0) total else written)
                }
            }
        }
    }

    /**
     * Pure API 29+ (minSdk = 29) MediaStore.Downloads writer.
     * Uses JSON item.file_name directly rather than encoded Content-Disposition headers.
     */
    suspend fun saveResponseToDownloads(
        context: Context,
        body: ResponseBody,
        rawFileName: String,
        mimeType: String?,
        expectedSizeBytes: Long?,
        onProgress: (Float) -> Unit
    ): Uri = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val safeName = sanitizeFilename(rawFileName)
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
            ?: guessMimeFromName(safeName)
            ?: "application/octet-stream"

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.MIME_TYPE, resolvedMime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DropThing")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not create download entry in MediaStore.")

        try {
            val totalBytes = when {
                body.contentLength() > 0L -> body.contentLength()
                expectedSizeBytes != null && expectedSizeBytes > 0L -> expectedSizeBytes
                else -> -1L
            }

            resolver.openOutputStream(itemUri)?.use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var downloaded = 0L
                    var lastReport = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (totalBytes > 0 && (now - lastReport >= 80L || downloaded >= totalBytes)) {
                            lastReport = now
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            } ?: throw IOException("Could not open output stream for download.")

            val completed = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, completed, null, null)
            onProgress(1f)
            itemUri
        } catch (e: Exception) {
            resolver.delete(itemUri, null, null)
            throw e
        } finally {
            body.close()
        }
    }

    fun sanitizeFilename(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim('.')
        return cleaned.ifBlank { "dropthing_file_${System.currentTimeMillis()}" }
    }

    private fun guessMimeFromName(name: String): String? {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }

    fun formatByteSize(bytes: Long?): String {
        val safe = (bytes ?: 0L).coerceAtLeast(0L)
        if (safe < 1024L) return "$safe B"
        val exp = (ln(safe.toDouble()) / ln(1024.0)).toInt().coerceAtMost(4)
        val unit = "KMGT"[exp - 1]
        val value = safe / 1024.0.pow(exp.toDouble())
        return if (value >= 100) {
            String.format(Locale.US, "%.0f %sB", value, unit)
        } else {
            String.format(Locale.US, "%.1f %sB", value, unit)
        }
    }

    fun formatCountdown(remainingSeconds: Long?): String {
        if (remainingSeconds == null) return "Permanent"
        if (remainingSeconds <= 0L) return "Expired"
        val hours = remainingSeconds / 3600L
        val minutes = (remainingSeconds % 3600L) / 60L
        val seconds = remainingSeconds % 60L
        return when {
            hours > 0 -> String.format(Locale.US, "%dh %02dm %02ds", hours, minutes, seconds)
            minutes > 0 -> String.format(Locale.US, "%dm %02ds", minutes, seconds)
            else -> String.format(Locale.US, "%ds", seconds)
        }
    }
}
