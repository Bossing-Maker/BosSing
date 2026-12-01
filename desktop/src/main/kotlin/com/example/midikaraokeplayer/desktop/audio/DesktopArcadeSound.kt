package com.example.midikaraokeplayer.desktop.audio

import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.LineEvent
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure Java synthesized arcade sound effects for BosSing commercial coin & HUD feedback.
 * Generates classic videoke coin chime, credit sounds, and arcade alert tones with zero external files.
 */
object DesktopArcadeSound {

    private fun playMonoPcmBuffer(monoBuf: ByteArray, sampleRate: Float, totalSamples: Int) {
        val stereoFormat = AudioFormat(sampleRate, 16, 2, true, false)
        val monoFormat = AudioFormat(sampleRate, 16, 1, true, false)
        val clip = DesktopAudioDeviceHelper.openClip(stereoFormat)
            ?: DesktopAudioDeviceHelper.openClip(monoFormat)
            ?: return

        clip.addLineListener { event ->
            if (event.type == LineEvent.Type.STOP) {
                runCatching { clip.close() }
            }
        }

        val useStereo = runCatching {
            val stereoBytes = DesktopAudioDeviceHelper.upmixMono16LeToStereo16Le(monoBuf)
            val ais = AudioInputStream(ByteArrayInputStream(stereoBytes), stereoFormat, totalSamples.toLong())
            clip.open(ais)
            true
        }.getOrDefault(false)

        if (!useStereo) {
            val ais = AudioInputStream(ByteArrayInputStream(monoBuf), monoFormat, totalSamples.toLong())
            clip.open(ais)
        }
        clip.start()
    }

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

                playMonoPcmBuffer(buf, sampleRate, totalSamples)
            } catch (e: Exception) {
                System.err.println("⚠️ Arcade coin chime audio error: ${e.message}")
            }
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

                playMonoPcmBuffer(buf, sampleRate, totalSamples)
            } catch (e: Exception) {
                System.err.println("⚠️ Arcade buzzer audio error: ${e.message}")
            }
        }, "ArcadeBuzzerTone").apply {
            isDaemon = true
            start()
        }
    }
}
