package com.example.midikaraokeplayer.library

/**
 * Clean parser for karaoke song filenames.
 *
 * Extracts:
 * - Song Number (e.g. `79049` from `"079049 - The Lazy Song - Bruno Mars.mid"`)
 * - Clean Title (without file extensions, underscores, or URL encoding like `%20`)
 * - Clean Artist
 *
 * Supported Filename Patterns:
 * 1. `079049 - The Lazy Song - Bruno Mars.mid` -> Number: 79049, Title: "The Lazy Song", Artist: "Bruno Mars"
 * 2. `000119 - Jingle Bells - Christmas Song.mid` -> Number: 119, Title: "Jingle Bells", Artist: "Christmas Song"
 * 3. `000119 - Jingle Bells.mid` -> Number: 119, Title: "Jingle Bells", Artist: "Unknown Artist"
 * 4. `Bruno Mars - The Lazy Song.mid` -> Number: null, Title: "The Lazy Song", Artist: "Bruno Mars"
 * 5. `079049 The Lazy Song.mid` -> Number: 79049, Title: "The Lazy Song", Artist: "Unknown Artist"
 * 6. `The Lazy Song.mid` -> Number: null, Title: "The Lazy Song", Artist: "Unknown Artist"
 */
object SongNameParser {

    private val LEADING_NUMBER_REGEX = Regex("""^(\d{3,6})\s+(.*)$""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    data class ParsedSongInfo(
        val songNumber: Int?,
        val title: String,
        val artist: String
    )

    fun parse(fileName: String): ParsedSongInfo {
        // Remove extension and normalize separators
        val baseName = fileName.substringBeforeLast('.')
            .replace('_', ' ')
            .replace("%20", " ")
            .trim()

        val parts = baseName.split(" - ")

        return when {
            // Pattern 1: [Number] - [Title] - [Artist]
            parts.size >= 3 -> {
                val num = parts[0].trim().toIntOrNull()
                val title = cleanString(parts[1])
                val artist = cleanString(parts[2])
                ParsedSongInfo(num, title, artist)
            }

            // Pattern 2 or 4: [Number/Artist] - [Title]
            parts.size == 2 -> {
                val num = parts[0].trim().toIntOrNull()
                if (num != null) {
                    val title = cleanString(parts[1])
                    ParsedSongInfo(num, title, "Unknown Artist")
                } else {
                    val artist = cleanString(parts[0])
                    val title = cleanString(parts[1])
                    ParsedSongInfo(null, title, artist)
                }
            }

            // Pattern 5: "079049 Title Here"
            else -> {
                val match = LEADING_NUMBER_REGEX.find(baseName)
                if (match != null) {
                    val num = match.groupValues[1].toIntOrNull()
                    val title = cleanString(match.groupValues[2])
                    ParsedSongInfo(num, title, "Unknown Artist")
                } else {
                    ParsedSongInfo(null, cleanString(baseName), "Unknown Artist")
                }
            }
        }
    }

    /**
     * Cleans whitespace, trailing dashes, parentheses artifacts, and special characters.
     */
    private fun cleanString(input: String): String {
        return input
            .replace(WHITESPACE_REGEX, " ")
            .trim(' ', '-', '.', '_')
            .ifEmpty { "Unknown" }
    }
}
