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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.example.midikaraokeplayer.BuildConfig
import java.io.File

/**
 * Native Android DownloadManager helper for downloading BosSing Master Data Pack (BosSing.zip)
 * directly from Google Drive in the background with progress notifications.
 */
object GDriveDownloaderManager {

    private const val TAG = "GDriveDownloader"
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Configurable Google Drive File ID injected via BuildConfig (local.properties or GDRIVE_SONG_PACK_ID env var)
    @Volatile
    var gDriveFileId: String = BuildConfig.GDRIVE_SONG_PACK_ID.trim()
        set(value) {
            field = value.trim()
        }

    fun getDirectDownloadUrl(fileId: String = gDriveFileId): String {
        val cleanId = fileId.trim().ifEmpty { BuildConfig.GDRIVE_SONG_PACK_ID.trim() }
        if (cleanId.isEmpty()) return ""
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
            if (downloadUrl.isBlank()) {
                Log.w(TAG, "GDRIVE_SONG_PACK_ID is not configured; skipping native download.")
                return -1L
            }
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
        val appContext = context.applicationContext ?: context
        try {
            val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
                    if (id == targetDownloadId) {
                        val effectiveCtx = ctx ?: appContext
                        val progress = getDownloadProgress(effectiveCtx, id)
                        if (progress.status == DownloadManager.STATUS_SUCCESSFUL) {
                            Log.i(TAG, "Native DownloadManager completed download ID $id!")
                            downloadScope.launch {
                                autoExtractDownloadedZip(effectiveCtx)
                            }
                        } else {
                            Log.w(TAG, "Native DownloadManager finished ID $id with non-success status=${progress.status}; skipping extraction")
                        }
                        try {
                            appContext.unregisterReceiver(this)
                        } catch (_: Exception) {
                            runCatching { ctx?.unregisterReceiver(this) }
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(receiver, filter)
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

    internal fun resolveRedirectUrl(baseUrl: java.net.URL, location: String): java.net.URL {
        return java.net.URL(baseUrl, location)
    }

    private fun isTrustedGoogleHost(host: String): Boolean {
        val h = host.trim().lowercase()
        return h == "google.com" ||
            h.endsWith(".google.com") ||
            h == "googleusercontent.com" ||
            h.endsWith(".googleusercontent.com")
    }

    internal fun shouldForwardCookiesOnRedirect(fromHost: String, toHost: String): Boolean {
        if (fromHost.isBlank() || toHost.isBlank()) return false
        if (fromHost.equals(toHost, ignoreCase = true)) return true
        return isTrustedGoogleHost(fromHost) && isTrustedGoogleHost(toHost)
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
        if (downloadUrl.isBlank()) {
            Log.w(TAG, "GDRIVE_SONG_PACK_ID is not configured; skipping direct download.")
            return null
        }
        val targetFile = getWritableDownloadFile(context, "BosSing.zip")
        var activeConnection: java.net.HttpURLConnection? = null
        var downloadSucceeded = false

        try {
            var url = java.net.URL(downloadUrl)
            var currentConn = (url.openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 20000
                readTimeout = 30000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) BosSingKaraoke/1.0")
                connect()
            }
            activeConnection = currentConn

            var responseCode = currentConn.responseCode
            var redirectCount = 0
            var cookies: String? = currentConn.getHeaderField("Set-Cookie")

            while ((responseCode == 301 || responseCode == 302 || responseCode == 303 || responseCode == 307) && redirectCount < 6) {
                val newUrlStr = currentConn.getHeaderField("Location") ?: break
                val previousHost = url.host ?: ""
                currentConn.disconnect()
                val nextUrl = resolveRedirectUrl(url, newUrlStr)
                val forwardCookies = shouldForwardCookiesOnRedirect(previousHost, nextUrl.host ?: "")
                if (!forwardCookies) {
                    cookies = null
                }
                url = nextUrl
                currentConn = (url.openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 20000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) BosSingKaraoke/1.0")
                    if (forwardCookies && !cookies.isNullOrBlank()) {
                        setRequestProperty("Cookie", cookies)
                    }
                    connect()
                }
                activeConnection = currentConn
                responseCode = currentConn.responseCode
                val newCookies = currentConn.getHeaderField("Set-Cookie")
                if (!newCookies.isNullOrBlank()) {
                    cookies = newCookies
                }
                redirectCount++
            }

            if (responseCode != 200 && responseCode != 206) {
                Log.e(TAG, "HTTP error $responseCode downloading $downloadUrl")
                return null
            }

            val contentLength = currentConn.contentLengthLong
            // If server does not report content length (e.g. gzip or chunked), estimate based on ~620MB
            val estimatedTotalBytes = if (contentLength > 50_000_000L) contentLength else 620_000_000L

            var bytesReadTotal = 0L
            currentConn.inputStream.use { inputStream ->
                java.io.FileOutputStream(targetFile).use { outputStream ->
                    val buffer = ByteArray(65536)
                    var read: Int
                    while (inputStream.read(buffer).also { read = it } != -1) {
                        outputStream.write(buffer, 0, read)
                        bytesReadTotal += read
                        val reportedTotal = if (contentLength > 0) contentLength else estimatedTotalBytes
                        val pct = ((bytesReadTotal * 100) / reportedTotal).toInt().coerceIn(0, 99)
                        onProgress(bytesReadTotal, reportedTotal, pct)
                    }
                    outputStream.flush()
                }
            }

            // 100% complete signal
            onProgress(bytesReadTotal, bytesReadTotal, 100)

            if (targetFile.exists() && targetFile.length() > 500_000L) {
                downloadSucceeded = true
                Log.i(TAG, "Download finished successfully: ${targetFile.absolutePath} (${targetFile.length()} bytes)")
                return targetFile
            }
        } catch (e: Exception) {
            Log.e(TAG, "Direct HTTP coroutine download failed: ${e.message}", e)
        } finally {
            runCatching { activeConnection?.disconnect() }
            if (!downloadSucceeded) {
                runCatching { if (targetFile.exists()) targetFile.delete() }
            }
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
