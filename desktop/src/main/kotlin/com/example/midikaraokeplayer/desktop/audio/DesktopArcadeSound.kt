package com.example.midikaraokeplayer.desktop.audio

import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure Java synthesized arcade sound effects for BosSing commercial coin & HUD feedback.
 * Generates classic videoke coin chime, credit sounds, and arcade alert tones with zero external files.
 */
object DesktopArcadeSound {

    /**
     * Synthesizes and plays the authentic 2-tone arcade coin chime (B5 988 Hz -> E6 1319 Hz).
     */
    fun playCoinChime() {
        Thread({
            try {
                val sampleRate = 44100f
                val dur1 = 0.08 // 80ms tone 1
                val dur2 = 0.38 // 380ms tone 2
                val totalSamples = ((dur1 + dur2) * sampleRate).toInt()
                val samples1 = (dur1 * sampleRate).toInt()

                val buf = ByteArray(totalSamples * 2)

                for (i in 0 until totalSamples) {
                    val t = i / sampleRate
                    val freq = if (i < samples1) 987.77 else 1318.51
                    val decay = if (i < samples1) {
                        1.0
                    } else {
                        exp(-7.0 * (t - dur1)) // Smooth natural ring-out decay
                    }
                    val sampleVal = (sin(2.0 * Math.PI * freq * t) * decay * 0.7 * 32767.0).toInt().coerceIn(-32768, 32767)

                    buf[i * 2] = (sampleVal and 0xFF).toByte()
                    buf[i * 2 + 1] = ((sampleVal shr 8) and 0xFF).toByte()
                }

                val format = AudioFormat(sampleRate, 16, 1, true, false)
                val ais = AudioInputStream(ByteArrayInputStream(buf), format, totalSamples.toLong())
                val clip = AudioSystem.getClip()
                clip.open(ais)
                clip.start()
            } catch (_: Exception) {}
        }, "ArcadeCoinChime").apply {
            isDaemon = true
            start()
        }
    }

    /**
     * Synthesizes a low-pitch warning buzzer for "Insert Coin / Out of Credits".
     */
    fun playBuzzerTone() {
        Thread({
            try {
                val sampleRate = 44100f
                val dur = 0.25
                val totalSamples = (dur * sampleRate).toInt()
                val buf = ByteArray(totalSamples * 2)

                for (i in 0 until totalSamples) {
                    val t = i / sampleRate
                    val sampleVal = (sin(2.0 * Math.PI * 150.0 * t) * 0.6 * 32767.0).toInt().coerceIn(-32768, 32767)
                    buf[i * 2] = (sampleVal and 0xFF).toByte()
                    buf[i * 2 + 1] = ((sampleVal shr 8) and 0xFF).toByte()
                }

                val format = AudioFormat(sampleRate, 16, 1, true, false)
                val ais = AudioInputStream(ByteArrayInputStream(buf), format, totalSamples.toLong())
                val clip = AudioSystem.getClip()
                clip.open(ais)
                clip.start()
            } catch (_: Exception) {}
        }, "ArcadeBuzzerTone").apply {
            isDaemon = true
            start()
        }
    }
}
