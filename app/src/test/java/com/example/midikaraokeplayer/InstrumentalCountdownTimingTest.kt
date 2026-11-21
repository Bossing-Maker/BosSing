package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.player.InstrumentalCountdownTimingHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstrumentalCountdownTimingTest {

    private val sampleLines = listOf(
        LyricLine(timestampMs = 10000L, text = "Line 1 - Hello World", durationMs = 3000L),
        LyricLine(timestampMs = 25000L, text = "Line 2 - After Long Guitar Solo", durationMs = 4000L),
        LyricLine(timestampMs = 31000L, text = "Line 3 - Final Line", durationMs = 2000L)
    )

    @Test
    fun testSongIntroBeforeCountdownIsInstrumental() {
        val state = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 4000L,
            lines = sampleLines,
            activeLyricIndex = -1,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertTrue("Intro before 3.2s countdown should be instrumental", state.isInstrumental)
        assertFalse("Should not be counting down yet", state.isCountingDown)
        assertEquals("Line 1 - Hello World", state.nextLyricPreview)
    }

    @Test
    fun testSongIntroCountdownSteps() {
        // First lyric at 10000L
        // Step 4: remaining 2500ms (pos = 7500L)
        val stateStep4 = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 7500L,
            lines = sampleLines,
            activeLyricIndex = -1,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertTrue(stateStep4.isCountingDown)
        assertEquals(4, stateStep4.countdownStep)
        assertEquals(0, stateStep4.upcomingLyricIndex)

        // Step 3: remaining 2000ms (pos = 8000L)
        val stateStep3 = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 8000L,
            lines = sampleLines,
            activeLyricIndex = -1,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertTrue(stateStep3.isCountingDown)
        assertEquals(3, stateStep3.countdownStep)

        // Step 2: remaining 1200ms (pos = 8800L)
        val stateStep2 = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 8800L,
            lines = sampleLines,
            activeLyricIndex = -1,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertTrue(stateStep2.isCountingDown)
        assertEquals(2, stateStep2.countdownStep)

        // Step 1: remaining 400ms (pos = 9600L)
        val stateStep1 = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 9600L,
            lines = sampleLines,
            activeLyricIndex = -1,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertTrue(stateStep1.isCountingDown)
        assertEquals(1, stateStep1.countdownStep)

        // Step 0 (GO!): remaining -200ms (pos = 10200L, during first 600ms of singing)
        val stateStep0 = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 10200L,
            lines = sampleLines,
            activeLyricIndex = 0,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertTrue(stateStep0.isCountingDown)
        assertEquals(0, stateStep0.countdownStep)
    }

    @Test
    fun testGuitarSoloInterludeIsInstrumental() {
        // Line 1 ends at 13000L (10000 + 3000). Line 2 starts at 25000L.
        // Gap = 12000L (12 seconds guitar solo!)
        // At pos = 18000L (5 seconds into guitar solo):
        val state = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 18000L,
            lines = sampleLines,
            activeLyricIndex = 0,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertTrue("Interlude between lines should be instrumental", state.isInstrumental)
        assertFalse("Should not be counting down in middle of solo", state.isCountingDown)
        assertEquals("Line 2 - After Long Guitar Solo", state.nextLyricPreview)
    }

    @Test
    fun testInterludeCountdownLeadingIntoNextLyric() {
        // Line 2 starts at 25000L. Countdown window: 21800L to 25600L.
        // At pos = 23000L (remaining = 2000ms -> Step 3):
        val state = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 23000L,
            lines = sampleLines,
            activeLyricIndex = 0,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertTrue("Should be counting down before line 2", state.isCountingDown)
        assertFalse("isInstrumental becomes false during countdown", state.isInstrumental)
        assertEquals(1, state.upcomingLyricIndex)
        assertEquals(3, state.countdownStep)
    }

    @Test
    fun testShortGapDoesNotTriggerInstrumentalOrCountdown() {
        // Line 2 ends at 29000L (25000 + 4000). Line 3 starts at 31000L.
        // Gap = 2000L (2.0s - normal pause between verses, not a solo).
        val state = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 30000L,
            lines = sampleLines,
            activeLyricIndex = 1,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertFalse("Short 2s gap should not trigger instrumental break", state.isInstrumental)
        assertFalse("Short 2s gap should not trigger separate countdown", state.isCountingDown)
    }

    @Test
    fun testOutroIsInstrumental() {
        // Line 3 ends at 33000L (31000 + 2000).
        // At pos = 36000L:
        val state = InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = 36000L,
            lines = sampleLines,
            activeLyricIndex = 2,
            firstLyricStartMs = 10000L,
            isSongActive = true
        )
        assertTrue("Outro after last line should be instrumental", state.isInstrumental)
        assertFalse(state.isCountingDown)
    }
}
