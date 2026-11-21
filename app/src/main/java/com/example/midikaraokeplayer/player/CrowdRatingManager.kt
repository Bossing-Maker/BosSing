package com.example.midikaraokeplayer.player

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages live crowd rating and audience voting for performances.
 *
 * Each song session resets votes. Connected smartphones via Web Remote
 * act as celebrity guest judges and submit ratings (1 to 5 stars).
 */
class CrowdRatingManager {

    // Maps guestKey (e.g. singerName or remote IP/sessionId) -> rating (1..5)
    private val ratings = ConcurrentHashMap<String, Int>()

    /**
     * Resets ratings for a new song or singer performance.
     */
    fun resetForNewSong() {
        ratings.clear()
    }

    /**
     * Submits a rating from a guest.
     * @param guestId Unique identifier of the guest (e.g. singer name or client identifier)
     * @param rating Rating from 1 to 5 stars
     * @return true if accepted, false if invalid rating
     */
    fun submitRating(guestId: String, rating: Int): Boolean {
        if (rating !in 1..5) return false
        val key = guestId.trim().ifBlank { "Guest_${ratings.size + 1}" }
        ratings[key] = rating
        return true
    }

    /**
     * Checks if a guest has already voted on the current song.
     */
    fun hasVoted(guestId: String): Boolean {
        val key = guestId.trim().ifBlank { return false }
        return ratings.containsKey(key)
    }

    /**
     * Returns total number of votes cast for current song.
     */
    val voteCount: Int
        get() = ratings.size

    /**
     * Returns average rating (0.0 to 5.0) rounded to 1 decimal place.
     */
    val averageRating: Float
        get() {
            if (ratings.isEmpty()) return 0f
            val avg = ratings.values.average()
            return String.format(Locale.US, "%.1f", avg).toFloatOrNull() ?: avg.toFloat()
        }

    /**
     * Human-readable label for the crowd rating.
     */
    val audiencePraiseLabel: String
        get() = when {
            ratings.isEmpty() -> ""
            averageRating >= 4.7f -> "🌟 Crowd Legend!"
            averageRating >= 4.0f -> "🔥 Crowd Favorite!"
            averageRating >= 3.0f -> "👏 Audience Approved!"
            else -> "👍 Nice Try!"
        }
}
