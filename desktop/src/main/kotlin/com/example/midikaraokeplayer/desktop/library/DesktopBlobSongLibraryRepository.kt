package com.example.midikaraokeplayer.desktop.library

import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge
import com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricFontManager
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Inflater

/**
 * Desktop PC / Laptop binary & MIDI song repository.
 * Reads:
 * 1. Packed binary library: songs.idx & songs.blob (48,000+ songs, instant sub-2ms seek).
 * 2. Loose standalone user MIDI files: .mid, .midi, .kar from the "Songs" folder.
 *
 * Automatically creates and watches the BosSing directory structure on Windows:
 * - C:\BosSing\Songs\ (or Documents\BosSing\Songs\)
 * - C:\BosSing\SoundFonts\
 * - C:\BosSing\BGV\
 * - C:\BosSing\Lyrics\
 * - C:\BosSing\LyricFont\
 */
class DesktopBlobSongLibraryRepository @JvmOverloads constructor(
    private val customLibraryDir: File? = null,
    private val scanGlobalDirectories: Boolean = (customLibraryDir == null),
    val metadataStore: DesktopLibraryMetadataStore = DesktopLibraryMetadataStore(
        customLibraryDir?.let { File(it, "song_hub.db") }
    )
) {

    companion object {
        private const val MAGIC_HEADER = "SHUB"
        private const val RECORD_SIZE = 116
        const val USER_SONG_START_NUMBER = 800001
        val SUPPORTED_SONG_EXTENSIONS = setOf("mid", "midi", "kar")

        // Precompiled Regex singletons for high-performance sanitization and parsing
        private val REGEX_LEADING_TRAILING_UNDERSCORES = Regex("^_+|_+$")
        private val REGEX_ARTIST_UNDERSCORE = Regex("([a-zA-Z0-9])_([a-zA-Z0-9])")
        private val REGEX_TITLE_PAREN_UNDERSCORE = Regex("_([^_]+)_")
        private val REGEX_CONTRACTION_UNDERSCORE = Regex("([a-zA-Z])_([a-zA-Z])")
        private val REGEX_STRAY_SYMBOLS = Regex("[`~^*|\\\\<>]")
        private val REGEX_MULTIPLE_SPACES = Regex("\\s+")

        private val REGEX_SONG_NUM_PARSER = Regex("""^(\d{1,6})\s*[-_.]?\s*(.+)$""")
        private val REGEX_HYPHEN_SPLITTER = Regex("""\s*[-–—]\s*""")

        fun isSupportedSongExtension(extension: String): Boolean {
            return extension.trim().trimStart('.').lowercase() in SUPPORTED_SONG_EXTENSIONS
        }

        fun isSupportedSongFile(file: File): Boolean {
            return file.isFile && isSupportedSongExtension(file.extension)
        }

        fun isSupportedSongItem(item: DesktopSongItem): Boolean {
            if (item.filePath.isNotEmpty()) {
                return isSupportedSongExtension(File(item.filePath).extension)
            }
            return true
        }

        fun isValidMidiHeader(bytes: ByteArray?): Boolean {
            if (bytes == null || bytes.size < 4) return false
            val isSmf = bytes[0] == 'M'.code.toByte() &&
                        bytes[1] == 'T'.code.toByte() &&
                        bytes[2] == 'h'.code.toByte() &&
                        bytes[3] == 'd'.code.toByte()
            if (isSmf) return true
            val isRiffMidi = bytes.size >= 12 &&
                             bytes[0] == 'R'.code.toByte() &&
                             bytes[1] == 'I'.code.toByte() &&
                             bytes[2] == 'F'.code.toByte() &&
                             bytes[3] == 'F'.code.toByte() &&
                             bytes[8] == 'R'.code.toByte() &&
                             bytes[9] == 'M'.code.toByte() &&
                             bytes[10] == 'I'.code.toByte() &&
                             bytes[11] == 'D'.code.toByte()
            return isRiffMidi
        }
    }

    data class SongDirectoryImportResult(
        val importedSongs: List<DesktopSongItem>,
        val rejectedFiles: List<String>,
        val message: String
    )

    data class BlobEntry(
        val songId: Int,
        val title: String,
        val artist: String,
        val blobOffset: Long,
        val blobLength: Int
    )

    private val blobEntries = ArrayList<BlobEntry>(48000)
    private val looseEntries = ArrayList<DesktopSongItem>()
    private val blobMap = ConcurrentHashMap<Int, BlobEntry>(48000)
    private val looseMap = ConcurrentHashMap<Int, DesktopSongItem>()
    private var blobFile: File? = null

    var activeBosSingDirectory: File? = null
        private set

    val totalSongCount: Int
        get() = blobEntries.size + looseEntries.size

    val isAvailable: Boolean
        get() = totalSongCount > 0

    /**
     * Validates whether a given songs.idx and songs.blob pair represents a valid, non-corrupted song data pack.
     */
    fun isValidSongDataPack(idx: File?, blob: File?): Boolean {
        if (idx == null || blob == null) return false
        if (!idx.exists() || !blob.exists() || !idx.isFile || !blob.isFile) return false
        if (idx.length() < 8 || blob.length() == 0L) return false

        try {
            RandomAccessFile(idx, "r").use { raf ->
                val magicBytes = ByteArray(4)
                raf.readFully(magicBytes)
                val magic = String(magicBytes, StandardCharsets.US_ASCII)
                if (magic != MAGIC_HEADER) return false

                val firstInt = Integer.reverseBytes(raf.readInt()) // Little-Endian Int
                val (songCount, headerOffset) = if (firstInt == 1 && idx.length() >= 16) {
                    Pair(Integer.reverseBytes(raf.readInt()), 16)
                } else {
                    Pair(firstInt, 8)
                }

                if (songCount <= 0) return false
                val expectedMinIdxSize = headerOffset.toLong() + (songCount.toLong() * RECORD_SIZE.toLong())
                if (idx.length() < expectedMinIdxSize) return false
            }
            return true
        } catch (_: Exception) {
            return false
        }
    }

    /**
     * Finds or creates the primary BosSing root directory on Windows PC with portable priority.
     * Priority Order:
     * 1. Explicitly configured custom library directory
     * 2. Portable application distribution directory (<appRoot>/Assets or <appRoot>/Data)
     * 3. %USERPROFILE%\Documents\BosSing\Assets or %USERPROFILE%\Documents\BosSing
     * 4. Legacy directories (E:/BosSingKaraokePC, C:/BosSing, D:/BosSing)
     */
    fun resolveBosSingDirectory(): File {
        if (customLibraryDir != null && customLibraryDir.exists()) {
            activeBosSingDirectory = customLibraryDir
            ensureFolderStructure(customLibraryDir)
            return customLibraryDir
        }

        val appBaseDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val appAssets = File(appBaseDir, "Assets")
        val appData = File(appBaseDir, "Data")
        val appBuildDistAssets = File(appBaseDir, "build/install/desktop/Assets")

        val userHome = System.getProperty("user.home") ?: ""
        val docsBosSingAssets = File(userHome, "Documents/BosSing/Assets")
        val docsBosSing = File(userHome, "Documents/BosSing")
        val userHomeBosSing = File(userHome, "BosSing")

        val legacyEAssets = File("E:/BosSingKaraokePC/Assets")
        val legacyE = File("E:/BosSingKaraokePC")
        val legacyELegacy = File("E:/BosSing")
        val legacyCAssets = File("C:/BosSing/Assets")
        val legacyC = File("C:/BosSing")
        val legacyD = File("D:/BosSing")

        val candidates = listOf(
            // Priority 1: Portable Application Distribution Directory Locations
            appAssets,
            appData,
            appBuildDistAssets,
            File(appBaseDir, "BosSing"),
            // Priority 2: Standard User Documents Compatibility Locations
            docsBosSingAssets,
            docsBosSing,
            userHomeBosSing,
            // Priority 3: Legacy Fallback Locations
            legacyEAssets,
            legacyE,
            legacyELegacy,
            legacyCAssets,
            legacyC,
            legacyD
        )

        for (dir in candidates) {
            if (dir.exists() && dir.isDirectory) {
                activeBosSingDirectory = dir
                ensureFolderStructure(dir)
                return dir
            }
        }

        // Priority 5: Default Creation Directory if no existing directory found
        val primaryDefault = try {
            if (appAssets.mkdirs() || appAssets.exists()) appAssets
            else if (docsBosSingAssets.mkdirs() || docsBosSingAssets.exists()) docsBosSingAssets
            else if (docsBosSing.mkdirs() || docsBosSing.exists()) docsBosSing
            else File(appBaseDir, "BosSing")
        } catch (_: Exception) {
            File("C:/BosSing")
        }

        primaryDefault.mkdirs()
        ensureFolderStructure(primaryDefault)
        activeBosSingDirectory = primaryDefault
        return primaryDefault
    }

    /**
     * Ensures subfolders and instructional README files exist for the user.
     */
    fun ensureFolderStructure(root: File) {
        val songsDir = File(root, "Songs")
        val sfDir = File(root, "SoundFonts")
        val bgvDir = File(root, "BGV")
        val lyricsDir = File(root, "Lyrics")
        val lyricFontDir = File(root, "LyricFont")

        songsDir.mkdirs()
        sfDir.mkdirs()
        bgvDir.mkdirs()
        lyricsDir.mkdirs()
        lyricFontDir.mkdirs()

        ensureReadme(
            songsDir,
            """
            === BOS-SING KARAOKE — SONGS FOLDER ===
            Drop your MIDI karaoke songs (.mid, .midi, .kar) into this folder!

            NAMING EXAMPLES:
            1. With 6-Digit Number: "1001 Anak - Freddie Aguilar.mid" -> Dial 1001 on remote!
            2. Standard: "Dancing Queen - ABBA.mid" -> Auto-assigned 800001 series!
            3. Master Pack: Place songs.idx and songs.blob in the parent BosSing folder.

            Enjoy singing with BosSing Karaoke Player!
            """.trimIndent()
        )

        ensureReadme(
            sfDir,
            """
            === BOS-SING KARAOKE — SOUNDFONTS FOLDER ===
            Drop General MIDI SoundFont files (.sf2) here for rich audio synthesis!
            Recommended: Roland SC-55.sf2, Yamaha XG.sf2, FluidR3_GM.sf2, or WeedsGM3.sf2.
            """.trimIndent()
        )

        ensureReadme(
            bgvDir,
            """
            === BOS-SING KARAOKE — BACKGROUND VIDEO (BGV) FOLDER ===
            Drop looping MP4 background videoke videos (.mp4) here!
            """.trimIndent()
        )

        ensureReadme(
            lyricsDir,
            """
            === BOS-SING KARAOKE — EXTERNAL .LRC LYRICS FOLDER ===
            Drop timed .lrc files here (named matching the MIDI file, song number, or title).
            """.trimIndent()
        )

        ensureReadme(
            lyricFontDir,
            """
            === BOS-SING KARAOKE — LYRIC FONT FOLDER ===
            Drop custom .ttf or .otf fonts here to use them for karaoke stage lyrics!
            """.trimIndent()
        )
    }

    private fun ensureReadme(dir: File, content: String) {
        try {
            val readme = File(dir, "README.txt")
            if (!readme.exists()) {
                readme.writeText(content)
            }
        } catch (_: Exception) {}
    }

    /**
     * Initializes both packed binary repository (songs.idx/blob), SongHub database, and loose MIDI files.
     */
    fun initialize(idxFile: File? = null, targetBlobFile: File? = null): Boolean {
        val root = resolveBosSingDirectory()

        // 1. Try to load packed binary repository (songs.idx & songs.blob)
        val (foundIdx, foundBlob) = if (idxFile != null && targetBlobFile != null) {
            Pair(idxFile, targetBlobFile)
        } else {
            findBlobFiles(root)
        }

        if (foundIdx != null && foundBlob != null && foundIdx.exists() && foundBlob.exists()) {
            loadBinaryIndex(foundIdx, foundBlob)
        }

        // 2. Try to load SongHub user content database ONLY if no binary blob was found
        if (blobEntries.isEmpty() && scanGlobalDirectories) {
            loadSongHubDatabase()
        }

        // 3. Scan loose MIDI files (.mid, .midi, .kar) from Songs/ and root
        scanLooseMidiFiles(root)

        return isAvailable
    }

    /**
     * Automatically scans and imports songs from SongHub's SQLite database (user_content_index.db).
     * SongHub stores indexed collections (up to 48,000+ songs) with code, title, artist, and file_path.
     */
    fun loadSongHubDatabase(): Int {
        val candidates = listOf(
            File(System.getProperty("user.home") ?: "", "Documents/SongHub/database/user_content_index.db"),
            File("C:/Program Files/SongHub/database/user_content_index.db")
        )

        for (dbFile in candidates) {
            if (dbFile.exists() && dbFile.length() > 0) {
                try {
                    Class.forName("org.sqlite.JDBC")
                    java.sql.DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                        conn.createStatement().use { stmt ->
                            val rs = stmt.executeQuery(
                                "SELECT code, title, artist, file_path FROM user_content WHERE ext IN ('mid', 'midi', 'kar') OR file_path LIKE '%.mid'"
                            )
                            val existingCodes = looseEntries.map { it.songNumber }.toHashSet()
                            while (rs.next()) {
                                val code = rs.getInt("code")
                                if (code in existingCodes) continue
                                val title = rs.getString("title") ?: "Unknown"
                                val artist = rs.getString("artist") ?: "Popular Artist"
                                val filePath = rs.getString("file_path") ?: ""
                                if (filePath.isNotEmpty() && !isSupportedSongExtension(File(filePath).extension)) {
                                    continue
                                }
                                val item = DesktopSongItem(
                                    id = "shub_$code",
                                    title = title,
                                    artist = artist,
                                    songNumber = code,
                                    filePath = filePath
                                )
                                looseEntries.add(item)
                                looseMap.putIfAbsent(code, item)
                                existingCodes.add(code)
                            }
                        }
                    }
                    if (looseEntries.isNotEmpty()) {
                        return looseEntries.size
                    }
                } catch (_: Exception) {}
            }
        }
        return 0
    }

    private fun findBlobFiles(root: File): Pair<File?, File?> {
        val userHome = System.getProperty("user.home") ?: ""
        val appBaseDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()

        val candidateDirs = if (customLibraryDir != null) {
            listOf(
                File(root, "Assets/Data"),
                File(root, "assets/data"),
                File(root, "Data"),
                File(root, "data"),
                root
            )
        } else {
            listOf(
                // Priority 1: Portable Application Distribution Directory
                File(appBaseDir, "Assets/Data"),
                File(appBaseDir, "Data"),
                appBaseDir,
                File(appBaseDir, "songs"),
                File(appBaseDir, "build/install/desktop/Assets/Data"),
                // Priority 2: Active BosSing Root Directory
                File(root, "Assets/Data"),
                File(root, "Data"),
                File(root, "data"),
                root,
                // Priority 3: User Documents Compatibility Directory
                File(userHome, "Documents/BosSing/Assets/Data"),
                File(userHome, "Documents/BosSing/Data"),
                File(userHome, "Documents/BosSing"),
                File(userHome, "BosSing/Data"),
                File(userHome, "BosSing"),
                // Priority 4: Legacy Fallback Locations
                File("E:/BosSingKaraokePC/Assets/Data"),
                File("E:/BosSingKaraokePC/Data"),
                File("E:/BosSingKaraokePC"),
                File("E:/BosSing/Data"),
                File("E:/BosSing"),
                File("C:/BosSing/Data"),
                File("C:/BosSing")
            )
        }

        for (dir in candidateDirs) {
            val idx = File(dir, "songs.idx")
            val blob = File(dir, "songs.blob")
            if (isValidSongDataPack(idx, blob)) {
                return Pair(idx, blob)
            }
        }
        return Pair(null, null)
    }

    private fun loadBinaryIndex(idxFile: File, targetBlob: File) {
        try {
            val bytes = idxFile.readBytes()
            if (bytes.size < 8) return

            val magic = String(bytes, 0, 4, StandardCharsets.US_ASCII)
            if (magic != MAGIC_HEADER) return

            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val firstInt = buffer.getInt(4)
            val (songCount, headerOffset, isLegacyTestFormat) = if (firstInt == 1 && bytes.size >= 16) {
                // Test format: SHUB + version (1) + songCount + reserved (0)
                Triple(buffer.getInt(8), 16, true)
            } else {
                // Official Master Pack format: SHUB + songCount
                Triple(firstInt, 8, false)
            }

            blobEntries.clear()
            blobMap.clear()
            blobEntries.ensureCapacity(songCount)

            var pos = headerOffset
            var runningBlobOffset = 0L

            for (i in 0 until songCount) {
                if (pos + RECORD_SIZE > bytes.size) break
                buffer.position(pos)
                val songId = buffer.int

                val (rawTitle, rawArtist, compLen) = if (isLegacyTestFormat) {
                    val titleBytes = ByteArray(52)
                    buffer.get(titleBytes)
                    val artistBytes = ByteArray(52)
                    buffer.get(artistBytes)
                    val offset = buffer.int
                    val len = buffer.int
                    Triple(extractNullTerminatedString(titleBytes), extractNullTerminatedString(artistBytes), len)
                } else {
                    // Official Master Pack: 64-byte title, 32-byte artist, 8-byte offset/reserved, 4-byte compLen, 4-byte uncompLen
                    val titleBytes = ByteArray(64)
                    buffer.get(titleBytes)
                    val artistBytes = ByteArray(32)
                    buffer.get(artistBytes)
                    val storedOffset = buffer.long
                    val len = buffer.int
                    val uncompLen = buffer.int
                    Triple(extractNullTerminatedString(titleBytes), extractNullTerminatedString(artistBytes), len)
                }

                val title = cleanSongText(rawTitle, isArtist = false)
                val artist = cleanSongText(rawArtist, isArtist = true)

                val offset = runningBlobOffset
                runningBlobOffset += (compLen.toLong() and 0xFFFFFFFFL)

                val entry = BlobEntry(songId, title, artist, offset, compLen)
                blobEntries.add(entry)
                blobMap.putIfAbsent(songId, entry)
                pos += RECORD_SIZE
            }
            blobFile = targetBlob

            if (DesktopRustBridge.isRustLoaded) {
                runCatching {
                    DesktopRustBridge.initSearchIndex(bytes)
                }
            }
        } catch (_: Exception) {}
    }

    /**
     * Scans for loose .mid, .midi, .kar files in BosSing/Songs/, SongHub folders, and user directories.
     */
    fun scanLooseMidiFiles(root: File) {
        val appBaseDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val dirsToScan = mutableListOf(
            File(root, "Assets/Songs"),
            File(root, "Assets/UserSongs"),
            File(root, "Songs"),
            File(root, "UserSongs"),
            root,
            File(appBaseDir, "Assets/Songs"),
            File(appBaseDir, "Assets/UserSongs"),
            File(appBaseDir, "Songs")
        )
        if (scanGlobalDirectories) {
            dirsToScan.add(File("E:/BosSingKaraokePC/Assets/Songs"))
            dirsToScan.add(File("E:/BosSingKaraokePC/Assets/UserSongs"))
            dirsToScan.add(File("C:/Program Files/SongHub/assets/songs"))
            if (java.lang.Boolean.getBoolean("bossing.scan.dev.dirs")) {
                System.getenv("BOSSING_DEV_MIDI_DIR")?.takeIf { it.isNotBlank() }?.let {
                    dirsToScan.add(File(it))
                }
            }
        }

        val supportedExts = setOf("mid", "midi", "kar")
        var nextAutoNumber = USER_SONG_START_NUMBER
        val foundFiles = mutableListOf<File>()

        for (d in dirsToScan) {
            if (!d.exists() || !d.isDirectory) continue
            val files = d.listFiles { f ->
                f.isFile && f.extension.lowercase() in supportedExts
            } ?: emptyArray()
            foundFiles.addAll(files)
        }

        val existingPaths = looseEntries.map { it.filePath.lowercase().replace('\\', '/') }.toHashSet()
        val existingCodes = looseEntries.map { it.songNumber }.toHashSet()
        val distinctFiles = foundFiles.distinctBy { it.name.lowercase() }

        for (file in distinctFiles) {
            val normalizedPath = file.absolutePath.lowercase().replace('\\', '/')
            if (normalizedPath in existingPaths) continue

            val parsed = parseSongFileName(file.nameWithoutExtension, nextAutoNumber)
            var assignedNumber = parsed.songNumber
            while (assignedNumber in existingCodes) {
                assignedNumber = nextAutoNumber++
            }
            if (assignedNumber == nextAutoNumber) {
                nextAutoNumber++
            }
            existingCodes.add(assignedNumber)
            existingPaths.add(normalizedPath)

            val item = DesktopSongItem(
                id = "file_$assignedNumber",
                title = parsed.title,
                artist = parsed.artist,
                songNumber = assignedNumber,
                filePath = file.absolutePath
            )
            looseEntries.add(item)
            looseMap.putIfAbsent(assignedNumber, item)
        }
    }

    data class ParsedName(val songNumber: Int, val title: String, val artist: String)

    private fun parseSongFileName(raw: String, fallbackNumber: Int): ParsedName {
        val clean = raw.trim()

        // Pattern 1: "1001 Anak - Freddie Aguilar" or "1001 - Anak - Freddie Aguilar"
        val numMatch = REGEX_SONG_NUM_PARSER.find(clean)
        if (numMatch != null) {
            val num = numMatch.groupValues[1].toIntOrNull() ?: fallbackNumber
            val rest = numMatch.groupValues[2].trim()

            val parts = rest.split(REGEX_HYPHEN_SPLITTER)
            return if (parts.size >= 2) {
                ParsedName(num, cleanSongText(parts[0], isArtist = false), cleanSongText(parts[1], isArtist = true))
            } else {
                ParsedName(num, cleanSongText(rest, isArtist = false), "Popular Artist")
            }
        }

        // Pattern 2: "Dancing Queen - ABBA"
        val parts = clean.split(REGEX_HYPHEN_SPLITTER)
        return if (parts.size >= 2) {
            ParsedName(fallbackNumber, cleanSongText(parts[0], isArtist = false), cleanSongText(parts[1], isArtist = true))
        } else {
            ParsedName(fallbackNumber, cleanSongText(clean, isArtist = false), "Popular Artist")
        }
    }

    /**
     * Instant search across both packed blob entries and loose MIDI songs,
     * respecting persistent hidden flags and custom title/artist overrides.
     */
    fun searchSongs(query: String, limit: Int = 50): List<DesktopSongItem> {
        val q = query.trim().lowercase()
        val results = ArrayList<DesktopSongItem>(limit)
        val numQuery = q.toIntOrNull()

        // 1. Search loose user songs first (high priority for recently added files)
        for (rawItem in looseEntries) {
            if (metadataStore.isHidden(rawItem.songNumber)) continue
            val item = metadataStore.applyOverrides(rawItem)
            val numMatch = (numQuery != null && item.songNumber == numQuery) || item.songNumber.toString().contains(q)
            val titleMatch = q.isEmpty() || item.title.lowercase().contains(q)
            val artistMatch = q.isEmpty() || item.artist.lowercase().contains(q)

            if (numMatch || titleMatch || artistMatch) {
                results.add(item)
                if (results.size >= limit) return results
            }
        }

        // 2. High-speed native Rust SIMD fuzzy search over pre-initialized catalog index
        if (q.isNotEmpty() &&
            DesktopRustBridge.isRustLoaded &&
            DesktopRustBridge.isSearchIndexInitialized()
        ) {
            val rustIds = runCatching {
                DesktopRustBridge.fuzzySearchInitializedCatalog(query, limit)
            }.getOrNull()

            if (rustIds != null && rustIds.isNotEmpty()) {
                val mapped = rustIds
                    .filter { !metadataStore.isHidden(it) }
                    .mapNotNull { findSongByNumber(it) }
                if (mapped.isNotEmpty()) return mapped
            }
        }

        // 3. Fallback Kotlin search over packed binary blob entries
        for (e in blobEntries) {
            if (metadataStore.isHidden(e.songId)) continue
            val item = metadataStore.applyOverrides(
                DesktopSongItem(
                    id = "blob_${e.songId}",
                    title = e.title,
                    artist = e.artist,
                    songNumber = e.songId,
                    blobOffset = e.blobOffset,
                    blobLength = e.blobLength
                )
            )
            val numMatch = (numQuery != null && item.songNumber == numQuery) || item.songNumber.toString().contains(q)
            val titleMatch = q.isEmpty() || item.title.lowercase().contains(q)
            val artistMatch = q.isEmpty() || item.artist.lowercase().contains(q)

            if (numMatch || titleMatch || artistMatch) {
                results.add(item)
                if (results.size >= limit) break
            }
        }

        return results
    }

    /**
     * Returns all catalog songs (loose + packed blob), with persistent metadata overrides applied.
     */
    fun getAllSongs(includeHidden: Boolean = false): List<DesktopSongItem> {
        val seen = HashSet<Int>(looseEntries.size + blobEntries.size)
        val out = ArrayList<DesktopSongItem>(looseEntries.size + blobEntries.size)
        for (rawItem in looseEntries) {
            if (!includeHidden && metadataStore.isHidden(rawItem.songNumber)) continue
            if (seen.add(rawItem.songNumber)) {
                out.add(metadataStore.applyOverrides(rawItem))
            }
        }
        for (e in blobEntries) {
            if (!includeHidden && metadataStore.isHidden(e.songId)) continue
            if (seen.add(e.songId)) {
                out.add(
                    metadataStore.applyOverrides(
                        DesktopSongItem(
                            id = "blob_${e.songId}",
                            title = e.title,
                            artist = e.artist,
                            songNumber = e.songId,
                            blobOffset = e.blobOffset,
                            blobLength = e.blobLength
                        )
                    )
                )
            }
        }
        return out
    }

    /**
     * Queries the song catalog with category filtering, A-Z letter filtering,
     * metadata filter modes (`ALL`, `FAVORITES`, `RECENT`, `HIDDEN`), keyword search, and paging.
     */
    fun getCatalogPage(
        query: String = "",
        letter: String = "ALL",
        category: String = "",
        filterMode: String = "ALL",
        page: Int = 0,
        limit: Int = 50,
        includeHidden: Boolean = false
    ): List<DesktopSongItem> {
        val safePage = page.coerceAtLeast(0)
        val safeLimit = limit.coerceIn(1, 200)
        val normFilter = filterMode.trim().uppercase().ifBlank { "ALL" }
        val normLetter = letter.trim().uppercase().ifBlank { "ALL" }
        val normCategory = category.trim()
        val rawQuery = query.trim()

        val sourceSongs: List<DesktopSongItem> = when (normFilter) {
            "RECENT" -> metadataStore.getRecentlyPlayedSongNumbers(500).mapNotNull { num ->
                if (!includeHidden && metadataStore.isHidden(num)) null else findSongByNumber(num)
            }
            "FAVORITES" -> {
                val favSet = metadataStore.getFavoriteSongNumbers()
                getAllSongs(includeHidden = includeHidden).filter { it.songNumber in favSet }
            }
            "HIDDEN" -> {
                val hiddenSet = metadataStore.getHiddenSongNumbers()
                getAllSongs(includeHidden = true).filter { it.songNumber in hiddenSet }
            }
            else -> getAllSongs(includeHidden = includeHidden)
        }

        val isCatSelfQuery = normCategory.isNotBlank() && CategoryFilterMatchers.isCategorySelfQuery(normCategory, rawQuery)
        val effectiveQuery = if (isCatSelfQuery) "" else rawQuery
        val queryTokens = effectiveQuery.lowercase()
            .split(REGEX_MULTIPLE_SPACES)
            .filter { it.isNotBlank() }

        val filtered = ArrayList<DesktopSongItem>()
        for (item in sourceSongs) {
            if (normCategory.isNotBlank() && !normCategory.equals("ALL", ignoreCase = true)) {
                if (!CategoryFilterMatchers.matchesCategory(normCategory, item.title, item.artist)) {
                    continue
                }
            }
            if (normLetter != "ALL") {
                val first = item.title.trim().firstOrNull()?.uppercaseChar()
                val matchesLetter = if (normLetter == "#") {
                    first == null || first !in 'A'..'Z'
                } else {
                    first != null && first == normLetter[0]
                }
                if (!matchesLetter) continue
            }
            if (queryTokens.isNotEmpty()) {
                val searchable = "${item.songNumber} ${item.songNumber.toString().padStart(6, '0')} ${item.title} ${item.artist}".lowercase()
                if (!queryTokens.all { token -> searchable.contains(token) }) {
                    continue
                }
            }
            filtered.add(item)
        }

        val ordered = if (normFilter == "RECENT" && normLetter == "ALL" && effectiveQuery.isBlank() && normCategory.isBlank()) {
            filtered
        } else {
            filtered.sortedWith(
                compareBy<DesktopSongItem, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist }
                    .thenBy { it.songNumber }
            )
        }

        val startIndex = safePage * safeLimit
        if (startIndex >= ordered.size) return emptyList()
        return ordered.subList(startIndex, (startIndex + safeLimit).coerceAtMost(ordered.size))
    }

    fun toggleFavorite(songNumber: Int): Boolean = metadataStore.toggleFavorite(songNumber)

    fun isFavorite(songNumber: Int): Boolean = metadataStore.isFavorite(songNumber)

    fun setHidden(songNumber: Int, hidden: Boolean) = metadataStore.setHidden(songNumber, hidden)

    fun isHidden(songNumber: Int): Boolean = metadataStore.isHidden(songNumber)

    fun updateSongMetadata(songNumber: Int, customTitle: String?, customArtist: String?) {
        metadataStore.updateSongMetadata(songNumber, customTitle, customArtist)
    }

    fun recordSongPlayed(songNumber: Int): Int = metadataStore.recordPlay(songNumber)

    fun getPlayCount(songNumber: Int): Int = metadataStore.getPlayCount(songNumber)

    fun findSongByNumber(number: Int): DesktopSongItem? {
        val fromLoose = looseMap[number]
        if (fromLoose != null) return metadataStore.applyOverrides(fromLoose)

        val fromBlob = blobMap[number]
        if (fromBlob != null) {
            return metadataStore.applyOverrides(
                DesktopSongItem(
                    id = "blob_${fromBlob.songId}",
                    title = fromBlob.title,
                    artist = fromBlob.artist,
                    songNumber = fromBlob.songId,
                    blobOffset = fromBlob.blobOffset,
                    blobLength = fromBlob.blobLength
                )
            )
        }
        return null
    }

    /**
     * Validates that a candidate song file exists, has a supported karaoke song extension (.mid, .midi, .kar),
     * and begins with a valid Standard MIDI header. Rejects unsupported formats such as .mp3 and .mp4.
     */
    fun validateSongFormat(file: File): Result<File> {
        if (!file.exists() || !file.isFile) {
            return Result.failure(IllegalArgumentException("Song file not found: ${file.name}"))
        }
        val ext = file.extension.lowercase()
        if (!isSupportedSongExtension(ext)) {
            val displayExt = if (ext.isNotEmpty()) ".$ext" else "(no extension)"
            return Result.failure(
                IllegalArgumentException(
                    "Unsupported karaoke song format '$displayExt' for '${file.name}'. Only MIDI/KAR (.mid, .midi, .kar) karaoke songs are supported."
                )
            )
        }
        val bytes = try {
            file.readBytes()
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Could not read song file '${file.name}': ${e.message}"))
        }
        if (!isValidMidiHeader(bytes)) {
            return Result.failure(
                IllegalArgumentException(
                    "Invalid MIDI/KAR file '${file.name}': File does not contain a valid Standard MIDI header (MThd)."
                )
            )
        }
        return Result.success(file)
    }

    /**
     * Validates and imports a single .mid/.midi/.kar song file into the loose song library.
     * Rejects unsupported formats (.mp3, .mp4, etc.) and corrupt MIDI files with a descriptive error.
     */
    fun importSingleSongFile(file: File): Result<DesktopSongItem> {
        val validation = validateSongFormat(file)
        if (validation.isFailure) {
            return Result.failure(validation.exceptionOrNull() ?: IllegalArgumentException("Invalid song file: ${file.name}"))
        }

        val normalizedPath = file.absolutePath.lowercase().replace('\\', '/')
        val existing = looseEntries.find { it.filePath.lowercase().replace('\\', '/') == normalizedPath }
        if (existing != null) {
            return Result.success(existing)
        }

        val existingCodes = looseEntries.map { it.songNumber }.toHashSet()
        var nextAutoNumber = USER_SONG_START_NUMBER
        while (nextAutoNumber in existingCodes || blobMap.containsKey(nextAutoNumber)) {
            nextAutoNumber++
        }

        val parsed = parseSongFileName(file.nameWithoutExtension, nextAutoNumber)
        var assignedNumber = parsed.songNumber
        while (assignedNumber in existingCodes || blobMap.containsKey(assignedNumber)) {
            assignedNumber = nextAutoNumber++
        }

        val item = DesktopSongItem(
            id = "file_$assignedNumber",
            title = parsed.title,
            artist = parsed.artist,
            songNumber = assignedNumber,
            filePath = file.absolutePath
        )
        looseEntries.add(item)
        looseMap[assignedNumber] = item
        return Result.success(item)
    }

    /**
     * Scans a directory to import valid .mid/.midi/.kar songs while rejecting unsupported formats (.mp3, .mp4, etc.).
     */
    fun importCustomDirectory(dir: File): SongDirectoryImportResult {
        if (!dir.exists() || !dir.isDirectory) {
            return SongDirectoryImportResult(
                importedSongs = emptyList(),
                rejectedFiles = emptyList(),
                message = "Directory not found: ${dir.path}"
            )
        }

        val imported = mutableListOf<DesktopSongItem>()
        val rejected = mutableListOf<String>()
        val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() } ?: emptyList()

        for (file in files) {
            val ext = file.extension.lowercase()
            if (ext == "txt" || ext == "md" || ext == "json" || ext == "idx" || ext == "blob" || ext == "sf2") {
                continue
            }
            val res = importSingleSongFile(file)
            if (res.isSuccess) {
                imported.add(res.getOrThrow())
            } else {
                val reason = res.exceptionOrNull()?.message ?: "Unsupported format"
                rejected.add("${file.name}: $reason")
            }
        }

        val msg = when {
            imported.isNotEmpty() && rejected.isEmpty() ->
                "Imported ${imported.size} MIDI/KAR song(s)."
            imported.isNotEmpty() && rejected.isNotEmpty() ->
                "Imported ${imported.size} MIDI/KAR song(s); rejected ${rejected.size} unsupported/invalid file(s)."
            imported.isEmpty() && rejected.isNotEmpty() ->
                "No valid MIDI/KAR songs imported; rejected ${rejected.size} unsupported/invalid file(s) (only .mid, .midi, .kar supported)."
            else ->
                "No karaoke song files found in ${dir.name}."
        }
        return SongDirectoryImportResult(imported, rejected, msg)
    }

    /**
     * Registers or replaces a loose song item directly in the repository (used for library management and testing).
     */
    fun registerLooseSongItem(item: DesktopSongItem) {
        looseEntries.removeIf { it.songNumber == item.songNumber }
        looseEntries.add(item)
        looseMap[item.songNumber] = item
    }

    /**
     * Extracts MIDI bytes from either disk file or songs.blob.
     * Returns null if the song item has an unsupported format (e.g., .mp3 or .mp4) or missing/unreadable file.
     */
    fun extractMidiBytes(item: DesktopSongItem): ByteArray? {
        // A. If loose file on PC disk
        if (item.filePath.isNotEmpty()) {
            if (!isSupportedSongItem(item)) return null
            val file = File(item.filePath)
            return if (file.exists() && file.isFile) {
                try { file.readBytes() } catch (_: Exception) { null }
            } else {
                null
            }
        }

        // B. If packed binary blob entry
        val targetBlob = blobFile ?: return null
        if (!targetBlob.exists()) return null

        if (DesktopRustBridge.isRustLoaded) {
            val rustBytes = runCatching {
                DesktopRustBridge.extractSongFromBlob(
                    blobPath = targetBlob.absolutePath,
                    offset = item.blobOffset,
                    compressedLength = item.blobLength
                )
            }.getOrNull()

            if (rustBytes != null) {
                return rustBytes
            }
        }

        return try {
            RandomAccessFile(targetBlob, "r").use { raf ->
                raf.seek(item.blobOffset)
                val compressedData = ByteArray(item.blobLength)
                raf.readFully(compressedData)

                val inflater = Inflater()
                inflater.setInput(compressedData)
                val outputStream = ByteArrayOutputStream(item.blobLength * 4)
                val buffer = ByteArray(4096)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buffer)
                    if (count <= 0 && inflater.needsInput()) break
                    outputStream.write(buffer, 0, count)
                }
                inflater.end()
                val decompressed = outputStream.toByteArray()
                if (decompressed.isNotEmpty()) decompressed else compressedData
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Automatically scans for the best .sf2 SoundFont file across BosSing, SoundFonts folder, and local directories.
     */
    fun findSoundFontFile(): File? {
        val root = activeBosSingDirectory ?: resolveBosSingDirectory()
        val appBaseDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val userHome = System.getProperty("user.home") ?: ""

        val candidates = listOf(
            // Priority 1 & 2: Portable Application Distribution & Active / Custom Root Directory
            File(root, "Assets/SoundFonts"),
            File(root, "SoundFonts"),
            File(root, "soundfonts"),
            File(root, "Assets/sf2"),
            File(appBaseDir, "Assets/SoundFonts"),
            File(appBaseDir, "SoundFonts"),
            File(appBaseDir, "Assets/sf2"),
            File(appBaseDir, "build/install/desktop/Assets/SoundFonts"),
            appBaseDir,
            // Priority 3: User Documents Compatibility Directory
            File(userHome, "Documents/BosSing/Assets/SoundFonts"),
            File(userHome, "Documents/BosSing/SoundFonts"),
            // Priority 4: Legacy Compatibility Directories
            File("E:/BosSingKaraokePC/Assets/SoundFonts"),
            File("E:/BosSingKaraokePC/SoundFonts"),
            File("E:/BosSing/Assets/SoundFonts"),
            File("E:/BosSing/SoundFonts"),
            File("C:/BosSing/Assets/SoundFonts"),
            File("C:/BosSing/SoundFonts"),
            File("E:/BosSingKaraokePC/Assets/sf2"),
            File("E:/BosSing/assets/sf2"),
            File("C:/Program Files/SongHub/assets/sf2"),
            File("E:/Program Files/SongHub/assets/sf2")
        )

        for (dir in candidates) {
            if (!dir.exists() || !dir.isDirectory) continue
            val sf2s = dir.listFiles { f ->
                f.isFile && f.extension.lowercase() in setOf("sf2", "sf3") && f.length() > 1000
            } ?: emptyArray()

            if (sf2s.isNotEmpty()) {
                // Return SoundFont with preference for GeneralUser / Roland / Default, or largest
                val preferred = sf2s.find { it.name.contains("GeneralUser", ignoreCase = true) }
                    ?: sf2s.find { it.name.contains("Roland", ignoreCase = true) }
                    ?: sf2s.find { it.name.contains("Default", ignoreCase = true) }
                    ?: sf2s.maxByOrNull { it.length() }
                return preferred
            }
        }
        return null
    }

    var activeBgvIndex: Int = 0

    /**
     * Finds background video files (.mp4) from BosSing BGV directories (portable Assets/BGV preferred).
     */
    fun findBgvVideos(): List<File> {
        val root = activeBosSingDirectory ?: resolveBosSingDirectory()
        val appBaseDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val userHome = System.getProperty("user.home") ?: ""

        val candidates = listOf(
            // Priority 1 & 2: Portable Application Distribution & Active / Custom Root Directory
            File(root, "Assets/BGV"),
            File(root, "BGV"),
            File(appBaseDir, "Assets/BGV"),
            File(appBaseDir, "BGV"),
            File(appBaseDir, "build/install/desktop/Assets/BGV"),
            // Priority 3: User Documents Compatibility Directory
            File(userHome, "Documents/BosSing/Assets/BGV"),
            File(userHome, "Documents/BosSing/BGV"),
            // Priority 4: Legacy Compatibility Directories
            File("E:/BosSingKaraokePC/Assets/BGV"),
            File("E:/BosSingKaraokePC/BGV"),
            File("E:/BosSing/Assets/BGV"),
            File("E:/BosSing/BGV"),
            File("C:/BosSing/Assets/BGV"),
            File("C:/BosSing/BGV"),
            File("C:/Program Files/SongHub/assets/BGV")
        )
        val result = mutableListOf<File>()
        for (dir in candidates) {
            if (dir.exists() && dir.isDirectory) {
                val mp4s = dir.listFiles { f -> f.isFile && f.extension.lowercase() == "mp4" } ?: emptyArray()
                result.addAll(mp4s)
            }
        }
        return result.distinctBy { it.name.lowercase() }
    }

    fun getActiveBgvVideo(): File? {
        val videos = findBgvVideos()
        if (videos.isEmpty()) return null
        return videos[(activeBgvIndex % videos.size).coerceAtLeast(0)]
    }

    fun cycleNextBgvVideo(): File? {
        val videos = findBgvVideos()
        if (videos.isEmpty()) return null
        activeBgvIndex = (activeBgvIndex + 1) % videos.size
        return videos[activeBgvIndex]
    }

    fun selectBgvByIndex(index: Int): File? {
        val videos = findBgvVideos()
        if (videos.isEmpty()) return null
        activeBgvIndex = index.coerceIn(0, videos.lastIndex)
        return videos[activeBgvIndex]
    }

    fun selectBgvByName(name: String): File? {
        if (name.isBlank()) return null
        val videos = findBgvVideos()
        val idx = videos.indexOfFirst { it.name.equals(name.trim(), ignoreCase = true) }
        if (idx >= 0) {
            activeBgvIndex = idx
            return videos[idx]
        }
        return null
    }

    /**
     * Discovers folders containing external `.lrc` lyrics files.
     */
    fun findLyricsDirectories(): List<File> {
        val root = activeBosSingDirectory ?: resolveBosSingDirectory()
        val appBaseDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val userHome = System.getProperty("user.home") ?: ""
        return listOf(
            File(root, "Assets/Lyrics"),
            File(root, "Lyrics"),
            File(root, "Songs"),
            File(appBaseDir, "Assets/Lyrics"),
            File(appBaseDir, "Lyrics"),
            File(userHome, "Documents/BosSing/Assets/Lyrics"),
            File(userHome, "Documents/BosSing/Lyrics")
        ).distinctBy { it.absolutePath.lowercase().replace('\\', '/') }
    }

    /**
     * Discovers folders containing custom `.ttf`/`.otf` lyric fonts.
     */
    fun findLyricFontDirectories(): List<File> {
        val root = activeBosSingDirectory ?: resolveBosSingDirectory()
        return DesktopLyricFontManager.resolveLyricFontDirectories(root)
    }

    /**
     * Discovers authentic sound effects (score sounds score1-4.mp3, voice numbers n0-n9.mp3).
     */
    fun findSoundEffects(): Map<String, File> {
        val root = activeBosSingDirectory ?: resolveBosSingDirectory()
        val appBaseDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val userHome = System.getProperty("user.home") ?: ""

        val candidates = listOf(
            // Priority 1 & 2: Portable Application Distribution & Active / Custom Root Directory
            File(root, "Assets/ScoreSound"),
            File(root, "Assets/ButtonVoiceSound"),
            File(root, "Assets/SoundFX"),
            File(root, "ScoreSound"),
            File(root, "ButtonVoiceSound"),
            File(root, "SoundFX"),
            File(appBaseDir, "Assets/ScoreSound"),
            File(appBaseDir, "Assets/ButtonVoiceSound"),
            File(appBaseDir, "Assets/SoundFX"),
            File(appBaseDir, "ScoreSound"),
            File(appBaseDir, "ButtonVoiceSound"),
            File(appBaseDir, "SoundFX"),
            File(appBaseDir, "build/install/desktop/Assets/ScoreSound"),
            File(appBaseDir, "build/install/desktop/Assets/ButtonVoiceSound"),
            File(appBaseDir, "build/install/desktop/Assets/SoundFX"),
            // Priority 3: User Documents Compatibility Directory
            File(userHome, "Documents/BosSing/Assets/ScoreSound"),
            File(userHome, "Documents/BosSing/Assets/ButtonVoiceSound"),
            File(userHome, "Documents/BosSing/Assets/SoundFX"),
            File(userHome, "Documents/BosSing/ScoreSound"),
            File(userHome, "Documents/BosSing/ButtonVoiceSound"),
            File(userHome, "Documents/BosSing/SoundFX"),
            // Priority 4: Legacy Compatibility Directories
            File("E:/BosSingKaraokePC/Assets/ScoreSound"),
            File("E:/BosSingKaraokePC/Assets/ButtonVoiceSound"),
            File("E:/BosSingKaraokePC/Assets/SoundFX"),
            File("E:/BosSingKaraokePC/ScoreSound"),
            File("E:/BosSingKaraokePC/ButtonVoiceSound"),
            File("E:/BosSingKaraokePC/SoundFX"),
            File("E:/BosSing/ScoreSound"),
            File("E:/BosSing/ButtonVoiceSound"),
            File("E:/BosSing/SoundFX"),
            File("C:/Program Files/SongHub/assets/sounds"),
            File(appBaseDir, "assets/sounds")
        )
        val sounds = mutableMapOf<String, File>()
        for (dir in candidates) {
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && f.name !in sounds) {
                        sounds[f.name] = f
                    }
                }
            }
        }
        return sounds
    }

    private fun extractNullTerminatedString(bytes: ByteArray): String {
        var len = 0
        while (len < bytes.size && bytes[len] != 0.toByte()) {
            len++
        }
        return String(bytes, 0, len, StandardCharsets.UTF_8).trim()
    }

    /**
     * Sanitizes titles and artists: removes non-printable/corrupt bytes, resolves legacy underscores,
     * strips mojibake, and provides default fallbacks.
     */
    fun cleanSongText(raw: String, isArtist: Boolean = false): String {
        if (raw.isBlank()) return if (isArtist) "Popular Artist" else "Untitled Song"
        var s = raw.trim()

        // 1. Remove non-printable ASCII control characters (< 0x20 and 0x7F)
        val sb = StringBuilder(s.length)
        for (ch in s) {
            if (ch.code >= 32 && ch.code != 127) {
                sb.append(ch)
            }
        }
        s = sb.toString()

        // 2. Fix common mojibake sequences from legacy character sets
        s = s.replace("\uFFFD", "'")
        s = s.replace("âT", "'")
        s = s.replace("â€™", "'")
        s = s.replace("â€˜", "'")
        s = s.replace("â", "'")
        s = s.replace("Ã±", "ñ").replace("Ã‘", "Ñ")
        s = s.replace("Ã©", "é").replace("Ã‰", "É")
        s = s.replace("Ã¡", "á").replace("Ã", "Á")
        s = s.replace("Ã³", "ó").replace("Ã“", "Ó")
        s = s.replace("Ãº", "ú").replace("Ãš", "Ú")
        s = s.replace("Â", "")

        if (isArtist) {
            // Remove leading or trailing underscores: e.g. "_wizard of Oz_" -> "Wizard of Oz"
            s = s.replace(REGEX_LEADING_TRAILING_UNDERSCORES, "")

            // Underscore between artists: e.g. "Santana_product GB" -> "Santana & Product GB"
            s = s.replace(REGEX_ARTIST_UNDERSCORE) {
                val g1 = it.groupValues[1]
                val g2 = it.groupValues[2].replaceFirstChar { c -> c.uppercase() }
                "$g1 & $g2"
            }

            // Replace any remaining underscores with spaces
            s = s.replace('_', ' ')

            // Normalize unknown / generic artists
            val lower = s.lowercase()
            if (lower.isEmpty() || lower == "unknown" || lower == "various" || lower == "various artists") {
                s = "Popular Artist"
            }
        } else {
            // Title: parenthetical underscores like "_titanic_" -> "(Titanic)"
            s = s.replace(REGEX_TITLE_PAREN_UNDERSCORE) {
                val inner = it.groupValues[1].trim().replaceFirstChar { c -> c.uppercase() }
                "($inner)"
            }

            // Underscore in contraction: "Don_t" -> "Don't"
            s = s.replace(REGEX_CONTRACTION_UNDERSCORE, "$1'$2")

            // Trailing underscore on questions -> "?"
            if (s.endsWith("_")) {
                s = s.trimEnd('_').trim()
                val questionStarters = setOf(
                    "is", "are", "do", "does", "did", "can", "could", "would",
                    "will", "who", "what", "where", "when", "why", "how",
                    "have", "has", "had", "am", "should"
                )
                val firstWord = s.split(" ").firstOrNull()?.lowercase() ?: ""
                if (firstWord in questionStarters) {
                    s = "$s?"
                }
            }

            // Replace any remaining underscores with spaces
            s = s.replace('_', ' ')
        }

        // 3. Remove unwanted stray symbols like `, ~, ^, *, |, \, <, >
        s = s.replace(REGEX_STRAY_SYMBOLS, " ")

        // 4. Normalize consecutive spaces
        s = s.replace(REGEX_MULTIPLE_SPACES, " ").trim()

        return if (s.isBlank()) (if (isArtist) "Popular Artist" else "Untitled Song") else s
    }
}
