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
        val nextSyl = syllables.getOrNull(index + 1)
        val nextStartMs = if (nextSyl != null && nextSyl.startMs > syl.startMs) nextSyl.startMs else null
        if (syl.durationMs > 0L) {
            val rawEnd = syl.startMs + syl.durationMs
            return if (nextStartMs != null) minOf(rawEnd, nextStartMs) else rawEnd
        }
        if (nextStartMs != null) {
            return nextStartMs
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

    @Transient
    private val maxMelodyNoteDurationMs: Long =
        melodyNotes.maxOfOrNull { it.durationMs.coerceAtLeast(0L) } ?: 0L

    @Transient
    private val isMelodySortedByStart: Boolean =
        melodyNotes.size <= 1 || (1 until melodyNotes.size).all { melodyNotes[it - 1].startMs <= melodyNotes[it].startMs }

    fun getActiveMelodyNote(currentMs: Long): DesktopMelodyNote? {
        if (melodyNotes.isEmpty()) return null
        if (!isMelodySortedByStart || melodyNotes.size <= 24) {
            return melodyNotes.firstOrNull { currentMs in it.startMs..it.endMs }
                ?: melodyNotes.firstOrNull { currentMs in (it.startMs - 80L)..(it.endMs + 80L) }
        }

        // Binary search upper bound where startMs <= currentMs + 80L
        var lo = 0
        var hi = melodyNotes.size
        val upperLimit = currentMs + 80L
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (melodyNotes[mid].startMs <= upperLimit) lo = mid + 1 else hi = mid
        }
        val minStartThreshold = currentMs - maxMelodyNoteDurationMs - 80L

        var exactMatch: DesktopMelodyNote? = null
        var toleranceMatch: DesktopMelodyNote? = null
        var idx = lo - 1
        while (idx >= 0) {
            val note = melodyNotes[idx]
            if (note.startMs < minStartThreshold) break
            if (currentMs in note.startMs..note.endMs) {
                exactMatch = note
            } else if (currentMs in (note.startMs - 80L)..(note.endMs + 80L)) {
                toleranceMatch = note
            }
            idx--
        }
        return exactMatch ?: toleranceMatch
    }

    /**
     * Returns the active melody note, or the nearest melody note within [maxGapMs]
     * for smooth visual centering and phrase continuity on the Live Pitch Ribbon.
     */
    fun getNearestMelodyNote(currentMs: Long, maxGapMs: Long = 500L): DesktopMelodyNote? {
        getActiveMelodyNote(currentMs)?.let { return it }
        if (melodyNotes.isEmpty() || maxGapMs <= 0L) return null

        var bestNote: DesktopMelodyNote? = null
        var bestDist = Long.MAX_VALUE
        for (note in melodyNotes) {
            val dist = when {
                currentMs < note.startMs -> note.startMs - currentMs
                currentMs > note.endMs -> currentMs - note.endMs
                else -> 0L
            }
            if (dist <= maxGapMs && dist < bestDist) {
                bestDist = dist
                bestNote = note
            }
        }
        return bestNote
    }

    fun getActiveAndNextLines(currentMs: Long): Pair<DesktopLyricLine?, DesktopLyricLine?> {
        if (lines.isEmpty()) return Pair(null, null)

        fun effectiveEntryMs(i: Int): Long {
            val line = lines[i]
            return if (i == 0) {
                line.timestampMs - 1500L
            } else {
                val prev = lines[i - 1]
                val prevCompletedMs = prev.endTimestampMs.coerceAtLeast(prev.timestampMs)
                (line.timestampMs - 1500L)
                    .coerceAtLeast(prevCompletedMs)
                    .coerceAtMost(line.timestampMs)
            }
        }

        // Binary search for the last line index whose effectiveEntryMs <= currentMs
        var lo = 0
        var hi = lines.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (effectiveEntryMs(mid) <= currentMs) {
                lo = mid + 1
            } else {
                hi = mid
            }
        }
        val activeIndex = lo - 1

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
