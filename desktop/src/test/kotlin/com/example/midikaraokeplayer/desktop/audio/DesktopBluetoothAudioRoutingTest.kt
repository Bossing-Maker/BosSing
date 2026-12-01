package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.ui.DesktopStageAudioExtrasDrawer
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import javax.sound.sampled.AudioFormat

class DesktopBluetoothAudioRoutingTest {

    @Test
    fun testMonoToStereoUpmixPreservesLittleEndianSamples() {
        val mono = byteArrayOf(0x34, 0x12, 0x00, 0x80.toByte())
        val stereo = DesktopAudioDeviceHelper.upmixMono16LeToStereo16Le(mono)
        assertArrayEquals(
            byteArrayOf(
                0x34, 0x12, 0x34, 0x12,
                0x00, 0x80.toByte(), 0x00, 0x80.toByte()
            ),
            stereo
        )
    }

    @Test
    fun testBluetoothHandsFreeMicDetection() {
        assertTrue(DesktopMicrophoneCapture.isBluetoothHandsFreeMicName("Headset (JBL Flip 6 Hands-Free AG Audio)"))
        assertTrue(DesktopMicrophoneCapture.isBluetoothHandsFreeMicName("Bluetooth HFP Mic"))
        assertTrue(DesktopMicrophoneCapture.isBluetoothHandsFreeMicName("Sony WH-1000XM5 Hands-Free"))
        assertFalse(DesktopMicrophoneCapture.isBluetoothHandsFreeMicName("Microphone Array (Realtek(R) Audio)"))
        assertFalse(DesktopMicrophoneCapture.isBluetoothHandsFreeMicName("USB Condenser Microphone"))
    }

    @Test
    fun testAudioOutputDeviceSettingsPersistence() {
        val tmpDir = Files.createTempDirectory("bossing_bt_settings_test").toFile()
        try {
            val settingsFile = tmpDir.resolve("settings.json")
            val saved = DesktopStageSettings(audioOutputDeviceName = "JBL Flip 6 Stereo")
            DesktopStageSettingsManager.saveSettings(saved, settingsFile)
            val loaded = DesktopStageSettingsManager.loadSettings(settingsFile)
            assertEquals("JBL Flip 6 Stereo", loaded.audioOutputDeviceName)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testAudioOutputDeviceEnumerationAndRouting() {
        assertTrue("rust_core.dll must load for :desktop audio tests", DesktopRustBridge.isRustLoaded)
        assertTrue(DesktopAudioEngine.initialize(44100))

        val devices = DesktopAudioEngine.listOutputDevices()
        assertNotNull(devices)

        assertTrue(DesktopAudioEngine.setOutputDevice(""))
        assertTrue(DesktopAudioEngine.restartAudioStream())
        assertTrue(DesktopAudioEngine.isAudioStreamRunning())

        val player = DesktopMidiPlayer()
        try {
            val midi = buildMinimalMidi()
            player.setSynthEngine("RUSTYSYNTH")
            assertTrue(player.playMidi(midi))
            assertTrue(player.restartAudioStream())

            if (player.isBassMidiAvailable) {
                player.setSynthEngine("BASSMIDI")
                assertTrue(player.restartAudioStream())
                assertTrue(DesktopBassMidiSynthesizer.isInitialized)
            }
        } finally {
            player.close()
            DesktopAudioEngine.setOutputDevice("")
        }
    }

    @Test
    fun testAudioExtrasDrawerOutputDeviceCardClick() {
        val tmpDir = Files.createTempDirectory("bossing_bt_drawer_test").toFile()
        val recorder = DesktopPerformanceRecorder { tmpDir }
        val player = DesktopMidiPlayer()
        try {
            val card6Y = DesktopStageAudioExtrasDrawer.computeCard6OutputDeviceY(recorder).toInt()
            val totalBottom = DesktopStageAudioExtrasDrawer.computeAudioTabTotalBottom(recorder)
            assertTrue(totalBottom > card6Y + 100)

            var settings = DesktopStageSettings()
            val handled = DesktopStageAudioExtrasDrawer.handleAudioExtrasClick(
                x = 300,
                cy = card6Y + 50,
                isLeft = false,
                isRight = true,
                isAction = true,
                stageSettings = settings,
                midiPlayer = player,
                updateSettings = { transform ->
                    settings = transform(settings)
                },
                onStartSliderDrag = { _, _ -> },
                onRenderNeeded = {}
            )
            assertTrue("Clicking Audio Output Route row must be handled", handled)

            val stereoFmt = AudioFormat(44100f, 16, 2, true, false)
            assertNotNull(stereoFmt)
        } finally {
            player.close()
            recorder.close()
            tmpDir.deleteRecursively()
        }
    }

    private fun buildMinimalMidi(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, 6, 0, 1, 0, 1, 0x01, 0xE0.toByte()))
        val trk = byteArrayOf(
            0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20,
            0x00, 0x90.toByte(), 0x3C, 0x64,
            0x83.toByte(), 0x60, 0x80.toByte(), 0x3C, 0x00,
            0x00, 0xFF.toByte(), 0x2F, 0x00
        )
        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, trk.size.toByte()))
        out.write(trk)
        return out.toByteArray()
    }
}
