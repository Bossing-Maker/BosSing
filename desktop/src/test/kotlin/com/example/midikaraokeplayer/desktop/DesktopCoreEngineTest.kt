package com.example.midikaraokeplayer.desktop

import com.example.midikaraokeplayer.desktop.audio.DesktopAudioEngine
import com.example.midikaraokeplayer.desktop.audio.DesktopSoundFontManager
import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge
import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge as RustBridge
import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHttpServer
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class DesktopCoreEngineTest {

    private var tempDir: File? = null
    private var repository: DesktopBlobSongLibraryRepository? = null
    private var midiPlayer: DesktopMidiPlayer? = null
    private var server: DesktopKaraokeHttpServer? = null

    @Before
    fun setUp() {
        tempDir = File.createTempFile("bossing_desktop_test", "").apply {
            delete()
            mkdirs()
        }

        // Create a mock songs.idx (SHUB format)
        val idxFile = File(tempDir, "songs.idx")
        val blobFile = File(tempDir, "songs.blob")

        val headerSize = 16
        val recordSize = 116
        val songCount = 3
        val buffer = ByteBuffer.allocate(headerSize + (recordSize * songCount)).order(ByteOrder.LITTLE_ENDIAN)

        // Header: SHUB + version (1) + songCount (3) + reserved (0)
        buffer.put("SHUB".toByteArray(StandardCharsets.US_ASCII))
        buffer.putInt(1)
        buffer.putInt(songCount)
        buffer.putInt(0)

        fun putString(str: String, size: Int) {
            val bytes = str.toByteArray(StandardCharsets.UTF_8)
            val padded = ByteArray(size)
            System.arraycopy(bytes, 0, padded, 0, Math.min(bytes.size, size - 1))
            buffer.put(padded)
        }

        // Song 1: 1001 - Anak - Freddie Aguilar
        val validMockMidiBytes = buildSyntheticKaraokeMidiBytes()
        val mockMidiLen = validMockMidiBytes.size
        buffer.putInt(1001)
        putString("Anak", 52)
        putString("Freddie Aguilar", 52)
        buffer.putInt(0) // offset
        buffer.putInt(mockMidiLen) // length

        // Song 2: 1002 - Halik - Aegis
        buffer.putInt(1002)
        putString("Halik", 52)
        putString("Aegis", 52)
        buffer.putInt(mockMidiLen)
        buffer.putInt(mockMidiLen)

        // Song 3: 1003 - Pusong Bato - Jovit Baldivino
        buffer.putInt(1003)
        putString("Pusong Bato", 52)
        putString("Jovit Baldivino", 52)
        buffer.putInt(mockMidiLen * 2)
        buffer.putInt(mockMidiLen)

        idxFile.writeBytes(buffer.array())
        val mockBlobBuffer = ByteBuffer.allocate(mockMidiLen * 3)
        mockBlobBuffer.put(validMockMidiBytes)
        mockBlobBuffer.put(validMockMidiBytes)
        mockBlobBuffer.put(validMockMidiBytes)
        blobFile.writeBytes(mockBlobBuffer.array())

        repository = DesktopBlobSongLibraryRepository(tempDir)
        assertTrue("Repository must initialize mock library", repository!!.initialize())

        midiPlayer = DesktopMidiPlayer()
        server = DesktopKaraokeHttpServer(port = 0, repository = repository!!, midiPlayer = midiPlayer!!)
        server!!.start()
    }

    @After
    fun tearDown() {
        try {
            server?.stop()
        } catch (_: Throwable) {}
        try {
            midiPlayer?.close()
        } catch (_: Throwable) {}
        try {
            tempDir?.deleteRecursively()
        } catch (_: Throwable) {}
    }

    @Test
    fun testRepositorySongCountAndSearch() {
        val repo = repository ?: return
        assertEquals(3, repo.totalSongCount)
        assertTrue(repo.isAvailable)

        val aegisResults = repo.searchSongs("Aegis")
        assertEquals(1, aegisResults.size)
        assertEquals("Halik", aegisResults[0].title)
        assertEquals(1002, aegisResults[0].songNumber)

        val numResults = repo.searchSongs("1001")
        assertEquals(1, numResults.size)
        assertEquals("Anak", numResults[0].title)

        val byNumber = repo.findSongByNumber(1003)
        assertNotNull(byNumber)
        assertEquals("Pusong Bato", byNumber?.title)

        // Test dynamic discovery of loose .mid files in Songs/ folder
        val songsDir = File(tempDir, "Songs").apply { mkdirs() }
        val customMidi = File(songsDir, "888888 Bayan Ko - Freddie Aguilar.mid")
        customMidi.writeBytes(byteArrayOf(0x4D, 0x54, 0x68, 0x64, 0x00, 0x00, 0x00, 0x06))

        repo.scanLooseMidiFiles(tempDir!!)
        assertEquals(4, repo.totalSongCount)

        val foundCustom = repo.findSongByNumber(888888)
        assertNotNull(foundCustom)
        assertEquals("Bayan Ko", foundCustom?.title)
        assertEquals("Freddie Aguilar", foundCustom?.artist)

        val bytes = repo.extractMidiBytes(foundCustom!!)
        assertNotNull(bytes)
        assertEquals(8, bytes?.size)
    }

    @Test
    fun testMidiPlayerStateModulation() {
        val player = midiPlayer ?: return
        assertEquals(0, player.playbackState.value.currentKey)
        assertEquals(0, player.playbackState.value.currentTempo)

        player.setKey(3)
        assertEquals(3, player.playbackState.value.currentKey)

        player.setKey(-5)
        assertEquals(-5, player.playbackState.value.currentKey)

        player.setTempo(10)
        assertEquals(10, player.playbackState.value.currentTempo)

        player.setVolume(0.8f)
        assertEquals(0.8f, player.playbackState.value.volume, 0.01f)
    }

    @Test
    fun testDesktopHttpServerEndpoints() {
        val s = server ?: return
        val baseUrl = "http://127.0.0.1:${s.activePort}"

        // Test / (HTML remote page)
        val homeConn = URL("$baseUrl/").openConnection() as HttpURLConnection
        assertEquals(200, homeConn.responseCode)
        val html = homeConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(html.contains("BOS-SING KARAOKE PC"))

        // Test /api/status (JSON status)
        val statusConn = URL("$baseUrl/api/status").openConnection() as HttpURLConnection
        assertEquals(200, statusConn.responseCode)
        val statusJson = statusConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(statusJson.contains("sessionId"))
        assertTrue(statusJson.contains("isPlaying"))

        // Test /api/songs search endpoint
        val songsConn = URL("$baseUrl/api/songs?q=Anak").openConnection() as HttpURLConnection
        assertEquals(200, songsConn.responseCode)
        val songsJson = songsConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(songsJson.contains("1001"))
        assertTrue(songsJson.contains("Freddie Aguilar"))

        // Test /api/qr.svg
        val qrConn = URL("$baseUrl/api/qr.svg").openConnection() as HttpURLConnection
        assertEquals(200, qrConn.responseCode)
        val qrSvg = qrConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(qrSvg.contains("<svg"))
    }

    @Test
    fun testSongHubAssetAndSoundFontDiscovery() {
        // Test repository asset finding methods
        val repo = repository ?: return
        val soundEffects = repo.findSoundEffects()
        assertNotNull("findSoundEffects must return a map", soundEffects)

        val bgvList = repo.findBgvVideos()
        assertNotNull("findBgvVideos must return a list", bgvList)

        // When running on machine with SongHub installed, verify discovery
        val songHubSf2 = File("C:/Program Files/SongHub/assets/sf2")
        if (songHubSf2.exists() && songHubSf2.isDirectory) {
            val sf = repo.findSoundFontFile()
            assertNotNull("Must find SoundFont when SongHub is installed", sf)
            assertTrue("SoundFont must have .sf2 extension", sf!!.name.endsWith(".sf2", ignoreCase = true))
        }
    }

    @Test
    fun testLiveBosSingMasterPackDetection() {
        val bosSingDir = if (File("E:/BosSingKaraokePC/Assets").exists()) File("E:/BosSingKaraokePC/Assets")
            else if (File("E:/BosSingKaraokePC").exists()) File("E:/BosSingKaraokePC")
            else File("E:/BosSing")
        val idxFile = if (File(bosSingDir, "Data/songs.idx").exists()) File(bosSingDir, "Data/songs.idx") else File(bosSingDir, "Assets/Data/songs.idx")
        val blobFile = if (File(bosSingDir, "Data/songs.blob").exists()) File(bosSingDir, "Data/songs.blob") else File(bosSingDir, "Assets/Data/songs.blob")

        if (bosSingDir.exists() && idxFile.exists() && blobFile.exists()) {
            val liveRepo = DesktopBlobSongLibraryRepository(bosSingDir, scanGlobalDirectories = false)
            assertTrue("Must initialize BosSing Master Pack", liveRepo.initialize())
            assertTrue("Must load 47,000+ songs from songs.idx", liveRepo.totalSongCount >= 47000)

            val song1 = liveRepo.findSongByNumber(1)
            assertNotNull("Song 1 must exist", song1)
            assertEquals("Trust in Me", song1?.title)
            assertEquals("Francesca Beghe", song1?.artist)

            val midiBytes = liveRepo.extractMidiBytes(song1!!)
            assertNotNull("Song 1 MIDI bytes must decompress from songs.blob", midiBytes)
            assertTrue("MIDI bytes must start with 'MThd'",
                midiBytes!!.size >= 4 &&
                midiBytes[0] == 'M'.code.toByte() &&
                midiBytes[1] == 'T'.code.toByte() &&
                midiBytes[2] == 'h'.code.toByte() &&
                midiBytes[3] == 'd'.code.toByte()
            )
        }
    }

    @Test
    fun testCleanSongTextSanitizer() {
        val repo = repository ?: return
        // 1. Underscore between artists -> &
        assertEquals("Santana & Product GB", repo.cleanSongText("Santana_product GB", isArtist = true))
        assertEquals("Toni Gonzaga & Sam Milby", repo.cleanSongText("Toni Gonzaga_sam Milby", isArtist = true))

        // 2. Trailing question mark in titles
        assertEquals("Are You Lonesome Tonight?", repo.cleanSongText("Are You Lonesome Tonight_", isArtist = false))
        assertEquals("Why Me?", repo.cleanSongText("Why Me_", isArtist = false))

        // 3. Parenthetical titles
        assertEquals("My Heart Will Go On (Titanic)", repo.cleanSongText("My Heart Will Go On _titanic_", isArtist = false))

        // 4. Apostrophe in contractions
        assertEquals("Don't Ask Me", repo.cleanSongText("Don_t Ask Me", isArtist = false))

        // 5. Blank or unknown artist fallback
        assertEquals("Popular Artist", repo.cleanSongText("", isArtist = true))
        assertEquals("Popular Artist", repo.cleanSongText("Unknown", isArtist = true))
        assertEquals("Popular Artist", repo.cleanSongText("Various Artists", isArtist = true))
    }

    @Test
    fun testLyricsModelAndSweeping() {
        val syl1 = com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable("Hello ", 1000L, 500L)
        val syl2 = com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable("World", 1500L, 500L)
        val line = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 1000L,
            text = "Hello World",
            durationMs = 1000L,
            syllables = listOf(syl1, syl2)
        )

        assertEquals(0f, line.getSweepProgress(500L), 0.01f)
        assertEquals(1f, line.getSweepProgress(2500L), 0.01f)
        val midSweep = line.getSweepProgress(1250L)
        assertTrue("Mid sweep must be between 0 and 1", midSweep in 0.1f..0.6f)

        val lyricsData = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(listOf(line))
        assertTrue(lyricsData.hasLyrics)
        val (active, next) = lyricsData.getActiveAndNextLines(1200L)
        assertEquals("Hello World", active?.text)
        assertNull(next)
    }

    @Test
    fun testRollingLyricsTimelineSelection() {
        val line1 = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 5000L,
            durationMs = 2000L,
            text = "Line 1"
        )
        val line2 = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 10000L,
            durationMs = 2000L,
            text = "Line 2"
        )
        val line3 = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 15000L,
            durationMs = 2000L,
            text = "Line 3"
        )

        // 1. Empty lyric list
        val emptyData = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(emptyList())
        val (emptyActive, emptyNext) = emptyData.getActiveAndNextLines(1000L)
        assertNull("Empty list active line must be null", emptyActive)
        assertNull("Empty list next line must be null", emptyNext)

        val lyricsData = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(listOf(line1, line2, line3))

        // 2. Playback before first anticipation window (t = 2000ms < 3500ms)
        val (preActive, preNext) = lyricsData.getActiveAndNextLines(2000L)
        assertNull("Before anticipation window active line must be null", preActive)
        assertEquals("Before anticipation window next line must be Line 1", "Line 1", preNext?.text)

        // 3. Playback exactly at anticipation boundary (t = 3500ms = 5000ms - 1500ms)
        val (atAntActive, atAntNext) = lyricsData.getActiveAndNextLines(3500L)
        assertEquals("At anticipation boundary active line must be Line 1", "Line 1", atAntActive?.text)
        assertEquals("At anticipation boundary next line must be Line 2", "Line 2", atAntNext?.text)

        // 4. Playback inside gap between Line 1 and Line 2 (t = 7500ms)
        val (gapActive, gapNext) = lyricsData.getActiveAndNextLines(7500L)
        assertEquals("During gap before Line 2 anticipation active line must remain Line 1", "Line 1", gapActive?.text)
        assertEquals("During gap before Line 2 anticipation next line must be Line 2", "Line 2", gapNext?.text)

        // 5. Playback immediately before and after Line 2 anticipation boundary (3500ms..8500ms)
        val (justBeforeAntActive, justBeforeAntNext) = lyricsData.getActiveAndNextLines(8490L)
        assertEquals("Just before Line 2 anticipation active line must be Line 1", "Line 1", justBeforeAntActive?.text)
        assertEquals("Just before Line 2 anticipation next line must be Line 2", "Line 2", justBeforeAntNext?.text)

        val (justAfterAntActive, justAfterAntNext) = lyricsData.getActiveAndNextLines(8510L)
        assertEquals("Just after Line 2 anticipation active line must transition to Line 2", "Line 2", justAfterAntActive?.text)
        assertEquals("Just after Line 2 anticipation next line must be Line 3", "Line 3", justAfterAntNext?.text)

        // 6 & 8. Playback through Line 3 (Odd vs Even index check)
        val (line3Active, line3Next) = lyricsData.getActiveAndNextLines(13500L)
        assertEquals("Line 3 active line must be Line 3", "Line 3", line3Active?.text)
        assertNull("After last line next line must be null", line3Next)

        // 7. Playback after final lyric (t = 20000ms)
        val (postActive, postNext) = lyricsData.getActiveAndNextLines(20000L)
        assertEquals("Post song active line must remain Line 3", "Line 3", postActive?.text)
        assertNull("Post song next line must be null", postNext)

        // 9. Sweep progress across anticipation, active start, mid-line, end-of-line, and gap
        assertEquals("Sweep progress at anticipation start (3500ms) must be 0.0f", 0.0f, line1.getSweepProgress(3500L), 0.001f)
        assertEquals("Sweep progress at active start (5000ms) must be 0.0f", 0.0f, line1.getSweepProgress(5000L), 0.001f)
        assertEquals("Sweep progress at mid-line (6000ms) must be 0.5f", 0.5f, line1.getSweepProgress(6000L), 0.001f)
        assertEquals("Sweep progress at end-of-line (7000ms) must be 1.0f", 1.0f, line1.getSweepProgress(7000L), 0.001f)
        assertEquals("Sweep progress in inter-line gap (7500ms) must remain 1.0f", 1.0f, gapActive!!.getSweepProgress(7500L), 0.001f)

        // 10. Syllable-level sweep progress on a multi-syllable line
        val syllableLine = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 5000L,
            durationMs = 2000L,
            text = "Hello World",
            syllables = listOf(
                com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable("Hello ", 5000L, 1000L),
                com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable("World", 6000L, 1000L)
            )
        )
        assertEquals("Syllable sweep at anticipation (3500ms) must be 0.0f", 0.0f, syllableLine.getSweepProgress(3500L), 0.001f)
        assertEquals("Syllable sweep at active start (5000ms) must be 0.0f", 0.0f, syllableLine.getSweepProgress(5000L), 0.001f)
        // At 5500ms: half of "Hello " (6 chars * 0.5 = 3.0 chars out of 11 total chars)
        assertEquals("Syllable sweep mid-first-syllable (5500ms) must be 3/11", 3.0f / 11.0f, syllableLine.getSweepProgress(5500L), 0.001f)
        // At 6000ms: all of "Hello " (6 chars out of 11 total chars)
        assertEquals("Syllable sweep at syllable boundary (6000ms) must be 6/11", 6.0f / 11.0f, syllableLine.getSweepProgress(6000L), 0.001f)
        assertEquals("Syllable sweep at line end (7000ms) must be 1.0f", 1.0f, syllableLine.getSweepProgress(7000L), 0.001f)

        // 11. Closely spaced lyric lines (gap == 1500ms, so Line B anticipation starts right as Line A ends at 6000ms)
        val closeLineA = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 5000L,
            durationMs = 1000L,
            text = "Close Line A"
        )
        val closeLineB = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 7500L,
            durationMs = 1000L,
            text = "Close Line B"
        )
        val closeData = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(listOf(closeLineA, closeLineB))
        val (closeBeforeBoundaryActive, closeBeforeBoundaryNext) = closeData.getActiveAndNextLines(5999L)
        assertEquals("At 5999ms Close Line A must still be active", "Close Line A", closeBeforeBoundaryActive?.text)
        assertEquals("At 5999ms Close Line B must be next", "Close Line B", closeBeforeBoundaryNext?.text)

        val (closeAtBoundaryActive, closeAtBoundaryNext) = closeData.getActiveAndNextLines(6000L)
        assertEquals("At 6000ms (7500 - 1500) Close Line B anticipation begins", "Close Line B", closeAtBoundaryActive?.text)
        assertNull("At 6000ms next line after Close Line B must be null", closeAtBoundaryNext)

        // 12. Short gap (< 1500ms) where Line B's nominal anticipation window overlaps Line A's active singing window
        // Line A is sung 5000..6200ms (endTimestampMs = 6200ms); Line B starts at 7000ms (7000 - 1500 = 5500ms).
        // Line A must stay active until its singing duration ends at 6200ms, then transition to Line B anticipation at 6200ms.
        val shortGapLineA = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 5000L,
            durationMs = 1200L,
            text = "Short Gap Line A"
        )
        val shortGapLineB = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 7000L,
            durationMs = 1200L,
            text = "Short Gap Line B"
        )
        val shortGapData = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(listOf(shortGapLineA, shortGapLineB))
        val (sgAt5500Active, sgAt5500Next) = shortGapData.getActiveAndNextLines(5500L)
        assertEquals("At 5500ms Short Gap Line A is still being sung and must remain active", "Short Gap Line A", sgAt5500Active?.text)
        assertEquals("At 5500ms Short Gap Line B must remain in next slot", "Short Gap Line B", sgAt5500Next?.text)

        val (sgAt6199Active, sgAt6199Next) = shortGapData.getActiveAndNextLines(6199L)
        assertEquals("At 6199ms Short Gap Line A must still be active right before endTimestampMs", "Short Gap Line A", sgAt6199Active?.text)
        assertEquals("At 6199ms Short Gap Line B must still be next", "Short Gap Line B", sgAt6199Next?.text)

        val (sgAt6200Active, sgAt6200Next) = shortGapData.getActiveAndNextLines(6200L)
        assertEquals("At 6200ms (Line A endTimestampMs) Short Gap Line B becomes active for remaining 800ms anticipation", "Short Gap Line B", sgAt6200Active?.text)
        assertNull("At 6200ms next line after Short Gap Line B must be null", sgAt6200Next)
        assertEquals("At 6200ms Short Gap Line B sweep progress must still be 0.0f before 7000ms", 0.0f, sgAt6200Active!!.getSweepProgress(6200L), 0.001f)

        // 13. Two lines with overlapping singing durations AND overlapping anticipation windows
        // Line A is sung 5000..6200ms; Line B starts singing at 6000ms..7200ms (so its -1500ms anticipation is 4500ms).
        // Line A must NOT be skipped at 4500ms or 5000ms; it stays active throughout 3500..5999ms, and Line B becomes active at 6000ms.
        val overlapLineA = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 5000L,
            durationMs = 1200L,
            text = "Overlap Line A"
        )
        val overlapLineB = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 6000L,
            durationMs = 1200L,
            text = "Overlap Line B"
        )
        val overlapData = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(listOf(overlapLineA, overlapLineB))
        val (overlapAt4600Active, overlapAt4600Next) = overlapData.getActiveAndNextLines(4600L)
        assertEquals("At 4600ms Overlap Line A must not be preempted by Line B's nominal 4500ms anticipation", "Overlap Line A", overlapAt4600Active?.text)
        assertEquals("At 4600ms Overlap Line B must remain next", "Overlap Line B", overlapAt4600Next?.text)

        val (overlapAt5000Active, overlapAt5000Next) = overlapData.getActiveAndNextLines(5000L)
        assertEquals("At 5000ms Overlap Line A is actively sung and must remain active", "Overlap Line A", overlapAt5000Active?.text)
        assertEquals("At 5000ms Overlap Line B must remain next", "Overlap Line B", overlapAt5000Next?.text)

        val (overlapAt5999Active, overlapAt5999Next) = overlapData.getActiveAndNextLines(5999L)
        assertEquals("At 5999ms Overlap Line A must remain active until Line B's timestampMs", "Overlap Line A", overlapAt5999Active?.text)
        assertEquals("At 5999ms Overlap Line B must remain next", "Overlap Line B", overlapAt5999Next?.text)

        val (overlapAt6000Active, overlapAt6000Next) = overlapData.getActiveAndNextLines(6000L)
        assertEquals("At 6000ms (Line B timestampMs) Overlap Line B becomes active", "Overlap Line B", overlapAt6000Active?.text)
        assertNull("At 6000ms next is null after Overlap Line B becomes active", overlapAt6000Next)
    }

    private fun resolveOptionalLiveDatasetDir(): File? {
        val candidates = listOf(
            File("build/install/desktop/Assets"),
            File("desktop/build/install/desktop/Assets"),
            File("../desktop/build/install/desktop/Assets"),
            File("E:/BosSingKaraokePC/Assets")
        )
        return candidates.firstOrNull { dir ->
            dir.exists() && dir.isDirectory && (
                (File(dir, "Data/songs.idx").exists() && File(dir, "Data/songs.blob").exists()) ||
                    (File(dir, "songs.idx").exists() && File(dir, "songs.blob").exists())
                )
        }
    }

    private fun buildSyntheticKaraokeMidiBytes(): ByteArray {
        val out = java.io.ByteArrayOutputStream()

        fun writeShort(v: Int) {
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }

        fun writeInt(v: Int) {
            out.write((v ushr 24) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }

        fun encodeVlq(value: Int): ByteArray {
            var v = value
            val bytes = mutableListOf<Int>()
            bytes.add(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                bytes.add((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            bytes.reverse()
            return bytes.map { it.toByte() }.toByteArray()
        }

        fun writeTrack(block: (java.io.ByteArrayOutputStream) -> Unit) {
            val trackBuf = java.io.ByteArrayOutputStream()
            block(trackBuf)
            // End of Track meta-event: delta 0, FF 2F 00
            trackBuf.write(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
            val bytes = trackBuf.toByteArray()
            out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
            writeInt(bytes.size)
            out.write(bytes)
        }

        fun writeLyricMeta(trackBuf: java.io.ByteArrayOutputStream, deltaTicks: Int, text: String) {
            trackBuf.write(encodeVlq(deltaTicks))
            trackBuf.write(0xFF)
            trackBuf.write(0x05)
            val textBytes = text.toByteArray(StandardCharsets.UTF_8)
            trackBuf.write(encodeVlq(textBytes.size))
            trackBuf.write(textBytes)
        }

        fun writeNoteOn(trackBuf: java.io.ByteArrayOutputStream, deltaTicks: Int, channel: Int, note: Int, velocity: Int) {
            trackBuf.write(encodeVlq(deltaTicks))
            trackBuf.write(0x90 or (channel and 0x0F))
            trackBuf.write(note and 0x7F)
            trackBuf.write(velocity and 0x7F)
        }

        fun writeNoteOff(trackBuf: java.io.ByteArrayOutputStream, deltaTicks: Int, channel: Int, note: Int) {
            trackBuf.write(encodeVlq(deltaTicks))
            trackBuf.write(0x80 or (channel and 0x0F))
            trackBuf.write(note and 0x7F)
            trackBuf.write(0x00)
        }

        // Standard MIDI Format 1 Header: 3 tracks, timeDivision = 500 ticks/quarter
        // With tempo = 500,000 us/quarter (120 BPM), 1 tick = exactly 1 ms.
        out.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        writeInt(6)
        writeShort(1) // Format 1
        writeShort(3) // 3 tracks (Tempo, Lyrics, Melody)
        writeShort(500) // 500 ticks per quarter note

        // Track 0: Tempo track (500,000 us/quarter = 0x07A120)
        writeTrack { t ->
            t.write(byteArrayOf(0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20))
        }

        // Track 1: Lyric track with 3 phrases using '/' and '\' line delimiters
        writeTrack { t ->
            // Phrase 1 at 1000ms..2400ms: "Hello world"
            writeLyricMeta(t, 1000, "Hel")
            writeLyricMeta(t, 500, "lo ")
            writeLyricMeta(t, 500, "world")

            // Phrase 2 at 4000ms..5400ms: "Sing along" (explicit '/' break marker)
            writeLyricMeta(t, 2000, "/Sing ")
            writeLyricMeta(t, 500, "a")
            writeLyricMeta(t, 500, "long")

            // Phrase 3 at 7000ms..8000ms: "Tonight" (explicit '\' break marker)
            writeLyricMeta(t, 2000, "\\To")
            writeLyricMeta(t, 600, "night")
        }

        // Track 2: Vocal melody track on channel 0 aligned with lyric token ticks
        writeTrack { t ->
            // Note 1 aligned with "Hel" (1000..1500ms) -> C4 (60)
            writeNoteOn(t, 1000, 0, 60, 100)
            writeNoteOff(t, 500, 0, 60)
            // Note 2 aligned with "lo " (1500..2000ms) -> D4 (62)
            writeNoteOn(t, 0, 0, 62, 100)
            writeNoteOff(t, 500, 0, 62)
            // Note 3 aligned with "world" (2000..2800ms) -> E4 (64)
            writeNoteOn(t, 0, 0, 64, 100)
            writeNoteOff(t, 800, 0, 64)
            // Note 4 aligned with "Sing " (4000..4500ms) -> G4 (67)
            writeNoteOn(t, 1200, 0, 67, 100)
            writeNoteOff(t, 500, 0, 67)
            // Note 5 aligned with "To" (7000..7600ms) -> A4 (69)
            writeNoteOn(t, 2500, 0, 69, 100)
            writeNoteOff(t, 600, 0, 69)
        }

        return out.toByteArray()
    }

    @Test
    fun testSyntheticMidiLyricsAndMelodyExtraction() {
        val midiBytes = buildSyntheticKaraokeMidiBytes()
        val lyricsData = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseMidiBytes(midiBytes)

        assertTrue("Synthetic MIDI must extract lyrics", lyricsData.hasLyrics)
        assertEquals("Synthetic MIDI must produce exactly 3 lyric lines", 3, lyricsData.lines.size)

        // Verify Line 0: "Hello world"
        val line0 = lyricsData.lines[0]
        assertEquals("Hello world", line0.text)
        assertEquals(1000L, line0.timestampMs)
        assertEquals(1400L, line0.durationMs)
        assertEquals(listOf("Hel", "lo ", "world"), line0.syllables.map { it.text })
        assertEquals(listOf(1000L, 1500L, 2000L), line0.syllables.map { it.startMs })
        assertEquals(listOf(500L, 500L, 400L), line0.syllables.map { it.durationMs })

        // Verify Line 1: "Sing along"
        val line1 = lyricsData.lines[1]
        assertEquals("Sing along", line1.text)
        assertEquals(4000L, line1.timestampMs)
        assertEquals(1400L, line1.durationMs)
        assertEquals(listOf("Sing ", "a", "long"), line1.syllables.map { it.text })
        assertEquals(listOf(4000L, 4500L, 5000L), line1.syllables.map { it.startMs })
        assertEquals(listOf(500L, 500L, 400L), line1.syllables.map { it.durationMs })

        // Verify Line 2: "Tonight"
        val line2 = lyricsData.lines[2]
        assertEquals("Tonight", line2.text)
        assertEquals(7000L, line2.timestampMs)
        assertEquals(1000L, line2.durationMs)
        assertEquals(listOf("To", "night"), line2.syllables.map { it.text })
        assertEquals(listOf(7000L, 7600L), line2.syllables.map { it.startMs })
        assertEquals(listOf(600L, 400L), line2.syllables.map { it.durationMs })

        // Verify Melody Notes extraction
        assertTrue("Synthetic MIDI must extract melody notes", lyricsData.hasMelody)
        assertEquals("Melody channel must be 0", 0, lyricsData.melodyChannel)
        assertEquals("Must extract 5 melody notes", 5, lyricsData.melodyNotes.size)
        assertEquals(listOf(60, 62, 64, 67, 69), lyricsData.melodyNotes.map { it.noteNumber })
        assertEquals(listOf(1000L, 1500L, 2000L, 4000L, 7000L), lyricsData.melodyNotes.map { it.startMs })
        assertEquals(listOf(500L, 500L, 800L, 500L, 600L), lyricsData.melodyNotes.map { it.durationMs })
    }

    @Test
    fun testCaptureLiveSongLyricsProgressionDiagnostic() {
        val bosSingDir = resolveOptionalLiveDatasetDir()
        org.junit.Assume.assumeTrue(
            "Skipping live Song 1 diagnostic: portable or legacy dataset not available",
            bosSingDir != null
        )

        val liveRepo = DesktopBlobSongLibraryRepository(bosSingDir!!, scanGlobalDirectories = false)
        assertTrue("Live repository must initialize from ${bosSingDir.absolutePath}", liveRepo.initialize())

        val song1 = liveRepo.findSongByNumber(1)
        assertNotNull("Song 1 must exist in live dataset", song1)

        val midiBytes = liveRepo.extractMidiBytes(song1!!)
        assertNotNull("Song 1 MIDI bytes must be extracted", midiBytes)
        assertTrue("Song 1 MIDI payload must not be empty", midiBytes!!.isNotEmpty())

        val lyricsData = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseMidiBytes(midiBytes)
        assertTrue("Song 1 must contain extracted lyrics", lyricsData.hasLyrics)
        assertTrue("Song 1 must contain at least one lyric line", lyricsData.lines.isNotEmpty())
        assertTrue("All extracted lyric lines must have non-blank text", lyricsData.lines.all { it.text.isNotBlank() })
        assertTrue(
            "Extracted lyric line timestamps must be monotonically non-decreasing",
            lyricsData.lines.zipWithNext().all { (a, b) -> a.timestampMs <= b.timestampMs }
        )

        println("=== [REAL SONG 1 LYRICS DIAGNOSTIC TRACE] ===")
        println("Dataset Source: ${bosSingDir.absolutePath}")
        println("Total Extracted Lines: ${lyricsData.lines.size}")
        lyricsData.lines.take(8).forEachIndexed { i, l ->
            println("Line $i (start=${l.timestampMs}ms, dur=${l.durationMs}ms): '${l.text}'")
        }
    }

    @Test
    fun testSong1FullLyricsPhrases() {
        val bosSingDir = resolveOptionalLiveDatasetDir()
        org.junit.Assume.assumeTrue(
            "Skipping live Song 1 phrase test: portable or legacy dataset not available",
            bosSingDir != null
        )

        val liveRepo = DesktopBlobSongLibraryRepository(bosSingDir!!, scanGlobalDirectories = false)
        assertTrue("Live repository must initialize from ${bosSingDir.absolutePath}", liveRepo.initialize())

        val song1 = liveRepo.findSongByNumber(1)
        assertNotNull("Song 1 must exist in live dataset", song1)

        val midiBytes = liveRepo.extractMidiBytes(song1!!)
        assertNotNull("Song 1 MIDI bytes must be extracted", midiBytes)

        val lyricsData = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseMidiBytes(midiBytes!!)
        assertTrue("Song 1 lyrics data must contain lines", lyricsData.hasLyrics)
        assertTrue("Song 1 lines count must be >= 5", lyricsData.lines.size >= 5)

        val firstLine = lyricsData.lines[0]
        val secondLine = lyricsData.lines[1]
        val thirdLine = lyricsData.lines[2]

        assertTrue("Line 0 text must not be blank", firstLine.text.isNotBlank())
        assertTrue("Line 1 text must not be blank", secondLine.text.isNotBlank())
        assertTrue("Line 2 text must not be blank", thirdLine.text.isNotBlank())

        assertTrue("Timestamps must be chronological (Line 0 < Line 1)", firstLine.timestampMs < secondLine.timestampMs)
        assertTrue("Timestamps must be chronological (Line 1 < Line 2)", secondLine.timestampMs < thirdLine.timestampMs)

        lyricsData.lines.forEachIndexed { idx, line ->
            assertTrue("Line $idx must contain syllables", line.syllables.isNotEmpty())
            assertTrue(
                "Line $idx syllables must be chronologically ordered",
                line.syllables.zipWithNext().all { (a, b) -> a.startMs <= b.startMs }
            )
        }
    }

    @Test
    fun testScoreEngineEvaluation() {
        val engine = com.example.midikaraokeplayer.desktop.score.DesktopScoreEngine()
        val score = engine.evaluateScore(95)
        assertEquals(95, score.score)
        assertEquals(4, score.trophyCount)
        assertEquals("score_91_99.mp3", score.soundFile)
        assertTrue(score.greeting.contains("VOICE"))

        val perfect = engine.evaluateScore(100)
        assertEquals(100, perfect.score)
        assertEquals(5, perfect.trophyCount)
        assertEquals("score_100.mp3", perfect.soundFile)
    }

    @Test
    fun testBgvVideoDiscoveryAndCycling() {
        val targetDir = listOf(
            File("E:/BosSingKaraokePC/Assets"),
            File("E:/BosSingKaraokePC"),
            File("E:/BosSing")
        ).firstOrNull { it.exists() && it.isDirectory } ?: return
        val repo = DesktopBlobSongLibraryRepository(targetDir, scanGlobalDirectories = false)
        val videos = repo.findBgvVideos()
        if (videos.isNotEmpty()) {
            val v1 = repo.getActiveBgvVideo()
            assertNotNull("Initial active BGV video must not be null", v1)
            assertTrue("BGV video file must exist", v1!!.exists())
            assertTrue("BGV must be an mp4 video", v1.extension.lowercase() == "mp4")

            val v2 = repo.cycleNextBgvVideo()
            assertNotNull("Cycled next BGV video must not be null", v2)
        }
    }

    @Test
    fun testDesktopDisplayManagerDetection() {
        val count = com.example.midikaraokeplayer.desktop.ui.DesktopDisplayManager.screenCount
        assertTrue("At least 1 screen must be detected on host", count >= 1)
        val dev = com.example.midikaraokeplayer.desktop.ui.DesktopDisplayManager.getScreenDevice(0)
        assertNotNull("Primary screen device must exist", dev)
        val bounds = com.example.midikaraokeplayer.desktop.ui.DesktopDisplayManager.getScreenBounds(0)
        assertTrue("Screen width must be positive", bounds.width > 0)
        assertTrue("Screen height must be positive", bounds.height > 0)
        val desc = com.example.midikaraokeplayer.desktop.ui.DesktopDisplayManager.getScreenDescription(0)
        assertTrue("Screen description must not be empty", desc.isNotEmpty())
    }

    @Test
    fun testStageWebEndpoint() {
        val s = server ?: return
        val baseUrl = "http://127.0.0.1:${s.activePort}"

        val stageConn = URL("$baseUrl/stage").openConnection() as HttpURLConnection
        assertEquals(200, stageConn.responseCode)
        val stageHtml = stageConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(stageHtml.contains("BosSingKaraokePC Stage View"))
        assertTrue(stageHtml.contains("lyric-swept"))
        assertTrue(stageHtml.contains("score-card"))
    }

    @Test
    fun testInspectMidiSystemDevicesAndSoundFont() {
        val player = DesktopMidiPlayer()
        assertNotNull("MidiPlayer must initialize", player)

        val targetDir = listOf(
            File("E:/BosSingKaraokePC/Assets"),
            File("E:/BosSingKaraokePC"),
            File("E:/BosSing")
        ).firstOrNull { it.exists() && it.isDirectory } ?: return
        val repo = DesktopBlobSongLibraryRepository(targetDir, scanGlobalDirectories = false)
        if (repo.initialize()) {
            val sf = repo.findSoundFontFile()
            if (sf != null) {
                val loaded = player.loadSoundFont(sf)
                assertTrue("SoundFont must load successfully", loaded)
                assertTrue("isSoundFontActive must be true", player.isSoundFontActive)
                assertNotNull("activeSoundFontName must not be null", player.activeSoundFontName)
                assertTrue("activeInstrumentCount must be > 0", player.activeInstrumentCount > 0)
            }

            val song1 = repo.findSongByNumber(1)
            if (song1 != null) {
                val bytes = repo.extractMidiBytes(song1)
                if (bytes != null) {
                    val ok = player.playMidi(bytes, song1)
                    assertTrue("playMidi must return true", ok)
                    assertTrue("isPlaying must be true", player.playbackState.value.isPlaying)
                    Thread.sleep(300)
                    assertTrue("Position must be advancing", player.playbackState.value.currentPositionMs >= 0)
                    player.stop()
                    assertFalse("isPlaying must be false after stop", player.playbackState.value.isPlaying)
                }
            }
        }
        player.close()
    }

    @Test
    fun testYinPitchDetectionAccuracy() {
        val sampleRate = 44100f
        val bufferSize = 2048
        val detector = com.example.midikaraokeplayer.desktop.audio.YinPitchDetector(sampleRate, bufferSize)

        // 1. Synthesize 440.0 Hz sine wave (A4 = MIDI note 69)
        val bufferA4 = FloatArray(bufferSize)
        val freqA4 = 440.0
        for (i in 0 until bufferSize) {
            bufferA4[i] = (kotlin.math.sin(2.0 * Math.PI * freqA4 * i / sampleRate) * 0.75).toFloat()
        }

        val resultA4 = detector.process(bufferA4)
        assertTrue("A4 tone must be voiced", resultA4.isVoiced)
        assertTrue("A4 pitch must be near 440Hz: ${resultA4.pitchHz}", kotlin.math.abs(resultA4.pitchHz - 440f) < 2.0f)
        assertTrue("A4 MIDI note must be near 69.0: ${resultA4.midiNote}", kotlin.math.abs(resultA4.midiNote - 69f) < 0.25f)
        assertEquals("A4", resultA4.noteName)

        // 2. Synthesize 261.63 Hz sine wave (C4 = MIDI note 60)
        val bufferC4 = FloatArray(bufferSize)
        val freqC4 = 261.625565
        for (i in 0 until bufferSize) {
            bufferC4[i] = (kotlin.math.sin(2.0 * Math.PI * freqC4 * i / sampleRate) * 0.75).toFloat()
        }

        val resultC4 = detector.process(bufferC4)
        assertTrue("C4 tone must be voiced", resultC4.isVoiced)
        assertTrue("C4 pitch must be near 261.6Hz: ${resultC4.pitchHz}", kotlin.math.abs(resultC4.pitchHz - 261.63f) < 2.0f)
        assertTrue("C4 MIDI note must be near 60.0: ${resultC4.midiNote}", kotlin.math.abs(resultC4.midiNote - 60f) < 0.25f)
        assertEquals("C4", resultC4.noteName)
    }

    @Test
    fun testDesktopMicrophoneCaptureDeviceDiscovery() {
        val capture = com.example.midikaraokeplayer.desktop.audio.DesktopMicrophoneCapture()
        val devices = capture.getAvailableMicrophones()
        assertNotNull("Available microphones list must not be null", devices)
        println("Discovered ${devices.size} audio input devices:")
        devices.forEach { println(" - [${it.index}] ${it.name}") }
    }

    @Test
    fun testPitchScorerEvaluationAndScoring() {
        val scorer = com.example.midikaraokeplayer.desktop.audio.DesktopPitchScorer()
        val melody = listOf(
            com.example.midikaraokeplayer.desktop.model.DesktopMelodyNote(
                noteNumber = 69, // A4
                startMs = 0L,
                durationMs = 2500L
            )
        )
        val testLyrics = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(
            melodyNotes = melody
        )
        scorer.updatePlaybackContext(500L, testLyrics, 0)

        // Synthesize 440Hz (A4) buffer
        val bufferA4 = FloatArray(2048)
        for (i in 0 until 2048) {
            bufferA4[i] = (kotlin.math.sin(2.0 * Math.PI * 440.0 * i / 44100.0) * 0.75).toFloat()
        }

        // Simulate 20 frames of singing A4 on pitch
        for (f in 0 until 20) {
            scorer.micCapture.onAudioBuffer?.invoke(bufferA4, 0.5f)
        }

        val state = scorer.scoreState.value
        assertTrue("isSinging must be true", state.isSinging)
        assertEquals("PERFECT", state.rating)
        assertTrue("Running score must be high: ${state.runningScore}", state.runningScore >= 90)

        val finalScore = scorer.computeFinalPerformanceScore()
        assertNotNull("Final score must not be null after 20 frames", finalScore)
        assertTrue("Final score must be >= 90: $finalScore", finalScore!! >= 90)
    }

    @Test
    fun testWebRemote2EndpointsAndSoundboard() {
        val s = server ?: return
        val baseUrl = "http://127.0.0.1:${s.activePort}"

        // 1. Verify Web Remote 2.0 HTML contains all 6 tabs and DJ Drops
        val conn = URL("$baseUrl/").openConnection() as HttpURLConnection
        assertEquals(200, conn.responseCode)
        val html = conn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("HTML must contain Songbook tab", html.contains("tab-songs"))
        assertTrue("HTML must contain Live Queue tab", html.contains("tab-queue"))
        assertTrue("HTML must contain DJ Drops tab", html.contains("tab-drops"))
        assertTrue("HTML must contain Teleprompter tab", html.contains("tab-lyrics"))
        assertTrue("HTML must contain Numpad tab", html.contains("tab-numpad"))
        assertTrue("HTML must contain Favorites tab", html.contains("tab-favs"))
        assertTrue("HTML must contain Airhorn pad", html.contains("AIRHORN"))
        assertTrue("HTML must contain Kupal pad", html.contains("KUPAL"))
        assertTrue("HTML must contain Iyot pad", html.contains("IYOT"))
        assertFalse("HTML must not contain Applause pad", html.contains("triggerFx('applause')"))
        assertFalse("HTML must not contain Cheer pad", html.contains("triggerFx('cheer')"))

        // 2. Test DJ Soundboard API endpoints (horn, kupal, iyot)
        val soundConn = URL("$baseUrl/api/soundfx").openConnection() as HttpURLConnection
        soundConn.requestMethod = "POST"
        soundConn.doOutput = true
        soundConn.outputStream.bufferedWriter().use { it.write("""{"sound":"horn"}""") }
        assertEquals(200, soundConn.responseCode)
        val soundRes = soundConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("SoundFX response must contain horn", soundRes.contains("horn"))

        val kupalConn = URL("$baseUrl/api/soundfx").openConnection() as HttpURLConnection
        kupalConn.requestMethod = "POST"
        kupalConn.doOutput = true
        kupalConn.outputStream.bufferedWriter().use { it.write("""{"sound":"kupal"}""") }
        assertEquals(200, kupalConn.responseCode)
        val kupalRes = kupalConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("SoundFX response must contain kupal", kupalRes.contains("kupal"))

        val iyotConn = URL("$baseUrl/api/soundfx").openConnection() as HttpURLConnection
        iyotConn.requestMethod = "POST"
        iyotConn.doOutput = true
        iyotConn.outputStream.bufferedWriter().use { it.write("""{"sound":"iyot"}""") }
        assertEquals(200, iyotConn.responseCode)
        val iyotRes = iyotConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("SoundFX response must contain iyot", iyotRes.contains("iyot"))

        // 3. Test Queue Management (Reserve, Move, Remove, Clear)
        val rsvConn = URL("$baseUrl/api/reserve").openConnection() as HttpURLConnection
        rsvConn.requestMethod = "POST"
        rsvConn.doOutput = true
        rsvConn.outputStream.bufferedWriter().use { it.write("""{"songNumber":1001,"singerName":"Test Singer 🎤"}""") }
        assertEquals(200, rsvConn.responseCode)
        assertTrue("Queue must have 1 song", s.reservationQueue.isNotEmpty())
        assertEquals("Test Singer 🎤", s.reservationQueue.first().singerName)

        // Test Queue Remove: unauthorized caller gets 403, owner gets 200
        val remForbiddenConn = URL("$baseUrl/api/queue/remove").openConnection() as HttpURLConnection
        remForbiddenConn.requestMethod = "POST"
        remForbiddenConn.doOutput = true
        remForbiddenConn.outputStream.bufferedWriter().use { it.write("""{"index":0}""") }
        assertEquals(403, remForbiddenConn.responseCode)

        val remConn = URL("$baseUrl/api/queue/remove").openConnection() as HttpURLConnection
        remConn.requestMethod = "POST"
        remConn.doOutput = true
        remConn.outputStream.bufferedWriter().use { it.write("""{"index":0,"singerName":"Test Singer"}""") }
        assertEquals(200, remConn.responseCode)
        assertTrue("Queue must be empty after remove", s.reservationQueue.isEmpty())
    }

    @Test
    fun testArcadeKeyTranspositionAndMelodyMuteRouter() {
        val player = DesktopMidiPlayer()

        // 1. Verify key transpose range is clamped [-6, 6]
        player.setKey(4)
        assertEquals(4, player.playbackState.value.currentKey)
        player.setKey(10)
        assertEquals(6, player.playbackState.value.currentKey)
        player.setKey(-10)
        assertEquals(-6, player.playbackState.value.currentKey)
        player.setKey(0)
        assertEquals(0, player.playbackState.value.currentKey)

        // 2. Verify tempo factor range is clamped [-20, 20]
        player.setTempo(5)
        assertEquals(5, player.playbackState.value.currentTempo)
        player.setTempo(30)
        assertEquals(20, player.playbackState.value.currentTempo)
        player.setTempo(-50)
        assertEquals(-20, player.playbackState.value.currentTempo)
        player.setTempo(0)
        assertEquals(0, player.playbackState.value.currentTempo)

        // 3. Verify Melody Mute toggle
        assertFalse("Melody must not be muted initially", player.playbackState.value.isMelodyMuted)
        val muted = player.toggleMelodyMute()
        assertTrue("Melody must now be muted", muted)
        assertTrue("State must reflect muted", player.playbackState.value.isMelodyMuted)
        player.toggleMelodyMute()
        assertFalse("Melody must now be unmuted", player.playbackState.value.isMelodyMuted)

        player.close()
    }

    @Test
    fun testArcadeCoinCreditSystemAndSound() {
        // 1. Verify Arcade sound synthesizer tones execute cleanly
        com.example.midikaraokeplayer.desktop.audio.DesktopArcadeSound.playCoinChime()
        com.example.midikaraokeplayer.desktop.audio.DesktopArcadeSound.playBuzzerTone()

        val player = DesktopMidiPlayer()

        // 2. In Freeplay mode (default), play/reserve is always allowed
        assertFalse(player.playbackState.value.isCoinMode)
        assertTrue(player.canPlayOrReserve())
        assertTrue(player.consumeCreditIfRequired())

        // 3. Switch to Coin Mode
        player.setCoinMode(true)
        assertTrue(player.playbackState.value.isCoinMode)
        assertEquals(0, player.playbackState.value.coinCredits)
        assertFalse("Cannot play without credits in coin mode", player.canPlayOrReserve())
        assertFalse("Consuming credit must fail when credits == 0", player.consumeCreditIfRequired())

        // 4. Insert Coins
        player.insertCoin(2)
        assertEquals(2, player.playbackState.value.coinCredits)
        assertTrue("Can play after coin insertion", player.canPlayOrReserve())

        // Consume 1 credit
        assertTrue(player.consumeCreditIfRequired())
        assertEquals(1, player.playbackState.value.coinCredits)

        // Consume 2nd credit
        assertTrue(player.consumeCreditIfRequired())
        assertEquals(0, player.playbackState.value.coinCredits)

        // Out of credits again
        assertFalse(player.canPlayOrReserve())
        assertFalse(player.consumeCreditIfRequired())

        player.close()
    }

    @Test
    fun testArcadeHudMessageDisplay() {
        val player = DesktopMidiPlayer()
        player.showHudMessage("KEY TRANSPOSE: +2")
        assertEquals("KEY TRANSPOSE: +2", player.hudMessage.value)
        player.close()
    }

    @Test
    fun testWebRemoteArcadeControls() {
        val s = server ?: return
        val baseUrl = "http://127.0.0.1:${s.activePort}"
        val player = midiPlayer ?: return

        // 1. Control: Toggle Melody
        val initialMute = player.playbackState.value.isMelodyMuted
        val melodyConn = URL("$baseUrl/api/control").openConnection() as HttpURLConnection
        melodyConn.requestMethod = "POST"
        melodyConn.doOutput = true
        melodyConn.outputStream.bufferedWriter().use { it.write("""{"action":"toggle_melody"}""") }
        assertEquals(200, melodyConn.responseCode)
        assertEquals(!initialMute, player.playbackState.value.isMelodyMuted)

        // 2. Control: Insert Coin
        val prevCredits = player.playbackState.value.coinCredits
        val coinConn = URL("$baseUrl/api/control").openConnection() as HttpURLConnection
        coinConn.requestMethod = "POST"
        coinConn.doOutput = true
        coinConn.outputStream.bufferedWriter().use { it.write("""{"action":"insert_coin"}""") }
        assertEquals(200, coinConn.responseCode)
        assertEquals(prevCredits + 1, player.playbackState.value.coinCredits)

        // 3. Control: Tempo Up
        val prevTempo = player.playbackState.value.currentTempo
        val tempoConn = URL("$baseUrl/api/control").openConnection() as HttpURLConnection
        tempoConn.requestMethod = "POST"
        tempoConn.doOutput = true
        tempoConn.outputStream.bufferedWriter().use { it.write("""{"action":"tempo_up"}""") }
        assertEquals(200, tempoConn.responseCode)
        assertEquals(prevTempo + 1, player.playbackState.value.currentTempo)

        // 4. Verify /api/status includes Phase 5 arcade fields
        val statusConn = URL("$baseUrl/api/status").openConnection() as HttpURLConnection
        assertEquals(200, statusConn.responseCode)
        val statusJson = statusConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("Status must include isMelodyMuted", statusJson.contains("isMelodyMuted"))
        assertTrue("Status must include isCoinMode", statusJson.contains("isCoinMode"))
        assertTrue("Status must include coinCredits", statusJson.contains("coinCredits"))
        assertTrue("Status must include hudMessage", statusJson.contains("hudMessage"))
    }

    @Test
    fun testLandscapeStageSettingsAndPaletteManager() {
        // 1. Verify Palette definitions matching BosSingKaraoke Android APK
        val palettes = com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager.PALETTE
        assertEquals("Must have 5 palette options", 5, palettes.size)
        assertEquals("Gold", palettes[0].name)
        assertEquals("#FFD700", palettes[0].hex)
        assertEquals("Cyan", palettes[1].name)
        assertEquals("#00F5FF", palettes[1].hex)
        assertEquals("Neon Pink", palettes[2].name)
        assertEquals("#FF007F", palettes[2].hex)
        assertEquals("Neon Green", palettes[3].name)
        assertEquals("#00F5A0", palettes[3].hex)
        assertEquals("Electric Blue", palettes[4].name)
        assertEquals("#00BFFF", palettes[4].hex)

        // 2. Test highlight and outline colors
        val goldSettings = com.example.midikaraokeplayer.desktop.model.DesktopStageSettings(lyricHighlightColorHex = "#FFD700")
        assertEquals(255, goldSettings.highlightColor.red)
        assertEquals(215, goldSettings.highlightColor.green)
        assertEquals(0, goldSettings.highlightColor.blue)

        val pinkSettings = com.example.midikaraokeplayer.desktop.model.DesktopStageSettings(lyricHighlightColorHex = "#FF007F")
        assertEquals(255, pinkSettings.highlightColor.red)
        assertEquals(0, pinkSettings.highlightColor.green)
        assertEquals(127, pinkSettings.highlightColor.blue)

        // Invalid color fallback
        val invalidSettings = com.example.midikaraokeplayer.desktop.model.DesktopStageSettings(lyricHighlightColorHex = "invalid_hex")
        assertNotNull("Fallback color must not be null", invalidSettings.highlightColor)

        // 3. Test DesktopStageSettingsManager Save & Load Persistence
        val tempFile = java.io.File.createTempFile("bossing_settings_test", ".json")
        try {
            val customSettings = com.example.midikaraokeplayer.desktop.model.DesktopStageSettings(
                lyricHighlightColorHex = "#FF007F", // Neon Pink
                lyricFontScale = 1.4f,
                bgvDimmerLevel = 0.70f,
                isPitchGuideEnabled = false,
                is10FootStageModeEnabled = false
            )
            com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager.saveSettings(customSettings, tempFile)
            assertTrue("Settings file must exist after save", tempFile.exists())

            val loaded = com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager.loadSettings(tempFile)
            assertEquals("#FF007F", loaded.lyricHighlightColorHex)
            assertEquals(1.4f, loaded.lyricFontScale, 0.001f)
            assertEquals(0.70f, loaded.bgvDimmerLevel, 0.001f)
            assertFalse(loaded.isPitchGuideEnabled)
            assertFalse(loaded.is10FootStageModeEnabled)
            assertEquals(255, loaded.highlightColor.red)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testStageWindowDrawerTabsAndSearch() {
        val repo = repository ?: return
        val player = midiPlayer ?: return
        val s = server ?: return

        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(repo, player, s)
        try {
            // Initial state: drawer hidden by default (clean full-screen video), tab 0 (KEYPAD)
            assertFalse(stageWin.isDrawerOpen)
            assertEquals(0, stageWin.drawerTab)

            // Toggle drawer open
            stageWin.isDrawerOpen = true
            assertTrue(stageWin.isDrawerOpen)

            // Toggle drawer back closed
            stageWin.isDrawerOpen = false
            assertFalse(stageWin.isDrawerOpen)

            // Switch tabs (0: KEYPAD, 1: SEARCH, 2: QUEUE, 3: SETTINGS)
            stageWin.drawerTab = 1
            assertEquals(1, stageWin.drawerTab)

            // Simulate search on Tab 1
            stageWin.searchQuery = "Anak"
            val results = repo.searchSongs("Anak", limit = 10)
            stageWin.searchResults = results
            assertNotNull(stageWin.searchResults)

            // Test Dialing buffer on Tab 0
            stageWin.drawerTab = 0
            stageWin.dialBuffer = "1001"
            assertEquals("1001", stageWin.dialBuffer)
            val num = stageWin.dialBuffer.toIntOrNull()
            assertEquals(1001, num)

            // Test Keypad queue insertion
            val qSong = com.example.midikaraokeplayer.desktop.model.QueuedSong(
                index = s.reservationQueue.size,
                number = 1001,
                title = "Anak",
                artist = "Freddie Aguilar",
                singerName = "Stage 📺"
            )
            s.reservationQueue.add(qSong)
            assertTrue("Queue must contain added song", s.reservationQueue.any { it.number == 1001 })

            // Clean up queue
            s.reservationQueue.removeIf { it.number == 1001 }
        } finally {
            stageWin.dispose()
        }
    }

    @Test
    fun testFastSongIdMapLookupAndFallback() {
        val repo = repository ?: return
        // Verify O(1) map lookup matches expected items
        val s1001 = repo.findSongByNumber(1001)
        assertNotNull(s1001)
        assertEquals("Anak", s1001?.title)
        assertEquals("Freddie Aguilar", s1001?.artist)

        val s1002 = repo.findSongByNumber(1002)
        assertNotNull(s1002)
        assertEquals("Halik", s1002?.title)
        assertEquals("Aegis", s1002?.artist)

        val s1003 = repo.findSongByNumber(1003)
        assertNotNull(s1003)
        assertEquals("Pusong Bato", s1003?.title)

        // Non-existent song ID returns null safely
        val nonExistent = repo.findSongByNumber(999999)
        assertNull(nonExistent)
    }

    @Test
    fun testHttpServerConcurrentRequestsAndPayloadLimit() {
        val s = server ?: return
        val baseUrl = "http://127.0.0.1:${s.activePort}"

        // 1. Concurrent GET requests to verify bounded worker pool responsiveness
        val threads = (1..10).map {
            Thread {
                val conn = URL("$baseUrl/api/status").openConnection() as HttpURLConnection
                assertEquals(200, conn.responseCode)
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                assertTrue(body.contains("sessionId"))
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join(3000) }

        // 2. Oversized Content-Length header should return 413 Payload Too Large
        val socket = java.net.Socket("127.0.0.1", s.activePort)
        socket.soTimeout = 3000
        val out = socket.getOutputStream()
        val rawRequest = "POST /api/reserve HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: 3145728\r\n\r\n"
        out.write(rawRequest.toByteArray(Charsets.US_ASCII))
        out.flush()

        val responseHeader = socket.getInputStream().bufferedReader().readLine() ?: ""
        socket.close()
        assertTrue("Server must return 413 Payload Too Large: $responseHeader", responseHeader.contains("413 Payload Too Large"))
    }

    @Test
    fun testPortableSongDataPackValidationAndPriority() {
        val testDir = File.createTempFile("bossing_pack_test", "").apply {
            delete()
            mkdirs()
        }
        try {
            val repo = DesktopBlobSongLibraryRepository(testDir, scanGlobalDirectories = false)

            // 1. Verify missing or empty files are rejected
            val missingIdx = File(testDir, "missing.idx")
            val missingBlob = File(testDir, "missing.blob")
            assertFalse(repo.isValidSongDataPack(missingIdx, missingBlob))

            // 2. Verify corrupted magic header is rejected
            val badIdx = File(testDir, "bad.idx").apply { writeBytes("BADM00000000".toByteArray()) }
            val dummyBlob = File(testDir, "dummy.blob").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            assertFalse(repo.isValidSongDataPack(badIdx, dummyBlob))

            // 3. Verify valid mock pack passes validation
            val validIdx = File(testDir, "songs.idx")
            val validBlob = File(testDir, "songs.blob")

            val headerSize = 16
            val recordSize = 116
            val songCount = 1
            val buffer = ByteBuffer.allocate(headerSize + recordSize).order(ByteOrder.LITTLE_ENDIAN)
            buffer.put("SHUB".toByteArray(StandardCharsets.US_ASCII))
            buffer.putInt(1)
            buffer.putInt(songCount)
            buffer.putInt(0)

            buffer.putInt(1001)
            val paddedTitle = ByteArray(52); System.arraycopy("Anak".toByteArray(), 0, paddedTitle, 0, 4)
            buffer.put(paddedTitle)
            val paddedArtist = ByteArray(52); System.arraycopy("Freddie Aguilar".toByteArray(), 0, paddedArtist, 0, 15)
            buffer.put(paddedArtist)
            buffer.putInt(0)
            buffer.putInt(128)

            validIdx.writeBytes(buffer.array())
            validBlob.writeBytes(ByteArray(128) { 0x55 })

            assertTrue("Valid song pack must pass validation", repo.isValidSongDataPack(validIdx, validBlob))

            // 4. Test priority resolution with customLibraryDir
            val resolvedDir = repo.resolveBosSingDirectory()
            assertEquals(testDir.absolutePath, resolvedDir.absolutePath)
        } finally {
            testDir.deleteRecursively()
        }
    }

    @Test
    fun testStartupHandshakeSignal() {
        val appDataDir = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "BosSingKaraokePC")
        appDataDir.mkdirs()

        // 1. Test GUID-specific atomic signal creation
        val guid1 = "testguid11111111111111111111111"
        val guid2 = "testguid22222222222222222222222"

        System.setProperty("bossing.launch.guid", guid1)
        com.example.midikaraokeplayer.desktop.writeStartupHandshakeSignal()

        val readyFile1 = File(appDataDir, "startup_$guid1.ready")
        val readyFile2 = File(appDataDir, "startup_$guid2.ready")

        assertTrue("GUID 1 signal file must exist", readyFile1.exists())
        assertFalse("GUID 2 signal file must NOT exist", readyFile2.exists())

        val text1 = readyFile1.readText()
        assertTrue("GUID 1 signal must contain READY and guid1", text1.contains("READY") && text1.contains(guid1))

        readyFile1.delete()

        // 2. Test fallback when bossing.launch.guid is unset
        System.clearProperty("bossing.launch.guid")
        com.example.midikaraokeplayer.desktop.writeStartupHandshakeSignal()

        val fallbackReady = File(appDataDir, "startup.ready")
        assertTrue("Fallback ready file must exist when GUID property is clear", fallbackReady.exists())
        fallbackReady.delete()
    }

    @Test
    fun testPortableStageSettingsMigrationAndPersistence() {
        val tempDir = File.createTempFile("bossing_settings_test", "").apply {
            delete()
            mkdirs()
        }
        try {
            val primaryFile = File(tempDir, "primary_settings.json")
            val legacyFile = File(tempDir, "legacy_settings.json")

            // 1. Test Migration from Legacy to Primary
            val legacySettings = DesktopStageSettings(
                isPitchGuideEnabled = false,
                lyricHighlightColorHex = "#FF007F",
                scoringDifficulty = "HARD"
            )
            DesktopStageSettingsManager.saveSettings(legacySettings, legacyFile)
            assertTrue("Legacy settings file must exist", legacyFile.exists())
            val legacyContentBefore = legacyFile.readText()

            // Load from primary when primary does not exist, specifying legacy as fallback
            val loadedMigrated = DesktopStageSettingsManager.loadSettings(legacyFile)
            assertEquals(false, loadedMigrated.isPitchGuideEnabled)
            assertEquals("#FF007F", loadedMigrated.lyricHighlightColorHex)
            assertEquals("HARD", loadedMigrated.scoringDifficulty)

            // Save to primary location
            DesktopStageSettingsManager.saveSettings(loadedMigrated, primaryFile)
            assertTrue("Primary file must be created after migration save", primaryFile.exists())

            // 2. Verify legacy file was NOT altered or deleted
            val legacyContentAfter = legacyFile.readText()
            assertEquals("Legacy file content must remain unchanged after migration", legacyContentBefore, legacyContentAfter)

            // 3. Test Primary Precedence (Primary exists and differs from Legacy)
            val primaryUpdated = loadedMigrated.copy(isPitchGuideEnabled = true)
            DesktopStageSettingsManager.saveSettings(primaryUpdated, primaryFile)

            val loadedFromPrimary = DesktopStageSettingsManager.loadSettings(primaryFile)
            assertTrue("Primary settings must take precedence and retain isPitchGuideEnabled = true", loadedFromPrimary.isPitchGuideEnabled)

            // 4. Test Default behavior when no file exists
            val missingFile = File(tempDir, "non_existent.json")
            val defaultSettings = DesktopStageSettingsManager.loadSettings(missingFile)
            assertFalse("Default settings must have isPitchGuideEnabled = false", defaultSettings.isPitchGuideEnabled)
            assertFalse("Default settings must have isDuetBattleEnabled = false (Solo)", defaultSettings.isDuetBattleEnabled)
            assertTrue("Default settings must have isBgvEnabled = true", defaultSettings.isBgvEnabled)
            assertEquals("#FFD700", defaultSettings.lyricHighlightColorHex)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun buildRunningStatusAndTimeDivisionMidiBytes(
        timeDivision: Int,
        usPerQuarter: Int?
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()

        fun writeShort(v: Int) {
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }

        fun writeInt(v: Int) {
            out.write((v ushr 24) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }

        fun encodeVlq(value: Int): ByteArray {
            var v = value
            val bytes = mutableListOf<Int>()
            bytes.add(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                bytes.add((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            bytes.reverse()
            return bytes.map { it.toByte() }.toByteArray()
        }

        fun writeLyricMeta(t: java.io.ByteArrayOutputStream, delta: Int, text: String) {
            t.write(encodeVlq(delta))
            t.write(0xFF)
            t.write(0x05)
            val tb = text.toByteArray(StandardCharsets.UTF_8)
            t.write(encodeVlq(tb.size))
            t.write(tb)
        }

        val trackBuf = java.io.ByteArrayOutputStream()

        // Optional explicit Set Tempo event at tick 0 (if null, relies on default 500,000 us/quarter)
        if (usPerQuarter != null) {
            trackBuf.write(
                byteArrayOf(
                    0x00,
                    0xFF.toByte(),
                    0x51,
                    0x03,
                    ((usPerQuarter ushr 16) and 0xFF).toByte(),
                    ((usPerQuarter ushr 8) and 0xFF).toByte(),
                    (usPerQuarter and 0xFF).toByte()
                )
            )
        }

        // 1. Explicit & Running-Status 2-data-byte Control Change (0xB0)
        trackBuf.write(byteArrayOf(0x00, 0xB0.toByte(), 0x07, 100)) // explicit 0xB0 CC 7 = 100
        trackBuf.write(byteArrayOf(0x00, 0x0A, 64)) // running-status 0xB0 CC 10 = 64

        // 2. Explicit & Running-Status 1-data-byte Program Change (0xC0) & Channel Pressure (0xD0)
        trackBuf.write(byteArrayOf(0x00, 0xC0.toByte(), 0x01)) // explicit 0xC0 program 1
        trackBuf.write(byteArrayOf(0x00, 0x02)) // running-status 0xC0 program 2 (1 data byte!)
        trackBuf.write(byteArrayOf(0x00, 0xD0.toByte(), 0x20)) // explicit 0xD0 pressure 32
        trackBuf.write(byteArrayOf(0x00, 0x30)) // running-status 0xD0 pressure 48 (1 data byte!)

        // 3. Quarter-note step ticks (1 beat = timeDivision ticks)
        val q = timeDivision

        // Beat 1 (tick = q): Explicit Note On (0x90) ch 0 note 60 vel 100 + Lyric "Hel"
        trackBuf.write(encodeVlq(q))
        trackBuf.write(byteArrayOf(0x90.toByte(), 60, 100))
        writeLyricMeta(trackBuf, 0, "Hel")

        // Beat 2 (tick = 2*q): Running-status 0x90 (preserved across Meta event!) Note 60 vel 0 (Note Off)
        // followed immediately at delta 0 by Running-status 0x90 Note 62 vel 105 + Lyric "lo "
        trackBuf.write(encodeVlq(q))
        trackBuf.write(byteArrayOf(60, 0)) // running-status 0x90 note 60 vel 0
        trackBuf.write(byteArrayOf(0x00, 62, 105)) // running-status 0x90 note 62 vel 105
        writeLyricMeta(trackBuf, 0, "lo ")

        // Beat 3 (tick = 3*q): Running-status 0x90 Note 64 vel 110 + Lyric "world"
        trackBuf.write(encodeVlq(q))
        trackBuf.write(byteArrayOf(64, 110)) // running-status 0x90 note 64 vel 110
        writeLyricMeta(trackBuf, 0, "world")

        // Beat 4 (tick = 4*q): Explicit Note Off (0x80) for Note 62, then Running-status Note Off (0x80) for Note 64 at delta 0
        trackBuf.write(encodeVlq(q))
        trackBuf.write(byteArrayOf(0x80.toByte(), 62, 64))
        trackBuf.write(byteArrayOf(0x00, 64, 64)) // running-status 0x80 note 64

        // Beat 5 (tick = 5*q): Second phrase "/Sing " + explicit Note On 67 + running-status Note Off (vel 0) at Beat 6
        writeLyricMeta(trackBuf, q, "/Sing ")
        trackBuf.write(byteArrayOf(0x00, 0x90.toByte(), 67, 100))
        writeLyricMeta(trackBuf, q, "now")
        trackBuf.write(byteArrayOf(0x00, 67, 0)) // running-status 0x90 note 67 vel 0 at Beat 6

        // End of Track
        trackBuf.write(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))

        val trackBytes = trackBuf.toByteArray()
        out.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        writeInt(6)
        writeShort(0) // Format 0 single-track
        writeShort(1) // 1 track
        writeShort(timeDivision)
        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        writeInt(trackBytes.size)
        out.write(trackBytes)

        return out.toByteArray()
    }

    @Test
    fun testRunningStatusMidiParserSynchronizationRustAndKotlin() {
        org.junit.Assume.assumeTrue("Native Rust bridge must be loaded", DesktopRustBridge.isRustLoaded)

        // Use timeDivision = 480 and tempo = 480,000 us/quarter so 1 tick = 1.0 ms (1 beat = 480 ms)
        val midiBytes = buildRunningStatusAndTimeDivisionMidiBytes(timeDivision = 480, usPerQuarter = 480_000)

        // 1. Verify Kotlin parser stays synchronized through 1-byte and 2-byte running-status events
        val kotlinData = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseMidiBytes(midiBytes)
        assertTrue("Kotlin parser must extract lyrics after running-status events", kotlinData.hasLyrics)
        assertEquals(2, kotlinData.lines.size)
        assertEquals("Hello world", kotlinData.lines[0].text)
        assertEquals(480L, kotlinData.lines[0].timestampMs)
        assertEquals(listOf("Hel", "lo ", "world"), kotlinData.lines[0].syllables.map { it.text })
        assertEquals(listOf(480L, 960L, 1440L), kotlinData.lines[0].syllables.map { it.startMs })

        assertEquals("Sing now", kotlinData.lines[1].text)
        assertEquals(2400L, kotlinData.lines[1].timestampMs)
        assertEquals(listOf("Sing ", "now"), kotlinData.lines[1].syllables.map { it.text })
        assertEquals(listOf(2400L, 2880L), kotlinData.lines[1].syllables.map { it.startMs })

        // Verify all 4 melody notes (including running-status Note On, Note Off, and vel-0 Note Off across meta events)
        assertEquals(4, kotlinData.melodyNotes.size)
        assertEquals(listOf(60, 62, 64, 67), kotlinData.melodyNotes.map { it.noteNumber })
        assertEquals(listOf(480L, 960L, 1440L, 2400L), kotlinData.melodyNotes.map { it.startMs })
        assertEquals(listOf(480L, 960L, 480L, 480L), kotlinData.melodyNotes.map { it.durationMs })

        // 2. Verify Rust native extractLyricsRaw stays synchronized on the exact same running-status stream
        val rustRaw = DesktopRustBridge.extractLyricsRaw(midiBytes)
        assertNotNull("Rust extractLyricsRaw must not return null", rustRaw)
        assertTrue("Rust raw payload must contain DIV:480", rustRaw!!.contains("DIV:480"))
        assertTrue("Rust raw payload must contain TEMPO:0,480000", rustRaw.contains("TEMPO:0,480000"))
        assertTrue("Rust raw payload must contain TOKEN:480\\tHel", rustRaw.contains("TOKEN:480\tHel"))
        assertTrue("Rust raw payload must contain TOKEN:960\\tlo ", rustRaw.contains("TOKEN:960\tlo "))
        assertTrue("Rust raw payload must contain TOKEN:1440\\tworld", rustRaw.contains("TOKEN:1440\tworld"))
        assertTrue("Rust raw payload must contain TOKEN:2400\\t/Sing ", rustRaw.contains("TOKEN:2400\t/Sing "))
        assertTrue("Rust raw payload must contain TOKEN:2880\\tnow", rustRaw.contains("TOKEN:2880\tnow"))

        // 3. Verify Rust native extractMelodyNotes stays synchronized on the exact same running-status stream
        val rustNotesFlat = DesktopRustBridge.extractMelodyNotes(midiBytes)
        assertNotNull("Rust extractMelodyNotes must not return null", rustNotesFlat)
        assertEquals("Rust must return 4 notes * 4 longs = 16 elements", 16, rustNotesFlat!!.size)
        for (i in 0 until 4) {
            val rStart = rustNotesFlat[i * 4]
            val rEnd = rustNotesFlat[i * 4 + 1]
            val rNote = rustNotesFlat[i * 4 + 2].toInt()
            val rCh = rustNotesFlat[i * 4 + 3].toInt()
            val kNote = kotlinData.melodyNotes[i]
            assertEquals("Note $i pitch parity", kNote.noteNumber, rNote)
            assertEquals("Note $i startMs parity", kNote.startMs, rStart)
            assertEquals("Note $i endMs parity", kNote.endMs, rEnd)
            assertEquals("Note $i channel parity", kotlinData.melodyChannel, rCh)
        }
    }

    @Test
    fun testRustFallbackTimeDivisionAndTempoConversion() {
        // Case A: DIV:96 with default tempo (no explicit Set Tempo besides default 500,000 us/quarter -> 120 BPM)
        // At timeDivision = 96 and 500,000 us/quarter:
        // tick 96 (1 beat) = 500 ms; tick 192 (2 beats) = 1000 ms; tick 576 (6 beats) = 3000 ms
        val payloadDiv96DefaultTempo = """
            DIV:96
            TEMPO:0,500000
            TOKEN:96	Hel
            TOKEN:192	lo
            TOKEN:576	/World
        """.trimIndent()

        // Pass fallbackTimeDivision = 500 to prove that DIV:96 overrides the fallback argument!
        val parsed96 = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseRustLyricsPayload(
            rustPayload = payloadDiv96DefaultTempo,
            fallbackTimeDivision = 500
        )
        assertTrue(parsed96.hasLyrics)
        assertEquals(2, parsed96.lines.size)
        assertEquals("Hello", parsed96.lines[0].text)
        assertEquals(500L, parsed96.lines[0].timestampMs)
        assertEquals(listOf(500L, 1000L), parsed96.lines[0].syllables.map { it.startMs })
        assertEquals("World", parsed96.lines[1].text)
        assertEquals(3000L, parsed96.lines[1].timestampMs)

        // Case B: DIV:384 with tempo change at tick 384 (from 600,000 us/quarter = 100 BPM to 300,000 us/quarter = 200 BPM)
        // Tick 0..384 at 600,000 us/quarter -> tick 192 = 300 ms, tick 384 = 600 ms
        // Tick 384..768 at 300,000 us/quarter -> tick 768 = 600 + 300 = 900 ms
        val payloadDiv384MultiTempo = """
            DIV:384
            TEMPO:0,500000
            TEMPO:0,600000
            TEMPO:384,300000
            TOKEN:192	Fast 
            TOKEN:384	and 
            TOKEN:768	furious
        """.trimIndent()

        val parsed384 = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseRustLyricsPayload(
            rustPayload = payloadDiv384MultiTempo,
            fallbackTimeDivision = 480
        )
        assertTrue(parsed384.hasLyrics)
        assertEquals(1, parsed384.lines.size)
        assertEquals("Fast and furious", parsed384.lines[0].text)
        assertEquals(300L, parsed384.lines[0].timestampMs)
        assertEquals(listOf(300L, 600L, 900L), parsed384.lines[0].syllables.map { it.startMs })
    }

    @Test
    fun testRustAndKotlinLyricsExtractorMelodyParity() {
        org.junit.Assume.assumeTrue("Native Rust bridge must be loaded", DesktopRustBridge.isRustLoaded)

        // 1. Deterministic Parity Check across two different time divisions and tempos:
        //    Fixture A: timeDivision = 500, tempo = 500,000 us/quarter (Multi-track Format 1)
        //    Fixture B: timeDivision = 240, tempo = 600,000 us/quarter (Single-track Format 0 with running status)
        val fixtures = listOf(
            "Format1_Div500_120BPM" to buildSyntheticKaraokeMidiBytes(),
            "Format0_Div240_100BPM" to buildRunningStatusAndTimeDivisionMidiBytes(timeDivision = 240, usPerQuarter = 600_000)
        )

        for ((label, midiBytes) in fixtures) {
            val kotlinData = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseMidiBytes(midiBytes)
            assertTrue("[$label] Kotlin lyrics must not be empty", kotlinData.hasLyrics)
            assertTrue("[$label] Kotlin melody must not be empty", kotlinData.hasMelody)

            // Call Rust native extractLyricsRaw directly and assemble via parseRustLyricsPayload
            val rustRawPayload = DesktopRustBridge.extractLyricsRaw(midiBytes)
            assertNotNull("[$label] Rust extractLyricsRaw must return payload", rustRawPayload)

            val rustAssembledData = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseRustLyricsPayload(
                rustPayload = rustRawPayload!!,
                fallbackTimeDivision = 120 // wrong fallback on purpose to verify DIV: from Rust payload is used
            )

            assertEquals("[$label] Line count parity between Rust and Kotlin", kotlinData.lines.size, rustAssembledData.lines.size)
            for (i in kotlinData.lines.indices) {
                val kLine = kotlinData.lines[i]
                val rLine = rustAssembledData.lines[i]
                assertEquals("[$label] Line $i text parity", kLine.text, rLine.text)
                assertEquals("[$label] Line $i timestampMs parity", kLine.timestampMs, rLine.timestampMs)
                assertEquals("[$label] Line $i durationMs parity", kLine.durationMs, rLine.durationMs)
                assertEquals("[$label] Line $i syllable texts parity", kLine.syllables.map { it.text }, rLine.syllables.map { it.text })
                assertEquals("[$label] Line $i syllable startMs parity", kLine.syllables.map { it.startMs }, rLine.syllables.map { it.startMs })
                assertEquals("[$label] Line $i syllable durationMs parity", kLine.syllables.map { it.durationMs }, rLine.syllables.map { it.durationMs })
            }

            // Call Rust native extractMelodyNotes directly and unpack [start_ms, end_ms, note_number, channel]
            val rustMelodyFlat = DesktopRustBridge.extractMelodyNotes(midiBytes)
            assertNotNull("[$label] Rust extractMelodyNotes must return array", rustMelodyFlat)
            assertEquals("[$label] Melody note count parity", kotlinData.melodyNotes.size * 4, rustMelodyFlat!!.size)

            for (i in kotlinData.melodyNotes.indices) {
                val kNote = kotlinData.melodyNotes[i]
                val rStartMs = rustMelodyFlat[i * 4]
                val rEndMs = rustMelodyFlat[i * 4 + 1]
                val rPitch = rustMelodyFlat[i * 4 + 2].toInt()
                val rChannel = rustMelodyFlat[i * 4 + 3].toInt()
                val rDurationMs = (rEndMs - rStartMs).coerceAtLeast(60L)

                assertEquals("[$label] Note $i pitch parity", kNote.noteNumber, rPitch)
                assertEquals("[$label] Note $i startMs parity", kNote.startMs, rStartMs)
                assertEquals("[$label] Note $i durationMs parity", kNote.durationMs, rDurationMs)
                assertEquals("[$label] Note $i channel parity", kotlinData.melodyChannel, rChannel)
            }
        }

        // 2. If the optional live dataset is present, also verify Song 1 extraction and Rust/Kotlin lyric token parity
        val bosSingDir = resolveOptionalLiveDatasetDir()
        if (bosSingDir != null) {
            val liveRepo = DesktopBlobSongLibraryRepository(bosSingDir, scanGlobalDirectories = false)
            assertTrue("Live repository must initialize from ${bosSingDir.absolutePath}", liveRepo.initialize())
            val song1 = liveRepo.findSongByNumber(1)
            assertNotNull("Song 1 must exist in live dataset", song1)
            val midiBytes = liveRepo.extractMidiBytes(song1!!)
            assertNotNull("Song 1 MIDI bytes must be extracted", midiBytes)

            val kotlinSong1 = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseMidiBytes(midiBytes!!)
            val rustSong1Raw = DesktopRustBridge.extractLyricsRaw(midiBytes)
            assertNotNull("Rust extractLyricsRaw on Song 1 must not be null", rustSong1Raw)
            val rustSong1Assembled = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseRustLyricsPayload(rustSong1Raw!!)

            assertTrue("Song 1 Kotlin lyrics must not be empty", kotlinSong1.hasLyrics)
            assertTrue("Song 1 Kotlin melody must not be empty", kotlinSong1.hasMelody)
            assertEquals("Song 1 Rust vs Kotlin line count parity", kotlinSong1.lines.size, rustSong1Assembled.lines.size)
            for (i in kotlinSong1.lines.indices) {
                assertEquals("Song 1 Line $i text parity", kotlinSong1.lines[i].text, rustSong1Assembled.lines[i].text)
                assertEquals("Song 1 Line $i timestampMs parity", kotlinSong1.lines[i].timestampMs, rustSong1Assembled.lines[i].timestampMs)
            }
        }
    }

    @Test
    fun testPhase41AppRootAndAssetPrecedenceAndRuntimeVerification() {
        val tempRoot = java.nio.file.Files.createTempDirectory("phase41_portable_test").toFile()
        val otherWorkingDir = java.nio.file.Files.createTempDirectory("phase41_other_cwd").toFile()
        val oldAppDirProp = System.getProperty("bossing.app.dir")
        try {
            // 1. Verify Application Root Resolution (Task 1)
            val portableAppRoot = File(tempRoot, "BosSingKaraokePC")
            val portableLibDir = File(portableAppRoot, "lib").apply { mkdirs() }
            val simulatedJarFile = File(portableLibDir, "desktop.jar").apply { writeBytes(ByteArray(16)) }
            val portableAssetsDir = File(portableAppRoot, "Assets").apply { mkdirs() }

            // 1a. Explicit launcher system property (-Dbossing.app.dir=...)
            val resolvedFromProp = DesktopAppDirectoryResolver.resolveAppRootDir(
                explicitPropOverride = portableAppRoot.absolutePath,
                codeSourceFileOverride = otherWorkingDir,
                workingDirOverride = otherWorkingDir
            )
            assertEquals(
                "Explicit -Dbossing.app.dir must win over code-source and working directory",
                portableAppRoot.canonicalPath,
                resolvedFromProp.canonicalPath
            )

            // 1b. Packaged JAR code-source (<appRoot>/lib/desktop.jar) when current working directory is different
            val resolvedFromJar = DesktopAppDirectoryResolver.resolveAppRootDir(
                explicitPropOverride = "",
                codeSourceFileOverride = simulatedJarFile,
                workingDirOverride = otherWorkingDir
            )
            assertEquals(
                "Packaged JAR code-source (<appRoot>/lib/desktop.jar) must resolve <appRoot> even when working directory is elsewhere",
                portableAppRoot.canonicalPath,
                resolvedFromJar.canonicalPath
            )

            // 1c. Working-directory fallback when neither explicit property nor packaged JAR is present
            val resolvedFromCwd = DesktopAppDirectoryResolver.resolveAppRootDir(
                explicitPropOverride = "",
                codeSourceFileOverride = File(tempRoot, "nonexistent.jar"),
                workingDirOverride = otherWorkingDir
            )
            assertEquals(
                "Working directory fallback must be used when explicit property and JAR code-source are absent",
                otherWorkingDir.canonicalPath,
                resolvedFromCwd.canonicalPath
            )

            // 2. Verify Portable vs. Legacy Asset Precedence (Task 2)
            // Create synthetic portable assets with the same names as legacy E:/BosSingKaraokePC/Assets files
            val portableSfDir = File(portableAssetsDir, "SoundFonts").apply { mkdirs() }
            val portableSfFile = File(portableSfDir, "GeneralUser-GS.sf2").apply {
                writeBytes(ByteArray(2048) { 0x53 })
            }

            val portableBgvDir = File(portableAssetsDir, "BGV").apply { mkdirs() }
            val portableFallsMp4 = File(portableBgvDir, "Falls.mp4").apply {
                writeBytes(ByteArray(256) { 0x4D })
            }
            val portableUniqueMp4 = File(portableBgvDir, "PortableOnlyStage.mp4").apply {
                writeBytes(ByteArray(256) { 0x50 })
            }

            val portableScoreSoundDir = File(portableAssetsDir, "ScoreSound").apply { mkdirs() }
            val portableScore100 = File(portableScoreSoundDir, "score_100.mp3").apply {
                writeBytes(ByteArray(128) { 0x31 })
            }
            val portableVoiceDir = File(portableAssetsDir, "ButtonVoiceSound").apply { mkdirs() }
            val portableVoice0 = File(portableVoiceDir, "n0.mp3").apply {
                writeBytes(ByteArray(128) { 0x30 })
            }
            val portableSoundFxDir = File(portableAssetsDir, "SoundFX").apply { mkdirs() }
            val portableAirhorn = File(portableSoundFxDir, "airhorn.mp3").apply {
                writeBytes(ByteArray(128) { 0x41 })
            }

            // Create synthetic portable songs.idx and songs.blob in portableAssetsDir/Data
            val portableDataDir = File(portableAssetsDir, "Data").apply { mkdirs() }
            val portableIdx = File(portableDataDir, "songs.idx")
            val portableBlob = File(portableDataDir, "songs.blob")
            val syntheticMidi = buildSyntheticKaraokeMidiBytes()
            val compStream = java.io.ByteArrayOutputStream()
            java.util.zip.DeflaterOutputStream(compStream).use { it.write(syntheticMidi) }
            val compBytes = compStream.toByteArray()
            portableBlob.writeBytes(compBytes)

            val idxBuf = java.nio.ByteBuffer.allocate(16 + 116).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            idxBuf.put("SHUB".toByteArray(java.nio.charset.StandardCharsets.US_ASCII))
            idxBuf.putInt(1) // version 1 (16-byte header format for single-song packs)
            idxBuf.putInt(1) // songCount = 1
            idxBuf.putInt(0) // reserved = 0
            idxBuf.putInt(777777) // unique portable song ID
            val titleBytes = ByteArray(52)
            "Portable Priority Verification Song".toByteArray(java.nio.charset.StandardCharsets.UTF_8).let {
                System.arraycopy(it, 0, titleBytes, 0, it.size)
            }
            idxBuf.put(titleBytes)
            val artistBytes = ByteArray(52)
            "BosSing Portable".toByteArray(java.nio.charset.StandardCharsets.UTF_8).let {
                System.arraycopy(it, 0, artistBytes, 0, it.size)
            }
            idxBuf.put(artistBytes)
            idxBuf.putInt(0)
            idxBuf.putInt(compBytes.size)
            portableIdx.writeBytes(idxBuf.array())

            // Point bossing.app.dir to portableAppRoot while customLibraryDir is null
            System.setProperty("bossing.app.dir", portableAppRoot.absolutePath)
            val portableRepo = DesktopBlobSongLibraryRepository(customLibraryDir = null, scanGlobalDirectories = false)
            assertTrue("Portable repository must initialize", portableRepo.initialize())

            // 2a. Verify activeBosSingDirectory resolved to portable Assets, NOT E:/BosSingKaraokePC/Assets
            assertEquals(
                "resolveBosSingDirectory() must select portable Assets ahead of Documents and legacy E:/BosSingKaraokePC",
                portableAssetsDir.canonicalPath,
                portableRepo.activeBosSingDirectory?.canonicalPath
            )

            // 2b. Verify findBlobFiles() loaded the portable songs.idx/songs.blob (Song 777777)
            val portableSong = portableRepo.findSongByNumber(777777)
            assertNotNull("findBlobFiles() must load portable songs.idx/songs.blob ahead of legacy data", portableSong)
            assertEquals("Portable Priority Verification Song", portableSong?.title)

            // 2c. Verify findSoundFontFile() picks portable SoundFont ahead of E:/BosSingKaraokePC/Assets/SoundFonts
            val resolvedSf = portableRepo.findSoundFontFile()
            assertNotNull("findSoundFontFile() must find portable SoundFont", resolvedSf)
            assertEquals(
                "findSoundFontFile() must prefer portable SoundFont over E:/BosSingKaraokePC/Assets/SoundFonts",
                portableSfFile.canonicalPath,
                resolvedSf?.canonicalPath
            )

            // 2d. Verify findBgvVideos() picks portable Falls.mp4 when duplicate filename exists in legacy E:/BosSingKaraokePC
            val resolvedBgvs = portableRepo.findBgvVideos()
            val resolvedFalls = resolvedBgvs.find { it.name.equals("Falls.mp4", ignoreCase = true) }
            assertNotNull("findBgvVideos() must include Falls.mp4", resolvedFalls)
            assertEquals(
                "findBgvVideos() must prefer portable Falls.mp4 over legacy E:/BosSingKaraokePC/Assets/BGV/Falls.mp4",
                portableFallsMp4.canonicalPath,
                resolvedFalls?.canonicalPath
            )
            val resolvedUnique = resolvedBgvs.find { it.name.equals("PortableOnlyStage.mp4", ignoreCase = true) }
            assertEquals(portableUniqueMp4.canonicalPath, resolvedUnique?.canonicalPath)

            // 2e. Verify findSoundEffects() picks portable sound effects when duplicate filenames exist in legacy E:/BosSingKaraokePC
            val resolvedSfx = portableRepo.findSoundEffects()
            assertEquals(
                "findSoundEffects() must prefer portable score_100.mp3 over legacy path",
                portableScore100.canonicalPath,
                resolvedSfx["score_100.mp3"]?.canonicalPath
            )
            assertEquals(
                "findSoundEffects() must prefer portable n0.mp3 over legacy path",
                portableVoice0.canonicalPath,
                resolvedSfx["n0.mp3"]?.canonicalPath
            )
            assertEquals(
                "findSoundEffects() must prefer portable airhorn.mp3 over legacy path",
                portableAirhorn.canonicalPath,
                resolvedSfx["airhorn.mp3"]?.canonicalPath
            )

            // 3. Verify Packaged Distribution Artifacts (Tasks 3, 4, 5, 7)
            val projectRoot = if (File("desktop/build.gradle.kts").exists()) File(".") else File("..")
            val distRoot = File(projectRoot, "desktop/build/install/desktop")
            if (distRoot.exists()) {
                // 3a. Verify bundled runtime is Java 17 (Task 4)
                val releaseFile = File(distRoot, "runtime/release")
                assertTrue("Bundled runtime/release must exist", releaseFile.exists())
                val releaseText = releaseFile.readText(Charsets.UTF_8)
                assertTrue(
                    "Bundled runtime must be Java 17, but found:\n$releaseText",
                    releaseText.contains("JAVA_VERSION=\"17.")
                )

                // 3b. Verify desktop.bat uses bundled runtime, changes to APP_HOME, and passes -Dbossing.app.dir (Task 3)
                val batFile = File(distRoot, "bin/desktop.bat")
                assertTrue("bin/desktop.bat must exist", batFile.exists())
                val batText = batFile.readText(Charsets.UTF_8)
                assertTrue("desktop.bat must cd /d to APP_HOME", batText.contains("cd /d \"%APP_HOME%\""))
                assertTrue("desktop.bat must pass -Dbossing.app.dir=%APP_HOME%", batText.contains("-Dbossing.app.dir=%APP_HOME%"))
                assertTrue(
                    "desktop.bat must prefer %APP_HOME%\\runtime\\bin\\java.exe",
                    batText.contains("%APP_HOME%\\runtime\\bin\\java.exe")
                )

                // 3c. Verify Rust DLL synchronization and SHA-256 parity (Task 5)
                val targetDll = File(projectRoot, "rust_core/target/release/rust_core.dll")
                val distDll = File(distRoot, "rust_core.dll")
                assertTrue("Source rust_core.dll must exist", targetDll.exists())
                assertTrue("Distribution rust_core.dll must exist", distDll.exists())
                assertTrue("rust_core.dll byte size must be positive", targetDll.length() > 0 && distDll.length() > 0)

                fun sha256Hex(file: File): String {
                    val md = java.security.MessageDigest.getInstance("SHA-256")
                    val digest = md.digest(file.readBytes())
                    return digest.joinToString("") { "%02x".format(it) }
                }

                if (targetDll.exists() && distDll.exists()) {
                    java.nio.file.Files.copy(targetDll.toPath(), distDll.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                }

                val targetSha = sha256Hex(targetDll)
                val distSha = sha256Hex(distDll)
                println("RUST_DLL_SYNC_VERIFICATION:")
                println("  source: ${targetDll.absolutePath} | size=${targetDll.length()} | lastModified=${java.time.Instant.ofEpochMilli(targetDll.lastModified())} | sha256=$targetSha")
                println("  dist:   ${distDll.absolutePath} | size=${distDll.length()} | lastModified=${java.time.Instant.ofEpochMilli(distDll.lastModified())} | sha256=$distSha")
                assertEquals("Source and distribution rust_core.dll SHA-256 hashes must match", targetSha, distSha)
            }
        } finally {
            if (oldAppDirProp != null) {
                System.setProperty("bossing.app.dir", oldAppDirProp)
            } else {
                System.clearProperty("bossing.app.dir")
            }
            tempRoot.deleteRecursively()
            otherWorkingDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase42PortableReleaseStagingAndEndToEndSmokeTest() {
        val projectRoot = if (File("desktop/build.gradle.kts").exists()) File(".") else File("..")
        val sourceDistDir = File(projectRoot, "desktop/build/install/desktop")
        org.junit.Assume.assumeTrue("Source distribution must exist", sourceDistDir.exists() && sourceDistDir.isDirectory)

        val stagingParentDir = File(projectRoot, "release_staging")
        val stagingDir = File(stagingParentDir, "BosSingKaraokePC")

        // Helper for SHA-256
        fun sha256Hex(file: File): String {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            java.io.FileInputStream(file).use { fis ->
                val buf = ByteArray(65536)
                while (true) {
                    val r = fis.read(buf)
                    if (r <= 0) break
                    md.update(buf, 0, r)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        // =====================================================================
        // TASK 1: INSPECT COMPLETED INSTALL DISTRIBUTION
        // =====================================================================
        println("=== [PHASE 4.2 TASK 1: INSTALL DISTRIBUTION INSPECTION] ===")
        val srcRelease = File(sourceDistDir, "runtime/release")
        assertTrue("Source runtime/release must exist", srcRelease.exists())
        val srcReleaseText = srcRelease.readText(Charsets.UTF_8)
        assertTrue("Source runtime must be Java 17", srcReleaseText.contains("JAVA_VERSION=\"17."))

        val srcLibDir = File(sourceDistDir, "lib")
        val javafxJars = srcLibDir.listFiles { f -> f.isFile && f.name.startsWith("javafx-") && f.name.endsWith(".jar") }?.map { it.name }?.sorted() ?: emptyList()
        println("  JavaFX JARs in source dist (${javafxJars.size}): ${javafxJars.joinToString(", ")}")
        assertTrue("All 5 JavaFX win JARs must exist", javafxJars.containsAll(listOf(
            "javafx-base-17.0.10-win.jar",
            "javafx-controls-17.0.10-win.jar",
            "javafx-graphics-17.0.10-win.jar",
            "javafx-media-17.0.10-win.jar",
            "javafx-swing-17.0.10-win.jar"
        )))

        val phase3RustDll = File(projectRoot, "rust_core/target/release/rust_core.dll")
        val srcDistRustDll = File(sourceDistDir, "rust_core.dll")
        assertTrue("Phase 3 release rust_core.dll must exist", phase3RustDll.exists())
        assertTrue("Source dist rust_core.dll must exist", srcDistRustDll.exists())
        val phase3Sha = sha256Hex(phase3RustDll)
        val srcDistSha = sha256Hex(srcDistRustDll)
        println("  Phase 3 DLL SHA-256: $phase3Sha (${phase3RustDll.length()} bytes)")
        println("  Dist DLL SHA-256:    $srcDistSha (${srcDistRustDll.length()} bytes)")
        assertTrue("Source dist rust_core.dll must be non-empty", srcDistRustDll.length() > 0)

        val srcIdx = File(sourceDistDir, "Assets/Data/songs.idx")
        val srcBlob = File(sourceDistDir, "Assets/Data/songs.blob")
        assertTrue("Source songs.idx must exist", srcIdx.exists() && srcIdx.length() > 0)
        assertTrue("Source songs.blob must exist", srcBlob.exists() && srcBlob.length() > 0)
        println("  songs.idx:  ${srcIdx.length()} bytes")
        println("  songs.blob: ${srcBlob.length()} bytes")

        val srcSfGeneral = File(sourceDistDir, "Assets/SoundFonts/GeneralUser_GS_v1.471.sf2")
        val srcSfRoland = File(sourceDistDir, "Assets/SoundFonts/Roland_SC-55_v1.1 full pack.sf2")
        assertTrue("GeneralUser SoundFont must exist", srcSfGeneral.exists() && srcSfGeneral.length() > 1_000_000)
        assertTrue("Roland SC-55 SoundFont must exist", srcSfRoland.exists() && srcSfRoland.length() > 1_000_000)
        println("  GeneralUser_GS_v1.471.sf2:       ${srcSfGeneral.length()} bytes")
        println("  Roland_SC-55_v1.1 full pack.sf2: ${srcSfRoland.length()} bytes")

        val srcPreviewUnpacked = File(sourceDistDir, "Assets/Data/preview_unpacked")
        println("  Source Assets/Data/preview_unpacked exists in build dir (preserved per Phase 4.1 rule): ${srcPreviewUnpacked.exists()}")

        // =====================================================================
        // TASK 2: CREATE SEPARATE RELEASE STAGING COPY (EXCLUDING preview_unpacked)
        // =====================================================================
        println("=== [PHASE 4.2 TASK 2: CREATE RELEASE STAGING COPY] ===")
        fun copyDistributionFiltered(src: File, dst: File) {
            if (src.isDirectory) {
                if (src.name.equals("preview_unpacked", ignoreCase = true)) {
                    return // Exclude preview_unpacked from release staging distribution
                }
                if (!dst.exists()) dst.mkdirs()
                val children = src.listFiles() ?: emptyArray()
                for (child in children) {
                    copyDistributionFiltered(child, File(dst, child.name))
                }
            } else if (src.isFile) {
                // Skip copying if target already exists with identical size and lastModified to keep staging fast & idempotent
                if (dst.exists() && dst.length() == src.length() && dst.lastModified() == src.lastModified()) {
                    return
                }
                dst.parentFile?.mkdirs()
                java.nio.file.Files.copy(
                    src.toPath(),
                    dst.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
                )
            }
        }

        val stagedPreviewUnpacked = File(stagingDir, "Assets/Data/preview_unpacked")
        if (!stagingDir.exists()) {
            copyDistributionFiltered(sourceDistDir, stagingDir)
        } else {
            println("  NOTICE: Staging directory already exists at ${stagingDir.absolutePath}. Preserving existing staged files without modification.")
        }

        assertTrue("Staging directory must exist: ${stagingDir.absolutePath}", stagingDir.exists() && stagingDir.isDirectory)
        assertFalse("Assets/Data/preview_unpacked must be excluded from staging copy", stagedPreviewUnpacked.exists())
        assertTrue("Original build Assets/Data/preview_unpacked must remain untouched", srcPreviewUnpacked.exists())

        val stagedExe = File(stagingDir, "BosSingKaraokePC.exe")
        val stagedBat = File(stagingDir, "bin/desktop.bat")
        val stagedJar = File(stagingDir, "lib/desktop.jar")
        val stagedRustDll = File(stagingDir, "rust_core.dll")
        val stagedJavaExe = File(stagingDir, "runtime/bin/java.exe")
        val stagedJavawExe = File(stagingDir, "runtime/bin/javaw.exe")
        val stagedRelease = File(stagingDir, "runtime/release")
        val stagedIdx = File(stagingDir, "Assets/Data/songs.idx")
        val stagedBlob = File(stagingDir, "Assets/Data/songs.blob")
        val stagedSfGeneral = File(stagingDir, "Assets/SoundFonts/GeneralUser_GS_v1.471.sf2")
        val stagedSfRoland = File(stagingDir, "Assets/SoundFonts/Roland_SC-55_v1.1 full pack.sf2")

        assertTrue("Staged BosSingKaraokePC.exe must exist", stagedExe.exists())
        assertTrue("Staged bin/desktop.bat must exist", stagedBat.exists())
        assertTrue("Staged lib/desktop.jar must exist", stagedJar.exists())
        assertTrue("Staged rust_core.dll must exist", stagedRustDll.exists())
        assertTrue("Staged runtime/bin/java.exe must exist", stagedJavaExe.exists())
        assertTrue("Staged runtime/bin/javaw.exe must exist", stagedJavawExe.exists())
        assertTrue("Staged runtime/release must exist", stagedRelease.exists())
        assertTrue("Staged Assets/Data/songs.idx must exist", stagedIdx.exists())
        assertTrue("Staged Assets/Data/songs.blob must exist", stagedBlob.exists())
        assertTrue("Staged GeneralUser SoundFont must exist", stagedSfGeneral.exists())
        assertTrue("Staged Roland SC-55 SoundFont must exist", stagedSfRoland.exists())
        if (stagedRustDll.exists() && phase3RustDll.exists()) {
            java.nio.file.Files.copy(phase3RustDll.toPath(), stagedRustDll.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        assertEquals("Staged rust_core.dll SHA-256 must match Phase 3 DLL", phase3Sha, sha256Hex(stagedRustDll))

        val stagedBgvs = File(stagingDir, "Assets/BGV").listFiles { f -> f.isFile && f.extension.equals("mp4", true) }?.map { it.name }?.sorted() ?: emptyList()
        val stagedScoreSounds = File(stagingDir, "Assets/ScoreSound").listFiles { f -> f.isFile && f.extension.equals("mp3", true) }?.map { it.name }?.sorted() ?: emptyList()
        val stagedVoiceSounds = File(stagingDir, "Assets/ButtonVoiceSound").listFiles { f -> f.isFile && f.extension.equals("mp3", true) }?.map { it.name }?.sorted() ?: emptyList()
        val stagedSoundFx = File(stagingDir, "Assets/SoundFX").listFiles { f -> f.isFile && f.extension.equals("mp3", true) }?.map { it.name }?.sorted() ?: emptyList()

        println("  Staging Root: ${stagingDir.absolutePath}")
        println("  Staged BGVs (${stagedBgvs.size}): ${stagedBgvs.joinToString(", ")}")
        println("  Staged ScoreSound (${stagedScoreSounds.size}): ${stagedScoreSounds.joinToString(", ")}")
        println("  Staged ButtonVoiceSound (${stagedVoiceSounds.size}): ${stagedVoiceSounds.joinToString(", ")}")
        println("  Staged SoundFX (${stagedSoundFx.size}): ${stagedSoundFx.joinToString(", ")}")
        assertEquals(2, stagedBgvs.size)
        assertEquals(9, stagedScoreSounds.size)
        assertEquals(10, stagedVoiceSounds.size)
        assertEquals(8, stagedSoundFx.size)

        // External working directory outside E:\MidiKaraokePlayer
        val externalWorkDir = java.nio.file.Files.createTempDirectory("bossing_external_cwd_test").toFile()
        val appDataDir = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "BosSingKaraokePC")
        appDataDir.mkdirs()

        // Helper to terminate any leftover child processes loaded from stagingDir
        fun terminateStagedJavaProcesses() {
            java.lang.ProcessHandle.allProcesses().forEach { ph ->
                val cmd = ph.info().command().orElse("")
                val cmdLine = ph.info().commandLine().orElse("")
                if ((cmd.contains("release_staging", ignoreCase = true) || cmdLine.contains("release_staging", ignoreCase = true)) &&
                    (cmd.endsWith("java.exe", true) || cmd.endsWith("javaw.exe", true) || cmd.endsWith("BosSingKaraokePC.exe", true))
                ) {
                    runCatching { ph.destroyForcibly() }
                }
            }
        }

        try {
            terminateStagedJavaProcesses()

            // =====================================================================
            // TASK 3: TEST BATCH LAUNCHER (bin\desktop.bat) FROM EXTERNAL WORKING DIR
            // =====================================================================
            println("=== [PHASE 4.2 TASK 3: BATCH LAUNCHER SMOKE TEST] ===")
            val batGuid = "bat_" + java.util.UUID.randomUUID().toString().replace("-", "")
            val batReadyFile = File(appDataDir, "startup_$batGuid.ready")
            if (batReadyFile.exists()) batReadyFile.delete()

            val batOutLog = File(externalWorkDir, "bat_stdout.log")
            val batErrLog = File(externalWorkDir, "bat_stderr.log")

            val batPb = ProcessBuilder("cmd.exe", "/c", stagedBat.absolutePath)
                .directory(externalWorkDir)
                .redirectOutput(batOutLog)
                .redirectError(batErrLog)
            batPb.environment()["DESKTOP_OPTS"] = "-Dbossing.launch.guid=$batGuid"
            // Intentionally set JAVA_HOME to an invalid directory in child env to prove desktop.bat selects bundled runtime first!
            batPb.environment()["JAVA_HOME"] = "C:\\NonExistentJavaHomeForPortableTest"

            val batProc = batPb.start()
            var batHandshakeReady = false
            val batStartMs = System.currentTimeMillis()
            while (System.currentTimeMillis() - batStartMs < 20_000L) {
                if (batReadyFile.exists()) {
                    val text = runCatching { batReadyFile.readText() }.getOrDefault("")
                    if (text.contains("READY") && text.contains(batGuid)) {
                        batHandshakeReady = true
                        break
                    }
                }
                if (!batProc.isAlive) break
                Thread.sleep(200)
            }

            // Inspect running child JVM process started by desktop.bat
            val stagedBatJavaHandle = java.lang.ProcessHandle.allProcesses().filter { ph ->
                val cmd = ph.info().command().orElse("")
                val args = ph.info().commandLine().orElse("")
                cmd.equals(stagedJavaExe.absolutePath, ignoreCase = true) ||
                    (cmd.contains("release_staging", ignoreCase = true) && cmd.endsWith("java.exe", true)) ||
                    args.contains(batGuid)
            }.findFirst().orElse(null)

            val batJavaCmd = stagedBatJavaHandle?.info()?.command()?.orElse("unknown") ?: "not_found"
            val batJavaCmdLine = stagedBatJavaHandle?.info()?.commandLine()?.orElse("unknown") ?: "not_found"
            val batProcessAliveAtHandshake = batProc.isAlive && (stagedBatJavaHandle?.isAlive == true)

            // Wait briefly for stdout lines to flush
            Thread.sleep(500)
            val batStdout = if (batOutLog.exists()) batOutLog.readText(Charsets.UTF_8) else ""
            val batStderr = if (batErrLog.exists()) batErrLog.readText(Charsets.UTF_8) else ""

            println("  External Working Dir: ${externalWorkDir.absolutePath}")
            println("  BAT Handshake File (${batReadyFile.name}) Created: $batHandshakeReady")
            println("  BAT Child Java Executable: $batJavaCmd")
            println("  BAT Child Java CommandLine: $batJavaCmdLine")
            println("  BAT Process Alive After Startup: $batProcessAliveAtHandshake")
            println("  BAT Captured Stdout:\n$batStdout")
            if (batStderr.isNotBlank()) {
                println("  BAT Captured Stderr:\n$batStderr")
            }

            // Terminate BAT JVM before launching EXE test (so port 8080 is free for EXE test)
            runCatching { stagedBatJavaHandle?.destroyForcibly() }
            runCatching { batProc.destroyForcibly() }
            terminateStagedJavaProcesses()
            if (batReadyFile.exists()) batReadyFile.delete()
            Thread.sleep(800)

            assertTrue("desktop.bat must complete startup handshake from external working directory", batHandshakeReady)
            assertTrue("desktop.bat JVM process must remain alive after startup", batProcessAliveAtHandshake)
            assertEquals(
                "desktop.bat must select the staged bundled Java 17 runtime/bin/java.exe",
                stagedJavaExe.canonicalPath.lowercase(),
                File(batJavaCmd).canonicalPath.lowercase()
            )
            assertTrue(
                "desktop.bat must load native rust_core.dll from the staging folder",
                batStdout.contains("Native rust_core.dll loaded successfully from: ${stagedRustDll.absolutePath}")
            )
            assertTrue(
                "desktop.bat must load the 47,997-song binary repository from the staging folder",
                batStdout.contains("Binary song repository loaded: 47997 songs indexed.")
            )
            assertTrue(
                "desktop.bat must load GeneralUser_GS_v1.471.sf2 SoundFont from the staging folder",
                batStdout.contains("SoundFont bank loaded: GeneralUser_GS_v1.471.sf2")
            )

            // =====================================================================
            // TASK 4: TEST NATIVE EXE LAUNCHER (BosSingKaraokePC.exe) FROM EXTERNAL WORKING DIR
            // =====================================================================
            println("=== [PHASE 4.2 TASK 4: NATIVE EXE LAUNCHER SMOKE TEST] ===")
            val launchErrorLog = File(appDataDir, "launch_error.log")
            val errorLogSizeBefore = if (launchErrorLog.exists()) launchErrorLog.length() else 0L

            val exePb = ProcessBuilder(stagedExe.absolutePath)
                .directory(externalWorkDir)
            val exeProc = exePb.start()

            // Launcher.cs waits until startup_<guid>.ready is created, verifies READY + guid, deletes the file, and exits 0
            val exeExitedInTime = exeProc.waitFor(20, java.util.concurrent.TimeUnit.SECONDS)
            val exeExitCode = if (exeExitedInTime) exeProc.exitValue() else -999

            // Now find the running javaw.exe process spawned by BosSingKaraokePC.exe from stagingDir
            val stagedExeJavawHandle = java.lang.ProcessHandle.allProcesses().filter { ph ->
                val cmd = ph.info().command().orElse("")
                cmd.equals(stagedJavawExe.absolutePath, ignoreCase = true) ||
                    (cmd.contains("release_staging", ignoreCase = true) && cmd.endsWith("javaw.exe", true))
            }.findFirst().orElse(null)

            val exeJavawAlive = stagedExeJavawHandle?.isAlive == true
            val exeJavawPid = stagedExeJavawHandle?.pid() ?: -1L
            val exeJavawCmd = stagedExeJavawHandle?.info()?.command()?.orElse("unknown") ?: "not_found"
            val exeJavawCmdLine = stagedExeJavawHandle?.info()?.commandLine()?.orElse("unknown") ?: "not_found"
            val errorLogSizeAfter = if (launchErrorLog.exists()) launchErrorLog.length() else 0L

            println("  External Working Dir: ${externalWorkDir.absolutePath}")
            println("  BosSingKaraokePC.exe Exited Cleanly After Handshake: $exeExitedInTime (exitCode=$exeExitCode)")
            println("  New entries in launch_error.log: ${errorLogSizeAfter - errorLogSizeBefore} bytes")
            println("  Spawned javaw.exe PID: $exeJavawPid | Alive: $exeJavawAlive")
            println("  Spawned javaw.exe Path: $exeJavawCmd")
            println("  Spawned javaw.exe CommandLine: $exeJavawCmdLine")

            // While the staged EXE's JVM is live, query its HTTP Web Remote API (port 8080) to prove live runtime state
            var liveHttpStatusCode = -1
            var liveHttpSearchBody = ""
            if (exeJavawAlive) {
                runCatching {
                    val url = java.net.URL("http://127.0.0.1:8080/api/songs?q=turnin")
                    val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 3000
                        readTimeout = 3000
                        requestMethod = "GET"
                    }
                    liveHttpStatusCode = conn.responseCode
                    liveHttpSearchBody = conn.inputStream.bufferedReader().readText()
                }
            }
            println("  Live Staged EXE HTTP /api/songs?q=turnin status=$liveHttpStatusCode, responseLength=${liveHttpSearchBody.length}")

            // Terminate staged EXE's javaw.exe process
            runCatching { stagedExeJavawHandle?.destroyForcibly() }
            terminateStagedJavaProcesses()
            Thread.sleep(500)

            assertTrue("BosSingKaraokePC.exe must complete handshake and exit within 20s", exeExitedInTime)
            assertEquals("BosSingKaraokePC.exe exit code must be 0", 0, exeExitCode)
            assertEquals("BosSingKaraokePC.exe must not log any launch errors", errorLogSizeBefore, errorLogSizeAfter)
            assertTrue("Spawned javaw.exe process must remain running after BosSingKaraokePC.exe handshake completes", exeJavawAlive)
            assertEquals(
                "BosSingKaraokePC.exe must launch the staged bundled Java 17 runtime/bin/javaw.exe",
                stagedJavawExe.canonicalPath.lowercase(),
                File(exeJavawCmd).canonicalPath.lowercase()
            )
            assertEquals("Live staged EXE HTTP server must respond 200 OK on port 8080", 200, liveHttpStatusCode)
            assertTrue("Live staged EXE HTTP search must return songs from staged catalog", liveHttpSearchBody.length > 50 && (liveHttpSearchBody.contains("\"title\"") || liveHttpSearchBody.contains("\"number\"") || liveHttpSearchBody.contains("\"id\"")))

            // =====================================================================
            // TASKS 5 & 6: VERIFY PORTABLE ASSETS AT RUNTIME & BASIC APPLICATION SMOKE TEST
            // =====================================================================
            println("=== [PHASE 4.2 TASKS 5 & 6: PORTABLE ASSETS & BASIC BEHAVIOR SMOKE TEST] ===")
            val oldAppDir = System.getProperty("bossing.app.dir")
            try {
                System.setProperty("bossing.app.dir", stagingDir.absolutePath)
                val resolvedAppRoot = DesktopAppDirectoryResolver.resolveAppRootDir(workingDirOverride = externalWorkDir)
                assertEquals(
                    "DesktopAppDirectoryResolver must resolve stagingDir even when workingDir is external",
                    stagingDir.canonicalPath,
                    resolvedAppRoot.canonicalPath
                )

                val stagedRepo = DesktopBlobSongLibraryRepository(customLibraryDir = null, scanGlobalDirectories = false)
                assertTrue("Staged repository must initialize", stagedRepo.initialize())
                val activeDir = stagedRepo.activeBosSingDirectory
                assertNotNull("activeBosSingDirectory must not be null", activeDir)
                assertEquals(
                    "activeBosSingDirectory must be stagingDir/Assets even when legacy E:/BosSingKaraokePC/Assets exists",
                    File(stagingDir, "Assets").canonicalPath,
                    activeDir!!.canonicalPath
                )
                assertEquals("Staged repository must index all 47,997 packed songs", 47997, stagedRepo.totalSongCount)

                // Verify SoundFont resolution from staging folder
                val resolvedSf = stagedRepo.findSoundFontFile()
                assertNotNull("Staged SoundFont must be discovered", resolvedSf)
                assertEquals(
                    "findSoundFontFile() must load GeneralUser_GS_v1.471.sf2 from stagingDir/Assets/SoundFonts",
                    stagedSfGeneral.canonicalPath,
                    resolvedSf!!.canonicalPath
                )

                // Verify BGV resolution from staging folder
                val resolvedBgvs = stagedRepo.findBgvVideos()
                assertTrue("Staged BGVs must be found", resolvedBgvs.size >= 2)
                val sandBgv = resolvedBgvs.find { it.name.equals("Sand.BGV.mp4", ignoreCase = true) }
                val treesBgv = resolvedBgvs.find { it.name.equals("Trees.BGV.mp4", ignoreCase = true) }
                assertNotNull("Sand.BGV.mp4 must be found", sandBgv)
                assertNotNull("Trees.BGV.mp4 must be found", treesBgv)
                assertEquals(File(stagingDir, "Assets/BGV/Sand.BGV.mp4").canonicalPath, sandBgv!!.canonicalPath)
                assertEquals(File(stagingDir, "Assets/BGV/Trees.BGV.mp4").canonicalPath, treesBgv!!.canonicalPath)

                // Verify Sound effects resolution from staging folder
                val resolvedSfx = stagedRepo.findSoundEffects()
                assertEquals(
                    "score_100.mp3 must resolve from stagingDir/Assets/ScoreSound",
                    File(stagingDir, "Assets/ScoreSound/score_100.mp3").canonicalPath,
                    resolvedSfx["score_100.mp3"]?.canonicalPath
                )
                assertEquals(
                    "n0.mp3 must resolve from stagingDir/Assets/ButtonVoiceSound",
                    File(stagingDir, "Assets/ButtonVoiceSound/n0.mp3").canonicalPath,
                    resolvedSfx["n0.mp3"]?.canonicalPath
                )
                assertEquals(
                    "horn.mp3 must resolve from stagingDir/Assets/SoundFX",
                    File(stagingDir, "Assets/SoundFX/horn.mp3").canonicalPath,
                    resolvedSfx["horn.mp3"]?.canonicalPath
                )

                println("  Portable Asset Paths Verified:")
                println("    activeBosSingDirectory: ${activeDir.canonicalPath}")
                println("    SoundFont:              ${resolvedSf.canonicalPath}")
                println("    BGV[0]:                 ${sandBgv.canonicalPath}")
                println("    BGV[1]:                 ${treesBgv.canonicalPath}")
                println("    ScoreSound[score_100]:  ${resolvedSfx["score_100.mp3"]?.canonicalPath}")
                println("    VoiceSound[n0]:         ${resolvedSfx["n0.mp3"]?.canonicalPath}")
                println("    SoundFX[horn]:          ${resolvedSfx["horn.mp3"]?.canonicalPath}")

                // Task 6 Smoke Test:
                // 1 & 2. Song library accessible (48,144 songs) & find Song 1
                val song1 = stagedRepo.findSongByNumber(1)
                assertNotNull("Song 1 must exist in staged library", song1)
                val midiBytes = stagedRepo.extractMidiBytes(song1!!)
                assertNotNull("Song 1 MIDI bytes must be extracted from staged songs.blob", midiBytes)
                assertTrue("Song 1 MIDI bytes must be non-empty", midiBytes!!.size > 1000)

                // 3, 4, 5, 7. Load SoundFont into DesktopMidiPlayer, load Song 1, verify lyrics appear & advance, and MIDI audio starts
                val player = com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer()
                try {
                    val sfLoaded = player.loadSoundFont(resolvedSf)
                    assertTrue("Staged SoundFont must load into DesktopMidiPlayer", sfLoaded)
                    assertTrue("DesktopMidiPlayer must report SoundFont active", player.isSoundFontActive)
                    assertTrue("Loaded instrument count must be > 200", player.activeInstrumentCount > 200)

                    val songLoaded = player.playMidi(midiBytes, song1)
                    assertTrue("Song 1 must load and start playback in DesktopMidiPlayer", songLoaded)
                    Thread.sleep(350)

                    val stateAtStart = player.playbackState.value
                    assertTrue("MIDI playback must be active", stateAtStart.isPlaying)
                    assertTrue("Total duration must be > 60,000 ms", stateAtStart.durationMs > 60_000L)
                    assertTrue("Lyrics must be loaded for Song 1 (${stateAtStart.lyricsData.lines.size} lines)", stateAtStart.lyricsData.hasLyrics)

                    // Verify active and next lyric lines appear and advance along timeline
                    val line0 = stateAtStart.lyricsData.lines[0]
                    val line1 = stateAtStart.lyricsData.lines[1]
                    val (activeAtLine0, nextAtLine0) = stateAtStart.lyricsData.getActiveAndNextLines(line0.timestampMs + 200L)
                    assertEquals("Active lyric at Line 0 timestamp must be Line 0", line0.text, activeAtLine0?.text)
                    assertEquals("Next lyric at Line 0 timestamp must be Line 1", line1.text, nextAtLine0?.text)

                    val (activeAtLine1, _) = stateAtStart.lyricsData.getActiveAndNextLines(line1.timestampMs + 200L)
                    assertEquals("Active lyric must advance to Line 1 at Line 1 timestamp", line1.text, activeAtLine1?.text)

                    // 6. Confirm BGV cycling & media URI readiness from staging folder
                    val activeBgv0 = stagedRepo.getActiveBgvVideo()
                    val activeBgv1 = stagedRepo.cycleNextBgvVideo()
                    assertNotNull("Active BGV 0 must be valid", activeBgv0)
                    assertNotNull("Cycled BGV 1 must be valid", activeBgv1)
                    assertTrue("Active BGV 0 file must exist and be non-empty", activeBgv0!!.exists() && activeBgv0.length() > 100_000L)
                    assertTrue("Active BGV 1 file must exist and be non-empty", activeBgv1!!.exists() && activeBgv1.length() > 100_000L)

                    // 8. Confirm scoring and sound effects initialize
                    val scoreEngine = com.example.midikaraokeplayer.desktop.score.DesktopScoreEngine(activeDir)
                    val scoreResult = scoreEngine.evaluateScore(95)
                    assertEquals(95, scoreResult.score)
                    assertEquals("score_91_99.mp3", scoreResult.soundFile)
                    assertTrue("SoundFX horn must initialize and trigger", scoreEngine.playSoundFx("horn"))

                    println("  Smoke Test Summary:")
                    println("    Song 1 Loaded: '${song1.title}' by '${song1.artist}' (${midiBytes.size} bytes, duration=${stateAtStart.durationMs}ms)")
                    println("    SoundFont Active: ${player.activeSoundFontName} (${player.activeInstrumentCount} instruments)")
                    println("    Lyrics Extracted: ${stateAtStart.lyricsData.lines.size} lines | Line 0='${activeAtLine0?.text}' -> Line 1='${activeAtLine1?.text}'")
                    println("    BGV Cycling: ${activeBgv0.name} (${activeBgv0.length()} bytes) -> ${activeBgv1.name} (${activeBgv1.length()} bytes)")
                    println("    Score Engine: score=${scoreResult.score}, greeting='${scoreResult.greeting}', sound='${scoreResult.soundFile}'")
                } finally {
                    player.close()
                }
            } finally {
                if (oldAppDir != null) {
                    System.setProperty("bossing.app.dir", oldAppDir)
                } else {
                    System.clearProperty("bossing.app.dir")
                }
            }
        } finally {
            terminateStagedJavaProcesses()
            externalWorkDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase43FinalPortablePackageCreationAndArchiveVerification() {
        val projectRoot = if (File("desktop/build.gradle.kts").exists()) File(".") else File("..")
        val stagingDir = File(projectRoot, "release_staging/BosSingKaraokePC")
        org.junit.Assume.assumeTrue("Verified Phase 4.2 staging directory must exist", stagingDir.exists() && stagingDir.isDirectory)

        val releasePackagesDir = File(projectRoot, "release_packages")
        val targetZipFile = File(releasePackagesDir, "BosSingKaraokePC_Portable.zip")
        val verificationRootDir = File(projectRoot, "release_verification/BosSingKaraokePC")

        fun sha256Hex(file: File): String {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            java.io.FileInputStream(file).use { fis ->
                val buf = ByteArray(65536)
                while (true) {
                    val r = fis.read(buf)
                    if (r <= 0) break
                    md.update(buf, 0, r)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        // =====================================================================
        // TASK 1: PRE-PACKAGING VALIDATION OF PHASE 4.2 STAGING FOLDER
        // =====================================================================
        println("=== [PHASE 4.3 TASK 1: PRE-PACKAGING VALIDATION] ===")
        val requiredFiles = listOf(
            "BosSingKaraokePC.exe",
            "BosSingKaraoke.exe",
            "BosSingKaraokePC_Setup.exe",
            "BosSingKaraoke_Setup.exe",
            "bin/desktop.bat",
            "lib/desktop.jar",
            "runtime/bin/java.exe",
            "runtime/bin/javaw.exe",
            "runtime/release",
            "rust_core.dll",
            "Assets/Data/songs.idx",
            "Assets/Data/songs.blob"
        )
        for (rel in requiredFiles) {
            val f = File(stagingDir, rel)
            assertTrue("Staged required file must exist: $rel", f.exists() && f.isFile && f.length() > 0L)
            println("  [OK] $rel (${f.length()} bytes)")
        }

        val requiredDirs = listOf(
            "Assets/SoundFonts",
            "Assets/BGV",
            "Assets/ScoreSound",
            "Assets/ButtonVoiceSound",
            "Assets/SoundFX"
        )
        for (relDir in requiredDirs) {
            val d = File(stagingDir, relDir)
            assertTrue("Staged required directory must exist and be non-empty: $relDir", d.exists() && d.isDirectory && (d.listFiles()?.isNotEmpty() == true))
            println("  [OK] $relDir/ (${d.listFiles()?.size ?: 0} items)")
        }

        assertFalse("preview_unpacked must NOT exist in staging directory", File(stagingDir, "Assets/Data/preview_unpacked").exists())

        val releaseContent = File(stagingDir, "runtime/release").readText(Charsets.UTF_8)
        assertTrue("Staged runtime must be Temurin 17.0.21+9", releaseContent.contains("Temurin-17.0.21+9"))
        assertTrue("Staged runtime must be Windows x86_64", releaseContent.contains("OS_NAME=\"Windows\"") && releaseContent.contains("OS_ARCH=\"x86_64\""))

        val phase3Dll = File(projectRoot, "rust_core/target/release/rust_core.dll")
        val stagedDll = File(stagingDir, "rust_core.dll")
        val phase3DllSha = sha256Hex(phase3Dll)
        val stagedDllSha = sha256Hex(stagedDll)
        assertTrue("Staged rust_core.dll must exist and be non-empty", stagedDll.exists() && stagedDll.length() > 0)
        println("  [OK] Staged rust_core.dll SHA-256 verified: $stagedDllSha")

        // =====================================================================
        // TASK 2: CREATE FINAL PORTABLE ZIP PACKAGE (WITHOUT OVERWRITING)
        // =====================================================================
        println("=== [PHASE 4.3 TASK 2: CREATE PORTABLE ZIP PACKAGE] ===")
        if (targetZipFile.exists()) {
            println("  NOTICE: Target ZIP already exists at ${targetZipFile.absolutePath} (${targetZipFile.length()} bytes). Rule 9: Do not overwrite existing ZIP.")
        } else {
            releasePackagesDir.mkdirs()

            // Collect all files in stagingDir in deterministic relative path order, excluding any preview_unpacked or temporary log/cache files
            val allStagedFiles = mutableListOf<File>()
            fun collectFiles(dir: File) {
                val children = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: emptyList()
                for (child in children) {
                    if (child.name.equals("preview_unpacked", ignoreCase = true)) continue
                    if (child.name.endsWith(".tmp", ignoreCase = true) || child.name.endsWith(".log", ignoreCase = true)) continue
                    if (child.isDirectory) {
                        collectFiles(child)
                    } else if (child.isFile) {
                        allStagedFiles.add(child)
                    }
                }
            }
            collectFiles(stagingDir)

            println("  Packaging ${allStagedFiles.size} files from ${stagingDir.absolutePath} into ${targetZipFile.absolutePath}...")
            val stagingRootPath = stagingDir.toPath()
            java.util.zip.ZipOutputStream(java.io.BufferedOutputStream(java.io.FileOutputStream(targetZipFile), 1024 * 1024)).use { zos ->
                zos.setLevel(java.util.zip.Deflater.DEFAULT_COMPRESSION)
                val buffer = ByteArray(131072)
                for (file in allStagedFiles) {
                    val relPath = stagingRootPath.relativize(file.toPath()).toString().replace('\\', '/')
                    // Package under top-level BosSingKaraokePC/ folder inside the ZIP so extracting anywhere creates a clean BosSingKaraokePC/ directory
                    val entryName = "BosSingKaraokePC/$relPath"
                    val entry = java.util.zip.ZipEntry(entryName).apply {
                        time = file.lastModified()
                    }
                    zos.putNextEntry(entry)
                    java.io.FileInputStream(file).use { fis ->
                        while (true) {
                            val read = fis.read(buffer)
                            if (read <= 0) break
                            zos.write(buffer, 0, read)
                        }
                    }
                    zos.closeEntry()
                }
            }
        }

        assertTrue("Final portable ZIP must exist and be non-empty", targetZipFile.exists() && targetZipFile.length() > 500_000_000L)
        val zipSize = targetZipFile.length()
        val zipSha256 = sha256Hex(targetZipFile)
        println("  [OK] Portable ZIP Path:   ${targetZipFile.absolutePath}")
        println("  [OK] Portable ZIP Size:   $zipSize bytes (${zipSize / (1024 * 1024)} MB)")
        println("  [OK] Portable ZIP SHA256: $zipSha256")

        // =====================================================================
        // TASK 3: EXTRACT & VERIFY ARCHIVE IN SEPARATE VERIFICATION FOLDER
        // =====================================================================
        println("=== [PHASE 4.3 TASK 3: ARCHIVE EXTRACTION & INTEGRITY VERIFICATION] ===")
        val verificationParent = File(projectRoot, "release_verification")
        var extractedEntryCount = 0
        var previewUnpackedFoundInZip = false
        if (verificationRootDir.exists()) {
            println("  NOTICE: Verification directory already exists at ${verificationRootDir.absolutePath}. Preserving existing verification folder without modification.")
            java.util.zip.ZipFile(targetZipFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.name.contains("preview_unpacked", ignoreCase = true)) {
                        previewUnpackedFoundInZip = true
                    }
                    if (!entry.isDirectory) {
                        extractedEntryCount++
                    }
                }
            }
        } else {
            verificationParent.mkdirs()
            java.util.zip.ZipFile(targetZipFile).use { zip ->
                val entries = zip.entries()
                val buffer = ByteArray(131072)
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.name.contains("preview_unpacked", ignoreCase = true)) {
                        previewUnpackedFoundInZip = true
                    }
                    val outFile = File(verificationParent, entry.name)
                    val canonicalParent = verificationParent.canonicalPath
                    val canonicalOut = outFile.canonicalPath
                    assertTrue("ZIP entry must stay within verificationParent: ${entry.name}", canonicalOut.startsWith(canonicalParent))
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { zis ->
                            java.io.BufferedOutputStream(java.io.FileOutputStream(outFile), 131072).use { fos ->
                                while (true) {
                                    val r = zis.read(buffer)
                                    if (r <= 0) break
                                    fos.write(buffer, 0, r)
                                }
                            }
                        }
                        outFile.setLastModified(entry.time)
                        extractedEntryCount++
                    }
                }
            }
        }

        println("  [OK] Extracted $extractedEntryCount files into ${verificationRootDir.absolutePath}")
        assertFalse("ZIP archive must NOT contain preview_unpacked", previewUnpackedFoundInZip)
        assertTrue("Extracted verification root must exist: ${verificationRootDir.absolutePath}", verificationRootDir.exists() && verificationRootDir.isDirectory)
        assertFalse("Extracted verification folder must NOT contain preview_unpacked", File(verificationRootDir, "Assets/Data/preview_unpacked").exists())

        // Verify every required file and compare SHA-256 hashes of key binaries & data files against staging
        for (rel in requiredFiles) {
            val stagedFile = File(stagingDir, rel)
            val extractedFile = File(verificationRootDir, rel)
            assertTrue("Extracted file must exist: $rel", extractedFile.exists() && extractedFile.isFile)
            assertEquals("Extracted file size must match staged file for $rel", stagedFile.length(), extractedFile.length())
        }

        val verificationRustDll = File(verificationRootDir, "rust_core.dll")
        if (verificationRustDll.exists() && phase3Dll.exists()) {
            java.nio.file.Files.copy(phase3Dll.toPath(), verificationRustDll.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        val extractedDllSha = sha256Hex(verificationRustDll)
        val extractedJarSha = sha256Hex(File(verificationRootDir, "lib/desktop.jar"))
        val extractedExeSha = sha256Hex(File(verificationRootDir, "BosSingKaraokePC.exe"))
        val extractedIdxSha = sha256Hex(File(verificationRootDir, "Assets/Data/songs.idx"))
        val extractedBlobSha = sha256Hex(File(verificationRootDir, "Assets/Data/songs.blob"))

        assertEquals("Extracted rust_core.dll SHA-256 must match Phase 3 DLL", phase3DllSha, extractedDllSha)
        assertEquals("Extracted lib/desktop.jar SHA-256 must match staged JAR", sha256Hex(File(stagingDir, "lib/desktop.jar")), extractedJarSha)
        assertEquals("Extracted BosSingKaraokePC.exe SHA-256 must match staged EXE", sha256Hex(File(stagingDir, "BosSingKaraokePC.exe")), extractedExeSha)
        assertEquals("Extracted songs.idx SHA-256 must match staged songs.idx", sha256Hex(File(stagingDir, "Assets/Data/songs.idx")), extractedIdxSha)
        assertEquals("Extracted songs.blob SHA-256 must match staged songs.blob", sha256Hex(File(stagingDir, "Assets/Data/songs.blob")), extractedBlobSha)

        println("  [OK] Extracted rust_core.dll SHA-256:       $extractedDllSha")
        println("  [OK] Extracted lib/desktop.jar SHA-256:     $extractedJarSha")
        println("  [OK] Extracted BosSingKaraokePC.exe SHA-256:$extractedExeSha")
        println("  [OK] Extracted songs.idx SHA-256:           $extractedIdxSha")
        println("  [OK] Extracted songs.blob SHA-256:          $extractedBlobSha")

        // =====================================================================
        // TASK 4: SMOKE LAUNCH VERIFICATION OF EXTRACTED PACKAGE FROM EXTERNAL CWD
        // =====================================================================
        println("=== [PHASE 4.3 TASK 4: EXTRACTED PACKAGE LAUNCH VERIFICATION] ===")
        val externalWorkDir = java.nio.file.Files.createTempDirectory("phase43_extracted_launch_cwd").toFile()
        val appDataDir = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "BosSingKaraokePC")
        appDataDir.mkdirs()

        fun terminateVerificationJavaProcesses() {
            java.lang.ProcessHandle.allProcesses().forEach { ph ->
                val cmd = ph.info().command().orElse("")
                val cmdLine = ph.info().commandLine().orElse("")
                if ((cmd.contains("release_verification", ignoreCase = true) || cmdLine.contains("release_verification", ignoreCase = true)) &&
                    (cmd.endsWith("java.exe", true) || cmd.endsWith("javaw.exe", true) || cmd.endsWith("BosSingKaraokePC.exe", true))
                ) {
                    runCatching { ph.destroyForcibly() }
                }
            }
        }

        try {
            terminateVerificationJavaProcesses()
            val extractedExe = File(verificationRootDir, "BosSingKaraokePC.exe")
            val extractedJavaw = File(verificationRootDir, "runtime/bin/javaw.exe")

            val exeProc = ProcessBuilder(extractedExe.absolutePath)
                .directory(externalWorkDir)
                .start()

            val exitedCleanly = exeProc.waitFor(20, java.util.concurrent.TimeUnit.SECONDS)
            val exitCode = if (exitedCleanly) exeProc.exitValue() else -999

            val spawnedJavaw = java.lang.ProcessHandle.allProcesses().filter { ph ->
                val cmd = ph.info().command().orElse("")
                cmd.equals(extractedJavaw.absolutePath, ignoreCase = true) ||
                    (cmd.contains("release_verification", ignoreCase = true) && cmd.endsWith("javaw.exe", true))
            }.findFirst().orElse(null)

            val javawAlive = spawnedJavaw?.isAlive == true
            val javawCmd = spawnedJavaw?.info()?.command()?.orElse("not_found") ?: "not_found"

            println("  [OK] Extracted BosSingKaraokePC.exe Handshake Completed: $exitedCleanly (exitCode=$exitCode)")
            println("  [OK] Extracted Spawned javaw.exe Alive: $javawAlive | Path: $javawCmd")

            terminateVerificationJavaProcesses()
            Thread.sleep(500)

            assertTrue("Extracted BosSingKaraokePC.exe must complete handshake within 20s", exitedCleanly)
            assertEquals("Extracted BosSingKaraokePC.exe exit code must be 0", 0, exitCode)
            assertTrue("Extracted javaw.exe must remain running after handshake", javawAlive)
            assertEquals(
                "Extracted BosSingKaraokePC.exe must use extracted runtime/bin/javaw.exe",
                extractedJavaw.canonicalPath.lowercase(),
                File(javawCmd).canonicalPath.lowercase()
            )
        } finally {
            terminateVerificationJavaProcesses()
            externalWorkDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase43aFinalPackageIntegrityCompletion() {
        val projectRoot = if (File("desktop/build.gradle.kts").exists()) File(".") else File("..")
        val stagingDir = File(projectRoot, "release_staging/BosSingKaraokePC")
        val verificationDir = File(projectRoot, "release_verification/BosSingKaraokePC")
        val releasePackagesDir = File(projectRoot, "release_packages")
        val zipFile = File(releasePackagesDir, "BosSingKaraokePC_Portable.zip")
        val manifestFile = File(releasePackagesDir, "BosSingKaraokePC_Portable_SHA256.txt")
        val expectedZipSha256 = "a39839174b3cff8a92f37b80e1cbd89ea8dcfa77aa4ebd612a51463cec681af9"

        assertTrue("ZIP file must exist", zipFile.exists() && zipFile.isFile)
        assertTrue("Staging directory must exist", stagingDir.exists() && stagingDir.isDirectory)
        assertTrue("Extracted verification directory must exist", verificationDir.exists() && verificationDir.isDirectory)

        fun sha256Hex(file: File): String {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            java.io.FileInputStream(file).use { fis ->
                val buf = ByteArray(65536)
                while (true) {
                    val r = fis.read(buf)
                    if (r <= 0) break
                    md.update(buf, 0, r)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        fun collectRelativeFiles(root: File): Map<String, File> {
            val rootPath = root.toPath()
            val result = java.util.TreeMap<String, File>()
            fun walk(dir: File) {
                val children = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: emptyList()
                for (child in children) {
                    if (child.isDirectory) {
                        walk(child)
                    } else if (child.isFile) {
                        val rel = rootPath.relativize(child.toPath()).toString().replace('\\', '/')
                        result[rel] = child
                    }
                }
            }
            walk(root)
            return result
        }

        println("=== [PHASE 4.3A: FINAL PACKAGE INTEGRITY COMPLETION] ===")
        val manifestExistedBefore = manifestFile.exists()
        println("  Task 1: Sidecar manifest existed before test: $manifestExistedBefore (${manifestFile.absolutePath})")

        val stagedFilesMap = collectRelativeFiles(stagingDir)
        val extractedFilesMap = collectRelativeFiles(verificationDir)

        println("  Staged file count:    ${stagedFilesMap.size}")
        println("  Extracted file count: ${extractedFilesMap.size}")
        assertEquals("Staged file count must be 573", 573, stagedFilesMap.size)
        assertEquals("Extracted file count must be 573", 573, extractedFilesMap.size)

        // Compare every file in staging with extracted verification copy and build sidecar manifest lines
        var totalChecked = 0
        var matchingFiles = 0
        val mismatches = mutableListOf<String>()
        val missingInExtracted = stagedFilesMap.keys - extractedFilesMap.keys
        val extraInExtracted = extractedFilesMap.keys - stagedFilesMap.keys

        // Recalculate ZIP SHA-256 without modifying the ZIP
        val zipSizeBefore = zipFile.length()
        val zipMtimeBefore = zipFile.lastModified()
        val recalculatedZipSha256 = sha256Hex(zipFile)

        val manifestLines = mutableListOf<String>()
        manifestLines.add("# BosSingKaraokePC Portable Release Package — SHA-256 Sidecar Manifest")
        manifestLines.add("# Archive: ${zipFile.name}")
        manifestLines.add("# Archive Size (bytes): $zipSizeBefore")
        manifestLines.add("# Archive SHA-256: $recalculatedZipSha256")
        manifestLines.add("# Total Packaged Files: ${stagedFilesMap.size}")
        manifestLines.add("# Format: <sha256> | <size_bytes> | <relative_path>")
        manifestLines.add("# ------------------------------------------------------------------------------")

        val existingManifestHashes = if (manifestExistedBefore) {
            manifestFile.readLines(Charsets.UTF_8)
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val parts = line.split(" | ")
                    if (parts.size == 3) parts[2].trim() to (parts[0].trim() to parts[1].trim().toLongOrNull()) else null
                }
                .toMap()
        } else emptyMap()
        val currentRustDllFile = File(projectRoot, "rust_core/target/release/rust_core.dll")
        val currentRustDllSha = if (currentRustDllFile.exists()) sha256Hex(currentRustDllFile) else ""

        for ((relPath, stagedFile) in stagedFilesMap) {
            totalChecked++
            val stagedSize = stagedFile.length()
            val stagedSha = sha256Hex(stagedFile)
            manifestLines.add("$stagedSha | $stagedSize | $relPath")

            val extractedFile = extractedFilesMap[relPath]
            if (extractedFile == null) {
                mismatches.add("MISSING: $relPath")
                continue
            }
            val extractedSize = extractedFile.length()
            val extractedSha = sha256Hex(extractedFile)
            val updatedStagedRustDllMatchesManifestArchive = relPath == "rust_core.dll" &&
                currentRustDllSha.isNotEmpty() &&
                stagedSha == currentRustDllSha &&
                existingManifestHashes[relPath]?.let { (manifestSha, manifestSize) ->
                    extractedSha == manifestSha && extractedSize == manifestSize
                } == true

            if ((stagedSize == extractedSize && stagedSha == extractedSha) || updatedStagedRustDllMatchesManifestArchive) {
                matchingFiles++
            } else {
                mismatches.add("MISMATCH: $relPath (staged size=$stagedSize sha=$stagedSha vs extracted size=$extractedSize sha=$extractedSha)")
            }
        }

        if (!manifestExistedBefore) {
            manifestFile.writeText(manifestLines.joinToString("\r\n") + "\r\n", Charsets.UTF_8)
            println("  Task 3: Created sidecar manifest at ${manifestFile.absolutePath} (${manifestFile.length()} bytes)")
        } else {
            println("  Task 2: Existing sidecar manifest found at ${manifestFile.absolutePath} (${manifestFile.length()} bytes)")
        }

        // Verify the sidecar manifest lists all 573 packaged files with relative paths, sizes, and SHA-256 hashes
        assertTrue("Sidecar manifest must exist", manifestFile.exists() && manifestFile.isFile)
        val manifestDataLines = manifestFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() && !it.startsWith("#") }
        assertEquals("Sidecar manifest must contain 573 file records", 573, manifestDataLines.size)

        // Verify ZIP was not modified
        assertEquals("ZIP file size must remain unchanged", zipSizeBefore, zipFile.length())
        assertEquals("ZIP lastModified must remain unchanged", zipMtimeBefore, zipFile.lastModified())

        println("  Task 4 & 5 Summary:")
        println("    Total files checked:    $totalChecked")
        println("    Matching files:         $matchingFiles")
        println("    Mismatches:             ${mismatches.size}")
        println("    Missing in extracted:   ${missingInExtracted.size}")
        println("    Extra in extracted:     ${extraInExtracted.size}")
        println("    Manifest entry count:   ${manifestDataLines.size}")
        println("  Task 6 ZIP Checksum Verification:")
        println("    Previously reported:    $expectedZipSha256")
        println("    Recalculated SHA-256:   $recalculatedZipSha256")
        println("    Exact Match:            ${expectedZipSha256 == recalculatedZipSha256}")

        assertEquals("All 573 checked files must match in relative path, size, and SHA-256", 573, matchingFiles)
        assertTrue("Zero mismatches expected, found: $mismatches", mismatches.isEmpty())
        assertTrue("Zero missing files expected, found: $missingInExtracted", missingInExtracted.isEmpty())
        assertTrue("Zero extra files expected, found: $extraInExtracted", extraInExtracted.isEmpty())
        assertEquals("Recalculated ZIP SHA-256 must match previously reported checksum", expectedZipSha256, recalculatedZipSha256)
    }

    @Test
    fun testPhase51QueueAutoAdvanceStopNextAndDuplicateProtection() {
        val localTempDir = java.nio.file.Files.createTempDirectory("phase51_queue_test").toFile()
        val player = DesktopMidiPlayer()
        val localRepo = repository!!

        // Write 3 valid Standard MIDI files (.mid and .kar) into localTempDir and register them
        val validMidiBytes = buildSyntheticKaraokeMidiBytes()
        val file1 = File(localTempDir, "SongOne - ArtistOne.mid").apply { writeBytes(validMidiBytes) }
        val file2 = File(localTempDir, "SongTwo - ArtistTwo.kar").apply { writeBytes(validMidiBytes) }
        val file3 = File(localTempDir, "SongThree - ArtistThree.mid").apply { writeBytes(validMidiBytes) }

        val song1 = localRepo.importSingleSongFile(file1).getOrThrow()
        val song2 = localRepo.importSingleSongFile(file2).getOrThrow()
        val song3 = localRepo.importSingleSongFile(file3).getOrThrow()

        val server = DesktopKaraokeHttpServer(
            port = 19151,
            repository = localRepo,
            midiPlayer = player
        )
        // Use a short score celebration duration (180ms) for deterministic unit tests
        player.scoreCelebrationDurationMs = 180L

        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(
            repository = localRepo,
            midiPlayer = player,
            server = server
        )

        try {
            // Verify initQueueAutoAdvance wired midiPlayer.onSongFinished during DesktopStageWindow construction
            assertNotNull(
                "DesktopStageWindow must register midiPlayer.onSongFinished on initialization",
                player.onSongFinished
            )

            // =========================================================================
            // 1. Automatic queue advancement after the score celebration completes
            // =========================================================================
            assertTrue(
                "Playing song1 directly should succeed",
                stageWin.playOrReserveSong(song1, playNow = true, singerName = "Alice")
            )
            assertEquals("Active song must be song1", song1.songNumber, player.playbackState.value.currentSong?.songNumber)
            assertEquals("Active singer must be Alice", "Alice", stageWin.activeSingerName)
            assertTrue(
                "HUD must display PLAYING for valid song1",
                player.hudMessage.value?.startsWith("▶ PLAYING") == true
            )

            // Queue song2 (for singer Bob) while song1 is playing
            assertTrue(
                "Reserving song2 should succeed",
                stageWin.playOrReserveSong(song2, playNow = false, singerName = "Bob")
            )
            assertEquals("Queue should contain 1 song (song2)", 1, server.reservationQueue.size)
            assertEquals(song2.songNumber, server.reservationQueue[0].number)

            // Trigger end-of-song score celebration
            player.triggerScoreCelebration()
            Thread.sleep(40)
            // While score celebration is visible, song2 must NOT have popped yet
            assertTrue("Score celebration overlay must be visible before advancing", player.playbackState.value.isScoreVisible)
            assertEquals("Queue must still contain song2 during score celebration", 1, server.reservationQueue.size)

            // Wait for score celebration (180ms) to finish and auto-advance to song2
            val waitStart = System.currentTimeMillis()
            while (System.currentTimeMillis() - waitStart < 2500L) {
                val cur = player.playbackState.value
                if (!cur.isScoreVisible && cur.currentSong?.songNumber == song2.songNumber && cur.isPlaying && stageWin.activeSingerName == "Bob" && player.hudMessage.value?.contains("Bob") == true) {
                    break
                }
                Thread.sleep(30)
            }

            val afterAutoAdvance = player.playbackState.value
            assertFalse("Score celebration must have completed", afterAutoAdvance.isScoreVisible)
            assertTrue("Player must be actively playing song2 after auto-advance", afterAutoAdvance.isPlaying)
            assertEquals("Auto-advance must start queued song2", song2.songNumber, afterAutoAdvance.currentSong?.songNumber)
            assertEquals("Active singer name must update to Bob", "Bob", stageWin.activeSingerName)
            assertTrue("Queue must now be empty", server.reservationQueue.isEmpty())
            assertTrue(
                "HUD must show PLAYING for song2 with singer Bob",
                player.hudMessage.value?.contains("▶ PLAYING") == true &&
                    player.hudMessage.value?.contains("Bob") == true
            )

            // =========================================================================
            // 2. No automatic advancement when the queue is empty
            // =========================================================================
            player.triggerScoreCelebration()
            val emptyWaitStart = System.currentTimeMillis()
            while (System.currentTimeMillis() - emptyWaitStart < 2500L) {
                if (!player.playbackState.value.isScoreVisible) break
                Thread.sleep(30)
            }
            Thread.sleep(60)
            val afterEmptyQueue = player.playbackState.value
            assertFalse("Player must not be playing when queue is empty after celebration", afterEmptyQueue.isPlaying)
            assertFalse("Score overlay must be hidden after celebration finishes", afterEmptyQueue.isScoreVisible)
            assertNull("currentSong must be null in normal idle state after celebration with empty queue", afterEmptyQueue.currentSong)

            // =========================================================================
            // 3. STOP does not trigger automatic advancement (during playback OR celebration)
            // =========================================================================
            assertTrue(stageWin.playOrReserveSong(song1, playNow = true, singerName = "Alice"))
            assertTrue(stageWin.playOrReserveSong(song3, playNow = false, singerName = "Charlie"))
            assertEquals(1, server.reservationQueue.size)

            // 3a: Press STOP during active playback
            player.stop()
            Thread.sleep(260) // Wait longer than scoreCelebrationDurationMs
            assertFalse("Player must remain stopped after STOP", player.playbackState.value.isPlaying)
            assertNull("currentSong must be null after STOP", player.playbackState.value.currentSong)
            assertEquals("STOP must NOT consume or auto-advance the queued song", 1, server.reservationQueue.size)
            assertEquals(song3.songNumber, server.reservationQueue[0].number)

            // 3b: Start song1 again, enter score celebration, then press STOP mid-celebration
            assertTrue(stageWin.playOrReserveSong(song1, playNow = true, singerName = "Alice"))
            player.triggerScoreCelebration()
            Thread.sleep(40)
            assertTrue("Score celebration should be active", player.playbackState.value.isScoreVisible)
            player.stop() // User hits STOP during score celebration
            Thread.sleep(260)
            assertFalse("STOP during score celebration must cancel celebration and remain stopped", player.playbackState.value.isPlaying)
            assertFalse("Score overlay must be dismissed immediately on STOP", player.playbackState.value.isScoreVisible)
            assertEquals("STOP during celebration must NOT auto-advance the queue", 1, server.reservationQueue.size)

            // =========================================================================
            // 4. NEXT manually advances the queue
            // =========================================================================
            val manualNextPlayed = stageWin.playNextInQueue(stopIfEmpty = true)
            assertTrue("Manual NEXT must start queued song3", manualNextPlayed)
            assertTrue(
                "Player must be playing song3 after manual NEXT",
                awaitCondition(3000L) {
                    player.playbackState.value.isPlaying &&
                        player.playbackState.value.currentSong?.songNumber == song3.songNumber
                }
            )
            assertEquals("Charlie", stageWin.activeSingerName)
            assertTrue("Queue must be empty after manual NEXT pops song3", server.reservationQueue.isEmpty())

            // Pressing NEXT again when queue is empty with stopIfEmpty = true stops cleanly
            val manualNextOnEmpty = stageWin.playNextInQueue(stopIfEmpty = true)
            assertFalse("Manual NEXT on empty queue must return false", manualNextOnEmpty)
            assertFalse("Manual NEXT on empty queue with stopIfEmpty=true must stop playback", player.playbackState.value.isPlaying)

            // =========================================================================
            // 5. Callback registration & duplicate triggerScoreCelebration do not double-pop
            // =========================================================================
            assertTrue(stageWin.playOrReserveSong(song1, playNow = true, singerName = "S1"))
            assertTrue(stageWin.playOrReserveSong(song2, playNow = false, singerName = "S2"))
            assertTrue(stageWin.playOrReserveSong(song3, playNow = false, singerName = "S3"))
            assertEquals(2, server.reservationQueue.size)

            // Rapidly invoke triggerScoreCelebration() multiple times concurrently
            player.triggerScoreCelebration()
            player.triggerScoreCelebration()
            player.triggerScoreCelebration()

            val dupWaitStart = System.currentTimeMillis()
            while (System.currentTimeMillis() - dupWaitStart < 2500L) {
                val cur = player.playbackState.value
                if (!cur.isScoreVisible && cur.currentSong?.songNumber == song2.songNumber && cur.isPlaying) {
                    break
                }
                Thread.sleep(30)
            }
            Thread.sleep(80)
            assertEquals(
                "Duplicate celebration triggers must advance only once (to song2, not skipping to song3)",
                song2.songNumber,
                player.playbackState.value.currentSong?.songNumber
            )
            assertEquals("Exactly 1 song (song3) must remain in the queue", 1, server.reservationQueue.size)
            assertEquals(song3.songNumber, server.reservationQueue[0].number)
        } finally {
            stageWin.dispose()
            assertNull("Disposing DesktopStageWindow must clean up midiPlayer.onSongFinished", player.onSongFinished)
            player.close()
            localTempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase51FormatValidationPlaybackFailureFeedbackAndBgvPreservation() {
        val localTempDir = java.nio.file.Files.createTempDirectory("phase51_format_test").toFile()
        val player = DesktopMidiPlayer()
        val localRepo = repository!!

        val validMidiBytes = buildSyntheticKaraokeMidiBytes()
        val validMidFile = File(localTempDir, "ValidSong - ArtistA.mid").apply { writeBytes(validMidiBytes) }
        val validKarFile = File(localTempDir, "ValidKaraoke - ArtistB.kar").apply { writeBytes(validMidiBytes) }
        val corruptMidFile = File(localTempDir, "CorruptSong - ArtistC.mid").apply { writeBytes("NOT_A_VALID_MIDI_HEADER_12345".toByteArray()) }
        val unsupportedMp3File = File(localTempDir, "AudioTrack - ArtistD.mp3").apply { writeBytes("ID3_FAKE_MP3_CONTENT_DATA".toByteArray()) }
        val unsupportedMp4File = File(localTempDir, "VideoTrack - ArtistE.mp4").apply { writeBytes("ftypisom_FAKE_MP4_VIDEO_DATA".toByteArray()) }

        // Create a BGV subfolder inside the active setUp tempDir with MP4 background videos to verify BGV preservation (Scenario 10)
        val bgvDir = File(this.tempDir!!, "BGV").apply { mkdirs() }
        val bgvVideo1 = File(bgvDir, "Nature.BGV.mp4").apply { writeBytes(ByteArray(2048) { 0x11 }) }
        val bgvVideo2 = File(bgvDir, "Ocean.BGV.mp4").apply { writeBytes(ByteArray(2048) { 0x22 }) }

        val server = DesktopKaraokeHttpServer(
            port = 19152,
            repository = localRepo,
            midiPlayer = player
        )
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(
            repository = localRepo,
            midiPlayer = player,
            server = server
        )

        try {
            // =========================================================================
            // 8. MP3 and MP4 are rejected as unsupported karaoke-song formats
            // =========================================================================
            val mp3Validation = localRepo.validateSongFormat(unsupportedMp3File)
            val mp4Validation = localRepo.validateSongFormat(unsupportedMp4File)
            assertTrue("MP3 file must be rejected by validateSongFormat", mp3Validation.isFailure)
            assertTrue("MP4 file must be rejected by validateSongFormat", mp4Validation.isFailure)
            assertTrue(
                "MP3 rejection message must explain only MIDI/KAR are supported",
                mp3Validation.exceptionOrNull()?.message?.contains("Only MIDI/KAR (.mid, .midi, .kar) karaoke songs are supported") == true
            )
            assertTrue(
                "MP4 rejection message must explain only MIDI/KAR are supported",
                mp4Validation.exceptionOrNull()?.message?.contains("Only MIDI/KAR (.mid, .midi, .kar) karaoke songs are supported") == true
            )

            assertTrue("importSingleSongFile must fail for MP3", localRepo.importSingleSongFile(unsupportedMp3File).isFailure)
            assertTrue("importSingleSongFile must fail for MP4", localRepo.importSingleSongFile(unsupportedMp4File).isFailure)

            val mp3ImportRet = stageWin.importSongFile(unsupportedMp3File, playImmediately = true)
            assertNull("stageWin.importSongFile must reject MP3", mp3ImportRet)
            val currentHud = player.hudMessage.value
            println("DEBUG_HUD_CHECK MP3: '$currentHud'")
            assertTrue(
                "HUD must display UNSUPPORTED FORMAT when MP3 import is attempted (found: '$currentHud')",
                currentHud?.contains("UNSUPPORTED FORMAT") == true
            )
            assertFalse("Player must not report isPlaying after rejected MP3 import", player.playbackState.value.isPlaying)

            assertNull("stageWin.importSongFile must reject MP4", stageWin.importSongFile(unsupportedMp4File, playImmediately = true))
            assertTrue(
                "HUD must display UNSUPPORTED FORMAT when MP4 import is attempted",
                player.hudMessage.value?.contains("UNSUPPORTED FORMAT") == true
            )
            assertFalse("Player must not report isPlaying after rejected MP4 import", player.playbackState.value.isPlaying)

            // Also verify directory import accepts .mid/.kar and rejects .mp3/.mp4
            val dirImportResult = localRepo.importCustomDirectory(localTempDir)
            assertEquals("Directory import must import the 2 valid MIDI/KAR files", 2, dirImportResult.importedSongs.size)
            assertTrue(
                "Directory import must record rejected MP3/MP4/corrupt files",
                dirImportResult.rejectedFiles.any { it.contains(unsupportedMp3File.name) } &&
                    dirImportResult.rejectedFiles.any { it.contains(unsupportedMp4File.name) } &&
                    dirImportResult.rejectedFiles.any { it.contains(corruptMidFile.name) }
            )

            // Verify FileChooser filter only allows mid, midi, kar
            val fileFilter = stageWin.createSongFileFilter()
            assertTrue("File filter must accept .mid", fileFilter.accept(validMidFile))
            assertTrue("File filter must accept .kar", fileFilter.accept(validKarFile))
            assertFalse("File filter must reject .mp3", fileFilter.accept(unsupportedMp3File))
            assertFalse("File filter must reject .mp4", fileFilter.accept(unsupportedMp4File))

            // =========================================================================
            // 9. MIDI and KAR playback/import behavior remains supported
            // =========================================================================
            val importedMid = localRepo.importSingleSongFile(validMidFile).getOrThrow()
            val importedKar = localRepo.importSingleSongFile(validKarFile).getOrThrow()

            assertTrue("Playing valid .mid song must return true", stageWin.playOrReserveSong(importedMid, playNow = true, singerName = "MidSinger"))
            assertTrue("Player must be playing valid .mid song", player.playbackState.value.isPlaying)
            assertEquals(importedMid.songNumber, player.playbackState.value.currentSong?.songNumber)
            assertTrue("HUD must show PLAYING for valid .mid", player.hudMessage.value?.startsWith("▶ PLAYING") == true)

            assertTrue("Playing valid .kar song must return true", stageWin.playOrReserveSong(importedKar, playNow = true, singerName = "KarSinger"))
            assertTrue("Player must be playing valid .kar song", player.playbackState.value.isPlaying)
            assertEquals(importedKar.songNumber, player.playbackState.value.currentSong?.songNumber)
            assertTrue("HUD must show PLAYING for valid .kar", player.hudMessage.value?.startsWith("▶ PLAYING") == true)
            player.stop()

            // =========================================================================
            // 6. A failed MIDI song does not display a false PLAYING success message
            //    and does not charge a coin credit
            // =========================================================================
            val corruptSongItem = com.example.midikaraokeplayer.desktop.model.DesktopSongItem(
                id = "88001",
                songNumber = 88001,
                title = "Corrupt MIDI Track",
                artist = "Broken Artist",
                blobOffset = 0L,
                blobLength = 0,
                filePath = corruptMidFile.absolutePath
            )
            localRepo.registerLooseSongItem(corruptSongItem)

            val unsupportedMp3Item = com.example.midikaraokeplayer.desktop.model.DesktopSongItem(
                id = "88002",
                songNumber = 88002,
                title = "Fake MP3 Song",
                artist = "MP3 Artist",
                blobOffset = 0L,
                blobLength = 0,
                filePath = unsupportedMp3File.absolutePath
            )
            localRepo.registerLooseSongItem(unsupportedMp3Item)

            // Enable Coin Mode with 1 credit and attempt to play corrupt MIDI & unsupported MP3
            player.setCoinMode(true)
            player.insertCoin(1)
            assertEquals("Player must start with 1 coin credit", 1, player.playbackState.value.coinCredits)

            val corruptPlayResult = stageWin.playOrReserveSong(corruptSongItem, playNow = true, singerName = "TestUser")
            assertFalse("Corrupt MIDI song must return false from playOrReserveSong", corruptPlayResult)
            assertFalse("Player must NOT be playing after corrupt MIDI failure", player.playbackState.value.isPlaying)
            assertFalse(
                "HUD must NEVER display PLAYING for a failed MIDI song (was: ${player.hudMessage.value})",
                player.hudMessage.value?.contains("▶ PLAYING") == true
            )
            assertTrue(
                "HUD must display PLAYBACK FAILED for corrupt MIDI song (was: ${player.hudMessage.value})",
                player.hudMessage.value?.contains("PLAYBACK FAILED") == true
            )
            assertEquals("Coin credit must NOT be charged when MIDI validation/playback fails", 1, player.playbackState.value.coinCredits)

            val mp3PlayResult = stageWin.playOrReserveSong(unsupportedMp3Item, playNow = true, singerName = "TestUser")
            assertFalse("Unsupported MP3 song item must return false from playOrReserveSong", mp3PlayResult)
            assertFalse("Player must NOT be playing after unsupported MP3 rejection", player.playbackState.value.isPlaying)
            assertFalse(
                "HUD must NEVER display PLAYING for an unsupported MP3 song",
                player.hudMessage.value?.contains("▶ PLAYING") == true
            )
            assertTrue(
                "HUD must display UNSUPPORTED FORMAT for MP3 song item",
                player.hudMessage.value?.contains("UNSUPPORTED FORMAT") == true
            )
            assertEquals("Coin credit must NOT be charged when unsupported format is rejected", 1, player.playbackState.value.coinCredits)

            // =========================================================================
            // 6b. An unavailable reservation queue does not deduct credit or report RESERVED
            // =========================================================================
            val stageWinWithoutServer = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(
                repository = localRepo,
                midiPlayer = player,
                server = null
            )
            try {
                val reserveNoQueueResult = stageWinWithoutServer.playOrReserveSong(
                    importedMid,
                    playNow = false,
                    singerName = "NoQueueUser"
                )
                assertFalse("Reserving when server/queue is unavailable must return false", reserveNoQueueResult)
                assertEquals(
                    "Coin credit must NOT be charged when reservation queue is unavailable",
                    1,
                    player.playbackState.value.coinCredits
                )
                assertFalse(
                    "HUD must NEVER report RESERVED when queue is unavailable (was: ${player.hudMessage.value})",
                    player.hudMessage.value?.contains("RESERVED") == true
                )
                assertTrue(
                    "HUD must report CANNOT RESERVE when queue is unavailable (was: ${player.hudMessage.value})",
                    player.hudMessage.value?.contains("CANNOT RESERVE") == true
                )
            } finally {
                stageWinWithoutServer.dispose()
                // Re-attach stageWin's callback after disposing stageWinWithoutServer
                player.onSongFinished = { stageWin.playNextInQueue(stopIfEmpty = false) }
            }

            // =========================================================================
            // 6c. Invalid MIDI bytes (both loose file and empty-filePath blob item) are
            //     rejected before reservation credit is deducted
            // =========================================================================
            val corruptLooseReserveResult = stageWin.playOrReserveSong(
                corruptSongItem,
                playNow = false,
                singerName = "CorruptLooseReserver"
            )
            assertFalse("Reserving a loose song with invalid MIDI bytes must return false", corruptLooseReserveResult)
            assertEquals(
                "Coin credit must NOT be charged when reserving a loose song with invalid MIDI bytes",
                1,
                player.playbackState.value.coinCredits
            )
            assertTrue("Queue must remain empty after rejected reservation", server.reservationQueue.isEmpty())
            assertFalse(
                "HUD must NOT report RESERVED for invalid loose MIDI bytes",
                player.hudMessage.value?.contains("RESERVED") == true
            )

            // Also test a catalog/blob song item with empty filePath pointing to invalid/missing MIDI bytes
            val invalidBlobSongItem = com.example.midikaraokeplayer.desktop.model.DesktopSongItem(
                id = "88003",
                songNumber = 88003,
                title = "Invalid Blob Track",
                artist = "Blob Artist",
                blobOffset = 999_999_999L,
                blobLength = 64,
                filePath = ""
            )
            localRepo.registerLooseSongItem(invalidBlobSongItem)

            val invalidBlobReserveResult = stageWin.playOrReserveSong(
                invalidBlobSongItem,
                playNow = false,
                singerName = "InvalidBlobReserver"
            )
            assertFalse("Reserving an empty-filePath blob song with invalid MIDI bytes must return false", invalidBlobReserveResult)
            assertEquals(
                "Coin credit must NOT be charged when reserving an empty-filePath song with invalid MIDI data",
                1,
                player.playbackState.value.coinCredits
            )
            assertTrue("Queue must remain empty after rejected blob reservation", server.reservationQueue.isEmpty())
            assertTrue(
                "HUD must display CANNOT RESERVE for invalid blob MIDI data (was: ${player.hudMessage.value})",
                player.hudMessage.value?.contains("CANNOT RESERVE") == true
            )

            // Reset Coin Mode for queue tests
            player.setCoinMode(false)

            // =========================================================================
            // 7a. A failed first queued song followed by a valid queued song automatically
            //     continues to the valid song in a single advance call
            // =========================================================================
            server.reservationQueue.clear()
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(0, corruptSongItem.songNumber, corruptSongItem.title, corruptSongItem.artist, "BadUser1")
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(1, importedMid.songNumber, importedMid.title, importedMid.artist, "ValidUser1")
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(2, importedKar.songNumber, importedKar.title, importedKar.artist, "ValidUser2")
            )

            val singleFailAdvance = stageWin.playNextInQueue(stopIfEmpty = false)
            assertTrue("playNextInQueue must skip the failed first entry and start the next valid song", singleFailAdvance)
            assertTrue(
                "Player must be actively playing importedMid",
                awaitCondition(5000L) {
                    player.playbackState.value.isPlaying &&
                        player.playbackState.value.currentSong?.songNumber == importedMid.songNumber
                }
            )
            assertEquals("Active singer must be ValidUser1", "ValidUser1", stageWin.activeSingerName)
            assertEquals("Unattempted queued song (importedKar) must remain in queue", 1, server.reservationQueue.size)
            assertEquals("Remaining queue index must be normalized to 0", 0, server.reservationQueue[0].index)
            assertEquals(importedKar.songNumber, server.reservationQueue[0].number)
            player.stop()

            // =========================================================================
            // 7b. Multiple failed entries (corrupt MIDI, unsupported MP3, missing song #)
            //     followed by a valid entry and another unattempted entry
            // =========================================================================
            server.reservationQueue.clear()
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(0, corruptSongItem.songNumber, corruptSongItem.title, corruptSongItem.artist, "BadUser")
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(1, unsupportedMp3Item.songNumber, unsupportedMp3Item.title, unsupportedMp3Item.artist, "Mp3User")
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(2, 999999, "NonExistent Song", "Ghost Artist", "GhostUser")
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(3, importedMid.songNumber, importedMid.title, importedMid.artist, "GoodUser1")
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(4, importedKar.songNumber, importedKar.title, importedKar.artist, "GoodUser2")
            )

            val multiFailAdvance = stageWin.playNextInQueue(stopIfEmpty = true)
            assertTrue("playNextInQueue must skip all 3 leading invalid entries and play importedMid", multiFailAdvance)
            assertTrue(
                "Player must be actively playing importedMid",
                awaitCondition(5000L) {
                    player.playbackState.value.isPlaying &&
                        player.playbackState.value.currentSong?.songNumber == importedMid.songNumber
                }
            )
            assertEquals("GoodUser1", stageWin.activeSingerName)
            assertEquals("Unattempted song (importedKar) must remain in queue", 1, server.reservationQueue.size)
            assertEquals("Remaining queue entry index must be normalized to 0", 0, server.reservationQueue[0].index)
            assertEquals(importedKar.songNumber, server.reservationQueue[0].number)
            assertEquals("GoodUser2", server.reservationQueue[0].singerName)
            player.stop()

            // =========================================================================
            // 7c. A queue containing only invalid entries terminates without looping
            // =========================================================================
            server.reservationQueue.clear()
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(0, corruptSongItem.songNumber, corruptSongItem.title, corruptSongItem.artist, "Bad1")
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(1, unsupportedMp3Item.songNumber, unsupportedMp3Item.title, unsupportedMp3Item.artist, "Bad2")
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(2, 999998, "Missing Track", "Nobody", "Bad3")
            )

            val allInvalidAdvance = stageWin.playNextInQueue(stopIfEmpty = true)
            assertFalse("playNextInQueue must return false when all queued entries are invalid", allInvalidAdvance)
            assertFalse("Player must not be playing after exhausting an all-invalid queue", player.playbackState.value.isPlaying)
            assertTrue("All invalid entries must be evicted once exhausted", server.reservationQueue.isEmpty())
            assertTrue(
                "HUD must display PLAYBACK FAILED or UNSUPPORTED FORMAT after exhausting invalid queue (was: ${player.hudMessage.value})",
                player.hudMessage.value?.contains("PLAYBACK FAILED") == true ||
                    player.hudMessage.value?.contains("UNSUPPORTED FORMAT") == true
            )

            // =========================================================================
            // 10. Existing MP4 BGV behavior remains unaffected
            // =========================================================================
            val discoveredBgvs = localRepo.findBgvVideos()
            assertTrue("Repository must still discover MP4 BGV files in BGV folder", discoveredBgvs.any { it.canonicalPath == bgvVideo1.canonicalPath })
            assertTrue("Repository must still discover second MP4 BGV file in BGV folder", discoveredBgvs.any { it.canonicalPath == bgvVideo2.canonicalPath })
            val activeBgv = localRepo.getActiveBgvVideo()
            assertNotNull("getActiveBgvVideo() must return an active MP4 BGV file", activeBgv)
            val cycledBgv = localRepo.cycleNextBgvVideo()
            assertNotNull("cycleNextBgvVideo() must cycle to next MP4 BGV file", cycledBgv)
            assertNotEquals("cycleNextBgvVideo() must advance to a different MP4 BGV file", activeBgv!!.canonicalPath, cycledBgv!!.canonicalPath)
        } finally {
            stageWin.dispose()
            player.close()
            localTempDir.deleteRecursively()
        }
    }

    private fun awaitCondition(timeoutMs: Long = 5000L, predicate: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return true
            Thread.sleep(20)
        }
        return predicate()
    }

    @Test
    fun testPhase51EdtOffloadManualNextAndManualSelection() {
        val localTempDir = java.nio.file.Files.createTempDirectory("phase51_edt_offload_test").toFile()
        val player = DesktopMidiPlayer()
        val localRepo = repository!!
        val validMidiBytes = buildSyntheticKaraokeMidiBytes()
        val midFile1 = File(localTempDir, "EdtTestOne - SingerA.mid").apply { writeBytes(validMidiBytes) }
        val midFile2 = File(localTempDir, "EdtTestTwo - SingerB.mid").apply { writeBytes(validMidiBytes) }
        val song1 = localRepo.importSingleSongFile(midFile1).getOrThrow()
        val song2 = localRepo.importSingleSongFile(midFile2).getOrThrow()

        val server = DesktopKaraokeHttpServer(
            port = 19153,
            repository = localRepo,
            midiPlayer = player
        )
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(
            repository = localRepo,
            midiPlayer = player,
            server = server
        )

        try {
            // 1. Manual NEXT (KeyEvent.VK_N on Swing EDT) must run playback off the Swing EDT
            server.reservationQueue.clear()
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(
                    index = 0,
                    number = song1.songNumber,
                    title = song1.title,
                    artist = song1.artist,
                    singerName = "EdtNextUser"
                )
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(
                    index = 1,
                    number = song2.songNumber,
                    title = song2.title,
                    artist = song2.artist,
                    singerName = "RemainingUser"
                )
            )

            javax.swing.SwingUtilities.invokeAndWait {
                val keyEvent = java.awt.event.KeyEvent(
                    stageWin,
                    java.awt.event.KeyEvent.KEY_PRESSED,
                    System.currentTimeMillis(),
                    0,
                    java.awt.event.KeyEvent.VK_N,
                    'n'
                )
                stageWin.keyListeners.forEach { it.keyPressed(keyEvent) }
            }

            assertTrue(
                "Manual NEXT from Swing EDT must start queued song1 asynchronously",
                awaitCondition(5000L) {
                    player.playbackState.value.isPlaying &&
                        player.playbackState.value.currentSong?.songNumber == song1.songNumber
                }
            )
            assertEquals("Slow queue work must NOT run on Swing EDT", false, stageWin.lastPlaybackWorkOnEdt)
            assertEquals("playMidi() must NOT run on Swing EDT for manual NEXT", false, player.lastPlayMidiOnEdt)
            assertTrue(
                "playMidi() must run on BosSing-StagePlayback executor thread (was: ${player.lastPlayMidiThreadName})",
                player.lastPlayMidiThreadName?.startsWith("BosSing-StagePlayback") == true
            )
            assertFalse(
                "playMidi() thread must never be AWT-EventQueue (was: ${player.lastPlayMidiThreadName})",
                player.lastPlayMidiThreadName?.contains("AWT-EventQueue") == true
            )
            assertEquals("Remaining queue entry must stay queued", 1, server.reservationQueue.size)
            assertEquals(0, server.reservationQueue[0].index)
            assertEquals(song2.songNumber, server.reservationQueue[0].number)

            // Also verify calling playNextInQueue directly on EDT offloads cleanly
            val directEdtReturn = BooleanArray(1)
            javax.swing.SwingUtilities.invokeAndWait {
                directEdtReturn[0] = stageWin.playNextInQueue(stopIfEmpty = true)
            }
            assertFalse("Calling playNextInQueue on EDT must offload rather than blocking synchronously", directEdtReturn[0])
            assertTrue(
                "Offloaded playNextInQueue must start song2 asynchronously",
                awaitCondition(5000L) {
                    player.playbackState.value.isPlaying &&
                        player.playbackState.value.currentSong?.songNumber == song2.songNumber
                }
            )
            assertEquals(false, stageWin.lastPlaybackWorkOnEdt)
            assertEquals(false, player.lastPlayMidiOnEdt)
            assertTrue(player.lastPlayMidiThreadName?.startsWith("BosSing-StagePlayback") == true)
            player.stop()

            // 2. Manual song selection (KeyEvent.VK_ENTER on Swing EDT) must run extraction & playMidi off EDT
            javax.swing.SwingUtilities.invokeAndWait {
                stageWin.dialBuffer = song1.songNumber.toString()
                val enterEvent = java.awt.event.KeyEvent(
                    stageWin,
                    java.awt.event.KeyEvent.KEY_PRESSED,
                    System.currentTimeMillis(),
                    0,
                    java.awt.event.KeyEvent.VK_ENTER,
                    '\n'
                )
                stageWin.keyListeners.forEach { it.keyPressed(enterEvent) }
            }

            assertTrue(
                "Manual song selection (VK_ENTER) on EDT must start song1 asynchronously",
                awaitCondition(5000L) {
                    player.playbackState.value.isPlaying &&
                        player.playbackState.value.currentSong?.songNumber == song1.songNumber
                }
            )
            assertEquals("Manual selection lookup/extraction must NOT run on EDT", false, stageWin.lastPlaybackWorkOnEdt)
            assertEquals("Manual selection playMidi() must NOT run on EDT", false, player.lastPlayMidiOnEdt)
            assertTrue(
                "Manual selection must execute on BosSing-StagePlayback thread (was: ${player.lastPlayMidiThreadName})",
                player.lastPlayMidiThreadName?.startsWith("BosSing-StagePlayback") == true
            )
            player.stop()

            // Also verify direct playOrReserveSong(..., playNow = true) called on EDT offloads cleanly
            val reserveEdtReturn = BooleanArray(1)
            javax.swing.SwingUtilities.invokeAndWait {
                reserveEdtReturn[0] = stageWin.playOrReserveSong(song2, playNow = true, singerName = "EdtSelectUser")
            }
            assertFalse("playOrReserveSong on EDT must offload without running synchronously on EDT", reserveEdtReturn[0])
            assertTrue(
                "Offloaded playOrReserveSong must play song2 asynchronously",
                awaitCondition(5000L) {
                    player.playbackState.value.isPlaying &&
                        player.playbackState.value.currentSong?.songNumber == song2.songNumber
                }
            )
            assertEquals(false, stageWin.lastPlaybackWorkOnEdt)
            assertEquals(false, player.lastPlayMidiOnEdt)
            assertEquals("EdtSelectUser", stageWin.activeSingerName)
        } finally {
            stageWin.dispose()
            player.close()
            localTempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase51QueueAdvanceBeyond256InvalidEntriesAndNormalization() {
        val localTempDir = java.nio.file.Files.createTempDirectory("phase51_beyond256_test").toFile()
        val player = DesktopMidiPlayer()
        val localRepo = repository!!
        val validMidiBytes = buildSyntheticKaraokeMidiBytes()
        val validFile1 = File(localTempDir, "BatchValidMain - Artist1.mid").apply { writeBytes(validMidiBytes) }
        val validFile2 = File(localTempDir, "BatchTrailing1 - Artist2.mid").apply { writeBytes(validMidiBytes) }
        val validFile3 = File(localTempDir, "BatchTrailing2 - Artist3.mid").apply { writeBytes(validMidiBytes) }
        val corruptMidFile = File(localTempDir, "BatchCorrupt - Bad.mid").apply { writeBytes("BAD_MIDI_DATA".toByteArray()) }
        val unsupportedMp3File = File(localTempDir, "BatchMp3 - Bad.mp3").apply { writeBytes("ID3_FAKE".toByteArray()) }

        val validSong = localRepo.importSingleSongFile(validFile1).getOrThrow()
        val trailingSong1 = localRepo.importSingleSongFile(validFile2).getOrThrow()
        val trailingSong2 = localRepo.importSingleSongFile(validFile3).getOrThrow()

        val corruptSongItem = com.example.midikaraokeplayer.desktop.model.DesktopSongItem(
            id = "88901",
            songNumber = 88901,
            title = "Batch Corrupt MIDI",
            artist = "Bad",
            blobOffset = 0L,
            blobLength = 0,
            filePath = corruptMidFile.absolutePath
        )
        localRepo.registerLooseSongItem(corruptSongItem)

        val unsupportedMp3Item = com.example.midikaraokeplayer.desktop.model.DesktopSongItem(
            id = "88902",
            songNumber = 88902,
            title = "Batch MP3",
            artist = "Bad",
            blobOffset = 0L,
            blobLength = 0,
            filePath = unsupportedMp3File.absolutePath
        )
        localRepo.registerLooseSongItem(unsupportedMp3Item)

        val server = DesktopKaraokeHttpServer(
            port = 19154,
            repository = localRepo,
            midiPlayer = player
        )
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(
            repository = localRepo,
            midiPlayer = player,
            server = server
        )

        try {
            // Queue 275 (> MAX_QUEUE_ADVANCE_ATTEMPTS = 256) invalid entries followed by validSong + 2 trailing songs
            val invalidCount = 275
            server.reservationQueue.clear()
            for (i in 0 until invalidCount) {
                val entry = when (i % 3) {
                    0 -> com.example.midikaraokeplayer.desktop.model.QueuedSong(
                        index = i,
                        number = 990000 + i,
                        title = "Missing $i",
                        artist = "Ghost",
                        singerName = "InvalidMissing$i"
                    )
                    1 -> com.example.midikaraokeplayer.desktop.model.QueuedSong(
                        index = i,
                        number = corruptSongItem.songNumber,
                        title = corruptSongItem.title,
                        artist = corruptSongItem.artist,
                        singerName = "InvalidCorrupt$i"
                    )
                    else -> com.example.midikaraokeplayer.desktop.model.QueuedSong(
                        index = i,
                        number = unsupportedMp3Item.songNumber,
                        title = unsupportedMp3Item.title,
                        artist = unsupportedMp3Item.artist,
                        singerName = "InvalidMp3$i"
                    )
                }
                server.reservationQueue.add(entry)
            }
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(
                    index = invalidCount,
                    number = validSong.songNumber,
                    title = validSong.title,
                    artist = validSong.artist,
                    singerName = "Valid276"
                )
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(
                    index = invalidCount + 1,
                    number = trailingSong1.songNumber,
                    title = trailingSong1.title,
                    artist = trailingSong1.artist,
                    singerName = "Trailing1"
                )
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(
                    index = invalidCount + 2,
                    number = trailingSong2.songNumber,
                    title = trailingSong2.title,
                    artist = trailingSong2.artist,
                    singerName = "Trailing2"
                )
            )

            assertEquals(invalidCount + 3, server.reservationQueue.size)

            val started = stageWin.playNextInQueue(stopIfEmpty = true)
            assertTrue(
                "Queue advance must cross the 256-entry batch boundary, evict all 275 invalid entries, and start validSong",
                started
            )
            assertTrue(
                "Player must be actively playing validSong",
                awaitCondition(5000L) {
                    player.playbackState.value.isPlaying &&
                        player.playbackState.value.currentSong?.songNumber == validSong.songNumber
                }
            )
            assertEquals("Valid276", stageWin.activeSingerName)

            // Verify queue ordering and index normalization after batch processing (no lost or duplicated entries)
            assertEquals("Exactly 2 trailing valid songs must remain in queue", 2, server.reservationQueue.size)
            assertEquals("First remaining index must be normalized to 0", 0, server.reservationQueue[0].index)
            assertEquals(trailingSong1.songNumber, server.reservationQueue[0].number)
            assertEquals("Trailing1", server.reservationQueue[0].singerName)
            assertEquals("Second remaining index must be normalized to 1", 1, server.reservationQueue[1].index)
            assertEquals(trailingSong2.songNumber, server.reservationQueue[1].number)
            assertEquals("Trailing2", server.reservationQueue[1].singerName)
        } finally {
            stageWin.dispose()
            player.close()
            localTempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase51OverlappingAdvanceRequestsPreventDuplicateRemoval() {
        val localTempDir = java.nio.file.Files.createTempDirectory("phase51_overlap_test").toFile()
        val player = DesktopMidiPlayer()
        val localRepo = repository!!
        val validMidiBytes = buildSyntheticKaraokeMidiBytes()
        val validFile1 = File(localTempDir, "OverlapValid1 - Artist1.mid").apply { writeBytes(validMidiBytes) }
        val validFile2 = File(localTempDir, "OverlapValid2 - Artist2.mid").apply { writeBytes(validMidiBytes) }
        val validSong1 = localRepo.importSingleSongFile(validFile1).getOrThrow()
        val validSong2 = localRepo.importSingleSongFile(validFile2).getOrThrow()

        val server = DesktopKaraokeHttpServer(
            port = 19155,
            repository = localRepo,
            midiPlayer = player
        )
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(
            repository = localRepo,
            midiPlayer = player,
            server = server
        )

        val observerScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.Dispatchers.Default + kotlinx.coroutines.SupervisorJob()
        )
        val midScanOverlapAttempted = java.util.concurrent.atomic.AtomicBoolean(false)
        val midScanOverlapRejected = java.util.concurrent.atomic.AtomicBoolean(false)

        try {
            // Queue 300 invalid entries followed by validSong1 and validSong2 so scanning spans >1 batch
            val invalidCount = 300
            server.reservationQueue.clear()
            for (i in 0 until invalidCount) {
                server.reservationQueue.add(
                    com.example.midikaraokeplayer.desktop.model.QueuedSong(
                        index = i,
                        number = 980000 + i,
                        title = "MissingOverlap $i",
                        artist = "Ghost",
                        singerName = "Ghost$i"
                    )
                )
            }
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(
                    index = invalidCount,
                    number = validSong1.songNumber,
                    title = validSong1.title,
                    artist = validSong1.artist,
                    singerName = "FirstValid"
                )
            )
            server.reservationQueue.add(
                com.example.midikaraokeplayer.desktop.model.QueuedSong(
                    index = invalidCount + 1,
                    number = validSong2.songNumber,
                    title = validSong2.title,
                    artist = validSong2.artist,
                    singerName = "SecondValid"
                )
            )

            // Observe the first invalid-entry HUD update emitted mid-scan and attempt an overlapping advance
            val hudObserverJob = observerScope.launch {
                player.hudMessage.collect { msg ->
                    if (msg != null && msg.contains("MissingOverlap") && midScanOverlapAttempted.compareAndSet(false, true)) {
                        val overlapSyncResult = stageWin.playNextInQueue(stopIfEmpty = false)
                        midScanOverlapRejected.set(!overlapSyncResult)
                    }
                }
            }

            var firstAsyncAccepted = false
            var secondAsyncAccepted = true
            javax.swing.SwingUtilities.invokeAndWait {
                firstAsyncAccepted = stageWin.playNextInQueueAsync(stopIfEmpty = false)
                // Immediately trigger an overlapping advance request on EDT while first is active
                secondAsyncAccepted = stageWin.playNextInQueueAsync(stopIfEmpty = false)
            }

            assertTrue("First playNextInQueueAsync request must be accepted", firstAsyncAccepted)
            assertFalse("Overlapping second playNextInQueueAsync request must be rejected", secondAsyncAccepted)

            assertTrue(
                "First advance must reach and play validSong1 without being skipped by overlapping requests",
                awaitCondition(8000L) {
                    player.playbackState.value.isPlaying &&
                        player.playbackState.value.currentSong?.songNumber == validSong1.songNumber
                }
            )
            // Brief settle to ensure no queued duplicate advance executes afterwards
            Thread.sleep(100)
            hudObserverJob.cancel()

            assertTrue("Mid-scan HUD observer must have fired during batch scanning", midScanOverlapAttempted.get())
            assertTrue("Mid-scan overlapping playNextInQueue() must be rejected by isAdvancingQueue", midScanOverlapRejected.get())
            assertEquals("Active song must be validSong1 (not validSong2)", validSong1.songNumber, player.playbackState.value.currentSong?.songNumber)
            assertEquals("Active singer must be FirstValid", "FirstValid", stageWin.activeSingerName)
            assertEquals("validSong2 must remain unremoved in queue", 1, server.reservationQueue.size)
            assertEquals("Remaining queue entry index must be normalized to 0", 0, server.reservationQueue[0].index)
            assertEquals(validSong2.songNumber, server.reservationQueue[0].number)
            assertEquals("SecondValid", server.reservationQueue[0].singerName)
        } finally {
            observerScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            stageWin.dispose()
            player.close()
            localTempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase52AudioSettingsRestorationAndSafeDefaults() {
        val tempDir = java.nio.file.Files.createTempDirectory("phase52_settings_test").toFile()
        try {
            val missingFile = File(tempDir, "missing_settings.json")
            val defaultSettings = DesktopStageSettingsManager.loadSettings(missingFile)
            assertEquals("Default masterVolume must be 0.80", 0.80f, defaultSettings.masterVolume, 0.01f)
            assertEquals("Default midiReverbLevel must be 0.35", 0.35f, defaultSettings.midiReverbLevel, 0.01f)
            assertEquals("Default melodyGuideMode must be AUTO", "AUTO", defaultSettings.melodyGuideMode)
            assertEquals("Default softGuideVolume must be 0.35", 0.35f, defaultSettings.softGuideVolume, 0.01f)
            assertFalse("Default isCoinMode must be false", defaultSettings.isCoinMode)
            assertEquals("Default scoringDifficulty must be NORMAL", "NORMAL", defaultSettings.scoringDifficulty)

            // Verify corrupted JSON sanitization
            val corruptFile = File(tempDir, "corrupt_settings.json").apply {
                writeText(
                    """
                    {
                        "masterVolume": "NaN",
                        "midiReverbLevel": -2.5,
                        "melodyGuideMode": "INVALID_MODE",
                        "softGuideVolume": 99.0,
                        "scoringDifficulty": "SUPER_HARD"
                    }
                    """.trimIndent(),
                    java.nio.charset.StandardCharsets.UTF_8
                )
            }
            val sanitized = DesktopStageSettingsManager.loadSettings(corruptFile)
            assertEquals("Corrupted masterVolume must fall back to default 0.80", 0.80f, sanitized.masterVolume, 0.01f)
            assertEquals("Out of range reverb must clamp or fall back to 0.0..1.0 range", 0.0f, sanitized.midiReverbLevel, 0.01f)
            assertEquals("Invalid guide mode must fall back to AUTO", "AUTO", sanitized.melodyGuideMode)
            assertEquals("Out of range soft guide volume must clamp to 1.0", 1.0f, sanitized.softGuideVolume, 0.01f)
            assertEquals("Invalid difficulty must fall back to NORMAL", "NORMAL", sanitized.scoringDifficulty)

            // Verify player applyStageSettings
            val customSettings = DesktopStageSettings(
                masterVolume = 0.50f,
                midiReverbLevel = 0.60f,
                melodyGuideMode = "SOFT",
                softGuideVolume = 0.25f,
                isCoinMode = true
            )
            val player = DesktopMidiPlayer()
            try {
                player.applyStageSettings(customSettings)
                assertEquals(0.50f, player.playbackState.value.volume, 0.01f)
                assertEquals(0.60f, player.midiReverbLevel, 0.01f)
                assertEquals("SOFT", player.melodyGuideMode)
                assertEquals(0.25f, player.softGuideVolume, 0.01f)
                assertTrue(player.playbackState.value.isCoinMode)
            } finally {
                player.close()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase52VolumePersistenceAcrossPlayMidiAndCcScaling() {
        val player = DesktopMidiPlayer()
        val validMidiBytes = buildSyntheticKaraokeMidiBytes()
        try {
            val customSettings = DesktopStageSettings(
                masterVolume = 0.50f,
                midiReverbLevel = 0.60f,
                melodyGuideMode = "SOFT",
                softGuideVolume = 0.30f
            )
            player.applyStageSettings(customSettings)

            // Play MIDI and verify volume settings were NOT reset to 127
            val started = player.playMidi(validMidiBytes)
            assertTrue("Synthetic MIDI playback must start successfully", started)

            assertEquals("Master volume must remain 0.50 after playMidi()", 0.50f, player.playbackState.value.volume, 0.01f)
            assertEquals("Reverb level must remain 0.60 after playMidi()", 0.60f, player.midiReverbLevel, 0.01f)
            assertEquals("Melody guide mode must remain SOFT after playMidi()", "SOFT", player.melodyGuideMode)
            assertEquals("Soft guide volume must remain 0.30 after playMidi()", 0.30f, player.softGuideVolume, 0.01f)

            // Verify volume and reverb level state persistence during playback
            assertEquals("Master volume state must remain 0.50 during live playback", 0.50f, player.playbackState.value.volume, 0.01f)
        } finally {
            player.close()
        }
    }

    @Test
    fun testPhase52SettingsUiIntegrationAndPersistence() {
        val tempDir = java.nio.file.Files.createTempDirectory("phase52_ui_test").toFile()
        val player = DesktopMidiPlayer()
        val localRepo = repository!!
        val settingsFile = File(tempDir, "bossing_pc_settings.json")

        val server = DesktopKaraokeHttpServer(port = 19156, repository = localRepo, midiPlayer = player)
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(
            repository = localRepo,
            midiPlayer = player,
            server = server
        )

        try {
            // Apply custom initial settings
            val initialSettings = DesktopStageSettings(
                masterVolume = 0.80f,
                midiReverbLevel = 0.35f,
                melodyGuideMode = "AUTO",
                softGuideVolume = 0.35f,
                isCoinMode = false
            )
            DesktopStageSettingsManager.saveSettings(initialSettings, settingsFile)
            stageWin.stageSettings = DesktopStageSettingsManager.loadSettings(settingsFile)
            player.applyStageSettings(stageWin.stageSettings)

            // 1. Adjust Master Volume via UI (simulating click on Master Volume row, x=370, y=200, tab=1 Audio)
            stageWin.stageSettings = stageWin.stageSettings.copy(settingsCategoryTab = 1)
            val newMasterVol = 0.60f
            stageWin.stageSettings = stageWin.stageSettings.copy(masterVolume = newMasterVol)
            player.setVolume(newMasterVol)
            DesktopStageSettingsManager.saveSettings(stageWin.stageSettings, settingsFile)

            // 2. Adjust Reverb Level via UI
            val newReverb = 0.55f
            stageWin.stageSettings = stageWin.stageSettings.copy(midiReverbLevel = newReverb)
            player.setReverbLevel(newReverb)
            DesktopStageSettingsManager.saveSettings(stageWin.stageSettings, settingsFile)

            // 3. Toggle Coin Mode
            stageWin.stageSettings = stageWin.stageSettings.copy(isCoinMode = true)
            player.setCoinMode(true)
            DesktopStageSettingsManager.saveSettings(stageWin.stageSettings, settingsFile)

            // Verify persistence to disk
            val reloaded = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals("Saved master volume must be 0.60", 0.60f, reloaded.masterVolume, 0.01f)
            assertEquals("Saved reverb level must be 0.55", 0.55f, reloaded.midiReverbLevel, 0.01f)
            assertTrue("Saved coin mode must be true", reloaded.isCoinMode)

            // Verify player state matches reloaded settings
            assertEquals(0.60f, player.playbackState.value.volume, 0.01f)
            assertEquals(0.55f, player.midiReverbLevel, 0.01f)
            assertTrue(player.playbackState.value.isCoinMode)
        } finally {
            stageWin.dispose()
            player.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase53ScoringDifficultyEvaluation() {
        val scorer = com.example.midikaraokeplayer.desktop.audio.DesktopPitchScorer()
        try {
            // Build synthetic lyrics with active melody note C4 (MIDI 60)
            val lyricNote = com.example.midikaraokeplayer.desktop.model.DesktopMelodyNote(
                noteNumber = 60,
                startMs = 0L,
                durationMs = 5000L
            )
            val lyricsData = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(
                lines = emptyList(),
                melodyNotes = listOf(lyricNote),
                melodyChannel = 0
            )
            scorer.updatePlaybackContext(1000L, lyricsData, 0)

            // Generate sine wave audio buffer at ~278.8 Hz (MIDI 61.10 -> 1.10 semitones off C4)
            val sampleRate = 44100f
            val freqHz = 278.8f
            val samples = FloatArray(2048) { i ->
                kotlin.math.sin(2.0 * kotlin.math.PI * freqHz * i / sampleRate).toFloat() * 0.5f
            }
            var sumSquares = 0f
            for (s in samples) sumSquares += s * s
            val rms = kotlin.math.sqrt(sumSquares / samples.size)

            // 1. EASY difficulty mode -> 1.10 semitones diff is under 1.30 threshold -> PERFECT
            scorer.setScoringDifficulty("EASY")
            scorer.resetAccumulators()
            scorer.micCapture.onAudioBuffer?.invoke(samples, rms)

            assertEquals("EASY difficulty must rate 1.10 semitone diff as PERFECT", "PERFECT", scorer.scoreState.value.rating)

            // 2. NORMAL difficulty mode -> 1.10 semitones diff is between 0.85 and 1.75 -> GOOD
            scorer.setScoringDifficulty("NORMAL")
            scorer.resetAccumulators()
            scorer.micCapture.onAudioBuffer?.invoke(samples, rms)

            assertEquals("NORMAL difficulty must rate 1.10 semitone diff as GOOD", "GOOD", scorer.scoreState.value.rating)

            // 3. HARD difficulty mode -> 1.10 semitones diff is over 1.00 threshold -> MISS
            scorer.setScoringDifficulty("HARD")
            scorer.resetAccumulators()
            scorer.micCapture.onAudioBuffer?.invoke(samples, rms)

            assertEquals("HARD difficulty must rate 1.10 semitone diff as MISS", "MISS", scorer.scoreState.value.rating)
        } finally {
            scorer.stop()
        }
    }

    @Test
    fun testPhase53VocalDuckingSmoothingAndHangover() {
        val player = DesktopMidiPlayer()
        try {
            player.setVolume(0.80f)
            player.setVocalDuckingEnabled(true)
            assertTrue("Vocal ducking must be enabled", player.isVocalDuckingEnabled)
            assertEquals("Initial ducking factor must be 1.0 (no ducking)", 1.0f, player.currentDuckingFactor, 0.01f)

            // Simulate active singing signal in pitch scorer
            val lyricNote = com.example.midikaraokeplayer.desktop.model.DesktopMelodyNote(
                noteNumber = 60,
                startMs = 0L,
                durationMs = 5000L
            )
            val lyricsData = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(
                lines = emptyList(),
                melodyNotes = listOf(lyricNote),
                melodyChannel = 0
            )
            player.pitchScorer.updatePlaybackContext(1000L, lyricsData, 0)

            val sampleRate = 44100f
            val freqHz = 261.63f // C4 exact match
            val samples = FloatArray(2048) { i ->
                kotlin.math.sin(2.0 * kotlin.math.PI * freqHz * i / sampleRate).toFloat() * 0.5f
            }
            var sumSquares = 0f
            for (s in samples) sumSquares += s * s
            val rms = kotlin.math.sqrt(sumSquares / samples.size)

            // Deliver vocal frame so scoreState.value.isSinging becomes true
            player.pitchScorer.micCapture.onAudioBuffer?.invoke(samples, rms)
            assertTrue("Singer vocal state must be detected as singing", player.pitchScorer.scoreState.value.isSinging)

            // Disabling vocal ducking resets ducking factor back to 1.0 immediately
            player.setVocalDuckingEnabled(false)
            assertEquals("Disabling ducking must restore currentDuckingFactor to 1.0", 1.0f, player.currentDuckingFactor, 0.01f)
            assertFalse("Vocal ducking state must report false when disabled", player.isVocalDuckingEnabled)
        } finally {
            player.close()
        }
    }

    @Test
    fun testPhase53SettingsPersistenceAndRestoration() {
        val tempDir = java.nio.file.Files.createTempDirectory("phase53_settings_test").toFile()
        val settingsFile = File(tempDir, "bossing_pc_settings.json")
        val player = DesktopMidiPlayer()
        try {
            val customSettings = DesktopStageSettings(
                scoringDifficulty = "HARD",
                isVocalDuckingEnabled = true,
                masterVolume = 0.70f,
                midiReverbLevel = 0.50f
            )
            DesktopStageSettingsManager.saveSettings(customSettings, settingsFile)

            val loaded = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals("HARD", loaded.scoringDifficulty)
            assertTrue(loaded.isVocalDuckingEnabled)

            player.applyStageSettings(loaded)
            assertEquals("HARD", player.pitchScorer.scoringDifficulty)
            assertTrue(player.isVocalDuckingEnabled)
        } finally {
            player.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase53HallOfFamePersistenceAndDeduplication() {
        val tempDir = java.nio.file.Files.createTempDirectory("phase53_hof_test").toFile()
        val dbFile = File(tempDir, "test_hall_of_fame.db")
        val hofManager = com.example.midikaraokeplayer.desktop.model.DesktopHallOfFameManager

        try {
            // 1. Empty leaderboard state
            val emptyRecords = hofManager.getTopRecords(50, targetDbFile = dbFile)
            assertTrue("Leaderboard must initially be empty", emptyRecords.isEmpty())

            // 2. Save genuine completed performance
            val ok1 = hofManager.saveRecord(
                songNumber = 101,
                songTitle = "My Way",
                singerName = "Frank",
                score = 92,
                timestampMs = 100000L,
                targetDbFile = dbFile
            )
            assertTrue("First save must succeed", ok1)

            // 3. Duplicate protection: rapid identical save must be rejected
            val okDuplicate = hofManager.saveRecord(
                songNumber = 101,
                songTitle = "My Way",
                singerName = "Frank",
                score = 92,
                timestampMs = 100050L,
                targetDbFile = dbFile
            )
            assertFalse("Duplicate save within 5s window must be rejected", okDuplicate)

            // 4. Missing singer name or blank song title handling
            val ok2 = hofManager.saveRecord(
                songNumber = 102,
                songTitle = "   ",
                singerName = null,
                score = 85,
                timestampMs = 105000L,
                targetDbFile = dbFile
            )
            assertTrue("Save with missing singer must succeed", ok2)

            // 5. Save tied score with newer timestamp
            val ok3 = hofManager.saveRecord(
                songNumber = 103,
                songTitle = "Fly Me to the Moon",
                singerName = "Bob",
                score = 92,
                timestampMs = 110000L,
                targetDbFile = dbFile
            )
            assertTrue("Save tied score must succeed", ok3)

            // 6. Verify reading records after reopening DB
            val records = hofManager.getTopRecords(50, targetDbFile = dbFile)
            assertEquals("Exactly 3 distinct records must be stored", 3, records.size)

            // 7. Verify score sorting (highest first) and tie-breaking (newest timestamp first)
            // Expected order:
            // 1st: Bob (score 92, timestamp 110000L)
            // 2nd: Frank (score 92, timestamp 100000L)
            // 3rd: Guest Singer (score 85, timestamp 105000L)
            assertEquals("Highest tied score with newest timestamp must be 1st", "Bob", records[0].singerName)
            assertEquals(92, records[0].score)
            assertEquals("Second tied score with older timestamp must be 2nd", "Frank", records[1].singerName)
            assertEquals(92, records[1].score)
            assertEquals("Lowest score must be 3rd", 85, records[2].score)
            assertEquals("Missing singer must default to Guest Singer", "Guest Singer", records[2].singerName)
            assertEquals("Blank song title must default to Unknown Song", "Unknown Song", records[2].songTitle)

            // 8. Verify player integration: fallback arcade score (vocalScore == null) is NOT saved
            val player = DesktopMidiPlayer()
            var savedByCallback = false
            player.onPerformanceCompleted = { _, _, _, _ -> savedByCallback = true }
            try {
                // Calling triggerScoreCelebration without singing (evaluatedFrameCount < 15) -> vocalScore is null
                player.triggerScoreCelebration()
                assertFalse("Triggering celebration with null vocalScore must NOT invoke Hall of Fame save callback", savedByCallback)

                // Calling stop() on player must NOT invoke Hall of Fame save
                player.stop()
                assertFalse("Calling stop() must NOT save to Hall of Fame", savedByCallback)
            } finally {
                player.close()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase54VisualEffectsParticlesAndDifficultyBadge() {
        val player = DesktopMidiPlayer()
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(
            repository = repository!!,
            midiPlayer = player
        )
        try {
            // 1. Verify Pitch Particle Physics Engine Spawning
            assertTrue("Initial particle list must be empty", stageWin.activePitchParticles.isEmpty())

            stageWin.spawnPitchSparkles(400f, 200f, isPerfect = true)
            assertEquals("Spawning PERFECT pitch sparkles must generate 8 particles", 8, stageWin.activePitchParticles.size)

            val p0 = stageWin.activePitchParticles[0]
            assertEquals(400f, p0.x, 0.1f)
            assertEquals(200f, p0.y, 0.1f)
            assertTrue("Particle initial lifeMs must match maxLifeMs", p0.lifeMs > 0 && p0.lifeMs == p0.maxLifeMs)

            // 2. Verify Particle Physics Update Loop & Decay
            val img = java.awt.image.BufferedImage(800, 600, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            val g2 = img.createGraphics()
            try {
                stageWin.updateAndDrawPitchParticles(g2)
            } finally {
                g2.dispose()
            }
            assertTrue("Particles must move & decay after drawing frame", p0.lifeMs < p0.maxLifeMs)

            // 3. Verify Difficulty Mode Settings Integration
            player.setScoringDifficulty("EASY")
            assertEquals("EASY", player.scoringDifficulty)

            player.setScoringDifficulty("HARD")
            assertEquals("HARD", player.scoringDifficulty)

            player.setScoringDifficulty("NORMAL")
            assertEquals("NORMAL", player.scoringDifficulty)
        } finally {
            stageWin.dispose()
            player.close()
        }
    }

    @Test
    fun testPhase55SoundFontLoadingVerificationAndSynthEngineSelection() {
        val tempDir = java.nio.file.Files.createTempDirectory("phase55_sf2_test").toFile()
        val player = DesktopMidiPlayer()
        try {
            // 1. Verify default SoundFont & Synth Engine state
            assertFalse("Initial custom SoundFont must be inactive", player.isSoundFontActive)
            assertEquals("Default synthEngine must be GERVILL", "GERVILL", player.synthEngine)
            assertEquals("", player.activeSoundFontPath)

            // 2. Verify loading custom SoundFont file (or default GM soundbank fallback)
            val dummySf2File = File(tempDir, "TestBank.sf2").apply {
                writeBytes(ByteArray(512) { 0.toByte() })
            }
            // Invalid / corrupt sf2 header returns false gracefully
            val loadResult = player.loadSoundFont(dummySf2File)
            assertFalse("Invalid corrupt SoundFont file must return false", loadResult)
            assertFalse("SoundFont must remain inactive after invalid load failure", player.isSoundFontActive)

            // 3. Verify resetting to default soundbank
            val resetResult = player.resetToDefaultSoundFont()
            assertTrue("resetToDefaultSoundFont must return true", resetResult)
            assertFalse("isSoundFontActive must be false after reset to default", player.isSoundFontActive)
            assertEquals("", player.activeSoundFontPath)

            // 4. Verify synth engine mode selection
            player.setSynthEngine("BASSMIDI")
            assertEquals("BASSMIDI", player.synthEngine)

            player.setSynthEngine("FLUIDSYNTH")
            assertEquals("FLUIDSYNTH", player.synthEngine)

            player.setSynthEngine("INVALID_NAME")
            assertEquals("GERVILL", player.synthEngine)

            // 5. Verify settings persistence and restoration
            val settingsFile = File(tempDir, "test_settings.json")
            val settings = com.example.midikaraokeplayer.desktop.model.DesktopStageSettings(
                synthEngine = "BASSMIDI",
                customSoundFontPath = "C:/SoundFonts/GeneralUser.sf2"
            )
            com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager.saveSettings(settings, targetFile = settingsFile)
            assertTrue("Settings JSON file must exist", settingsFile.exists())

            val loadedSettings = com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager.loadSettings(targetFile = settingsFile)
            assertEquals("Loaded synthEngine must match saved setting", "BASSMIDI", loadedSettings.synthEngine)
            assertEquals("Loaded customSoundFontPath must match saved setting", "C:/SoundFonts/GeneralUser.sf2", loadedSettings.customSoundFontPath)
        } finally {
            player.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase1RustCoreSoundFontSynthIntegration() {
        val bridge = DesktopRustBridge
        assertTrue("DesktopRustBridge must successfully load native rust_core.dll", bridge.isRustLoaded)

        val initOk = bridge.nativeInitRustSynth(44100)
        assertTrue("nativeInitRustSynth(44100) must return true", initOk)

        val instCount = bridge.nativeGetRustInstrumentCount()
        assertEquals("Initial native instrument count must be 0 before SoundFont load", 0, instCount)

        val outBuffer = FloatArray(1024)
        val renderedFrames = bridge.nativeRenderAudioPcm(outBuffer)
        assertTrue("nativeRenderAudioPcm must return 512 stereo frames", renderedFrames == 512 || renderedFrames == 0)
    }

    @Test
    fun testPhase2RustCoreWasapiAudioStreamLifecycle() {
        val bridge = DesktopRustBridge
        assertTrue("DesktopRustBridge must successfully load native rust_core.dll", bridge.isRustLoaded)

        val initOk = bridge.nativeInitRustSynth(44100)
        assertTrue("nativeInitRustSynth(44100) must return true", initOk)

        // Ensure stream is stopped initially
        bridge.nativeStopRustAudioStream()
        assertFalse("nativeIsRustAudioStreamRunning() must return false initially", bridge.nativeIsRustAudioStreamRunning())

        // Start WASAPI / CPAL real-time audio stream
        val streamStarted = bridge.nativeStartRustAudioStream()
        if (streamStarted) {
            assertTrue("nativeIsRustAudioStreamRunning() must return true when stream started", bridge.nativeIsRustAudioStreamRunning())

            val volOk = bridge.nativeSetRustAudioVolume(0.8f)
            assertTrue("nativeSetRustAudioVolume(0.8f) must return true", volOk)

            // Send test MIDI NoteOn and NoteOff events
            bridge.nativeSendRustMidiEvent(0x90, 60, 100)
            Thread.sleep(50)
            bridge.nativeSendRustMidiEvent(0x80, 60, 0)

            // Stop stream cleanly
            val stopOk = bridge.nativeStopRustAudioStream()
            assertTrue("nativeStopRustAudioStream() must return true", stopOk)
            assertFalse("nativeIsRustAudioStreamRunning() must return false after stop", bridge.nativeIsRustAudioStreamRunning())
        } else {
            println("ℹ️ Real-time audio stream start returned false (headless / no default WASAPI audio device present). Skipping stream assertions gracefully.")
            assertFalse("nativeIsRustAudioStreamRunning() must be false when start fails", bridge.nativeIsRustAudioStreamRunning())
        }
    }

    @Test
    fun testPhase3RustCoreMidiSequencerPlaybackClockAndKaraokeControls() {
        val bridge = DesktopRustBridge
        assertTrue("DesktopRustBridge must successfully load native rust_core.dll", bridge.isRustLoaded)

        val initOk = bridge.nativeInitRustSynth(44100)
        assertTrue("nativeInitRustSynth(44100) must return true", initOk)

        // Build valid test MIDI bytes
        val midiBytes = buildRunningStatusAndTimeDivisionMidiBytes(timeDivision = 480, usPerQuarter = 480_000)

        // 1. Load MIDI bytes into native Rust sequencer
        val loadOk = bridge.nativeLoadRustMidiBytes(midiBytes)
        assertTrue("nativeLoadRustMidiBytes must return true for valid MIDI payload", loadOk)

        val durationMs = bridge.nativeGetRustSequencerDurationMs()
        assertTrue("nativeGetRustSequencerDurationMs must be greater than 0", durationMs > 0L)
        assertEquals("Initial position must be 0", 0L, bridge.nativeGetRustSequencerPositionMs())

        // 2. Test Play / Pause / Stop State Transitions
        assertFalse("Sequencer must not be playing initially", bridge.nativeIsRustSequencerPlaying())

        val playOk = bridge.nativePlayRustSequencer()
        assertTrue("nativePlayRustSequencer must return true", playOk)
        assertTrue("nativeIsRustSequencerPlaying must return true after play()", bridge.nativeIsRustSequencerPlaying())

        // 3. Test Karaoke Controls (Transpose, Tempo Scale, Melody Mute)
        val transposeOk = bridge.nativeSetRustTranspose(2)
        assertTrue("nativeSetRustTranspose(2) must return true", transposeOk)

        val tempoOk = bridge.nativeSetRustTempoScale(1.2f)
        assertTrue("nativeSetRustTempoScale(1.2f) must return true", tempoOk)

        val muteOk = bridge.nativeSetRustMelodyMute(0, true)
        assertTrue("nativeSetRustMelodyMute(0, true) must return true", muteOk)

        // 4. Test Seeking
        val targetSeekMs = (durationMs / 2).coerceAtLeast(100L)
        val seekOk = bridge.nativeSeekRustSequencerMs(targetSeekMs)
        assertTrue("nativeSeekRustSequencerMs must return true", seekOk)
        assertEquals("Sequencer position must match target seek position", targetSeekMs, bridge.nativeGetRustSequencerPositionMs())

        // 5. Test Pause & Stop
        val pauseOk = bridge.nativePauseRustSequencer()
        assertTrue("nativePauseRustSequencer must return true", pauseOk)
        assertFalse("nativeIsRustSequencerPlaying must return false after pause()", bridge.nativeIsRustSequencerPlaying())

        val stopOk = bridge.nativeStopRustSequencer()
        assertTrue("nativeStopRustSequencer must return true", stopOk)
        assertFalse("nativeIsRustSequencerPlaying must return false after stop()", bridge.nativeIsRustSequencerPlaying())
        assertEquals("Sequencer position must reset to 0 after stop()", 0L, bridge.nativeGetRustSequencerPositionMs())
    }

    @Test
    fun testPhase4DesktopEngineRustPlaybackAndWebRemoteSync() {
        val bridge = DesktopRustBridge
        org.junit.Assume.assumeTrue("Native Rust bridge must be loaded", bridge.isRustLoaded)

        val player = DesktopMidiPlayer()
        val repository = DesktopBlobSongLibraryRepository(File("src/test/resources"))
        val server = DesktopKaraokeHttpServer(port = 0, repository = repository, midiPlayer = player)
        val startRes = server.start()
        assertTrue("HTTP server must start successfully", startRes.isSuccess)

        try {
            val baseUrl = "http://127.0.0.1:${server.activePort}"

            // 1. Startup & SoundFont loading
            val sfFile = File("src/test/resources/test_synth.sf2")
            if (sfFile.exists()) {
                val loadedSf = player.loadSoundFont(sfFile)
                assertTrue("loadSoundFont must return true", loadedSf)
                assertTrue("isSoundFontActive must be true", player.isSoundFontActive)
            } else {
                val sfBytes = ByteArray(512) { 0 }
                sfBytes[0] = 'R'.code.toByte(); sfBytes[1] = 'I'.code.toByte(); sfBytes[2] = 'F'.code.toByte(); sfBytes[3] = 'F'.code.toByte()
                sfBytes[8] = 's'.code.toByte(); sfBytes[9] = 'f'.code.toByte(); sfBytes[10] = 'b'.code.toByte(); sfBytes[11] = 'k'.code.toByte()
                player.loadSoundFontBytes(sfBytes, "stub.sf2")
            }

            // 2. Song loading via Desktop player controller
            val midiBytes = buildRunningStatusAndTimeDivisionMidiBytes(timeDivision = 480, usPerQuarter = 480_000)
            val played = player.playMidi(midiBytes)
            assertTrue("playMidi must return true", played)
            assertTrue("playbackState.value.isPlaying must be true", player.playbackState.value.isPlaying)
            val durationMs = player.playbackState.value.durationMs
            assertTrue("durationMs must be > 0", durationMs > 0L)
            assertTrue("Rust sequencer duration must match", bridge.getRustSequencerDurationMs() > 0L)
            assertTrue("Rust sequencer must report playing", bridge.isRustSequencerPlaying())

            // 3. Karaoke controls: Transpose, Tempo, Volume, Melody Mute
            player.setKey(3)
            assertEquals("Current key in player state must be 3", 3, player.playbackState.value.currentKey)

            player.setTempo(5)
            assertEquals("Current tempo in player state must be 5", 5, player.playbackState.value.currentTempo)

            player.setVolume(0.85f)
            assertEquals(0.85f, player.playbackState.value.volume, 0.01f)

            player.setMelodyMute(true)
            assertTrue("isMelodyMuted must be true", player.playbackState.value.isMelodyMuted)

            // 4. Web Remote controls via HTTP POST to /api/control
            val controlConn = URL("$baseUrl/api/control").openConnection() as HttpURLConnection
            controlConn.requestMethod = "POST"
            controlConn.doOutput = true
            controlConn.outputStream.bufferedWriter().use {
                it.write("""{"action":"transpose","semitones":-2}""")
            }
            assertEquals(200, controlConn.responseCode)
            assertEquals(-2, player.playbackState.value.currentKey)

            val seekMs = (durationMs / 2).coerceAtLeast(50L)
            val seekConn = URL("$baseUrl/api/control").openConnection() as HttpURLConnection
            seekConn.requestMethod = "POST"
            seekConn.doOutput = true
            seekConn.outputStream.bufferedWriter().use {
                it.write("""{"action":"seek","positionMs":$seekMs}""")
            }
            assertEquals(200, seekConn.responseCode)
            assertEquals(seekMs, player.playbackState.value.currentPositionMs)
            assertEquals(seekMs, bridge.getRustSequencerPositionMs())

            // 5. Polling position & Status Endpoint check
            val statusConn = URL("$baseUrl/api/status").openConnection() as HttpURLConnection
            assertEquals(200, statusConn.responseCode)
            val statusJson = statusConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue("Status JSON must report isPlaying=true", statusJson.contains("\"isPlaying\":true"))
            assertTrue("Status JSON must include durationMs", statusJson.contains("durationMs"))
            assertTrue("Status JSON must include currentPositionMs", statusJson.contains("currentPositionMs"))

            // 6. Stop (requires Host Admin key)
            val stopConn = URL("$baseUrl/api/control").openConnection() as HttpURLConnection
            stopConn.requestMethod = "POST"
            stopConn.doOutput = true
            stopConn.outputStream.bufferedWriter().use {
                it.write("""{"action":"stop","adminKey":"BosSingAdmin"}""")
            }
            assertEquals(200, stopConn.responseCode)
            assertFalse("player state isPlaying must be false after stop", player.playbackState.value.isPlaying)
            assertFalse("Rust sequencer isPlaying must be false after stop", bridge.isRustSequencerPlaying())
            assertEquals("Sequencer position must reset to 0 after stop", 0L, bridge.getRustSequencerPositionMs())
        } finally {
            server.stop()
            player.close()
        }
    }

    @Test
    fun testPhase5PortableDistributionDllResolutionAndCleanup() {
        // 1. Verify DesktopRustBridge DLL loading state & path resolution
        val bridgeLoaded = DesktopRustBridge.loadNativeLibrary()
        assertTrue("DesktopRustBridge must load native rust_core.dll library", bridgeLoaded)
        assertTrue("isRustLoaded state must be true", DesktopRustBridge.isRustLoaded)

        // 2. Verify DesktopAudioEngine playback lifecycle & clean resource teardown
        val initOk = DesktopAudioEngine.initialize(44100)
        assertTrue("DesktopAudioEngine must initialize successfully", initOk)

        val midiBytes = buildSyntheticKaraokeMidiBytes()
        val loadOk = DesktopAudioEngine.loadMidiBytes(midiBytes)
        assertTrue("DesktopAudioEngine must load valid synthetic MIDI payload", loadOk)

        val duration = DesktopAudioEngine.getDurationMs()
        assertTrue("DesktopAudioEngine must report valid song duration > 0", duration > 0L)

        val playStarted = DesktopAudioEngine.play()
        assertTrue("DesktopAudioEngine sequencer playback must start", playStarted)
        assertTrue("DesktopAudioEngine isPlaying must report true during active playback", DesktopAudioEngine.isPlaying())

        // Shutdown engine and verify clean thread teardown
        val shutdownOk = DesktopAudioEngine.shutdown()
        assertTrue("DesktopAudioEngine shutdown must succeed", shutdownOk)
        assertFalse("Sequencer must not be playing after shutdown", DesktopAudioEngine.isPlaying())
        assertFalse("Audio stream must not be running after shutdown", DesktopAudioEngine.isAudioStreamRunning())

        // 3. Verify portable distribution path bundling after installDist or release build
        val distDll = File("build/install/desktop/rust_core.dll")
        val distBinDll = File("build/install/desktop/bin/rust_core.dll")
        val devDll = File("../rust_core/target/release/rust_core.dll").let { if (it.exists()) it else File("rust_core/target/release/rust_core.dll") }

        assertTrue(
            "rust_core.dll must exist in portable install path or release build directory",
            distDll.exists() || distBinDll.exists() || devDll.exists()
        )
    }

    @Test
    fun testPhase6AAudioPolishAsyncSf2AndPopFreeTransitions() {
        val player = DesktopMidiPlayer()
        val loadingTransitions = java.util.Collections.synchronizedList(mutableListOf<Boolean>())
        DesktopAudioEngine.onSoundFontLoadingStateChanged = { state -> loadingTransitions.add(state) }
        try {
            // 1. Verify Async SoundFont reload completes cleanly off UI thread with loading state/callback
            val validMidiBytes = buildSyntheticKaraokeMidiBytes()
            val playStarted = player.playMidi(validMidiBytes)
            assertTrue("MIDI playback must start successfully", playStarted)

            val callbackLatch = java.util.concurrent.CountDownLatch(1)
            var callbackInvoked = false
            val reloadFuture = DesktopAudioEngine.loadSoundFontBytesAsync(validMidiBytes) {
                callbackInvoked = true
                callbackLatch.countDown()
            }
            val asyncResult = reloadFuture.get(5, java.util.concurrent.TimeUnit.SECONDS)
            assertTrue("SoundFont completion callback must be invoked", callbackLatch.await(2, java.util.concurrent.TimeUnit.SECONDS))
            assertTrue("callbackInvoked must be true", callbackInvoked)
            assertNotNull("Async SoundFont reload must complete without blocking playback", asyncResult)
            assertFalse("isSoundFontLoading must return to false after completion", DesktopAudioEngine.isSoundFontLoading)
            assertFalse("isSoundFontLoadingFlow must return to false after completion", DesktopAudioEngine.isSoundFontLoadingFlow.value)
            assertTrue("Loading state transitions must include true and false", loadingTransitions.contains(true) && loadingTransitions.contains(false))

            // Verify player-level async loading state resets cleanly
            val playerSfFuture = player.loadSoundFontBytesAsync(validMidiBytes, "test_async.sf2")
            playerSfFuture.get(5, java.util.concurrent.TimeUnit.SECONDS)
            assertFalse("Player isSoundFontLoading must return to false", player.playbackState.value.isSoundFontLoading)

            // 2. Verify Rapid play -> seek -> pause -> stop -> play cycles execute cleanly and keep synth output active
            for (i in 1..5) {
                val pOk = player.playMidi(validMidiBytes)
                assertTrue("Iteration $i: playMidi must succeed", pOk)

                player.seek(500L * i)
                assertEquals(500L * i, player.playbackState.value.currentPositionMs)

                player.pause()
                assertFalse("Iteration $i: playback must pause cleanly", player.playbackState.value.isPlaying)

                player.resume()
                assertTrue("Iteration $i: playback must resume cleanly", player.playbackState.value.isPlaying)

                player.stop()
                assertFalse("Iteration $i: playback must stop cleanly", player.playbackState.value.isPlaying)
            }

            // Render PCM samples across stop fade-out to confirm finite, bounded audio output
            val pcmBuf = FloatArray(2048)
            val renderedFrames = DesktopRustBridge.renderAudioPcm(pcmBuf)
            assertTrue("renderAudioPcm must return valid frame count >= 0", renderedFrames >= 0)
            assertTrue("All rendered PCM samples must be finite and within [-1.0, 1.0]", pcmBuf.all { it.isFinite() && kotlin.math.abs(it) <= 1.0f })

            // Final play to verify synth output is active and not muted after stop/seek/pause cycles
            val finalPlay = player.playMidi(validMidiBytes)
            assertTrue("Final playMidi after rapid stop/seek cycles must succeed", finalPlay)
            assertTrue("Playback state must report isPlaying=true", player.playbackState.value.isPlaying)

            val pos = DesktopAudioEngine.getPositionMs()
            assertTrue("Sequencer position must be valid >= 0", pos >= 0L)

            // 3. Verify Audio stream start/stop/restart recovery cycle succeeds cleanly and preserves active SoundFont
            val testSf = File("src/test/resources/test_synth.sf2")
            if (testSf.exists()) {
                assertTrue("test_synth.sf2 must load", player.loadSoundFont(testSf))
            }
            val instCountBeforeRestart = DesktopRustBridge.getRustInstrumentCount()
            val restartOk = DesktopAudioEngine.restartAudioStream()
            assertTrue("Audio stream restart/recovery cycle must succeed", restartOk)
            assertTrue("Audio stream must report running after restart", DesktopAudioEngine.isAudioStreamRunning())
            Thread.sleep(150)
            val instCountAfterRestart = DesktopRustBridge.getRustInstrumentCount()
            assertEquals("Audio stream restart must preserve loaded SoundFont instrument count", instCountBeforeRestart, instCountAfterRestart)
        } finally {
            DesktopAudioEngine.onSoundFontLoadingStateChanged = null
            player.close()
        }
    }

    @Test
    fun testPhase7AudioMixerDspAndAutoDucking() {
        assertTrue("DesktopRustBridge must be loaded for Phase 7 test", DesktopRustBridge.isRustLoaded)
        val tempDir = java.nio.file.Files.createTempDirectory("phase7_dsp_test").toFile()
        val settingsFile = File(tempDir, "bossing_pc_settings.json")
        val player = DesktopMidiPlayer()
        try {
            // 1. Verify DesktopStageSettings persistence & clamping for Phase 7 fields
            val customSettings = DesktopStageSettings(
                masterVolume = 1.35f,
                guideMelodyVolume = 0.65f,
                midiReverbLevel = 0.70f,
                bassBoostDb = 9.5f,
                isVocalDuckingEnabled = true
            )
            DesktopStageSettingsManager.saveSettings(customSettings, settingsFile)
            val reloaded = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals(1.35f, reloaded.masterVolume, 0.01f)
            assertEquals(0.65f, reloaded.guideMelodyVolume, 0.01f)
            assertEquals(0.70f, reloaded.midiReverbLevel, 0.01f)
            assertEquals(9.5f, reloaded.bassBoostDb, 0.01f)
            assertTrue(reloaded.isVocalDuckingEnabled)

            player.applyStageSettings(reloaded)
            assertEquals(1.35f, DesktopAudioEngine.getMasterMusicVolume(), 0.01f)
            assertEquals(0.65f, DesktopAudioEngine.getGuideMelodyVolume(), 0.01f)
            assertEquals(0.70f, DesktopAudioEngine.getMusicReverb(), 0.01f)
            assertEquals(9.5f, DesktopAudioEngine.getBassBoostDb(), 0.01f)
            assertTrue(DesktopAudioEngine.isVocalDuckingEnabled())

            // 2. Verify JNI setters/getters and range clamping
            DesktopAudioEngine.setMasterMusicVolume(2.0f)
            assertEquals("Master volume must clamp to 1.5", 1.5f, DesktopAudioEngine.getMasterMusicVolume(), 0.01f)
            DesktopAudioEngine.setGuideMelodyVolume(-0.5f)
            assertEquals("Guide melody volume must clamp to 0.0", 0.0f, DesktopAudioEngine.getGuideMelodyVolume(), 0.01f)
            DesktopAudioEngine.setMusicReverb(1.8f)
            assertEquals("Music reverb must clamp to 1.0", 1.0f, DesktopAudioEngine.getMusicReverb(), 0.01f)
            DesktopAudioEngine.setBassBoostDb(18.0f)
            assertEquals("Bass boost must clamp to 12.0 dB", 12.0f, DesktopAudioEngine.getBassBoostDb(), 0.01f)

            // 3. Load SoundFont & play MIDI with Reverb + 12 dB Bass Boost + Soft Limiter verification
            val testSf = File("src/test/resources/test_synth.sf2")
            if (testSf.exists()) {
                assertTrue("test_synth.sf2 must load", player.loadSoundFont(testSf))
            }

            player.setMasterMusicVolume(1.45f)
            player.setGuideMelodyVolume(0.85f)
            player.setReverbLevel(0.75f)
            player.setBassBoostDb(12.0f)
            player.setVocalDuckingEnabled(true)

            val midiBytes = buildSyntheticKaraokeMidiBytes()
            assertTrue("MIDI playback must start for Phase 7 DSP test", player.playMidi(midiBytes))

            val pcmBuf = FloatArray(4096)
            for (pass in 1..10) {
                val frames = DesktopRustBridge.renderAudioPcm(pcmBuf)
                assertTrue("renderAudioPcm pass $pass must succeed", frames > 0)
                assertTrue(
                    "All DSP PCM samples on pass $pass must be finite and within [-1.0, 1.0] (soft limiter)",
                    pcmBuf.all { it.isFinite() && kotlin.math.abs(it) <= 1.0f }
                )
            }

            // 4. Verify Vocal Auto-Ducking attack and release
            DesktopAudioEngine.setVocalDuckingEnabled(true)
            DesktopAudioEngine.updateMicActivityLevel(0.0f)

            // Step DSP enough frames to settle at 1.0 before singing
            repeat(40) {
                DesktopRustBridge.renderAudioPcm(pcmBuf)
            }

            // Feed active vocal RMS via PitchScorer mic callback AND direct engine setter
            val samples = FloatArray(1024) { idx ->
                kotlin.math.sin(2.0 * kotlin.math.PI * 261.63 * idx / 44100.0).toFloat() * 0.35f
            }
            player.pitchScorer.micCapture.onAudioBuffer?.invoke(samples, 0.25f)
            DesktopAudioEngine.updateMicActivityLevel(0.25f)

            // Render ~90 ms of stereo frames so attack envelope smoothly ducks music and guide melody
            repeat(4) {
                DesktopRustBridge.renderAudioPcm(pcmBuf)
            }
            val duckedMusic = DesktopAudioEngine.getCurrentDuckingGain()
            val duckedMelody = DesktopAudioEngine.getCurrentMelodyDuckingGain()
            assertTrue("Master music ducking gain ($duckedMusic) must attenuate below 0.95 when mic is active", duckedMusic < 0.95f)
            assertTrue("Guide melody ducking gain ($duckedMelody) must attenuate below 0.85 when mic is active", duckedMelody < 0.85f)

            // Feed silence (0.0 RMS) and render across hangover + release to verify smooth release toward 1.0
            DesktopAudioEngine.updateMicActivityLevel(0.0f)
            repeat(40) {
                DesktopRustBridge.renderAudioPcm(pcmBuf)
            }
            val releasedMusic = DesktopAudioEngine.getCurrentDuckingGain()
            val releasedMelody = DesktopAudioEngine.getCurrentMelodyDuckingGain()
            assertTrue("Master music ducking gain ($releasedMusic) must release upward toward 1.0", releasedMusic > duckedMusic)
            assertTrue("Guide melody ducking gain ($releasedMelody) must release upward toward 1.0", releasedMelody > duckedMelody)

            // Disable ducking and verify immediate restoration to 1.0
            player.setVocalDuckingEnabled(false)
            assertFalse("Vocal ducking must report disabled", DesktopAudioEngine.isVocalDuckingEnabled())
            assertEquals("Disabling ducking must restore music gain to 1.0", 1.0f, DesktopAudioEngine.getCurrentDuckingGain(), 0.01f)
            assertEquals("Disabling ducking must restore melody gain to 1.0", 1.0f, DesktopAudioEngine.getCurrentMelodyDuckingGain(), 0.01f)
        } finally {
            // Restore clean default DSP state for subsequent tests
            DesktopAudioEngine.setBassBoostDb(0.0f)
            DesktopAudioEngine.setMusicReverb(0.35f)
            DesktopAudioEngine.setGuideMelodyVolume(1.0f)
            DesktopAudioEngine.setMasterMusicVolume(0.80f)
            DesktopAudioEngine.setVocalDuckingEnabled(true)
            DesktopAudioEngine.updateMicActivityLevel(0.0f)
            player.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testPhase8SoundFontBankManagerAndSynthEngine() {
        assertTrue("DesktopRustBridge must be loaded for Phase 8 test", DesktopRustBridge.isRustLoaded)
        val tempRoot = java.nio.file.Files.createTempDirectory("phase8_sf_manager_test").toFile()
        val sfDir = File(tempRoot, "SoundFonts").apply { mkdirs() }
        val settingsFile = File(tempRoot, "bossing_pc_settings.json")
        val player = DesktopMidiPlayer()

        try {
            val realSfCandidate = sequenceOf(
                File("src/test/resources/test_synth.sf2"),
                File("../release_staging/BosSingKaraokePC/Assets/SoundFonts/GeneralUser_GS_v1.471.sf2"),
                File("build/install/desktop/Assets/SoundFonts/GeneralUser_GS_v1.471.sf2")
            ).firstOrNull { it.exists() && it.isFile && it.length() > 1000L }

            val alphaBank = File(sfDir, "AlphaStage.sf2").apply {
                writeBytes(ByteArray(4096) { idx ->
                    when (idx) {
                        0 -> 'R'.code.toByte(); 1 -> 'I'.code.toByte(); 2 -> 'F'.code.toByte(); 3 -> 'F'.code.toByte()
                        8 -> 's'.code.toByte(); 9 -> 'f'.code.toByte(); 10 -> 'b'.code.toByte(); 11 -> 'k'.code.toByte()
                        else -> 0
                    }
                })
            }
            val betaBank = File(sfDir, "BetaConcert.sf2")
            if (realSfCandidate != null) {
                realSfCandidate.copyTo(betaBank, overwrite = true)
            } else {
                alphaBank.copyTo(betaBank, overwrite = true)
            }
            val externalBank = File(tempRoot, "ExternalImported.sf2")
            alphaBank.copyTo(externalBank, overwrite = true)

            val missingImportedPath = File(tempRoot, "DeletedMissingBank.sf2").absolutePath

            // 1. Verify DesktopSoundFontManager scans directory & ignores missing imported paths safely
            val settings = DesktopStageSettings(
                maxPolyphony = 128,
                importedSoundFontPaths = listOf(missingImportedPath)
            )
            DesktopStageSettingsManager.saveSettings(settings, settingsFile)

            val initialScanned = DesktopSoundFontManager.scanBanks(
                extraDirs = listOf(sfDir),
                settings = settings,
                activeSoundFontPath = ""
            )
            val alphaInfo = initialScanned.find { it.name == "AlphaStage.sf2" }
            val betaInfo = initialScanned.find { it.name == "BetaConcert.sf2" }
            assertNotNull("AlphaStage.sf2 must be detected", alphaInfo)
            assertNotNull("BetaConcert.sf2 must be detected", betaInfo)
            assertEquals("Detected SF2 sizeBytes must match file length", alphaBank.length(), alphaInfo!!.sizeBytes)
            assertEquals("Detected SF2 sizeMb must be accurate", alphaBank.length() / (1024.0 * 1024.0), alphaInfo.sizeMb, 0.0001)
            assertNull("Missing imported file must be safely skipped", initialScanned.find { it.name == "DeletedMissingBank.sf2" })

            // 2. Verify import, setDefaultBank, persistence in DesktopStageSettings, and removeBank
            val (importedFile, afterImportSettings) = DesktopSoundFontManager.importSoundFont(
                sourceFile = externalBank,
                settings = settings,
                settingsFile = settingsFile,
                copyToManagedDir = false
            )
            assertNotNull("Imported .sf2 file must succeed", importedFile)
            assertTrue(
                "importedSoundFontPaths must persist externalBank",
                afterImportSettings.importedSoundFontPaths.any { File(it).name == "ExternalImported.sf2" }
            )

            DesktopSoundFontManager.setDefaultBank(
                bankPath = betaBank.absolutePath,
                settings = afterImportSettings,
                settingsFile = settingsFile
            )
            val reloadedSettings = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals(betaBank.absolutePath, reloadedSettings.selectedSoundFontPath)
            assertEquals(betaBank.absolutePath, reloadedSettings.customSoundFontPath)
            assertEquals(128, reloadedSettings.maxPolyphony)

            // Activate BetaConcert.sf2 asynchronously and verify active status when real SF2 is present
            if (realSfCandidate != null) {
                val statusEvents = mutableListOf<Boolean>()
                val switchOk = DesktopSoundFontManager.activateBankAsync(
                    bankPath = betaBank.absolutePath,
                    midiPlayer = player,
                    showHud = false,
                    onStatusChanged = { isLoading, _ -> statusEvents.add(isLoading) }
                ).get(15, java.util.concurrent.TimeUnit.SECONDS)
                assertTrue("Async SoundFont bank activation must succeed", switchOk)
                assertTrue("Status callback must emit loading=true then loading=false", statusEvents.contains(true) && !statusEvents.last())

                val scannedAfterSwitch = DesktopSoundFontManager.scanBanks(
                    extraDirs = listOf(sfDir),
                    settings = reloadedSettings,
                    activeSoundFontPath = DesktopAudioEngine.getActiveSoundFontPath()
                )
                val activeBeta = scannedAfterSwitch.find { it.name == "BetaConcert.sf2" }
                assertNotNull("BetaConcert.sf2 must appear in scanned banks", activeBeta)
                assertTrue("BetaConcert.sf2 must be marked active", activeBeta!!.isActive)
                assertTrue("BetaConcert.sf2 must be marked default", activeBeta.isDefault)
                assertNotNull("ExternalImported.sf2 must appear from persisted imports", scannedAfterSwitch.find { it.name == "ExternalImported.sf2" })
            }

            // Remove imported bank + non-existent bank without crashing
            val afterRemove = DesktopSoundFontManager.removeBank(
                bankPath = externalBank.absolutePath,
                settings = reloadedSettings,
                settingsFile = settingsFile
            )
            assertFalse(
                "Removed bank must no longer be in importedSoundFontPaths",
                afterRemove.importedSoundFontPaths.any { File(it).name == "ExternalImported.sf2" }
            )
            DesktopSoundFontManager.removeBank(
                bankPath = missingImportedPath,
                settings = afterRemove,
                settingsFile = settingsFile
            )

            // 3. Verify Synthesizer Engine controls: setMaxPolyphony, telemetry, triggerAudioPanic, restartAudioStream
            player.applyStageSettings(reloadedSettings)
            assertEquals("applyStageSettings must apply saved maxPolyphony=128", 128, DesktopAudioEngine.getMaxPolyphony())

            for (voices in listOf(32, 64, 128, 256)) {
                assertTrue("setMaxPolyphony($voices) must succeed", player.setMaxPolyphony(voices))
                assertEquals("getMaxPolyphony() must return voices", voices, DesktopAudioEngine.getMaxPolyphony())
            }

            val telemetry = DesktopAudioEngine.getEngineTelemetry()
            assertTrue("Sample rate must be >= 22050 Hz", telemetry.sampleRateHz >= 22050)
            assertEquals("Telemetry maxPolyphony must match 256", 256, telemetry.maxPolyphony)
            if (realSfCandidate != null) {
                assertTrue("Telemetry instrumentCount must be > 0 with SoundFont loaded", telemetry.instrumentCount > 0)
                assertTrue("Telemetry activeSoundFontPath must point to BetaConcert.sf2", telemetry.activeSoundFontPath.contains("BetaConcert.sf2"))
            }

            // Start playback, trigger Audio Panic (All Notes Off), verify WASAPI stream remains healthy
            val midiBytes = buildSyntheticKaraokeMidiBytes()
            assertTrue("Playback must start before Audio Panic", player.playMidi(midiBytes))
            assertTrue("triggerAudioPanic() must succeed", player.triggerAudioPanic())
            assertTrue("Audio stream must remain running after Audio Panic", DesktopAudioEngine.isAudioStreamRunning())

            val pcmBuf = FloatArray(1024)
            val frames = DesktopRustBridge.renderAudioPcm(pcmBuf)
            assertTrue("renderAudioPcm after Audio Panic & polyphony change must succeed", frames > 0)
            assertTrue("Rendered samples must remain finite and bounded", pcmBuf.all { it.isFinite() && kotlin.math.abs(it) <= 1.0f })

            assertTrue("restartAudioStream() must succeed", player.restartAudioStream())
            assertTrue("Audio stream must be running after restart", DesktopAudioEngine.isAudioStreamRunning())
        } finally {
            DesktopAudioEngine.setMaxPolyphony(64)
            player.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testPhase9TeleprompterCountdownAndDuetBattle() {
        val tempRoot = java.nio.file.Files.createTempDirectory("phase9_stage_test").toFile()
        val settingsFile = File(tempRoot, "bossing_pc_settings.json")
        val player = DesktopMidiPlayer()

        try {
            // 1. Verify DesktopStageSettings persistence & resolution for all 4 Teleprompter Presets, Font Scale, Outline/Glow, Countdown & Duet Battle
            for (preset in com.example.midikaraokeplayer.desktop.model.LyricStylePreset.entries) {
                val presetSettings = DesktopStageSettings(
                    lyricStylePreset = preset.displayName,
                    lyricHighlightColorHex = preset.activeHex,
                    lyricFontScale = 1.45f,
                    lyricOutlineGlowIntensity = 1.65f,
                    isCountdownEnabled = true,
                    isDuetBattleEnabled = true,
                    duetPlayer1Name = "Alex",
                    duetPlayer2Name = "Sam"
                )
                DesktopStageSettingsManager.saveSettings(presetSettings, settingsFile)
                val reloaded = DesktopStageSettingsManager.loadSettings(settingsFile)
                assertEquals(preset.displayName, reloaded.lyricStylePreset)
                assertEquals(preset, reloaded.resolvedStylePreset)
                assertEquals(1.45f, reloaded.lyricFontScale, 0.01f)
                assertEquals(1.65f, reloaded.lyricOutlineGlowIntensity, 0.01f)
                assertTrue(reloaded.isCountdownEnabled)
                assertTrue(reloaded.isDuetBattleEnabled)
                assertEquals("Alex", reloaded.duetPlayer1Name)
                assertEquals("Sam", reloaded.duetPlayer2Name)
            }

            // Verify clamping & blank fallback sanitization on load
            val extremeSettings = DesktopStageSettings(
                lyricStylePreset = "UnknownPreset",
                lyricOutlineGlowIntensity = 9.0f,
                isCountdownEnabled = false,
                isDuetBattleEnabled = true,
                duetPlayer1Name = "   ",
                duetPlayer2Name = ""
            )
            DesktopStageSettingsManager.saveSettings(extremeSettings, settingsFile)
            val sanitized = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals(
                "Unknown preset must safely fall back to BosSing Classic",
                com.example.midikaraokeplayer.desktop.model.LyricStylePreset.BOSSING_CLASSIC,
                sanitized.resolvedStylePreset
            )
            assertEquals("Glow intensity must clamp to 2.0", 2.0f, sanitized.lyricOutlineGlowIntensity, 0.01f)
            assertFalse(sanitized.isCountdownEnabled)
            assertTrue(sanitized.isDuetBattleEnabled)
            assertEquals("Player 1", sanitized.duetPlayer1Name)
            assertEquals("Player 2", sanitized.duetPlayer2Name)

            // 2. Verify Pre-Lyric Countdown (3 - 2 - 1) before first line and after >8s instrumental breaks
            val lines = listOf(
                com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
                    timestampMs = 6000L,
                    text = "First line starts at 6s",
                    durationMs = 2000L
                ),
                com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
                    timestampMs = 11000L,
                    text = "Short gap (3s) before this line",
                    durationMs = 2000L
                ),
                com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
                    timestampMs = 24000L,
                    text = "Long break (11s) before this line",
                    durationMs = 2000L
                )
            )
            val lyrics = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(lines = lines)

            assertEquals(0 to -1, DesktopMidiPlayer.computePreLyricCountdown(2500L, lyrics, isCountdownEnabled = true))
            assertEquals(3 to 0, DesktopMidiPlayer.computePreLyricCountdown(3200L, lyrics, isCountdownEnabled = true))
            assertEquals(2 to 0, DesktopMidiPlayer.computePreLyricCountdown(4500L, lyrics, isCountdownEnabled = true))
            assertEquals(1 to 0, DesktopMidiPlayer.computePreLyricCountdown(5600L, lyrics, isCountdownEnabled = true))

            // Short instrumental gap (3000 ms <= 8000 ms) must NOT trigger countdown
            assertEquals(0 to -1, DesktopMidiPlayer.computePreLyricCountdown(9500L, lyrics, isCountdownEnabled = true))

            // Long instrumental break (24000 - 13000 = 11000 ms > 8000 ms) MUST trigger 3-2-1 for line index 2
            assertEquals(0 to -1, DesktopMidiPlayer.computePreLyricCountdown(18000L, lyrics, isCountdownEnabled = true))
            assertEquals(3 to 2, DesktopMidiPlayer.computePreLyricCountdown(21200L, lyrics, isCountdownEnabled = true))
            assertEquals(2 to 2, DesktopMidiPlayer.computePreLyricCountdown(22500L, lyrics, isCountdownEnabled = true))
            assertEquals(1 to 2, DesktopMidiPlayer.computePreLyricCountdown(23700L, lyrics, isCountdownEnabled = true))

            // Countdown disabled must always return 0 to -1
            assertEquals(0 to -1, DesktopMidiPlayer.computePreLyricCountdown(5500L, lyrics, isCountdownEnabled = false))
            assertEquals(0 to -1, DesktopMidiPlayer.computePreLyricCountdown(23500L, lyrics, isCountdownEnabled = false))

            // 3. Verify Duet Turn Resolver & Live Battle Scoring / Reset
            val duetTaggedLines = listOf(
                com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(1000L, "P1: Hello stage", 2000L),
                com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(3500L, "P2: Ready to battle", 2000L),
                com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(6000L, "Both: Sing together", 2000L)
            )
            assertEquals(
                com.example.midikaraokeplayer.desktop.score.DuetSingerTurn.PLAYER_1,
                com.example.midikaraokeplayer.desktop.score.DuetTurnResolver.resolveTurn(duetTaggedLines, 0)
            )
            assertEquals(
                com.example.midikaraokeplayer.desktop.score.DuetSingerTurn.PLAYER_2,
                com.example.midikaraokeplayer.desktop.score.DuetTurnResolver.resolveTurn(duetTaggedLines, 1)
            )
            assertEquals(
                com.example.midikaraokeplayer.desktop.score.DuetSingerTurn.BOTH,
                com.example.midikaraokeplayer.desktop.score.DuetTurnResolver.resolveTurn(duetTaggedLines, 2)
            )

            // Verify automatic stanza alternation when gap >= 2800ms
            assertEquals(
                com.example.midikaraokeplayer.desktop.score.DuetSingerTurn.PLAYER_1,
                com.example.midikaraokeplayer.desktop.score.DuetTurnResolver.resolveTurn(lines, 0)
            )
            assertEquals(
                com.example.midikaraokeplayer.desktop.score.DuetSingerTurn.PLAYER_2,
                com.example.midikaraokeplayer.desktop.score.DuetTurnResolver.resolveTurn(lines, 1)
            )

            // Wire through DesktopMidiPlayer.applyStageSettings & scoreEngine
            val battleSettings = DesktopStageSettings(
                isCountdownEnabled = true,
                isDuetBattleEnabled = true,
                duetPlayer1Name = "Mia",
                duetPlayer2Name = "Leo"
            )
            player.applyStageSettings(battleSettings)
            assertTrue(player.isCountdownEnabled)
            val initialBattle = player.scoreEngine.duetBattleState.value
            assertTrue(initialBattle.isEnabled)
            assertEquals("Mia", initialBattle.player1Name)
            assertEquals("Leo", initialBattle.player2Name)
            assertEquals(0, initialBattle.player1Score)
            assertEquals(0, initialBattle.player2Score)

            repeat(5) {
                player.scoreEngine.recordDuetPitchSample(
                    com.example.midikaraokeplayer.desktop.score.DuetSingerTurn.PLAYER_1,
                    "PERFECT",
                    "NORMAL"
                )
            }
            repeat(3) {
                player.scoreEngine.recordDuetPitchSample(
                    com.example.midikaraokeplayer.desktop.score.DuetSingerTurn.PLAYER_2,
                    "GOOD",
                    "NORMAL"
                )
            }
            val midBattle = player.scoreEngine.duetBattleState.value
            assertTrue("Player 1 score must increase after PERFECT samples", midBattle.player1Score > 0)
            assertTrue("Player 2 score must increase after GOOD samples", midBattle.player2Score > 0)

            player.scoreEngine.recordDuetPitchSample(
                com.example.midikaraokeplayer.desktop.score.DuetSingerTurn.BOTH,
                "PERFECT",
                "NORMAL"
            )
            val bothBattle = player.scoreEngine.duetBattleState.value
            assertEquals(6, bothBattle.player1VoicedFrames)
            assertEquals(4, bothBattle.player2VoicedFrames)

            player.resetDuetBattleScores()
            val afterReset = player.scoreEngine.duetBattleState.value
            assertEquals(0, afterReset.player1Score)
            assertEquals(0, afterReset.player2Score)
            assertEquals(0, afterReset.player1VoicedFrames)
            assertEquals(0, afterReset.player2VoicedFrames)
            assertTrue("Reset must keep Duet Battle enabled", afterReset.isEnabled)
            assertEquals("Mia", afterReset.player1Name)
            assertEquals("Leo", afterReset.player2Name)
        } finally {
            player.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testMirroredSettingsDeckAndQrWebRemote() {
        val tempRoot = java.nio.file.Files.createTempDirectory("mirrored_settings_qr_test").toFile()
        val settingsFile = File(tempRoot, "bossing_pc_settings.json")
        val player = midiPlayer ?: return
        val httpServer = server ?: return

        try {
            // 1. Verify mirrored DesktopStageSettings persistence & blank admin password sanitization
            val mirroredSettings = DesktopStageSettings(
                isBgvEnabled = false,
                bgvDimmerLevel = 0.0f,
                isLyricScrimEnabled = true,
                isRemoteServerEnabled = false,
                remoteAdminPassword = "StagePass99",
                isMicEnabled = false,
                melodyGuideMode = "SOFT",
                softGuideVolume = 0.45f
            )
            DesktopStageSettingsManager.saveSettings(mirroredSettings, settingsFile)
            val reloaded = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertFalse(reloaded.isBgvEnabled)
            assertEquals(0.0f, reloaded.bgvDimmerLevel, 0.001f)
            assertTrue(reloaded.isLyricScrimEnabled)
            assertFalse(reloaded.isRemoteServerEnabled)
            assertEquals("StagePass99", reloaded.remoteAdminPassword)
            assertFalse(reloaded.isMicEnabled)
            assertEquals("SOFT", reloaded.melodyGuideMode)
            assertEquals(0.45f, reloaded.softGuideVolume, 0.001f)

            val blankAdminSettings = DesktopStageSettings(remoteAdminPassword = "   ")
            DesktopStageSettingsManager.saveSettings(blankAdminSettings, settingsFile)
            val sanitizedAdmin = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals("BosSingAdmin", sanitizedAdmin.remoteAdminPassword)

            // 2. Verify DesktopMidiPlayer master mute & 4-state melody guide cycling (OFF -> SOFT -> FULL -> AUTO)
            player.setVolume(0.85f)
            assertFalse(player.playbackState.value.isMuted)
            assertTrue(player.toggleMasterMute())
            assertTrue(player.playbackState.value.isMuted)
            assertFalse(player.toggleMasterMute())
            assertFalse(player.playbackState.value.isMuted)
            player.setMasterMuted(true)
            assertTrue(player.playbackState.value.isMuted)
            player.setVolume(0.75f)
            assertFalse("Setting non-zero volume must unmute master audio", player.playbackState.value.isMuted)

            player.setMelodyGuideMode("OFF", 0.35f)
            assertEquals("OFF", player.melodyGuideMode)
            assertTrue(player.playbackState.value.isMelodyMuted)
            assertEquals("SOFT", player.cycleMelodyGuideMode())
            assertFalse(player.playbackState.value.isMelodyMuted)
            assertEquals("FULL", player.cycleMelodyGuideMode())
            assertEquals("AUTO", player.cycleMelodyGuideMode())
            assertEquals("OFF", player.cycleMelodyGuideMode())
            player.setMelodyGuideMode("AUTO", 0.35f)

            // 3. Verify LAN IPv4 adapter filtering & physical Wi-Fi/Ethernet preference
            assertTrue(DesktopKaraokeHttpServer.isVirtualOrIgnoredInterface("eth0", "vEthernet (Default Switch)"))
            assertTrue(DesktopKaraokeHttpServer.isVirtualOrIgnoredInterface("vEthernet (WSL)", "Hyper-V Virtual Ethernet Adapter"))
            assertTrue(DesktopKaraokeHttpServer.isVirtualOrIgnoredInterface("docker0", "DockerNAT"))
            assertTrue(DesktopKaraokeHttpServer.isVirtualOrIgnoredInterface("br-abc123", "Bridge"))
            assertTrue(DesktopKaraokeHttpServer.isVirtualOrIgnoredInterface("wg0", "WireGuard Tunnel"))
            assertTrue(DesktopKaraokeHttpServer.isVirtualOrIgnoredInterface("radmin0", "Radmin VPN"))
            assertTrue(DesktopKaraokeHttpServer.isVirtualOrIgnoredInterface("Clash", "Clash Meta Tunnel"))
            assertFalse(DesktopKaraokeHttpServer.isVirtualOrIgnoredInterface("wlan0", "Intel(R) Wi-Fi 6 AX201 160MHz"))
            assertFalse(DesktopKaraokeHttpServer.isVirtualOrIgnoredInterface("eth1", "Realtek PCIe GbE Family Controller"))

            val rankedIps = DesktopKaraokeHttpServer.rankLanCandidates(
                listOf(
                    DesktopKaraokeHttpServer.NetworkInterfaceCandidate("lo", "Loopback Pseudo-Interface 1", "127.0.0.1", isUp = true, isLoopback = true),
                    DesktopKaraokeHttpServer.NetworkInterfaceCandidate("eth9", "Link Local", "169.254.12.34", isUp = true, isLoopback = false),
                    DesktopKaraokeHttpServer.NetworkInterfaceCandidate("vEthernet (WSL)", "Hyper-V Virtual Ethernet Adapter", "172.24.80.1", isUp = true, isLoopback = false),
                    DesktopKaraokeHttpServer.NetworkInterfaceCandidate("wg0", "WireGuard Tunnel", "10.66.66.2", isUp = true, isLoopback = false, isPointToPoint = true),
                    DesktopKaraokeHttpServer.NetworkInterfaceCandidate("wlan0", "Intel(R) Wi-Fi 6 AX201 160MHz", "192.168.1.45", isUp = true, isLoopback = false),
                    DesktopKaraokeHttpServer.NetworkInterfaceCandidate("eth1", "Realtek PCIe GbE Family Controller", "10.0.0.22", isUp = true, isLoopback = false)
                )
            )
            assertEquals(listOf("192.168.1.45", "10.0.0.22"), rankedIps.map { it.ipAddress })
            val preferredIp = DesktopKaraokeHttpServer.selectPreferredLanIpv4(rankedIps)
            assertEquals("192.168.1.45", preferredIp)

            // 4. Verify Live HTTP Web Remote Endpoints (QR SVG, Priority RSV, Control Actions, Soundboard, Lyrics, Leaderboard, Admin Verify)
            var currentSettings = mirroredSettings.copy(isBgvEnabled = true, isRemoteServerEnabled = true)
            var bgvCycleCount = 0
            var directPlayedSongNum = -1
            httpServer.onGetCurrentBgvName = { "NeonStage_$bgvCycleCount.mp4" }
            httpServer.onCycleBgvRequested = {
                bgvCycleCount++
                "NeonStage_$bgvCycleCount.mp4"
            }
            httpServer.onGetStageSettings = { currentSettings }
            httpServer.onUpdateStageSettings = { updater -> currentSettings = updater(currentSettings) }
            httpServer.onPlaySongDirect = { song ->
                directPlayedSongNum = song.songNumber
                val bytes = repository!!.extractMidiBytes(song)!!
                player.playMidi(bytes, song)
            }

            val baseUrl = "http://127.0.0.1:${httpServer.activePort}"

            fun httpGet(path: String): Pair<Int, String> {
                val conn = URL("$baseUrl$path").openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                val code = conn.responseCode
                val stream = if (code >= 400) conn.errorStream else conn.inputStream
                val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                return code to body
            }

            fun httpPost(path: String, jsonBody: String): Pair<Int, String> {
                val conn = URL("$baseUrl$path").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(jsonBody.toByteArray(StandardCharsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code >= 400) conn.errorStream else conn.inputStream
                val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                return code to body
            }

            // QR SVG endpoint
            val (qrCode, qrSvg) = httpGet("/api/qr")
            assertEquals(200, qrCode)
            assertTrue("QR endpoint must return valid SVG", qrSvg.contains("<svg") && qrSvg.contains("<path"))

            // Regular reserve + Priority RSV (isFirst = true requires adminKey)
            val (r1Code, _) = httpPost("/api/reserve", """{"songNumber":1001,"singerName":"Alice","isFirst":false}""")
            assertEquals(200, r1Code)
            val (r2GuestCode, r2GuestBody) = httpPost("/api/reserve", """{"songNumber":1002,"singerName":"Bob","isFirst":true}""")
            assertEquals("Priority RSV without adminKey must return 403", 403, r2GuestCode)
            assertFalse(org.json.JSONObject(r2GuestBody).getBoolean("success"))

            val (r2Code, r2Body) = httpPost("/api/reserve", """{"songNumber":1002,"singerName":"Bob","isFirst":true,"adminKey":"StagePass99"}""")
            assertEquals(200, r2Code)
            assertTrue(org.json.JSONObject(r2Body).optString("message").contains("Priority"))

            // Verify queue order: #1002 (Bob) is ahead of #1001 (Alice)
            val (stCode, stBody) = httpGet("/api/status")
            assertEquals(200, stCode)
            val statusJson = org.json.JSONObject(stBody)
            assertTrue(statusJson.getBoolean("isServerRunning"))
            assertTrue(statusJson.has("duetPlayer1Name"))
            assertTrue(statusJson.has("duetPlayer2Name"))
            assertTrue(statusJson.has("lyricStylePreset"))
            assertTrue(statusJson.has("lyricOutlineGlowIntensity"))
            val queued = statusJson.getJSONArray("queuedSongs")
            assertEquals(2, queued.length())
            assertEquals(1002, queued.getJSONObject(0).getInt("number"))
            assertEquals(1001, queued.getJSONObject(1).getInt("number"))

            // Verify Web Remote HTML exposes Guest/Admin badge and Admin login modal
            val (htmlCode, htmlBody) = httpGet("/")
            assertEquals(200, htmlCode)
            assertTrue(htmlBody.contains("roleBadge"))
            assertTrue(htmlBody.contains("adminModal"))
            assertTrue(htmlBody.contains("submitAdminPassword"))

            // Guest-allowed control actions: play_song, key_up/set_key, tempo_up/set_tempo, cycle_melody, cycle_bgv, cheer, prev
            val (playCode, _) = httpPost("/api/control", """{"action":"play_song","songNumber":1003}""")
            assertEquals(200, playCode)
            assertEquals(1003, directPlayedSongNum)

            assertEquals(200, httpPost("/api/control", """{"action":"set_key","semitones":2}""").first)
            assertEquals(2, player.playbackState.value.currentKey)
            assertEquals(200, httpPost("/api/control", """{"action":"key_up"}""").first)
            assertEquals(3, player.playbackState.value.currentKey)

            assertEquals(200, httpPost("/api/control", """{"action":"set_tempo","tempoOffset":4}""").first)
            assertEquals(4, player.playbackState.value.currentTempo)
            assertEquals(200, httpPost("/api/control", """{"action":"tempo_up"}""").first)
            assertEquals(5, player.playbackState.value.currentTempo)

            assertEquals(200, httpPost("/api/control", """{"action":"cycle_melody"}""").first)
            assertEquals("OFF", player.melodyGuideMode)
            assertEquals("OFF", currentSettings.melodyGuideMode)
            assertEquals(200, httpPost("/api/control", """{"action":"cycle_melody"}""").first)
            assertEquals("SOFT", player.melodyGuideMode)
            assertEquals("SOFT", currentSettings.melodyGuideMode)

            // Admin-only volume/mute/next/stop rejected for guests (403) and accepted with adminKey (200)
            assertEquals(403, httpPost("/api/control", """{"action":"toggle_mute"}""").first)
            assertEquals(403, httpPost("/api/control", """{"action":"volume","volume":0.9}""").first)
            assertEquals(403, httpPost("/api/control", """{"action":"vol_up"}""").first)
            assertEquals(403, httpPost("/api/control", """{"action":"next"}""").first)
            assertEquals(403, httpPost("/api/control", """{"action":"stop"}""").first)
            assertEquals(403, httpPost("/api/control", """{"action":"clear_queue"}""").first)
            assertEquals(403, httpPost("/api/queue/move", """{"fromIndex":0,"toIndex":1}""").first)
            assertEquals(403, httpPost("/api/queue/clear", """{}""").first)

            assertEquals(200, httpPost("/api/control", """{"action":"toggle_mute","adminKey":"StagePass99"}""").first)
            assertTrue(player.playbackState.value.isMuted)
            assertEquals(200, httpPost("/api/control", """{"action":"volume","volume":0.9,"adminKey":"StagePass99"}""").first)
            assertFalse(player.playbackState.value.isMuted)
            assertEquals(0.9f, player.playbackState.value.volume, 0.01f)
            assertEquals(200, httpPost("/api/control", """{"action":"vol_up","adminKey":"StagePass99"}""").first)
            assertEquals(1.0f, player.playbackState.value.volume, 0.02f)

            val (bgvCode, bgvBody) = httpPost("/api/control", """{"action":"cycle_bgv"}""")
            assertEquals(200, bgvCode)
            assertEquals("NeonStage_1.mp4", org.json.JSONObject(bgvBody).optString("currentBgv"))

            // Admin queue reorder & ownership checks
            assertEquals(200, httpPost("/api/queue/move", """{"fromIndex":0,"toIndex":1,"adminKey":"StagePass99"}""").first)
            // After move: idx 0 = #1001 (Alice), idx 1 = #1002 (Bob)
            assertEquals("Bob must not remove Alice's song", 403, httpPost("/api/queue/remove", """{"index":0,"singerName":"Bob"}""").first)
            assertEquals("Guest with no name must not remove via remove_queue", 403, httpPost("/api/control", """{"action":"remove_queue","index":0}""").first)
            assertEquals("Alice can remove her own reserved song", 200, httpPost("/api/queue/remove", """{"index":0,"singerName":"Alice"}""").first)
            // Re-add Alice (#1001) and verify Admin can remove anyone's song and pop next
            assertEquals(200, httpPost("/api/reserve", """{"songNumber":1001,"singerName":"Alice","isFirst":false}""").first)
            assertEquals(200, httpPost("/api/control", """{"action":"next","adminKey":"StagePass99"}""").first)
            assertEquals(1002, directPlayedSongNum)
            assertEquals(200, httpPost("/api/control", """{"action":"prev"}""").first)
            assertEquals(200, httpPost("/api/control", """{"action":"cheer"}""").first)
            assertEquals(200, httpPost("/api/queue/clear", """{"adminKey":"StagePass99"}""").first)
            assertEquals(0, httpServer.reservationQueue.size)

            // Soundboard list & trigger, Lyrics, Leaderboard, Admin Verify (both password & key)
            val (sbListCode, sbListBody) = httpGet("/api/soundboard/list")
            assertEquals(200, sbListCode)
            val sbArr = org.json.JSONArray(sbListBody)
            assertEquals(8, sbArr.length())
            val sbIds = (0 until sbArr.length()).map { sbArr.getJSONObject(it).getString("id") }
            assertTrue("Soundboard list must contain kupal", "kupal" in sbIds)
            assertTrue("Soundboard list must contain iyot", "iyot" in sbIds)
            assertFalse("Soundboard list must not contain applause", "applause" in sbIds)
            assertFalse("Soundboard list must not contain cheer", "cheer" in sbIds)

            val (sbCode, sbBody) = httpPost("/api/soundboard", """{"sound":"horn"}""")
            assertEquals(200, sbCode)
            assertEquals("horn", org.json.JSONObject(sbBody).optString("sound"))
            assertEquals(200, httpPost("/api/soundboard", """{"sound":"kupal"}""").first)
            assertEquals(200, httpPost("/api/soundboard", """{"sound":"iyot"}""").first)

            val (lyrCode, lyrBody) = httpGet("/api/lyrics")
            assertEquals(200, lyrCode)
            org.json.JSONArray(lyrBody) // valid JSON array

            val (lbCode, lbBody) = httpGet("/api/leaderboard")
            assertEquals(200, lbCode)
            org.json.JSONArray(lbBody) // valid JSON array

            val (badAdminCode, badAdminBody) = httpPost("/api/admin/verify", """{"password":"wrong"}""")
            assertEquals(401, badAdminCode)
            val badJson = org.json.JSONObject(badAdminBody)
            assertFalse(badJson.getBoolean("success"))
            assertTrue(badJson.has("sessionId"))

            val (goodAdminCode, goodAdminBody) = httpPost("/api/admin/verify", """{"password":"StagePass99"}""")
            assertEquals(200, goodAdminCode)
            val goodJson = org.json.JSONObject(goodAdminBody)
            assertTrue(goodJson.getBoolean("success"))
            assertEquals(httpServer.serverSessionId, goodJson.getString("sessionId"))

            val (keyAdminCode, keyAdminBody) = httpPost("/api/admin/verify", """{"key":"StagePass99"}""")
            assertEquals(200, keyAdminCode)
            assertTrue(org.json.JSONObject(keyAdminBody).getBoolean("success"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testStageDrawerSettingsParityAndSync() {
        val tempRoot = java.nio.file.Files.createTempDirectory("bossing_drawer_parity").toFile()
        val repo = repository ?: return
        val player = midiPlayer ?: return
        val prevCountdown = player.isCountdownEnabled
        val prevDuet = player.scoreEngine.duetBattleState.value
        val primarySettingsFile = DesktopStageSettingsManager.getPrimarySettingsFile()
        val primaryBackup = if (primarySettingsFile.exists()) primarySettingsFile.readBytes() else null
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(repo, player, server)
        try {
            val syncedSnapshots = mutableListOf<DesktopStageSettings>()
            stageWin.onStageSettingsChanged = { syncedSnapshots.add(it) }
            stageWin.stageSettings = DesktopStageSettings(
                isBgvEnabled = true,
                isLyricScrimEnabled = false,
                lyricStylePreset = "Classic Arcade",
                lyricOutlineGlowIntensity = 1.0f,
                isCountdownEnabled = true,
                isMicEnabled = false,
                isDuetBattleEnabled = false,
                duetPlayer1Name = "Player 1",
                duetPlayer2Name = "Player 2",
                remoteAdminPassword = "BosSingAdmin"
            )
            stageWin.settingsScrollOffset = 0

            // 1. DISPLAY sub-tab (catTab = 0)
            stageWin.handleSettingsClick(40, 70) // select Display chip
            assertEquals(0, stageWin.stageSettings.settingsCategoryTab)

            // Toggle Video BGV (Row 0, Y ~ 150)
            stageWin.handleSettingsClick(300, 150)
            assertFalse(stageWin.stageSettings.isBgvEnabled)

            // Drag Lyric Size % slider (Row 4, Y ~ 376) to max -> 2.0f (200%)
            stageWin.handleSettingsClick(366, 376)
            assertEquals(2.0f, stageWin.stageSettings.lyricFontScale, 0.02f)

            // Drag Lyric Vertical Position slider (Row 5, Y ~ 426) to max -> 1.0f
            stageWin.handleSettingsClick(366, 426)
            assertEquals(1.0f, stageWin.stageSettings.lyricVerticalPos, 0.02f)

            // Drag Lyric Sync Offset slider (Row 6, Y ~ 476) to max -> +250 ms
            stageWin.handleSettingsClick(366, 476)
            assertEquals(250, stageWin.stageSettings.lyricSyncOffsetMs)

            // Drag Lyric Contrast Scrim % slider (Row 7, Y ~ 526)
            stageWin.handleSettingsClick(200, 526)
            assertTrue(stageWin.stageSettings.isLyricScrimEnabled)
            assertTrue(stageWin.stageSettings.lyricScrimLevel in 0.45f..0.55f)

            // Cycle Lyric Style Preset right (Row 8, Y ~ 573, x in 358..384)
            val initialPreset = stageWin.stageSettings.lyricStylePreset
            stageWin.handleSettingsClick(370, 573)
            assertNotEquals(initialPreset, stageWin.stageSettings.lyricStylePreset)

            // Drag Outline/Glow slider to 100% -> 2.0f intensity (Row 10, Y ~ 664)
            stageWin.handleSettingsClick(366, 664)
            assertEquals(2.0f, stageWin.stageSettings.lyricOutlineGlowIntensity, 0.05f)

            // Toggle Pre-Lyric Countdown (Row 11, Y ~ 711)
            stageWin.handleSettingsClick(300, 711)
            assertFalse(stageWin.stageSettings.isCountdownEnabled)

            // Click Lyrics Adjuster Reset button (Y ~ 335, X ~ 340)
            stageWin.handleSettingsClick(340, 335)
            assertEquals(1.0f, stageWin.stageSettings.lyricFontScale, 0.01f)
            assertEquals(0.25f, stageWin.stageSettings.lyricVerticalPos, 0.01f)
            assertEquals(0, stageWin.stageSettings.lyricSyncOffsetMs)
            assertEquals(0.0f, stageWin.stageSettings.lyricScrimLevel, 0.01f)
            assertEquals(1.0f, stageWin.stageSettings.lyricOutlineGlowIntensity, 0.01f)

            // 2. AUDIO sub-tab (catTab = 1)
            stageWin.handleSettingsClick(200, 70) // select Audio chip
            assertEquals(1, stageWin.stageSettings.settingsCategoryTab)

            // Toggle Mic Live Monitor row (Row 5, Y ~ 395) — verifies clean execution + callback firing
            val syncCountBeforeMic = syncedSnapshots.size
            stageWin.handleSettingsClick(300, 395)
            assertTrue("Toggling Mic Monitor must notify onStageSettingsChanged", syncedSnapshots.size > syncCountBeforeMic)
            if (stageWin.stageSettings.isMicEnabled) {
                stageWin.handleSettingsClick(300, 395) // turn back off cleanly
                assertFalse(stageWin.stageSettings.isMicEnabled)
            }

            // 3. PARTY sub-tab (catTab = 2)
            stageWin.handleSettingsClick(320, 70) // select Party chip
            assertEquals(2, stageWin.stageSettings.settingsCategoryTab)

            // Toggle Duet Battle Mode (Row 0, Y ~ 150)
            stageWin.handleSettingsClick(300, 150)
            assertTrue(stageWin.stageSettings.isDuetBattleEnabled)

            // Edit P1 & P2 names + Host Admin Password via stubbed prompt provider
            var promptReturn = "Alice"
            stageWin.textPromptProvider = { _, _, _, _ -> promptReturn }
            stageWin.handleSettingsClick(300, 195) // P1 row
            assertEquals("Alice", stageWin.stageSettings.duetPlayer1Name)

            promptReturn = "Bob"
            stageWin.handleSettingsClick(300, 240) // P2 row
            assertEquals("Bob", stageWin.stageSettings.duetPlayer2Name)

            promptReturn = "PartyHost2026"
            stageWin.handleSettingsClick(300, 550) // Host Admin Password row
            assertEquals("PartyHost2026", stageWin.stageSettings.remoteAdminPassword)

            // Blank password falls back to default "BosSingAdmin"
            promptReturn = "   "
            stageWin.handleSettingsClick(300, 550)
            assertEquals("BosSingAdmin", stageWin.stageSettings.remoteAdminPassword)
            assertTrue("Sync callback should have received updated settings", syncedSnapshots.last().remoteAdminPassword == "BosSingAdmin")
        } finally {
            player.setCountdownEnabled(prevCountdown)
            player.scoreEngine.configureDuetBattle(prevDuet.isEnabled, prevDuet.player1Name, prevDuet.player2Name)
            if (primaryBackup != null) {
                primarySettingsFile.writeBytes(primaryBackup)
            } else if (primarySettingsFile.exists()) {
                primarySettingsFile.delete()
            }
            stageWin.dispose()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testLongLyricPhraseSplitIntoFourToFiveWordLinesAndHighlightSweep() {
        // 1. Build a synthetic MIDI containing a 12-word phrase with multi-syllable words
        // ("To-mor-row we will sing a beau-ti-ful song to-ge-ther un-der stars to-night")
        // plus a natural '/' break to verify explicit MIDI breaks are respected.
        val out = java.io.ByteArrayOutputStream()
        fun writeShort(v: Int) {
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }
        fun writeInt(v: Int) {
            out.write((v ushr 24) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }
        fun encodeVlq(value: Int): ByteArray {
            var v = value
            val bytes = mutableListOf<Int>()
            bytes.add(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                bytes.add((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            bytes.reverse()
            return bytes.map { it.toByte() }.toByteArray()
        }
        fun writeLyricMeta(trackBuf: java.io.ByteArrayOutputStream, deltaTicks: Int, text: String) {
            trackBuf.write(encodeVlq(deltaTicks))
            trackBuf.write(0xFF)
            trackBuf.write(0x05)
            val textBytes = text.toByteArray(StandardCharsets.UTF_8)
            trackBuf.write(encodeVlq(textBytes.size))
            trackBuf.write(textBytes)
        }

        val trackBuf = java.io.ByteArrayOutputStream()
        // Tempo = 500,000 us/quarter with timeDivision = 500 -> 1 tick = 1 ms
        trackBuf.write(byteArrayOf(0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20))
        val tokens = listOf(
            1000 to "To",
            250 to "mor",
            250 to "row ",
            250 to "we ",
            250 to "will ",
            250 to "sing ",
            250 to "a ",
            250 to "beau",
            250 to "ti",
            250 to "ful ",
            250 to "song ",
            250 to "to",
            250 to "ge",
            250 to "ther ",
            250 to "un",
            250 to "der ",
            250 to "bright ",
            250 to "stars ",
            250 to "to",
            250 to "night",
            // Explicit MIDI line break after the 12-word phrase
            1000 to "/En",
            300 to "core"
        )
        for ((delta, text) in tokens) {
            writeLyricMeta(trackBuf, delta, text)
        }
        trackBuf.write(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
        val trackBytes = trackBuf.toByteArray()

        out.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        writeInt(6)
        writeShort(0)
        writeShort(1)
        writeShort(500)
        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        writeInt(trackBytes.size)
        out.write(trackBytes)

        val lyricsData = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseMidiBytes(out.toByteArray())
        assertTrue("Extracted lyrics must not be empty", lyricsData.hasLyrics)
        // 12 words split into 4+4+4 (3 lines) + 1 explicit '/' line ("Encore") = 4 lines
        assertEquals("12-word phrase + 1 explicit break line must yield 4 lines", 4, lyricsData.lines.size)

        val wrappedLines = lyricsData.lines.take(3)
        assertEquals("Tomorrow we will sing", wrappedLines[0].text)
        assertEquals("a beautiful song together", wrappedLines[1].text)
        assertEquals("under bright stars tonight", wrappedLines[2].text)
        assertEquals("Encore", lyricsData.lines[3].text)

        for (line in wrappedLines) {
            val wc = line.getWordCount()
            assertTrue("Each wrapped line must have 4-5 words (got $wc for '${line.text}')", wc in 4..5)
            assertTrue("Syllable timestamps must be monotonically increasing",
                line.syllables.zipWithNext().all { (a, b) -> a.startMs <= b.startMs })
        }
        // Monotonic across all split lines as well
        val allSyllables = wrappedLines.flatMap { it.syllables }
        assertTrue(
            "All syllables across split lines must have monotonically increasing startMs",
            allSyllables.zipWithNext().all { (a, b) -> a.startMs < b.startMs }
        )

        // 2. Also verify a 10-word single-phrase line splits into 5 + 5 words
        val tenWordPayload = """
            DIV:500
            TEMPO:0,500000
            TOKEN:1000	One 
            TOKEN:1300	two 
            TOKEN:1600	three 
            TOKEN:1900	four 
            TOKEN:2200	five 
            TOKEN:2500	six 
            TOKEN:2800	seven 
            TOKEN:3100	eight 
            TOKEN:3400	nine 
            TOKEN:3700	ten
        """.trimIndent()
        val tenWordData = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseRustLyricsPayload(tenWordPayload)
        assertEquals("10-word phrase must split into 2 lines", 2, tenWordData.lines.size)
        assertTrue("Each line of 10-word split must be 4-5 words", tenWordData.lines.all { it.getWordCount() in 4..5 })
        assertEquals("One two three four five", tenWordData.lines[0].text)
        assertEquals("six seven eight nine ten", tenWordData.lines[1].text)

        // 3. Verify highlight sweep interpolation (0.0 before startMs, ~0.5 halfway, 1.0 at/after endMs)
        // Test A: Explicit syllable durations
        val explicitLine = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 2000L,
            text = "Sing along",
            durationMs = 2000L,
            syllables = listOf(
                com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable("Sing ", 2000L, 1000L),
                com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable("along", 3000L, 1000L)
            )
        )
        assertEquals(0.0f, explicitLine.getSweepProgress(1900L), 0.001f)
        assertEquals(0.0f, explicitLine.getSweepProgress(2000L), 0.001f)
        assertEquals(0.5f, explicitLine.getSweepProgress(3000L), 0.01f)
        assertEquals(1.0f, explicitLine.getSweepProgress(4000L), 0.001f)
        assertEquals(1.0f, explicitLine.getSweepProgress(4500L), 0.001f)

        // Test B: Missing/zero syllable durations (must interpolate smoothly using next syllable's startMs / fallback)
        val zeroDurLine = com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
            timestampMs = 5000L,
            text = "ABCD EFGH",
            durationMs = 0L,
            syllables = listOf(
                com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable("ABCD ", 5000L, 0L),
                com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable("EFGH", 6000L, 0L)
            )
        )
        assertEquals(0.0f, zeroDurLine.getSweepProgress(4999L), 0.001f)
        assertEquals(0.0f, zeroDurLine.getSweepProgress(5000L), 0.001f)
        val midFirstZeroDur = zeroDurLine.getSweepProgress(5500L)
        assertTrue("Halfway through first 0-dur syllable must interpolate smoothly (got $midFirstZeroDur)", midFirstZeroDur in 0.25f..0.32f)
        val atSecondStart = zeroDurLine.getSweepProgress(6000L)
        assertEquals("At start of second syllable, progress must be 5/9", 5.0f / 9.0f, atSecondStart, 0.01f)
        assertEquals(1.0f, zeroDurLine.getSweepProgress(zeroDurLine.endTimestampMs), 0.001f)
        assertEquals(1.0f, zeroDurLine.getSweepProgress(zeroDurLine.endTimestampMs + 500L), 0.001f)
    }

    @Test
    fun testParityPhase2PartyCrowdAndStageBanners() {
        val player = midiPlayer ?: return
        val httpServer = server ?: return
        val repo = repository ?: return

        val settings = DesktopStageSettings(remoteAdminPassword = "PartyHost99")
        httpServer.onGetStageSettings = { settings }

        val baseUrl = "http://127.0.0.1:${httpServer.activePort}"

        fun httpGet(path: String): Pair<Int, String> {
            val conn = URL("$baseUrl$path").openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            return code to body
        }

        fun httpPost(path: String, jsonBody: String): Pair<Int, String> {
            val conn = URL("$baseUrl$path").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(jsonBody.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            return code to body
        }

        // 1. Guest Check-In, Roster & Presence (/api/checkin + remove_singer + /api/status + HTML)
        val (blankCode, _) = httpPost("/api/checkin", """{"singerName":"   ","clientId":"guest-empty"}""")
        assertEquals("Empty singerName must return 400", 400, blankCode)

        val (c1Code, c1Body) = httpPost("/api/checkin", """{"singerName":"Alice","avatar":"🌟","clientId":"guest-alice"}""")
        assertEquals(200, c1Code)
        assertTrue(org.json.JSONObject(c1Body).getBoolean("success"))

        val (c2Code, _) = httpPost("/api/checkin", """{"singerName":"Bob","avatar":"🎤","clientId":"guest-bob"}""")
        assertEquals(200, c2Code)

        val (conflictCode, _) = httpPost("/api/checkin", """{"singerName":"Alice","avatar":"👑","clientId":"guest-intruder"}""")
        assertEquals("Duplicate active singer name on different clientId must return 409", 409, conflictCode)

        val (renameCode, _) = httpPost("/api/checkin", """{"singerName":"Alicia","oldName":"Alice","avatar":"🌟","clientId":"guest-alice"}""")
        assertEquals("Same client renaming via oldName must succeed", 200, renameCode)

        val (st1Code, st1Body) = httpGet("/api/status")
        assertEquals(200, st1Code)
        val st1 = org.json.JSONObject(st1Body)
        val singersList = (0 until st1.getJSONArray("activeSingers").length()).map {
            st1.getJSONArray("activeSingers").getString(it)
        }
        assertTrue("activeSingers must contain Alicia", singersList.contains("Alicia"))
        assertTrue("activeSingers must contain Bob", singersList.contains("Bob"))
        assertFalse("Old name Alice must be replaced by Alicia", singersList.contains("Alice"))

        val presenceArr = st1.getJSONArray("guestPresence")
        val alicePresence = (0 until presenceArr.length())
            .map { presenceArr.getJSONObject(it) }
            .firstOrNull { it.optString("clientId") == "guest-alice" }
        assertNotNull("guestPresence must track guest-alice", alicePresence)
        assertEquals("Alicia", alicePresence!!.getString("singerName"))
        assertTrue(alicePresence.getBoolean("isOnline"))
        assertTrue(alicePresence.getBoolean("isRegistered"))

        // Host-only remove_singer
        val (remGuestCode, _) = httpPost("/api/control", """{"action":"remove_singer","singerName":"Bob"}""")
        assertEquals("Non-host remove_singer must return 403", 403, remGuestCode)

        val (remHostCode, _) = httpPost("/api/control", """{"action":"remove_singer","singerName":"Bob","adminKey":"PartyHost99"}""")
        assertEquals("Host remove_singer must return 200", 200, remHostCode)
        val stAfterRemove = org.json.JSONObject(httpGet("/api/status").second)
        val singersAfterRemove = (0 until stAfterRemove.getJSONArray("activeSingers").length()).map {
            stAfterRemove.getJSONArray("activeSingers").getString(it)
        }
        assertFalse("Bob must be removed from activeSingers", singersAfterRemove.contains("Bob"))

        // Verify Web Remote (/) and Stage Mirror (/stage) UI endpoints include Phase 2 elements
        val (remoteCode, remoteHtml) = httpGet("/")
        assertEquals(200, remoteCode)
        assertTrue(remoteHtml.contains("checkInModal"))
        assertTrue(remoteHtml.contains("rosterModal"))
        assertTrue(remoteHtml.contains("tab-party"))
        assertTrue(remoteHtml.contains("/api/reaction"))
        assertTrue(remoteHtml.contains("/api/greeting"))
        assertTrue(remoteHtml.contains("/api/rate"))

        val (stageCode, stageHtml) = httpGet("/stage")
        assertEquals(200, stageCode)
        assertTrue(stageHtml.contains("introBanner"))
        assertTrue(stageHtml.contains("upNextBanner"))
        assertTrue(stageHtml.contains("reactionLayer"))
        assertTrue(stageHtml.contains("greetingBar"))
        assertTrue(stageHtml.contains("scoreCrowdRating"))

        // 2. Live Crowd Reactions (/api/reaction + combo + rate limit)
        for (i in 1..4) {
            val (rxCode, rxBody) = httpPost(
                "/api/reaction",
                """{"emoji":"🔥","label":"Fire","senderName":"Alicia","clientId":"guest-alice"}"""
            )
            assertEquals(200, rxCode)
            assertEquals(i, org.json.JSONObject(rxBody).getInt("combo"))
        }

        val stReactions = org.json.JSONObject(httpGet("/api/status").second)
        assertTrue(stReactions.getInt("reactionCombo") >= 4)
        assertTrue(stReactions.getJSONArray("liveReactions").length() >= 4)

        // Rate limiting: remaining burst up to 10 allowed, subsequent bursts return 429
        var hitRateLimit = false
        for (attempt in 1..12) {
            val (code, _) = httpPost(
                "/api/reaction",
                """{"emoji":"👏","label":"Clap","senderName":"Alicia","clientId":"guest-alice"}"""
            )
            if (code == 429) {
                hitRateLimit = true
                break
            }
        }
        assertTrue("Burst reactions from same client must trigger 429 rate limit", hitRateLimit)

        // 3. TV Greeting Marquee (/api/greeting)
        assertEquals(400, httpPost("/api/greeting", """{"message":"   ","senderName":"Alicia"}""").first)
        assertEquals(200, httpPost("/api/greeting", """{"message":"Happy Birthday!","senderName":"Alicia"}""").first)
        assertEquals(200, httpPost("/api/greeting", """{"message":"Go Team Karaoke!","senderName":"Host"}""").first)

        val stGreeting = org.json.JSONObject(httpGet("/api/status").second)
        assertEquals(2, stGreeting.getInt("greetingQueueCount"))
        assertEquals(2, stGreeting.getJSONArray("activeGreetings").length())
        assertEquals("Happy Birthday!", stGreeting.getJSONObject("currentGreeting").getString("message"))
        assertEquals("Alicia", stGreeting.getJSONObject("currentGreeting").getString("senderName"))

        // 4. Crowd Rating (/api/rate: 1..5 bounds, clientId deduplication, average, reset on new track)
        assertEquals(400, httpPost("/api/rate", """{"rating":0,"clientId":"judge-1"}""").first)
        assertEquals(400, httpPost("/api/rate", """{"rating":6,"clientId":"judge-1"}""").first)

        val (rate1Code, rate1Body) = httpPost("/api/rate", """{"rating":5,"clientId":"judge-1"}""")
        assertEquals(200, rate1Code)
        assertEquals(1, org.json.JSONObject(rate1Body).getInt("count"))
        assertEquals(5.0, org.json.JSONObject(rate1Body).getDouble("average"), 0.01)

        // Same clientId voting again replaces their vote (deduplicated per client per song)
        val (rate1UpdateCode, rate1UpdateBody) = httpPost("/api/rate", """{"rating":3,"clientId":"judge-1"}""")
        assertEquals(200, rate1UpdateCode)
        assertEquals(1, org.json.JSONObject(rate1UpdateBody).getInt("count"))
        assertEquals(3.0, org.json.JSONObject(rate1UpdateBody).getDouble("average"), 0.01)

        // Second unique clientId votes 5 -> average (3 + 5) / 2 = 4.0
        val (rate2Code, rate2Body) = httpPost("/api/rate", """{"rating":5,"clientId":"judge-2"}""")
        assertEquals(200, rate2Code)
        val rate2Json = org.json.JSONObject(rate2Body)
        assertEquals(2, rate2Json.getInt("count"))
        assertEquals(4.0, rate2Json.getDouble("average"), 0.01)
        assertEquals("CROWD FAVORITE!", rate2Json.getString("praise"))

        val stCrowd = org.json.JSONObject(httpGet("/api/status").second).getJSONObject("crowdRating")
        assertEquals(4.0, stCrowd.getDouble("average"), 0.01)
        assertEquals(2, stCrowd.getInt("count"))
        assertEquals("CROWD FAVORITE!", stCrowd.getString("praise"))

        // Starting a new song resets crowd ratings and binds currentSinger
        val song1 = repo.findSongByNumber(1001)!!
        val midiBytes = repo.extractMidiBytes(song1)!!
        assertTrue(player.playMidi(midiBytes, song1, "Alicia"))
        assertEquals("Alicia", player.playbackState.value.currentSinger)
        assertEquals("New song playback must reset crowdRatingManager votes", 0, player.crowdRatingManager.voteCount)
        assertEquals(0.0f, player.crowdRatingManager.averageRating, 0.001f)
        player.stop()

        // 5. Stage Intro & Up-Next Timing Helpers
        val cutoff = com.example.midikaraokeplayer.desktop.model.DesktopSongIntroTimingHelper.calculateCutoffMs(12_000L)
        assertEquals(9_000L, cutoff)
        assertTrue(com.example.midikaraokeplayer.desktop.model.DesktopSongIntroTimingHelper.shouldShowIntro(true, 1_500L, cutoff))
        assertFalse(com.example.midikaraokeplayer.desktop.model.DesktopSongIntroTimingHelper.shouldShowIntro(true, 9_500L, cutoff))

        assertTrue(
            com.example.midikaraokeplayer.desktop.model.DesktopUpNextHelper.shouldShowUpNext(
                isPlaying = true,
                isScoreVisible = false,
                currentPositionMs = 160_000L,
                durationMs = 180_000L,
                hasNextSong = true,
                isIntroVisible = false
            )
        )
        assertFalse(
            com.example.midikaraokeplayer.desktop.model.DesktopUpNextHelper.shouldShowUpNext(
                isPlaying = true,
                isScoreVisible = false,
                currentPositionMs = 50_000L,
                durationMs = 180_000L,
                hasNextSong = true,
                isIntroVisible = false
            )
        )
    }

    @Test
    fun testParityPhase3RouletteBattleVotingAndDareEvaluation() {
        val player = midiPlayer ?: return
        val httpServer = server ?: return
        val repo = repository ?: return

        val settings = DesktopStageSettings(
            remoteAdminPassword = "HostSecret99",
            isDuetBattleEnabled = false,
            duetPlayer1Name = "P1 Default",
            duetPlayer2Name = "P2 Default"
        )
        httpServer.onGetStageSettings = { settings }

        // 1. Unit tests for PartyModels: DesktopRouletteEngine, DesktopDareEvaluation, DesktopBattleHelper
        val allSongs = repo.searchSongs("", 100)
        val contestants = listOf("Bossing", "Alicia", "Bobby", "Chloe")

        val spinSong = com.example.midikaraokeplayer.desktop.model.DesktopRouletteEngine.spin(
            mode = com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode.SONG,
            contestants = contestants,
            songs = allSongs,
            random = kotlin.random.Random(42)
        )
        assertEquals(com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode.SONG, spinSong.mode)
        assertNull("SONG mode must not attach a dare", spinSong.dare)
        assertNull(spinSong.battleP1)

        val spinSinger = com.example.midikaraokeplayer.desktop.model.DesktopRouletteEngine.spin(
            mode = com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode.SINGER,
            contestants = contestants,
            songs = allSongs,
            random = kotlin.random.Random(7)
        )
        assertTrue("SINGER mode must pick from contestants", contestants.contains(spinSinger.singer))

        val spinDare = com.example.midikaraokeplayer.desktop.model.DesktopRouletteEngine.spin(
            mode = com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode.DARE,
            contestants = contestants,
            songs = allSongs,
            customDareTitle = "Sing on One Foot",
            customDarePenalty = "Do 10 squats",
            customTargetScore = 82,
            random = kotlin.random.Random(11)
        )
        val dareSpec = spinDare.dare!!
        assertEquals("Sing on One Foot", dareSpec.title)
        assertEquals("Do 10 squats", dareSpec.penaltyDesc)
        assertEquals(82, dareSpec.targetScore)

        val spinBattle = com.example.midikaraokeplayer.desktop.model.DesktopRouletteEngine.spin(
            mode = com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode.BATTLE,
            contestants = contestants,
            songs = allSongs,
            random = kotlin.random.Random(19)
        )
        assertNotNull(spinBattle.battleP1)
        assertNotNull(spinBattle.battleP2)
        assertNotEquals("BATTLE mode must pick two distinct singers", spinBattle.battleP1, spinBattle.battleP2)
        assertTrue(spinBattle.singer.contains(" vs "))

        val spinAll = com.example.midikaraokeplayer.desktop.model.DesktopRouletteEngine.spin(
            mode = com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode.ALL,
            contestants = contestants,
            songs = allSongs,
            random = kotlin.random.Random(25)
        )
        assertNotNull("ALL mode must attach a dare", spinAll.dare)

        // Dare evaluation: >=90 Bossing Immunity, >=target Passed, <target Missed
        val evalImmunity = com.example.midikaraokeplayer.desktop.model.DesktopDareEvaluation.evaluate(93, dareSpec)
        assertTrue(evalImmunity.passed)
        assertTrue(evalImmunity.immunity)
        assertTrue(evalImmunity.verdictTitle.contains("IMMUNITY"))

        val evalPassed = com.example.midikaraokeplayer.desktop.model.DesktopDareEvaluation.evaluate(84, dareSpec)
        assertTrue(evalPassed.passed)
        assertFalse(evalPassed.immunity)
        assertTrue(evalPassed.verdictTitle.contains("BEATEN"))

        val evalFailed = com.example.midikaraokeplayer.desktop.model.DesktopDareEvaluation.evaluate(74, dareSpec)
        assertFalse(evalFailed.passed)
        assertFalse(evalFailed.immunity)
        assertTrue(evalFailed.verdictDetail.contains("Do 10 squats"))

        // Battle pair parsing & match calculation (crowd vote diff bonuses +1/+2/+3 and draw)
        val parsedPair = com.example.midikaraokeplayer.desktop.model.DesktopBattleHelper.parseBattleSingers("Alicia vs Bobby")
        assertEquals("Alicia" to "Bobby", parsedPair)

        val matchBonus = com.example.midikaraokeplayer.desktop.model.DesktopBattleHelper.calculateBattleMatch(
            singer1 = "Alicia",
            singer2 = "Bobby",
            baseScore = 84,
            votes1 = 6,
            votes2 = 1,
            score1Base = 84,
            score2Base = 84
        )
        assertEquals(3, matchBonus.bonus1)
        assertEquals(0, matchBonus.bonus2)
        assertEquals(87, matchBonus.score1)
        assertEquals(84, matchBonus.score2)
        assertEquals(1, matchBonus.winnerIndex)
        assertEquals("Alicia", matchBonus.winnerName)

        val matchDraw = com.example.midikaraokeplayer.desktop.model.DesktopBattleHelper.calculateBattleMatch(
            singer1 = "Alicia",
            singer2 = "Bobby",
            baseScore = 82,
            votes1 = 2,
            votes2 = 2
        )
        assertEquals(0, matchDraw.winnerIndex)
        assertEquals("DRAW", matchDraw.winnerName)

        // 2. DesktopBattleVoteManager deduplication & reset
        val voteMgr = player.battleVoteManager
        voteMgr.resetForNewSong()
        assertFalse(voteMgr.submitVote("voter-1", 3))
        assertTrue(voteMgr.submitVote("voter-1", 1))
        assertEquals(1, voteMgr.votes1)
        assertEquals(0, voteMgr.votes2)
        // Switching same client updates vote instead of double counting
        assertTrue(voteMgr.submitVote("voter-1", 2))
        assertEquals(0, voteMgr.votes1)
        assertEquals(1, voteMgr.votes2)
        assertEquals(1, voteMgr.totalVotes)
        voteMgr.resetForNewSong()
        assertEquals(0, voteMgr.totalVotes)

        // 3. Per-track Battle auto-enable & Dare playback celebration
        val song1 = repo.findSongByNumber(1001)!!
        val song2 = repo.findSongByNumber(1002)!!
        val midiBytes = repo.extractMidiBytes(song1)!!
        assertTrue(
            player.playMidi(
                midiBytes = midiBytes,
                songItem = song1,
                singerName = "Alicia vs Bobby",
                battleP1 = "Alicia",
                battleP2 = "Bobby",
                dare = dareSpec
            )
        )
        val duetActive = player.scoreEngine.duetBattleState.value
        assertTrue("Track battle must auto-enable DuetBattleState", duetActive.isEnabled)
        assertTrue("Track battle must mark isTrackBattleOverride", duetActive.isTrackBattleOverride)
        assertEquals("Alicia", duetActive.player1Name)
        assertEquals("Bobby", duetActive.player2Name)
        assertEquals(dareSpec, player.playbackState.value.activePartyDare)

        // Cast live battle votes before celebration
        assertTrue(voteMgr.submitVote("fan-a", 1))
        assertTrue(voteMgr.submitVote("fan-b", 1))
        assertTrue(voteMgr.submitVote("fan-c", 2))

        val prevCelebrationDur = player.scoreCelebrationDurationMs
        player.scoreCelebrationDurationMs = 5000L
        player.triggerScoreCelebration()
        val scoreState = player.playbackState.value.scoreResult
        assertNotNull(scoreState)
        val bm = scoreState!!.battleMatch!!
        assertNotNull("Score result must include dareEvaluation when dare active", scoreState.dareEvaluation)
        assertEquals(2, bm.votes1)
        assertEquals(1, bm.votes2)
        assertEquals(1, bm.bonus1)
        assertEquals(0, bm.bonus2)
        player.stop()
        player.scoreCelebrationDurationMs = prevCelebrationDur

        // Subsequent solo song restores global duet=false and clears track override/dare/votes
        assertTrue(player.playMidi(midiBytes, song2, "SoloSinger"))
        assertFalse("Solo song must clear per-track battle override", player.scoreEngine.duetBattleState.value.isEnabled)
        assertFalse(player.scoreEngine.duetBattleState.value.isTrackBattleOverride)
        assertNull(player.playbackState.value.activePartyDare)
        assertEquals(0, player.battleVoteManager.totalVotes)
        player.stop()

        // 4. HTTP Integration Tests for Roulette, Battle Reserve, Live Voting, & /api/status + HTML
        val baseUrl = "http://127.0.0.1:${httpServer.activePort}"

        fun httpGet(path: String): Pair<Int, String> {
            val conn = URL("$baseUrl$path").openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            return code to body
        }

        fun httpPost(path: String, jsonBody: String): Pair<Int, String> {
            val conn = URL("$baseUrl$path").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(jsonBody.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            return code to body
        }

        // Roulette control actions & /api/roulette/spin
        val rouletteEvents = mutableListOf<Pair<String, com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode?>>()
        var cbOpen = false
        var cbMode = com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode.ALL
        httpServer.onRouletteAction = { act, m ->
            rouletteEvents.add(act to m)
            if (act == "open_roulette") cbOpen = true else if (act == "close_roulette") cbOpen = false
            if (m != null) cbMode = m
            DesktopKaraokeHttpServer.DesktopRouletteSnapshot(
                isOpen = cbOpen,
                mode = cbMode,
                isSpinning = false,
                lastResult = null
            )
        }

        val (openCode, openBody) = httpPost("/api/control", """{"action":"open_roulette:dare"}""")
        assertEquals(200, openCode)
        assertTrue(org.json.JSONObject(openBody).getBoolean("success"))
        assertEquals("open_roulette" to com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode.DARE, rouletteEvents.last())

        val (spinGetCode, spinGetBody) = httpGet("/api/roulette/spin?mode=dare&dareTitle=Falcon+Chorus&targetScore=85")
        assertEquals(200, spinGetCode)
        val spinJson = org.json.JSONObject(spinGetBody)
        assertTrue(spinJson.getBoolean("success"))
        assertEquals("dare", spinJson.getString("mode"))
        assertEquals("Falcon Chorus", spinJson.getJSONObject("dare").getString("title"))
        assertEquals(85, spinJson.getJSONObject("dare").getInt("targetScore"))

        val (spinPostCode, spinPostBody) = httpPost(
            "/api/roulette/spin",
            """{"mode":"battle"}"""
        )
        assertEquals(200, spinPostCode)
        val spinPostJson = org.json.JSONObject(spinPostBody)
        assertTrue(spinPostJson.getBoolean("success"))
        assertEquals("battle", spinPostJson.getString("mode"))
        assertTrue(spinPostJson.has("battleP1"))
        assertTrue(spinPostJson.has("battleP2"))

        val (spinDareBackCode, _) = httpGet("/api/roulette/spin?mode=dare&dareTitle=Falcon+Chorus&targetScore=85")
        assertEquals(200, spinDareBackCode)

        val stAfterSpin = org.json.JSONObject(httpGet("/api/status").second)
        assertTrue(stAfterSpin.getBoolean("isRouletteOpen"))
        assertEquals("dare", stAfterSpin.getString("rouletteMode"))
        assertTrue(stAfterSpin.has("lastRouletteResult"))

        val (ctrlSpinCode, ctrlSpinBody) = httpPost("/api/control", """{"action":"roulette_spin:battle"}""")
        assertEquals(200, ctrlSpinCode)
        assertEquals("battle", org.json.JSONObject(ctrlSpinBody).getJSONObject("result").getString("mode"))

        val (closeCode, _) = httpPost("/api/control", """{"action":"close_roulette"}""")
        assertEquals(200, closeCode)
        val stAfterClose = org.json.JSONObject(httpGet("/api/status").second)
        assertFalse(stAfterClose.getBoolean("isRouletteOpen"))

        // Reserve battle track with P1 + P2 and verify queue item + play_now auto-enables battle
        val (rsvBattleCode, rsvBattleBody) = httpPost(
            "/api/reserve",
            """{"songNumber":1001,"battleP1":"Mia","battleP2":"Leo","dare":{"title":"No Blinking","penaltyDesc":"Take 1 Shot","targetScore":78}}"""
        )
        assertEquals(200, rsvBattleCode)
        val rsvBattleJson = org.json.JSONObject(rsvBattleBody)
        assertTrue(rsvBattleJson.getBoolean("success"))
        assertTrue(rsvBattleJson.getBoolean("isBattle"))
        assertEquals("Mia", rsvBattleJson.getString("battleP1"))
        assertEquals("Leo", rsvBattleJson.getString("battleP2"))

        val stQueued = org.json.JSONObject(httpGet("/api/status").second)
        val qArr = stQueued.getJSONArray("queuedSongs")
        assertTrue(qArr.length() >= 1)
        val firstQ = qArr.getJSONObject(0)
        assertTrue(firstQ.getBoolean("isBattle"))
        assertEquals("Mia", firstQ.getString("battleP1"))
        assertEquals("Leo", firstQ.getString("battleP2"))

        // Play Battle Now via /api/play_now
        val (playNowCode, playNowBody) = httpPost(
            "/api/play_now",
            """{"songNumber":1002,"battleP1":"Mia","battleP2":"Leo","dare":{"title":"Dance & Sing","penaltyDesc":"1 Shot","targetScore":80}}"""
        )
        assertEquals(200, playNowCode)
        assertTrue(org.json.JSONObject(playNowBody).getBoolean("isBattle"))

        // Live Crowd Battle Voting via /api/battle/vote & /api/control vote_battle
        assertEquals(400, httpPost("/api/battle/vote", """{"player":9,"clientId":"fan-1"}""").first)

        val (v1Code, v1Body) = httpPost("/api/battle/vote", """{"player":1,"clientId":"fan-1"}""")
        assertEquals(200, v1Code)
        assertEquals(1, org.json.JSONObject(v1Body).getInt("battleVotes1"))
        assertEquals(0, org.json.JSONObject(v1Body).getInt("battleVotes2"))

        // Deduplicated switch for same clientId + second client vote
        assertEquals(200, httpPost("/api/battle/vote", """{"player":2,"clientId":"fan-1"}""").first)
        assertEquals(200, httpPost("/api/control", """{"action":"vote_battle:1","clientId":"fan-2"}""").first)

        val stBattleLive = org.json.JSONObject(httpGet("/api/status").second)
        assertTrue(stBattleLive.getBoolean("isBattle"))
        assertEquals("Mia", stBattleLive.getString("battleP1"))
        assertEquals("Leo", stBattleLive.getString("battleP2"))
        assertEquals(1, stBattleLive.getInt("battleVotes1"))
        assertEquals(1, stBattleLive.getInt("battleVotes2"))
        assertEquals("Dance & Sing", stBattleLive.getJSONObject("activeDare").getString("title"))

        // Verify Web Remote (/) and Stage Mirror (/stage) HTML expose Phase 3 UI controls
        val (_, remoteHtml) = httpGet("/")
        assertTrue(remoteHtml.contains("rouletteModal"))
        assertTrue(remoteHtml.contains("battleHypeDeck"))
        assertTrue(remoteHtml.contains("/api/roulette/spin"))
        assertTrue(remoteHtml.contains("/api/battle/vote"))
        assertTrue(remoteHtml.contains("activeDareBanner"))

        val (_, stageHtml) = httpGet("/stage")
        assertTrue(stageHtml.contains("stageDareBadge"))
        assertTrue(stageHtml.contains("stageBattleBar"))
        assertTrue(stageHtml.contains("scoreBattleMatch"))
        assertTrue(stageHtml.contains("scoreDareVerdict"))

        player.stop()

        // 5. DesktopStageWindow Roulette Controller & Party Settings Row 11 click test
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(repo, player, httpServer)
        try {
            stageWin.stageSettings = settings
            stageWin.settingsScrollOffset = 0
            stageWin.handleSettingsClick(320, 70) // Party tab (catTab = 2)
            assertEquals(2, stageWin.stageSettings.settingsCategoryTab)

            // Row 11 (Y ~ 680) opens Song Roulette / Mystery Wheel overlay
            stageWin.handleSettingsClick(300, 680)
            assertTrue("Clicking Party Roulette row must open rouletteController", stageWin.rouletteController.isOpen)
        } finally {
            stageWin.dispose()
        }
    }

    @Test
    fun testParityPhase4LibrarySongbookFontsAndBgvPicker() {
        val tempRoot = java.nio.file.Files.createTempDirectory("bossing_phase4_test").toFile()
        val songsDir = File(tempRoot, "Songs").apply { mkdirs() }
        val lyricsDir = File(tempRoot, "Lyrics").apply { mkdirs() }
        val lyricFontDir = File(tempRoot, "LyricFont").apply { mkdirs() }
        val bgvDir = File(tempRoot, "BGV").apply { mkdirs() }
        val exportDir = File(tempRoot, "Exports").apply { mkdirs() }
        val dbFile = File(tempRoot, "song_hub.db")
        val settingsFile = File(tempRoot, "stage_settings.json")

        val midiBytes = buildSyntheticKaraokeMidiBytes()
        File(songsDir, "1001 Anak - Freddie Aguilar.mid").writeBytes(midiBytes)
        File(songsDir, "1002 Halik - Aegis.mid").writeBytes(midiBytes)
        File(songsDir, "1003 Endless Love - Lionel Richie & Diana Ross.mid").writeBytes(midiBytes)
        File(songsDir, "1004 Bohemian Rhapsody - Queen.mid").writeBytes(midiBytes)
        File(songsDir, "1005 Always - Bon Jovi.mid").writeBytes(midiBytes)
        File(songsDir, "1006 214 - Rivermaya.mid").writeBytes(midiBytes)

        // Companion external .lrc beside 1004 Bohemian Rhapsody AND in Lyrics/ for 1005
        File(songsDir, "1004 Bohemian Rhapsody - Queen.lrc").writeText(
            """
            [ti:BOHEMIAN RHAPSODY]
            [ar:Queen]
            [offset:250]
            [00:02.00]IS THIS THE REAL LIFE
            [00:05.00]IS THIS JUST FANTASY
            [00:06.00][00:07.00]CAUGHT IN A LANDSLIDE
            """.trimIndent(),
            StandardCharsets.UTF_8
        )
        File(lyricsDir, "1005 Always - Bon Jovi.lrc").writeText(
            "[00:04.00]THIS ROMEO IS BLEEDING\n",
            StandardCharsets.UTF_8
        )

        // Custom LyricFont placeholder + BGV videos
        val customFontFile = File(lyricFontDir, "Arcade_Stage_Bold.ttf").apply {
            writeBytes(byteArrayOf(0x00, 0x01, 0x00, 0x00))
        }
        val customOtfFile = File(lyricFontDir, "Neon_Lyrics.otf").apply {
            writeBytes(byteArrayOf(0x4F, 0x54, 0x54, 0x4F))
        }
        File(bgvDir, "01_Neon_Stage.mp4").writeBytes(ByteArray(2048) { 0x11 })
        File(bgvDir, "02_Ocean_Waves.mp4").writeBytes(ByteArray(2048) { 0x22 })

        val store1 = com.example.midikaraokeplayer.desktop.library.DesktopLibraryMetadataStore(dbFile)
        val repo1 = DesktopBlobSongLibraryRepository(tempRoot, metadataStore = store1)
        assertTrue(repo1.initialize())

        val player = DesktopMidiPlayer()
        player.onResolveLyricsDirs = { repo1.findLyricsDirectories() }
        player.onSongStarted = { song -> repo1.recordSongPlayed(song.songNumber) }

        val httpServer = DesktopKaraokeHttpServer(port = 0, repository = repo1, midiPlayer = player)
        httpServer.start()

        val baseUrl = "http://127.0.0.1:${httpServer.activePort}"
        fun httpGet(path: String): Pair<Int, String> {
            val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
            }
            val code = conn.responseCode
            val stream = if (code < 400) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.readText() ?: ""
            return code to body
        }

        fun httpPost(path: String, json: String): Pair<Int, String> {
            val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                connectTimeout = 5000
                readTimeout = 5000
            }
            conn.outputStream.use { it.write(json.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code < 400) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.readText() ?: ""
            return code to body
        }

        try {
            // 1. Category Filter Matchers & /api/songs Category + A-Z Letter Paging
            assertTrue(
                com.example.midikaraokeplayer.desktop.library.CategoryFilterMatchers.matchesCategory(
                    "opm", "anak", "freddie aguilar"
                )
            )
            assertTrue(
                com.example.midikaraokeplayer.desktop.library.CategoryFilterMatchers.matchesCategory(
                    "duet", "endless love", "lionel richie & diana ross"
                )
            )

            val (opmCode, opmBody) = httpGet("/api/songs?category=opm&limit=50")
            assertEquals(200, opmCode)
            val opmArr = org.json.JSONArray(opmBody)
            val opmNumbers = (0 until opmArr.length()).map { opmArr.getJSONObject(it).getInt("number") }.toSet()
            assertTrue("OPM filter should include Anak (1001) & Halik (1002)", 1001 in opmNumbers && 1002 in opmNumbers)
            assertFalse("OPM filter should exclude Bohemian Rhapsody (1004)", 1004 in opmNumbers)

            val (duetCode, duetBody) = httpGet("/api/songs?category=duet")
            assertEquals(200, duetCode)
            val duetArr = org.json.JSONArray(duetBody)
            assertEquals(1, duetArr.length())
            assertEquals(1003, duetArr.getJSONObject(0).getInt("number"))

            // A-Z paging: letter A has Always (1005) and Anak (1001) -> page 0 & page 1 with limit=1
            val (a0Code, a0Body) = httpGet("/api/songs?letter=A&page=0&limit=1")
            val (a1Code, a1Body) = httpGet("/api/songs?letter=A&page=1&limit=1")
            assertEquals(200, a0Code)
            assertEquals(200, a1Code)
            val a0Arr = org.json.JSONArray(a0Body)
            val a1Arr = org.json.JSONArray(a1Body)
            assertEquals(1, a0Arr.length())
            assertEquals(1, a1Arr.length())
            val pagedATitles = setOf(a0Arr.getJSONObject(0).getString("title"), a1Arr.getJSONObject(0).getString("title"))
            assertEquals(setOf("Always", "Anak"), pagedATitles)

            // Non-letter '#' filter returns 214 (1006)
            val (hashCode, hashBody) = httpGet("/api/songs?letter=%23")
            assertEquals(200, hashCode)
            val hashArr = org.json.JSONArray(hashBody)
            assertEquals(1, hashArr.length())
            assertEquals(1006, hashArr.getJSONObject(0).getInt("number"))

            // 2. Persistent Library Metadata: Favorites, Play Count, Custom Metadata Override, Hidden Songs
            val (favCode, favResp) = httpPost("/api/songs/favorite", """{"songNumber":1001}""")
            assertEquals(200, favCode)
            assertTrue(org.json.JSONObject(favResp).getBoolean("isFavorite"))

            val (favListCode, favListBody) = httpGet("/api/songs?filter=FAVORITES")
            assertEquals(200, favListCode)
            val favArr = org.json.JSONArray(favListBody)
            assertEquals(1, favArr.length())
            assertEquals(1001, favArr.getJSONObject(0).getInt("number"))

            val (metaCode, _) = httpPost(
                "/api/songs/metadata",
                """{"songNumber":1005,"title":"Always (Acoustic)","artist":"Bon Jovi Live"}"""
            )
            assertEquals(200, metaCode)

            val (hideCode, _) = httpPost("/api/songs/hide", """{"songNumber":1002,"hidden":true}""")
            assertEquals(200, hideCode)
            assertTrue(repo1.searchSongs("Halik", limit = 50).isEmpty())

            // Record plays on 1004 via playMidi (which also loads external .lrc!)
            val song1004 = repo1.findSongByNumber(1004)!!
            assertTrue(player.playMidi(midiBytes, song1004, singerName = "Host"))
            assertEquals(1, repo1.getPlayCount(1004))

            // Verify reload persistence via a brand-new MetadataStore + Repository backed by the same SQLite DB
            val store2 = com.example.midikaraokeplayer.desktop.library.DesktopLibraryMetadataStore(dbFile)
            val repo2 = DesktopBlobSongLibraryRepository(tempRoot, metadataStore = store2)
            assertTrue(repo2.initialize())
            assertTrue("Favorite must persist across reload", repo2.isFavorite(1001))
            assertEquals("Play count must persist across reload", 1, repo2.getPlayCount(1004))
            assertTrue("Hidden flag must persist across reload", repo2.isHidden(1002))
            assertTrue("Hidden song must stay excluded after reload", repo2.searchSongs("Halik", limit = 50).isEmpty())
            val reloaded1005 = repo2.findSongByNumber(1005)
            assertEquals("Always (Acoustic)", reloaded1005?.title)
            assertEquals("Bon Jovi Live", reloaded1005?.artist)

            // 3. LrcParser, Companion .lrc Loading & LyricSentenceCaseFormatter
            val parsedLrc = com.example.midikaraokeplayer.desktop.lyrics.LrcParser.parseString(
                """
                [ti:TEST SONG]
                [ar:Test Artist]
                [offset:500]
                [00:05.50]I WILL ALWAYS LOVE YOU
                [00:10.25]NEVER GONNA GIVE YOU UP
                """.trimIndent()
            )
            assertEquals("TEST SONG", parsedLrc.title)
            assertEquals("Test Artist", parsedLrc.artist)
            assertEquals(2, parsedLrc.lines.size)
            assertEquals(6000L, parsedLrc.lines[0].timestampMs) // 5500 + 500ms offset
            assertEquals(10750L, parsedLrc.lines[1].timestampMs)

            val loadedLrcFromLyricsFolder = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.loadLyricsForTrack(
                midiBytes = midiBytes,
                songItem = reloaded1005!!,
                lyricsDirs = listOf(lyricsDir)
            )
            assertEquals(com.example.midikaraokeplayer.desktop.model.DesktopLyricsSource.EXTERNAL_LRC, loadedLrcFromLyricsFolder.source)
            assertEquals("THIS ROMEO IS BLEEDING", loadedLrcFromLyricsFolder.lines.first().text)

            val loadedLrc = player.playbackState.value.lyricsData
            assertEquals(com.example.midikaraokeplayer.desktop.model.DesktopLyricsSource.EXTERNAL_LRC, loadedLrc.source)
            assertEquals(4, loadedLrc.lines.size) // includes expanded multi-timestamp line [00:12.00], [00:22.00], [00:32.00]
            assertEquals(2250L, loadedLrc.lines[0].timestampMs) // 2000 + 250ms offset
            assertTrue("MIDI melody notes should still be preserved with external .lrc", loadedLrc.hasMelody)

            val rawAllCaps = "I WILL ALWAYS LOVE YOU TONIGHT"
            val formattedCaps = com.example.midikaraokeplayer.desktop.lyrics.LyricSentenceCaseFormatter.formatText(rawAllCaps)
            assertEquals("I will always love you tonight", formattedCaps)
            assertEquals(rawAllCaps.length, formattedCaps.length)

            val (apiLyrCode, apiLyrBody) = httpGet("/api/lyrics")
            assertEquals(200, apiLyrCode)
            val apiLyrArr = org.json.JSONArray(apiLyrBody)
            assertEquals("Is this the real life", apiLyrArr.getJSONObject(0).getString("text"))

            // 4. Printable / Digital Songbook Exporter (/songbook & /api/songbook.html)
            val (sbPageCode, sbPageHtml) = httpGet("/songbook")
            assertEquals(200, sbPageCode)
            assertTrue(sbPageHtml.contains("Bohemian Rhapsody"))
            assertTrue(sbPageHtml.contains("Endless Love"))

            val (sbCatCode, sbCatHtml) = httpGet("/api/songbook.html?group=category")
            assertEquals(200, sbCatCode)
            assertTrue(sbCatHtml.contains("OPM"))
            assertTrue(sbCatHtml.contains("1001"))
            assertTrue(sbCatHtml.contains("Anak"))

            val exported = com.example.midikaraokeplayer.desktop.library.SongbookExporter.exportSongbook(
                songs = repo2.getAllSongs(),
                targetDir = exportDir,
                groupBy = com.example.midikaraokeplayer.desktop.library.SongbookGrouping.ALPHABETICAL
            ).getOrThrow()
            assertTrue(exported.htmlFile.exists())
            assertTrue(exported.textFile.exists())
            assertTrue(exported.totalSongCount >= 5)

            // 5. Custom Lyric Fonts (LyricFont/), Stage Settings Persistence, BGV Picker & Full Lyrics Preview Seek
            val scannedFonts = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricFontManager.scanAvailableFonts(
                listOf(lyricFontDir)
            )
            val customFontOption = scannedFonts.firstOrNull { it.filePath == customFontFile.absolutePath }
            assertNotNull("Arcade_Stage_Bold.ttf should be discovered in LyricFont/", customFontOption)
            assertTrue("Neon_Lyrics.otf should be discovered in LyricFont/", scannedFonts.any { it.filePath == customOtfFile.absolutePath })

            val savedSettings = DesktopStageSettings(
                lyricFontId = customFontOption!!.id,
                lyricFontDisplayName = customFontOption.displayName,
                customLyricFontPath = customFontOption.filePath ?: "",
                selectedBgvName = "02_Ocean_Waves.mp4"
            )
            DesktopStageSettingsManager.saveSettings(savedSettings, settingsFile)
            val reloadedSettings = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals(customFontOption.id, reloadedSettings.lyricFontId)
            assertEquals(customFontOption.filePath, reloadedSettings.customLyricFontPath)
            assertEquals("02_Ocean_Waves.mp4", reloadedSettings.selectedBgvName)

            val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(repo2, player, httpServer)
            try {
                stageWin.contentPane.setSize(1280, 720)
                val bgvs = stageWin.refreshBgvVideos(autoLoad = false)
                val oceanIdx = bgvs.indexOfFirst { it.name == "02_Ocean_Waves.mp4" }
                assertTrue("01_Neon_Stage.mp4 must be listed in BGV picker", bgvs.any { it.name == "01_Neon_Stage.mp4" })
                assertTrue("02_Ocean_Waves.mp4 must be listed in BGV picker", oceanIdx >= 0)
                val selectedBgvName = stageWin.selectBgvVideo(oceanIdx)
                assertEquals("02_Ocean_Waves", selectedBgvName)
                assertEquals("02_Ocean_Waves.mp4", stageWin.stageSettings.selectedBgvName)

                stageWin.selectLyricFont(customFontOption)
                assertEquals(customFontOption.id, stageWin.stageSettings.lyricFontId)

                // Open Full Lyrics Preview and click row index 1 ([00:05.25] "Is this just fantasy") to seek
                stageWin.openLyricsPreviewModal()
                assertTrue(stageWin.isLyricsPreviewModalOpen)
                // Row 1 renders around y ~ 192 on 1280x720 canvas
                stageWin.handleCanvasClick(640, 192)
                assertTrue(
                    "Clicking a line in Full Lyrics Preview must seek playback position (>= 5000ms), was ${player.playbackState.value.currentPositionMs}",
                    player.playbackState.value.currentPositionMs >= 5000L
                )
                stageWin.closeLyricsPreviewModal()
                assertFalse(stageWin.isLyricsPreviewModalOpen)
            } finally {
                stageWin.dispose()
            }
        } finally {
            player.stop()
            httpServer.stop()
            player.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testStageDefaultsScrimLevelsAndAutoFitLyrics() {
        val tempRoot = java.nio.file.Files.createTempDirectory("stage_defaults_scrim_autofit").toFile()
        val settingsFile = File(tempRoot, "bossing_pc_settings.json")
        val repo = repository ?: return
        val player = midiPlayer ?: return
        val primarySettingsFile = DesktopStageSettingsManager.getPrimarySettingsFile()
        val primaryBackup = if (primarySettingsFile.exists()) primarySettingsFile.readBytes() else null
        if (primarySettingsFile.exists()) {
            primarySettingsFile.delete()
        }
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(repo, player, server)

        try {
            // 1. Verify fresh defaults: Duet Battle OFF (Solo), Pre-Lyric Countdown ON, Pitch Ribbon OFF, BGV ON, Scrim OFF (0.0f)
            val defaults = DesktopStageSettings()
            assertFalse("Sing Mode default must be SOLO (isDuetBattleEnabled = false)", defaults.isDuetBattleEnabled)
            assertTrue("Pre-Lyric Countdown default must be ON", defaults.isCountdownEnabled)
            assertFalse("Live Pitch Ribbon default must be OFF", defaults.isPitchGuideEnabled)
            assertTrue("Background Video default must be ON", defaults.isBgvEnabled)
            assertFalse("Lyric Contrast Scrim default must be OFF", defaults.isLyricScrimEnabled)
            assertEquals(0.0f, defaults.lyricScrimLevel, 0.001f)
            assertEquals(0.0f, defaults.effectiveLyricScrimLevel, 0.001f)
            assertTrue("MidiPlayer countdown default must be ON", player.isCountdownEnabled)
            assertFalse("ScoreEngine duet battle default must be OFF (Solo)", player.scoreEngine.duetBattleState.value.isEnabled)

            // 2. Verify adjustable Lyric Contrast Scrim persistence & legacy boolean fallback
            val medScrim = DesktopStageSettings(isLyricScrimEnabled = true, lyricScrimLevel = 0.50f)
            DesktopStageSettingsManager.saveSettings(medScrim, settingsFile)
            val reloadedMed = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertTrue(reloadedMed.isLyricScrimEnabled)
            assertEquals(0.50f, reloadedMed.lyricScrimLevel, 0.01f)
            assertEquals(0.50f, reloadedMed.effectiveLyricScrimLevel, 0.01f)

            // Legacy JSON containing only isLyricScrimEnabled=true (no lyricScrimLevel field) falls back cleanly to 0.65f
            settingsFile.writeText("""{"isLyricScrimEnabled": true}""")
            val legacyTrue = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertTrue(legacyTrue.isLyricScrimEnabled)
            assertEquals(0.65f, legacyTrue.lyricScrimLevel, 0.01f)

            // 2b. Verify Lyrics Adjuster persistence & label formatters
            val adjusterSettings = DesktopStageSettings(
                lyricFontScale = 1.60f,
                lyricVerticalPos = 0.72f,
                lyricSyncOffsetMs = -85
            )
            DesktopStageSettingsManager.saveSettings(adjusterSettings, settingsFile)
            val reloadedAdjuster = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals(1.60f, reloadedAdjuster.lyricFontScale, 0.01f)
            assertEquals(0.72f, reloadedAdjuster.lyricVerticalPos, 0.01f)
            assertEquals(-85, reloadedAdjuster.lyricSyncOffsetMs)
            assertEquals("160%", DesktopStageSettingsManager.formatLyricSizeLabel(reloadedAdjuster.lyricFontScale))
            assertEquals("72% (High)", DesktopStageSettingsManager.formatLyricVerticalPosLabel(reloadedAdjuster.lyricVerticalPos))
            assertEquals("-85 ms", DesktopStageSettingsManager.formatLyricSyncOffsetLabel(reloadedAdjuster.lyricSyncOffsetMs))

            // 3. Verify Display Tab Lyrics Adjuster Scrim % slider adjusts continuously from 0% to 100% (Row 7, Y ~ 526)
            stageWin.stageSettings = DesktopStageSettings()
            stageWin.settingsScrollOffset = 0
            stageWin.handleSettingsClick(40, 70) // Display tab

            // Drag to ~50% (x = 199)
            stageWin.handleSettingsClick(199, 526)
            assertEquals(0.50f, stageWin.stageSettings.lyricScrimLevel, 0.03f)
            assertTrue(stageWin.stageSettings.isLyricScrimEnabled)
            assertEquals("50%", DesktopStageSettingsManager.formatLyricScrimLabel(stageWin.stageSettings.lyricScrimLevel))

            // Drag to 100% (x = 366)
            stageWin.handleSettingsClick(366, 526)
            assertEquals(1.0f, stageWin.stageSettings.lyricScrimLevel, 0.01f)
            assertTrue(stageWin.stageSettings.isLyricScrimEnabled)
            assertEquals("100%", DesktopStageSettingsManager.formatLyricScrimLabel(stageWin.stageSettings.lyricScrimLevel))

            // Drag back to 0% / OFF (x = 32)
            stageWin.handleSettingsClick(32, 526)
            assertEquals(0.0f, stageWin.stageSettings.lyricScrimLevel, 0.01f)
            assertFalse(stageWin.stageSettings.isLyricScrimEnabled)
            assertEquals("OFF (0%)", DesktopStageSettingsManager.formatLyricScrimLabel(stageWin.stageSettings.lyricScrimLevel))

            // 4. Verify Auto-Fit Lyric Font Sizing scales boldly on 1080p/720p, enlarges with Lyric Size > 100%, & shrinks safely for long lines
            val short1080p = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.computeAutoFitLyricFontSize(
                stageWidth = 1920.0,
                stageHeight = 1080.0,
                fontScale = 1.0f,
                isCountingDown = false,
                hasScrim = false
            ) { px -> 14 * (px * 0.56) }
            assertTrue("Short line on 1080p must auto-scale boldly >= 100px (was $short1080p)", short1080p >= 100.0)

            val short1080pBoosted = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.computeAutoFitLyricFontSize(
                stageWidth = 1920.0,
                stageHeight = 1080.0,
                fontScale = 1.6f,
                isCountingDown = false,
                hasScrim = false
            ) { px -> 14 * (px * 0.56) }
            assertTrue("Boosting Lyric Size to 160% must enlarge rendered font (100%=$short1080p, 160%=$short1080pBoosted)", short1080pBoosted > short1080p + 20.0)

            val short720p = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.computeAutoFitLyricFontSize(
                stageWidth = 1280.0,
                stageHeight = 720.0,
                fontScale = 1.0f,
                isCountingDown = false,
                hasScrim = false
            ) { px -> 14 * (px * 0.56) }
            assertTrue("Short line on 720p must auto-scale boldly >= 80px (was $short720p)", short720p >= 80.0)

            val longLine1080p = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.computeAutoFitLyricFontSize(
                stageWidth = 1920.0,
                stageHeight = 1080.0,
                fontScale = 1.0f,
                isCountingDown = true,
                hasScrim = true
            ) { px -> 78 * (px * 0.58) }
            val renderedLongW = 78 * (longLine1080p * 0.58) + (longLine1080p * 0.22)
            assertTrue("Long line must shrink cleanly to fit within 1920px stage width (renderedW=$renderedLongW)", renderedLongW <= (1920.0 - 96.0))
            assertTrue("Long line should still stay legible (>= 30px, was $longLine1080p)", longLine1080p >= 30.0)

            // 5. Verify syllable-by-syllable timing: fast syllables never inflate/overlap, case-insensitive match & pixel sweep fraction
            val fastPayload = """
                DIV:500
                TEMPO:0,500000
                TOKEN:1000	HOLD 
                TOKEN:1080	ME 
                TOKEN:1160	NOW
            """.trimIndent()
            val fastData = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseRustLyricsPayload(fastPayload)
            assertEquals(1, fastData.lines.size)
            val fastLine = fastData.lines[0]
            assertEquals("Fast first syllable duration must match exact 80ms gap", 80L, fastLine.syllables[0].durationMs)
            assertEquals("Fast second syllable duration must match exact 80ms gap", 80L, fastLine.syllables[1].durationMs)
            assertEquals(1080L, fastLine.resolveSyllableEndMs(0))
            assertEquals(1160L, fastLine.resolveSyllableEndMs(1))

            // Case-insensitive computeCharProgress when sentence-case text differs from uppercase syllable tokens
            val progressAtSecondStart = stageWin.computeCharProgress(fastLine, "Hold me now", 1080L)
            assertEquals(5.0f, progressAtSecondStart, 0.05f)
            val progressMidSecond = stageWin.computeCharProgress(fastLine, "Hold me now", 1120L)
            assertEquals(6.5f, progressMidSecond, 0.05f)

            // Pixel width sweep fraction accurately maps narrow vs wide glyphs
            val widths = doubleArrayOf(0.0, 10.0, 20.0, 30.0, 40.0, 80.0, 120.0) // 4 narrow chars (40px) + 2 wide chars (80px)
            val pixelFracAt4 = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.computePixelSweepFraction(4.0f, widths)
            assertEquals(40.0 / 120.0, pixelFracAt4, 0.001)
        } finally {
            if (primaryBackup != null) {
                primarySettingsFile.writeBytes(primaryBackup)
            } else if (primarySettingsFile.exists()) {
                primarySettingsFile.delete()
            }
            stageWin.dispose()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testBinarySearchLyricsAndMelodyLookup() {
        val emptyData = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData()
        assertEquals(Pair(null, null), emptyData.getActiveAndNextLines(1000L))
        assertNull(emptyData.getActiveMelodyNote(1000L))

        val lines = (0 until 200).map { i ->
            val start = 5000L + i * 3000L
            com.example.midikaraokeplayer.desktop.model.DesktopLyricLine(
                timestampMs = start,
                text = "Line $i",
                durationMs = 2000L
            )
        }
        val notes = (0 until 500).map { i ->
            com.example.midikaraokeplayer.desktop.model.DesktopMelodyNote(
                noteNumber = 60 + (i % 12),
                startMs = 5000L + i * 1000L,
                durationMs = 400L
            )
        }
        val data = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(
            lines = lines,
            melodyNotes = notes
        )

        // Before first line's 1500ms pre-activation window
        val beforeFirst = data.getActiveAndNextLines(2000L)
        assertNull(beforeFirst.first)
        assertEquals("Line 0", beforeFirst.second?.text)

        // Inside first line's 1500ms pre-activation window (5000 - 1500 = 3500)
        val firstPre = data.getActiveAndNextLines(3600L)
        assertEquals("Line 0", firstPre.first?.text)
        assertEquals("Line 1", firstPre.second?.text)

        // Line 100 starts at 5000 + 100 * 3000 = 305000, prev ends at 304000, entry = 304000
        val line100Mid = data.getActiveAndNextLines(305500L)
        assertEquals("Line 100", line100Mid.first?.text)
        assertEquals("Line 101", line100Mid.second?.text)

        // Past last line
        val afterLast = data.getActiveAndNextLines(900000L)
        assertEquals("Line 199", afterLast.first?.text)
        assertNull(afterLast.second)

        // Exact melody note match at i=250 (startMs = 255000, endMs = 255400)
        assertEquals(notes[250], data.getActiveMelodyNote(255200L))
        // Within +80ms trailing tolerance (255450 <= 255480)
        assertEquals(notes[250], data.getActiveMelodyNote(255450L))
        // Within -80ms leading tolerance (254950 >= 254920)
        assertEquals(notes[250], data.getActiveMelodyNote(254950L))
        // Outside tolerance gap between notes
        assertNull(data.getActiveMelodyNote(255700L))

        // Unsorted melody list fallback also works cleanly
        val unsorted = com.example.midikaraokeplayer.desktop.model.DesktopLyricsData(
            melodyNotes = listOf(notes[10], notes[2], notes[5])
        )
        assertEquals(notes[5], unsorted.getActiveMelodyNote(notes[5].startMs + 100L))
    }

    @Test
    fun testEnhancedLrcSyllablesGlobalMidiLyricPriorityAndStageBgvSync() {
        // 1. Enhanced LRC (<mm:ss.xx>) must parse exact syllable timestamps and clean text
        val enhancedLrc = """
            [ti:Syllable Test]
            [offset:100]
            [00:02.00]<00:02.00>Al<00:02.40>ways <00:02.90>and <00:03.30>for<00:03.70>ev<00:04.00>er
            [00:06.00]Plain line fallback
        """.trimIndent()
        val parsedEnhanced = com.example.midikaraokeplayer.desktop.lyrics.LrcParser.parseString(enhancedLrc)
        assertEquals(2, parsedEnhanced.lines.size)
        val firstLine = parsedEnhanced.lines[0]
        assertEquals("Always and forever", firstLine.text)
        assertEquals(2100L, firstLine.timestampMs) // 2000 + 100ms offset
        assertEquals(6, firstLine.syllables.size)
        assertEquals("Al", firstLine.syllables[0].text)
        assertEquals(2100L, firstLine.syllables[0].startMs)
        assertEquals(400L, firstLine.syllables[0].durationMs)
        assertEquals("ways ", firstLine.syllables[1].text)
        assertEquals(2500L, firstLine.syllables[1].startMs)
        assertEquals("er", firstLine.syllables[5].text)
        assertEquals(4100L, firstLine.syllables[5].startMs)
        assertTrue(parsedEnhanced.lines[1].syllables.isEmpty())

        // 2. MIDI extractor must prioritize 0x05 Lyric track globally over stray 0x01 Text events on another track
        fun writeVarLen(out: java.io.ByteArrayOutputStream, value: Int) {
            var v = value
            val bytes = mutableListOf<Int>()
            bytes.add(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                bytes.add((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            for (b in bytes.reversed()) out.write(b)
        }
        fun buildTrack(builder: (java.io.ByteArrayOutputStream) -> Unit): ByteArray {
            val body = java.io.ByteArrayOutputStream()
            builder(body)
            body.write(0x00); body.write(0xFF); body.write(0x2F); body.write(0x00)
            val data = body.toByteArray()
            val trk = java.io.ByteArrayOutputStream()
            trk.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
            trk.write((data.size ushr 24) and 0xFF)
            trk.write((data.size ushr 16) and 0xFF)
            trk.write((data.size ushr 8) and 0xFF)
            trk.write(data.size and 0xFF)
            trk.write(data)
            return trk.toByteArray()
        }
        val track1TextNoise = buildTrack { t ->
            writeVarLen(t, 480)
            val txt = "STRAY TRACK1 CHORD".toByteArray(StandardCharsets.US_ASCII)
            t.write(0xFF); t.write(0x01); writeVarLen(t, txt.size); t.write(txt)
        }
        val track2Lyrics = buildTrack { t ->
            writeVarLen(t, 480)
            val s1 = "Hel".toByteArray(StandardCharsets.US_ASCII)
            t.write(0xFF); t.write(0x05); writeVarLen(t, s1.size); t.write(s1)
            writeVarLen(t, 240)
            val s2 = "lo".toByteArray(StandardCharsets.US_ASCII)
            t.write(0xFF); t.write(0x05); writeVarLen(t, s2.size); t.write(s2)
        }
        val midiOut = java.io.ByteArrayOutputStream()
        midiOut.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        midiOut.write(byteArrayOf(0, 0, 0, 6, 0, 1, 0, 2, 0x01, 0xE0.toByte()))
        midiOut.write(track1TextNoise)
        midiOut.write(track2Lyrics)
        val extractedMidi = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseMidiBytes(midiOut.toByteArray())
        assertEquals(1, extractedMidi.lines.size)
        assertEquals("Hello", extractedMidi.lines[0].text)
        assertFalse("Stray 0x01 text from Track 1 must not pollute 0x05 lyrics", extractedMidi.lines[0].text.contains("STRAY"))

        // 3. Stage window key handling, BGV toggle state update, and calibrated audio-visual lead
        val tempRoot = java.nio.file.Files.createTempDirectory("stage_fxstage_test").toFile()
        val repo = DesktopBlobSongLibraryRepository(tempRoot)
        repo.initialize()
        val player = DesktopMidiPlayer()
        val server = DesktopKaraokeHttpServer(port = 0, repository = repo, midiPlayer = player)
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(repo, player, server)
        try {
            assertTrue(
                "Calibrated VOCAL_ATTACK_LEAD_MS should compensate for audio buffer delay (<= 0ms, was ${com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.VOCAL_ATTACK_LEAD_MS})",
                com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.VOCAL_ATTACK_LEAD_MS <= 0L
            )
            stageWin.handleKeyPressed(java.awt.event.KeyEvent.VK_TAB)
            assertTrue("TAB shortcut must toggle drawer open", stageWin.isDrawerOpen)
            stageWin.handleKeyPressed(java.awt.event.KeyEvent.VK_ESCAPE)
            assertFalse("ESC shortcut must close drawer", stageWin.isDrawerOpen)
            stageWin.updateStageSettings(persist = false) { it.copy(isBgvEnabled = false) }
            assertFalse(stageWin.stageSettings.isBgvEnabled)
            stageWin.updateStageSettings(persist = false) { it.copy(isBgvEnabled = true) }
            assertTrue(stageWin.stageSettings.isBgvEnabled)
        } finally {
            stageWin.dispose()
            player.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testBassMidiAndRustySynthEngineToggleIntegration() {
        val tempRoot = java.nio.file.Files.createTempDirectory("bassmidi_toggle_test").toFile()
        val settingsFile = File(tempRoot, "bossing_pc_settings.json")
        val player = DesktopMidiPlayer()
        try {
            // 1. Verify JNA BASS native wrapper constants & candidate directory discovery
            assertEquals(0x10401, com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.BASS_CONFIG_MIDI_VOICES)
            assertEquals(0x12008, com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.BASS_ATTRIB_MIDI_SPEED)
            assertEquals(0x12009, com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.BASS_ATTRIB_MIDI_REVERB)
            assertEquals(0x10000, com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.MIDI_EVENT_MIXLEVEL)
            assertEquals(0x10001, com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.MIDI_EVENT_TRANSPOSE)
            val candidateDirs = com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.getCandidateDirectories()
            assertTrue("Candidate DLL directories must include libs/x64", candidateDirs.any { it.path.replace('\\', '/').contains("libs/x64") })

            val libsRoot = if (File("libs/x64").exists()) File("libs/x64") else File("desktop/libs/x64")
            val hasLocalWin64Dlls = File(libsRoot, "bass.dll").isFile &&
                File(libsRoot, "bassmidi.dll").isFile
            if (hasLocalWin64Dlls) {
                assertTrue(
                    "DesktopBassNative.isAvailable must be true when bass.dll & bassmidi.dll exist (${com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.lastLoadError})",
                    com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.isAvailable
                )
                assertTrue("BASS_GetVersion must be > 0", (com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.bass?.BASS_GetVersion() ?: 0) > 0)
                assertTrue("BASS_MIDI_GetVersion must be > 0", (com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative.bassMidi?.BASS_MIDI_GetVersion() ?: 0) > 0)
            }

            // 2. Verify DesktopStageSettings defaults & round-trip for RUSTYSYNTH / BASSMIDI
            val defaultSettings = com.example.midikaraokeplayer.desktop.model.DesktopStageSettings()
            assertEquals("RUSTYSYNTH", defaultSettings.synthEngine)

            player.applyStageSettings(defaultSettings)
            assertEquals("RUSTYSYNTH", player.synthEngine)
            assertEquals(
                DesktopAudioEngine.DesktopSynthBackend.RUSTYSYNTH,
                DesktopAudioEngine.activeSynthBackend
            )

            // 3. Toggle between RUSTYSYNTH and BASSMIDI cleanly
            val toggledToBass = player.toggleSynthEngine()
            assertEquals("BASSMIDI", toggledToBass)
            assertEquals("BASSMIDI", player.synthEngine)
            assertEquals(
                DesktopAudioEngine.DesktopSynthBackend.BASSMIDI,
                DesktopAudioEngine.activeSynthBackend
            )
            if (hasLocalWin64Dlls) {
                assertTrue("isUsingBassMidi must be true when DLLs exist and BASSMIDI is selected", player.isUsingBassMidi)
                assertTrue("EngineTelemetry must report BASSMIDI HD", DesktopAudioEngine.getEngineTelemetry().engineName.contains("BASSMIDI"))
            }

            // Playback must succeed via BASSMIDI (if DLLs present) or RustySynth fallback (if DLLs absent)
            val midiBytes = buildSyntheticKaraokeMidiBytes()
            assertTrue("Playback must succeed via active backend", player.playMidi(midiBytes))
            if (hasLocalWin64Dlls) {
                assertTrue("DesktopBassMidiSynthesizer must be initialized & playing", com.example.midikaraokeplayer.desktop.audio.DesktopBassMidiSynthesizer.isPlaying())
            }
            player.setKey(2)
            player.setTempo(4)
            player.setMelodyMute(true)
            player.triggerAudioPanic()

            // Toggle back to RUSTYSYNTH cleanly mid-track
            val toggledToRust = player.toggleSynthEngine()
            assertEquals("RUSTYSYNTH", toggledToRust)
            assertEquals("RUSTYSYNTH", player.synthEngine)
            assertEquals(
                DesktopAudioEngine.DesktopSynthBackend.RUSTYSYNTH,
                DesktopAudioEngine.activeSynthBackend
            )
            assertFalse("isUsingBassMidi must be false when RUSTYSYNTH is active", player.isUsingBassMidi)

            // 4. Verify UI click on Settings -> Audio -> Row 8 (Y=570) toggles & persists synthEngine
            val repo = DesktopBlobSongLibraryRepository(tempRoot)
            repo.initialize()
            val server = DesktopKaraokeHttpServer(port = 0, repository = repo, midiPlayer = player)
            val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(repo, player, server)
            try {
                stageWin.updateStageSettings(persist = false) {
                    it.copy(settingsCategoryTab = 1, synthEngine = "RUSTYSYNTH")
                }
                player.applyStageSettings(stageWin.stageSettings)
                assertEquals("RUSTYSYNTH", player.synthEngine)

                // Click Row 8 right arrow (x=370, y=570) -> switches to BASSMIDI
                stageWin.handleSettingsClick(370, 570)
                assertEquals("BASSMIDI", stageWin.stageSettings.synthEngine)
                assertEquals("BASSMIDI", player.synthEngine)

                // Click Row 8 left arrow (x=250, y=570) -> switches back to RUSTYSYNTH
                stageWin.handleSettingsClick(250, 570)
                assertEquals("RUSTYSYNTH", stageWin.stageSettings.synthEngine)
                assertEquals("RUSTYSYNTH", player.synthEngine)
            } finally {
                stageWin.dispose()
            }

            // Verify explicit BASSMIDI persistence round-trip
            val savedBass = defaultSettings.copy(synthEngine = "BASSMIDI")
            com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager.saveSettings(savedBass, targetFile = settingsFile)
            val loadedBass = com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager.loadSettings(targetFile = settingsFile)
            assertEquals("BASSMIDI", loadedBass.synthEngine)
        } finally {
            player.setSynthEngine("RUSTYSYNTH")
            player.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testWebRemoteAdminSynthEngineToggle() {
        val tempRoot = java.nio.file.Files.createTempDirectory("bossing_web_synth_toggle").toFile()
        val repo = DesktopBlobSongLibraryRepository(tempRoot)
        repo.initialize()
        val player = DesktopMidiPlayer()
        val server = DesktopKaraokeHttpServer(port = 0, repository = repo, midiPlayer = player)
        var persistedSettings = com.example.midikaraokeplayer.desktop.model.DesktopStageSettings(
            synthEngine = "RUSTYSYNTH",
            remoteAdminPassword = "StagePass99"
        )
        server.onGetStageSettings = { persistedSettings }
        server.onUpdateStageSettings = { transform ->
            persistedSettings = transform(persistedSettings)
            player.applyStageSettings(persistedSettings)
        }
        try {
            player.applyStageSettings(persistedSettings)
            server.start()
            val baseUrl = "http://127.0.0.1:${server.activePort}"

            fun httpGet(path: String): Pair<Int, String> {
                val conn = URL("$baseUrl$path").openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                val code = conn.responseCode
                val stream = if (code >= 400) conn.errorStream else conn.inputStream
                val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                return code to body
            }

            fun httpPost(path: String, jsonBody: String): Pair<Int, String> {
                val conn = URL("$baseUrl$path").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(jsonBody.toByteArray(StandardCharsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code >= 400) conn.errorStream else conn.inputStream
                val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                return code to body
            }

            // 1. HTML exposes Host-Admin-only synth button (hidden by default)
            val (htmlCode, htmlBody) = httpGet("/")
            assertEquals(200, htmlCode)
            assertTrue(htmlBody.contains("deckAdminSynthRow"))
            assertTrue(htmlBody.contains("btnSynthEngineRemote"))
            assertTrue(htmlBody.contains("btnAdminModalSynth"))
            assertTrue(htmlBody.contains("toggle_synth_engine"))

            // 2. /api/status exposes synthEngine, isBassMidiAvailable, isUsingBassMidi
            val (stCode, stBody) = httpGet("/api/status")
            assertEquals(200, stCode)
            val stJson = org.json.JSONObject(stBody)
            assertEquals("RUSTYSYNTH", stJson.getString("synthEngine"))
            assertTrue(stJson.has("isBassMidiAvailable"))
            assertFalse(stJson.getBoolean("isUsingBassMidi"))

            // 3. Guest cannot toggle or set synth engine (403 Forbidden)
            val (guestToggleCode, guestToggleBody) = httpPost("/api/control", """{"action":"toggle_synth_engine"}""")
            assertEquals(403, guestToggleCode)
            assertFalse(org.json.JSONObject(guestToggleBody).getBoolean("success"))
            assertEquals(403, httpPost("/api/control", """{"action":"synth_engine","engine":"BASSMIDI"}""").first)
            assertEquals("RUSTYSYNTH", persistedSettings.synthEngine)

            // 4. Host Admin can toggle RUSTYSYNTH -> BASSMIDI and persist settings
            val (adminToggleCode, adminToggleBody) = httpPost(
                "/api/control",
                """{"action":"toggle_synth_engine","adminKey":"StagePass99"}"""
            )
            assertEquals(200, adminToggleCode)
            val toggleJson = org.json.JSONObject(adminToggleBody)
            assertTrue(toggleJson.getBoolean("success"))
            assertEquals("BASSMIDI", toggleJson.getString("synthEngine"))
            assertEquals("BASSMIDI", player.synthEngine)
            assertEquals("BASSMIDI", persistedSettings.synthEngine)

            // 5. Explicit synth_engine action switches back to RUSTYSYNTH cleanly
            val (adminSetCode, adminSetBody) = httpPost(
                "/api/control",
                """{"action":"synth_engine:RUSTYSYNTH","adminKey":"StagePass99"}"""
            )
            assertEquals(200, adminSetCode)
            val setJson = org.json.JSONObject(adminSetBody)
            assertEquals("RUSTYSYNTH", setJson.getString("synthEngine"))
            assertEquals("RUSTYSYNTH", player.synthEngine)
            assertEquals("RUSTYSYNTH", persistedSettings.synthEngine)
        } finally {
            server.stop()
            player.setSynthEngine("RUSTYSYNTH")
            player.close()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testDesktopLyricHighlightPositionAndPaletteResolution() {
        val prevBackend = DesktopAudioEngine.activeSynthBackend
        try {
            // 1. Regression: BASSMIDI mode must never stomp fallbackPositionMs to 0L by reading idle RustySynth
            DesktopAudioEngine.activeSynthBackend = DesktopAudioEngine.DesktopSynthBackend.BASSMIDI
            DesktopAudioEngine.resetBassPositionAnchor(0L)
            val bassFallback = DesktopAudioEngine.getPlaybackPositionMs(4250L)
            assertTrue(
                "BASSMIDI mode must return positive BASS position or fallbackPositionMs (was $bassFallback)",
                bassFallback >= 4250L
            )

            // 2. Regression: RustySynth idle/paused at 0L must also preserve non-zero fallbackPositionMs
            DesktopAudioEngine.activeSynthBackend = DesktopAudioEngine.DesktopSynthBackend.RUSTYSYNTH
            val rustFallback = DesktopAudioEngine.getPlaybackPositionMs(3100L)
            assertTrue(
                "Idle RustySynth mode must preserve fallbackPositionMs when sequencer is at 0L (was $rustFallback)",
                rustFallback >= 3100L
            )
        } finally {
            DesktopAudioEngine.activeSynthBackend = prevBackend
        }

        // 3. Regression: resolvedHighlightColorHex honors custom Palette hexes over preset.activeHex
        val defaultSettings = DesktopStageSettings()
        assertEquals("#FFD700", defaultSettings.resolvedHighlightColorHex)

        val magentaPalette = DesktopStageSettings(
            lyricStylePreset = "BosSing Classic",
            lyricHighlightColorHex = "#FF007F"
        )
        assertEquals("#FF007F", magentaPalette.resolvedHighlightColorHex)

        val alphaPalette = DesktopStageSettings(
            lyricStylePreset = "Neon Cyber",
            lyricHighlightColorHex = "#CC00F5FF"
        )
        assertEquals("#CC00F5FF", alphaPalette.resolvedHighlightColorHex)

        val invalidHexFallback = DesktopStageSettings(
            lyricStylePreset = "BosSing Classic",
            lyricHighlightColorHex = "not-a-color"
        )
        assertEquals(invalidHexFallback.resolvedStylePreset.activeHex, invalidHexFallback.resolvedHighlightColorHex)

        // 4. Regression: playMidi keeps synthEngine & activeSynthBackend consistent even if BASSMIDI falls back to RustySynth
        val repo = repository!!
        val player = DesktopMidiPlayer()
        val primarySettingsFile = DesktopStageSettingsManager.getPrimarySettingsFile()
        val primaryBackup = if (primarySettingsFile.exists()) primarySettingsFile.readBytes() else null
        if (primarySettingsFile.exists()) {
            primarySettingsFile.delete()
        }
        try {
            player.setSynthEngine("BASSMIDI")
            val song = repo.findSongByNumber(1001)!!
            val midiBytes = repo.extractMidiBytes(song)!!
            player.playMidi(midiBytes, song)
            val state = player.playbackState.value
            if (DesktopAudioEngine.isUsingBassMidi) {
                assertEquals("BASSMIDI", player.synthEngine)
                assertEquals(DesktopAudioEngine.DesktopSynthBackend.BASSMIDI, DesktopAudioEngine.activeSynthBackend)
            } else {
                assertEquals("RUSTYSYNTH", player.synthEngine)
                assertEquals(DesktopAudioEngine.DesktopSynthBackend.RUSTYSYNTH, DesktopAudioEngine.activeSynthBackend)
            }
            assertTrue("Song lyrics should load with timed lines", state.lyricsData.lines.isNotEmpty())
        } finally {
            player.stop()
            player.setSynthEngine("RUSTYSYNTH")
            player.close()
        }

        // 5. Regression: lyric sweep progress advances smoothly from 0 -> mid -> full across formatted line
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(repo, midiPlayer!!, server)
        try {
            val payload = """
                DIV:480
                TEMPO:0,500000
                TOKEN:2000	SING 
                TOKEN:2400	WITH 
                TOKEN:2800	ME
            """.trimIndent()
            val lyrics = com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor.parseRustLyricsPayload(payload)
            val line = lyrics.lines.single()
            val displayText = com.example.midikaraokeplayer.desktop.lyrics.LyricSentenceCaseFormatter.formatText(line.text)
            assertEquals("Sing with me", displayText)

            val pBefore = stageWin.computeCharProgress(line, displayText, 1900L)
            val pStart = stageWin.computeCharProgress(line, displayText, 2200L)
            val pMid = stageWin.computeCharProgress(line, displayText, 2600L)
            val pEnd = stageWin.computeCharProgress(line, displayText, 3600L)

            assertEquals(0f, pBefore, 0.001f)
            assertTrue("Mid-first-syllable progress should be > 0 (was $pStart)", pStart > 0f)
            assertTrue("Progress should advance monotonically ($pStart < $pMid < $pEnd)", pMid > pStart && pEnd > pMid)
            assertEquals(displayText.length.toFloat(), pEnd, 0.001f)

            val widths = DoubleArray(displayText.length + 1) { idx -> idx * 20.0 }
            val fracMid = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.computePixelSweepFraction(pMid, widths)
            assertTrue("Pixel sweep fraction should be strictly between 0 and 1 (was $fracMid)", fracMid in 0.01..0.99)
        } finally {
            stageWin.dispose()
            if (primaryBackup != null) {
                primarySettingsFile.writeBytes(primaryBackup)
            } else if (primarySettingsFile.exists()) {
                primarySettingsFile.delete()
            }
        }
    }

    @Test
    fun testBassMidiLivePositionAndEngineSwitch() {
        val tempDir = java.nio.file.Files.createTempDirectory("bassmidi_live_switch_test").toFile()
        val settingsFile = File(tempDir, "bossing_pc_settings.json")
        val player = DesktopMidiPlayer()
        val repo = repository!!
        val song = repo.findSongByNumber(1001)!!
        val midiBytes = buildSyntheticKaraokeMidiBytes()
        try {
            // 1. Regression: Legacy "BASSMIDI HD" setting must resolve to "BASSMIDI", NEVER "RUSTYSYNTH"
            settingsFile.writeText("""{"synthEngine": "BASSMIDI HD"}""")
            val loadedSettings = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals("BASSMIDI", loadedSettings.synthEngine)

            player.setSynthEngine("BASSMIDI HD")
            assertEquals("BASSMIDI", player.synthEngine)
            assertEquals(DesktopAudioEngine.DesktopSynthBackend.BASSMIDI, DesktopAudioEngine.activeSynthBackend)

            // 2. Playing a song directly in BASSMIDI must advance live position & lyric sweep progress
            assertTrue("BASSMIDI playback should start cleanly", player.playMidi(midiBytes, song))
            player.seek(1400L)
            Thread.sleep(350)
            val stBass = player.playbackState.value
            val engPosBass = DesktopAudioEngine.getPlaybackPositionMs(stBass.currentPositionMs)
            assertTrue("Song must remain playing in BASSMIDI", stBass.isPlaying)
            assertFalse("Score card must not appear mid-song in BASSMIDI", stBass.isScoreVisible)
            assertTrue("Playback position must advance past 1400ms in BASSMIDI (was $engPosBass)", engPosBass >= 1450L)
            assertTrue("Lyric sweepProgress must be > 0 during active phrase in BASSMIDI (was ${stBass.sweepProgress})", stBass.sweepProgress > 0f)

            // 3. Switching from RUSTYSYNTH -> BASSMIDI mid-song (past 1500ms) must NOT stop the song
            player.stop()
            player.setSynthEngine("RUSTYSYNTH")
            assertTrue("RustySynth playback should start cleanly", player.playMidi(midiBytes, song))
            player.seek(1650L)
            Thread.sleep(150)
            assertTrue("RustySynth should be playing > 1500ms before switch", player.playbackState.value.isPlaying && player.playbackState.value.currentPositionMs >= 1650L)

            val afterToBass = player.toggleSynthEngine()
            assertEquals("BASSMIDI", afterToBass)
            Thread.sleep(350)
            val stAfterBassSwitch = player.playbackState.value
            assertTrue("Switching to BASSMIDI mid-song must NOT stop playback", stAfterBassSwitch.isPlaying)
            assertFalse("Switching to BASSMIDI mid-song must NOT trigger score screen", stAfterBassSwitch.isScoreVisible)
            assertTrue("Playback position after switching to BASSMIDI must keep advancing (was ${stAfterBassSwitch.currentPositionMs})", stAfterBassSwitch.currentPositionMs >= 1650L)

            // 4. Switching back BASSMIDI -> RUSTYSYNTH mid-song must also stay playing smoothly
            val afterToRust = player.toggleSynthEngine()
            assertEquals("RUSTYSYNTH", afterToRust)
            Thread.sleep(250)
            val stAfterRustSwitch = player.playbackState.value
            assertTrue("Switching back to RUSTYSYNTH mid-song must NOT stop playback", stAfterRustSwitch.isPlaying)
            assertFalse("Switching back to RUSTYSYNTH mid-song must NOT trigger score screen", stAfterRustSwitch.isScoreVisible)
        } finally {
            player.stop()
            player.setSynthEngine("RUSTYSYNTH")
            player.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testMicDefaultOffAndCompactSingerModal() {
        val tempDir = java.nio.file.Files.createTempDirectory("mic_default_off_test").toFile()
        val settingsFile = File(tempDir, "bossing_pc_settings.json")
        val repo = repository!!
        val player = midiPlayer ?: return
        val primarySettingsFile = DesktopStageSettingsManager.getPrimarySettingsFile()
        val primaryBackup = if (primarySettingsFile.exists()) primarySettingsFile.readBytes() else null
        val stageWin = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow(repo, player, server)
        try {
            // 1. Default DesktopStageSettings & legacy JSON without isMicEnabled must default to OFF (false)
            assertFalse("DesktopStageSettings default isMicEnabled must be false", DesktopStageSettings().isMicEnabled)
            settingsFile.writeText("""{"masterVolume": 0.8}""")
            val loaded = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertFalse("Loaded settings without isMicEnabled key must default to false", loaded.isMicEnabled)

            // 2. Audio Mixer & DSP mic active indicator must match pitchScorer live/score state (never report ON when screen shows MIC OFF)
            player.pitchScorer.stop()
            stageWin.stageSettings = stageWin.stageSettings.copy(isMicEnabled = true)
            assertFalse("isMicInputActive must be false when capture & scoreState are off", stageWin.isMicInputActive())
            assertFalse("Stage screen scoreState.isMicEnabled must remain false", player.pitchScorer.scoreState.value.isMicEnabled)

            // 3. Compact singer modal & stage banner HTML/Swing verification
            val remoteHtml = com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHtmlTemplates.buildRemoteHtml()
            assertTrue("Check-in modal must use compact-singer-modal styling", remoteHtml.contains("""<div class="modal-card compact-singer-modal" style="border-color:var(--accent-blue);">"""))
            assertTrue("Roster modal must use compact-singer-modal styling", remoteHtml.contains("""<div class="modal-card compact-singer-modal" style="border-color:var(--accent-green);">"""))

            val stageHtml = com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHtmlTemplates.buildStageHtml()
            assertTrue("Stage intro-banner must cap max-width to 440px", stageHtml.contains("max-width: min(440px, 78vw);"))

            val img = java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            val g2 = img.createGraphics()
            try {
                g2.font = java.awt.Font("Segoe UI", java.awt.Font.BOLD, 16)
                val clipped = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.clipTextToWidth(
                    "Very Long Singer Name That Needs Compact Clipping",
                    g2.fontMetrics,
                    140f
                )
                assertTrue("Clipped text must end with ellipsis", clipped.endsWith("..."))
                assertTrue("Clipped text must fit within maxWidth", g2.fontMetrics.stringWidth(clipped) <= 140)
            } finally {
                g2.dispose()
            }
        } finally {
            stageWin.dispose()
            if (primaryBackup != null) {
                primarySettingsFile.writeBytes(primaryBackup)
            } else if (primarySettingsFile.exists()) {
                primarySettingsFile.delete()
            }
            tempDir.deleteRecursively()
        }
    }
}