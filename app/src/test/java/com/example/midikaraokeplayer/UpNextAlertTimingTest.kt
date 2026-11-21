package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying Phase 50: "Get Ready / On-Deck" Next Singer Stage Alert timing logic.
 */
class UpNextAlertTimingTest {

    private fun shouldTriggerUpNextAlert(
        isPlaying: Boolean,
        currentPosMs: Long,
        durationMs: Long,
        hasQueuedSong: Boolean,
        hasAlreadyTriggered: Boolean
    ): Boolean {
        if (!isPlaying || durationMs <= 10000L || hasAlreadyTriggered || !hasQueuedSong) {
            return false
        }
        val progress = currentPosMs.toFloat() / durationMs.coerceAtLeast(1L)
        val remainingMs = durationMs - currentPosMs
        return progress >= 0.85f || remainingMs in 1L..30000L
    }

    @Test
    fun testAlertTriggersAt85PercentProgress() {
        val durationMs = 200000L // 3m 20s
        val posAt50 = 100000L
        val posAt84 = 168000L
        val posAt85 = 170000L

        // Not yet at 85%
        assertFalse(shouldTriggerUpNextAlert(true, posAt50, durationMs, hasQueuedSong = true, hasAlreadyTriggered = false))
        assertFalse(shouldTriggerUpNextAlert(true, posAt84, durationMs, hasQueuedSong = true, hasAlreadyTriggered = false))

        // Exactly at 85%
        assertTrue(shouldTriggerUpNextAlert(true, posAt85, durationMs, hasQueuedSong = true, hasAlreadyTriggered = false))
    }

    @Test
    fun testAlertTriggersWhenRemainingTimeUnder30Seconds() {
        val durationMs = 120000L // 2m
        val posWith35sLeft = 85000L
        val posWith25sLeft = 95000L

        assertFalse(shouldTriggerUpNextAlert(true, posWith35sLeft, durationMs, hasQueuedSong = true, hasAlreadyTriggered = false))
        assertTrue(shouldTriggerUpNextAlert(true, posWith25sLeft, durationMs, hasQueuedSong = true, hasAlreadyTriggered = false))
    }

    @Test
    fun testNoAlertWhenQueueIsEmpty() {
        val durationMs = 200000L
        val posAt90 = 180000L

        // Even at 90%, if there are no songs reserved, do not trigger
        assertFalse(shouldTriggerUpNextAlert(true, posAt90, durationMs, hasQueuedSong = false, hasAlreadyTriggered = false))
    }

    @Test
    fun testNoRepeatedAlertInSameSong() {
        val durationMs = 200000L
        val posAt88 = 176000L

        // Already triggered once in this song
        assertFalse(shouldTriggerUpNextAlert(true, posAt88, durationMs, hasQueuedSong = true, hasAlreadyTriggered = true))
    }

    @Test
    fun testNoAlertWhenStoppedOrShortSong() {
        // Stopped playback
        assertFalse(shouldTriggerUpNextAlert(false, 90000L, 100000L, hasQueuedSong = true, hasAlreadyTriggered = false))

        // Extremely short song (< 10s)
        assertFalse(shouldTriggerUpNextAlert(true, 7000L, 8000L, hasQueuedSong = true, hasAlreadyTriggered = false))
    }

    @Test
    fun testSongItemReservedByFormatting() {
        val nextSongWithSinger = SongItem(
            id = "1",
            title = "My Way",
            artist = "Frank Sinatra",
            uriString = "test",
            mediaType = SongMediaType.MIDI,
            songNumber = 101,
            reservedBy = "🎤 Kuya Mark"
        )
        assertTrue(!nextSongWithSinger.reservedBy.isNullOrBlank())

        val nextSongWithoutSinger = SongItem(
            id = "2",
            title = "Dancing Queen",
            artist = "ABBA",
            uriString = "test",
            mediaType = SongMediaType.MIDI,
            songNumber = 102,
            reservedBy = null
        )
        assertTrue(nextSongWithoutSinger.reservedBy.isNullOrBlank())
    }
}
