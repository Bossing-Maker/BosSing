package com.example.midikaraokeplayer.player

import com.example.midikaraokeplayer.model.LyricLine

/**
 * State of real-time Instrumental Break and Lead-in Countdown.
 *
 * @property isInstrumental True during musical interludes/solos where no singing is expected.
 * @property isCountingDown True during the final 3.2 seconds before singing begins.
 * @property countdownStep Active countdown number: 4, 3, 2, 1, or 0 (GO!). -1 if not counting down.
 * @property remainingUntilSingingMs Milliseconds remaining before the singing line starts.
 * @property nextLyricPreview Preview of the upcoming lyric line so singer can prepare.
 */
data class InstrumentalCountdownState(
    val isInstrumental: Boolean = false,
    val isCountingDown: Boolean = false,
    val countdownStep: Int = -1,
    val remainingUntilSingingMs: Long = 0L,
    val nextLyricPreview: String? = null,
    val upcomingLyricIndex: Int = -1
)

/**
 * Pure mathematical resolver for videoke-grade Instrumental Breaks and 4-3-2-1-GO Countdowns.
 * Separated for deterministic unit testing.
 */
object InstrumentalCountdownTimingHelper {

    const val MIN_INTERLUDE_GAP_MS = 5500L       // Minimum 5.5-second musical pause to trigger instrumental break
    const val COUNTDOWN_TOTAL_DURATION_MS = 3200L // 3.2 seconds lead-in (800ms per beat for 4, 3, 2, 1)
    const val GO_LINGER_MS = 600L                 // 600ms display for "GO!" as the first note hits

    /**
     * Resolves the active instrumental and countdown state for the given playback position.
     *
     * @param currentPositionMs Current playback position in milliseconds.
     * @param lines All synchronized lyric lines in the active song.
     * @param activeLyricIndex Current active lyric index (or -1 if before first lyric).
     * @param firstLyricStartMs Milliseconds when the very first lyric line starts.
     * @param isSongActive True if a song is currently playing.
     */
    fun resolve(
        currentPositionMs: Long,
        lines: List<LyricLine>,
        activeLyricIndex: Int,
        firstLyricStartMs: Long,
        isSongActive: Boolean
    ): InstrumentalCountdownState {
        if (!isSongActive || lines.isEmpty() || currentPositionMs < 0L) {
            return InstrumentalCountdownState()
        }

        // =========================================================================
        // CASE 1: Song Intro (Before First Lyric Starts)
        // =========================================================================
        if (firstLyricStartMs > 0L && currentPositionMs < (firstLyricStartMs + GO_LINGER_MS)) {
            val remaining = firstLyricStartMs - currentPositionMs

            // In final countdown window before song starts (3200ms down to 0ms, plus 600ms GO! linger)
            if (remaining in -GO_LINGER_MS..COUNTDOWN_TOTAL_DURATION_MS) {
                val step = calculateStep(remaining)
                return InstrumentalCountdownState(
                    isInstrumental = false,
                    isCountingDown = true,
                    countdownStep = step,
                    remainingUntilSingingMs = remaining.coerceAtLeast(0L),
                    nextLyricPreview = lines.firstOrNull()?.text,
                    upcomingLyricIndex = 0
                )
            }

            // Before countdown starts, but after intro begins (if intro is long > 5.5s)
            if (firstLyricStartMs >= MIN_INTERLUDE_GAP_MS && currentPositionMs >= 2000L) {
                return InstrumentalCountdownState(
                    isInstrumental = true,
                    isCountingDown = false,
                    countdownStep = -1,
                    remainingUntilSingingMs = remaining,
                    nextLyricPreview = lines.firstOrNull()?.text,
                    upcomingLyricIndex = 0
                )
            }

            return InstrumentalCountdownState()
        }

        // =========================================================================
        // CASE 2: Interludes / Guitar Solos Between Lyric Lines
        // =========================================================================
        val currIdx = activeLyricIndex.coerceIn(-1, lines.lastIndex)
        val currentLine = if (currIdx in 0..lines.lastIndex) lines[currIdx] else null

        // Determine next upcoming line
        val nextIdx = when {
            currIdx < 0 -> 0
            currIdx < lines.lastIndex -> currIdx + 1
            else -> -1
        }
        val nextLine = if (nextIdx in 0..lines.lastIndex) lines[nextIdx] else null

        if (nextLine != null) {
            val gapStart = currentLine?.endTimestampMs ?: (nextLine.timestampMs - MIN_INTERLUDE_GAP_MS)
            val gapEnd = nextLine.timestampMs
            val gapDuration = gapEnd - gapStart

            if (gapDuration >= MIN_INTERLUDE_GAP_MS) {
                val remaining = gapEnd - currentPositionMs

                // 2A. Lead-in Countdown (4, 3, 2, 1, GO!)
                if (remaining in -GO_LINGER_MS..COUNTDOWN_TOTAL_DURATION_MS) {
                    val step = calculateStep(remaining)
                    return InstrumentalCountdownState(
                        isInstrumental = false,
                        isCountingDown = true,
                        countdownStep = step,
                        remainingUntilSingingMs = remaining.coerceAtLeast(0L),
                        nextLyricPreview = nextLine.text,
                        upcomingLyricIndex = nextIdx
                    )
                }

                // 2B. Musical Solo Break (Before countdown begins)
                if (currentPositionMs >= (gapStart + 800L) && currentPositionMs <= (gapEnd - COUNTDOWN_TOTAL_DURATION_MS)) {
                    return InstrumentalCountdownState(
                        isInstrumental = true,
                        isCountingDown = false,
                        countdownStep = -1,
                        remainingUntilSingingMs = remaining,
                        nextLyricPreview = nextLine.text,
                        upcomingLyricIndex = nextIdx
                    )
                }
            }
        }

        // =========================================================================
        // CASE 3: Outro (After the very last lyric line has completed)
        // =========================================================================
        val lastLine = lines.lastOrNull()
        if (lastLine != null && currentPositionMs > (lastLine.endTimestampMs + 1200L)) {
            return InstrumentalCountdownState(
                isInstrumental = true,
                isCountingDown = false,
                countdownStep = -1,
                remainingUntilSingingMs = 0L,
                nextLyricPreview = null,
                upcomingLyricIndex = -1
            )
        }

        return InstrumentalCountdownState()
    }

    /**
     * Maps remaining milliseconds to countdown step (4, 3, 2, 1, or 0 for GO!).
     */
    fun calculateStep(remainingMs: Long): Int {
        return when {
            remainingMs > 2400L -> 4
            remainingMs > 1600L -> 3
            remainingMs > 800L -> 2
            remainingMs > 0L -> 1
            else -> 0 // 0 = GO! (active during the first 600ms of singing)
        }
    }
}
