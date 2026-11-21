package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.model.LeaderboardEntry
import com.example.midikaraokeplayer.model.ScoringDifficulty
import com.example.midikaraokeplayer.player.LeaderboardManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class LeaderboardManagerTest {

    private lateinit var tempFile: File
    private lateinit var manager: LeaderboardManager

    @Before
    fun setUp() {
        tempFile = File.createTempFile("leaderboard_test", ".json")
        tempFile.delete()
        manager = LeaderboardManager(storageFile = tempFile)
    }

    @Test
    fun testDefaultDemoCelebritiesLoadedWhenEmpty() {
        val top = manager.getTopScores()
        assertTrue(top.isNotEmpty())
        assertEquals("Bossing 👑", top[0].singerName)
        assertEquals(100, top[0].score)
    }

    @Test
    fun testAddScoreAndSorting() {
        manager.clearLeaderboard()
        assertEquals(0, manager.getTopScores().size)

        manager.addScore(
            singerName = "Singer B",
            songTitle = "Song 1",
            score = 85,
            difficulty = ScoringDifficulty.NORMAL
        )
        manager.addScore(
            singerName = "Singer A",
            songTitle = "Song 2",
            score = 99,
            difficulty = ScoringDifficulty.HARD
        )
        manager.addScore(
            singerName = "Singer C",
            songTitle = "Song 3",
            score = 92,
            difficulty = ScoringDifficulty.NORMAL
        )

        val top = manager.getTopScores()
        assertEquals(3, top.size)
        assertEquals("Singer A", top[0].singerName)
        assertEquals(99, top[0].score)
        assertEquals("Singer C", top[1].singerName)
        assertEquals(92, top[1].score)
        assertEquals("Singer B", top[2].singerName)
        assertEquals(85, top[2].score)
    }

    @Test
    fun testSongSpecificTopScores() {
        manager.clearLeaderboard()
        manager.addScore("Singer 1", "My Way", "Frank Sinatra", 95)
        manager.addScore("Singer 2", "Yesterday", "The Beatles", 92)
        manager.addScore("Singer 3", "My Way", "Frank Sinatra", 98)

        val myWayScores = manager.getSongTopScores("My Way")
        assertEquals(2, myWayScores.size)
        assertEquals("Singer 3", myWayScores[0].singerName)
        assertEquals(98, myWayScores[0].score)
        assertEquals("Singer 1", myWayScores[1].singerName)
        assertEquals(95, myWayScores[1].score)
    }

    @Test
    fun testPersistence() {
        manager.clearLeaderboard()
        manager.addScore("Persistent Singer", "Awesome Song", "Great Artist", 96)

        // Create new instance pointing to same file
        val manager2 = LeaderboardManager(storageFile = tempFile)
        val scores = manager2.getTopScores()
        assertEquals(1, scores.size)
        assertEquals("Persistent Singer", scores[0].singerName)
        assertEquals("Awesome Song", scores[0].songTitle)
        assertEquals(96, scores[0].score)
    }

    @Test
    fun testHighScoreAndTop3Check() {
        manager.clearLeaderboard()
        manager.addScore("Singer 1", "Song 1", "", 95)
        manager.addScore("Singer 2", "Song 2", "", 90)
        manager.addScore("Singer 3", "Song 3", "", 85)

        assertTrue(manager.isTop3(92))
        assertTrue(manager.isTop3(85))
        assertFalse(manager.isTop3(80))

        assertTrue(manager.isHighScore(70))
    }
}
