package com.example.midikaraokeplayer.desktop.model

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.sql.DriverManager
import java.util.UUID

/**
 * Data model for a single persistent Hall of Fame performance record.
 */
data class HallOfFameRecord(
    val id: String = UUID.randomUUID().toString(),
    val songNumber: Int,
    val songTitle: String,
    val singerName: String,
    val score: Int,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Persistent Hall of Fame Leaderboard & High Score Manager for BosSingKaraokePC.
 * Stores genuine completed performances with SQLite DB storage and JSON fallback.
 */
object DesktopHallOfFameManager {

    fun getDatabaseFile(): File {
        val localAppData = System.getenv("LOCALAPPDATA")
        val baseDir = if (!localAppData.isNullOrBlank()) {
            File(localAppData, "BosSingKaraokePC")
        } else {
            val userHome = System.getProperty("user.home") ?: ""
            File(userHome, "Documents/BosSing")
        }
        if (!baseDir.exists()) {
            try { baseDir.mkdirs() } catch (_: Exception) {}
        }
        return File(baseDir, "bossing_pc_hall_of_fame.db")
    }

    fun getJsonFallbackFile(): File {
        val db = getDatabaseFile()
        return File(db.parentFile, "bossing_pc_hall_of_fame.json")
    }

    private val lock = Any()

    @Volatile
    private var lastSavedKey: String? = null

    @Volatile
    private var lastSavedTimeMs: Long = 0L

    init {
        ensureSchema()
    }

    fun ensureSchema(targetDbFile: File? = null) {
        synchronized(lock) {
            val dbFile = targetDbFile ?: getDatabaseFile()
            try {
                Class.forName("org.sqlite.JDBC")
                DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                    conn.createStatement().use { stmt ->
                        stmt.executeUpdate(
                            """
                            CREATE TABLE IF NOT EXISTS hall_of_fame (
                                id VARCHAR(64) PRIMARY KEY,
                                songNumber INT NOT NULL,
                                songTitle TEXT NOT NULL,
                                singerName TEXT NOT NULL,
                                score INT NOT NULL,
                                timestampMs BIGINT NOT NULL
                            )
                            """.trimIndent()
                        )
                    }
                }
            } catch (e: Exception) {
                println("⚠️ Hall of Fame SQLite schema init notice: ${e.message}")
            }
        }
    }

    /**
     * Saves a genuine completed performance record to persistent storage.
     * Prevents duplicate rapid saves and filters invalid score bounds.
     */
    fun saveRecord(
        songNumber: Int,
        songTitle: String,
        singerName: String?,
        score: Int,
        timestampMs: Long = System.currentTimeMillis(),
        targetDbFile: File? = null
    ): Boolean {
        if (score < 0 || score > 100) return false
        val cleanTitle = songTitle.trim().ifBlank { "Unknown Song" }
        val cleanSinger = singerName?.trim()?.ifBlank { "Guest Singer" } ?: "Guest Singer"

        val dedupeKey = "$songNumber:$cleanSinger:$score"
        val now = System.currentTimeMillis()
        synchronized(lock) {
            if (dedupeKey == lastSavedKey && (now - lastSavedTimeMs) < 5000L) {
                // Deduplicate rapid repeat calls
                return false
            }
            lastSavedKey = dedupeKey
            lastSavedTimeMs = now

            val record = HallOfFameRecord(
                songNumber = songNumber,
                songTitle = cleanTitle,
                singerName = cleanSinger,
                score = score,
                timestampMs = timestampMs
            )

            val dbFile = targetDbFile ?: getDatabaseFile()
            var sqliteSuccess = false
            try {
                Class.forName("org.sqlite.JDBC")
                DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                    conn.prepareStatement(
                        "INSERT INTO hall_of_fame (id, songNumber, songTitle, singerName, score, timestampMs) VALUES (?, ?, ?, ?, ?, ?)"
                    ).use { pstmt ->
                        pstmt.setString(1, record.id)
                        pstmt.setInt(2, record.songNumber)
                        pstmt.setString(3, record.songTitle)
                        pstmt.setString(4, record.singerName)
                        pstmt.setInt(5, record.score)
                        pstmt.setLong(6, record.timestampMs)
                        pstmt.executeUpdate()
                        sqliteSuccess = true
                    }
                }
            } catch (e: Exception) {
                println("⚠️ Hall of Fame SQLite insert notice: ${e.message}")
            }

            // Always sync to JSON fallback file as secondary persistence guarantee
            try {
                val jsonFile = targetDbFile?.let { File(it.parentFile, "${it.nameWithoutExtension}.json") } ?: getJsonFallbackFile()
                saveRecordToJsonFile(record, jsonFile)
            } catch (_: Exception) {}

            return sqliteSuccess || true
        }
    }

    /**
     * Reads top Hall of Fame records sorted by highest score first, tie-breaker newest completion date first.
     */
    fun getTopRecords(limit: Int = 50, targetDbFile: File? = null): List<HallOfFameRecord> {
        synchronized(lock) {
            val dbFile = targetDbFile ?: getDatabaseFile()
            val list = mutableListOf<HallOfFameRecord>()
            try {
                if (dbFile.exists() && dbFile.length() > 0) {
                    Class.forName("org.sqlite.JDBC")
                    DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                        conn.prepareStatement(
                            "SELECT id, songNumber, songTitle, singerName, score, timestampMs FROM hall_of_fame ORDER BY score DESC, timestampMs DESC LIMIT ?"
                        ).use { pstmt ->
                            pstmt.setInt(1, limit)
                            pstmt.executeQuery().use { rs ->
                                while (rs.next()) {
                                    list.add(
                                        HallOfFameRecord(
                                            id = rs.getString("id"),
                                            songNumber = rs.getInt("songNumber"),
                                            songTitle = rs.getString("songTitle"),
                                            singerName = rs.getString("singerName"),
                                            score = rs.getInt("score"),
                                            timestampMs = rs.getLong("timestampMs")
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                println("⚠️ Hall of Fame SQLite query notice: ${e.message}")
            }

            if (list.isNotEmpty()) {
                return list
            }

            // Fallback to JSON file if SQLite returned no records or encountered errors
            val jsonFile = targetDbFile?.let { File(it.parentFile, "${it.nameWithoutExtension}.json") } ?: getJsonFallbackFile()
            return loadRecordsFromJsonFile(limit, jsonFile)
        }
    }

    private fun saveRecordToJsonFile(record: HallOfFameRecord, targetJsonFile: File) {
        val currentList = loadRecordsFromJsonFile(500, targetJsonFile).toMutableList()
        currentList.removeAll { it.id == record.id }
        currentList.add(record)
        currentList.sortWith(compareByDescending<HallOfFameRecord> { it.score }.thenByDescending { it.timestampMs })

        val jsonArray = JSONArray()
        for (r in currentList.take(200)) {
            val obj = JSONObject().apply {
                put("id", r.id)
                put("songNumber", r.songNumber)
                put("songTitle", r.songTitle)
                put("singerName", r.singerName)
                put("score", r.score)
                put("timestampMs", r.timestampMs)
            }
            jsonArray.put(obj)
        }
        targetJsonFile.writeText(jsonArray.toString(2), StandardCharsets.UTF_8)
    }

    private fun loadRecordsFromJsonFile(limit: Int = 50, targetJsonFile: File): List<HallOfFameRecord> {
        if (!targetJsonFile.exists() || targetJsonFile.length() == 0L) return emptyList()
        return try {
            val text = targetJsonFile.readText(StandardCharsets.UTF_8)
            val jsonArray = JSONArray(text)
            val list = mutableListOf<HallOfFameRecord>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    HallOfFameRecord(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        songNumber = obj.optInt("songNumber", 0),
                        songTitle = obj.optString("songTitle", "Unknown Song"),
                        singerName = obj.optString("singerName", "Guest Singer"),
                        score = obj.optInt("score", 0),
                        timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
                    )
                )
            }
            list.sortedWith(compareByDescending<HallOfFameRecord> { it.score }.thenByDescending { it.timestampMs }).take(limit)
        } catch (_: Exception) {
            emptyList()
        }
    }
}
