package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.model.DesktopLyricsData
import com.example.midikaraokeplayer.desktop.model.DesktopMelodyNote
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import kotlin.math.sin
import kotlin.math.sqrt

class DesktopPitchScorerTest {

    private lateinit var scorer: DesktopPitchScorer
    private val sampleRate = 44100f
    private val bufferSize = 2048

    @Before
    fun setUp() {
        scorer = DesktopPitchScorer()
        scorer.resetAccumulators()
    }

    private fun generateSineWaveBuffer(frequencyHz: Float, amplitude: Float = 0.5f): Pair<FloatArray, Float> {
        val buffer = FloatArray(bufferSize) { i ->
            (sin(2.0 * Math.PI * frequencyHz * i / sampleRate) * amplitude).toFloat()
        }
        var sumSquares = 0f
        for (sample in buffer) {
            sumSquares += sample * sample
        }
        val rms = sqrt(sumSquares / bufferSize)
        return Pair(buffer, rms)
    }

    @Test
    fun testA_SilenceHandling() {
        val silentBuffer = FloatArray(bufferSize) { 0.0f }
        val targetNote = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 3000L) // A4 (440 Hz)
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(targetNote))

        scorer.updatePlaybackContext(positionMs = 1500L, lyrics = lyricsData, keyTranspose = 0)

        // Invoke internal buffer processing via scorer's process function
        val pitchResult = scorer.pitchDetector.process(silentBuffer, scorer.micCapture.silenceThreshold)
        assertFalse("Silent buffer must not be voiced", pitchResult.isVoiced)
        assertEquals(0.0f, pitchResult.pitchHz, 0.001f)

        // Verify state remains unvoiced
        val state = scorer.scoreState.value
        assertFalse("Singer state must be false on silence", state.isSinging)
        assertNull("Rating must be null on silence", state.rating)
        assertNull("Final score must be null when insufficient vocal frames received", scorer.computeFinalPerformanceScore())
    }

    @Test
    fun testB_PerfectA4PitchMatching() {
        val (buffer, rms) = generateSineWaveBuffer(440.0f)
        val targetNote = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 3000L) // A4 (440 Hz)
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(targetNote))

        scorer.updatePlaybackContext(positionMs = 1500L, lyrics = lyricsData, keyTranspose = 0)

        val pitchResult = scorer.pitchDetector.process(buffer, scorer.micCapture.silenceThreshold)
        assertTrue("440 Hz sine wave must be voiced", pitchResult.isVoiced)
        assertEquals(440.0f, pitchResult.pitchHz, 5.0f)
        assertEquals(69.0f, pitchResult.midiNote, 0.2f)

        // Simulate 20 consecutive audio buffer frames (1 full second)
        for (i in 0 until 20) {
            val (fBuf, fRms) = generateSineWaveBuffer(440.0f)
            scorer.pitchScorerProcessBuffer(fBuf, fRms)
        }

        val state = scorer.scoreState.value
        assertTrue("Singer must be detected as singing", state.isSinging)
        assertEquals(69, state.targetMidiNote)
        assertEquals("PERFECT", state.rating)

        val finalScore = scorer.computeFinalPerformanceScore()
        assertNotNull("Final performance score must be calculated", finalScore)
        assertTrue("Score for PERFECT pitch must be >= 90", finalScore!! >= 90)
    }

    @Test
    fun testC_OctaveNeutralA3PitchMatching() {
        val (buffer, rms) = generateSineWaveBuffer(220.0f) // A3 (220 Hz, 1 octave below A4)
        val targetNote = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 3000L) // A4 (440 Hz)
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(targetNote))

        scorer.updatePlaybackContext(positionMs = 1500L, lyrics = lyricsData, keyTranspose = 0)

        for (i in 0 until 20) {
            val (fBuf, fRms) = generateSineWaveBuffer(220.0f)
            scorer.pitchScorerProcessBuffer(fBuf, fRms)
        }

        val state = scorer.scoreState.value
        assertTrue("Singer singing 1 octave lower must be detected", state.isSinging)
        assertEquals(69, state.targetMidiNote)
        assertEquals("Octave-neutral 220 Hz match against 440 Hz target must yield PERFECT", "PERFECT", state.rating)

        val finalScore = scorer.computeFinalPerformanceScore()
        assertNotNull("Final score must be calculated for octave-neutral singing", finalScore)
        assertTrue("Score for octave-neutral PERFECT pitch must be >= 90", finalScore!! >= 90)
    }

    @Test
    fun testQuietSingingLowLevelSignal() {
        // Low amplitude 440 Hz sine wave yielding RMS ~ 0.010 (above new 0.008 threshold)
        val (buffer, rms) = generateSineWaveBuffer(440.0f, amplitude = 0.015f)
        assertTrue("RMS $rms must be above 0.008 silence threshold", rms in 0.008f..0.015f)

        val targetNote = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 3000L)
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(targetNote))

        scorer.updatePlaybackContext(positionMs = 1500L, lyrics = lyricsData, keyTranspose = 0)

        for (i in 0 until 20) {
            val (fBuf, fRms) = generateSineWaveBuffer(440.0f, amplitude = 0.015f)
            scorer.pitchScorerProcessBuffer(fBuf, fRms)
        }

        val state = scorer.scoreState.value
        assertTrue("Quiet singing above 0.008 RMS threshold must be voiced and detected", state.isSinging)
        assertEquals("PERFECT", state.rating)
    }

    @Test
    fun testBelowThresholdSignalUnvoiced() {
        // Very low amplitude 440 Hz sine wave yielding RMS ~ 0.004 (below new 0.008 threshold)
        val (buffer, rms) = generateSineWaveBuffer(440.0f, amplitude = 0.005f)
        assertTrue("RMS $rms must be below 0.008 silence threshold", rms < 0.008f)

        val pitchResult = scorer.pitchDetector.process(buffer, scorer.micCapture.silenceThreshold)
        assertFalse("Signal below 0.008 RMS threshold must remain unvoiced", pitchResult.isVoiced)

        scorer.pitchScorerProcessBuffer(buffer, rms)
        val state = scorer.scoreState.value
        assertFalse("Singer state must be false below silence threshold", state.isSinging)
        assertNull("Rating must be null below silence threshold", state.rating)
    }

    @Test
    fun testD_WrongNoteClassification() {
        val (buffer, rms) = generateSineWaveBuffer(523.25f) // C5 (523.25 Hz, ~3 semitones above A4)
        val targetNote = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 3000L) // A4 (440 Hz)
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(targetNote))

        scorer.updatePlaybackContext(positionMs = 1500L, lyrics = lyricsData, keyTranspose = 0)

        for (i in 0 until 20) {
            val (fBuf, fRms) = generateSineWaveBuffer(523.25f)
            scorer.pitchScorerProcessBuffer(fBuf, fRms)
        }

        val state = scorer.scoreState.value
        assertTrue("Singer must be detected", state.isSinging)
        assertEquals(69, state.targetMidiNote)
        assertEquals("Wrong note (C5 vs A4 target) must be classified as MISS", "MISS", state.rating)

        val finalScore = scorer.computeFinalPerformanceScore()
        assertNotNull("Final score must be calculated", finalScore)
        assertTrue("Score for wrong note MISS pitch must be <= 65", finalScore!! <= 65)
    }

    @Test
    fun testE_InstrumentalGapNoScoring() {
        val (buffer, rms) = generateSineWaveBuffer(440.0f)
        val targetNote = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 3000L) // Target note at 1s-4s
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(targetNote))

        // Set playback position to 20,000 ms (20s - instrumental gap far outside target note)
        scorer.updatePlaybackContext(positionMs = 20000L, lyrics = lyricsData, keyTranspose = 0)

        for (i in 0 until 20) {
            val (fBuf, fRms) = generateSineWaveBuffer(440.0f)
            scorer.pitchScorerProcessBuffer(fBuf, fRms)
        }

        val state = scorer.scoreState.value
        assertTrue("Singer voice must be detected during gap", state.isSinging)
        assertNull("Rating must be null during instrumental gap (no target note)", state.rating)

        val finalScore = scorer.computeFinalPerformanceScore()
        assertNull("Final performance score must be null when no evaluated frames during target notes occurred", finalScore)
    }

    @Test
    fun testTwoFramePitchValidationMode() {
        val targetNote = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 3000L) // A4 (440 Hz)
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(targetNote))

        // Enable two-frame validation mode
        scorer.isTwoFrameValidationEnabled = true
        scorer.updatePlaybackContext(positionMs = 1500L, lyrics = lyricsData, keyTranspose = 0)

        val (buffer, rms) = generateSineWaveBuffer(440.0f)

        // 1. First frame alone: Pending validation, rating must remain null
        scorer.pitchScorerProcessBuffer(buffer, rms)
        assertNull("First frame alone must NOT produce a rating in 2-frame mode", scorer.scoreState.value.rating)

        // 2. Second frame: Two consecutive valid frames, rating must evaluate to PERFECT
        scorer.updatePlaybackContext(positionMs = 1546L, lyrics = lyricsData, keyTranspose = 0)
        scorer.pitchScorerProcessBuffer(buffer, rms)
        assertEquals("Second consecutive frame must validate and evaluate to PERFECT", "PERFECT", scorer.scoreState.value.rating)

        // 3. One voiced frame followed by an unvoiced silent frame clears pending state
        scorer.updatePlaybackContext(positionMs = 1600L, lyrics = lyricsData, keyTranspose = 0)
        scorer.pitchScorerProcessBuffer(FloatArray(bufferSize) { 0.0f }, 0.0f)
        assertNull("Unvoiced frame must clear rating", scorer.scoreState.value.rating)

        // 4. Two frames separated by > 250ms do not pair together
        scorer.updatePlaybackContext(positionMs = 2000L, lyrics = lyricsData, keyTranspose = 0)
        scorer.pitchScorerProcessBuffer(buffer, rms) // Frame at 2000ms
        assertNull("First frame at 2000ms must be pending", scorer.scoreState.value.rating)

        scorer.updatePlaybackContext(positionMs = 2300L, lyrics = lyricsData, keyTranspose = 0) // Frame at 2300ms (>250ms gap)
        scorer.pitchScorerProcessBuffer(buffer, rms)
        assertNull("Frame separated by >250ms gap must NOT pair with previous frame", scorer.scoreState.value.rating)

        // 5. Reset accumulators clears pending frame state
        scorer.resetAccumulators()
        scorer.updatePlaybackContext(positionMs = 2500L, lyrics = lyricsData, keyTranspose = 0)
        scorer.pitchScorerProcessBuffer(buffer, rms)
        assertNull("Pending validation frame must be cleared after resetAccumulators", scorer.scoreState.value.rating)

        // Disable two-frame validation mode for clean cleanup
        scorer.isTwoFrameValidationEnabled = false
    }

    @Test
    fun testTwoFrameTargetChangeAndInstrumentalInvalidation() {
        val noteA4 = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 2000L) // A4 (1s-3s)
        val noteB4 = DesktopMelodyNote(noteNumber = 71, startMs = 3000L, durationMs = 2000L) // B4 (3s-5s)
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(noteA4, noteB4))

        scorer.isTwoFrameValidationEnabled = true

        // 1. Frame 1 on target note A4 (A4 pending)
        scorer.updatePlaybackContext(positionMs = 2950L, lyrics = lyricsData, keyTranspose = 0)
        val (bufA4, rmsA4) = generateSineWaveBuffer(440.0f)
        scorer.pitchScorerProcessBuffer(bufA4, rmsA4)
        assertNull("Pending frame on A4 must not score alone", scorer.scoreState.value.rating)

        // 2. Frame 2 transitions to target note B4 (493.88 Hz): Target changed from A4 -> B4!
        scorer.updatePlaybackContext(positionMs = 3050L, lyrics = lyricsData, keyTranspose = 0)
        val (bufB4, rmsB4) = generateSineWaveBuffer(493.88f)
        scorer.pitchScorerProcessBuffer(bufB4, rmsB4)
        assertNull("Target change A4 -> B4 must invalidate pending A4 frame and NOT pair with B4", scorer.scoreState.value.rating)

        // 3. Second frame on B4: Now pairs with previous B4 frame and scores
        scorer.updatePlaybackContext(positionMs = 3096L, lyrics = lyricsData, keyTranspose = 0)
        scorer.pitchScorerProcessBuffer(bufB4, rmsB4)
        assertEquals("Second consecutive frame on B4 must validate and evaluate to PERFECT", "PERFECT", scorer.scoreState.value.rating)

        // 4. Transition to instrumental gap invalidates pending state
        scorer.updatePlaybackContext(positionMs = 10000L, lyrics = lyricsData, keyTranspose = 0) // Gap (no target note)
        scorer.pitchScorerProcessBuffer(bufA4, rmsA4)
        assertNull("Instrumental gap must clear pending frame state", scorer.scoreState.value.rating)

        scorer.isTwoFrameValidationEnabled = false
    }

    @Test
    fun testFeatureFlagOffPreservesSingleFrameBehavior() {
        val targetNote = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 3000L) // A4 (440 Hz)
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(targetNote))

        // Ensure default feature flag is OFF
        assertFalse("Default two-frame validation flag must be false", scorer.isTwoFrameValidationEnabled)
        scorer.updatePlaybackContext(positionMs = 1500L, lyrics = lyricsData, keyTranspose = 0)

        val (buffer, rms) = generateSineWaveBuffer(440.0f)

        // Single frame must produce immediate PERFECT rating when flag is OFF
        scorer.pitchScorerProcessBuffer(buffer, rms)
        assertEquals("Single frame must score immediately when 2-frame flag is OFF", "PERFECT", scorer.scoreState.value.rating)
    }

    @Test
    fun testYinNoteRoundingDcRejectionAndHighFreqImmunity() {
        assertEquals("68.98 (2 cents below A4) must round to A4, not G#4", "A4", YinPitchDetector.midiNoteToName(68.98f))
        assertEquals("60.49 must round to C4", "C4", YinPitchDetector.midiNoteToName(60.49f))
        assertEquals("60.51 must round to C#4", "C#4", YinPitchDetector.midiNoteToName(60.51f))
        assertEquals("--", YinPitchDetector.midiNoteToName(0f))

        // Constant DC-offset silence must NOT trigger voiced detection
        val dcSilence = FloatArray(bufferSize) { 0.05f }
        val dcResult = scorer.pitchDetector.process(dcSilence, scorer.micCapture.silenceThreshold)
        assertFalse("DC offset silence must remain unvoiced", dcResult.isVoiced)

        // 440 Hz vocal tone + DC offset + ultrasonic/high-frequency sibilance (2600 Hz)
        val contaminated = FloatArray(bufferSize) { i ->
            val vocal = sin(2.0 * Math.PI * 440.0 * i / sampleRate) * 0.45
            val sibilance = sin(2.0 * Math.PI * 2600.0 * i / sampleRate) * 0.08
            (vocal + sibilance + 0.04).toFloat()
        }
        val cleanResult = scorer.pitchDetector.process(contaminated, scorer.micCapture.silenceThreshold)
        assertTrue("440 Hz with DC offset & high-frequency component must be voiced", cleanResult.isVoiced)
        assertEquals("A4", cleanResult.noteName)
        assertEquals(69.0f, cleanResult.midiNote, 0.25f)
    }

    @Test
    fun testOctaveAlignmentAndSignedCentsTelemetry() {
        assertEquals(0.0f, DesktopPitchScorer.computeSignedOctaveDiffSemitones(57.0f, 69.0f), 0.001f)
        assertEquals(69.25f, DesktopPitchScorer.alignPitchOctaveToReference(57.25f, 69.0f), 0.001f)
        assertEquals(68.80f, DesktopPitchScorer.alignPitchOctaveToReference(80.80f, 69.0f), 0.001f)

        // Sing ~25 cents sharp above A3 (~223.21 Hz) against A4 (69) target
        val targetNote = DesktopMelodyNote(noteNumber = 69, startMs = 1000L, durationMs = 3000L)
        val lyricsData = DesktopLyricsData(melodyNotes = listOf(targetNote))
        scorer.updatePlaybackContext(positionMs = 1500L, lyrics = lyricsData, keyTranspose = 0)

        val sharpA3Hz = 440.0f * Math.pow(2.0, (57.25 - 69.0) / 12.0).toFloat()
        val (buf, rms) = generateSineWaveBuffer(sharpA3Hz)
        scorer.pitchScorerProcessBuffer(buf, rms)

        val state = scorer.scoreState.value
        assertEquals("PERFECT", state.rating)
        assertTrue("Signed diff must be positive (+sharp): ${state.signedDiffSemitones}", state.signedDiffSemitones in 0.15f..0.35f)
        assertTrue("Cents offset must be positive (+25c +/-10c): ${state.pitchCentsOffset}", state.pitchCentsOffset in 15..35)
    }

    @Test
    fun testFreeSingingTrailDoesNotPolluteFinalScoreAndRibbonBounds() {
        val note = DesktopMelodyNote(noteNumber = 64, startMs = 5000L, durationMs = 1000L)
        val lyrics = DesktopLyricsData(melodyNotes = listOf(note))
        assertNotNull("Nearest melody note helper must bridge 400ms gap", lyrics.getNearestMelodyNote(4600L, maxGapMs = 500L))
        assertNull("Nearest melody note helper must return null beyond maxGapMs", lyrics.getNearestMelodyNote(1000L, maxGapMs = 500L))

        // Sing during instrumental gap (no active target note)
        scorer.updatePlaybackContext(positionMs = 1500L, lyrics = lyrics, keyTranspose = 0)
        val (buf, rms) = generateSineWaveBuffer(440.0f)
        repeat(20) { idx ->
            scorer.updatePlaybackContext(positionMs = 1500L + (idx * 20L), lyrics = lyrics, keyTranspose = 0)
            scorer.pitchScorerProcessBuffer(buf, rms)
        }

        assertTrue("Free singing during gap must record pitch trail points", scorer.getPitchHistorySnapshot().isNotEmpty())
        assertNull("Free singing trail point rating must remain null", scorer.getPitchHistorySnapshot().last().rating)
        assertNull("Final score must remain null when no target note frames were evaluated", scorer.computeFinalPerformanceScore())

        val cleanBounds = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.computePitchRibbonBounds(1280, 720, false)
        val bannerBounds = com.example.midikaraokeplayer.desktop.ui.DesktopStageWindow.computePitchRibbonBounds(1280, 720, true)
        assertTrue("Clean stage ribbon must sit below top HUD pills (>= 66px)", cleanBounds.y >= 66f)
        assertTrue("Top-banner stage ribbon must shift below banners (>= 140px)", bannerBounds.y >= 140f)
        assertTrue("Ribbon must stay above default bottom lyric zone (< 280px)", bannerBounds.y + bannerBounds.height < 280f)
    }

    private fun DesktopPitchScorer.pitchScorerProcessBuffer(buffer: FloatArray, rms: Float) {
        val method = DesktopPitchScorer::class.java.getDeclaredMethod("processAudioBuffer", FloatArray::class.java, Float::class.javaPrimitiveType)
        method.isAccessible = true
        method.invoke(this, buffer, rms)
    }
}
