package com.example.midikaraokeplayer.util

import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * High-performance, streaming ZIP archive extractor for BosSing Master Package (BosSing.zip).
 * Extracts songs.idx, songs.blob, SoundFonts, LyricFont, and subfolders directly into target storage
 * with real-time file and progress tracking.
 */
object BosSingZipExtractor {

    private const val TAG = "BosSingZipExtractor"

    fun extractZipFile(
        zipFile: File,
        targetDir: File,
        onProgress: (currentEntry: String, extractedCount: Int, percent: Int) -> Unit = { _, _, _ -> }
    ): Boolean {
        if (!zipFile.exists() || zipFile.length() < 50) {
            Log.e(TAG, "Zip file does not exist or is too small: ${zipFile.absolutePath}")
            return false
        }

        // Verify ZipFile central directory header integrity before extraction
        val isZipValid = runCatching {
            ZipFile(zipFile).use { zf ->
                zf.entries().hasMoreElements()
            }
        }.getOrDefault(false)

        if (!isZipValid) {
            Log.w(TAG, "Zip file ${zipFile.absolutePath} is still downloading or incomplete. Waiting for completion...")
            return false
        }

        if (com.example.midikaraokeplayer.RustBridge.USE_RUST_ZIP_EXTRACTOR) {
            val rustOk = runCatching {
                com.example.midikaraokeplayer.RustBridge.extractZipFile(
                    zipPath = zipFile.absolutePath,
                    targetDir = targetDir.absolutePath,
                    progressCallback = onProgress
                )
            }.getOrDefault(false)

            if (rustOk) {
                Log.i(TAG, "Successfully extracted ${zipFile.name} into ${targetDir.absolutePath} via native Rust")
                return true
            }
        }

        return try {
            if (!targetDir.exists()) targetDir.mkdirs()

            ZipFile(zipFile).use { zf ->
                val totalEntries = zf.size().coerceAtLeast(1)
                var extractedCount = 0
                val entriesEnum = zf.entries()
                val buffer = ByteArray(65536)

                while (entriesEnum.hasMoreElements()) {
                    val entry = entriesEnum.nextElement()
                    val rawName = entry.name.replace('\\', '/')
                    val entryName = rawName.removePrefix("BosSing/").removePrefix("/")

                    if (entryName.isNotBlank() && !entryName.contains("..")) {
                        val outFile = File(targetDir, entryName)
                        val parent = outFile.parentFile
                        if (parent != null && !parent.exists()) {
                            parent.mkdirs()
                        }

                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            if (outFile.exists()) {
                                runCatching { outFile.delete() }
                            }
                            zf.getInputStream(entry).use { input ->
                                FileOutputStream(outFile).use { fos ->
                                    var len: Int
                                    while (input.read(buffer).also { len = it } > 0) {
                                        fos.write(buffer, 0, len)
                                    }
                                }
                            }
                        }
                    }

                    extractedCount++
                    val pct = ((extractedCount * 100) / totalEntries).coerceIn(0, 100)
                    onProgress(entryName.ifBlank { rawName }, extractedCount, pct)
                }
            }
            Log.i(TAG, "Successfully extracted ${zipFile.name} into ${targetDir.absolutePath}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract zip file ${zipFile.absolutePath}: ${e.message}", e)
            false
        }
    }

    fun extractZipStream(
        inputStream: InputStream,
        targetDir: File,
        onProgress: (currentEntry: String, extractedCount: Int) -> Unit = { _, _ -> }
    ): Boolean {
        return try {
            if (!targetDir.exists()) targetDir.mkdirs()

            ZipInputStream(inputStream).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                val buffer = ByteArray(65536)
                var extractedCount = 0

                while (entry != null) {
                    val rawName = entry.name.replace('\\', '/')
                    val entryName = rawName.removePrefix("BosSing/").removePrefix("/")
                    if (entryName.isNotBlank() && !entryName.contains("..")) {
                        val outFile = File(targetDir, entryName)
                        val parent = outFile.parentFile
                        if (parent != null && !parent.exists()) {
                            parent.mkdirs()
                        }

                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            if (outFile.exists()) {
                                runCatching { outFile.delete() }
                            }
                            FileOutputStream(outFile).use { fos ->
                                var len: Int
                                while (zis.read(buffer).also { len = it } > 0) {
                                    fos.write(buffer, 0, len)
                                }
                            }
                        }
                    }
                    extractedCount++
                    onProgress(entryName.ifBlank { rawName }, extractedCount)
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error in ZipInputStream extraction: ${e.message}", e)
            false
        }
    }
}
