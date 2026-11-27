package com.example.midikaraokeplayer.desktop.player

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages live crowd rating and audience voting for desktop karaoke performances.
 *
 * Each song session resets votes. Connected smartphones via Web Remote
 * act as guest judges and submit ratings (1 to 5 stars), deduplicated by clientId.
 */
class DesktopCrowdRatingManager {

    private val ratings = ConcurrentHashMap<String, Int>()

    fun resetForNewSong() {
        ratings.clear()
    }

    /**
     * Submits a rating from a guest/client.
     * @param clientId Unique identifier of the guest (clientId, singer name, or client IP)
     * @param rating Rating from 1 to 5 stars
     * @return true if accepted, false if rating is outside 1..5
     */
    fun submitRating(clientId: String, rating: Int): Boolean {
        if (rating !in 1..5) return false
        val key = clientId.trim().ifBlank { "guest_${ratings.size + 1}" }
        ratings[key] = rating
        return true
    }

    fun hasVoted(clientId: String): Boolean {
        val key = clientId.trim().ifBlank { return false }
        return ratings.containsKey(key)
    }

    fun getRatingForClient(clientId: String): Int? {
        val key = clientId.trim().ifBlank { return null }
        return ratings[key]
    }

    val voteCount: Int
        get() = ratings.size

    val averageRating: Float
        get() {
            if (ratings.isEmpty()) return 0f
            val avg = ratings.values.average()
            return String.format(Locale.US, "%.1f", avg).toFloatOrNull() ?: avg.toFloat()
        }

    /**
     * Clean ASCII praise label safe for both JavaFX and Swing stage rendering.
     */
    val audiencePraiseLabel: String
        get() = when {
            ratings.isEmpty() -> ""
            averageRating >= 4.7f -> "CROWD LEGEND!"
            averageRating >= 4.0f -> "CROWD FAVORITE!"
            averageRating >= 3.0f -> "AUDIENCE APPROVED!"
            else -> "NICE TRY!"
        }
}
