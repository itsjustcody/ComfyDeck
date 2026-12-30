package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

data class ExportResult(
    val displayPath: String,
    val uri: Uri?
)

class ImageExporter(private val context: Context) {

    /**
     * Saves an image to the device Gallery (Pictures/ComfyDeck) using Scoped Storage MediaStore APIs
     * without requiring broad legacy storage permissions.
     */
    suspend fun exportBytesToGallery(
        rawBytes: ByteArray,
        baseFilename: String,
        format: ExportFormat
    ): Result<ExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedBytes = transcodeIfNeeded(rawBytes, format)
            saveEncodedBytesToMediaStore(encodedBytes, baseFilename, format)
        }
    }

    suspend fun exportBitmapToGallery(
        bitmap: Bitmap,
        baseFilename: String,
        format: ExportFormat
    ): Result<ExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedBytes = encodeBitmap(bitmap, format)
            saveEncodedBytesToMediaStore(encodedBytes, baseFilename, format)
        }
    }

    suspend fun exportBytesToUri(
        rawBytes: ByteArray,
        targetUri: Uri,
        format: ExportFormat
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedBytes = transcodeIfNeeded(rawBytes, format)
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                out.write(encodedBytes)
                out.flush()
            } ?: throw IOException("Unable to open destination file stream")
        }
    }

    suspend fun createShareIntent(
        rawBytes: ByteArray,
        baseFilename: String,
        format: ExportFormat
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedBytes = transcodeIfNeeded(rawBytes, format)
            val shareDir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            val safeName = sanitizeFilename(baseFilename)
            val file = File(shareDir, "${safeName}.${format.extension}")
            file.writeBytes(encodedBytes)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    private fun saveEncodedBytesToMediaStore(
        bytes: ByteArray,
        baseFilename: String,
        format: ExportFormat
    ): ExportResult {
        val safeName = sanitizeFilename(baseFilename)
        val displayName = "${safeName}_${System.currentTimeMillis()}.${format.extension}"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/ComfyDeck"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Failed to create MediaStore entry")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IOException("Failed to write image stream")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                ExportResult("Pictures/ComfyDeck/$displayName", uri)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                "ComfyDeck"
            ).apply { mkdirs() }
            val outFile = File(dir, displayName)
            outFile.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            ExportResult("Pictures/ComfyDeck/$displayName", uri)
        }
    }

    private fun transcodeIfNeeded(rawBytes: ByteArray, format: ExportFormat): ByteArray {
        val isPngSource = rawBytes.size >= 4 &&
            (rawBytes[0].toInt() and 0xFF) == 0x89 &&
            (rawBytes[1].toInt() and 0xFF) == 0x50
        if (format == ExportFormat.PNG && isPngSource) {
            // Preserve original ComfyUI PNG metadata chunks when exporting as lossless PNG!
            return rawBytes
        }
        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return rawBytes
        return try {
            encodeBitmap(bitmap, format)
        } finally {
            bitmap.recycle()
        }
    }

    @Suppress("DEPRECATION")
    private fun encodeBitmap(bitmap: Bitmap, format: ExportFormat): ByteArray {
        val out = ByteArrayOutputStream()
        when (format) {
            ExportFormat.PNG -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            ExportFormat.JPEG -> bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            ExportFormat.WEBP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 92, out)
                } else {
                    bitmap.compress(Bitmap.CompressFormat.WEBP, 92, out)
                }
            }
        }
        return out.toByteArray()
    }

    private fun sanitizeFilename(raw: String): String {
        return raw.substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .ifBlank { "ComfyDeck_Render" }
            .take(48)
    }
}
