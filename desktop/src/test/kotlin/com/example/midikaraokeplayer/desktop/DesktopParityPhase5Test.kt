package com.example.midikaraokeplayer.desktop

import com.example.midikaraokeplayer.desktop.audio.DesktopAudioEngine
import com.example.midikaraokeplayer.desktop.audio.DesktopBassMidiSynthesizer
import com.example.midikaraokeplayer.desktop.audio.DesktopButtonVoiceManager
import com.example.midikaraokeplayer.desktop.audio.DesktopMicFxEngine
import com.example.midikaraokeplayer.desktop.audio.DesktopPerformanceRecorder
import com.example.midikaraokeplayer.desktop.audio.DesktopVocalEqPreset
import com.example.midikaraokeplayer.desktop.audio.DesktopVocalPreset
import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge
import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHttpServer
import com.example.midikaraokeplayer.desktop.ui.DesktopStageAudioExtrasDrawer
import com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class DesktopParityPhase5Test {

    @Test
    fun testParityPhase5MicFxVoiceSfxAndRecorder() {
        // 1. Mic FX Echo / Gate / Preset DSP Verification
        val sampleRate = DesktopMicFxEngine.DEFAULT_SAMPLE_RATE
        val fxEngine = DesktopMicFxEngine(sampleRate = sampleRate)
        val inputTone = ShortArray(4096) { idx ->
            (sin(2.0 * PI * 440.0 * idx / sampleRate) * 14000.0).toInt().toShort()
        }
        val silenceTail = ShortArray(12000)

        for (preset in DesktopVocalPreset.entries) {
            fxEngine.resetDspState()
            fxEngine.micVolume = 1.25f
            fxEngine.echoLevel = 0.75f
            fxEngine.isNoiseGateEnabled = true
            fxEngine.noiseGateThreshold = 0.015f
            fxEngine.isTonePresenceEnabled = true
            fxEngine.setVocalPreset(preset, applyDefaultEcho = false)

            val outTone = ShortArray(inputTone.size)
            val toneRes = fxEngine.processPcmBuffer(inputTone, outTone)
            assertTrue("Peak level must be finite for ${preset.name}", toneRes.peakLevel.isFinite())
            assertTrue("Gate gain must be finite for ${preset.name}", toneRes.lastGateGain.isFinite())
            assertTrue("Prev sample must be finite for ${preset.name}", toneRes.lastPrevSample.isFinite())
            assertTrue("Output must contain signal for ${preset.name}", outTone.any { it != 0.toShort() })
            assertTrue(
                "All samples must fit cleanly within 16-bit PCM range for ${preset.name}",
                outTone.all { it.toInt() in Short.MIN_VALUE..Short.MAX_VALUE }
            )

            val outTail = ShortArray(silenceTail.size)
            fxEngine.processPcmBuffer(silenceTail, outTail)
            val tailEnergy = outTail.count { abs(it.toInt()) > 40 }
            if (preset == DesktopVocalPreset.DRY) {
                assertEquals("DRY preset should produce zero echo tail", 0, tailEnergy)
            } else {
                assertTrue("${preset.name} preset should produce audible echo tail", tailEnergy > 100)
            }
        }

        // Verify Noise Gate attenuates sub-threshold hum cleanly
        val delayBuf = FloatArray(4096)
        val quietHum = ShortArray(2048) { idx -> if (idx % 2 == 0) 25 else -25 }
        val gatedOut = ShortArray(quietHum.size)
        val gateRes = DesktopMicFxEngine.processEnhancedDsp(
            input = quietHum,
            output = gatedOut,
            length = quietHum.size,
            delayBuffer = delayBuf,
            writeIndex = 0,
            delaySamples = 0,
            gain = 1.0f,
            echoLevel = 0.0f,
            isNoiseGateEnabled = true,
            noiseGateThreshold = 0.05f,
            initialGateGain = 0.0f
        )
        assertTrue(gateRes.lastGateGain <= 0.01f)
        assertTrue("Noise gate must attenuate quiet sub-threshold samples", gatedOut.all { abs(it.toInt()) <= 1 })

        // Verify non-blocking capture copy path
        fxEngine.setMonitorEnabled(false)
        val processedCopy = fxEngine.submitCapturedPcm(inputTone, inputTone.size, returnProcessedCopy = true)
        assertNotNull(processedCopy)
        assertEquals(inputTone.size, processedCopy!!.size)

        // 2. DesktopStageSettings Persistence for Mic FX & Keypad Voice SFX
        val tempRoot = Files.createTempDirectory("bossing_phase5_test").toFile()
        val recordingsDir = File(tempRoot, "Recordings").apply { mkdirs() }
        val settingsFile = File(tempRoot, "stage_settings.json")
        val idxFile = File(tempRoot, "songs.idx")
        val blobFile = File(tempRoot, "songs.blob")

        var repo: DesktopBlobSongLibraryRepository? = null
        var player: DesktopMidiPlayer? = null
        var httpServer: DesktopKaraokeHttpServer? = null

        try {
            val savedSettings = DesktopStageSettings(
                isMicMonitorEnabled = true,
                micVolume = 1.35f,
                echoLevel = 0.62f,
                isNoiseGateEnabled = false,
                noiseGateThreshold = 0.03f,
                vocalPreset = DesktopVocalPreset.CONCERT.name,
                isKeypadVoiceEnabled = false,
                remoteAdminPassword = "Phase5Admin"
            )
            DesktopStageSettingsManager.saveSettings(savedSettings, settingsFile)
            val reloaded = DesktopStageSettingsManager.loadSettings(settingsFile)

            assertTrue(reloaded.isMicMonitorEnabled)
            assertEquals(1.35f, reloaded.micVolume, 0.001f)
            assertEquals(0.62f, reloaded.echoLevel, 0.001f)
            assertFalse(reloaded.isNoiseGateEnabled)
            assertEquals(0.03f, reloaded.noiseGateThreshold, 0.001f)
            assertEquals(DesktopVocalPreset.CONCERT.name, reloaded.vocalPreset)
            assertEquals(DesktopVocalPreset.CONCERT, reloaded.resolvedVocalPreset)
            assertFalse(reloaded.isKeypadVoiceEnabled)

            // 3. Button Voice Manager Validation
            val voiceManager = DesktopButtonVoiceManager { tempRoot }
            try {
                assertEquals(listOf("n5.wav", "n5.mp3"), DesktopButtonVoiceManager.getDigitFileNames('5'))
                voiceManager.isEnabled = false
                assertFalse("Disabled voice manager must not play digits", voiceManager.playDigit('5'))
                voiceManager.isEnabled = true
                assertFalse("Invalid character must be ignored", voiceManager.playDigit('A'))
            } finally {
                voiceManager.close()
            }

            // 4. DesktopPerformanceRecorder WAV Header, Payload & Cleanup
            val recorder = DesktopPerformanceRecorder { recordingsDir }
            try {
                val recFile = recorder.startRecording("My Way Demo")
                assertNotNull("startRecording must create output .wav file", recFile)
                assertTrue(recorder.isRecording.get())
                assertTrue("Filename must include song title", recFile!!.name.contains("My_Way_Demo"))
                assertTrue("Filename must end with .wav", recFile.name.endsWith(".wav"))

                val recPcm = ShortArray(4410) { idx ->
                    (sin(2.0 * PI * 330.0 * idx / 44100.0) * 10000.0).toInt().toShort()
                }
                recorder.writePcmData(recPcm, recPcm.size)
                val finalized = recorder.stopRecording()
                assertNotNull(finalized)
                assertFalse(recorder.isRecording.get())

                val wavBytes = finalized!!.readBytes()
                val expectedDataSize = recPcm.size * 2
                assertEquals(44 + expectedDataSize, wavBytes.size)
                assertEquals("RIFF", String(wavBytes, 0, 4, StandardCharsets.US_ASCII))
                assertEquals("WAVE", String(wavBytes, 8, 4, StandardCharsets.US_ASCII))
                assertEquals("fmt ", String(wavBytes, 12, 4, StandardCharsets.US_ASCII))
                assertEquals("data", String(wavBytes, 36, 4, StandardCharsets.US_ASCII))

                val bb = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN)
                assertEquals(36 + expectedDataSize, bb.getInt(4))
                assertEquals(1.toShort(), bb.getShort(20)) // PCM format
                assertEquals(1.toShort(), bb.getShort(22)) // Mono
                assertEquals(44100, bb.getInt(24))
                assertEquals(16.toShort(), bb.getShort(34))
                assertEquals(expectedDataSize, bb.getInt(40))

                val listed = recorder.listRecordings()
                assertEquals(1, listed.size)
                assertEquals(finalized.absolutePath, listed[0].file.absolutePath)
                assertEquals(0.10, listed[0].durationSeconds, 0.02)

                assertTrue("deleteRecording must clean up saved .wav", recorder.deleteRecording(finalized))
                assertFalse(finalized.exists())
                assertTrue(recorder.listRecordings().isEmpty())
            } finally {
                recorder.close()
            }

            // 5. HTTP Server /api/status & /api/control Parity for Phase 5
            writeMinimalSongHub(idxFile, blobFile)
            repo = DesktopBlobSongLibraryRepository(tempRoot).also { assertTrue(it.initialize()) }
            player = DesktopMidiPlayer()
            var liveSettings = reloaded
            player.applyStageSettings(liveSettings)
            // Keep monitor line off during headless test while retaining FX parameters
            player.setMicMonitorEnabled(false)

            httpServer = DesktopKaraokeHttpServer(port = 0, repository = repo, midiPlayer = player).apply {
                onGetStageSettings = { liveSettings }
                onUpdateStageSettings = { transform -> liveSettings = transform(liveSettings) }
                start().getOrThrow()
            }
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

            // /api/status exposes vocalPreset and Phase 5 audio state
            val (statusCode, statusBody) = httpGet("/api/status")
            assertEquals(200, statusCode)
            val statusJson = JSONObject(statusBody)
            assertTrue(statusJson.has("vocalPreset"))
            assertEquals("CONCERT", statusJson.getString("vocalPreset"))
            assertEquals(1.35, statusJson.getDouble("micVolume"), 0.01)
            assertEquals(0.62, statusJson.getDouble("echoLevel"), 0.01)
            assertFalse(statusJson.getBoolean("isKeypadVoiceEnabled"))

            // Host Admin guard returns 403 without valid adminKey
            assertEquals(403, httpPost("/api/control", """{"action":"mic_volume","volume":0.9}""").first)
            assertEquals(403, httpPost("/api/control", """{"action":"echo_level","echoLevel":0.5}""").first)
            assertEquals(403, httpPost("/api/control", """{"action":"vocal_preset","preset":"STUDIO"}""").first)

            // Authorized Host Admin updates mic_volume, echo_level, vocal_preset & keypad_voice
            val (micVolCode, micVolBody) = httpPost(
                "/api/control",
                """{"action":"mic_volume","volume":0.88,"adminKey":"Phase5Admin"}"""
            )
            assertEquals(200, micVolCode)
            assertEquals(0.88f, player.micFxEngine.micVolume, 0.01f)
            assertEquals(0.88f, liveSettings.micVolume, 0.01f)
            assertEquals(0.88, JSONObject(micVolBody).getDouble("micVolume"), 0.01)

            val (echoCode, echoBody) = httpPost(
                "/api/control",
                """{"action":"echo_level","echoLevel":0.55,"adminKey":"Phase5Admin"}"""
            )
            assertEquals(200, echoCode)
            assertEquals(0.55f, player.micFxEngine.echoLevel, 0.01f)
            assertEquals(0.55f, liveSettings.echoLevel, 0.01f)
            assertEquals(0.55, JSONObject(echoBody).getDouble("echoLevel"), 0.01)

            val (presetCode, presetBody) = httpPost(
                "/api/control",
                """{"action":"vocal_preset","preset":"STUDIO","applyDefaultEcho":true,"adminKey":"Phase5Admin"}"""
            )
            assertEquals(200, presetCode)
            assertEquals(DesktopVocalPreset.STUDIO, player.micFxEngine.vocalPreset)
            assertEquals("STUDIO", liveSettings.vocalPreset)
            assertEquals("STUDIO", JSONObject(presetBody).getString("vocalPreset"))

            val (voiceCode, _) = httpPost(
                "/api/control",
                """{"action":"keypad_voice","enabled":true,"adminKey":"Phase5Admin"}"""
            )
            assertEquals(200, voiceCode)
            assertTrue(player.buttonVoiceManager.isEnabled)
            assertTrue(player.scoreEngine.isDigitVoiceEnabled)
            assertTrue(liveSettings.isKeypadVoiceEnabled)

            val (_, statusAfter) = httpGet("/api/status")
            val statusAfterJson = JSONObject(statusAfter)
            assertEquals("STUDIO", statusAfterJson.getString("vocalPreset"))
            assertEquals(0.88, statusAfterJson.getDouble("micVolume"), 0.01)
            assertTrue(statusAfterJson.getBoolean("isKeypadVoiceEnabled"))
        } finally {
            fxEngine.close()
            try { httpServer?.stop() } catch (_: Throwable) {}
            try { player?.close() } catch (_: Throwable) {}
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testStageWindowPhase5Wiring() {
        val tempRoot = Files.createTempDirectory("bossing_stage_phase5_wiring").toFile()
        val idxFile = File(tempRoot, "songs.idx")
        val blobFile = File(tempRoot, "songs.blob")
        writeMinimalSongHub(idxFile, blobFile)

        val originalSettings = DesktopStageSettingsManager.loadSettings()

        val repo = DesktopBlobSongLibraryRepository(tempRoot).also { assertTrue(it.initialize()) }
        val player = DesktopMidiPlayer()
        val prevFired = AtomicBoolean(false)
        val initialRecorderCallback: () -> Unit = { prevFired.set(true) }
        player.performanceRecorder.onStateChanged = initialRecorderCallback

        val stageWin = DesktopStageWindow(repo, player, null)
        var createdRecFile: File? = null
        try {
            // 1. Verify onStateChanged chaining and drawRecStatusPill behavior
            assertNotSame(initialRecorderCallback, player.performanceRecorder.onStateChanged)

            val canvas = BufferedImage(1280, 720, BufferedImage.TYPE_INT_ARGB)
            val g2 = canvas.createGraphics()
            try {
                val idleAnchor = DesktopStageAudioExtrasDrawer.drawRecStatusPill(
                    g2 = g2,
                    rightAnchorX = 900f,
                    pillY = 16f,
                    pillH = 46f,
                    recorder = player.performanceRecorder
                )
                assertEquals(900f, idleAnchor, 0.01f)

                createdRecFile = player.performanceRecorder.startRecording("Stage Wiring Test")
                assertNotNull(createdRecFile)
                assertTrue("Chained previous onStateChanged callback must fire", prevFired.get())

                val recAnchor = DesktopStageAudioExtrasDrawer.drawRecStatusPill(
                    g2 = g2,
                    rightAnchorX = 900f,
                    pillY = 16f,
                    pillH = 46f,
                    recorder = player.performanceRecorder
                )
                assertTrue("Active REC pill must shift left anchor", recAnchor < 800f)
            } finally {
                g2.dispose()
            }

            // 2. Verify AUDIO sub-tab (catTab == 1) Extras sliders & toggles
            stageWin.settingsScrollOffset = 0
            stageWin.handleSettingsClick(200, 70) // select AUDIO sub-tab
            assertEquals(1, stageWin.stageSettings.settingsCategoryTab)
            assertTrue(DesktopStageAudioExtrasDrawer.computeAudioTabTotalBottom(player.performanceRecorder) > 1200)

            // Drag MIC_VOL slider (Y ~ 930, x = 199 -> ~0.5 fraction -> ~0.75f volume)
            stageWin.handleSettingsClick(199, 930)
            assertEquals(0.75f, player.micFxEngine.micVolume, 0.05f)
            assertEquals(0.75f, stageWin.stageSettings.micVolume, 0.05f)

            // Drag ECHO_LEVEL slider (Y ~ 980, x = 199 -> ~0.5 fraction -> ~0.50f echo)
            stageWin.handleSettingsClick(199, 980)
            assertEquals(0.50f, player.micFxEngine.echoLevel, 0.05f)
            assertEquals(0.50f, stageWin.stageSettings.echoLevel, 0.05f)

            // Step Vocal Preset right (Y ~ 1030, x = 370)
            val prevPreset = player.micFxEngine.vocalPreset
            stageWin.handleSettingsClick(370, 1030)
            assertNotEquals(prevPreset, player.micFxEngine.vocalPreset)
            assertEquals(player.micFxEngine.vocalPreset.name, stageWin.stageSettings.vocalPreset)

            // Toggle Mic Noise Gate (Y ~ 1075, x = 300)
            val prevGate = player.micFxEngine.isNoiseGateEnabled
            stageWin.handleSettingsClick(300, 1075)
            assertEquals(!prevGate, player.micFxEngine.isNoiseGateEnabled)
            assertEquals(!prevGate, stageWin.stageSettings.isNoiseGateEnabled)

            // Toggle Keypad Voice SFX (Y ~ 1120, x = 300)
            val prevVoice = player.buttonVoiceManager.isEnabled
            stageWin.handleSettingsClick(300, 1120)
            assertEquals(!prevVoice, player.buttonVoiceManager.isEnabled)
            assertEquals(!prevVoice, stageWin.stageSettings.isKeypadVoiceEnabled)

            // 3. Verify dispose() stops active recording via performanceRecorder.close() and unchains callback
            assertTrue(player.performanceRecorder.isRecording.get())
            stageWin.dispose()
            assertFalse("dispose() must close performanceRecorder and stop active recording", player.performanceRecorder.isRecording.get())
            assertSame(initialRecorderCallback, player.performanceRecorder.onStateChanged)
        } finally {
            try { stageWin.dispose() } catch (_: Throwable) {}
            try { player.close() } catch (_: Throwable) {}
            try { createdRecFile?.let { if (it.exists()) it.delete() } } catch (_: Throwable) {}
            DesktopStageSettingsManager.saveSettings(originalSettings)
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testSongFadeOutAndVocalEqualizer() {
        val sampleRate = DesktopMicFxEngine.DEFAULT_SAMPLE_RATE
        val fxEngine = DesktopMicFxEngine(sampleRate = sampleRate)

        fun rmsOfSine(freqHz: Double, setup: (DesktopMicFxEngine) -> Unit): Double {
            fxEngine.resetDspState()
            fxEngine.setVocalPreset(DesktopVocalPreset.DRY, applyDefaultEcho = true)
            fxEngine.micVolume = 1.0f
            fxEngine.echoLevel = 0.0f
            fxEngine.isNoiseGateEnabled = false
            fxEngine.isTonePresenceEnabled = false
            setup(fxEngine)

            val totalSamples = 8192
            val input = ShortArray(totalSamples) { idx ->
                (sin(2.0 * PI * freqHz * idx / sampleRate) * 6000.0).toInt().toShort()
            }
            val output = ShortArray(totalSamples)
            fxEngine.processPcmBuffer(input, output)
            // Measure steady-state second half after filter settles
            var sumSq = 0.0
            val start = totalSamples / 2
            for (i in start until totalSamples) {
                val v = output[i].toDouble()
                sumSq += v * v
            }
            return kotlin.math.sqrt(sumSq / (totalSamples - start))
        }

        try {
            // 1. 3-Band Biquad Vocal EQ frequency response & unity pass-through
            val flatLowRms = rmsOfSine(100.0) { it.resetVocalEq() }
            val boostedLowRms = rmsOfSine(100.0) { it.setVocalEqBands(12.0f, 0.0f, 0.0f) }
            val cutLowRms = rmsOfSine(100.0) { it.setVocalEqBands(-12.0f, 0.0f, 0.0f) }
            assertTrue("Low +12dB must boost 100Hz energy ($boostedLowRms vs $flatLowRms)", boostedLowRms > flatLowRms * 2.0)
            assertTrue("Low -12dB must attenuate 100Hz energy ($cutLowRms vs $flatLowRms)", cutLowRms < flatLowRms * 0.55)

            val flatMidRms = rmsOfSine(1250.0) { it.resetVocalEq() }
            val boostedMidRms = rmsOfSine(1250.0) { it.setVocalEqBands(0.0f, 12.0f, 0.0f) }
            val cutMidRms = rmsOfSine(1250.0) { it.setVocalEqBands(0.0f, -12.0f, 0.0f) }
            assertTrue("Mid +12dB must boost 1.25kHz energy ($boostedMidRms vs $flatMidRms)", boostedMidRms > flatMidRms * 2.5)
            assertTrue("Mid -12dB must attenuate 1.25kHz energy ($cutMidRms vs $flatMidRms)", cutMidRms < flatMidRms * 0.45)

            val flatHighRms = rmsOfSine(6000.0) { it.resetVocalEq() }
            val boostedHighRms = rmsOfSine(6000.0) { it.setVocalEqBands(0.0f, 0.0f, 12.0f) }
            val cutHighRms = rmsOfSine(6000.0) { it.setVocalEqBands(0.0f, 0.0f, -12.0f) }
            assertTrue("High +12dB must boost 6kHz energy ($boostedHighRms vs $flatHighRms)", boostedHighRms > flatHighRms * 2.0)
            assertTrue("High -12dB must attenuate 6kHz energy ($cutHighRms vs $flatHighRms)", cutHighRms < flatHighRms * 0.55)

            // Verify clamping & NaN resilience
            fxEngine.setVocalEqBands(42.0f, Float.NaN, -30.0f)
            assertEquals(12.0f, fxEngine.vocalEqLowDb, 0.01f)
            assertEquals(0.0f, fxEngine.vocalEqMidDb, 0.01f)
            assertEquals(-12.0f, fxEngine.vocalEqHighDb, 0.01f)
            assertEquals(DesktopVocalEqPreset.CUSTOM, fxEngine.vocalEqPreset)

            fxEngine.setVocalEqPreset(DesktopVocalEqPreset.WARM)
            assertEquals(3.5f, fxEngine.vocalEqLowDb, 0.01f)
            assertEquals(1.0f, fxEngine.vocalEqMidDb, 0.01f)
            assertEquals(-1.5f, fxEngine.vocalEqHighDb, 0.01f)

            fxEngine.resetVocalEq()
            assertEquals(DesktopVocalEqPreset.FLAT, fxEngine.vocalEqPreset)
            assertEquals(0.0f, fxEngine.vocalEqLowDb, 0.01f)
            assertEquals(0.0f, fxEngine.vocalEqMidDb, 0.01f)
            assertEquals(0.0f, fxEngine.vocalEqHighDb, 0.01f)
        } finally {
            fxEngine.close()
        }

        // 2. StageSettings JSON Persistence + HTTP Server + Drawer UI + Song Fade-Out
        val tempRoot = Files.createTempDirectory("bossing_fade_eq_test").toFile()
        val idxFile = File(tempRoot, "songs.idx")
        val blobFile = File(tempRoot, "songs.blob")
        writeMinimalSongHub(idxFile, blobFile)

        val settingsFile = File(tempRoot, "stage_settings.json")
        val originalSettings = DesktopStageSettingsManager.loadSettings()

        var repo: DesktopBlobSongLibraryRepository? = null
        var player: DesktopMidiPlayer? = null
        var stageWin: DesktopStageWindow? = null
        var httpServer: DesktopKaraokeHttpServer? = null

        try {
            val saved = DesktopStageSettings(
                vocalEqPreset = DesktopVocalEqPreset.BRIGHT.name,
                vocalEqLowDb = -1.5f,
                vocalEqMidDb = 2.0f,
                vocalEqHighDb = 4.5f,
                isTonePresenceEnabled = false
            )
            DesktopStageSettingsManager.saveSettings(saved, settingsFile)
            val reloaded = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals(DesktopVocalEqPreset.BRIGHT.name, reloaded.vocalEqPreset)
            assertEquals(-1.5f, reloaded.vocalEqLowDb, 0.01f)
            assertEquals(2.0f, reloaded.vocalEqMidDb, 0.01f)
            assertEquals(4.5f, reloaded.vocalEqHighDb, 0.01f)
            assertFalse(reloaded.isTonePresenceEnabled)

            repo = DesktopBlobSongLibraryRepository(tempRoot).also { assertTrue(it.initialize()) }
            player = DesktopMidiPlayer()
            assertTrue(
                "Default fadeOutDurationMs must be >= 700ms so WASAPI/BASS/Bluetooth output fades audibly",
                player.fadeOutDurationMs >= 700L
            )
            player.fadeOutDurationMs = 150L
            player.applyStageSettings(reloaded)
            assertEquals(DesktopVocalEqPreset.BRIGHT, player.micFxEngine.vocalEqPreset)
            assertEquals(4.5f, player.micFxEngine.vocalEqHighDb, 0.01f)
            assertFalse(player.micFxEngine.isTonePresenceEnabled)

            // Song Fade-Out verification on pause(), stop(), cancelSong(), re-entrancy & resume()
            val longMidi = buildLongMidiBytes()
            player.setMasterMusicVolume(0.90f)
            player.setReverbLevel(0.45f)

            if (DesktopRustBridge.isRustLoaded) {
                assertTrue(player.playMidi(longMidi))
                player.pause()
                assertFalse("Player must be paused after fade-out", player.playbackState.value.isPlaying)
                assertFalse("isFadingOut flag must clear after pause completes", player.isFadingOut)
                val pauseSteps = player.lastFadeOutSteps
                assertTrue("Pause fade-out must step monotonically ($pauseSteps)", pauseSteps.size >= 5)
                assertTrue("First fade step must be below initial volume", pauseSteps.first() < 0.90f)
                for (i in 1 until pauseSteps.size) {
                    assertTrue("Fade steps must never increase ($pauseSteps)", pauseSteps[i] <= pauseSteps[i - 1] + 1e-5f)
                }
                val midIdx = pauseSteps.size / 2
                assertTrue(
                    "Perceptual power taper midpoint (${pauseSteps[midIdx]}) must be < 35% of initial 0.90f",
                    pauseSteps[midIdx] < 0.90f * 0.35f
                )
                assertEquals("Final fade step must reach 0.0f", 0.0f, pauseSteps.last(), 0.001f)
                assertEquals("Master volume must be cleanly restored after pause", 0.90f, DesktopAudioEngine.getMasterMusicVolume(), 0.01f)
                assertEquals("Music reverb must be cleanly restored after pause", 0.45f, DesktopAudioEngine.getMusicReverb(), 0.01f)

                player.resume()
                assertTrue("Resume after faded pause must restore active playback", player.playbackState.value.isPlaying)
                assertEquals(0.90f, DesktopAudioEngine.getMasterMusicVolume(), 0.01f)

                player.stop()
                assertFalse("Player must be stopped after fade-out", player.playbackState.value.isPlaying)
                val stopSteps = player.lastFadeOutSteps
                assertTrue("Stop fade-out must step monotonically ($stopSteps)", stopSteps.size >= 5)
                assertEquals(0.0f, stopSteps.last(), 0.001f)
                assertEquals("Master volume must be cleanly restored after stop", 0.90f, DesktopAudioEngine.getMasterMusicVolume(), 0.01f)
                assertEquals("Music reverb must be cleanly restored after stop", 0.45f, DesktopAudioEngine.getMusicReverb(), 0.01f)

                // Verify PCM silence after stop + reverb clear (no residual tail pop-back)
                val postStopPcm = FloatArray(1024)
                val renderedPostStop = DesktopRustBridge.renderAudioPcm(postStopPcm)
                assertTrue(renderedPostStop >= 0)
                val maxPostStopAmp = postStopPcm.maxOfOrNull { abs(it) } ?: 0f
                assertTrue("Post-stop drained PCM must stay near zero ($maxPostStopAmp)", maxPostStopAmp < 0.01f)

                assertTrue(player.playMidi(longMidi))
                assertTrue("cancelSong must report active track cancelled", player.cancelSong())
                assertFalse(player.playbackState.value.isPlaying)
                val cancelSteps = player.lastFadeOutSteps
                assertTrue("Cancel fade-out must step monotonically ($cancelSteps)", cancelSteps.size >= 5)
                assertEquals(0.0f, cancelSteps.last(), 0.001f)

                // Re-entrancy safety: stop() interrupting pause() fade must continue down without jumping volume back up
                player.fadeOutDurationMs = 260L
                assertTrue(player.playMidi(longMidi))
                val pauseThread = Thread { player.pause() }.apply { start() }
                Thread.sleep(70L)
                assertTrue("Player should be actively fading out", player.isFadingOut)
                player.stop()
                pauseThread.join(2000L)
                assertFalse("Player must be stopped after stop() supersedes pause()", player.playbackState.value.isPlaying)
                val supersededSteps = player.lastFadeOutSteps
                assertTrue("Superseding fade-out must start below initial 0.90f ($supersededSteps)", supersededSteps.first() < 0.80f)
                assertEquals(0.0f, supersededSteps.last(), 0.001f)
                assertEquals(0.90f, DesktopAudioEngine.getMasterMusicVolume(), 0.01f)

                // Resume interrupting pause() fade-out must keep playback active at full volume
                assertTrue(player.playMidi(longMidi))
                val pauseThread2 = Thread { player.pause() }.apply { start() }
                Thread.sleep(60L)
                player.resume()
                pauseThread2.join(2000L)
                assertTrue("Resume interrupting pause fade must keep playback active", player.playbackState.value.isPlaying)
                assertFalse(player.isFadingOut)
                assertEquals(0.90f, DesktopAudioEngine.getMasterMusicVolume(), 0.01f)
                player.stop(fadeOut = false)
                player.fadeOutDurationMs = 150L
            }

            // Verify transient BASSMIDI volume setter & slide preserve saved volume
            DesktopBassMidiSynthesizer.setVolume(0.85f)
            DesktopBassMidiSynthesizer.slideVolumeTo(0.25f, 30)
            DesktopBassMidiSynthesizer.setTransientOutputVolume(0.15f)
            assertEquals(0.85f, DesktopBassMidiSynthesizer.getCurrentVolume(), 0.001f)

            // Stage Window Card 4B UI click/drag & Keypad CANCEL verification
            stageWin = DesktopStageWindow(repo, player, null)
            stageWin.settingsScrollOffset = 0
            stageWin.handleSettingsClick(200, 70) // AUDIO tab

            val card4bY = DesktopStageAudioExtrasDrawer.CARD4B_VOCAL_EQ_Y.toInt()
            // Step Vocal EQ Preset right
            stageWin.handleSettingsClick(370, card4bY + 50)
            assertNotEquals(DesktopVocalEqPreset.FLAT, player.micFxEngine.vocalEqPreset)
            // Drag Vocal Low slider to max (+12 dB)
            stageWin.handleSettingsClick(366, card4bY + 94)
            assertEquals(12.0f, player.micFxEngine.vocalEqLowDb, 0.1f)
            assertEquals(12.0f, stageWin.stageSettings.vocalEqLowDb, 0.1f)
            // Drag Vocal Mid slider to min (-12 dB)
            stageWin.handleSettingsClick(32, card4bY + 144)
            assertEquals(-12.0f, player.micFxEngine.vocalEqMidDb, 0.1f)
            // Click Reset Flat button in Card 4B header
            stageWin.handleSettingsClick(330, card4bY + 15)
            assertEquals(DesktopVocalEqPreset.FLAT, player.micFxEngine.vocalEqPreset)
            assertEquals(0.0f, player.micFxEngine.vocalEqLowDb, 0.01f)
            assertEquals(0.0f, player.micFxEngine.vocalEqMidDb, 0.01f)
            assertEquals(0.0f, player.micFxEngine.vocalEqHighDb, 0.01f)

            // HTTP API Vocal EQ & Cancel integration
            var liveSettings = reloaded
            httpServer = DesktopKaraokeHttpServer(port = 0, repository = repo, midiPlayer = player).apply {
                onGetStageSettings = { liveSettings }
                onUpdateStageSettings = { transform -> liveSettings = transform(liveSettings) }
                start().getOrThrow()
            }
            val baseUrl = "http://127.0.0.1:${httpServer.activePort}"

            fun httpGet(path: String): Pair<Int, String> {
                val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val code = conn.responseCode
                val stream = if (code < 400) conn.inputStream else conn.errorStream
                return code to (stream?.bufferedReader(StandardCharsets.UTF_8)?.readText() ?: "")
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
                return code to (stream?.bufferedReader(StandardCharsets.UTF_8)?.readText() ?: "")
            }

            assertEquals(403, httpPost("/api/control", """{"action":"vocal_eq_low","db":6.0}""").first)
            val adminKey = liveSettings.remoteAdminPassword
            val (eqCode, eqBody) = httpPost(
                "/api/control",
                """{"action":"vocal_eq_preset","preset":"PRESENCE","adminKey":"$adminKey"}"""
            )
            assertEquals(200, eqCode)
            assertEquals("PRESENCE", JSONObject(eqBody).getString("vocalEqPreset"))
            assertEquals(4.5f, player.micFxEngine.vocalEqMidDb, 0.01f)

            val (lowCode, _) = httpPost(
                "/api/control",
                """{"action":"vocal_eq_low","db":5.5,"adminKey":"$adminKey"}"""
            )
            assertEquals(200, lowCode)
            assertEquals(5.5f, player.micFxEngine.vocalEqLowDb, 0.01f)

            val (statusCode, statusBody) = httpGet("/api/status")
            assertEquals(200, statusCode)
            val statusJson = JSONObject(statusBody)
            assertEquals(5.5, statusJson.getDouble("vocalEqLowDb"), 0.01)
            assertEquals("CUSTOM", statusJson.getString("vocalEqPreset"))

            assertTrue(player.playMidi(longMidi))
            val (cancelCode, _) = httpPost("/api/control", """{"action":"cancel","adminKey":"$adminKey"}""")
            assertEquals(200, cancelCode)
            assertFalse(player.playbackState.value.isPlaying)
        } finally {
            try { stageWin?.dispose() } catch (_: Throwable) {}
            try { httpServer?.stop() } catch (_: Throwable) {}
            try { player?.close() } catch (_: Throwable) {}
            DesktopStageSettingsManager.saveSettings(originalSettings)
            tempRoot.deleteRecursively()
        }
    }

    private fun buildLongMidiBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, 6, 0, 1, 0, 1, 0x01, 0xE0.toByte()))
        val events = ByteArrayOutputStream()
        // Tempo 120 BPM (500,000 us/quarter), delta=0
        events.write(byteArrayOf(0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20))
        // Program Change Piano ch 0
        events.write(byteArrayOf(0x00, 0xC0.toByte(), 0x00))
        // Note On C4 at delta=0
        events.write(byteArrayOf(0x00, 0x90.toByte(), 60, 100))
        // Wait 4800 ticks (~5 seconds at 120 BPM, 480 ppqn -> 0x25 0x40 VLQ)
        events.write(byteArrayOf(0xA5.toByte(), 0x40, 0x80.toByte(), 60, 0))
        // End of Track
        events.write(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
        val trk = events.toByteArray()
        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        out.write(
            byteArrayOf(
                ((trk.size shr 24) and 0xFF).toByte(),
                ((trk.size shr 16) and 0xFF).toByte(),
                ((trk.size shr 8) and 0xFF).toByte(),
                (trk.size and 0xFF).toByte()
            )
        )
        out.write(trk)
        return out.toByteArray()
    }

    private fun writeMinimalSongHub(idxFile: File, blobFile: File) {
        val midi = buildMinimalMidiBytes()
        val buf = ByteBuffer.allocate(16 + 116).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("SHUB".toByteArray(StandardCharsets.US_ASCII))
        buf.putInt(1)
        buf.putInt(1)
        buf.putInt(0)
        buf.putInt(1001)
        val title = ByteArray(52)
        "Anak".toByteArray(StandardCharsets.UTF_8).copyInto(title)
        buf.put(title)
        val artist = ByteArray(52)
        "Freddie Aguilar".toByteArray(StandardCharsets.UTF_8).copyInto(artist)
        buf.put(artist)
        buf.putInt(0)
        buf.putInt(midi.size)
        idxFile.writeBytes(buf.array())
        blobFile.writeBytes(midi)
    }

    private fun buildMinimalMidiBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, 6, 0, 1, 0, 1, 0x01, 0xE0.toByte()))
        val trk = byteArrayOf(
            0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20,
            0x00, 0xFF.toByte(), 0x2F, 0x00
        )
        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, trk.size.toByte()))
        out.write(trk)
        return out.toByteArray()
    }
}
