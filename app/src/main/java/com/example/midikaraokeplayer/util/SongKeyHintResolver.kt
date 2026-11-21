package com.example.midikaraokeplayer.util

import java.util.Locale

/**
 * Intelligent Vocal Key Transpose Hint Resolver.
 * Analyzes song artist & title metadata to suggest comfortable vocal key transpose settings:
 * - Female Artist: Male Singer Key -3 / Female Singer Key 0 (Original)
 * - Male Artist: Male Singer Key 0 (Original) / Female Singer Key +3
 */
object SongKeyHintResolver {

    data class KeyHintResult(
        val isFemaleOriginal: Boolean,
        val maleKeyHint: Int,
        val femaleKeyHint: Int,
        val maleHintText: String,
        val femaleHintText: String
    )

    private val FEMALE_ARTIST_KEYWORDS = setOf(
        "aegis", "whitney", "celine", "regine", "mariah", "taylor", "adele", "shania",
        "madonna", "olivia", "rihanna", "beyonce", "lady gaga", "katy", "ariana", "selena",
        "carpenters", "karen", "barbra", "chaka", "dionne", "janet", "britney", "chitra",
        "lea salonga", "sheryn", "sarah", "jessa", "jaya", "kyla", "zsa zsa", "sharon",
        "roselle", "clara", "francesca", "moira", "yeng", "kz", "morissette", "imelda"
    )

    fun resolveKeyHint(artist: String?, title: String?): KeyHintResult {
        val cleanArtist = (artist ?: "").lowercase(Locale.ROOT)
        val cleanTitle = (title ?: "").lowercase(Locale.ROOT)

        val isFemale = FEMALE_ARTIST_KEYWORDS.any { cleanArtist.contains(it) || cleanTitle.contains(it) }

        return if (isFemale) {
            KeyHintResult(
                isFemaleOriginal = true,
                maleKeyHint = -3,
                femaleKeyHint = 0,
                maleHintText = "👨 Male: Key -3",
                femaleHintText = "👩 Female: Key 0"
            )
        } else {
            KeyHintResult(
                isFemaleOriginal = false,
                maleKeyHint = 0,
                femaleKeyHint = 3,
                maleHintText = "👨 Male: Key 0",
                femaleHintText = "👩 Female: Key +3"
            )
        }
    }
}
