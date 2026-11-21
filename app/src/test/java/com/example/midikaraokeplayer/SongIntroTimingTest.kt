package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.ui.component.SongIntroTimingHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for SongIntroTimingHelper.
 * Verifies that the song title & artist intro splash accurately displays
 * and fades out with proper timing before lyrics begin.
 */
class SongIntroTimingTest {

    @Test
    fun testStandardIntroTiming() {
        // First lyric starts at 8,000ms (8 seconds)
        // Stays on screen until 3 seconds before singing: 8000 - 3000 = 5000ms
        val cutoff = SongIntroTimingHelper.calculateCutoffMs(8000L)
        assertEquals(5000L, cutoff)

        // At 0ms -> intro visible
        assertTrue(SongIntroTimingHelper.shouldShowIntro(true, 0L, cutoff))
        // At 3000ms -> intro visible
        assertTrue(SongIntroTimingHelper.shouldShowIntro(true, 3000L, cutoff))
        // At 5000ms -> intro visible
        assertTrue(SongIntroTimingHelper.shouldShowIntro(true, 5000L, cutoff))
        // At 5001ms -> intro hidden (lyrics fade in 3 seconds before singing at 8000ms)
        assertFalse(SongIntroTimingHelper.shouldShowIntro(true, 5001L, cutoff))
        // At 8000ms -> intro hidden
        assertFalse(SongIntroTimingHelper.shouldShowIntro(true, 8000L, cutoff))
    }

    @Test
    fun testLongIntroTimingPreservesDisplayUntilSinging() {
        // Song with long 25-second guitar solo intro
        // Cutoff is 25000 - 3000 = 22000ms (stays on until 3s before lyrics start)
        val cutoff = SongIntroTimingHelper.calculateCutoffMs(25000L)
        assertEquals(22000L, cutoff)

        assertTrue(SongIntroTimingHelper.shouldShowIntro(true, 20000L, cutoff))
        assertTrue(SongIntroTimingHelper.shouldShowIntro(true, 22000L, cutoff))
        assertFalse(SongIntroTimingHelper.shouldShowIntro(true, 22500L, cutoff))
    }

    @Test
    fun testShortIntroTiming() {
        // First lyric starts quickly at 2,400ms: 2400 - 600 = 1800ms
        val cutoff = SongIntroTimingHelper.calculateCutoffMs(2400L)
        assertEquals(1800L, cutoff)

        assertTrue(SongIntroTimingHelper.shouldShowIntro(true, 1000L, cutoff))
        assertFalse(SongIntroTimingHelper.shouldShowIntro(true, 2400L, cutoff))
    }

    @Test
    fun testNoLyricsOrInstrumentalTiming() {
        // Song has no lyrics (firstLyricStartMs = Long.MAX_VALUE or <= 0)
        val cutoff = SongIntroTimingHelper.calculateCutoffMs(Long.MAX_VALUE)
        assertEquals(6000L, cutoff)

        // Title and artist display for 6 seconds on instrumental songs
        assertTrue(SongIntroTimingHelper.shouldShowIntro(true, 3000L, cutoff))
        assertFalse(SongIntroTimingHelper.shouldShowIntro(true, 6500L, cutoff))
    }

    @Test
    fun testSongNotActiveHidesIntro() {
        val cutoff = 5000L
        // When song is inactive / idle, intro splash is never shown
        assertFalse(SongIntroTimingHelper.shouldShowIntro(false, 1000L, cutoff))
    }
}
