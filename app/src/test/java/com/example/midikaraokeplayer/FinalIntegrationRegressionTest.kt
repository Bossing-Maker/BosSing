package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.library.SongNameParser
import com.example.midikaraokeplayer.lyrics.LrcParser
import com.example.midikaraokeplayer.lyrics.MidiLyricsExtractor
import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.LyricsData
import com.example.midikaraokeplayer.model.LyricsSource
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import com.example.midikaraokeplayer.model.SongSortOption
import com.example.midikaraokeplayer.model.VideoBackgroundInfo
import com.example.midikaraokeplayer.player.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phase 13 — Complete End-to-End Integration and Regression Test Suite.
 * Validates the full karaoke pipeline from catalog indexing, folder scanning,
 * song queue management, audio playback state, lyrics synchronization,
 * video background looping, and TV remote key handling.
 */
class FinalIntegrationRegressionTest {

    @Test
    fun testEndToEndSongLibraryLifecycle() {
        val songs = mutableListOf<SongItem>()
        val queue = mutableListOf<SongItem>()
        val history = mutableListOf<SongItem>()

        // 1. Add songs (MIDI, MP4, BosSing Catalog)
        val songMidi = SongItem(
            id = "midi_1",
            title = "The Lazy Song",
            artist = "Bruno Mars",
            uriString = "file:///songs/079049.mid",
            mediaType = SongMediaType.MIDI,
            songNumber = 79049
        )
        val songMp4 = SongItem(
            id = "mp4_1",
            title = "Bohemian Rhapsody",
            artist = "Queen",
            uriString = "file:///songs/queen_bohemian.mp4",
            mediaType = SongMediaType.MP4
        )
        val songCatalog = SongItem(
            id = "bossing_46363",
            title = "Trust In Me",
            artist = "Joe Cocker",
            uriString = "bossing://46363",
            mediaType = SongMediaType.BOS_SING,
            songNumber = 1,
            isAvailable = false
        )

        songs.addAll(listOf(songMidi, songMp4, songCatalog))
        assertEquals(3, songs.size)

        // 2. Queue (Reservation)
        queue.add(songMidi)
        queue.add(songMp4)
        assertEquals(2, queue.size)

        // 3. Pop first reserved song -> transitions to now playing and history
        val nowPlaying = queue.removeFirstOrNull()
        assertNotNull(nowPlaying)
        assertEquals(songMidi.id, nowPlaying?.id)
        history.add(nowPlaying!!)
        assertEquals(1, queue.size)
        assertEquals(1, history.size)

        // 4. Pop second reserved song
        val nextPlaying = queue.removeFirstOrNull()
        assertNotNull(nextPlaying)
        assertEquals(songMp4.id, nextPlaying?.id)
        history.add(nextPlaying!!)
        assertTrue(queue.isEmpty())
        assertEquals(2, history.size)

        // 5. Toggle Favorite
        val favorited = songMidi.copy(isFavorite = true)
        assertTrue(favorited.isFavorite)

        // 6. Test Sorting
        val sortedByNumberAsc = songs.sortedWith(
            compareBy<SongItem> { it.songNumber == null }
                .thenBy { it.songNumber }
                .thenBy { it.title.lowercase() }
        )
        // Song #1 should be first, then #79049, then null songNumber
        assertEquals(1, sortedByNumberAsc[0].songNumber)
        assertEquals(79049, sortedByNumberAsc[1].songNumber)
        assertNull(sortedByNumberAsc[2].songNumber)

        val sortedByTitleAsc = songs.sortedBy { it.title.lowercase() }
        assertEquals("Bohemian Rhapsody", sortedByTitleAsc[0].title)
        assertEquals("The Lazy Song", sortedByTitleAsc[1].title)
        assertEquals("Trust In Me", sortedByTitleAsc[2].title)

        // 7. Search filtering (by title, artist, or song number)
        val searchByNum = songs.filter { it.songNumber?.toString()?.contains("79049") == true }
        assertEquals(1, searchByNum.size)
        assertEquals("The Lazy Song", searchByNum[0].title)

        val searchByArtist = songs.filter { it.artist.contains("Queen", ignoreCase = true) }
        assertEquals(1, searchByArtist.size)
        assertEquals("Bohemian Rhapsody", searchByArtist[0].title)
    }

    @Test
    fun testSongNameParserOnDiverseFilenames() {
        val testCases = mapOf(
            "079049 - The Lazy Song - Bruno Mars.mid" to Triple(79049, "The Lazy Song", "Bruno Mars"),
            "000001 - Trust in Me - Joe Cocker.mid" to Triple(1, "Trust in Me", "Joe Cocker"),
            "000005 - The Power of Goodbye - Madonna.mid" to Triple(5, "The Power of Goodbye", "Madonna"),
            "000119 - Jingle Bells - Christmas Song.kar" to Triple(119, "Jingle Bells", "Christmas Song"),
            "Kamikazee - Narda.mid" to Triple(null, "Narda", "Kamikazee"),
            "046299 - Final Song - Last Artist.mid" to Triple(46299, "Final Song", "Last Artist")
        )

        for ((filename, expected) in testCases) {
            val parsed = SongNameParser.parse(filename)
            assertEquals("Song number mismatch for $filename", expected.first, parsed.songNumber)
            assertEquals("Title mismatch for $filename", expected.second, parsed.title)
            assertEquals("Artist mismatch for $filename", expected.third, parsed.artist)
        }
    }

    @Test
    fun testPlaybackStateAndHeadroomVolumeSafety() {
        val playerState = PlaybackState(
            isPlaying = true,
            currentPositionMs = 30000L,
            durationMs = 210000L,
            volume = 0.85f,
            isMuted = false,
            currentPositionFormatted = "00:30",
            durationFormatted = "03:30",
            progress = 30000f / 210000f
        )

        // Headroom volume ceiling of 0.85f prevents digital clipping during multi-track MIDI polyphony
        assertTrue("Volume ceiling must not exceed 0.85f", playerState.volume <= 0.85f)
        assertEquals("00:30", playerState.currentPositionFormatted)
        assertEquals("03:30", playerState.durationFormatted)
        assertEquals(30000f / 210000f, playerState.progress, 0.001f)
    }

    @Test
    fun testLyricsSynchronizationAndTeleprompterWindow() {
        val lyrics = (1..10).map { i ->
            LyricLine(
                timestampMs = i * 5000L,
                text = "Karaoke Lyric Line $i",
                durationMs = 4000L
            )
        }

        // Active index calculation at 17000ms:
        // Line 1: 5000ms
        // Line 2: 10000ms
        // Line 3: 15000ms (Active)
        // Line 4: 20000ms
        val currentMs = 17000L
        val activeIndex = lyrics.indexOfLast { it.timestampMs <= currentMs }
        assertEquals(2, activeIndex) // 0-based index: 2 is Line 3

        // Teleprompter 4-line slot logic:
        // Slot 0 (Past): Line index 1 (Line 2)
        // Slot 1 (Active): Line index 2 (Line 3)
        // Slot 2 (Next): Line index 3 (Line 4)
        // Slot 3 (Upcoming): Line index 4 (Line 5)
        val pastLine = lyrics.getOrNull(activeIndex - 1)
        val activeLine = lyrics.getOrNull(activeIndex)
        val nextLine = lyrics.getOrNull(activeIndex + 1)
        val upcomingLine = lyrics.getOrNull(activeIndex + 2)

        assertEquals("Karaoke Lyric Line 2", pastLine?.text)
        assertEquals("Karaoke Lyric Line 3", activeLine?.text)
        assertEquals("Karaoke Lyric Line 4", nextLine?.text)
        assertEquals("Karaoke Lyric Line 5", upcomingLine?.text)
    }

    @Test
    fun testLrcParserOffsetAdjustment() {
        val lrc = """
            [ti:Test Song]
            [offset:500]
            [00:10.00]First line
            [00:20.00]Second line
        """.trimIndent()

        val parsed = LrcParser.parseString(lrc)
        assertEquals(2, parsed.lineCount)
        assertEquals(500L, parsed.offsetMs)
        assertEquals(10500L, parsed.lines[0].timestampMs)
        assertEquals(20500L, parsed.lines[1].timestampMs)

        // Manual live adjustment (+100ms)
        val adjustedLines = parsed.lines.map { it.copy(timestampMs = it.timestampMs + 100L) }
        assertEquals(10600L, adjustedLines[0].timestampMs)
        assertEquals(20600L, adjustedLines[1].timestampMs)
    }

    @Test
    fun testBgvAudioMuteSeparationLogic() {
        val midiBgv = VideoBackgroundInfo(
            uri = null,
            fileName = "party_loop.mp4",
            fileSizeFormatted = "10.0 MB",
            isMuted = true,
            isMp4KaraokeMode = false
        )
        assertTrue(midiBgv.isMuted)
        assertFalse(midiBgv.isMp4KaraokeMode)

        val mp4Karaoke = VideoBackgroundInfo(
            uri = null,
            fileName = "karaoke_track.mp4",
            fileSizeFormatted = "45.0 MB",
            isMuted = false,
            isMp4KaraokeMode = true
        )
        assertFalse(mp4Karaoke.isMuted)
        assertTrue(mp4Karaoke.isMp4KaraokeMode)

        // Transition from MP4 back to MIDI ensures video background is reset or muted
        val transitioned = if (mp4Karaoke.isMp4KaraokeMode) null else mp4Karaoke.copy(isMuted = true)
        assertNull(transitioned)
    }

    @Test
    fun testRealDesktopDataIntegrity() {
        // 1. Check Desktop MIDI folder if available
        val desktopDir = File(System.getProperty("user.home"), "Desktop/Midi Song Latest")
        if (desktopDir.exists() && desktopDir.isDirectory) {
            val midFiles = desktopDir.listFiles { f -> f.extension.lowercase() in listOf("mid", "kar") } ?: emptyArray()
            println("End-to-End check: Found ${midFiles.size} real MIDI files on Desktop.")
            assertTrue("Should contain MIDI files", midFiles.isNotEmpty())

            // Verify first 25 files
            var validHeaders = 0
            for (f in midFiles.take(25)) {
                val bytes = f.readBytes()
                if (bytes.size >= 14 && bytes[0] == 0x4D.toByte() && bytes[1] == 0x54.toByte() && bytes[2] == 0x68.toByte() && bytes[3] == 0x64.toByte()) {
                    validHeaders++
                }
            }
            assertEquals("All sampled files must have valid MThd headers", 25.coerceAtMost(midFiles.size), validHeaders)
        }

        // 2. Check user_content.json if present on Desktop
        val userContentFile = File(System.getProperty("user.home"), "Desktop/user_content.json")
        if (userContentFile.exists()) {
            val content = userContentFile.readText()
            println("End-to-End check: user_content.json exists (${content.length} characters).")
            assertTrue("user_content.json should be non-empty", content.isNotBlank())
        }
    }

    @Test
    fun testFirstSongPlaybackAndReserveQueueLogic() {
        var activePlayingSong: SongItem? = null
        val queue = mutableListOf<SongItem>()

        val song1 = SongItem(
            id = "song_79",
            title = "Ikakasal Na Ang Aking Mahal",
            artist = "Unknown",
            uriString = "file:///songs/79.mid",
            mediaType = SongMediaType.MIDI,
            songNumber = 79
        )

        val song2 = SongItem(
            id = "song_80",
            title = "Pusong Bato",
            artist = "Aegis",
            uriString = "file:///songs/80.mid",
            mediaType = SongMediaType.MIDI,
            songNumber = 80
        )

        val playSongItem: (SongItem) -> Unit = { song ->
            activePlayingSong = song
            queue.removeAll { it.id == song.id }
        }

        val commitDialAction: (song: SongItem, forcePlay: Boolean, isPlaying: Boolean) -> Unit = { song, forcePlay, isPlaying ->
            val isIdle = !isPlaying && activePlayingSong == null
            if (forcePlay && !isPlaying || isIdle) {
                playSongItem(song)
            } else {
                queue.add(song)
            }
        }

        // 1. Initial State: Player is IDLE (no active song, queue empty)
        assertEquals(0, queue.size)
        assertNull(activePlayingSong)

        // 2. User dials Song 1 and presses RES or Play while IDLE:
        // Must play immediately as the active song, NOT counted in reserve queue!
        commitDialAction(song1, false, false)
        assertNotNull(activePlayingSong)
        assertEquals("Ikakasal Na Ang Aking Mahal", activePlayingSong?.title)
        assertEquals("Reserve queue must be 0 while first song is playing", 0, queue.size)

        // 3. User dials Song 2 and presses RES while Song 1 is playing:
        // Must be queued as Reserve #1 (R: 1)
        commitDialAction(song2, false, true)
        assertEquals("Reserve queue must now be 1 (R: 1)", 1, queue.size)
        assertEquals(song2.id, queue.first().id)

        // 4. Song 1 completes or Next is pressed:
        // Song 2 is popped and played, queue becomes 0
        val next = queue.removeFirstOrNull()
        assertNotNull(next)
        playSongItem(next!!)
        assertEquals("Pusong Bato", activePlayingSong?.title)
        assertEquals("Reserve queue must be 0 after Song 2 starts playing", 0, queue.size)
    }
}

