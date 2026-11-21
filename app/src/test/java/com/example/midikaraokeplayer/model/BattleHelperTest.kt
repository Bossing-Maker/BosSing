package com.example.midikaraokeplayer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BattleHelperTest {

    @Test
    fun testParseBattleSingers_standardVs() {
        val result = BattleHelper.parseBattleSingers("Juan vs Pedro")
        assertNotNull(result)
        assertEquals("Juan", result?.first)
        assertEquals("Pedro", result?.second)
    }

    @Test
    fun testParseBattleSingers_uppercaseVS() {
        val result = BattleHelper.parseBattleSingers("Maria VS Clara")
        assertNotNull(result)
        assertEquals("Maria", result?.first)
        assertEquals("Clara", result?.second)
    }

    @Test
    fun testParseBattleSingers_withEmojiPrefixAndSwords() {
        val result = BattleHelper.parseBattleSingers("🎤 Gary ⚔️ Martin")
        assertNotNull(result)
        assertEquals("Gary", result?.first)
        assertEquals("Martin", result?.second)
    }

    @Test
    fun testParseBattleSingers_regularSingleSinger_returnsNull() {
        val result = BattleHelper.parseBattleSingers("Juan dela Cruz")
        assertNull(result)
    }

    @Test
    fun testParseBattleSingers_emptyOrNull_returnsNull() {
        assertNull(BattleHelper.parseBattleSingers(null))
        assertNull(BattleHelper.parseBattleSingers("   "))
    }

    @Test
    fun testCalculateBattleMatch_tieVotes() {
        val match = BattleHelper.calculateBattleMatch(
            singer1 = "Gary",
            singer2 = "Martin",
            baseScore = 88,
            votes1 = 5,
            votes2 = 5
        )
        assertEquals(88, match.score1)
        assertEquals(88, match.score2)
        assertEquals(0, match.winnerIndex)
        assertEquals("DRAW", match.winnerName)
    }

    @Test
    fun testCalculateBattleMatch_singer1CrowdBonus() {
        val match = BattleHelper.calculateBattleMatch(
            singer1 = "Gary",
            singer2 = "Martin",
            baseScore = 88,
            votes1 = 10,
            votes2 = 2
        )
        // 10 - 2 = 8 (>= 5 -> +3 bonus)
        assertEquals(91, match.score1)
        assertEquals(88, match.score2)
        assertEquals(1, match.winnerIndex)
        assertEquals("Gary", match.winnerName)
        assertEquals("Martin", match.loserName)
        assertEquals(91, match.winnerScore)
    }

    @Test
    fun testCalculateBattleMatch_singer2CrowdBonus() {
        val match = BattleHelper.calculateBattleMatch(
            singer1 = "Gary",
            singer2 = "Martin",
            baseScore = 90,
            votes1 = 3,
            votes2 = 6
        )
        // 3 - 6 = -3 (<= -2 -> +2 bonus for singer 2)
        assertEquals(90, match.score1)
        assertEquals(92, match.score2)
        assertEquals(2, match.winnerIndex)
        assertEquals("Martin", match.winnerName)
        assertEquals("Gary", match.loserName)
        assertEquals(92, match.winnerScore)
    }
}
