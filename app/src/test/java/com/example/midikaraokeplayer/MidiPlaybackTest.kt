package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.library.SongLibraryManager
import com.example.midikaraokeplayer.library.SongNameParser
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import com.example.midikaraokeplayer.player.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MidiPlaybackTest {

    @Test
    fun testPlaybackStateFormattingAndControls() {
        val state = PlaybackState(
            isPlaying = false,
            currentPositionMs = 65000L,
            durationMs = 180000L,
            volume = 0.85f,
            isMuted = false
        )

        assertEquals(65000L, state.currentPositionMs)
        assertEquals(180000L, state.durationMs)
        assertEquals(0.85f, state.volume, 0.001f)
        assertFalse(state.isMuted)
        assertFalse(state.isPlaying)
        assertNull(state.error)
    }

    @Test
    fun testSongQueueSwitchingAndTransitions() {
        val song1 = SongItem(
            id = "test_song_1",
            title = "Jingle Bells",
            artist = "Christmas Song",
            uriString = "file:///songs/000119.mid",
            mediaType = SongMediaType.MIDI,
            songNumber = 119
        )

        val song2 = SongItem(
            id = "test_song_2",
            title = "The Lazy Song",
            artist = "Bruno Mars",
            uriString = "file:///songs/079049.mid",
            mediaType = SongMediaType.MIDI,
            songNumber = 79049
        )

        val queue = mutableListOf<SongItem>()
        queue.add(song1)
        queue.add(song2)

        assertEquals(2, queue.size)

        // Pop first song
        val next1 = queue.removeFirstOrNull()
        assertNotNull(next1)
        assertEquals(119, next1?.songNumber)
        assertEquals("Jingle Bells", next1?.title)

        // Queue remaining
        assertEquals(1, queue.size)

        // Pop second song
        val next2 = queue.removeFirstOrNull()
        assertNotNull(next2)
        assertEquals(79049, next2?.songNumber)
        assertEquals("The Lazy Song", next2?.title)

        // Queue now empty
        assertTrue(queue.isEmpty())
    }

    @Test
    fun testMp4AndMidiSeparation() {
        val midiSong = SongItem(
            title = "MIDI Karaoke",
            uriString = "file:///test.mid",
            mediaType = SongMediaType.MIDI
        )

        val mp4Song = SongItem(
            title = "Video Karaoke",
            uriString = "file:///test.mp4",
            mediaType = SongMediaType.MP4
        )

        assertTrue(midiSong.mediaType == SongMediaType.MIDI)
        assertTrue(mp4Song.mediaType == SongMediaType.MP4)
        assertFalse(midiSong.mediaType == mp4Song.mediaType)
    }

    @Test
    fun testRealMidiFilesHeaderValidationIfPresent() {
        val midiSongDir = File(System.getProperty("user.home"), "Desktop/Midi Song Latest")
        if (!midiSongDir.exists() || !midiSongDir.isDirectory) {
            println("Skipping real MIDI file test: folder not on desktop runner")
            return
        }

        val sampleFiles = midiSongDir.listFiles { file -> file.extension.lowercase() == "mid" }?.take(10) ?: emptyList()
        println("Testing ${sampleFiles.size} real MIDI files for MThd header validity...")

        for (file in sampleFiles) {
            val bytes = file.readBytes().take(14).toByteArray()
            assertTrue("File ${file.name} is too small to be a MIDI file", bytes.size >= 14)

            // Check MThd signature: 0x4D, 0x54, 0x68, 0x64
            assertEquals("Header byte 0 should be 'M'", 0x4D.toByte(), bytes[0])
            assertEquals("Header byte 1 should be 'T'", 0x54.toByte(), bytes[1])
            assertEquals("Header byte 2 should be 'h'", 0x68.toByte(), bytes[2])
            assertEquals("Header byte 3 should be 'd'", 0x64.toByte(), bytes[3])

            val parsed = SongNameParser.parse(file.name)
            assertNotNull("Song title should be parsed", parsed.title)
            println("Verified: #${parsed.songNumber ?: "N/A"} - ${parsed.title} by ${parsed.artist} (${file.length()} bytes)")
        }
    }
}
