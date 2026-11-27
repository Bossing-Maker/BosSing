package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * High-accuracy, low-latency YIN fundamental pitch detection algorithm for singing voice.
 * Operates on monophonic PCM audio buffers.
 * Converts frequency ($F_0$ in Hz) to fractional MIDI note numbers and note names.
 */
class YinPitchDetector(
    val sampleRate: Float = 44100f,
    val bufferSize: Int = 2048,
    val threshold: Float = 0.15f
) {
    private val halfBuffer = bufferSize / 2
    private val differenceBuffer = FloatArray(halfBuffer)
    private val cmndBuffer = FloatArray(halfBuffer)

    data class PitchResult(
        val pitchHz: Float,
        val midiNote: Float,
        val noteName: String,
        val rmsVolume: Float,
        val isVoiced: Boolean,
        val certainty: Float
    )

    companion object {
        private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        fun midiNoteToName(midiNote: Float): String {
            val rounded = midiNote.toInt().coerceIn(0, 127)
            val note = NOTE_NAMES[rounded % 12]
            val octave = (rounded / 12) - 1
            return "$note$octave"
        }

        fun hzToMidiNote(freqHz: Float): Float {
            if (freqHz <= 0f) return 0f
            return 69f + 12f * (ln(freqHz / 440.0) / ln(2.0)).toFloat()
        }

        fun midiNoteToHz(note: Int): Float {
            return (440.0 * Math.pow(2.0, (note - 69.0) / 12.0)).toFloat()
        }
    }

    /**
     * Analyzes a mono float buffer (normalized between -1.0f and 1.0f) and detects pitch.
     */
    fun process(buffer: FloatArray, silenceThreshold: Float = 0.008f): PitchResult {
        val n = buffer.size.coerceAtMost(bufferSize)
        if (n < halfBuffer) {
            return PitchResult(0f, 0f, "--", 0f, false, 0f)
        }

        if (DesktopRustBridge.isRustLoaded) {
            val shortBuf = ShortArray(n)
            for (i in 0 until n) {
                shortBuf[i] = (buffer[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            }

            val rustResult = runCatching {
                DesktopRustBridge.detectPitch(
                    pcm = shortBuf,
                    length = n,
                    sampleRate = sampleRate.toInt(),
                    threshold = threshold,
                    minRmsThreshold = silenceThreshold
                )
            }.getOrNull()

            if (rustResult != null && rustResult.size >= 5) {
                val freq = rustResult[0]
                val midiFloat = rustResult[1]
                val clarity = rustResult[2]
                val rms = rustResult[3]
                if (freq > 0f) {
                    return PitchResult(
                        pitchHz = freq,
                        midiNote = midiFloat,
                        noteName = midiNoteToName(midiFloat),
                        rmsVolume = rms,
                        isVoiced = true,
                        certainty = clarity
                    )
                }
            }
        }

        // 1. Calculate RMS volume (energy)
        var sumSquares = 0f
        for (i in 0 until n) {
            sumSquares += buffer[i] * buffer[i]
        }
        val rms = sqrt(sumSquares / n)

        if (rms < silenceThreshold) {
            return PitchResult(0f, 0f, "--", rms, false, 0f)
        }

        // 2. YIN Difference function
        for (tau in 0 until halfBuffer) {
            var diffSum = 0f
            for (i in 0 until halfBuffer) {
                val delta = buffer[i] - buffer[i + tau]
                diffSum += delta * delta
            }
            differenceBuffer[tau] = diffSum
        }

        // 3. Cumulative mean normalized difference (CMND)
        cmndBuffer[0] = 1f
        var runningSum = 0f
        for (tau in 1 until halfBuffer) {
            runningSum += differenceBuffer[tau]
            cmndBuffer[tau] = if (runningSum > 0f) {
                differenceBuffer[tau] * tau / runningSum
            } else 1f
        }

        // 4. Absolute threshold searching
        var tauEstimate = -1
        for (tau in 2 until halfBuffer) {
            if (cmndBuffer[tau] < threshold) {
                var localMin = tau
                while (localMin + 1 < halfBuffer && cmndBuffer[localMin + 1] < cmndBuffer[localMin]) {
                    localMin++
                }
                tauEstimate = localMin
                break
            }
        }

        if (tauEstimate == -1) {
            // Find global minimum if no threshold dip was found
            var minVal = Float.MAX_VALUE
            var minIdx = -1
            for (tau in 2 until halfBuffer) {
                if (cmndBuffer[tau] < minVal) {
                    minVal = cmndBuffer[tau]
                    minIdx = tau
                }
            }
            if (minIdx > 0 && minVal < 0.35f) {
                tauEstimate = minIdx
            } else {
                return PitchResult(0f, 0f, "--", rms, false, 0f)
            }
        }

        // 5. Parabolic interpolation for sub-sample accuracy
        val refinedTau: Float = if (tauEstimate > 0 && tauEstimate < halfBuffer - 1) {
            val alpha = cmndBuffer[tauEstimate - 1]
            val beta = cmndBuffer[tauEstimate]
            val gamma = cmndBuffer[tauEstimate + 1]
            val denom = 2f * (2f * beta - alpha - gamma)
            if (denom != 0f) {
                tauEstimate + ((gamma - alpha) / denom)
            } else {
                tauEstimate.toFloat()
            }
        } else {
            tauEstimate.toFloat()
        }

        if (refinedTau <= 0f) {
            return PitchResult(0f, 0f, "--", rms, false, 0f)
        }

        val pitchHz = sampleRate / refinedTau

        // Human singing voice filter: roughly 65 Hz (C2) to 1100 Hz (C6)
        if (pitchHz !in 65f..1150f) {
            return PitchResult(0f, 0f, "--", rms, false, 0f)
        }

        val midiNote = hzToMidiNote(pitchHz)
        val noteName = midiNoteToName(midiNote)
        val dipVal = cmndBuffer[tauEstimate.coerceIn(0, halfBuffer - 1)]
        val certainty = (1f - dipVal).coerceIn(0f, 1f)

        return PitchResult(
            pitchHz = pitchHz,
            midiNote = midiNote,
            noteName = noteName,
            rmsVolume = rms,
            isVoiced = true,
            certainty = certainty
        )
    }
}
