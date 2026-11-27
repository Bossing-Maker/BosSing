package com.example.midikaraokeplayer.desktop.model

/**
 * A single syllable or word within a lyric line with start timestamp and duration in milliseconds.
 */
data class DesktopLyricSyllable(
    val text: String,
    val startMs: Long,
    val durationMs: Long = 0L
)

/**
 * A single synchronized lyric line with timestamp in milliseconds, total duration,
 * and syllable breakdown for letter-by-letter / word-by-word sweeping animation.
 */
data class DesktopLyricLine(
    val timestampMs: Long,
    val text: String,
    val durationMs: Long = 0L,
    val syllables: List<DesktopLyricSyllable> = emptyList()
) {
    val endTimestampMs: Long get() = timestampMs + durationMs

    fun getSweepProgress(currentMs: Long): Float {
        if (currentMs <= timestampMs) return 0f
        if (currentMs >= endTimestampMs) return 1f
        if (syllables.isEmpty()) {
            val total = durationMs.coerceAtLeast(1L)
            return ((currentMs - timestampMs).toFloat() / total).coerceIn(0f, 1f)
        }

        val totalLength = text.length.coerceAtLeast(1)
        var cumulativeLength = 0f

        for (syl in syllables) {
            val sylEnd = syl.startMs + syl.durationMs
            val sylLen = syl.text.length.toFloat()

            if (currentMs < syl.startMs) {
                return (cumulativeLength / totalLength).coerceIn(0f, 1f)
            } else if (currentMs in syl.startMs..sylEnd) {
                val frac = if (syl.durationMs > 0) {
                    ((currentMs - syl.startMs).toFloat() / syl.durationMs).coerceIn(0f, 1f)
                } else 1f
                return ((cumulativeLength + (sylLen * frac)) / totalLength).coerceIn(0f, 1f)
            }
            cumulativeLength += sylLen
        }
        return 1f
    }
}

/**
 * A single melody note with MIDI note number (0-127), start timestamp, and duration in milliseconds.
 */
data class DesktopMelodyNote(
    val noteNumber: Int,
    val startMs: Long,
    val durationMs: Long = 0L
) {
    val endMs: Long get() = startMs + durationMs
}

/**
 * Complete collection of parsed lyric lines and vocal melody notes for a song.
 */
data class DesktopLyricsData(
    val lines: List<DesktopLyricLine> = emptyList(),
    val melodyNotes: List<DesktopMelodyNote> = emptyList(),
    val melodyChannel: Int = 0
) {
    val hasLyrics: Boolean get() = lines.isNotEmpty()
    val lineCount: Int get() = lines.size
    val hasMelody: Boolean get() = melodyNotes.isNotEmpty()

    fun getActiveMelodyNote(currentMs: Long): DesktopMelodyNote? {
        if (melodyNotes.isEmpty()) return null
        return melodyNotes.firstOrNull { currentMs in it.startMs..it.endMs }
            ?: melodyNotes.firstOrNull { currentMs in (it.startMs - 80L)..(it.endMs + 80L) }
    }

    fun getActiveAndNextLines(currentMs: Long): Pair<DesktopLyricLine?, DesktopLyricLine?> {
        if (lines.isEmpty()) return Pair(null, null)

        var activeIndex = -1
        for (i in lines.indices) {
            val line = lines[i]
            val effectiveEntryMs = if (i == 0) {
                line.timestampMs - 1500L
            } else {
                val prev = lines[i - 1]
                val prevCompletedMs = prev.endTimestampMs.coerceAtLeast(prev.timestampMs)
                (line.timestampMs - 1500L)
                    .coerceAtLeast(prevCompletedMs)
                    .coerceAtMost(line.timestampMs)
            }

            if (currentMs >= effectiveEntryMs) {
                activeIndex = i
            } else {
                break
            }
        }

        if (activeIndex >= 0) {
            val active = lines[activeIndex]
            val next = lines.getOrNull(activeIndex + 1)
            return Pair(active, next)
        }

        return Pair(null, lines.firstOrNull())
    }
}

/**
 * Result of a completed karaoke performance score evaluation.
 */
data class DesktopScoreResult(
    val score: Int,
    val title: String,
    val greeting: String,
    val trophyCount: Int,
    val soundFile: String
)
