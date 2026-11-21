package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.player.CrowdRatingManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CrowdRatingManagerTest {

    private lateinit var ratingManager: CrowdRatingManager

    @Before
    fun setUp() {
        ratingManager = CrowdRatingManager()
    }

    @Test
    fun testInitialState() {
        assertEquals(0, ratingManager.voteCount)
        assertEquals(0f, ratingManager.averageRating, 0.01f)
        assertEquals("", ratingManager.audiencePraiseLabel)
        assertFalse(ratingManager.hasVoted("Guest1"))
    }

    @Test
    fun testSubmitRatingsAndAverageCalculation() {
        assertTrue(ratingManager.submitRating("Guest1", 5))
        assertTrue(ratingManager.submitRating("Guest2", 4))
        assertTrue(ratingManager.hasVoted("Guest1"))
        assertTrue(ratingManager.hasVoted("Guest2"))
        assertFalse(ratingManager.hasVoted("Guest3"))

        assertEquals(2, ratingManager.voteCount)
        assertEquals(4.5f, ratingManager.averageRating, 0.05f)
        assertEquals("🔥 Crowd Favorite!", ratingManager.audiencePraiseLabel)

        // Invalid rating rejected
        assertFalse(ratingManager.submitRating("Guest3", 0))
        assertFalse(ratingManager.submitRating("Guest3", 6))
        assertEquals(2, ratingManager.voteCount)

        // Same guest voting again updates their vote (1 vote per guest)
        assertTrue(ratingManager.submitRating("Guest2", 5))
        assertEquals(2, ratingManager.voteCount)
        assertEquals(5.0f, ratingManager.averageRating, 0.01f)
        assertEquals("🌟 Crowd Legend!", ratingManager.audiencePraiseLabel)
    }

    @Test
    fun testResetForNewSong() {
        ratingManager.submitRating("Guest1", 5)
        assertEquals(1, ratingManager.voteCount)

        ratingManager.resetForNewSong()
        assertEquals(0, ratingManager.voteCount)
        assertEquals(0f, ratingManager.averageRating, 0.01f)
        assertFalse(ratingManager.hasVoted("Guest1"))
    }
}
