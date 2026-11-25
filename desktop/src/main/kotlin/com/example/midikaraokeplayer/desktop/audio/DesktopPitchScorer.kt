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
        val rating: String? = null, // "PERFECT", "GOOD", "MISS"
        val runningScore: Int = 0,
        val isMicEnabled: Boolean = false
    )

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

    fun stop() {
        micCapture.stop()
        _scoreState.value = _scoreState.value.copy(
            isMicEnabled = false,
            isSinging = false,
            rating = null
        )
    }

    fun resetAccumulators() {
        totalVocalFrames = 0
        perfectHitFrames = 0
        goodHitFrames = 0
        missFrames = 0
        accumulatedScoreSum = 0f
        evaluatedFrameCount = 0
        pitchHistoryList.clear()
        _scoreState.value = LiveScoreState(isMicEnabled = micCapture.isActive)
    }

    fun updatePlaybackContext(positionMs: Long, lyrics: DesktopLyricsData, keyTranspose: Int) {
        currentPlaybackPositionMs = positionMs
        currentLyricsData = lyrics
        currentSongKeyTranspose = keyTranspose
    }

    private fun processAudioBuffer(buffer: FloatArray, rms: Float) {
        val pitchResult = pitchDetector.process(buffer, micCapture.silenceThreshold)

        if (!pitchResult.isVoiced || pitchResult.pitchHz <= 0f) {
            _scoreState.value = _scoreState.value.copy(
                isSinging = false,
                rating = null
            )
            return
        }

        totalVocalFrames++

        // Find target melody note at current playback position
        val targetNote = currentLyricsData.getActiveMelodyNote(currentPlaybackPositionMs)
        val (transposedTarget, rating) = if (targetNote != null) {
            val transposed = (targetNote.noteNumber + currentSongKeyTranspose).coerceIn(0, 127)
            val singerNote = pitchResult.midiNote
            val diffRaw = abs(singerNote - transposed)
            val diffInOctave = (diffRaw % 12f)
            val diffSemitones = min(diffInOctave, 12f - diffInOctave)

            val r = when {
                diffSemitones < 0.85f -> {
                    perfectHitFrames++
                    accumulatedScoreSum += 100f
                    evaluatedFrameCount++
                    "PERFECT"
                }
                diffSemitones < 1.75f -> {
                    goodHitFrames++
                    accumulatedScoreSum += 82f
                    evaluatedFrameCount++
                    "GOOD"
                }
                else -> {
                    missFrames++
                    accumulatedScoreSum += 55f
                    evaluatedFrameCount++
                    "MISS"
                }
            }
            Pair(transposed, r)
        } else {
            Pair(0, null)
        }

        synchronized(pitchHistoryList) {
            pitchHistoryList.add(PitchPoint(pitchResult.midiNote, currentPlaybackPositionMs, rating))
            pitchHistoryList.removeIf { currentPlaybackPositionMs - it.timestampMs > 1000L || currentPlaybackPositionMs < it.timestampMs }
            while (pitchHistoryList.size > 60) {
                pitchHistoryList.removeAt(0)
            }
        }

        if (targetNote != null && rating != null) {
            val targetName = YinPitchDetector.midiNoteToName(transposedTarget.toFloat())
            val singerNote = pitchResult.midiNote
            val diffRaw = abs(singerNote - transposedTarget)
            val diffInOctave = (diffRaw % 12f)
            val diffSemitones = min(diffInOctave, 12f - diffInOctave)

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
                rating = rating,
                runningScore = running
            )
        } else {
            _scoreState.value = _scoreState.value.copy(
                isSinging = true,
                singerMidiNote = pitchResult.midiNote,
                singerNoteName = pitchResult.noteName,
                rating = null
            )
        }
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
        val accuracyBonus = if (perfectHitFrames > (evaluatedFrameCount * 0.4)) 5 else 0
        return (rawScore + accuracyBonus).coerceIn(60, 100)
    }

    val isVocalDetectedDuringSong: Boolean
        get() = totalVocalFrames >= 20
}
