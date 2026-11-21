package com.example.midikaraokeplayer.util

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * Native Android DownloadManager helper for downloading BosSing Master Data Pack (BosSing.zip)
 * directly from Google Drive in the background with progress notifications.
 */
object GDriveDownloaderManager {

    private const val TAG = "GDriveDownloader"

    // Default configurable Google Drive File ID & Direct Download URL
    @Volatile
    var gDriveFileId: String = "1HdITqHX5VuNCRJyo2oPOmDU9HtVlNcK2"
        set(value) {
            field = value.trim()
        }

    fun getDirectDownloadUrl(fileId: String = gDriveFileId): String {
        val cleanId = fileId.trim().ifEmpty { "1HdITqHX5VuNCRJyo2oPOmDU9HtVlNcK2" }
        return "https://drive.usercontent.google.com/download?id=$cleanId&export=download&confirm=t"
    }

    /**
     * Enqueues the BosSing Master Package download into Android's native system DownloadManager.
     */
    fun startNativeDownload(context: Context, fileId: String = gDriveFileId): Long {
        return try {
            val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: return -1L

            val downloadUrl = getDirectDownloadUrl(fileId)
            val request = DownloadManager.Request(Uri.parse(downloadUrl)).apply {
                setTitle("BosSing Karaoke 48k Song Pack")
                setDescription("Downloading BosSing master songs.blob & soundbanks...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "BosSing.zip")
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }

            val downloadId = downloadManager.enqueue(request)
            Log.i(TAG, "Enqueued native Android DownloadManager task ID $downloadId for URL $downloadUrl")
            registerDownloadReceiver(context, downloadId)
            downloadId
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start native DownloadManager: ${e.message}", e)
            -1L
        }
    }

    private fun registerDownloadReceiver(context: Context, targetDownloadId: Long) {
        try {
            val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
                    if (id == targetDownloadId) {
                        Log.i(TAG, "Native DownloadManager completed download ID $id!")
                        ctx?.let { c ->
                            CoroutineScope(Dispatchers.IO).launch {
                                autoExtractDownloadedZip(c)
                            }
                        }
                        try {
                            ctx?.unregisterReceiver(this)
                        } catch (_: Exception) {}
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(receiver, filter)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed registering download receiver: ${e.message}")
        }
    }

    fun getWritableDownloadFile(context: Context, fileName: String = "BosSing.zip"): File {
        val candidates = listOf(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            File("/storage/emulated/0/Download"),
            File("/sdcard/Download"),
            File("/storage/emulated/0/BosSing"),
            File("/sdcard/BosSing"),
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            File(context.filesDir, "Downloads")
        )
        for (dir in candidates) {
            if (dir != null) {
                try {
                    if (!dir.exists()) dir.mkdirs()
                    if (dir.exists()) {
                        val testFile = File(dir, ".test_down_perm")
                        if (testFile.createNewFile()) {
                            testFile.delete()
                            return File(dir, fileName)
                        }
                    }
                } catch (_: Exception) {}
            }
        }
        val fallback = File(context.filesDir, "Downloads").apply { if (!exists()) mkdirs() }
        return File(fallback, fileName)
    }

    fun findDownloadedZipFile(context: Context): File? {
        val appDownloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val publicDownloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

        val candidateFiles = mutableListOf<File>()
        if (publicDownloadsDir != null) {
            candidateFiles.add(File(publicDownloadsDir, "BosSing.zip"))
            candidateFiles.add(File(publicDownloadsDir, "BosSing.7z"))
            candidateFiles.add(File(publicDownloadsDir, "BosSing-1.zip"))
            candidateFiles.add(File(publicDownloadsDir, "BosSing (1).zip"))
        }
        candidateFiles.add(File("/storage/emulated/0/Download/BosSing.zip"))
        candidateFiles.add(File("/sdcard/Download/BosSing.zip"))
        candidateFiles.add(File("/storage/emulated/0/BosSing/BosSing.zip"))
        candidateFiles.add(File("/sdcard/BosSing.zip"))
        candidateFiles.add(File("/sdcard/BosSing.7z"))
        if (appDownloadsDir != null) {
            candidateFiles.add(File(appDownloadsDir, "BosSing.zip"))
            candidateFiles.add(File(appDownloadsDir, "BosSing.7z"))
        }
        candidateFiles.add(File(context.filesDir, "Downloads/BosSing.zip"))

        val found = candidateFiles.firstOrNull { it.exists() && it.length() > 500_000L }
        if (found != null) return found

        val searchDirs = listOfNotNull(publicDownloadsDir, appDownloadsDir, File("/storage/emulated/0/Download"))
        for (dir in searchDirs) {
            if (dir.exists() && dir.isDirectory) {
                val match = dir.listFiles()?.firstOrNull { f ->
                    f.isFile && f.length() > 500_000L && f.name.lowercase().startsWith("bossing") && (f.name.endsWith(".zip", ignoreCase = true) || f.name.endsWith(".7z", ignoreCase = true))
                }
                if (match != null) return match
            }
        }
        return null
    }

    fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    fun requestAllFilesAccess(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            } catch (_: Exception) {
                try {
                    val intent = Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {}
            }
        } else {
            try {
                val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }

    fun getWritableTargetRootDir(context: Context): File {
        val candidates = listOf(
            File("/storage/emulated/0/BosSing"),
            File("/sdcard/BosSing"),
            File(Environment.getExternalStorageDirectory(), "BosSing"),
            context.getExternalFilesDir(null)?.let { File(it, "BosSing") }
        )
        for (dir in candidates) {
            if (dir != null) {
                try {
                    if (!dir.exists()) dir.mkdirs()
                    if (dir.exists()) {
                        val testFile = File(dir, ".write_test")
                        if (testFile.createNewFile()) {
                            testFile.delete()
                            return dir
                        }
                    }
                } catch (_: Exception) {}
            }
        }
        val fallback = File(context.filesDir, "BosSing").apply { if (!exists()) mkdirs() }
        return fallback
    }

    fun getTargetStorageDisplayPath(context: Context): String {
        return getWritableTargetRootDir(context).absolutePath
    }

    fun triggerMediaScan(context: Context, rootDir: File) {
        try {
            val paths = mutableListOf<String>()
            paths.add(rootDir.absolutePath)
            if (rootDir.isDirectory) {
                rootDir.walkTopDown().maxDepth(3).forEach { file ->
                    paths.add(file.absolutePath)
                }
            }
            android.media.MediaScannerConnection.scanFile(
                context,
                paths.toTypedArray(),
                null
            ) { path, _ ->
                Log.d(TAG, "MediaScanner indexed: $path")
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaScanner error: ${e.message}")
        }
    }

    /**
     * Checks if BosSing files or downloaded zip exist in private app sandbox,
     * and if public root storage is writable, copies them directly into /storage/emulated/0/BosSing
     * and /storage/emulated/0/Download/BosSing.zip so the user immediately sees them in their file explorer.
     */
    fun migrateSandboxFilesToPublicStorage(context: Context): Boolean {
        val publicTargetDir = File("/storage/emulated/0/BosSing")
        val appSandboxDir = context.getExternalFilesDir(null)?.let { File(it, "BosSing") } ?: File(context.filesDir, "BosSing")

        var migratedAny = false

        // 1. Migrate unpacked catalog files if public storage is writable
        try {
            if (!publicTargetDir.exists()) publicTargetDir.mkdirs()
            val testFile = File(publicTargetDir, ".write_test")
            if (testFile.createNewFile()) {
                testFile.delete()

                val sandboxIdx = when {
                    File(appSandboxDir, "Data/songs.idx").exists() -> File(appSandboxDir, "Data/songs.idx")
                    File(appSandboxDir, "songs.idx").exists() -> File(appSandboxDir, "songs.idx")
                    File(appSandboxDir, "data/songs.idx").exists() -> File(appSandboxDir, "data/songs.idx")
                    else -> null
                }
                val sandboxBlob = when {
                    File(appSandboxDir, "Data/songs.blob").exists() -> File(appSandboxDir, "Data/songs.blob")
                    File(appSandboxDir, "songs.blob").exists() -> File(appSandboxDir, "songs.blob")
                    File(appSandboxDir, "data/songs.blob").exists() -> File(appSandboxDir, "data/songs.blob")
                    else -> null
                }
                val publicIdx = File(publicTargetDir, "Data/songs.idx")
                val publicBlob = File(publicTargetDir, "Data/songs.blob")
                val publicRootIdx = File(publicTargetDir, "songs.idx")
                val publicRootBlob = File(publicTargetDir, "songs.blob")

                val hasPublicCatalog = (publicIdx.exists() || publicRootIdx.exists()) && (publicBlob.exists() || publicRootBlob.exists())
                if (sandboxIdx != null && sandboxBlob != null && !hasPublicCatalog) {
                    Log.i(TAG, "Migrating sandbox BosSing catalog files to ${publicTargetDir.absolutePath}...")
                    appSandboxDir.walkTopDown().forEach { file ->
                        val relPath = file.relativeTo(appSandboxDir).path
                        val targetOut = File(publicTargetDir, relPath)
                        if (file.isDirectory) {
                            targetOut.mkdirs()
                        } else if (!targetOut.exists() || targetOut.length() != file.length()) {
                            file.copyTo(targetOut, overwrite = true)
                        }
                    }
                    BosSingDirectoryManager.ensureAllDirectoriesAndReadmesExist(context)
                    triggerMediaScan(context, publicTargetDir)
                    migratedAny = true
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Sandbox catalog migration skipped: ${e.message}")
        }

        // 2. Migrate downloaded BosSing.zip to public Download folder if present
        try {
            val publicDownloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val appDownloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (publicDownloadsDir != null && appDownloadsDir != null) {
                val sandboxZip = File(appDownloadsDir, "BosSing.zip")
                val publicZip = File(publicDownloadsDir, "BosSing.zip")
                if (sandboxZip.exists() && sandboxZip.length() > 500_000L && !publicZip.exists()) {
                    if (publicDownloadsDir.exists() || publicDownloadsDir.mkdirs()) {
                        val testF = File(publicDownloadsDir, ".test_perm")
                        if (testF.createNewFile()) {
                            testF.delete()
                            Log.i(TAG, "Copying downloaded zip to ${publicZip.absolutePath}...")
                            sandboxZip.copyTo(publicZip, overwrite = true)
                            triggerMediaScan(context, publicZip)
                            migratedAny = true
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Sandbox zip migration skipped: ${e.message}")
        }

        return migratedAny
    }

    /**
     * Auto-extracts downloaded BosSing.zip / BosSing.7z from Download folder directly into BosSing storage.
     * Reports live progress (current file name, count, percentage) to UI.
     */
    fun autoExtractDownloadedZip(
        context: Context,
        onProgress: (currentEntry: String, extractedCount: Int, percent: Int) -> Unit = { _, _, _ -> }
    ): Boolean {
        val downloadedZip = findDownloadedZipFile(context)
        if (downloadedZip == null) {
            Log.e(TAG, "No downloaded BosSing.zip found in candidate directories.")
            return false
        }
        val targetRootDir = getWritableTargetRootDir(context)

        Log.i(TAG, "Auto-extracting ${downloadedZip.absolutePath} to ${targetRootDir.absolutePath}...")
        val success = BosSingZipExtractor.extractZipFile(downloadedZip, targetRootDir, onProgress)
        if (success) {
            Log.i(TAG, "Auto-extraction completed successfully into ${targetRootDir.absolutePath}!")
            BosSingDirectoryManager.ensureAllDirectoriesAndReadmesExist(context)
            triggerMediaScan(context, targetRootDir)
            downloadedZip.parentFile?.let { triggerMediaScan(context, it) }
        }
        return success
    }

    /**
     * In-App Direct Coroutine HTTP Downloader.
     * Bypasses system DownloadManager and downloads GDrive package directly inside app thread with live 64KB progress callback.
     */
    fun downloadDirectWithProgress(
        context: Context,
        fileId: String = gDriveFileId,
        onProgress: (bytesRead: Long, totalBytes: Long, percent: Int) -> Unit
    ): File? {
        val downloadUrl = getDirectDownloadUrl(fileId)
        val targetFile = getWritableDownloadFile(context, "BosSing.zip")

        try {
            var url = java.net.URL(downloadUrl)
            var connection = url.openConnection() as java.net.HttpURLConnection
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 20000
            connection.readTimeout = 30000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) BosSingKaraoke/1.0")
            connection.connect()

            var responseCode = connection.responseCode
            var redirectCount = 0
            var cookies: String? = connection.getHeaderField("Set-Cookie")

            while ((responseCode == 301 || responseCode == 302 || responseCode == 303 || responseCode == 307) && redirectCount < 6) {
                val newUrlStr = connection.getHeaderField("Location") ?: break
                url = java.net.URL(newUrlStr)
                connection = url.openConnection() as java.net.HttpURLConnection
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = true
                connection.connectTimeout = 20000
                connection.readTimeout = 30000
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) BosSingKaraoke/1.0")
                if (!cookies.isNullOrBlank()) {
                    connection.setRequestProperty("Cookie", cookies)
                }
                connection.connect()
                responseCode = connection.responseCode
                val newCookies = connection.getHeaderField("Set-Cookie")
                if (!newCookies.isNullOrBlank()) {
                    cookies = newCookies
                }
                redirectCount++
            }

            if (responseCode != 200 && responseCode != 206) {
                Log.e(TAG, "HTTP error $responseCode downloading $downloadUrl")
                return null
            }

            var contentLength = connection.contentLengthLong
            // If server does not report content length (e.g. gzip or chunked), estimate based on ~620MB
            val estimatedTotalBytes = if (contentLength > 50_000_000L) contentLength else 620_000_000L

            val inputStream = connection.inputStream
            val outputStream = java.io.FileOutputStream(targetFile)

            val buffer = ByteArray(65536)
            var bytesReadTotal = 0L
            var read: Int

            while (inputStream.read(buffer).also { read = it } != -1) {
                outputStream.write(buffer, 0, read)
                bytesReadTotal += read
                val reportedTotal = if (contentLength > 0) contentLength else estimatedTotalBytes
                val pct = ((bytesReadTotal * 100) / reportedTotal).toInt().coerceIn(0, 99)
                onProgress(bytesReadTotal, reportedTotal, pct)
            }

            outputStream.flush()
            outputStream.close()
            inputStream.close()

            // 100% complete signal
            onProgress(bytesReadTotal, bytesReadTotal, 100)

            if (targetFile.exists() && targetFile.length() > 500_000L) {
                Log.i(TAG, "Download finished successfully: ${targetFile.absolutePath} (${targetFile.length()} bytes)")
                return targetFile
            }
        } catch (e: Exception) {
            Log.e(TAG, "Direct HTTP coroutine download failed: ${e.message}", e)
        }
        return null
    }

    data class DownloadProgress(
        val downloadId: Long,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progressPercent: Int,
        val status: Int
    )

    fun getDownloadProgress(context: Context, downloadId: Long): DownloadProgress {
        if (downloadId <= 0L) return DownloadProgress(downloadId, 0L, 0L, 0, DownloadManager.STATUS_FAILED)
        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return DownloadProgress(downloadId, 0L, 0L, 0, DownloadManager.STATUS_FAILED)

        val query = DownloadManager.Query().setFilterById(downloadId)
        try {
            downloadManager.query(query)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val bytesDownloadedCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalBytesCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)

                    val bytesDownloaded = if (bytesDownloadedCol != -1) cursor.getLong(bytesDownloadedCol) else 0L
                    val totalBytes = if (totalBytesCol != -1) cursor.getLong(totalBytesCol) else 0L
                    val status = if (statusCol != -1) cursor.getInt(statusCol) else DownloadManager.STATUS_RUNNING

                    val pct = if (totalBytes > 0) ((bytesDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100) else 0
                    return DownloadProgress(downloadId, bytesDownloaded, totalBytes, pct, status)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error querying download progress: ${e.message}")
        }
        return DownloadProgress(downloadId, 0L, 0L, 0, DownloadManager.STATUS_RUNNING)
    }
}
