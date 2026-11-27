package com.example.midikaraokeplayer.model

/**
 * Data structures and calculation logic for BosSing Singing Battle / Versus Mode (Duet Face-Off).
 */
data class BattleMatch(
    val singer1: String,
    val singer2: String,
    val score1: Int,
    val score2: Int,
    val votes1: Int,
    val votes2: Int,
    val winnerIndex: Int // 1 = Singer 1, 2 = Singer 2, 0 = Draw / Tie
) {
    val winnerName: String
        get() = when (winnerIndex) {
            1 -> singer1
            2 -> singer2
            else -> "DRAW"
        }

    val winnerScore: Int
        get() = when (winnerIndex) {
            1 -> score1
            2 -> score2
            else -> score1
        }

    val loserName: String
        get() = when (winnerIndex) {
            1 -> singer2
            2 -> singer1
            else -> "TIE"
        }
}

object BattleHelper {
    private val DELIMITERS = listOf(
        " vs ", " VS ", " Vs ", " ⚔️ ", " vs. ", " VS. ", " 🎤 ", " & ", " AND ", " and ", " + ",
        " - ", "-", " / ", "/", " v ", " V "
    )

    fun parseBattleSingers(raw: String?): Pair<String, String>? {
        if (raw.isNullOrBlank()) return null
        for (d in DELIMITERS) {
            if (raw.contains(d)) {
                val parts = raw.split(d, limit = 2)
                val s1 = parts[0].trim().removePrefix("🎤").removePrefix("⚔️").trim()
                val s2 = parts[1].trim().removePrefix("🎤").removePrefix("⚔️").trim()
                if (s1.isNotBlank() && s2.isNotBlank()) {
                    return Pair(s1, s2)
                }
            }
        }
        return null
    }

    fun computeLiveSingerScore(
        voicedFrames: Int,
        matchedFrames: Int,
        difficulty: ScoringDifficulty
    ): Int {
        if (voicedFrames <= 0) return 0
        val accuracy = (matchedFrames.toFloat() / voicedFrames).coerceIn(0f, 1f)
        val targetScore = (difficulty.baseScore + (accuracy * difficulty.maxBonus).toInt()).coerceIn(50, 100)
        // Responsive live bar climb (~25 active ticks = ~2.5s of singing to reach target live score)
        val rampProgress = (voicedFrames / 25f).coerceIn(0.20f, 1.0f)
        val rawScore = kotlin.math.ceil(targetScore * rampProgress).toInt()
        return rawScore.coerceIn(15, 100)
    }

    fun computeFinalSingerScore(
        voicedFrames: Int,
        matchedFrames: Int,
        difficulty: ScoringDifficulty
    ): Int {
        if (voicedFrames < 2) return 0
        val accuracy = (matchedFrames.toFloat() / voicedFrames).coerceIn(0f, 1f)
        return (difficulty.baseScore + (accuracy * difficulty.maxBonus).toInt()).coerceIn(50, 100)
    }

    fun calculateBattleMatch(
        singer1: String,
        singer2: String,
        baseScore: Int,
        votes1: Int,
        votes2: Int,
        score1Base: Int = baseScore,
        score2Base: Int = baseScore
    ): BattleMatch {
        val voteDiff = votes1 - votes2
        val bonus1 = when {
            voteDiff >= 5 -> 3
            voteDiff >= 2 -> 2
            voteDiff > 0 -> 1
            else -> 0
        }
        val bonus2 = when {
            voteDiff <= -5 -> 3
            voteDiff <= -2 -> 2
            voteDiff < 0 -> 1
            else -> 0
        }

        val s1 = (score1Base + bonus1).coerceIn(0, 100)
        val s2 = (score2Base + bonus2).coerceIn(0, 100)

        val winner = when {
            s1 > s2 -> 1
            s2 > s1 -> 2
            else -> 0
        }
        return BattleMatch(
            singer1 = singer1,
            singer2 = singer2,
            score1 = s1,
            score2 = s2,
            votes1 = votes1,
            votes2 = votes2,
            winnerIndex = winner
        )
    }
}
