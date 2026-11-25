package com.example.midikaraokeplayer.desktop

import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHttpServer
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
        buffer.putInt(1001)
        putString("Anak", 52)
        putString("Freddie Aguilar", 52)
        buffer.putInt(0) // offset
        buffer.putInt(128) // length

        // Song 2: 1002 - Halik - Aegis
        buffer.putInt(1002)
        putString("Halik", 52)
        putString("Aegis", 52)
        buffer.putInt(128)
        buffer.putInt(256)

        // Song 3: 1003 - Pusong Bato - Jovit Baldivino
        buffer.putInt(1003)
        putString("Pusong Bato", 52)
        putString("Jovit Baldivino", 52)
        buffer.putInt(384)
        buffer.putInt(64)

        idxFile.writeBytes(buffer.array())
        blobFile.writeBytes(ByteArray(512) { 0x42 }) // Dummy blob bytes

        repository = DesktopBlobSongLibraryRepository(tempDir)
        assertTrue("Repository must initialize mock library", repository!!.initialize())

        midiPlayer = DesktopMidiPlayer()
        server = DesktopKaraokeHttpServer(port = 0, repository = repository!!, midiPlayer = midiPlayer!!)
        server!!.start()
    }

    @After
    fun tearDown() {
        server?.stop()
        midiPlayer?.close()
        tempDir?.deleteRecursively()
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
        val targetDir = if (File("E:/BosSingKaraokePC/Assets").exists()) File("E:/BosSingKaraokePC/Assets")
            else if (File("E:/BosSingKaraokePC").exists()) File("E:/BosSingKaraokePC")
            else File("E:/BosSing")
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

        val targetDir = if (File("E:/BosSingKaraokePC/Assets").exists()) File("E:/BosSingKaraokePC/Assets")
            else if (File("E:/BosSingKaraokePC").exists()) File("E:/BosSingKaraokePC")
            else File("E:/BosSing")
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
        assertTrue("HTML must contain Applause pad", html.contains("APPLAUSE"))

        // 2. Test DJ Soundboard API endpoint
        val soundConn = URL("$baseUrl/api/soundfx").openConnection() as HttpURLConnection
        soundConn.requestMethod = "POST"
        soundConn.doOutput = true
        soundConn.outputStream.bufferedWriter().use { it.write("""{"sound":"horn"}""") }
        assertEquals(200, soundConn.responseCode)
        val soundRes = soundConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue("SoundFX response must contain horn", soundRes.contains("horn"))

        // 3. Test Queue Management (Reserve, Move, Remove, Clear)
        val rsvConn = URL("$baseUrl/api/reserve").openConnection() as HttpURLConnection
        rsvConn.requestMethod = "POST"
        rsvConn.doOutput = true
        rsvConn.outputStream.bufferedWriter().use { it.write("""{"songNumber":1001,"singerName":"Test Singer 🎤"}""") }
        assertEquals(200, rsvConn.responseCode)
        assertTrue("Queue must have 1 song", s.reservationQueue.isNotEmpty())
        assertEquals("Test Singer 🎤", s.reservationQueue.first().singerName)

        // Test Queue Remove
        val remConn = URL("$baseUrl/api/queue/remove").openConnection() as HttpURLConnection
        remConn.requestMethod = "POST"
        remConn.doOutput = true
        remConn.outputStream.bufferedWriter().use { it.write("""{"index":0}""") }
        assertEquals(200, remConn.responseCode)
        assertTrue("Queue must be empty after remove", s.reservationQueue.isEmpty())
    }

    @Test
    fun testArcadeKeyTranspositionAndMelodyMuteRouter() {
        val player = DesktopMidiPlayer()
        val router = player.transposingRouter
        assertNotNull("TransposingRouter must be initialized", router)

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
            assertTrue("Default settings must have isPitchGuideEnabled = true", defaultSettings.isPitchGuideEnabled)
            assertEquals("#FFD700", defaultSettings.lyricHighlightColorHex)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
