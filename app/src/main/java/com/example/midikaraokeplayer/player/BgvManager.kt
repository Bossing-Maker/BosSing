package com.example.midikaraokeplayer.player

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.example.midikaraokeplayer.model.VideoBackgroundInfo
import java.io.File
import java.util.Locale

/**
 * Manages karaoke background videos (BGV) found in the BosSing/BGV directory on device storage.
 * Automatically scans and discovers video files and allows sequential cycling on BGV keypresses.
 */
class BgvManager(private val context: Context) {

    private val supportedExtensions = setOf(
        "mp4", "mkv", "webm", "3gp", "mov", "ts", "m4v", "avi", "mpg", "mpeg", "vob", "flv", "wmv", "asf"
    )
    private var videoFiles: List<File> = emptyList()
    private var currentIndex: Int = -1

    var isAutoMode: Boolean = true
        private set

    init {
        refreshVideoList()
    }

    /**
     * Refreshes the list of available BGV video files STRICTLY from the device's BosSing/BGV directory.
     */
    fun refreshVideoList(): List<File> {
        val candidates = mutableListOf<File>()

        // 1. Primary standard sdcard BosSing/BGV paths
        candidates.add(File("/storage/emulated/0/BosSing/BGV"))
        candidates.add(File("/storage/emulated/0/BosSing/bgv"))
        candidates.add(File("/sdcard/BosSing/BGV"))
        candidates.add(File("/sdcard/BosSing/bgv"))

        // 2. Android external storage directory (BosSing/BGV only)
        Environment.getExternalStorageDirectory()?.let { root ->
            candidates.add(File(root, "BosSing/BGV"))
            candidates.add(File(root, "BosSing/bgv"))
        }

        // 3. Removable USB flash drives & OTG storage volumes (BosSing/BGV only)
        try {
            com.example.midikaraokeplayer.library.UsbStorageScanner.findRemovableUsbDrives(context).forEach { drive ->
                candidates.add(File(drive.rootDirectory, "BosSing/BGV"))
                candidates.add(File(drive.rootDirectory, "BosSing/bgv"))
            }
        } catch (_: Exception) {}

        // 4. Removable SD cards / secondary storage volumes (BosSing/BGV only)
        context.getExternalFilesDirs(null).filterNotNull().forEach { extDir ->
            val rootPath = extDir.absolutePath.substringBefore("/Android/data")
            if (rootPath.isNotEmpty()) {
                candidates.add(File(rootPath, "BosSing/BGV"))
                candidates.add(File(rootPath, "BosSing/bgv"))
            }
            candidates.add(File(extDir, "BosSing/BGV"))
            candidates.add(File(extDir, "BosSing/bgv"))
        }

        // 5. App-specific storage fallback (BosSing/BGV only)
        context.getExternalFilesDir(null)?.let {
            candidates.add(File(it, "BosSing/BGV"))
            candidates.add(File(it, "BosSing/bgv"))
        }
        candidates.add(File(context.filesDir, "BosSing/BGV"))
        candidates.add(File(context.filesDir, "BosSing/bgv"))

        val found = mutableListOf<File>()
        val seenPaths = mutableSetOf<String>()

        fun scanDir(dir: File, depth: Int = 0) {
            if (!dir.exists() || !dir.isDirectory || depth > 2) return
            dir.listFiles()?.forEach { file ->
                if (file.isDirectory) {
                    scanDir(file, depth + 1)
                } else if (file.isFile && file.length() > 0) {
                    val ext = file.extension.lowercase(Locale.ROOT)
                    if (ext in supportedExtensions) {
                        val pathKey = try {
                            file.canonicalPath.lowercase(Locale.ROOT)
                        } catch (_: Exception) {
                            file.absolutePath.lowercase(Locale.ROOT)
                        }
                        if (seenPaths.add(pathKey)) {
                            found.add(file)
                        }
                    }
                }
            }
        }

        for (dir in candidates) {
            scanDir(dir, 0)
        }

        found.sortBy { it.name.lowercase(Locale.ROOT) }
        videoFiles = found
        return videoFiles
    }

    val totalVideos: Int
        get() = videoFiles.size

    val currentVideoIndex: Int
        get() = currentIndex

    var lastSelectedSongBgv: VideoBackgroundInfo? = null
        private set

    private val cachedDefaultBgvs = mutableMapOf<String, VideoBackgroundInfo>()

    /**
     * Retrieves or extracts the official original default idle BGV.
     * When isLandscape is true (Android TV / landscape phone), uses BossingKaraokeBGVLandscape.mp4.
     * When isLandscape is false (portrait phone), uses BosSingKaraoke.mp4.
     * Used when the karaoke player is idle (no active song playing) or after a song ends.
     */
    fun getDefaultIdleBgv(isLandscape: Boolean = false): VideoBackgroundInfo? {
        val targetName = if (isLandscape) "BossingKaraokeBGVLandscape.mp4" else "BosSingKaraoke.mp4"
        cachedDefaultBgvs[targetName]?.let { return it }
        val bgvInfo = extractDefaultBgv("bossingBGVbundled.mp4")
            ?: extractDefaultBgv("bossingBGVbundled_optimized.mp4")
            ?: extractDefaultBgv("bossingBGV.mp4")
            ?: extractDefaultBgv("bossingBGV1.mp4")
            ?: extractDefaultBgv("ColorfulMusicNotes.mp4")
            ?: extractDefaultBgv("Colorful Music Notes.mp4")
            ?: extractDefaultBgv(targetName)
            ?: extractDefaultBgv("BosSingKaraoke.mp4")
        if (bgvInfo != null) {
            cachedDefaultBgvs[targetName] = bgvInfo
            return bgvInfo
        }
        return null
    }

    fun getDefaultLandscapeBgv(): VideoBackgroundInfo? = getDefaultIdleBgv(isLandscape = true)
    fun getDefaultPortraitBgv(): VideoBackgroundInfo? = getDefaultIdleBgv(isLandscape = false)

    private fun extractDefaultBgv(fileName: String): VideoBackgroundInfo? {
        try {
            val assetManager = context.assets
            val assetList = try { assetManager.list("defaultbgv") } catch (_: Exception) { null }
            if (assetList == null || !assetList.contains(fileName)) {
                // If asset is not bundled, remove any old extracted file in filesDir
                try {
                    val destDir = File(context.filesDir, "defaultbgv")
                    val oldFile = File(destDir, fileName)
                    if (oldFile.exists()) {
                        oldFile.delete()
                    }
                } catch (_: Exception) {}
                return null
            }

            val destDir = File(context.filesDir, "defaultbgv")
            if (!destDir.exists()) {
                destDir.mkdirs()
            }
            val targetFile = File(destDir, fileName)
            val assetPath = "defaultbgv/$fileName"
            var needsExtract = !targetFile.exists() || targetFile.length() == 0L

            if (!needsExtract) {
                try {
                    val fd = assetManager.openFd(assetPath)
                    if (targetFile.length() != fd.length) {
                        needsExtract = true
                    }
                    fd.close()
                } catch (_: Exception) {
                    // For asset files where openFd is not available (compressed assets),
                    // if targetFile already exists with a valid size (>= 1MB), do NOT re-extract
                    if (targetFile.length() < 1024L * 1024L) {
                        needsExtract = true
                    }
                }
            }

            if (needsExtract) {
                assetManager.open(assetPath).use { input ->
                    targetFile.outputStream().use { output ->
                        input.copyTo(output, bufferSize = 65536)
                    }
                }
            }

            if (targetFile.exists() && targetFile.length() > 0) {
                return VideoBackgroundInfo(
                    uri = Uri.fromFile(targetFile),
                    fileName = fileName,
                    fileSizeFormatted = formatFileSize(targetFile.length()),
                    isMuted = true,
                    isMp4KaraokeMode = false
                )
            }
        } catch (_: Exception) {
            return null
        }
        return null
    }

    /**
     * Retrieves the initial BGV video (e.g. at app launch).
     */
    /**
     * Returns the formatted button text for the BGV keypad button.
     * When in auto mode: "Auto"
     * When manual: "BGV 1", "BGV 2", ... "BGV N" (Option 2)
     * If no videos exist in the storage directory: "BGV"
     */
    fun getBgvButtonLabel(): String {
        if (videoFiles.isEmpty()) return "BGV"
        if (isAutoMode) return "Auto"
        val num = if (currentIndex in videoFiles.indices) currentIndex + 1 else 1
        return "BGV $num"
    }

    /**
     * Retrieves the initial BGV video (e.g. at app launch).
     */
    fun getInitialBgv(): VideoBackgroundInfo? {
        if (videoFiles.isEmpty()) {
            refreshVideoList()
        }
        if (videoFiles.isEmpty()) return null
        if (isAutoMode) {
            if (currentIndex < 0 || currentIndex >= videoFiles.size) {
                currentIndex = kotlin.random.Random.nextInt(videoFiles.size)
            }
        } else {
            if (currentIndex < 0 || currentIndex >= videoFiles.size) {
                currentIndex = 0
            }
        }
        val info = toVideoBackgroundInfo(videoFiles[currentIndex])
        lastSelectedSongBgv = info
        return info
    }

    /**
     * Cycles to the next BGV in sequence:
     * BGV 1 -> BGV 2 -> ... -> BGV N -> Auto -> BGV 1 ...
     * Returns the updated VideoBackgroundInfo, or null if no videos exist in BosSing/BGV/.
     */
    fun cycleNextBgvMode(): VideoBackgroundInfo? {
        refreshVideoList()
        if (videoFiles.isEmpty()) return null

        if (isAutoMode) {
            // From Auto -> Switch to manual BGV 1
            isAutoMode = false
            currentIndex = 0
            val info = toVideoBackgroundInfo(videoFiles[0])
            lastSelectedSongBgv = info
            return info
        } else {
            if (currentIndex >= videoFiles.size - 1) {
                // Last BGV reached -> switch to Auto mode
                isAutoMode = true
                val info = pickBgvForNewSong() ?: toVideoBackgroundInfo(videoFiles[currentIndex.coerceIn(0, videoFiles.size - 1)])
                lastSelectedSongBgv = info
                return info
            } else {
                // Next manual BGV
                currentIndex++
                val info = toVideoBackgroundInfo(videoFiles[currentIndex])
                lastSelectedSongBgv = info
                return info
            }
        }
    }

    /**
     * Option A: Auto-rotates BGV for every new song played.
     * When in Auto mode: STRICTLY scans and rotates through all BGV videos in the /sdcard/BosSing/BGV/ directory.
     * Bundled BGV assets are reserved for idle mode.
     */
    fun pickBgvForNewSong(): VideoBackgroundInfo? {
        refreshVideoList()
        if (videoFiles.isEmpty()) return null

        if (isAutoMode) {
            val nextIdx = if (videoFiles.size > 1) {
                if (currentIndex in videoFiles.indices) {
                    (currentIndex + 1) % videoFiles.size
                } else {
                    0
                }
            } else {
                0
            }
            currentIndex = nextIdx
            val info = toVideoBackgroundInfo(videoFiles[currentIndex])
            lastSelectedSongBgv = info
            return info
        } else {
            val idx = if (currentIndex in videoFiles.indices) currentIndex else 0
            currentIndex = idx
            val info = lastSelectedSongBgv?.takeIf { !it.isMp4KaraokeMode } ?: toVideoBackgroundInfo(videoFiles[idx])
            lastSelectedSongBgv = info
            return info
        }
    }

    /**
     * Automatically advances to the next BGV video in /sdcard/BosSing/BGV/ when the current
     * BGV video clip finishes playing during a song while in Auto mode.
     * Rotates sequentially through all discovered BGV files so every video in the folder is played.
     */
    fun advanceAutoBgvOnClipEnd(): VideoBackgroundInfo? {
        if (!isAutoMode) return null
        if (videoFiles.isEmpty()) {
            refreshVideoList()
        }
        if (videoFiles.size <= 1) return null

        val nextIdx = if (currentIndex in videoFiles.indices) {
            (currentIndex + 1) % videoFiles.size
        } else {
            0
        }
        currentIndex = nextIdx
        val info = toVideoBackgroundInfo(videoFiles[currentIndex])
        lastSelectedSongBgv = info
        return info
    }

    /**
     * Cycles to the next BGV in the folder.
     */
    fun cycleNextBgv(): VideoBackgroundInfo? = cycleNextBgvMode()

    /**
     * Previews/peeks at the upcoming candidate BGV without advancing the currentIndex.
     * Used by the background video engine to pre-cache upcoming video loops for instant cross-fade.
     */
    fun peekNextBgv(): VideoBackgroundInfo? {
        if (videoFiles.isEmpty()) return null
        val nextIdx = if (videoFiles.size > 1) {
            (currentIndex + 1) % videoFiles.size
        } else {
            0
        }
        return toVideoBackgroundInfo(videoFiles[nextIdx])
    }

    fun setSelectedBgv(info: VideoBackgroundInfo?) {
        lastSelectedSongBgv = info
    }

    private fun toVideoBackgroundInfo(file: File): VideoBackgroundInfo {
        return VideoBackgroundInfo(
            uri = Uri.fromFile(file),
            fileName = file.name,
            fileSizeFormatted = formatFileSize(file.length()),
            isMuted = true,
            isMp4KaraokeMode = false
        )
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
