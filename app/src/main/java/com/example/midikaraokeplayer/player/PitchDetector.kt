package com.example.midikaraokeplayer.player

import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Result data class for real-time pitch detection.
 */
data class PitchResult(
    val frequencyHz: Float,
    val midiNote: Float,      // Continuous fractional MIDI note (e.g., 69.2f)
    val noteNumber: Int,      // Nearest integer MIDI note (e.g., 69 = A4)
    val noteName: String,     // Human-readable note name (e.g., "A4", "C#4")
    val centsOff: Float,      // Deviation in cents from nearest semitone (-50.0f to +50.0f)
    val clarity: Float,       // Confidence / periodicity (0.0f to 1.0f)
    val rmsEnergy: Float      // Signal energy / loudness
)

/**
 * Production-grade Pitch Detector based on the YIN pitch tracking algorithm (TarsosDSP standard).
 * Optimized for low-latency, real-time vocal pitch tracking on Android phones and TVs.
 *
 * Capabilities:
 * - Normalized float conversion to prevent 32-bit floating-point mantissa overflow.
 * - Fundamental frequency (F0) extraction from 50 Hz to 1200 Hz.
 * - Cumulative mean normalized difference function (CMNDF).
 * - Exact sub-sample parabolic interpolation for precise cent accuracy.
 * - Conversion to standard MIDI note numbers and note names.
 */
class PitchDetector(
    val sampleRate: Int = 16000,
    val threshold: Float = 0.25f,
    val minRmsThreshold: Float = 0.0002f
) {
    companion object {
        private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        /**
         * Converts frequency in Hz to continuous fractional MIDI note number (69 = A440).
         */
        fun frequencyToMidi(frequencyHz: Float): Float {
            if (frequencyHz <= 0f) return 0f
            return (69f + 12f * (ln(frequencyHz.toDouble() / 440.0) / ln(2.0))).toFloat()
        }

        /**
         * Converts integer MIDI note number (0..127) to standard note name string.
         */
        fun midiToNoteName(midiNote: Int): String {
            if (midiNote < 0 || midiNote > 127) return "--"
            val note = NOTE_NAMES[midiNote % 12]
            val octave = (midiNote / 12) - 1
            return "$note$octave"
        }
    }

    private val scratchLock = Any()
    private var scratchAudio = FloatArray(0)
    private var scratchYin = FloatArray(0)

    /**
     * Analyzes a 16-bit PCM mono audio buffer and extracts the fundamental singing pitch.
     * Normalizes short samples to [-1.0f, +1.0f] float space to eliminate floating-point precision loss.
     */
    fun detectPitch(
        buffer: ShortArray,
        length: Int = buffer.size,
        targetGuideFreqHz: Float = 0f
    ): PitchResult? {
        if (length < 256) return null

        if (com.example.midikaraokeplayer.RustBridge.USE_RUST_PITCH_DETECTOR) {
            val rustResult = runCatching {
                com.example.midikaraokeplayer.RustBridge.detectPitch(
                    pcm = buffer,
                    length = length,
                    sampleRate = sampleRate,
                    threshold = threshold,
                    minRmsThreshold = minRmsThreshold
                )
            }.getOrNull()

            if (rustResult != null && rustResult.size >= 5) {
                val freq = rustResult[0]
                val midiFloat = rustResult[1]
                val clarity = rustResult[2]
                val rms = rustResult[3]
                val cents = rustResult[4]

                // Vocal VAD & Leakage Suppressor:
                // Low-volume audio (rms < 0.0035f) during active song playback (targetGuideFreqHz > 55f)
                // is background speaker leakage / room audio, not active human vocal input.
                if (targetGuideFreqHz > 55f && rms < 0.0035f) {
                    return null
                }

                val roundedMidi = midiFloat.roundToInt().coerceIn(0, 127)
                return PitchResult(
                    frequencyHz = freq,
                    midiNote = midiFloat,
                    noteNumber = roundedMidi,
                    noteName = midiToNoteName(roundedMidi),
                    centsOff = cents,
                    clarity = clarity,
                    rmsEnergy = rms
                )
            }
        }

        synchronized(scratchLock) {
            if (scratchAudio.size < length) {
                scratchAudio = FloatArray(length)
            }
            val audio = scratchAudio

            // 1. Convert to normalized float array [-1.0f, +1.0f] and compute RMS
            var sumSquare = 0.0
            for (i in 0 until length) {
                val s = buffer[i] / 32768.0f
                audio[i] = s
                sumSquare += s * s
            }
            val rms = sqrt(sumSquare / length).toFloat()
            if (rms < minRmsThreshold) {
                return null
            }

            val halfLen = length / 2
            if (scratchYin.size < halfLen) {
                scratchYin = FloatArray(halfLen)
            }
            val yinBuffer = scratchYin

            // Step 1: Squared difference function (TarsosDSP Step 2)
            for (tau in 1 until halfLen) {
                var diff = 0.0f
                for (i in 0 until halfLen) {
                    val delta = audio[i] - audio[i + tau]
                    diff += delta * delta
                }
                yinBuffer[tau] = diff
            }

            // Step 2: Cumulative mean normalized difference function (TarsosDSP Step 3)
            yinBuffer[0] = 1.0f
            var runningSum = 0.0f
            for (tau in 1 until halfLen) {
                runningSum += yinBuffer[tau]
                yinBuffer[tau] = if (runningSum > 0f) {
                    (yinBuffer[tau] * tau) / runningSum
                } else {
                    1.0f
                }
            }

            // Step 3: Absolute thresholding constrained to human vocal range [45 Hz .. 1200 Hz] (TarsosDSP Step 4)
            val minTau = (sampleRate / 1200).coerceAtLeast(3)
            val maxTau = minOf(halfLen - 1, (sampleRate / 45))
            if (minTau >= maxTau) return null

            var tauEstimate = -1
            for (tau in minTau until maxTau) {
                if (yinBuffer[tau] < threshold) {
                    var localMin = tau
                    while (localMin + 1 < maxTau && yinBuffer[localMin + 1] < yinBuffer[localMin]) {
                        localMin++
                    }
                    tauEstimate = localMin
                    break
                }
            }

            if (tauEstimate == -1) {
                // Secondary fallback search for dip below 0.65f (handles noise / vocal rasp)
                var minVal = 1.0f
                var minTauEst = -1
                for (tau in minTau until maxTau) {
                    if (yinBuffer[tau] < minVal) {
                        minVal = yinBuffer[tau]
                        minTauEst = tau
                    }
                }
                if (minTauEst != -1 && minVal < 0.65f) {
                    tauEstimate = minTauEst
                } else {
                    return null
                }
            }

            // Step 4: Parabolic interpolation (TarsosDSP Step 5)
            val betterTau: Float
            if (tauEstimate < 1 || tauEstimate >= halfLen - 1) {
                betterTau = tauEstimate.toFloat()
            } else {
                val s0 = yinBuffer[tauEstimate - 1]
                val s1 = yinBuffer[tauEstimate]
                val s2 = yinBuffer[tauEstimate + 1]
                val denom = 2.0f * (2.0f * s1 - s2 - s0)
                betterTau = if (denom != 0.0f) {
                    tauEstimate + (s2 - s0) / denom
                } else {
                    tauEstimate.toFloat()
                }
            }

            val freq = sampleRate.toFloat() / betterTau
            if (freq < 45f || freq > 1400f) return null

            val midiFloat = frequencyToMidi(freq)
            val roundedMidi = midiFloat.roundToInt().coerceIn(0, 127)
            val cents = (midiFloat - roundedMidi) * 100.0f
            val clarity = (1.0f - yinBuffer[tauEstimate]).coerceIn(0f, 1f)

            return PitchResult(
                frequencyHz = freq,
                midiNote = midiFloat,
                noteNumber = roundedMidi,
                noteName = midiToNoteName(roundedMidi),
                centsOff = cents,
                clarity = clarity,
                rmsEnergy = rms
            )
        }
    }
}
