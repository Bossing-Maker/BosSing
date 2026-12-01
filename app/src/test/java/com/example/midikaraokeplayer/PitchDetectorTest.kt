package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.player.PitchDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class PitchDetectorTest {

    private fun generateSineWave(frequencyHz: Float, sampleRate: Int = 44100, length: Int = 1024, amplitude: Short = 20000): ShortArray {
        val buffer = ShortArray(length)
        for (i in 0 until length) {
            val angle = 2.0 * PI * frequencyHz * i / sampleRate
            buffer[i] = (sin(angle) * amplitude).toInt().toShort()
        }
        return buffer
    }

    @Test
    fun testDetectA4_440Hz() {
        val detector = PitchDetector(sampleRate = 44100)
        val audio = generateSineWave(440f, length = 1024)

        val result = detector.detectPitch(audio)
        assertNotNull("Should detect pitch for 440Hz sine wave", result)
        result?.let {
            assertEquals("Note name should be A4", "A4", it.noteName)
            assertEquals("Note number should be 69", 69, it.noteNumber)
            assertTrue("Frequency should be near 440Hz: ${it.frequencyHz}", it.frequencyHz in 435f..445f)
            assertTrue("Clarity should be high: ${it.clarity}", it.clarity > 0.8f)
        }
    }

    @Test
    fun testDetectC4_MiddleC() {
        val detector = PitchDetector(sampleRate = 44100)
        val audio = generateSineWave(261.63f, length = 1024)

        val result = detector.detectPitch(audio)
        assertNotNull("Should detect pitch for Middle C (261.63Hz)", result)
        result?.let {
            assertEquals("Note name should be C4", "C4", it.noteName)
            assertEquals("Note number should be 60", 60, it.noteNumber)
            assertTrue("Frequency should be near 261.6Hz: ${it.frequencyHz}", it.frequencyHz in 258f..265f)
        }
    }

    @Test
    fun testDetectC3_LowC() {
        val detector = PitchDetector(sampleRate = 44100)
        val audio = generateSineWave(130.81f, length = 1024)

        val result = detector.detectPitch(audio)
        assertNotNull("Should detect pitch for Low C (130.81Hz)", result)
        result?.let {
            assertEquals("Note name should be C3", "C3", it.noteName)
            assertEquals("Note number should be 48", 48, it.noteNumber)
            assertTrue("Frequency should be near 130.8Hz: ${it.frequencyHz}", it.frequencyHz in 128f..133f)
        }
    }

    @Test
    fun testSilenceReturnsNull() {
        val detector = PitchDetector(sampleRate = 44100)
        val silence = ShortArray(1024) { 0 }

        val result = detector.detectPitch(silence)
        assertNull("Silence should not produce a pitch result", result)
    }

    @Test
    fun testLowEnergyNoiseReturnsNull() {
        val detector = PitchDetector(sampleRate = 44100, minRmsThreshold = 250f)
        val lowNoise = ShortArray(1024) { ((it % 10) - 5).toShort() }

        val result = detector.detectPitch(lowNoise)
        assertNull("Low energy noise below threshold should return null", result)
    }

    @Test
    fun testQuietBluetoothMicAudioDetected() {
        // Amplitude 300 gives RMS of ~212, which is captured by default 40f threshold
        val detector = PitchDetector(sampleRate = 44100)
        val quietAudio = generateSineWave(440f, length = 1024, amplitude = 300)

        val result = detector.detectPitch(quietAudio)
        assertNotNull("Quiet audio above 40f RMS should be detected", result)
        assertEquals("A4", result?.noteName)
    }

    @Test
    fun testOctaveFoldingLogic() {
        // Test octave folding: female singing C5 (72) vs male melody guide C4 (60)
        val guideNote = 60
        val sungNoteHigh = 72.2f // C5 with slight drift
        val sungNoteLow = 47.9f  // B2 (1 semitone below C3, octave of C)

        val rawDiffHigh = kotlin.math.abs(sungNoteHigh - guideNote)
        val noteDiffHigh = rawDiffHigh % 12f
        val effectiveDiffHigh = minOf(noteDiffHigh, 12f - noteDiffHigh)
        assertTrue("C5 should match C4 within 0.3 semitones: $effectiveDiffHigh", effectiveDiffHigh <= 0.3f)

        val rawDiffLow = kotlin.math.abs(sungNoteLow - guideNote)
        val noteDiffLow = rawDiffLow % 12f
        val effectiveDiffLow = minOf(noteDiffLow, 12f - noteDiffLow)
        assertTrue("C3 (near 48) should match C4 within 0.2 semitones: $effectiveDiffLow", effectiveDiffLow <= 0.2f)
    }

    @Test
    fun testMidiHelperConversions() {
        assertEquals("C4", PitchDetector.midiToNoteName(60))
        assertEquals("A4", PitchDetector.midiToNoteName(69))
        assertEquals("C#5", PitchDetector.midiToNoteName(73))
        assertEquals("--", PitchDetector.midiToNoteName(-1))
        assertEquals(69.0f, PitchDetector.frequencyToMidi(440f), 0.01f)
    }

    @Test
    fun testDetectA4_16kHz_512Buffer() {
        val detector = PitchDetector(sampleRate = 16000)
        val audio = generateSineWave(440f, sampleRate = 16000, length = 512)

        val result = detector.detectPitch(audio)
        assertNotNull("Should detect pitch for 440Hz at 16kHz sample rate", result)
        result?.let {
            assertEquals("Note name should be A4", "A4", it.noteName)
            assertEquals("Note number should be 69", 69, it.noteNumber)
            assertTrue("Frequency should be near 440Hz: ${it.frequencyHz}", it.frequencyHz in 435f..445f)
        }
    }

    @Test
    fun testDetectC4_16kHz_512Buffer() {
        val detector = PitchDetector(sampleRate = 16000)
        val audio = generateSineWave(261.63f, sampleRate = 16000, length = 512)

        val result = detector.detectPitch(audio)
        assertNotNull("Should detect pitch for C4 at 16kHz sample rate", result)
        result?.let {
            assertEquals("Note name should be C4", "C4", it.noteName)
            assertEquals("Note number should be 60", 60, it.noteNumber)
        }
    }

    @Test
    fun testDetectLowMaleA2_110Hz_16kHz_1024Buffer() {
        val detector = PitchDetector(sampleRate = 16000)
        val audio = generateSineWave(110f, sampleRate = 16000, length = 1024)

        val result = detector.detectPitch(audio)
        assertNotNull("Should detect low male vocal pitch (110Hz A2) at 16kHz", result)
        result?.let {
            assertEquals("Note name should be A2", "A2", it.noteName)
            assertEquals("Note number should be 45", 45, it.noteNumber)
            assertTrue("Frequency should be near 110Hz: ${it.frequencyHz}", it.frequencyHz in 108f..112f)
        }
    }

    @Test
    fun testDetectHighSopranoA5_880Hz_16kHz_1024Buffer() {
        val detector = PitchDetector(sampleRate = 16000)
        val audio = generateSineWave(880f, sampleRate = 16000, length = 1024)

        val result = detector.detectPitch(audio)
        assertNotNull("Should detect high soprano vocal pitch (880Hz A5) at 16kHz", result)
        result?.let {
            assertEquals("Note name should be A5", "A5", it.noteName)
            assertEquals("Note number should be 81", 81, it.noteNumber)
            assertTrue("Frequency should be near 880Hz: ${it.frequencyHz}", it.frequencyHz in 870f..890f)
        }
    }

    @Test
    fun testScratchBufferReuseAcrossVaryingSizesAndSilence() {
        val detector = PitchDetector(sampleRate = 44100)

        val first512 = generateSineWave(440f, sampleRate = 44100, length = 512)
        val res1 = detector.detectPitch(first512)
        assertNotNull("First 512-sample call should detect A4", res1)
        assertEquals("A4", res1?.noteName)

        val second1024 = generateSineWave(261.63f, sampleRate = 44100, length = 1024)
        val res2 = detector.detectPitch(second1024)
        assertNotNull("Larger 1024-sample call should detect C4", res2)
        assertEquals("C4", res2?.noteName)

        val silence512 = ShortArray(512) { 0 }
        assertNull("Silence after larger voiced buffer must return null without stale scratch data", detector.detectPitch(silence512))

        val third512 = generateSineWave(329.63f, sampleRate = 44100, length = 512)
        val res3 = detector.detectPitch(third512)
        assertNotNull("Subsequent 512-sample call should detect E4", res3)
        assertEquals("E4", res3?.noteName)
    }
}
