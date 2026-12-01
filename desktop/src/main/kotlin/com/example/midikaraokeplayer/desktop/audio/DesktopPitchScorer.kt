package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.model.DesktopLyricsData
import com.example.midikaraokeplayer.desktop.model.DesktopMelodyNote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.min

/**
 * Real-time Vocal Pitch Scoring and Accuracy Engine for BosSingKaraokePC.
 * Compares live microphone input pitch from YinPitchDetector against the target MIDI melody notes.
 * Computes live feedback ("PERFECT", "GOOD", "MISS") and running videoke score.
 */
class DesktopPitchScorer(
    val micCapture: DesktopMicrophoneCapture = DesktopMicrophoneCapture(),
    val pitchDetector: YinPitchDetector = YinPitchDetector()
) {
    data class LiveScoreState(
        val micLevel: Float = 0f,
        val isSinging: Boolean = false,
        val singerMidiNote: Float = 0f,
        val singerNoteName: String = "--",
        val targetMidiNote: Int = 0,
        val targetNoteName: String = "--",
        val pitchDiffSemitones: Float = 0f,
        val signedDiffSemitones: Float = 0f,
        val pitchCentsOffset: Int = 0,
        val rating: String? = null, // "PERFECT", "GOOD", "MISS"
        val runningScore: Int = 0,
        val isMicEnabled: Boolean = false
    )

    companion object {
        private const val HISTORY_RETENTION_MS = 1500L
        private const val MAX_HISTORY_POINTS = 80

        /**
         * Returns the shortest signed octave-neutral pitch error in semitones in [-6.0, +6.0].
         * Negative means flat (singer below target), positive means sharp (singer above target).
         */
        fun computeSignedOctaveDiffSemitones(singerMidiNote: Float, referenceMidiNote: Float): Float {
            if (!singerMidiNote.isFinite() || !referenceMidiNote.isFinite()) return 0f
            val rawDiff = singerMidiNote - referenceMidiNote
            var wrapped = ((rawDiff % 12f) + 12f) % 12f
            if (wrapped > 6f) wrapped -= 12f
            return wrapped
        }

        /**
         * Aligns [singerMidiNote] by whole octaves (+/- 12 semitones) so it sits in the octave
         * nearest to [referenceMidiNote] while preserving exact fractional semitone & cent error.
         */
        fun alignPitchOctaveToReference(singerMidiNote: Float, referenceMidiNote: Float): Float {
            if (!singerMidiNote.isFinite() || singerMidiNote <= 0f) return referenceMidiNote
            if (!referenceMidiNote.isFinite()) return singerMidiNote
            val signedDiff = computeSignedOctaveDiffSemitones(singerMidiNote, referenceMidiNote)
            return referenceMidiNote + signedDiff
        }
    }

    data class PitchPoint(
        val midiNote: Float,
        val timestampMs: Long,
        val rating: String?
    )

    private val _scoreState = MutableStateFlow(LiveScoreState())
    val scoreState: StateFlow<LiveScoreState> = _scoreState.asStateFlow()

    private val pitchHistoryList = java.util.Collections.synchronizedList(mutableListOf<PitchPoint>())

    fun getPitchHistorySnapshot(): List<PitchPoint> {
        synchronized(pitchHistoryList) {
            return pitchHistoryList.toList()
        }
    }

    var scoringDifficulty: String = "NORMAL"
        private set

    fun setScoringDifficulty(difficulty: String) {
        val sanitized = if (difficulty in listOf("EASY", "NORMAL", "HARD")) difficulty else "NORMAL"
        scoringDifficulty = sanitized
    }

    private data class DifficultyThresholds(
        val perfectLimit: Float,
        val goodLimit: Float,
        val perfectScore: Float,
        val goodScore: Float,
        val missScore: Float
    )

    // Scoring accumulators
    private var totalVocalFrames = 0
    private var perfectHitFrames = 0
    private var goodHitFrames = 0
    private var missFrames = 0
    private var accumulatedScoreSum = 0f
    private var evaluatedFrameCount = 0

    var currentLyricsData: DesktopLyricsData = DesktopLyricsData()
    var currentSongKeyTranspose: Int = 0
    var currentPlaybackPositionMs: Long = 0L

    init {
        micCapture.onLevelChanged = { level ->
            _scoreState.value = _scoreState.value.copy(
                micLevel = level,
                isMicEnabled = micCapture.isActive
            )
        }

        micCapture.onAudioBuffer = { buffer, rms ->
            processAudioBuffer(buffer, rms)
        }
    }

    fun start(micIndex: Int = -1): Boolean {
        resetAccumulators()
        val ok = micCapture.start(micIndex)
        _scoreState.value = _scoreState.value.copy(isMicEnabled = ok)
        return ok
    }

    var isTwoFrameValidationEnabled: Boolean = false
    private var previousVoicedFrame: YinPitchDetector.PitchResult? = null
    private var previousVoicedPositionMs: Long = 0L
    private var previousTargetMidiNote: Int? = null

    fun stop() {
        micCapture.stop()
        DesktopAudioEngine.updateMicActivityLevel(0f)
        clearPendingValidation()
        _scoreState.value = _scoreState.value.copy(
            isMicEnabled = false,
            isSinging = false,
            rating = null
        )
    }

    fun clearPendingValidation() {
        previousVoicedFrame = null
        previousVoicedPositionMs = 0L
        previousTargetMidiNote = null
    }

    fun resetAccumulators() {
        totalVocalFrames = 0
        perfectHitFrames = 0
        goodHitFrames = 0
        missFrames = 0
        accumulatedScoreSum = 0f
        evaluatedFrameCount = 0
        clearPendingValidation()
        pitchHistoryList.clear()
        _scoreState.value = LiveScoreState(isMicEnabled = micCapture.isActive)
    }

    fun updatePlaybackContext(positionMs: Long, lyrics: DesktopLyricsData, keyTranspose: Int) {
        currentPlaybackPositionMs = positionMs
        currentLyricsData = lyrics
        currentSongKeyTranspose = keyTranspose
    }

    private fun appendPitchHistory(midiNote: Float, timestampMs: Long, rating: String?) {
        synchronized(pitchHistoryList) {
            pitchHistoryList.add(PitchPoint(midiNote, timestampMs, rating))
            pitchHistoryList.removeIf {
                timestampMs - it.timestampMs > HISTORY_RETENTION_MS || timestampMs + 200L < it.timestampMs
            }
            while (pitchHistoryList.size > MAX_HISTORY_POINTS) {
                pitchHistoryList.removeAt(0)
            }
        }
    }

    private fun processAudioBuffer(buffer: FloatArray, rms: Float) {
        DesktopAudioEngine.updateMicActivityLevel(rms)
        val pitchResult = pitchDetector.process(buffer, micCapture.silenceThreshold)

        if (!pitchResult.isVoiced || pitchResult.pitchHz <= 0f) {
            clearPendingValidation()
            _scoreState.value = _scoreState.value.copy(
                isSinging = false,
                rating = null
            )
            return
        }

        // Find target melody note at current playback position
        val targetNote = currentLyricsData.getActiveMelodyNote(currentPlaybackPositionMs)
        if (targetNote == null) {
            clearPendingValidation()
            // Keep visual pitch trail alive during free-singing / instrumental gaps without polluting final score
            appendPitchHistory(pitchResult.midiNote, currentPlaybackPositionMs, null)
            _scoreState.value = _scoreState.value.copy(
                isSinging = true,
                singerMidiNote = pitchResult.midiNote,
                singerNoteName = pitchResult.noteName,
                targetMidiNote = 0,
                targetNoteName = "--",
                pitchDiffSemitones = 0f,
                signedDiffSemitones = 0f,
                pitchCentsOffset = 0,
                rating = null
            )
            return
        }

        val currentTargetNoteNumber = (targetNote.noteNumber + currentSongKeyTranspose).coerceIn(0, 127)

        if (isTwoFrameValidationEnabled) {
            val prev = previousVoicedFrame
            val prevPos = previousVoicedPositionMs
            val prevTarget = previousTargetMidiNote

            val isSameTarget = (prevTarget == currentTargetNoteNumber)
            val isValidTwoFrames = prev != null &&
                    prev.isVoiced &&
                    isSameTarget &&
                    prev.certainty >= 0.60f &&
                    pitchResult.certainty >= 0.60f &&
                    (currentPlaybackPositionMs - prevPos) in 0L..250L

            previousVoicedFrame = pitchResult
            previousVoicedPositionMs = currentPlaybackPositionMs
            previousTargetMidiNote = currentTargetNoteNumber

            if (!isValidTwoFrames) {
                appendPitchHistory(pitchResult.midiNote, currentPlaybackPositionMs, null)
                _scoreState.value = _scoreState.value.copy(
                    isSinging = true,
                    singerMidiNote = pitchResult.midiNote,
                    singerNoteName = pitchResult.noteName,
                    rating = null
                )
                return
            }
        }

        totalVocalFrames++

        val transposedTarget = currentTargetNoteNumber
        val singerNote = pitchResult.midiNote
        val signedDiff = computeSignedOctaveDiffSemitones(singerNote, transposedTarget.toFloat())
        val diffSemitones = abs(signedDiff)
        val centsOffset = kotlin.math.round(signedDiff * 100f).toInt()

        val thresholds = when (scoringDifficulty) {
            "EASY" -> DifficultyThresholds(1.30f, 2.50f, 100f, 88f, 68f)
            "HARD" -> DifficultyThresholds(0.50f, 1.00f, 100f, 75f, 40f)
            else -> DifficultyThresholds(0.85f, 1.75f, 100f, 82f, 55f)
        }

        val rating = when {
            diffSemitones < thresholds.perfectLimit -> {
                perfectHitFrames++
                accumulatedScoreSum += thresholds.perfectScore
                evaluatedFrameCount++
                "PERFECT"
            }
            diffSemitones < thresholds.goodLimit -> {
                goodHitFrames++
                accumulatedScoreSum += thresholds.goodScore
                evaluatedFrameCount++
                "GOOD"
            }
            else -> {
                missFrames++
                accumulatedScoreSum += thresholds.missScore
                evaluatedFrameCount++
                "MISS"
            }
        }

        appendPitchHistory(pitchResult.midiNote, currentPlaybackPositionMs, rating)

        val targetName = YinPitchDetector.midiNoteToName(transposedTarget.toFloat())
        val running = if (evaluatedFrameCount > 0) {
            (accumulatedScoreSum / evaluatedFrameCount).toInt().coerceIn(50, 100)
        } else 0

        _scoreState.value = _scoreState.value.copy(
            isSinging = true,
            singerMidiNote = singerNote,
            singerNoteName = pitchResult.noteName,
            targetMidiNote = transposedTarget,
            targetNoteName = targetName,
            pitchDiffSemitones = diffSemitones,
            signedDiffSemitones = signedDiff,
            pitchCentsOffset = centsOffset,
            rating = rating,
            runningScore = running
        )
    }

    /**
     * Calculates authentic final score at the end of a performance.
     * Returns true authentic score if user vocalized, or null to trigger fallback arcade score.
     */
    fun computeFinalPerformanceScore(): Int? {
        if (evaluatedFrameCount < 15) {
            // Singer did not vocalize enough frames during melody notes
            return null
        }
        val rawScore = (accumulatedScoreSum / evaluatedFrameCount).toInt()
        val (bonusRatio, minFloor) = when (scoringDifficulty) {
            "EASY" -> 0.25 to 65
            "HARD" -> 0.55 to 50
            else -> 0.40 to 60
        }
        val accuracyBonus = if (perfectHitFrames > (evaluatedFrameCount * bonusRatio)) 5 else 0
        return (rawScore + accuracyBonus).coerceIn(minFloor, 100)
    }

    val isVocalDetectedDuringSong: Boolean
        get() = totalVocalFrames >= 20
}
