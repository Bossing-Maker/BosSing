package com.example.midikaraokeplayer.desktop

import com.example.midikaraokeplayer.desktop.audio.DesktopButtonVoiceManager
import com.example.midikaraokeplayer.desktop.audio.DesktopMicFxEngine
import com.example.midikaraokeplayer.desktop.audio.DesktopPerformanceRecorder
import com.example.midikaraokeplayer.desktop.audio.DesktopVocalPreset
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
