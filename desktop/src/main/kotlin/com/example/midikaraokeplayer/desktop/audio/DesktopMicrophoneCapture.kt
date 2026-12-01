package com.example.midikaraokeplayer.desktop.audio

import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.*
import kotlin.math.sqrt

/**
 * Low-latency USB / 3.5mm microphone audio capture engine using javax.sound.sampled.
 * Streams 16-bit PCM Mono audio at 44.1 kHz into normalized float buffers for real-time YIN pitch analysis,
 * as well as raw 16-bit PCM frames for live monitor FX and performance recording.
 */
class DesktopMicrophoneCapture(
    val sampleRate: Float = 44100f,
    val bufferSize: Int = 2048
) {
    data class DeviceInfo(
        val index: Int,
        val name: String,
        val mixerInfo: Mixer.Info
    )

    private var targetLine: TargetDataLine? = null
    private var captureThread: Thread? = null
    private val isRunning = AtomicBoolean(false)
    private var selectedMixerIndex: Int = -1

    var gain: Float = 1.0f
    var silenceThreshold: Float = 0.008f

    // Listeners
    var onAudioBuffer: ((FloatArray, Float) -> Unit)? = null // buffer, rmsLevel
    var onLevelChanged: ((Float) -> Unit)? = null // 0.0f..1.0f for VU meter
    var onRawPcmBuffer: ((ShortArray, Int) -> Unit)? = null // raw 16-bit mono PCM samples, sampleCount

    /**
     * Lists all audio input devices (microphones) capable of capturing audio.
     */
    fun getAvailableMicrophones(): List<DeviceInfo> {
        val result = mutableListOf<DeviceInfo>()
        val mixers = AudioSystem.getMixerInfo()
        val format = AudioFormat(sampleRate, 16, 1, true, false)
        val lineInfo = DataLine.Info(TargetDataLine::class.java, format)

        for (i in mixers.indices) {
            val info = mixers[i]
            try {
                val mixer = AudioSystem.getMixer(info)
                if (mixer.isLineSupported(lineInfo)) {
                    result.add(DeviceInfo(i, info.name, info))
                }
            } catch (_: Exception) {}
        }
        return result
    }

    companion object {
        fun isBluetoothHandsFreeMicName(name: String): Boolean {
            val lower = name.lowercase()
            return lower.contains("hands-free") ||
                lower.contains("hfp") ||
                lower.contains("ag audio") ||
                lower.contains("headset")
        }
    }

    /**
     * Starts microphone capture.
     * @param mixerIndex index from getAvailableMicrophones(), or -1 for system default
     *                   (preferring wired/built-in mics over Bluetooth HFP to keep A2DP speaker audio active).
     */
    @Synchronized
    fun start(mixerIndex: Int = -1): Boolean {
        if (isRunning.get()) stop()

        selectedMixerIndex = mixerIndex
        val format = AudioFormat(sampleRate, 16, 1, true, false) // 44.1kHz, 16-bit, Mono, Signed, Little-Endian
        val lineInfo = DataLine.Info(TargetDataLine::class.java, format)

        try {
            val line: TargetDataLine = if (mixerIndex >= 0) {
                val mixers = AudioSystem.getMixerInfo()
                if (mixerIndex in mixers.indices) {
                    val mixer = AudioSystem.getMixer(mixers[mixerIndex])
                    mixer.getLine(lineInfo) as TargetDataLine
                } else {
                    AudioSystem.getTargetDataLine(format)
                }
            } else {
                // Avoid auto-opening a Bluetooth Hands-Free (HFP) mic when a non-Bluetooth mic exists,
                // because Windows HFP capture silences/downgrades Bluetooth A2DP speaker output.
                val availableMics = getAvailableMicrophones()
                val preferredNonBt = availableMics.firstOrNull { !isBluetoothHandsFreeMicName(it.name) }
                if (preferredNonBt != null) {
                    runCatching {
                        AudioSystem.getMixer(preferredNonBt.mixerInfo).getLine(lineInfo) as TargetDataLine
                    }.getOrElse {
                        AudioSystem.getTargetDataLine(format)
                    }
                } else {
                    AudioSystem.getTargetDataLine(format)
                }
            }

            line.open(format, bufferSize * 2)
            line.start()
            targetLine = line
            isRunning.set(true)

            captureThread = Thread({
                runCaptureLoop(line)
            }, "BosSingMicCapture").apply {
                isDaemon = true
                priority = Thread.MAX_PRIORITY
                start()
            }
            return true
        } catch (e: Exception) {
            println("Microphone initialization warning: ${e.message}")
            return false
        }
    }

    @Synchronized
    fun stop() {
        isRunning.set(false)
        try {
            targetLine?.stop()
            targetLine?.close()
        } catch (_: Exception) {}
        targetLine = null
        captureThread?.interrupt()
        captureThread = null
    }

    val isActive: Boolean
        get() = isRunning.get()

    private fun runCaptureLoop(line: TargetDataLine) {
        val byteBuf = ByteArray(bufferSize * 2)
        val floatBuf = FloatArray(bufferSize)
        val shortBuf = ShortArray(bufferSize)

        while (isRunning.get() && !Thread.currentThread().isInterrupted) {
            val bytesRead = line.read(byteBuf, 0, byteBuf.size)
            if (bytesRead <= 0) continue

            val sampleCount = (bytesRead / 2).coerceAtMost(bufferSize)
            var sumSquares = 0f

            for (i in 0 until sampleCount) {
                val low = byteBuf[i * 2].toInt() and 0xFF
                val high = byteBuf[i * 2 + 1].toInt() // sign-extended
                val sample16 = (high shl 8) or low
                shortBuf[i] = sample16.toShort()
                val normalized = ((sample16 / 32768.0f) * gain).coerceIn(-1.0f, 1.0f)
                floatBuf[i] = normalized
                sumSquares += normalized * normalized
            }

            val rms = sqrt(sumSquares / sampleCount.coerceAtLeast(1))
            val vuLevel = (rms * 3.5f).coerceIn(0f, 1f) // Scaled for visible VU meter response

            onRawPcmBuffer?.invoke(shortBuf, sampleCount)
            onLevelChanged?.invoke(vuLevel)
            onAudioBuffer?.invoke(floatBuf, rms)
        }
    }
}
