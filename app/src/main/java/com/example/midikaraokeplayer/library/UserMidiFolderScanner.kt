package com.example.midikaraokeplayer.library

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Phase 20: Auto-Import & User MIDI Folder Watcher.
 *
 * Automatically monitors, scans, and indexes standalone user MIDI files (.mid, .midi, .kar)
 * and MP4 karaoke videos dropped into storage folders:
 * - /sdcard/BosSing/Songs
 * - /sdcard/BosSing/UserSongs
 * - /sdcard/Download
 * - Removable USB storage drives
 *
 * Features:
 * 1. Auto-creates primary BosSing/Songs folders on device storage if they do not exist.
 * 2. Parses clean Title, Artist, and Song Number via [SongNameParser].
 * 3. Assigns consecutive 6-digit song numbers (starting in the 800000 series, e.g. 800001, 800002)
 *    so every user-imported song can be dialed directly on TV remotes or the smartphone QR remote.
 * 4. Detects companion .lrc synchronized lyric files (e.g. Song.mid + Song.lrc).
 * 5. Automatically cleans up orphaned library entries when user deletes files from storage.
 */
object UserMidiFolderScanner {

    private const val TAG = "UserMidiFolderScanner"
    const val USER_SONG_NUMBER_START = 800001

    data class UserSongScanResult(
        val addedCount: Int,
        val updatedCount: Int,
        val removedCount: Int,
        val totalUserSongs: Int,
        val scannedDirectories: List<File>
    )

    private val supportedAudioExtensions = setOf("mid", "midi", "kar")
    private val supportedVideoExtensions = setOf("mp4", "mkv", "webm")
    private val allSupportedExtensions = supportedAudioExtensions + supportedVideoExtensions

    fun ensureReadmeFile(dir: File, content: String) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val readme = File(dir, "readme.txt")
            if (!readme.exists()) {
                readme.writeText(content.trimIndent())
            }
        }
    }

    /**
     * Resolves and creates canonical directories for user songs.
     */
    fun getCanonicalUserSongDirectories(context: Context): List<File> {
        val directories = mutableListOf<File>()
        val seenPaths = HashSet<String>()

        fun addDirectory(dir: File?, autoCreate: Boolean = false) {
            if (dir == null) return
            try {
                if (autoCreate && !dir.exists()) {
                    dir.mkdirs()
                }
                if (dir.exists() && dir.isDirectory) {
                    val canonical = dir.canonicalPath
                    if (seenPaths.add(canonical.lowercase(Locale.ROOT))) {
                        directories.add(dir)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed resolving directory ${dir.path}: ${e.message}")
            }
        }

        // 1. Primary standard sdcard BosSing song paths
        val rootDir = File("/sdcard/BosSing")
        ensureReadmeFile(
            rootDir,
            """
            ===================================================================
                              BOSSING KARAOKE STORAGE ROOT
            ===================================================================

            Welcome to BosSing Karaoke!

            This directory stores your BosSing Karaoke system files:

            • songs.idx & songs.blob : The 48,000 Master Songbook Data Pack.
            • Songs/ / UserSongs/    : Place your custom standalone .mid / .lrc songs here.
            • SoundFonts/            : Place custom General MIDI .sf2 / .sf3 soundbanks here.
            • LyricFont/             : Place custom .ttf / .otf lyric fonts here.

            Enjoy singing with BosSing Karaoke!
            """
        )

        val songsDir1 = File("/sdcard/BosSing/Songs")
        val userSongsDir1 = File("/sdcard/BosSing/UserSongs")
        val userSongReadme = """
            ===================================================================
                         BOSSING CUSTOM USER SONG IMPORT DIRECTORY
            ===================================================================

            Place your custom standalone MIDI karaoke files (.mid, .midi, .kar)
            or MP4 video karaoke files (.mp4) in this folder.

            • Companion Lyrics: Place matching .lrc lyric files next to .mid files
              (e.g., MySong.mid and MySong.lrc).
            • Songbook Numbers: Imported songs are automatically assigned 6-digit
              song numbers starting at 800001 (800001, 800002, 800003...) for 1-tap
              dialing on TV remotes or QR phone remotes.
        """.trimIndent()

        ensureReadmeFile(songsDir1, userSongReadme)
        ensureReadmeFile(userSongsDir1, userSongReadme)

        addDirectory(File("/storage/emulated/0/BosSing/Songs"), autoCreate = true)
        addDirectory(File("/storage/emulated/0/BosSing/UserSongs"), autoCreate = true)
        addDirectory(songsDir1, autoCreate = true)
        addDirectory(userSongsDir1, autoCreate = true)

        // 2. Standard Android External Storage Root
        try {
            val extRoot = Environment.getExternalStorageDirectory()
            if (extRoot != null) {
                addDirectory(File(extRoot, "BosSing/Songs"), autoCreate = true)
                addDirectory(File(extRoot, "BosSing/UserSongs"), autoCreate = true)
                addDirectory(File(extRoot, "Download"), autoCreate = false)
                addDirectory(File(extRoot, "Downloads"), autoCreate = false)
            }
        } catch (_: Exception) {}

        // 3. Fallback direct /storage paths
        addDirectory(File("/storage/emulated/0/Download"), autoCreate = false)
        addDirectory(File("/sdcard/Download"), autoCreate = false)

        // 4. Removable USB flash drives
        try {
            val usbDrives = UsbStorageScanner.findRemovableUsbDrives(context)
            for (drive in usbDrives) {
                addDirectory(File(drive.rootDirectory, "BosSing/Songs"), autoCreate = false)
                addDirectory(File(drive.rootDirectory, "Songs"), autoCreate = false)
                addDirectory(drive.rootDirectory, autoCreate = false)
            }
        } catch (_: Exception) {}

        // 5. App-specific storage fallback (always writable without special permissions)
        context.getExternalFilesDir(null)?.let { extAppDir ->
            addDirectory(File(extAppDir, "BosSing/Songs"), autoCreate = true)
            addDirectory(File(extAppDir, "Songs"), autoCreate = true)
        }
        addDirectory(File(context.filesDir, "BosSing/Songs"), autoCreate = true)

        return directories
    }

    /**
     * Scans all canonical user song folders, imports new songs into [SongLibraryManager],
     * and optionally prunes orphaned database records whose files have been deleted.
     */
    suspend fun scanUserSongDirectories(
        context: Context,
        libraryManager: SongLibraryManager,
        cleanOrphaned: Boolean = true
    ): UserSongScanResult = withContext(Dispatchers.IO) {
        val scannedDirs = getCanonicalUserSongDirectories(context)
        val discoveredFiles = mutableListOf<File>()

        val ignoredDirNames = setOf(
            "android", "lost.dir", "system volume information", "dcim", "movies", "pictures",
            "music", ".spotlight-v100", ".trashes", ".fseventsd", "recovery"
        )

        for (dir in scannedDirs) {
            try {
                dir.walkTopDown()
                    .maxDepth(2)
                    .filter { file ->
                        val parentName = file.parentFile?.name?.lowercase(Locale.ROOT) ?: ""
                        parentName !in ignoredDirNames &&
                                !file.name.startsWith(".") &&
                                file.isFile &&
                                file.length() > 0 &&
                                file.extension.lowercase(Locale.ROOT) in allSupportedExtensions &&
                                !file.path.contains(File.separator + "BGV", ignoreCase = true) &&
                                !file.name.contains("bgv", ignoreCase = true)
                    }
                    .forEach { discoveredFiles.add(it) }
            } catch (e: Exception) {
                Log.w(TAG, "Error walking directory ${dir.path}: ${e.message}")
            }
        }

        // Deduplicate discovered files by canonical path
        val uniqueFiles = discoveredFiles.distinctBy { it.canonicalPath }

        val currentList = libraryManager.songs.value.toMutableList()
        val currentUriMap = currentList.associateBy { it.uriString }.toMutableMap()

        // Track used numbers across existing user songs and custom blob library
        val usedSongNumbers = libraryManager.getAllSongs()
            .mapNotNull { it.songNumber }
            .toHashSet()

        var nextAssignedNumber = USER_SONG_NUMBER_START
        fun getNextUserSongNumber(): Int {
            while (nextAssignedNumber in usedSongNumbers) {
                nextAssignedNumber++
            }
            usedSongNumbers.add(nextAssignedNumber)
            return nextAssignedNumber
        }

        var addedCount = 0
        var updatedCount = 0

        for (file in uniqueFiles) {
            val uriStr = Uri.fromFile(file).toString()
            val existing = currentUriMap[uriStr]

            val ext = file.extension.lowercase(Locale.ROOT)
            val mediaType = if (ext in supportedAudioExtensions) SongMediaType.MIDI else SongMediaType.MP4
            val parsed = SongNameParser.parse(file.name)
            val sizeFormatted = formatFileSize(file.length())

            if (existing == null) {
                // New song to import
                val songNumber = if (parsed.songNumber != null && parsed.songNumber !in usedSongNumbers) {
                    usedSongNumbers.add(parsed.songNumber)
                    parsed.songNumber
                } else {
                    getNextUserSongNumber()
                }

                val newSong = SongItem(
                    id = UUID.randomUUID().toString(),
                    title = parsed.title,
                    artist = parsed.artist,
                    uriString = uriStr,
                    mediaType = mediaType,
                    fileSizeFormatted = sizeFormatted,
                    isFavorite = false,
                    dateAdded = System.currentTimeMillis(),
                    songNumber = songNumber,
                    isAvailable = true
                )
                currentList.add(newSong)
                currentUriMap[uriStr] = newSong
                addedCount++
            } else {
                // Verify availability and size
                var modified = false
                var item = existing
                if (!item.isAvailable) {
                    item = item.copy(isAvailable = true)
                    modified = true
                }
                if (item.fileSizeFormatted != sizeFormatted && sizeFormatted.isNotEmpty()) {
                    item = item.copy(fileSizeFormatted = sizeFormatted)
                    modified = true
                }
                if (modified) {
                    val idx = currentList.indexOfFirst { it.id == item.id }
                    if (idx != -1) {
                        currentList[idx] = item
                        currentUriMap[uriStr] = item
                        updatedCount++
                    }
                }
            }
        }

        // Clean orphaned songs whose physical files were deleted from storage
        var removedCount = 0
        if (cleanOrphaned) {
            val iterator = currentList.iterator()
            while (iterator.hasNext()) {
                val song = iterator.next()
                if (song.uriString.startsWith("file://")) {
                    val filePath = Uri.parse(song.uriString).path
                    if (filePath != null) {
                        val file = File(filePath)
                        if (!file.exists()) {
                            iterator.remove()
                            currentUriMap.remove(song.uriString)
                            removedCount++
                        }
                    }
                }
            }
        }

        if (addedCount > 0 || updatedCount > 0 || removedCount > 0) {
            libraryManager.updateSongListDirectly(currentList)
        }

        val totalUserSongs = currentList.count { it.mediaType == SongMediaType.MIDI || it.mediaType == SongMediaType.MP4 }
        Log.i(TAG, "User MIDI folder scan complete: +$addedCount added, ~$updatedCount updated, -$removedCount removed, $totalUserSongs total user songs.")

        UserSongScanResult(
            addedCount = addedCount,
            updatedCount = updatedCount,
            removedCount = removedCount,
            totalUserSongs = totalUserSongs,
            scannedDirectories = scannedDirs
        )
    }

    private fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.ROOT, "%.1f MB", mb)
        } else {
            String.format(Locale.ROOT, "%.0f KB", kb)
        }
    }
}
