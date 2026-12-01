package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.player.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying Play/Pause state transitions and engine-to-UI state synchronization.
 *
 * Expected icon mapping in UI (`KaraokeKeypadDeck` / `PlayPauseNeonButton`):
 * - `isPlaying == false` -> Play triangle (`Icons.Default.PlayArrow`)
 * - `isPlaying == true`  -> Pause icon (`Icons.Default.Pause`)
 */
class PlayPauseStateSyncTest {

    @Test
    fun testInitialStoppedStateDisplaysPlayTriangle() {
        val initialState = PlaybackState()
        assertFalse("Initial stopped state must have isPlaying = false (Play triangle)", initialState.isPlaying)
        assertEquals("00:00", initialState.currentPositionFormatted)
        assertEquals(0f, initialState.progress, 0.0001f)
    }

    @Test
    fun testPlaybackStartAndTrackingTickDisplaysPauseIcon() {
        val loadedState = PlaybackState(
            isPlaying = false,
            durationMs = 200_000L,
            durationFormatted = PlaybackState.formatDurationTime(200_000L)
        )
        assertFalse(loadedState.isPlaying)

        // When engine starts playing and tracking ticks run, isPlaying must be true (Pause icon)
        val playingState = loadedState.onEngineTrackingTick(currentMs = 15_000L, isFadingOut = false)
        assertTrue("Active playback must report isPlaying = true (Pause icon)", playingState.isPlaying)
        assertEquals(15_000L, playingState.currentPositionMs)
        assertEquals("00:15", playingState.currentPositionFormatted)
        assertEquals(0.075f, playingState.progress, 0.0001f)
    }

    @Test
    fun testTrackingTickRecoversIsPlayingWhenEngineIsActivelyPlaying() {
        // Even if a transient state had isPlaying = false while the native engine is actively playing,
        // the next 16ms tracking tick synchronizes isPlaying = true with the real engine state.
        val desyncedState = PlaybackState(
            isPlaying = false,
            currentPositionMs = 10_000L,
            durationMs = 180_000L
        )

        val syncedState = desyncedState.onEngineTrackingTick(currentMs = 10_016L, isFadingOut = false)
        assertTrue("Tracking tick must synchronize isPlaying = true when engine is actively playing", syncedState.isPlaying)
        assertEquals(10_016L, syncedState.currentPositionMs)
    }

    @Test
    fun testPauseAndFadeOutDisplaysPlayTriangle() {
        val playingState = PlaybackState(
            isPlaying = true,
            currentPositionMs = 45_000L,
            durationMs = 180_000L
        )
        assertTrue(playingState.isPlaying)

        // During pause / fade-out, isPlaying immediately transitions to false (Play triangle)
        // and tracking ticks during fade-out preserve isPlaying = false.
        val fadingOutState = playingState.onEngineTrackingTick(currentMs = 45_100L, isFadingOut = true)
        assertFalse("Paused / fading-out state must report isPlaying = false (Play triangle)", fadingOutState.isPlaying)
        assertEquals(45_100L, fadingOutState.currentPositionMs)
    }

    @Test
    fun testResumeFromPauseDisplaysPauseIcon() {
        val pausedState = PlaybackState(
            isPlaying = false,
            currentPositionMs = 45_100L,
            durationMs = 180_000L
        )
        assertFalse(pausedState.isPlaying)

        // Resuming playback clears fade-out and reports isPlaying = true (Pause icon)
        val resumedState = pausedState.onEngineTrackingTick(currentMs = 45_200L, isFadingOut = false)
        assertTrue("Resumed playback must report isPlaying = true (Pause icon)", resumedState.isPlaying)
        assertEquals(45_200L, resumedState.currentPositionMs)
    }

    @Test
    fun testStopAndCompletionResetToPlayTriangle() {
        val playingState = PlaybackState(
            isPlaying = true,
            currentPositionMs = 120_000L,
            durationMs = 180_000L,
            durationFormatted = "03:00"
        )

        val stoppedState = playingState.onPlaybackStopped()
        assertFalse("Stopped state must report isPlaying = false (Play triangle)", stoppedState.isPlaying)
        assertEquals(0L, stoppedState.currentPositionMs)
        assertEquals("00:00", stoppedState.currentPositionFormatted)
        assertEquals(0f, stoppedState.progress, 0.0001f)

        val completedState = playingState.onPlaybackCompleted()
        assertFalse("Completed state must report isPlaying = false (Play triangle)", completedState.isPlaying)
        assertEquals(180_000L, completedState.currentPositionMs)
        assertEquals("03:00", completedState.currentPositionFormatted)
        assertEquals(1f, completedState.progress, 0.0001f)
    }

    @Test
    fun testSubSecondTrackingTickReusesFormattedTimestampUntilSecondBoundary() {
        val initial = PlaybackState(
            isPlaying = true,
            durationMs = 180_000L,
            durationFormatted = "03:00"
        )

        val tickAt15000 = initial.onEngineTrackingTick(currentMs = 15_000L)
        assertEquals("00:15", tickAt15000.currentPositionFormatted)

        val tickAt15500 = tickAt15000.onEngineTrackingTick(currentMs = 15_500L)
        assertEquals("00:15", tickAt15500.currentPositionFormatted)
        org.junit.Assert.assertSame(
            "Sub-second tick should reuse formatted string instance",
            tickAt15000.currentPositionFormatted,
            tickAt15500.currentPositionFormatted
        )

        val tickAt16000 = tickAt15500.onEngineTrackingTick(currentMs = 16_000L)
        assertEquals("00:16", tickAt16000.currentPositionFormatted)
    }
}
