package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.player.KaraokeMicEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KaraokeMicEngineTest {

    @Test
    fun testDspPassThroughWithZeroEcho() {
        val delayBuffer = FloatArray(1000)
        val input = shortArrayOf(100, 200, 300, -400, -500)
        val output = ShortArray(input.size)

        val nextWrite = KaraokeMicEngine.processDsp(
            input = input,
            output = output,
            length = input.size,
            delayBuffer = delayBuffer,
            writeIndex = 0,
            delaySamples = 100,
            gain = 1.0f,
            echoLevel = 0.0f
        )

        assertEquals(input.size, nextWrite)
        for (i in input.indices) {
            assertEquals("Output should equal dry input when echo is zero", input[i], output[i])
        }
    }

    @Test
    fun testDspGainScaling() {
        val delayBuffer = FloatArray(1000)
        val input = shortArrayOf(100, -200, 300)
        val output = ShortArray(input.size)

        KaraokeMicEngine.processDsp(
            input = input,
            output = output,
            length = input.size,
            delayBuffer = delayBuffer,
            writeIndex = 0,
            delaySamples = 50,
            gain = 0.5f,
            echoLevel = 0.0f
        )

        assertEquals((100 * 0.5f).toInt().toShort(), output[0])
        assertEquals((-200 * 0.5f).toInt().toShort(), output[1])
        assertEquals((300 * 0.5f).toInt().toShort(), output[2])
    }

    @Test
    fun testDspEchoDelayProducesDelayedSound() {
        val delayBuffer = FloatArray(10)
        val delaySamples = 2

        val inputPass1 = shortArrayOf(1000, 2000, 0, 0)
        val outputPass1 = ShortArray(inputPass1.size)

        val nextWrite = KaraokeMicEngine.processDsp(
            input = inputPass1,
            output = outputPass1,
            length = inputPass1.size,
            delayBuffer = delayBuffer,
            writeIndex = 0,
            delaySamples = delaySamples,
            gain = 1.0f,
            echoLevel = 0.5f
        )

        assertEquals(4, nextWrite)

        // At index 2 (delayed by 2 samples from index 0), output should contain echo feedback from index 0!
        assertTrue(
            "Output at index 2 should contain echo from index 0",
            outputPass1[2] > 0
        )
    }

    @Test
    fun testDspSaturationClampingPreventsOverflow() {
        val delayBuffer = FloatArray(100)
        val input = shortArrayOf(30000, 32000, -32000)
        val output = ShortArray(input.size)

        KaraokeMicEngine.processDsp(
            input = input,
            output = output,
            length = input.size,
            delayBuffer = delayBuffer,
            writeIndex = 0,
            delaySamples = 10,
            gain = 1.5f, // High gain causing potential overflow
            echoLevel = 0.8f
        )

        for (sample in output) {
            assertTrue("Sample must be clamped within Short bounds", sample in -32767..32767)
        }
    }

    @Test
    fun testVocalReverbPresetsAndFromId() {
        val classic = com.example.midikaraokeplayer.player.VocalReverbPreset.fromId("classic")
        assertEquals(com.example.midikaraokeplayer.player.VocalReverbPreset.CLASSIC_VIDEOKE, classic)
        assertEquals(160, classic.delayMs)

        val arena = com.example.midikaraokeplayer.player.VocalReverbPreset.fromId("concert")
        assertEquals(com.example.midikaraokeplayer.player.VocalReverbPreset.CONCERT_ARENA, arena)
        assertEquals(230, arena.delayMs)

        val studio = com.example.midikaraokeplayer.player.VocalReverbPreset.fromId("studio")
        assertEquals(com.example.midikaraokeplayer.player.VocalReverbPreset.STUDIO_PRO, studio)
        assertEquals(85, studio.delayMs)

        val cathedral = com.example.midikaraokeplayer.player.VocalReverbPreset.fromId("cathedral")
        assertEquals(com.example.midikaraokeplayer.player.VocalReverbPreset.CATHEDRAL_HALL, cathedral)
        assertEquals(320, cathedral.delayMs)

        val dry = com.example.midikaraokeplayer.player.VocalReverbPreset.fromId("dry")
        assertEquals(com.example.midikaraokeplayer.player.VocalReverbPreset.DRY_CLEAN, dry)
        assertEquals(0, dry.delayMs)

        // Fallback on unknown
        val unknown = com.example.midikaraokeplayer.player.VocalReverbPreset.fromId("non_existent")
        assertEquals(com.example.midikaraokeplayer.player.VocalReverbPreset.CLASSIC_VIDEOKE, unknown)
    }

    @Test
    fun testEnhancedDspNoiseGateAttenuatesLowRoomNoise() {
        val delayBuffer = FloatArray(500)
        // Very low signal: amplitude 100 (below noise gate threshold 0.015 * 32767 ≈ 491)
        val quietInput = ShortArray(256) { 100 }
        val output = ShortArray(256)

        val result = KaraokeMicEngine.processEnhancedDsp(
            input = quietInput,
            output = output,
            length = quietInput.size,
            delayBuffer = delayBuffer,
            writeIndex = 0,
            delaySamples = 50,
            gain = 1.0f,
            echoLevel = 0.4f,
            isNoiseGateEnabled = true,
            noiseGateThreshold = 0.015f,
            initialGateGain = 0.5f // already closing
        )

        assertTrue("Gate gain must decay towards 0 for low ambient noise", result.lastGateGain < 0.5f)
        assertTrue("Output at the end of quiet buffer must be heavily attenuated or zero", output.last() < 50)
    }

    @Test
    fun testEnhancedDspPassesSingingVoiceAboveThreshold() {
        val delayBuffer = FloatArray(500)
        // Strong voice signal: amplitude 12000 (well above noise gate threshold)
        val voiceInput = ShortArray(256) { 12000 }
        val output = ShortArray(256)

        val result = KaraokeMicEngine.processEnhancedDsp(
            input = voiceInput,
            output = output,
            length = voiceInput.size,
            delayBuffer = delayBuffer,
            writeIndex = 0,
            delaySamples = 50,
            gain = 1.0f,
            echoLevel = 0.4f,
            isNoiseGateEnabled = true,
            noiseGateThreshold = 0.015f,
            initialGateGain = 0.0f // starts closed
        )

        assertTrue("Gate gain must quickly open (attack) for loud singing voice", result.lastGateGain > 0.9f)
        assertTrue("Output should pass vocal signal cleanly", output.last() > 8000)
        assertTrue("Peak level must be tracked accurately", result.peakLevel > 0.35f)
    }

    @Test
    fun testEnhancedDspTonePresenceBoost() {
        val delayBuffer = FloatArray(500)
        // Alternating high-frequency signal
        val input = shortArrayOf(5000, -5000, 5000, -5000, 5000, -5000)
        val normalOutput = ShortArray(input.size)
        val boostedOutput = ShortArray(input.size)

        KaraokeMicEngine.processEnhancedDsp(
            input = input,
            output = normalOutput,
            length = input.size,
            delayBuffer = delayBuffer,
            writeIndex = 0,
            delaySamples = 10,
            gain = 1.0f,
            echoLevel = 0.0f,
            toneBoost = 1.0f,
            isNoiseGateEnabled = false
        )

        KaraokeMicEngine.processEnhancedDsp(
            input = input,
            output = boostedOutput,
            length = input.size,
            delayBuffer = delayBuffer,
            writeIndex = 0,
            delaySamples = 10,
            gain = 1.0f,
            echoLevel = 0.0f,
            toneBoost = 1.30f, // Studio Pro presence boost
            isNoiseGateEnabled = false
        )

        // Presence boost should emphasize high frequencies
        assertTrue(
            "Boosted output should have higher amplitude on high frequencies",
            kotlin.math.abs(boostedOutput[2].toInt()) >= kotlin.math.abs(normalOutput[2].toInt())
        )
    }
}
