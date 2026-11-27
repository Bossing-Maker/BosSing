package com.example.midikaraokeplayer.desktop.library

import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import java.io.File
import java.sql.DriverManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Persistent song metadata entry stored in SQLite (`song_hub.db`).
 */
data class DesktopSongMetadata(
    val songNumber: Int,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L,
    val isHidden: Boolean = false,
    val customTitle: String? = null,
    val customArtist: String? = null,
    val updatedAtMs: Long = 0L
)

/**
 * Persistent SQLite store (`song_hub.db`) for Desktop Song Library Metadata:
 * - Favorites
 * - Recently Played / Play Count
 * - Hidden Songs
 * - Custom Song Metadata Overrides (Title & Artist)
 */
class DesktopLibraryMetadataStore(
    customDbFile: File? = null
) {
    val dbFile: File = customDbFile ?: resolveDefaultDbFile()
    private val cache = ConcurrentHashMap<Int, DesktopSongMetadata>()
    private val lock = Any()
    private val changeVersion = AtomicLong(0L)

    val version: Long
        get() = changeVersion.get()

    init {
        ensureSchema()
        reload()
    }

    private fun ensureSchema() {
        synchronized(lock) {
            try {
                dbFile.parentFile?.mkdirs()
                Class.forName("org.sqlite.JDBC")
                DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                    conn.createStatement().use { stmt ->
                        stmt.executeUpdate(
                            """
                            CREATE TABLE IF NOT EXISTS song_metadata (
                                song_number INTEGER PRIMARY KEY,
                                is_favorite INTEGER NOT NULL DEFAULT 0,
                                play_count INTEGER NOT NULL DEFAULT 0,
                                last_played_ms INTEGER NOT NULL DEFAULT 0,
                                is_hidden INTEGER NOT NULL DEFAULT 0,
                                custom_title TEXT,
                                custom_artist TEXT,
                                updated_ms INTEGER NOT NULL DEFAULT 0
                            )
                            """.trimIndent()
                        )
                    }
                }
            } catch (e: Exception) {
                println("Warning: Could not initialize song_hub.db schema: ${e.message}")
            }
        }
    }

    /**
     * Reloads all metadata rows from `song_hub.db` into the in-memory cache.
     */
    fun reload() {
        synchronized(lock) {
            cache.clear()
            if (!dbFile.exists() || dbFile.length() == 0L) return
            try {
                Class.forName("org.sqlite.JDBC")
                DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                    conn.createStatement().use { stmt ->
                        stmt.executeQuery(
                            "SELECT song_number, is_favorite, play_count, last_played_ms, is_hidden, custom_title, custom_artist, updated_ms FROM song_metadata"
                        ).use { rs ->
                            while (rs.next()) {
                                val num = rs.getInt("song_number")
                                val entry = DesktopSongMetadata(
                                    songNumber = num,
                                    isFavorite = rs.getInt("is_favorite") != 0,
                                    playCount = rs.getInt("play_count").coerceAtLeast(0),
                                    lastPlayedAtMs = rs.getLong("last_played_ms").coerceAtLeast(0L),
                                    isHidden = rs.getInt("is_hidden") != 0,
                                    customTitle = rs.getString("custom_title")?.takeIf { it.isNotBlank() },
                                    customArtist = rs.getString("custom_artist")?.takeIf { it.isNotBlank() },
                                    updatedAtMs = rs.getLong("updated_ms")
                                )
                                cache[num] = entry
                            }
                        }
                    }
                }
                changeVersion.incrementAndGet()
            } catch (e: Exception) {
                println("Warning: Could not reload song_hub.db: ${e.message}")
            }
        }
    }

    private fun upsert(entry: DesktopSongMetadata) {
        synchronized(lock) {
            cache[entry.songNumber] = entry
            changeVersion.incrementAndGet()
            try {
                dbFile.parentFile?.mkdirs()
                Class.forName("org.sqlite.JDBC")
                DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                    conn.prepareStatement(
                        """
                        INSERT INTO song_metadata (song_number, is_favorite, play_count, last_played_ms, is_hidden, custom_title, custom_artist, updated_ms)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT(song_number) DO UPDATE SET
                            is_favorite = excluded.is_favorite,
                            play_count = excluded.play_count,
                            last_played_ms = excluded.last_played_ms,
                            is_hidden = excluded.is_hidden,
                            custom_title = excluded.custom_title,
                            custom_artist = excluded.custom_artist,
                            updated_ms = excluded.updated_ms
                        """.trimIndent()
                    ).use { ps ->
                        ps.setInt(1, entry.songNumber)
                        ps.setInt(2, if (entry.isFavorite) 1 else 0)
                        ps.setInt(3, entry.playCount)
                        ps.setLong(4, entry.lastPlayedAtMs)
                        ps.setInt(5, if (entry.isHidden) 1 else 0)
                        if (entry.customTitle != null) ps.setString(6, entry.customTitle) else ps.setNull(6, java.sql.Types.VARCHAR)
                        if (entry.customArtist != null) ps.setString(7, entry.customArtist) else ps.setNull(7, java.sql.Types.VARCHAR)
                        ps.setLong(8, entry.updatedAtMs)
                        ps.executeUpdate()
                    }
                }
            } catch (e: Exception) {
                println("Warning: Could not persist song_hub.db metadata for #${entry.songNumber}: ${e.message}")
            }
        }
    }

    fun getMetadata(songNumber: Int): DesktopSongMetadata? = cache[songNumber]

    fun isFavorite(songNumber: Int): Boolean = cache[songNumber]?.isFavorite == true

    fun toggleFavorite(songNumber: Int): Boolean {
        val current = cache[songNumber] ?: DesktopSongMetadata(songNumber)
        val next = !current.isFavorite
        upsert(current.copy(isFavorite = next, updatedAtMs = System.currentTimeMillis()))
        return next
    }

    fun setFavorite(songNumber: Int, favorite: Boolean) {
        val current = cache[songNumber] ?: DesktopSongMetadata(songNumber)
        if (current.isFavorite != favorite) {
            upsert(current.copy(isFavorite = favorite, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun getFavoriteSongNumbers(): Set<Int> =
        cache.values.filter { it.isFavorite && !it.isHidden }.map { it.songNumber }.toSet()

    fun recordPlay(songNumber: Int, timestampMs: Long = System.currentTimeMillis()): Int {
        if (songNumber <= 0) return 0
        val current = cache[songNumber] ?: DesktopSongMetadata(songNumber)
        val nextCount = current.playCount + 1
        upsert(
            current.copy(
                playCount = nextCount,
                lastPlayedAtMs = timestampMs,
                updatedAtMs = timestampMs
            )
        )
        return nextCount
    }

    fun getPlayCount(songNumber: Int): Int = cache[songNumber]?.playCount ?: 0

    fun getLastPlayedMs(songNumber: Int): Long = cache[songNumber]?.lastPlayedAtMs ?: 0L

    fun getRecentlyPlayedSongNumbers(limit: Int = 100): List<Int> {
        return cache.values
            .filter { it.playCount > 0 && it.lastPlayedAtMs > 0L && !it.isHidden }
            .sortedWith(compareByDescending<DesktopSongMetadata> { it.lastPlayedAtMs }.thenByDescending { it.playCount })
            .take(limit.coerceAtLeast(1))
            .map { it.songNumber }
    }

    fun isHidden(songNumber: Int): Boolean = cache[songNumber]?.isHidden == true

    fun setHidden(songNumber: Int, hidden: Boolean) {
        val current = cache[songNumber] ?: DesktopSongMetadata(songNumber)
        upsert(current.copy(isHidden = hidden, updatedAtMs = System.currentTimeMillis()))
    }

    fun getHiddenSongNumbers(): Set<Int> =
        cache.values.filter { it.isHidden }.map { it.songNumber }.toSet()

    fun updateSongMetadata(songNumber: Int, customTitle: String?, customArtist: String?) {
        val current = cache[songNumber] ?: DesktopSongMetadata(songNumber)
        val cleanTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() }
        val cleanArtist = customArtist?.trim()?.takeIf { it.isNotEmpty() }
        upsert(
            current.copy(
                customTitle = cleanTitle,
                customArtist = cleanArtist,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun applyOverrides(song: DesktopSongItem): DesktopSongItem {
        val meta = cache[song.songNumber] ?: return song
        val resolvedTitle = meta.customTitle ?: song.title
        val resolvedArtist = meta.customArtist ?: song.artist
        return if (resolvedTitle == song.title && resolvedArtist == song.artist) {
            song
        } else {
            song.copy(title = resolvedTitle, artist = resolvedArtist)
        }
    }

    companion object {
        fun resolveDefaultDbFile(): File {
            val localAppData = System.getenv("LOCALAPPDATA")
            val baseDir = if (!localAppData.isNullOrBlank()) {
                File(localAppData, "BosSingKaraokePC")
            } else {
                val userHome = System.getProperty("user.home") ?: ""
                File(userHome, "Documents/BosSing")
            }
            if (!baseDir.exists()) {
                runCatching { baseDir.mkdirs() }
            }
            return File(baseDir, "song_hub.db")
        }
    }
}
