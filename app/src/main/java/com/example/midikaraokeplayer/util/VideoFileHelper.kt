package com.example.midikaraokeplayer.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.midikaraokeplayer.model.VideoBackgroundInfo
import java.util.Locale

/**
 * Utility helper for inspecting and querying video files (MP4, MKV, WebM, 3GP)
 * selected via the Storage Access Framework document picker.
 */
object VideoFileHelper {

    private val SUPPORTED_EXTENSIONS = listOf("mp4", "mkv", "webm", "3gp", "mov", "ts")

    /**
     * Inspects a selected video Uri and returns a [VideoBackgroundInfo] metadata object.
     */
    fun parseVideoDetails(
        context: Context,
        uri: Uri,
        isMuted: Boolean = true,
        isMp4KaraokeMode: Boolean = false
    ): Result<VideoBackgroundInfo> {
        return runCatching {
            val (fileName, fileSize) = queryFileDetails(context, uri)

            val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val mimeType = context.contentResolver.getType(uri) ?: ""

            val isVideoMime = mimeType.startsWith("video/")
            val isSupportedExt = extension in SUPPORTED_EXTENSIONS

            if (!isVideoMime && !isSupportedExt && extension.isNotEmpty()) {
                throw IllegalArgumentException(
                    "Unsupported video format: .$extension. Please select an MP4, MKV, or WebM video file."
                )
            }

            VideoBackgroundInfo(
                uri = uri,
                fileName = fileName,
                fileSizeFormatted = formatFileSize(fileSize),
                isMuted = isMuted,
                isMp4KaraokeMode = isMp4KaraokeMode
            )
        }
    }

    private fun queryFileDetails(context: Context, uri: Uri): Pair<String, Long> {
        var name = "background_video.mp4"
        var size = 0L

        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)

                if (nameIndex != -1) {
                    name = cursor.getString(nameIndex) ?: name
                }
                if (sizeIndex != -1) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }

        return Pair(name, size)
    }

    private fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.ROOT, "%.1f GB", gb)
            mb >= 1.0 -> String.format(Locale.ROOT, "%.1f MB", mb)
            else -> String.format(Locale.ROOT, "%.1f KB", kb)
        }
    }
}
