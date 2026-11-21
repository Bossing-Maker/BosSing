package com.example.midikaraokeplayer.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongLibraryTab
import com.example.midikaraokeplayer.model.SongMediaType
import com.example.midikaraokeplayer.model.SongSortOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Manages persistent song catalog, karaoke reservation queue, and playback history.
 *
 * Stored safely in internal app storage (song_library.json and song_queue.json).
 * Songs can be added or removed from the catalog without touching files on device storage.
 */
class SongLibraryManager(private val context: Context) {

    private val libraryFile = File(context.filesDir, "song_library.json")
    private val queueFile = File(context.filesDir, "song_queue.json")
    private val customFavoritesFile = File(context.filesDir, "custom_blob_favorites.json")
    private val customPlayedFile = File(context.filesDir, "custom_blob_history.json")
    private val customConfigPathFile = File(context.filesDir, "custom_blob_paths.json")
    private val hiddenSongsFile = File(context.filesDir, "song_hidden_ids.json")

    private val _songs = MutableStateFlow<List<SongItem>>(emptyList())
    val songs: StateFlow<List<SongItem>> = _songs.asStateFlow()

    private val _queue = MutableStateFlow<List<SongItem>>(emptyList())
    val queue: StateFlow<List<SongItem>> = _queue.asStateFlow()

    private val _bosSingSongs = MutableStateFlow<List<SongItem>>(emptyList())
    val bosSingSongs: StateFlow<List<SongItem>> = _bosSingSongs.asStateFlow()

    private val _isBosSingLoading = MutableStateFlow(false)
    val isBosSingLoading: StateFlow<Boolean> = _isBosSingLoading.asStateFlow()

    private val _customBlobSongs = MutableStateFlow<List<SongItem>>(emptyList())
    val customBlobSongs: StateFlow<List<SongItem>> = _customBlobSongs.asStateFlow()

    private val _isCustomLibraryLoading = MutableStateFlow(false)
    val isCustomLibraryLoading: StateFlow<Boolean> = _isCustomLibraryLoading.asStateFlow()

    private val _customBlobFile = MutableStateFlow<File?>(null)
    val customBlobFile: StateFlow<File?> = _customBlobFile.asStateFlow()

    private val _customFavorites = MutableStateFlow<Set<String>>(emptySet())
    val customFavorites: StateFlow<Set<String>> = _customFavorites.asStateFlow()

    private val _customPlayed = MutableStateFlow<Map<String, Long>>(emptyMap())
    val customPlayed: StateFlow<Map<String, Long>> = _customPlayed.asStateFlow()

    private val _hiddenSongIds = MutableStateFlow<Set<String>>(emptySet())
    val hiddenSongIds: StateFlow<Set<String>> = _hiddenSongIds.asStateFlow()

    @Volatile
    private var customSongNumberMap: Map<Int, SongItem> = emptyMap()

    data class SearchIndexEntry(
        val song: SongItem,
        val titleLower: String,
        val artistLower: String,
        val numberStr: String?,
        val titleClean: String = if (titleLower.contains('\'') || titleLower.contains('’') || titleLower.contains('"')) titleLower.replace("'", "").replace("’", "").replace("\"", "") else titleLower,
        val artistClean: String = if (artistLower.contains('\'') || artistLower.contains('’') || artistLower.contains('"')) artistLower.replace("'", "").replace("’", "").replace("\"", "") else artistLower
    )

    companion object {
        /**
         * Splits a search query into normalized, non-empty word tokens for multi-token smart search.
         * Treats whitespace, commas, hyphens, and slashes as word boundaries.
         */
        fun tokenizeQuery(query: String): List<String> {
            val trimmed = query.trim().lowercase(java.util.Locale.ROOT)
            if (trimmed.isEmpty()) return emptyList()
            val raw = trimmed.split(Regex("[\\s,\\-/]+"))
            return raw.filter { it.isNotEmpty() }
        }

        /**
         * Cleans punctuation (such as apostrophes/quotes) from tokens for resilient, typo-tolerant matching.
         */
        fun cleanToken(token: String): String {
            return if (token.contains('\'') || token.contains('’') || token.contains('"')) {
                token.replace("'", "").replace("’", "").replace("\"", "")
            } else {
                token
            }
        }
    }

    @Volatile
    private var cachedAllSongs: List<SongItem>? = null

    @Volatile
    private var cachedSearchIndex: List<SearchIndexEntry>? = null

    @Volatile
    private var cachedSongNumberMap: Map<Int, SongItem>? = null

    @Volatile
    private var cachedLetterMap: Map<Char, List<SongItem>>? = null

    private val cachedCategoryMap = java.util.concurrent.ConcurrentHashMap<String, List<SongItem>>()

    fun invalidateAllSongsCache() {
        cachedAllSongs = null
        cachedSearchIndex = null
        cachedSongNumberMap = null
        cachedLetterMap = null
        cachedCategoryMap.clear()
    }

    val totalAvailableSongsCount: Int
        get() = if (_customBlobSongs.value.isNotEmpty()) _customBlobSongs.value.size else _songs.value.size

    init {
        loadHiddenSongs()
        loadCustomFavorites()
        loadCustomPlayed()
        loadLibrary()
        loadQueue()
        CoroutineScope(Dispatchers.IO).launch {
            loadSavedCustomLibraryIfPresent()
        }
        CoroutineScope(Dispatchers.Default).launch {
            kotlinx.coroutines.flow.merge(_songs, _customBlobSongs, _bosSingSongs, _hiddenSongIds).collect {
                invalidateAllSongsCache()
            }
        }
        registerUsbReceiver()
    }

    private fun registerUsbReceiver() {
        try {
            val filter = android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_MEDIA_MOUNTED)
                addAction(android.content.Intent.ACTION_MEDIA_UNMOUNTED)
                addAction(android.content.Intent.ACTION_MEDIA_REMOVED)
                addDataScheme("file")
            }
            context.registerReceiver(object : android.content.BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: android.content.Intent?) {
                    android.util.Log.i("SongLibraryManager", "USB Storage Event: ${intent?.action}")
                    CoroutineScope(Dispatchers.IO).launch {
                        scanUsbStorage()
                    }
                }
            }, filter)
        } catch (e: Exception) {
            android.util.Log.w("SongLibraryManager", "Failed to register USB receiver: ${e.message}")
        }
    }

    /**
     * Phase 19: Computes the next available 6-digit song number for imported songs.
     */
    fun getNextAvailableSongNumber(): Int {
        val usedNumbers = getAllSongs()
            .mapNotNull { it.songNumber }
            .toHashSet()
        var candidate = 100001
        while (candidate in usedNumbers) {
            candidate++
        }
        return candidate
    }

    /**
     * Adds a song to the library. Parses song number, clean title, and clean artist
     * using [SongNameParser].
     */
    fun addSong(
        uri: Uri,
        fileName: String,
        fileSizeFormatted: String = "",
        mediaType: SongMediaType = SongMediaType.MIDI,
        customTitle: String? = null,
        customArtist: String? = null,
        customSongNumber: Int? = null,
        isAvailable: Boolean = true
    ): SongItem {
        // Request persistent permission if possible
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Non-persistable URI, ignore
        }

        val parsed = SongNameParser.parse(fileName)
        val songNumber = customSongNumber ?: parsed.songNumber ?: getNextAvailableSongNumber()
        val title = customTitle ?: parsed.title
        val artist = customArtist ?: parsed.artist

        val existing = _songs.value.find { it.uriString == uri.toString() }
        if (existing != null) {
            return existing
        }

        val newSong = SongItem(
            id = UUID.randomUUID().toString(),
            title = title,
            artist = artist,
            uriString = uri.toString(),
            mediaType = mediaType,
            fileSizeFormatted = fileSizeFormatted,
            isFavorite = false,
            dateAdded = System.currentTimeMillis(),
            songNumber = songNumber,
            isAvailable = isAvailable
        )

        val updated = _songs.value + newSong
        _songs.value = updated
        saveLibrary(updated)
        return newSong
    }

    /**
     * Phase 20: Direct atomic song library update.
     */
    fun updateSongListDirectly(updatedList: List<SongItem>) {
        _songs.value = updatedList
        saveLibrary(updatedList)
    }

    /**
     * Phase 20: Auto-Import & User MIDI Folder Watcher.
     * Scans all BosSing/Songs, BosSing/UserSongs, and Download folders for standalone MIDI files.
     */
    suspend fun syncUserSongs(cleanOrphaned: Boolean = true): UserMidiFolderScanner.UserSongScanResult {
        return UserMidiFolderScanner.scanUserSongDirectories(context, this, cleanOrphaned)
    }

    /**
     * Recursively scans a filesystem folder (like BosSing or SongHub) for all .mid, .midi, .kar, and .mp4 files.
     * Also automatically detects and loads custom `songs.idx` + `songs.blob` if present.
     */
    suspend fun scanStorageDirectory(dir: File): Int = withContext(Dispatchers.IO) {
        if (!dir.exists() || !dir.isDirectory) return@withContext 0

        // Auto-detect custom library in this directory or subfolders
        if (_customBlobSongs.value.isEmpty()) {
            val blobPair = UsbStorageScanner.findCustomBlobFiles(dir)
            if (blobPair != null) {
                loadCustomMidiLibrary(blobPair.first, blobPair.second)
            }
        }

        val supportedExts = setOf("mid", "midi", "kar", "mp4", "mkv")
        val discoveredFiles = mutableListOf<File>()
        val ignoredDirNames = setOf(
            "android", "lost.dir", "system volume information", "dcim", "movies", "pictures",
            "music", ".spotlight-v100", ".trashes", ".fseventsd", "recovery"
        )

        try {
            dir.walkTopDown()
                .maxDepth(2)
                .filter { file ->
                    val parentName = file.parentFile?.name?.lowercase(Locale.ROOT) ?: ""
                    parentName !in ignoredDirNames &&
                            !file.name.startsWith(".") &&
                            file.isFile && file.extension.lowercase(Locale.ROOT) in supportedExts &&
                            !file.path.contains(File.separator + "BGV", ignoreCase = true) &&
                            !file.name.contains("bgv", ignoreCase = true)
                }
                .forEach { discoveredFiles.add(it) }
        } catch (_: Exception) {
            return@withContext 0
        }

        var addedCount = 0
        var nextAvailableNum = getNextAvailableSongNumber()
        val currentList = _songs.value.toMutableList()
        val currentUris = currentList.map { it.uriString }.toHashSet()

        for (file in discoveredFiles) {
            val uriStr = Uri.fromFile(file).toString()
            if (uriStr in currentUris) continue

            val ext = file.extension.lowercase()
            val mediaType = if (ext in listOf("mid", "midi", "kar")) SongMediaType.MIDI else SongMediaType.MP4
            val parsed = SongNameParser.parse(file.name)
            val songNumber = parsed.songNumber ?: nextAvailableNum++
            val sizeFormatted = "${file.length() / 1024} KB"

            val item = SongItem(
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
            currentList.add(item)
            currentUris.add(uriStr)
            addedCount++
        }

        if (addedCount > 0) {
            _songs.value = currentList
            saveLibrary(currentList)
        }
        addedCount
    }

    /**
     * Recursively scans an Android Document Tree (selected folder and all subfolders) via Storage Access Framework.
     */
    suspend fun scanDocumentTree(context: Context, treeUri: Uri): Int = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Ignore non-persistable
        }

        val supportedExts = setOf("mid", "midi", "kar", "mp4", "mkv")
        val currentList = _songs.value.toMutableList()
        val currentUris = currentList.map { it.uriString }.toHashSet()
        var addedCount = 0
        var nextAvailableNum = getNextAvailableSongNumber()

        val queue = ArrayDeque<Uri>()
        queue.add(treeUri)

        while (queue.isNotEmpty()) {
            val currentFolderUri = queue.removeFirst()
            val docId = if (currentFolderUri == treeUri) {
                DocumentsContract.getTreeDocumentId(treeUri)
            } else {
                DocumentsContract.getDocumentId(currentFolderUri)
            }

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )

            try {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                    while (cursor.moveToNext()) {
                        val childId = cursor.getString(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        val mime = cursor.getString(mimeCol) ?: ""
                        val size = if (sizeCol != -1) cursor.getLong(sizeCol) else 0L

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            val subFolderUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            queue.add(subFolderUri)
                        } else {
                            val ext = name.substringAfterLast('.', "").lowercase()
                            if (ext in supportedExts) {
                                val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                val uriStr = fileUri.toString()
                                if (uriStr !in currentUris) {
                                    val mediaType = if (ext in listOf("mid", "midi", "kar")) SongMediaType.MIDI else SongMediaType.MP4
                                    val parsed = SongNameParser.parse(name)
                                    val songNumber = parsed.songNumber ?: nextAvailableNum++
                                    val sizeFormatted = "${size / 1024} KB"

                                    val item = SongItem(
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
                                    currentList.add(item)
                                    currentUris.add(uriStr)
                                    addedCount++
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Ignore folder read error and continue
            }
        }

        if (addedCount > 0) {
            _songs.value = currentList
            saveLibrary(currentList)
        }
        addedCount
    }

    /**
     * Loads the custom MKBL library from `songs.idx` and `songs.blob`.
     * Parses all 47,997 songs into active [SongItem] entries and caches the paths.
     */
    suspend fun loadCustomMidiLibrary(indexFile: File, blobFile: File): Int = withContext(Dispatchers.IO) {
        android.util.Log.i("SongLibraryManager", "loadCustomMidiLibrary: idx=${indexFile.absolutePath} (${indexFile.exists()}), blob=${blobFile.absolutePath} (${blobFile.exists()})")
        if (!indexFile.exists() || !blobFile.exists()) return@withContext 0

        // If this exact blob is already parsed and loaded into memory, skip redundant expensive re-parse
        if (_customBlobFile.value?.absolutePath == blobFile.absolutePath && _customBlobSongs.value.isNotEmpty()) {
            android.util.Log.i("SongLibraryManager", "Custom library already loaded (${_customBlobSongs.value.size} songs), skipping redundant reload.")
            return@withContext _customBlobSongs.value.size
        }

        _isCustomLibraryLoading.value = true
        try {
            // Verify MKBL header on blob
            val headerResult = CustomBlobLibraryReader.verifyBlobHeader(blobFile)
            if (headerResult.isFailure) {
                android.util.Log.e("SongLibraryManager", "verifyBlobHeader failed: ${headerResult.exceptionOrNull()?.message}")
                return@withContext 0
            }

            val fastIdx = getFastCachedIndexFile(indexFile)
            val parseResult = CustomBlobLibraryReader.parseIndex(fastIdx)
            if (parseResult.isFailure) {
                android.util.Log.e("SongLibraryManager", "parseIndex failed: ${parseResult.exceptionOrNull()?.message}")
                return@withContext 0
            }

            val entries = parseResult.getOrThrow()
            android.util.Log.i("SongLibraryManager", "Successfully parsed ${entries.size} custom songs from index!")
            val blobUriStr = blobFile.absolutePath
            val favs = _customFavorites.value
            val played = _customPlayed.value

            val items = entries.map { entry ->
                val base = entry.toSongItem(blobUriStr)
                base.copy(
                    isFavorite = base.id in favs,
                    lastPlayedTimestamp = played[base.id] ?: 0L
                )
            }

            // Pre-sort once on background thread so UI browsing and songbook is instant O(1)
            val sortedItems = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            _customBlobSongs.value = sortedItems
            customSongNumberMap = sortedItems.filter { it.songNumber != null }.associateBy { it.songNumber!! }
            _customBlobFile.value = blobFile
            saveCustomLibraryPaths(indexFile.absolutePath, blobFile.absolutePath)
            invalidateAllSongsCache()
            SongbookExporter.invalidateCache(context)
            android.util.Log.i("SongLibraryManager", "Loaded ${items.size} custom songs into _customBlobSongs!")
            CoroutineScope(Dispatchers.Default).launch {
                preWarmCategories()
            }

            items.size
        } catch (e: Exception) {
            android.util.Log.e("SongLibraryManager", "loadCustomMidiLibrary exception", e)
            0
        } finally {
            _isCustomLibraryLoading.value = false
        }
    }

    /**
     * Checks common local device directories (e.g. /storage/emulated/0/BosSing) and scans if found.
     * Also detects and loads custom `songs.idx` + `songs.blob` in candidate folders.
     */
    suspend fun autoScanBosSingDirectories() = withContext(Dispatchers.IO) {
        val candidates = listOf(
            File("/storage/emulated/0/BosSing"),
            File("/storage/emulated/0/BosSing/Data"),
            File("/storage/emulated/0/BosSing/data"),
            File("/storage/emulated/0/MidiKaraoke"),
            File("/storage/emulated/0/MidiKaraoke/Data"),
            File("/storage/emulated/0/SongHub"),
            File("/storage/emulated/0/SongHub/Data"),
            File("/storage/emulated/0/Karaoke"),
            File("/storage/emulated/0/Karaoke/Data"),
            File("/storage/emulated/0/Download"),
            File(context.getExternalFilesDir(null), "BosSing"),
            File(context.getExternalFilesDir(null), "BosSing/Data"),
            File(context.filesDir, "BosSing"),
            File(context.filesDir, "BosSing/Data"),
            File("E:/MidiKaraokeDataCreator/output")
        )
        for (folder in candidates) {
            if (folder.exists() && folder.isDirectory) {
                if (_customBlobSongs.value.isEmpty()) {
                    val pair = UsbStorageScanner.findCustomBlobFiles(folder)
                    if (pair != null) {
                        loadCustomMidiLibrary(pair.first, pair.second)
                    }
                }
                scanStorageDirectory(folder)
            }
        }
        // Phase 20: Auto-scan and sync dedicated BosSing/Songs and UserSongs folders
        syncUserSongs(cleanOrphaned = true)
    }

    /**
     * Automatically scans candidate folders and connected USB drives for custom `songs.idx` and `songs.blob`.
     */
    suspend fun autoScanCustomLibrary(): Int = withContext(Dispatchers.IO) {
        if (_customBlobSongs.value.isNotEmpty()) return@withContext _customBlobSongs.value.size
        android.util.Log.i("SongLibraryManager", "autoScanCustomLibrary: starting auto-scan across USB and internal candidates...")

        // 1. Scan external USB drives first (crucial for Android TV)
        val usbDrives = UsbStorageScanner.findRemovableUsbDrives(context)
        for (drive in usbDrives) {
            val pair = UsbStorageScanner.findCustomBlobFiles(drive.rootDirectory)
            if (pair != null) {
                android.util.Log.i("SongLibraryManager", "Found custom blob on USB drive ${drive.path}: ${pair.second.path}")
                val count = loadCustomMidiLibrary(pair.first, pair.second)
                if (count > 0) return@withContext count
            }
        }

        // 2. Scan internal storage candidates
        val candidates = listOf(
            File("/storage/emulated/0/BosSing"),
            File("/storage/emulated/0/BosSing/Data"),
            File("/storage/emulated/0/BosSing/data"),
            File("/storage/emulated/0/MidiKaraoke"),
            File("/storage/emulated/0/MidiKaraoke/Data"),
            File("/storage/emulated/0/SongHub"),
            File("/storage/emulated/0/SongHub/Data"),
            File("/storage/emulated/0/Karaoke"),
            File("/storage/emulated/0/Karaoke/Data"),
            File("/storage/emulated/0/Download"),
            File(context.getExternalFilesDir(null), "BosSing"),
            File(context.getExternalFilesDir(null), "BosSing/Data"),
            File(context.filesDir, "BosSing"),
            File(context.filesDir, "BosSing/Data"),
            File("E:/MidiKaraokeDataCreator/output")
        )

        for (folder in candidates) {
            val pair = UsbStorageScanner.findCustomBlobFiles(folder)
            if (pair != null) {
                android.util.Log.i("SongLibraryManager", "Checking candidate ${folder.absolutePath}: found ${pair.second.path}")
                val count = loadCustomMidiLibrary(pair.first, pair.second)
                if (count > 0) return@withContext count
            }
        }
        android.util.Log.i("SongLibraryManager", "autoScanCustomLibrary: finished, none found.")
        0
    }

    /**
     * Removes a song from the library catalog without deleting the file from storage.
     * Supports imported songs, custom blob songs, and catalog items.
     */
    fun removeSong(songId: String) {
        val updatedSongs = _songs.value.filterNot { it.id == songId }
        if (updatedSongs.size != _songs.value.size) {
            _songs.value = updatedSongs
            saveLibrary(updatedSongs)
        }

        val updatedCustom = _customBlobSongs.value.filterNot { it.id == songId }
        if (updatedCustom.size != _customBlobSongs.value.size) {
            _customBlobSongs.value = updatedCustom
            customSongNumberMap = updatedCustom.filter { it.songNumber != null }.associateBy { it.songNumber!! }
        }

        val updatedBosSing = _bosSingSongs.value.filterNot { it.id == songId }
        if (updatedBosSing.size != _bosSingSongs.value.size) {
            _bosSingSongs.value = updatedBosSing
        }

        val currentHidden = _hiddenSongIds.value.toMutableSet()
        if (currentHidden.add(songId)) {
            _hiddenSongIds.value = currentHidden
            saveHiddenSongs(currentHidden)
        }

        // Also remove from queue if present
        removeFromQueueById(songId)
    }

    /**
     * Toggles the favorite status of a song (supports both individual and custom blob songs).
     */
    fun toggleFavorite(songId: String) {
        if (songId.startsWith("custom_blob_")) {
            val currentFavs = _customFavorites.value.toMutableSet()
            val isNowFav = if (songId in currentFavs) {
                currentFavs.remove(songId)
                false
            } else {
                currentFavs.add(songId)
                true
            }
            _customFavorites.value = currentFavs
            saveCustomFavorites(currentFavs)

            _customBlobSongs.value = _customBlobSongs.value.map {
                if (it.id == songId) it.copy(isFavorite = isNowFav) else it
            }
            return
        }

        val updated = _songs.value.map { song ->
            if (song.id == songId) song.copy(isFavorite = !song.isFavorite) else song
        }
        _songs.value = updated
        saveLibrary(updated)
    }

    /**
     * Updates song title and artist metadata.
     */
    fun updateSongMetadata(songId: String, newTitle: String, newArtist: String) {
        val updated = _songs.value.map { song ->
            if (song.id == songId) song.copy(title = newTitle.trim(), artist = newArtist.trim()) else song
        }
        _songs.value = updated
        saveLibrary(updated)
    }

    /**
     * Updates the last played timestamp for recently played tracking.
     */
    fun markAsPlayed(songId: String) {
        val now = System.currentTimeMillis()
        if (songId.startsWith("custom_blob_")) {
            val currentPlayed = _customPlayed.value.toMutableMap()
            currentPlayed[songId] = now
            _customPlayed.value = currentPlayed
            saveCustomPlayed(currentPlayed)

            _customBlobSongs.value = _customBlobSongs.value.map {
                if (it.id == songId) it.copy(lastPlayedTimestamp = now) else it
            }
            return
        }

        val updated = _songs.value.map { song ->
            if (song.id == songId) song.copy(lastPlayedTimestamp = now) else song
        }
        _songs.value = updated
        saveLibrary(updated)
    }

    /**
     * Adds a song to the karaoke reservation queue.
     */
    fun addToQueue(song: SongItem) {
        val updated = _queue.value + song
        _queue.value = updated
        saveQueue(updated)
    }

    /**
     * Inserts a priority song at the front of the queue (1st Reserve).
     */
    fun addToQueueFirst(song: SongItem) {
        val updated = listOf(song) + _queue.value
        _queue.value = updated
        saveQueue(updated)
    }

    /**
     * Updates the reservedBy singer name for all songs in the queue when a player renames.
     */
    fun updateSingerNameInQueue(oldSingerNorm: String, newSingerTag: String) {
        if (oldSingerNorm.isBlank()) return
        val current = _queue.value
        var changed = false
        val updated = current.map { item ->
            val itemSinger = item.reservedBy
            if (!itemSinger.isNullOrBlank()) {
                val itemNorm = itemSinger.trim()
                    .replace(Regex("^[^a-zA-Z0-9]+"), "")
                    .replace(Regex("[^a-zA-Z0-9]+$"), "")
                    .trim()
                    .lowercase()
                if (itemNorm == oldSingerNorm) {
                    changed = true
                    item.copy(reservedBy = newSingerTag)
                } else {
                    item
                }
            } else {
                item
            }
        }
        if (changed) {
            _queue.value = updated
            saveQueue(updated)
        }
    }

    /**
     * Searches all songs across custom library, local files, and catalog.
     * Uses high-speed priority matching for peak Android TV performance.
     */
    fun searchSongs(query: String): List<SongItem> {
        val q = query.trim()
        val all = getAllSongs()
        if (q.isEmpty()) return all.take(50)
        return getCatalogPage(query = q, letter = "ALL", page = 0, pageSize = 50)
    }

    /**
     * Retrieves songs matching curated category clusters (Option D: Instant Genre & Decade Filter Chips)
     * with optional keyword refinement and paged results.
     */
    fun getCategorySongs(
        category: String,
        query: String = "",
        page: Int = 0,
        pageSize: Int = 50
    ): List<SongItem> {
        val catKey = category.trim().lowercase(java.util.Locale.ROOT)
        if (catKey.isBlank()) {
            return getCatalogPage(query = query, letter = "ALL", page = page, pageSize = pageSize)
        }

        val categoryList = cachedCategoryMap[catKey] ?: run {
            val index = getOrBuildSearchIndex()
            val matched = ArrayList<SongItem>()
            for (entry in index) {
                if (CategoryFilterMatchers.matchesCategory(catKey, entry.titleLower, entry.artistLower)) {
                    matched.add(entry.song)
                }
            }
            cachedCategoryMap[catKey] = matched
            matched
        }

        val q = query.trim().lowercase(java.util.Locale.ROOT)
        val isSelfQuery = CategoryFilterMatchers.isCategorySelfQuery(catKey, q)
        val filtered = if (q.isNotEmpty() && !isSelfQuery) {
            val tokens = tokenizeQuery(q)
            val cleanTokens = tokens.map { cleanToken(it) }
            val isMulti = tokens.size > 1
            categoryList.filter { s ->
                val titleLower = s.title.lowercase(java.util.Locale.ROOT)
                val artistLower = s.artist.lowercase(java.util.Locale.ROOT)
                val numberStr = s.songNumber?.toString()
                if (titleLower.contains(q) || artistLower.contains(q) || (numberStr != null && numberStr.contains(q))) {
                    true
                } else if (isMulti) {
                    var matchAll = true
                    for (i in tokens.indices) {
                        val t = tokens[i]
                        val ct = cleanTokens[i]
                        val inT = titleLower.contains(t) || (ct != t && titleLower.replace("'", "").replace("’", "").contains(ct))
                        val inA = artistLower.contains(t) || (ct != t && artistLower.replace("'", "").replace("’", "").contains(ct))
                        val inN = numberStr != null && numberStr.contains(t)
                        if (!inT && !inA && !inN) {
                            matchAll = false
                            break
                        }
                    }
                    matchAll
                } else {
                    false
                }
            }
        } else {
            categoryList
        }

        val offset = (page * pageSize).coerceAtLeast(0)
        return filtered.drop(offset).take(pageSize.coerceAtLeast(1))
    }

    /**
     * Pre-warms the 6 popular categories in background memory for instantaneous response.
     */
    fun preWarmCategories() {
        val index = getOrBuildSearchIndex()
        val opmList = ArrayList<SongItem>(1500)
        val rockList = ArrayList<SongItem>(1500)
        val hugotList = ArrayList<SongItem>(1500)
        val partyList = ArrayList<SongItem>(1500)
        val biritList = ArrayList<SongItem>(1500)
        val duetList = ArrayList<SongItem>(1500)

        for (entry in index) {
            val t = entry.titleLower
            val a = entry.artistLower
            if (CategoryFilterMatchers.matchesCategory("opm", t, a)) opmList.add(entry.song)
            if (CategoryFilterMatchers.matchesCategory("rock90s", t, a)) rockList.add(entry.song)
            if (CategoryFilterMatchers.matchesCategory("hugot", t, a)) hugotList.add(entry.song)
            if (CategoryFilterMatchers.matchesCategory("party", t, a)) partyList.add(entry.song)
            if (CategoryFilterMatchers.matchesCategory("birit", t, a)) biritList.add(entry.song)
            if (CategoryFilterMatchers.matchesCategory("duet", t, a)) duetList.add(entry.song)
        }

        cachedCategoryMap["opm"] = opmList
        cachedCategoryMap["rock90s"] = rockList
        cachedCategoryMap["rock"] = rockList
        cachedCategoryMap["hugot"] = hugotList
        cachedCategoryMap["love"] = hugotList
        cachedCategoryMap["party"] = partyList
        cachedCategoryMap["dance"] = partyList
        cachedCategoryMap["birit"] = biritList
        cachedCategoryMap["aegis"] = biritList
        cachedCategoryMap["duet"] = duetList
        cachedCategoryMap["duets"] = duetList
        android.util.Log.i("SongLibraryManager", "Pre-warmed all categories in single pass: OPM=${opmList.size}, Rock=${rockList.size}, Hugot=${hugotList.size}, Party=${partyList.size}, Birit=${biritList.size}, Duet=${duetList.size}")
    }

    /**
     * High-speed paged catalog retriever for Web Remote and UI browsing.
     * Supports filtering by starting letter ("A", "B", ... or "ALL") and text search.
     */
    fun getCatalogPage(query: String = "", letter: String = "ALL", page: Int = 0, pageSize: Int = 50): List<SongItem> {
        val all = getAllSongs()
        val q = query.trim()
        if (q.isNotEmpty()) {
            val qLower = q.lowercase(java.util.Locale.ROOT)
            val qClean = cleanToken(qLower)
            val qNum = q.toIntOrNull()
            val exact = if (qNum != null) findSongByNumber(qNum) else null

            val offset = (page * pageSize).coerceAtLeast(0)
            val limit = pageSize.coerceAtLeast(1)
            val maxNeeded = offset + limit

            val tokens = tokenizeQuery(q)
            val cleanTokens = tokens.map { cleanToken(it) }
            val isMultiToken = tokens.size > 1

            val titleStarts = ArrayList<SongItem>()
            val artistStarts = ArrayList<SongItem>()
            val titleContains = ArrayList<SongItem>()
            val artistContains = ArrayList<SongItem>()
            val numberContains = ArrayList<SongItem>()

            // Multi-token smart buckets (Artist + Song out-of-order & multi-word titles)
            val crossMatches = ArrayList<SongItem>()
            val multiTokenTitle = ArrayList<SongItem>()
            val multiTokenArtist = ArrayList<SongItem>()
            val multiTokenOther = ArrayList<SongItem>()

            val seen = HashSet<String>()
            if (exact != null) seen.add(exact.id)

            val index = getOrBuildSearchIndex()
            for (entry in index) {
                val song = entry.song
                if (exact != null && song.id == exact.id) continue

                when {
                    entry.titleLower.startsWith(qLower) || entry.titleClean.startsWith(qClean) -> {
                        if (seen.add(song.id)) titleStarts.add(song)
                    }
                    entry.artistLower.startsWith(qLower) || entry.artistClean.startsWith(qClean) -> {
                        if (seen.add(song.id)) artistStarts.add(song)
                    }
                    entry.titleLower.contains(qLower) || entry.titleClean.contains(qClean) -> {
                        if (seen.add(song.id)) titleContains.add(song)
                    }
                    entry.artistLower.contains(qLower) || entry.artistClean.contains(qClean) -> {
                        if (seen.add(song.id)) artistContains.add(song)
                    }
                    entry.numberStr != null && entry.numberStr.contains(q) -> {
                        if (seen.add(song.id)) numberContains.add(song)
                    }
                    isMultiToken -> {
                        var matchAll = true
                        var anyInTitle = false
                        var anyInArtist = false
                        var allInTitle = true
                        var allInArtist = true

                        for (i in tokens.indices) {
                            val t = tokens[i]
                            val ct = cleanTokens[i]
                            val inT = entry.titleLower.contains(t) || entry.titleClean.contains(ct)
                            val inA = entry.artistLower.contains(t) || entry.artistClean.contains(ct)
                            val inN = entry.numberStr != null && entry.numberStr.contains(t)

                            if (!inT && !inA && !inN) {
                                matchAll = false
                                break
                            }
                            if (inT) anyInTitle = true else allInTitle = false
                            if (inA) anyInArtist = true else allInArtist = false
                        }

                        if (matchAll && seen.add(song.id)) {
                            when {
                                anyInTitle && anyInArtist -> crossMatches.add(song)
                                allInTitle -> multiTokenTitle.add(song)
                                allInArtist -> multiTokenArtist.add(song)
                                else -> multiTokenOther.add(song)
                            }
                        }
                    }
                }

                val totalCount = titleStarts.size + artistStarts.size + titleContains.size +
                        artistContains.size + numberContains.size + crossMatches.size +
                        multiTokenTitle.size + multiTokenArtist.size + multiTokenOther.size
                if (totalCount >= maxNeeded + 50) {
                    break
                }
            }

            val ranked = ArrayList<SongItem>(limit + 1)
            if (exact != null && offset == 0) ranked.add(exact)
            ranked.addAll(titleStarts)
            ranked.addAll(artistStarts)
            ranked.addAll(titleContains)
            ranked.addAll(artistContains)
            ranked.addAll(numberContains)
            if (isMultiToken) {
                ranked.addAll(crossMatches)
                ranked.addAll(multiTokenTitle)
                ranked.addAll(multiTokenArtist)
                ranked.addAll(multiTokenOther)
            }

            return ranked.drop(offset).take(limit)
        }

        val filtered = if (letter.isNotEmpty() && !letter.equals("ALL", ignoreCase = true)) {
            val targetChar = letter.trim().firstOrNull()?.uppercaseChar() ?: ' '
            val key = if (targetChar in 'A'..'Z') targetChar else '#'
            cachedLetterMap?.get(key) ?: all.filter { song ->
                val first = song.title.trim().firstOrNull()?.uppercaseChar() ?: '#'
                if (targetChar in 'A'..'Z') first == targetChar else first !in 'A'..'Z'
            }
        } else {
            all
        }
        val offset = (page * pageSize).coerceAtLeast(0)
        return filtered.drop(offset).take(pageSize)
    }

    /**
     * Removes an item from the queue at a specific position.
     */
    fun removeFromQueue(index: Int) {
        if (index in _queue.value.indices) {
            val updated = _queue.value.toMutableList().apply { removeAt(index) }
            _queue.value = updated
            saveQueue(updated)
        }
    }

    /**
     * Removes an item from the queue by its unique song ID.
     */
    fun removeFromQueueById(songId: String) {
        val updated = _queue.value.filterNot { it.id == songId }
        if (updated.size != _queue.value.size) {
            _queue.value = updated
            saveQueue(updated)
        }
    }

    /**
     * Clears all songs from the reservation queue.
     */
    fun clearQueue() {
        _queue.value = emptyList()
        saveQueue(emptyList())
    }

    /**
     * Pops and returns the next song from the queue.
     */
    fun popNextQueuedSong(): SongItem? {
        val currentQueue = _queue.value
        if (currentQueue.isEmpty()) return null
        val nextSong = currentQueue.first()
        val updated = currentQueue.drop(1)
        _queue.value = updated
        saveQueue(updated)
        return nextSong
    }

    /**
     * Loads the BosSing catalog from assets (`Data/shubidx` and `Data/shubblob`) in the background.
     */
    suspend fun loadBosSingCatalog() {
        if (_bosSingSongs.value.isNotEmpty()) return
        _isBosSingLoading.value = true
        withContext(Dispatchers.IO) {
            try {
                val analyzer = BosSingDataAnalyzer()
                val assetManager = context.assets
                val files = assetManager.list("Data") ?: emptyArray()
                if ("shubidx" in files) {
                    assetManager.open("Data/shubidx").use { stream ->
                        val parsed = analyzer.parseIndex(stream)
                        val items = parsed.map { r ->
                            SongItem(
                                id = "bossing_${r.songId}",
                                title = r.title,
                                artist = r.artist,
                                uriString = "bossing://${r.songId}",
                                mediaType = SongMediaType.BOS_SING,
                                songNumber = r.songNumber,
                                isAvailable = r.isAvailableInBlob,
                                isFavorite = false
                            )
                        }
                        _bosSingSongs.value = items
                    }
                }
            } catch (_: Exception) {
                // Ignore missing or unreadable asset gracefully
            } finally {
                _isBosSingLoading.value = false
            }
        }
    }

    /**
     * Retrieves filtered and sorted songs for the UI.
     * Integrates the custom MKBL library of 47,997 songs into Songbook, All, Favorites, Recent, and Search.
     */
    fun getFilteredSongs(
        query: String,
        tab: SongLibraryTab,
        sort: SongSortOption
    ): List<SongItem> {
        val baseList = when (tab) {
            SongLibraryTab.ALL -> getAllSongs()
            SongLibraryTab.FAVORITES -> {
                val allSongs = getAllSongs()
                allSongs.filter { it.isFavorite }
            }
            SongLibraryTab.RECENT -> {
                val allSongs = getAllSongs()
                allSongs.filter { it.lastPlayedTimestamp > 0 }
            }
            SongLibraryTab.QUEUE -> _queue.value
            SongLibraryTab.SONGBOOK -> {
                if (_customBlobSongs.value.isNotEmpty()) {
                    _customBlobSongs.value
                } else {
                    _bosSingSongs.value
                }
            }
        }

        val hidden = _hiddenSongIds.value
        val visibleList = if (tab == SongLibraryTab.QUEUE || hidden.isEmpty()) baseList else baseList.filterNot { it.id in hidden }

        val filtered = if (query.isBlank()) {
            visibleList
        } else {
            val q = query.trim()
            val qLower = q.lowercase(java.util.Locale.ROOT)
            val qClean = cleanToken(qLower)
            val qNum = q.toIntOrNull()
            val exact = if (qNum != null) findSongByNumber(qNum) else null

            val tokens = tokenizeQuery(q)
            val cleanTokens = tokens.map { cleanToken(it) }
            val isMultiToken = tokens.size > 1

            val titleStarts = ArrayList<SongItem>(50)
            val artistStarts = ArrayList<SongItem>(50)
            val titleContains = ArrayList<SongItem>(100)
            val artistContains = ArrayList<SongItem>(100)
            val numberContains = ArrayList<SongItem>(20)
            val crossMatches = ArrayList<SongItem>(50)
            val multiTokenTitle = ArrayList<SongItem>(50)
            val multiTokenArtist = ArrayList<SongItem>(50)
            val multiTokenOther = ArrayList<SongItem>(20)

            val seen = HashSet<String>()
            if (exact != null) seen.add(exact.id)

            val maxResults = 300
            for (song in visibleList) {
                if (exact != null && song.id == exact.id) continue

                val titleLower = song.title.lowercase(java.util.Locale.ROOT)
                val artistLower = song.artist.lowercase(java.util.Locale.ROOT)
                val titleClean = cleanToken(titleLower)
                val artistClean = cleanToken(artistLower)
                val numberStr = song.songNumber?.toString()

                when {
                    titleLower.startsWith(qLower) || titleClean.startsWith(qClean) -> {
                        if (seen.add(song.id)) titleStarts.add(song)
                    }
                    artistLower.startsWith(qLower) || artistClean.startsWith(qClean) -> {
                        if (seen.add(song.id)) artistStarts.add(song)
                    }
                    titleLower.contains(qLower) || titleClean.contains(qClean) -> {
                        if (seen.add(song.id)) titleContains.add(song)
                    }
                    artistLower.contains(qLower) || artistClean.contains(qClean) -> {
                        if (seen.add(song.id)) artistContains.add(song)
                    }
                    numberStr != null && numberStr.contains(q) -> {
                        if (seen.add(song.id)) numberContains.add(song)
                    }
                    isMultiToken -> {
                        var matchAll = true
                        var anyInTitle = false
                        var anyInArtist = false
                        var allInTitle = true
                        var allInArtist = true

                        for (i in tokens.indices) {
                            val t = tokens[i]
                            val ct = cleanTokens[i]
                            val inT = titleLower.contains(t) || titleClean.contains(ct)
                            val inA = artistLower.contains(t) || artistClean.contains(ct)
                            val inN = numberStr != null && numberStr.contains(t)
                            if (!inT && !inA && !inN) {
                                matchAll = false
                                break
                            }
                            if (inT) anyInTitle = true else allInTitle = false
                            if (inA) anyInArtist = true else allInArtist = false
                        }

                        if (matchAll && seen.add(song.id)) {
                            when {
                                anyInTitle && anyInArtist -> crossMatches.add(song)
                                allInTitle -> multiTokenTitle.add(song)
                                allInArtist -> multiTokenArtist.add(song)
                                else -> multiTokenOther.add(song)
                            }
                        }
                    }
                }
                if (titleStarts.size + artistStarts.size + titleContains.size + artistContains.size + crossMatches.size >= maxResults) {
                    break
                }
            }

            val resultList = ArrayList<SongItem>(maxResults + 1)
            if (exact != null) resultList.add(exact)
            resultList.addAll(titleStarts)
            resultList.addAll(artistStarts)
            resultList.addAll(titleContains)
            resultList.addAll(artistContains)
            resultList.addAll(numberContains)
            if (isMultiToken) {
                resultList.addAll(crossMatches)
                resultList.addAll(multiTokenTitle)
                resultList.addAll(multiTokenArtist)
                resultList.addAll(multiTokenOther)
            }
            resultList
        }

        // If on queue tab, keep sequential queue order
        if (tab == SongLibraryTab.QUEUE) {
            return filtered
        }

        // When a search query is active, results are already priority-ranked (Exact -> Title Prefix -> Artist Prefix -> Contains)
        if (query.isNotBlank()) {
            return filtered
        }

        // Fast O(1) paths when catalog is already pre-sorted by title
        val isPreSortedByTitle = (tab == SongLibraryTab.SONGBOOK || (tab == SongLibraryTab.ALL && _songs.value.isEmpty())) && query.isBlank()
        if (isPreSortedByTitle) {
            return when (sort) {
                SongSortOption.TITLE_ASC -> filtered
                SongSortOption.TITLE_DESC -> filtered.asReversed()
                SongSortOption.ARTIST_ASC -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist })
                SongSortOption.SONG_NUMBER_ASC -> filtered.sortedBy { it.songNumber ?: Int.MAX_VALUE }
                SongSortOption.DATE_ADDED_DESC -> filtered.sortedByDescending { it.dateAdded }
            }
        }

        return when (sort) {
            SongSortOption.TITLE_ASC -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            SongSortOption.TITLE_DESC -> filtered.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
            SongSortOption.ARTIST_ASC -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist })
            SongSortOption.SONG_NUMBER_ASC -> filtered.sortedBy { it.songNumber ?: Int.MAX_VALUE }
            SongSortOption.DATE_ADDED_DESC -> {
                if (tab == SongLibraryTab.RECENT) {
                    filtered.sortedByDescending { it.lastPlayedTimestamp }
                } else {
                    filtered.sortedByDescending { it.dateAdded }
                }
            }
        }
    }

    /**
     * Looks up a song by song number across custom library, local files, and BosSing catalog.
     * Uses O(1) indexed lookup for custom MKBL songs with instant fallback.
     */
    fun findSongByNumber(number: Int): SongItem? {
        cachedSongNumberMap?.get(number)?.let { return it }
        customSongNumberMap[number]?.let { return it }
        val custom = _customBlobSongs.value.firstOrNull { it.songNumber == number }
        if (custom != null) return custom
        val regular = _songs.value.firstOrNull { it.songNumber == number }
        if (regular != null) return regular
        val bossing = _bosSingSongs.value.firstOrNull { it.songNumber == number }
        if (bossing != null) return bossing

        // Fallback: 1-based index in imported songs library
        if (number in 1.._songs.value.size) {
            return _songs.value[number - 1]
        }
        // Fallback: 1-based index in BosSing catalog
        if (number in 1.._bosSingSongs.value.size) {
            return _bosSingSongs.value[number - 1]
        }
        return null
    }

    // -------------------------------------------------------------
    // JSON PERSISTENCE
    // -------------------------------------------------------------

    private fun loadHiddenSongs() {
        if (!hiddenSongsFile.exists()) return
        try {
            val arr = JSONArray(hiddenSongsFile.readText())
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                set.add(arr.getString(i))
            }
            _hiddenSongIds.value = set
        } catch (_: Exception) {}
    }

    private fun saveHiddenSongs(set: Set<String>) {
        try {
            val arr = JSONArray()
            for (id in set) {
                arr.put(id)
            }
            hiddenSongsFile.writeText(arr.toString())
        } catch (_: Exception) {}
    }

    private fun loadCustomFavorites() {
        if (!customFavoritesFile.exists()) return
        try {
            val arr = JSONArray(customFavoritesFile.readText())
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                set.add(arr.getString(i))
            }
            _customFavorites.value = set
        } catch (_: Exception) {}
    }

    private fun saveCustomFavorites(set: Set<String>) {
        try {
            val arr = JSONArray()
            for (id in set) {
                arr.put(id)
            }
            customFavoritesFile.writeText(arr.toString())
        } catch (_: Exception) {}
    }

    private fun loadCustomPlayed() {
        if (!customPlayedFile.exists()) return
        try {
            val obj = JSONObject(customPlayedFile.readText())
            val map = mutableMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = obj.optLong(key, 0L)
            }
            _customPlayed.value = map
        } catch (_: Exception) {}
    }

    private fun saveCustomPlayed(map: Map<String, Long>) {
        try {
            val obj = JSONObject()
            for ((key, value) in map) {
                obj.put(key, value)
            }
            customPlayedFile.writeText(obj.toString())
        } catch (_: Exception) {}
    }

    /**
     * Fast local internal index cacher.
     * Prevents re-reading 7-10MB index from slow USB 2.0 on Android TV 7.0 on every boot.
     */
    private fun getFastCachedIndexFile(sourceFile: File): File {
        val cacheFile = File(context.filesDir, "cached_songs.idx")
        val metaFile = File(context.filesDir, "cached_songs.idx.meta")
        val srcLen = sourceFile.length()
        val srcMod = sourceFile.lastModified()
        val srcPath = sourceFile.absolutePath

        if (sourceFile.parentFile == context.filesDir) {
            return sourceFile
        }

        try {
            if (cacheFile.exists() && metaFile.exists() && cacheFile.length() == srcLen) {
                val metaObj = JSONObject(metaFile.readText())
                val cachedMod = metaObj.optLong("lastModified", -1L)
                val cachedPath = metaObj.optString("path", "")
                if (cachedMod == srcMod && cachedPath == srcPath) {
                    android.util.Log.i("SongLibraryManager", "Index cache hit! Using fast internal index: ${cacheFile.length()} bytes")
                    return cacheFile
                }
            }
        } catch (_: Exception) {}

        return try {
            android.util.Log.i("SongLibraryManager", "Caching index from USB ($srcPath) to fast internal flash...")
            sourceFile.inputStream().use { input ->
                cacheFile.outputStream().use { output ->
                    val buffer = ByteArray(262144) // 256KB buffer for optimal USB streaming
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                    }
                    output.flush()
                }
            }
            val metaObj = JSONObject().apply {
                put("path", srcPath)
                put("lastModified", srcMod)
                put("length", srcLen)
            }
            metaFile.writeText(metaObj.toString())
            android.util.Log.i("SongLibraryManager", "Index successfully cached to internal storage (${cacheFile.length()} bytes)")
            cacheFile
        } catch (e: Exception) {
            android.util.Log.w("SongLibraryManager", "Failed to cache index locally, falling back to USB: ${e.message}")
            sourceFile
        }
    }

    private fun loadSavedCustomLibraryIfPresent() {
        if (!customConfigPathFile.exists()) return
        try {
            val obj = JSONObject(customConfigPathFile.readText())
            val idxPath = obj.optString("indexPath")
            val blobPath = obj.optString("blobPath")
            if (idxPath.isNotEmpty() && blobPath.isNotEmpty()) {
                val idxFile = File(idxPath)
                val blobFile = File(blobPath)
                if (idxFile.exists() && blobFile.exists()) {
                    val fastIdx = getFastCachedIndexFile(idxFile)
                    val entries = CustomBlobLibraryReader.parseIndex(fastIdx).getOrNull()
                    if (entries != null) {
                        val favs = _customFavorites.value
                        val played = _customPlayed.value
                        val items = entries.map { entry ->
                            val base = entry.toSongItem(blobFile.absolutePath)
                            base.copy(
                                isFavorite = base.id in favs,
                                lastPlayedTimestamp = played[base.id] ?: 0L
                            )
                        }
                        val sortedItems = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                        _customBlobSongs.value = sortedItems
                        customSongNumberMap = sortedItems.filter { it.songNumber != null }.associateBy { it.songNumber!! }
                        _customBlobFile.value = blobFile
                        invalidateAllSongsCache()
                        android.util.Log.i("SongLibraryManager", "Restored ${sortedItems.size} custom songs from fast index!")
                        CoroutineScope(Dispatchers.Default).launch {
                            preWarmCategories()
                        }
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun saveCustomLibraryPaths(indexPath: String, blobPath: String) {
        try {
            val obj = JSONObject().apply {
                put("indexPath", indexPath)
                put("blobPath", blobPath)
            }
            customConfigPathFile.writeText(obj.toString(2))
        } catch (_: Exception) {}
    }

    private fun loadLibrary() {
        if (!libraryFile.exists()) return
        try {
            val jsonStr = libraryFile.readText()
            val jsonArray = JSONArray(jsonStr)
            val list = mutableListOf<SongItem>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(jsonToSongItem(obj))
            }
            _songs.value = list
        } catch (_: Exception) {}
    }

    private fun saveLibrary(list: List<SongItem>) {
        try {
            val jsonArray = JSONArray()
            for (song in list) {
                jsonArray.put(songItemToJson(song))
            }
            libraryFile.writeText(jsonArray.toString(2))
        } catch (_: Exception) {}
    }

    private fun loadQueue() {
        if (!queueFile.exists()) return
        try {
            val jsonStr = queueFile.readText()
            val jsonArray = JSONArray(jsonStr)
            val list = mutableListOf<SongItem>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(jsonToSongItem(obj))
            }
            _queue.value = list
        } catch (_: Exception) {}
    }

    private fun saveQueue(list: List<SongItem>) {
        try {
            val jsonArray = JSONArray()
            for (song in list) {
                jsonArray.put(songItemToJson(song))
            }
            queueFile.writeText(jsonArray.toString(2))
        } catch (_: Exception) {}
    }

    private fun songItemToJson(song: SongItem): JSONObject {
        return JSONObject().apply {
            put("id", song.id)
            put("title", song.title)
            put("artist", song.artist)
            put("uriString", song.uriString)
            put("mediaType", song.mediaType.name)
            put("fileSizeFormatted", song.fileSizeFormatted)
            put("durationFormatted", song.durationFormatted)
            put("isFavorite", song.isFavorite)
            put("dateAdded", song.dateAdded)
            put("lastPlayedTimestamp", song.lastPlayedTimestamp)
            put("songNumber", song.songNumber ?: -1)
            put("isAvailable", song.isAvailable)
            put("blobOffset", song.blobOffset)
            put("blobLength", song.blobLength)
            put("reservedBy", song.reservedBy ?: "")
        }
    }

    private fun jsonToSongItem(obj: JSONObject): SongItem {
        val mediaTypeName = obj.optString("mediaType", SongMediaType.MIDI.name)
        val mediaType = try {
            SongMediaType.valueOf(mediaTypeName)
        } catch (_: Exception) {
            SongMediaType.MIDI
        }

        val sNum = obj.optInt("songNumber", -1)
        val songNumber = if (sNum > 0) sNum else null
        val isAvailable = obj.optBoolean("isAvailable", true)
        val blobOffset = obj.optLong("blobOffset", 0L)
        val blobLength = obj.optInt("blobLength", 0)
        val reservedBy = obj.optString("reservedBy", "").ifBlank { null }

        return SongItem(
            id = obj.optString("id", UUID.randomUUID().toString()),
            title = obj.optString("title", "Unknown Title"),
            artist = obj.optString("artist", "Unknown Artist"),
            uriString = obj.optString("uriString", ""),
            mediaType = mediaType,
            fileSizeFormatted = obj.optString("fileSizeFormatted", ""),
            durationFormatted = obj.optString("durationFormatted", "--:--"),
            isFavorite = obj.optBoolean("isFavorite", false),
            dateAdded = obj.optLong("dateAdded", System.currentTimeMillis()),
            lastPlayedTimestamp = obj.optLong("lastPlayedTimestamp", 0L),
            songNumber = songNumber,
            isAvailable = isAvailable,
            blobOffset = blobOffset,
            blobLength = blobLength,
            reservedBy = reservedBy
        )
    }

    data class UsbScanSummary(
        val drivesCount: Int,
        val customSongsLoaded: Int,
        val userSongsAdded: Int,
        val blobLocation: String? = null
    )

    /**
     * Phase 19: Scans all detected removable USB flash drives and OTG thumb drives for karaoke songs.
     * Automatically discovers custom MKBL libraries (`.idx` + `.blob`) even in subfolders,
     * and auto-imports standalone MIDI/MP4 files with assigned 6-digit numbers.
     */
    suspend fun scanUsbStorage(): UsbScanSummary = withContext(Dispatchers.IO) {
        val usbDrives = UsbStorageScanner.findRemovableUsbDrives(context)
        var totalUserSongs = 0
        var totalCustomBlobSongs = 0
        var foundBlobPath: String? = null

        for (drive in usbDrives) {
            // 1. Detect and load custom .idx and .blob files on this USB drive
            val blobPair = UsbStorageScanner.findCustomBlobFiles(drive.rootDirectory)
            if (blobPair != null) {
                val (idx, blob) = blobPair
                val count = loadCustomMidiLibrary(idx, blob)
                if (count > 0) {
                    totalCustomBlobSongs = count
                    foundBlobPath = blob.absolutePath
                }
            }

            // 2. Scan for standalone MIDI/MP4 songs on the USB drive
            // If the drive already has 48k custom blob songs, avoid slow recursive walk across entire drive.
            // Check only dedicated song folders (Songs, UserSongs, Karaoke).
            if (blobPair == null) {
                val added = scanStorageDirectory(drive.rootDirectory)
                totalUserSongs += added
            } else {
                for (candName in listOf("Songs", "songs", "UserSongs", "usersongs", "Karaoke", "karaoke")) {
                    val cand = File(drive.rootDirectory, candName)
                    if (cand.exists() && cand.isDirectory) {
                        totalUserSongs += scanStorageDirectory(cand)
                    }
                }
            }
        }

        UsbScanSummary(
            drivesCount = usbDrives.size,
            customSongsLoaded = totalCustomBlobSongs,
            userSongsAdded = totalUserSongs,
            blobLocation = foundBlobPath
        )
    }

    /**
     * Phase 19: Exports the full songbook catalog to printable HTML and Text formats.
     */
    suspend fun exportSongbook(): Result<SongbookExporter.ExportResult> = withContext(Dispatchers.IO) {
        val allSongs = getAllSongs()
        SongbookExporter.exportSongbook(context, allSongs)
    }

    /**
     * Returns all unique songs currently registered in the catalog and user library.
     * Deduplicates between custom blob and built-in BosSing catalog, filters out hidden songs,
     * excludes non-song background video files, and sorts alphabetically by title.
     * Cached in memory to ensure sub-millisecond O(1) response times across Android TV.
     */
    fun getAllSongs(): List<SongItem> {
        val cached = cachedAllSongs
        if (cached != null) return cached

        synchronized(this) {
            val doubleCheck = cachedAllSongs
            if (doubleCheck != null) return doubleCheck

            val baseList = if (_customBlobSongs.value.isNotEmpty()) {
                val customNumbers = _customBlobSongs.value.mapNotNull { it.songNumber }.toHashSet()
                val customTitles = _customBlobSongs.value.map { it.title.lowercase(java.util.Locale.ROOT) }.toHashSet()
                _customBlobSongs.value + _bosSingSongs.value.filter {
                    (it.songNumber == null || it.songNumber !in customNumbers) &&
                            it.title.lowercase(java.util.Locale.ROOT) !in customTitles
                }
            } else {
                _bosSingSongs.value
            }
            val userSongs = _songs.value.filter { song ->
                song.mediaType != SongMediaType.MP4 &&
                        !song.uriString.contains("/BGV/", ignoreCase = true) &&
                        !song.uriString.contains("\\BGV\\", ignoreCase = true) &&
                        !song.title.contains("BGV", ignoreCase = true)
            }
            val all = baseList + userSongs
            val hidden = _hiddenSongIds.value
            val result = (if (hidden.isEmpty()) all else all.filterNot { it.id in hidden })
                .filter { (it.songNumber ?: 0) > 0 || it.mediaType == SongMediaType.MIDI || it.mediaType == SongMediaType.CUSTOM_BLOB }
                .distinctBy { it.songNumber ?: it.id }
                .sortedWith(compareBy({ it.title.lowercase(java.util.Locale.ROOT) }, { it.artist.lowercase(java.util.Locale.ROOT) }))

            val numMap = HashMap<Int, SongItem>(result.size)
            for (song in result) {
                if (song.songNumber != null) {
                    numMap[song.songNumber] = song
                }
            }

            cachedSongNumberMap = numMap
            cachedAllSongs = result
            return result
        }
    }

    /**
     * Sub-millisecond pre-cached search over all 48,000+ catalog songs.
     * Delegates to getCatalogPage with prioritized multi-token smart matching.
     */
    fun searchSongs(query: String, limit: Int = 50): List<SongItem> {
        val q = query.trim()
        val all = getAllSongs()
        if (q.isEmpty()) return all.take(limit)
        return getCatalogPage(query = q, letter = "ALL", page = 0, pageSize = limit)
    }

    /**
     * Gets or creates the in-memory SearchIndexEntry array once.
     * Eliminates runtime string allocations during searches across 48,000+ songs.
     */
    fun getOrBuildSearchIndex(): List<SearchIndexEntry> {
        var idx = cachedSearchIndex
        if (idx == null) {
            synchronized(this) {
                idx = cachedSearchIndex
                if (idx == null) {
                    val all = getAllSongs()
                    val built = ArrayList<SearchIndexEntry>(all.size)
                    for (s in all) {
                        val tLower = s.title.lowercase(java.util.Locale.ROOT)
                        val aLower = s.artist.lowercase(java.util.Locale.ROOT)
                        built.add(
                            SearchIndexEntry(
                                song = s,
                                titleLower = tLower,
                                artistLower = aLower,
                                numberStr = s.songNumber?.toString(),
                                titleClean = cleanToken(tLower),
                                artistClean = cleanToken(aLower)
                            )
                        )
                    }
                    cachedSearchIndex = built
                    idx = built
                }
            }
        }
        return idx ?: emptyList()
    }
}

