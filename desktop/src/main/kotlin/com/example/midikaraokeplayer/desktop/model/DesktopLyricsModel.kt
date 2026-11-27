package com.example.midikaraokeplayer.desktop.model

/**
 * A single syllable or word within a lyric line with start timestamp and duration in milliseconds.
 */
data class DesktopLyricSyllable(
    val text: String,
    val startMs: Long,
    val durationMs: Long = 0L
) {
    val endMs: Long get() = startMs + durationMs
}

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
    val endTimestampMs: Long
        get() = if (durationMs > 0L) {
            timestampMs + durationMs
        } else if (syllables.isNotEmpty()) {
            resolveSyllableEndMs(syllables.lastIndex).coerceAtLeast(timestampMs)
        } else {
            timestampMs + DEFAULT_FALLBACK_LINE_DURATION_MS
        }

    fun resolveSyllableEndMs(index: Int): Long {
        val syl = syllables.getOrNull(index) ?: return timestampMs
        if (syl.durationMs > 0L) {
            return syl.startMs + syl.durationMs
        }
        val nextSyl = syllables.getOrNull(index + 1)
        if (nextSyl != null && nextSyl.startMs > syl.startMs) {
            return nextSyl.startMs
        }
        if (durationMs > 0L) {
            val lineEnd = timestampMs + durationMs
            if (lineEnd > syl.startMs) return lineEnd
        }
        return syl.startMs + DEFAULT_FALLBACK_SYLLABLE_DURATION_MS
    }

    fun getWordCount(): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(WHITESPACE_REGEX).size
    }

    fun getSweepProgress(currentMs: Long): Float {
        val effectiveStartMs = if (syllables.isNotEmpty()) {
            minOf(timestampMs, syllables.first().startMs)
        } else {
            timestampMs
        }
        if (currentMs <= effectiveStartMs) return 0f
        val effectiveEndMs = endTimestampMs
        if (currentMs >= effectiveEndMs) return 1f

        if (syllables.isEmpty()) {
            val total = (effectiveEndMs - timestampMs).coerceAtLeast(1L)
            return ((currentMs - timestampMs).toFloat() / total).coerceIn(0f, 1f)
        }

        val syllableCharSum = syllables.sumOf { it.text.length }
        val totalLength = (if (syllableCharSum > 0) syllableCharSum else text.length).coerceAtLeast(1)
        var cumulativeLength = 0f

        for (i in syllables.indices) {
            val syl = syllables[i]
            val sylEnd = resolveSyllableEndMs(i)
            val sylDur = (sylEnd - syl.startMs).coerceAtLeast(1L)
            val sylLen = syl.text.length.toFloat()

            if (currentMs < syl.startMs) {
                return (cumulativeLength / totalLength).coerceIn(0f, 1f)
            } else if (currentMs <= sylEnd) {
                val frac = ((currentMs - syl.startMs).toFloat() / sylDur).coerceIn(0f, 1f)
                return ((cumulativeLength + (sylLen * frac)) / totalLength).coerceIn(0f, 1f)
            }
            cumulativeLength += sylLen
        }
        return 1f
    }

    companion object {
        const val DEFAULT_FALLBACK_SYLLABLE_DURATION_MS = 400L
        const val DEFAULT_FALLBACK_LINE_DURATION_MS = 2000L
        const val TARGET_MAX_WORDS_PER_LINE = 5
        private val WHITESPACE_REGEX = Regex("\\s+")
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
 * Origin of synchronized karaoke lyrics.
 */
enum class DesktopLyricsSource {
    NONE,
    EMBEDDED_MIDI,
    EXTERNAL_LRC
}

/**
 * Complete collection of parsed lyric lines and vocal melody notes for a song.
 */
data class DesktopLyricsData(
    val lines: List<DesktopLyricLine> = emptyList(),
    val melodyNotes: List<DesktopMelodyNote> = emptyList(),
    val melodyChannel: Int = 0,
    val source: DesktopLyricsSource = DesktopLyricsSource.NONE,
    val title: String? = null,
    val artist: String? = null,
    val offsetMs: Long = 0L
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
    val soundFile: String,
    val battleMatch: DesktopBattleMatch? = null,
    val dareEvaluation: DesktopDareEvaluation? = null
)
