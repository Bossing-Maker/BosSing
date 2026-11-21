package com.example.midikaraokeplayer.model

/**
 * Difficulty level for the BosSing Karaoke Scoring System.
 *
 * @property displayName User-friendly label.
 * @property pitchToleranceSemitones Tolerance window in semitones for singing note matching.
 * @property baseScore Base minimum score when user sings actively with mic.
 * @property maxBonus Maximum bonus points awarded based on vocal pitch accuracy.
 * @property description Short explanation of this difficulty mode.
 */
enum class ScoringDifficulty(
    val displayName: String,
    val pitchToleranceSemitones: Float,
    val baseScore: Int,
    val maxBonus: Int,
    val description: String
) {
    EASY(
        displayName = "Easy",
        pitchToleranceSemitones = 2.0f,
        baseScore = 75,
        maxBonus = 25,
        description = "Forgiving pitch window • Great for parties & kids"
    ),
    NORMAL(
        displayName = "Normal",
        pitchToleranceSemitones = 1.50f,
        baseScore = 70,
        maxBonus = 30,
        description = "Standard arcade accuracy • Balanced scoring"
    ),
    HARD(
        displayName = "Hard",
        pitchToleranceSemitones = 0.65f,
        baseScore = 40,
        maxBonus = 60,
        description = "Strict studio pitch & timing • Pro singing contest"
    );

    companion object {
        fun fromName(name: String?): ScoringDifficulty {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NORMAL
        }
    }
}
