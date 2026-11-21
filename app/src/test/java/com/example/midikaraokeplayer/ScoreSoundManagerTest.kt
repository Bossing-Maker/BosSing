package com.example.midikaraokeplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreSoundManagerTest {

    @Test
    fun testScoreThresholdLogic() {
        fun mapScoreToFile(score: Int): String {
            return when {
                score >= 100 -> "score_100.mp3"
                score in 91..99 -> "score_91_99.mp3"
                score in 81..90 -> "score_81_90.mp3"
                score in 75..80 -> "score_75_80.mp3"
                else -> "score_00_74.mp3"
            }
        }

        // Perfect score (100) -> score_100.mp3
        assertEquals("score_100.mp3", mapScoreToFile(100))

        // Super Singer (91 - 99) -> score_91_99.mp3
        assertEquals("score_91_99.mp3", mapScoreToFile(99))
        assertEquals("score_91_99.mp3", mapScoreToFile(95))
        assertEquals("score_91_99.mp3", mapScoreToFile(91))

        // Good Singer (81 - 90) -> score_81_90.mp3
        assertEquals("score_81_90.mp3", mapScoreToFile(90))
        assertEquals("score_81_90.mp3", mapScoreToFile(85))
        assertEquals("score_81_90.mp3", mapScoreToFile(81))

        // Nice Try (75 - 80) -> score_75_80.mp3
        assertEquals("score_75_80.mp3", mapScoreToFile(80))
        assertEquals("score_75_80.mp3", mapScoreToFile(77))
        assertEquals("score_75_80.mp3", mapScoreToFile(75))

        // Practice Pa More (0 - 74 / Early stop 00) -> score_00_74.mp3
        assertEquals("score_00_74.mp3", mapScoreToFile(74))
        assertEquals("score_00_74.mp3", mapScoreToFile(60))
        assertEquals("score_00_74.mp3", mapScoreToFile(50))
        assertEquals("score_00_74.mp3", mapScoreToFile(0))
    }

    @Test
    fun testScoreGradeMetadata() {
        fun getGradeTitle(score: Int): String {
            return when {
                score >= 100 -> "PERFECT SCORE!"
                score in 91..99 -> "SUPER SINGER!"
                score in 81..90 -> "GOOD SINGER!"
                score in 75..80 -> "NICE TRY!"
                else -> "PRACTICE PA MORE!"
            }
        }

        assertEquals("PERFECT SCORE!", getGradeTitle(100))
        assertEquals("SUPER SINGER!", getGradeTitle(99))
        assertEquals("SUPER SINGER!", getGradeTitle(95))
        assertEquals("GOOD SINGER!", getGradeTitle(85))
        assertEquals("NICE TRY!", getGradeTitle(78))
        assertEquals("PRACTICE PA MORE!", getGradeTitle(55))
        assertEquals("PRACTICE PA MORE!", getGradeTitle(0))
    }

    @Test
    fun testScoringDifficultyParameters() {
        assertEquals(2.0f, com.example.midikaraokeplayer.model.ScoringDifficulty.EASY.pitchToleranceSemitones, 0.001f)
        assertEquals(75, com.example.midikaraokeplayer.model.ScoringDifficulty.EASY.baseScore)
        assertEquals(25, com.example.midikaraokeplayer.model.ScoringDifficulty.EASY.maxBonus)

        assertEquals(1.50f, com.example.midikaraokeplayer.model.ScoringDifficulty.NORMAL.pitchToleranceSemitones, 0.001f)
        assertEquals(70, com.example.midikaraokeplayer.model.ScoringDifficulty.NORMAL.baseScore)
        assertEquals(30, com.example.midikaraokeplayer.model.ScoringDifficulty.NORMAL.maxBonus)

        assertEquals(0.65f, com.example.midikaraokeplayer.model.ScoringDifficulty.HARD.pitchToleranceSemitones, 0.001f)
        assertEquals(40, com.example.midikaraokeplayer.model.ScoringDifficulty.HARD.baseScore)
        assertEquals(60, com.example.midikaraokeplayer.model.ScoringDifficulty.HARD.maxBonus)

        assertEquals(com.example.midikaraokeplayer.model.ScoringDifficulty.EASY, com.example.midikaraokeplayer.model.ScoringDifficulty.fromName("EASY"))
        assertEquals(com.example.midikaraokeplayer.model.ScoringDifficulty.NORMAL, com.example.midikaraokeplayer.model.ScoringDifficulty.fromName("normal"))
        assertEquals(com.example.midikaraokeplayer.model.ScoringDifficulty.HARD, com.example.midikaraokeplayer.model.ScoringDifficulty.fromName("HARD"))
        assertEquals(com.example.midikaraokeplayer.model.ScoringDifficulty.NORMAL, com.example.midikaraokeplayer.model.ScoringDifficulty.fromName("unknown"))
    }
}
