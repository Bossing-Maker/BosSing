package com.example.midikaraokeplayer.model

/**
 * A single syllable or word within a lyric line with its start timestamp and duration in milliseconds.
 */
data class LyricSyllable(
    val text: String,
    val startMs: Long,
    val durationMs: Long = 0L
)

/**
 * A single synchronized lyric line with its start timestamp in milliseconds, total duration,
 * and optional individual syllable breakdown for letter-by-letter karaoke timing.
 */
data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val durationMs: Long = 0L,
    val syllables: List<LyricSyllable> = emptyList()
) {
    val endTimestampMs: Long get() = timestampMs + durationMs
}

/**
 * Source of the loaded karaoke lyrics.
 */
enum class LyricsSource(val label: String) {
    EMBEDDED_MIDI("Embedded MIDI"),
    EXTERNAL_LRC("External .LRC"),
    NONE("No Lyrics")
}

/**
 * Container for all parsed lyrics lines and associated metadata.
 */
data class LyricsData(
    val lines: List<LyricLine> = emptyList(),
    val source: LyricsSource = LyricsSource.NONE,
    val title: String? = null,
    val artist: String? = null,
    val offsetMs: Long = 0L
) {
    val hasLyrics: Boolean get() = lines.isNotEmpty()
    val lineCount: Int get() = lines.size
}
