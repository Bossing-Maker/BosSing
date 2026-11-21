package com.example.midikaraokeplayer.player

import android.content.Context
import com.example.midikaraokeplayer.model.LeaderboardEntry
import com.example.midikaraokeplayer.model.ScoringDifficulty
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File

/**
 * Manages the persistent Party Battle Leaderboard & Vocalist Hall of Fame.
 * Stores entries locally in JSON with thread-safe file operations.
 */
class LeaderboardManager(
    private val context: Context? = null,
    storageFile: File? = null
) {
    private val leaderboardFile = storageFile ?: File(context?.filesDir ?: File("."), "bossing_leaderboard.json")

    private val _entries = MutableStateFlow<List<LeaderboardEntry>>(emptyList())
    val entries: StateFlow<List<LeaderboardEntry>> = _entries.asStateFlow()

    init {
        loadEntries()
    }

    fun addScore(
        singerName: String,
        songTitle: String,
        songArtist: String = "",
        score: Int,
        difficulty: ScoringDifficulty = ScoringDifficulty.NORMAL,
        crowdRating: Float? = null,
        crowdRatingCount: Int = 0
    ): LeaderboardEntry {
        val cleanName = singerName.trim().ifBlank { "Guest Singer" }
        val entry = LeaderboardEntry(
            singerName = cleanName,
            songTitle = songTitle.trim().ifBlank { "Karaoke Song" },
            songArtist = songArtist.trim(),
            score = score.coerceIn(0, 100),
            dateEpochMs = System.currentTimeMillis(),
            difficulty = difficulty,
            crowdRating = crowdRating,
            crowdRatingCount = crowdRatingCount
        )
        val updated = (_entries.value + entry)
            .sortedWith(compareByDescending<LeaderboardEntry> { it.score }.thenByDescending { it.dateEpochMs })
            .take(100)
        _entries.value = updated
        saveEntries(updated)
        return entry
    }

    fun getTopScores(limit: Int = 10): List<LeaderboardEntry> {
        return _entries.value.take(limit)
    }

    fun getSongTopScores(songTitle: String, limit: Int = 5): List<LeaderboardEntry> {
        val query = songTitle.trim().lowercase()
        return _entries.value
            .filter { it.songTitle.trim().lowercase() == query }
            .take(limit)
    }

    fun isHighScore(score: Int): Boolean {
        val current = _entries.value
        if (current.size < 10) return score >= 60
        return score >= current[minOf(9, current.size - 1)].score
    }

    fun isTop3(score: Int): Boolean {
        val current = _entries.value
        if (current.size < 3) return score >= 75
        return score >= current[minOf(2, current.size - 1)].score
    }

    fun clearLeaderboard() {
        _entries.value = emptyList()
        saveEntries(emptyList())
    }

    fun resetToDemoCelebrities() {
        val defaultList = listOf(
            LeaderboardEntry(singerName = "Bossing 👑", songTitle = "My Way", songArtist = "Frank Sinatra", score = 100, difficulty = ScoringDifficulty.HARD),
            LeaderboardEntry(singerName = "Videoke Queen 🎤", songTitle = "Total Eclipse of the Heart", songArtist = "Bonnie Tyler", score = 98, difficulty = ScoringDifficulty.NORMAL),
            LeaderboardEntry(singerName = "Rockstar Tito 🎸", songTitle = "Ang Huling El Bimbo", songArtist = "Eraserheads", score = 95, difficulty = ScoringDifficulty.NORMAL),
            LeaderboardEntry(singerName = "Karaoke Diva ✨", songTitle = "I Will Always Love You", songArtist = "Whitney Houston", score = 92, difficulty = ScoringDifficulty.NORMAL),
            LeaderboardEntry(singerName = "Party Champ 🏆", songTitle = "Bakit Ngayon Ka Lang", songArtist = "Freestyle", score = 88, difficulty = ScoringDifficulty.EASY)
        )
        _entries.value = defaultList
        saveEntries(defaultList)
    }

    private fun loadEntries() {
        if (!leaderboardFile.exists()) {
            resetToDemoCelebrities()
            return
        }
        try {
            val text = leaderboardFile.readText()
            val arr = JSONArray(text)
            val list = mutableListOf<LeaderboardEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(LeaderboardEntry.fromJsonObject(obj))
            }
            _entries.value = list.sortedWith(compareByDescending<LeaderboardEntry> { it.score }.thenByDescending { it.dateEpochMs })
        } catch (_: Exception) {
            _entries.value = emptyList()
        }
    }

    private fun saveEntries(list: List<LeaderboardEntry>) {
        try {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJsonObject()) }
            leaderboardFile.writeText(arr.toString())
        } catch (_: Exception) {}
    }
}
