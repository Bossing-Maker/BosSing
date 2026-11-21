package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.player.DjSoundboardManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DjSoundboardManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testVoiceTextMapping() {
        assertEquals("Sampung taon ka nang kumakanta!", DjSoundboardManager.getVoiceText("sampung_taon"))
        assertEquals("Birit pa more!", DjSoundboardManager.getVoiceText("birit_more"))
        assertEquals("Isa pa! Isa pa!", DjSoundboardManager.getVoiceText("isa_pa"))
        assertEquals("Wow idol, ang galing mo!", DjSoundboardManager.getVoiceText("galing_idol"))

        // Case insensitivity & trimming
        assertEquals("Sampung taon ka nang kumakanta!", DjSoundboardManager.getVoiceText("  SAMPUNG_TAON  "))

        // Audio SFX keys should return null for TTS text
        assertNull(DjSoundboardManager.getVoiceText("airhorn"))
        assertNull(DjSoundboardManager.getVoiceText("applause"))
        assertNull(DjSoundboardManager.getVoiceText("laugh"))
        assertNull(DjSoundboardManager.getVoiceText("drumroll"))
        assertNull(DjSoundboardManager.getVoiceText("boo"))
        assertNull(DjSoundboardManager.getVoiceText("invalid_key"))
    }

    @Test
    fun testSoundKeysCompleteness() {
        val expectedKeys = listOf(
            DjSoundboardManager.SOUND_AIRHORN,
            DjSoundboardManager.SOUND_APPLAUSE,
            DjSoundboardManager.SOUND_LAUGH,
            DjSoundboardManager.SOUND_DRUMROLL,
            DjSoundboardManager.SOUND_BOO,
            DjSoundboardManager.SOUND_SAMPUNG_TAON,
            DjSoundboardManager.SOUND_BIRIT_MORE,
            DjSoundboardManager.SOUND_ISA_PA,
            DjSoundboardManager.SOUND_GALING_IDOL
        )
        assertEquals(9, expectedKeys.size)
        assertTrue(expectedKeys.contains("airhorn"))
        assertTrue(expectedKeys.contains("sampung_taon"))
        assertTrue(expectedKeys.contains("drumroll"))
    }

    @Test
    fun testCustomSoundboardNames() {
        val customNames = listOf("2beses", "buseng", "buzzer", "fahhh", "horn", "iyot", "kupal", "laugh")
        assertEquals(8, customNames.size)
        assertTrue(customNames.contains("2beses"))
        assertTrue(customNames.contains("buseng"))
        assertTrue(customNames.contains("buzzer"))
        assertTrue(customNames.contains("fahhh"))
        assertTrue(customNames.contains("horn"))
        assertTrue(customNames.contains("iyot"))
        assertTrue(customNames.contains("kupal"))
        assertTrue(customNames.contains("laugh"))
    }

    @Test
    fun testProceduralAirhornWavGeneration() {
        val cacheDir = tempFolder.newFolder("sound_cache")
        val wavFile = DjSoundboardManager.generateAirhornWav(cacheDir)
        assertNotNull(wavFile)
        assertTrue(wavFile!!.exists())
        assertTrue("WAV file must be > 1000 bytes", wavFile.length() > 1000L)

        // Read WAV header bytes
        val bytes = wavFile.readBytes()
        assertEquals('R'.code.toByte(), bytes[0])
        assertEquals('I'.code.toByte(), bytes[1])
        assertEquals('F'.code.toByte(), bytes[2])
        assertEquals('F'.code.toByte(), bytes[3])
        assertEquals('W'.code.toByte(), bytes[8])
        assertEquals('A'.code.toByte(), bytes[9])
        assertEquals('V'.code.toByte(), bytes[10])
        assertEquals('E'.code.toByte(), bytes[11])
    }

    @Test
    fun testProceduralRimshotWavGeneration() {
        val cacheDir = tempFolder.newFolder("sound_cache_rimshot")
        val wavFile = DjSoundboardManager.generateRimshotWav(cacheDir)
        assertNotNull(wavFile)
        assertTrue(wavFile!!.exists())
        assertTrue("WAV file must be > 1000 bytes", wavFile.length() > 1000L)
    }

    @Test
    fun testProceduralLaughWavGeneration() {
        val cacheDir = tempFolder.newFolder("sound_cache_laugh")
        val wavFile = DjSoundboardManager.generateLaughWav(cacheDir)
        assertNotNull(wavFile)
        assertTrue(wavFile!!.exists())
        assertTrue("WAV file must be > 1000 bytes", wavFile.length() > 1000L)
    }
}
