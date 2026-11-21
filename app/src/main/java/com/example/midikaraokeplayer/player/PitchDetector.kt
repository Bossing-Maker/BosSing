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
 * Production-grade Pitch Detector based on the YIN / Normalized Autocorrelation algorithm.
 * Optimized for low-latency, real-time vocal pitch tracking on Android devices.
 *
 * Capabilities:
 * - Fundamental frequency (F0) extraction from 65 Hz (C2) to 1200 Hz (D6).
 * - RMS energy gate to suppress background ambient noise and mic silence.
 * - Sub-sample parabolic interpolation for accurate cents calibration.
 * - Conversion to standard MIDI note numbers and note names.
 */
class PitchDetector(
    val sampleRate: Int = 16000,
    val threshold: Float = 0.20f,
    val minRmsThreshold: Float = 6f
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

    /**
     * Analyzes a 16-bit PCM mono audio buffer and extracts the fundamental singing pitch.
     * Returns null if unvoiced, silent, or below clarity threshold.
     */
    fun detectPitch(buffer: ShortArray, length: Int = buffer.size): PitchResult? {
        if (length < 256) return null

        // 1. RMS Energy check
        var sumSquare = 0.0
        for (i in 0 until length) {
            val s = buffer[i].toDouble()
            sumSquare += s * s
        }
        val rms = sqrt(sumSquare / length).toFloat()
        if (rms < minRmsThreshold) {
            return null
        }

        val halfLen = length / 2
        val yinBuffer = FloatArray(halfLen)

        // Step 1: Squared difference function
        for (tau in 0 until halfLen) {
            var diff = 0.0f
            for (i in 0 until halfLen) {
                val delta = (buffer[i] - buffer[i + tau]).toFloat()
                diff += delta * delta
            }
            yinBuffer[tau] = diff
        }

        // Step 2: Cumulative mean normalized difference function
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

        // Step 3: Absolute thresholding
        var tauEstimate = -1
        for (tau in 2 until halfLen) {
            if (yinBuffer[tau] < threshold) {
                var localMin = tau
                while (localMin + 1 < halfLen && yinBuffer[localMin + 1] < yinBuffer[localMin]) {
                    localMin++
                }
                tauEstimate = localMin
                break
            }
        }

        if (tauEstimate == -1) {
            // Secondary fallback search for dip
            var minVal = 1.0f
            var minTau = -1
            for (tau in 2 until halfLen) {
                if (yinBuffer[tau] < minVal) {
                    minVal = yinBuffer[tau]
                    minTau = tau
                }
            }
            if (minTau != -1 && minVal < 0.50f) {
                tauEstimate = minTau
            } else {
                return null
            }
        }

        // Step 4: Parabolic interpolation for sub-sample precision
        val s0: Float
        val s1 = yinBuffer[tauEstimate]
        val s2: Float
        if (tauEstimate > 0 && tauEstimate < halfLen - 1) {
            s0 = yinBuffer[tauEstimate - 1]
            s2 = yinBuffer[tauEstimate + 1]
        } else {
            s0 = s1
            s2 = s1
        }

        val denom = 2.0f * (s0 - 2.0f * s1 + s2)
        val deltaTau = if (denom != 0.0f) {
            (s0 - s2) / denom
        } else {
            0.0f
        }
        val betterTau = (tauEstimate + deltaTau.coerceIn(-1.0f, 1.0f)).coerceAtLeast(1.0f)

        val freq = sampleRate.toFloat() / betterTau
        if (freq < 50f || freq > 1400f) return null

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
