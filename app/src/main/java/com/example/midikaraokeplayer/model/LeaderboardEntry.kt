package com.example.midikaraokeplayer.model

import org.json.JSONObject
import java.util.UUID

/**
 * Represents a single score record in the BosSing Party Battle Leaderboard & Hall of Fame.
 */
data class LeaderboardEntry(
    val id: String = UUID.randomUUID().toString(),
    val singerName: String,
    val songTitle: String,
    val songArtist: String = "",
    val score: Int,
    val dateEpochMs: Long = System.currentTimeMillis(),
    val difficulty: ScoringDifficulty = ScoringDifficulty.NORMAL,
    val crowdRating: Float? = null,
    val crowdRatingCount: Int = 0
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("singerName", singerName)
        put("songTitle", songTitle)
        put("songArtist", songArtist)
        put("score", score)
        put("dateEpochMs", dateEpochMs)
        put("difficulty", difficulty.name)
        if (crowdRating != null) put("crowdRating", crowdRating.toDouble())
        put("crowdRatingCount", crowdRatingCount)
    }

    companion object {
        fun fromJsonObject(obj: JSONObject): LeaderboardEntry {
            val diffStr = obj.optString("difficulty", ScoringDifficulty.NORMAL.name)
            val difficulty = runCatching { ScoringDifficulty.valueOf(diffStr) }.getOrDefault(ScoringDifficulty.NORMAL)
            val crowdRating = if (obj.has("crowdRating")) obj.optDouble("crowdRating").toFloat() else null
            val crowdRatingCount = obj.optInt("crowdRatingCount", 0)
            return LeaderboardEntry(
                id = obj.optString("id", UUID.randomUUID().toString()),
                singerName = obj.optString("singerName", "Guest Singer"),
                songTitle = obj.optString("songTitle", "Karaoke Song"),
                songArtist = obj.optString("songArtist", ""),
                score = obj.optInt("score", 0),
                dateEpochMs = obj.optLong("dateEpochMs", System.currentTimeMillis()),
                difficulty = difficulty,
                crowdRating = crowdRating,
                crowdRatingCount = crowdRatingCount
            )
        }
    }
}
