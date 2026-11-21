package com.example.midikaraokeplayer.library

import android.content.Context
import android.os.Build
import android.os.storage.StorageManager
import android.util.Log
import java.io.File
import java.util.Locale

/**
 * Phase 19: USB Flash Drive & OTG Removable Storage Auto-Scanner.
 *
 * Detects mounted external USB flash drives, SD cards, and OTG thumb drives,
 * allowing instant plug-and-play karaoke playback directly from USB storage.
 *
 * Specially optimized for Android TV (Haier, TCL, Sony, Xiaomi, MStar, MediaTek),
 * checking StorageManager, Linux /proc/mounts, /storage, /mnt, /mnt/media_rw,
 * and Context.getExternalFilesDirs without failing on restrictive directory permission bits.
 */
object UsbStorageScanner {

    private const val TAG = "UsbStorageScanner"

    data class UsbDriveInfo(
        val path: String,
        val label: String,
        val totalSpaceFormatted: String,
        val freeSpaceFormatted: String,
        val rootDirectory: File
    )

    /**
     * Asynchronously discovers all currently mounted external USB drives on Dispatchers.IO.
     */
    suspend fun findRemovableUsbDrivesAsync(context: Context): List<UsbDriveInfo> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            findRemovableUsbDrives(context)
        }

    /**
     * Asynchronously searches a folder for custom blob companion files on Dispatchers.IO.
     */
    suspend fun findCustomBlobFilesAsync(folder: File, maxDepth: Int = 2): Pair<File, File>? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            findCustomBlobFiles(folder, maxDepth)
        }

    /**
     * Checks if a directory is accessible for reading or listing files,
     * even if Java's `canRead()` returns false due to Linux mount root permission bits.
     */
    fun isDirectoryAccessible(dir: File): Boolean {
        if (!dir.exists() || !dir.isDirectory) return false
        if (dir.canRead()) return true
        return try {
            val children = dir.listFiles()
            children != null
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Discovers all currently mounted external USB drives and removable storage volumes.
     */
    fun findRemovableUsbDrives(context: Context): List<UsbDriveInfo> {
        val discoveredDrives = mutableListOf<UsbDriveInfo>()
        val seenPaths = HashSet<String>()

        fun addIfValid(dir: File, label: String) {
            try {
                if (isDirectoryAccessible(dir)) {
                    val canonical = dir.canonicalPath
                    val key = canonical.lowercase(Locale.ROOT)
                    if (seenPaths.add(key)) {
                        discoveredDrives.add(buildDriveInfo(dir, label))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed inspecting drive ${dir.path}: ${e.message}")
            }
        }

        // 1. StorageManager StorageVolumes (API 24+)
        try {
            val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            if (storageManager != null) {
                for (volume in storageManager.storageVolumes) {
                    val isRemovable = volume.isRemovable
                    val isPrimary = try {
                        val method = volume.javaClass.getMethod("isPrimary")
                        method.invoke(volume) as? Boolean ?: false
                    } catch (_: Exception) {
                        false
                    }

                    // On Android TV, USB drives can be marked as non-primary or removable
                    if (isRemovable || !isPrimary) {
                        val dir = getVolumeDirectory(volume)
                        if (dir != null) {
                            val label = volume.getDescription(context) ?: dir.name
                            addIfValid(dir, label)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "StorageManager check failed: ${e.message}")
        }

        // 2. Universal Linux /proc/mounts (Universal for all Android TV devices, including Haier)
        try {
            val mountsFile = File("/proc/mounts")
            if (mountsFile.exists() && mountsFile.canRead()) {
                val lines = mountsFile.readLines()
                for (line in lines) {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3) {
                        val mountPoint = parts[1]
                        val fsType = parts[2].lowercase(Locale.ROOT)
                        val isSupportedFs = fsType in listOf(
                            "vfat", "exfat", "ntfs", "fuse", "sdcardfs", "texfat", "ufsd", "ext4", "esfm"
                        )
                        if (isSupportedFs) {
                            val isExternal = mountPoint.startsWith("/storage/") ||
                                    mountPoint.startsWith("/mnt/media_rw/") ||
                                    mountPoint.startsWith("/mnt/usb") ||
                                    mountPoint.startsWith("/mnt/disks/")
                            val isIgnored = mountPoint.startsWith("/storage/emulated") ||
                                    mountPoint.startsWith("/storage/self") ||
                                    mountPoint.contains("/knox") ||
                                    mountPoint.contains("/runtime/") ||
                                    mountPoint.contains("/installer/")
                            if (isExternal && !isIgnored) {
                                val dir = File(mountPoint)
                                addIfValid(dir, "USB (${dir.name})")
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Parsing /proc/mounts failed: ${e.message}")
        }

        // 3. Android TV /mnt mount roots (Haier, MediaTek, MStar smart TV paths)
        val tvMountRoots = listOf(
            File("/mnt"),
            File("/mnt/media_rw"),
            File("/mnt/usb"),
            File("/mnt/usb_storage"),
            File("/mnt/usbdisk"),
            File("/mnt/disks")
        )
        for (root in tvMountRoots) {
            try {
                if (root.exists() && root.isDirectory) {
                    val list = root.listFiles()
                    if (list != null) {
                        for (child in list) {
                            if (child.isDirectory &&
                                child.name != "emulated" &&
                                child.name != "self" &&
                                !child.name.startsWith("sdcard") &&
                                !child.name.startsWith("runtime") &&
                                !child.name.startsWith("secure")
                            ) {
                                addIfValid(child, "USB (${child.name})")
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // 4. Check /storage mount points for non-emulated volumes
        try {
            val storageRoot = File("/storage")
            if (storageRoot.exists() && storageRoot.isDirectory) {
                val children = storageRoot.listFiles()
                if (children != null) {
                    for (child in children) {
                        if (child.isDirectory &&
                            child.name != "emulated" &&
                            child.name != "self" &&
                            child.name != "knox-emulated"
                        ) {
                            addIfValid(child, "USB Drive (${child.name})")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct /storage scan failed: ${e.message}")
        }

        // 5. Fallback via Context.getExternalFilesDirs for secondary removable volumes
        try {
            val externalDirs = context.getExternalFilesDirs(null)
            for (d in externalDirs) {
                if (d != null) {
                    val fullPath = d.absolutePath
                    if (!fullPath.contains("emulated")) {
                        val rootPath = fullPath.substringBefore("/Android")
                        val rootFile = File(rootPath)
                        addIfValid(rootFile, "Removable Storage (${rootFile.name})")
                        // Also register the app-specific folder itself (always guaranteed 100% read/write)
                        addIfValid(d, "USB App Storage (${rootFile.name})")
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Context external dirs check failed: ${e.message}")
        }

        return discoveredDrives
    }

    /**
     * Searches a folder and its common subdirectories for any companion `.idx` and `.blob` files,
     * ignoring case (e.g. `songs.idx` / `songs.blob`, `SONGS.IDX` / `SONGS.BLOB`, `Data/songs.idx`, etc.).
     *
     * Specially optimized for slow USB 2.0 on Android TV 7.0:
     * 1. Checks direct folder and common karaoke paths first with zero recursion.
     * 2. Skips system/junk directories (LOST.DIR, Android, DCIM, System Volume Information, .Trashes).
     * 3. Limits any fallback search to shallow depth (maxDepth = 2).
     */
    fun findCustomBlobFiles(folder: File, maxDepth: Int = 2): Pair<File, File>? {
        if (!isDirectoryAccessible(folder)) return null

        // 1. Check direct folder and common karaoke data subfolders first (Instant O(1) checks)
        val candidateFolders = listOf(
            folder,
            File(folder, "Data"),
            File(folder, "data"),
            File(folder, "DATA"),
            File(folder, "BosSing"),
            File(folder, "bossing"),
            File(folder, "BosSing/Data"),
            File(folder, "bossing/data"),
            File(folder, "Songs"),
            File(folder, "songs"),
            File(folder, "Karaoke"),
            File(folder, "karaoke"),
            File(folder, "Karaoke/Data"),
            File(folder, "SongHub"),
            File(folder, "SongHub/Data"),
            File(folder, "MidiKaraoke"),
            File(folder, "MidiKaraoke/Data")
        )

        for (cand in candidateFolders) {
            val pair = checkFolderForBlob(cand)
            if (pair != null) return pair
        }

        // 2. Shallow targeted walk only if not found in standard paths, ignoring system folders
        val ignoredDirNames = setOf(
            "android", "lost.dir", "system volume information", "dcim", "movies", "pictures",
            "music", ".spotlight-v100", ".trashes", ".fseventsd", "recovery", "autoupdate-cache"
        )
        try {
            folder.walkTopDown()
                .maxDepth(maxDepth)
                .filter { dir ->
                    dir.isDirectory &&
                    !dir.name.startsWith(".") &&
                    dir.name.lowercase(Locale.ROOT) !in ignoredDirNames &&
                    isDirectoryAccessible(dir)
                }
                .forEach { dir ->
                    val pair = checkFolderForBlob(dir)
                    if (pair != null) return pair
                }
        } catch (_: Exception) {}

        return null
    }

    private fun checkFolderForBlob(dir: File): Pair<File, File>? {
        try {
            if (!dir.exists() || !dir.isDirectory) return null
            val files = dir.listFiles() ?: return null

            // Find any file ending in .idx (case-insensitive)
            val idxFiles = files.filter { it.isFile && it.extension.equals("idx", ignoreCase = true) }
            for (idx in idxFiles) {
                val base = idx.name.substringBeforeLast('.')
                // Look for companion base.blob or songs.blob
                val blob = files.firstOrNull { f ->
                    f.isFile && f.extension.equals("blob", ignoreCase = true) &&
                            (f.name.equals("$base.blob", ignoreCase = true) || f.name.equals("songs.blob", ignoreCase = true))
                }
                if (blob != null && blob.length() >= 6) {
                    return Pair(idx, blob)
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun getVolumeDirectory(volume: Any): File? {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val method = volume.javaClass.getMethod("getDirectory")
                val f = method.invoke(volume) as? File
                if (f != null) return f
            }
        } catch (_: Exception) {}

        try {
            val method = volume.javaClass.getMethod("getPath")
            val pathStr = method.invoke(volume) as? String
            if (pathStr != null) return File(pathStr)
        } catch (_: Exception) {}

        try {
            val uuidMethod = volume.javaClass.getMethod("getUuid")
            val uuid = uuidMethod.invoke(volume) as? String
            if (!uuid.isNullOrBlank()) {
                val candidate = File("/storage/$uuid")
                if (candidate.exists()) return candidate
            }
        } catch (_: Exception) {}

        return null
    }

    private fun buildDriveInfo(dir: File, label: String): UsbDriveInfo {
        val totalBytes = dir.totalSpace
        val freeBytes = dir.freeSpace

        val totalGb = String.format(Locale.ROOT, "%.1f GB", totalBytes.toDouble() / (1024 * 1024 * 1024))
        val freeGb = String.format(Locale.ROOT, "%.1f GB", freeBytes.toDouble() / (1024 * 1024 * 1024))

        return UsbDriveInfo(
            path = dir.absolutePath,
            label = label,
            totalSpaceFormatted = totalGb,
            freeSpaceFormatted = freeGb,
            rootDirectory = dir
        )
    }
}
