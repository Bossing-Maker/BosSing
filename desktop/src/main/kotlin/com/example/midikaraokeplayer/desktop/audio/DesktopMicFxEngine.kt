package com.example.midikaraokeplayer.desktop.audio

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.abs

/**
 * Vocal Reverb & Echo presets for Desktop BosSing Karaoke.
 * Mirrors :app's VocalReverbPreset with DRY, KARAOKE, CONCERT, and STUDIO presets.
 */
enum class DesktopVocalPreset(
    val id: String,
    val displayName: String,
    val delayMs: Int,
    val decayRate: Float,
    val echoMixRatio: Float,
    val defaultEchoLevel: Float,
    val toneBoost: Float,
    val description: String
) {
    DRY(
        id = "dry",
        displayName = "Dry",
        delayMs = 0,
        decayRate = 0.0f,
        echoMixRatio = 0.0f,
        defaultEchoLevel = 0.0f,
        toneBoost = 1.0f,
        description = "Direct studio vocal without reflections"
    ),
    KARAOKE(
        id = "karaoke",
        displayName = "Karaoke",
        delayMs = 175,
        decayRate = 0.42f,
        echoMixRatio = 0.75f,
        defaultEchoLevel = 0.40f,
        toneBoost = 1.18f,
        description = "Classic Pinoy videoke slapback echo"
    ),
    CONCERT(
        id = "concert",
        displayName = "Concert",
        delayMs = 240,
        decayRate = 0.56f,
        echoMixRatio = 0.85f,
        defaultEchoLevel = 0.65f,
        toneBoost = 1.24f,
        description = "Lush spatial arena decay for power ballads"
    ),
    STUDIO(
        id = "studio",
        displayName = "Studio Pro",
        delayMs = 110,
        decayRate = 0.30f,
        echoMixRatio = 0.58f,
        defaultEchoLevel = 0.28f,
        toneBoost = 1.32f,
        description = "Crisp articulation & warm vocal presence"
    );

    companion object {
        fun fromString(raw: String?): DesktopVocalPreset {
            val clean = raw?.trim()?.lowercase() ?: return KARAOKE
            return when (clean) {
                "dry", "dry_clean", "clean", "none" -> DRY
                "karaoke", "classic", "classic_videoke", "videoke" -> KARAOKE
                "concert", "concert_arena", "hall", "cathedral", "cathedral_hall" -> CONCERT
                "studio", "pro", "studio_pro" -> STUDIO
                else -> entries.firstOrNull {
                    it.name.equals(clean, ignoreCase = true) ||
                        it.id.equals(clean, ignoreCase = true) ||
                        it.displayName.equals(clean, ignoreCase = true)
                } ?: KARAOKE
            }
        }
    }
}

data class DesktopMicFxDspResult(
    val writeIndex: Int,
    val peakLevel: Float,
    val lastGateGain: Float,
    val lastPrevSample: Float
)

/**
 * Real-time Desktop Vocal FX DSP & Low-Latency Live Mic Monitor Engine.
 * Mirrors :app's KaraokeMicEngine without blocking capture or YIN pitch detection.
 */
class DesktopMicFxEngine(
    val sampleRate: Int = DEFAULT_SAMPLE_RATE
) {
    companion object {
        const val DEFAULT_SAMPLE_RATE = 44100
        const val MAX_DELAY_MS = 500

        /**
         * Deterministic, non-allocating enhanced DSP processor for unit testing & live monitor path:
         * - Smart Noise Gate (anti-hum with smooth attack/release envelope)
         * - High-frequency vocal shimmer / tone presence boost
         * - Circular feedback echo delay line with strict finite & 16-bit PCM clamping
         */
        fun processEnhancedDsp(
            input: ShortArray,
            output: ShortArray,
            length: Int,
            delayBuffer: FloatArray,
            writeIndex: Int,
            delaySamples: Int,
            gain: Float,
            echoLevel: Float,
            decayRate: Float = 0.42f,
            echoMixRatio: Float = 0.75f,
            toneBoost: Float = 1.18f,
            isNoiseGateEnabled: Boolean = true,
            noiseGateThreshold: Float = 0.015f,
            initialGateGain: Float = 1.0f,
            initialPrevSample: Float = 0.0f
        ): DesktopMicFxDspResult {
            val safeLen = length.coerceIn(0, minOf(input.size, output.size))
            val bufferSize = delayBuffer.size
            var currWrite = if (bufferSize > 0) ((writeIndex % bufferSize) + bufferSize) % bufferSize else 0
            val safeDelaySamples = if (bufferSize > 0) delaySamples.coerceIn(0, bufferSize - 1) else 0

            val safeGain = if (gain.isFinite()) gain.coerceIn(0.0f, 1.5f) else 1.0f
            val safeEcho = if (echoLevel.isFinite()) echoLevel.coerceIn(0.0f, 1.0f) else 0.0f
            val safeDecay = if (decayRate.isFinite()) decayRate.coerceIn(0.0f, 0.85f) else 0.42f
            val safeMix = if (echoMixRatio.isFinite()) echoMixRatio.coerceIn(0.0f, 1.0f) else 0.75f
            val safeTone = if (toneBoost.isFinite()) toneBoost.coerceIn(1.0f, 1.6f) else 1.0f
            val safeThreshold = if (noiseGateThreshold.isFinite()) noiseGateThreshold.coerceIn(0.0005f, 0.25f) else 0.015f

            var currentGateGain = if (initialGateGain.isFinite()) initialGateGain.coerceIn(0.0f, 1.0f) else 1.0f
            var prevSample = if (initialPrevSample.isFinite()) initialPrevSample else 0.0f

            if (safeLen == 0) {
                return DesktopMicFxDspResult(
                    writeIndex = currWrite,
                    peakLevel = 0.0f,
                    lastGateGain = currentGateGain,
                    lastPrevSample = prevSample
                )
            }

            var peakShort = 0
            for (i in 0 until safeLen) {
                val sampleInt = input[i].toInt()
                val absVal = if (sampleInt == Int.MIN_VALUE) 32767 else abs(sampleInt)
                if (absVal > peakShort) peakShort = absVal
            }
            val normalizedPeak = (peakShort / 32767f).coerceIn(0f, 1f)
            val targetGateGain = if (!isNoiseGateEnabled || normalizedPeak >= safeThreshold) 1.0f else 0.0f

            for (i in 0 until safeLen) {
                if (targetGateGain > currentGateGain) {
                    currentGateGain += (targetGateGain - currentGateGain) * 0.25f
                } else {
                    currentGateGain += (targetGateGain - currentGateGain) * 0.003f
                }
                if (currentGateGain < 0.001f) currentGateGain = 0f

                val effectiveGain = safeGain * currentGateGain
                val rawDry = input[i] * effectiveGain
                val highFreq = rawDry - prevSample
                val dryWithTone = if (safeTone > 1.0f && effectiveGain > 0.001f) {
                    rawDry + (highFreq * (safeTone - 1.0f) * 0.35f)
                } else {
                    rawDry
                }
                prevSample = if (rawDry.isFinite()) rawDry else 0f

                val readPos = if (bufferSize > 0) (currWrite - safeDelaySamples + bufferSize) % bufferSize else 0
                val rawDelayed = if (safeDelaySamples > 0 && bufferSize > 0) delayBuffer[readPos] else 0f
                val delayed = if (rawDelayed.isFinite()) rawDelayed else 0f

                val wet = dryWithTone + delayed * (safeEcho * safeMix)
                val safeWet = if (wet.isFinite()) wet.coerceIn(-32767f, 32767f) else 0f
                output[i] = safeWet.toInt().toShort()

                val rawFeedback = if (safeDelaySamples > 0 && bufferSize > 0 && safeEcho > 0.0001f) {
                    dryWithTone * 0.85f + delayed * (safeDecay * safeEcho)
                } else {
                    0f
                }
                val clampedFeedback = if (rawFeedback.isFinite()) rawFeedback.coerceIn(-32767f, 32767f) else 0f
                if (bufferSize > 0) {
                    delayBuffer[currWrite] = clampedFeedback
                    currWrite = (currWrite + 1) % bufferSize
                }
            }

            return DesktopMicFxDspResult(
                writeIndex = currWrite,
                peakLevel = normalizedPeak,
                lastGateGain = currentGateGain,
                lastPrevSample = prevSample
            )
        }
    }

    private val dspLock = Any()
    private val lineLock = Any()
    private val delayBuffer = FloatArray(((sampleRate.coerceAtLeast(8000) * MAX_DELAY_MS) / 1000).coerceAtLeast(1))
    private var writeIndex = 0
    private var gateGain = 1.0f
    private var prevSample = 0.0f
    private var dspScratchShort = ShortArray(2048)

    @Volatile
    var isMonitorEnabled: Boolean = false
        private set

    @Volatile
    var micVolume: Float = 1.0f
        set(value) {
            field = if (value.isFinite()) value.coerceIn(0.0f, 1.5f) else 1.0f
        }

    @Volatile
    var echoLevel: Float = 0.40f
        set(value) {
            field = if (value.isFinite()) value.coerceIn(0.0f, 1.0f) else 0.40f
        }

    @Volatile
    var vocalPreset: DesktopVocalPreset = DesktopVocalPreset.KARAOKE
        private set

    @Volatile
    var isNoiseGateEnabled: Boolean = true

    @Volatile
    var noiseGateThreshold: Float = 0.015f
        set(value) {
            field = if (value.isFinite()) value.coerceIn(0.001f, 0.20f) else 0.015f
        }

    @Volatile
    var isTonePresenceEnabled: Boolean = true

    @Volatile
    var lastPeakLevel: Float = 0.0f
        private set

    private val isOutputLoopRunning = AtomicBoolean(false)
    private var monitorLine: SourceDataLine? = null
    private var monitorThread: Thread? = null
    private val monitorQueue = ArrayBlockingQueue<ByteArray>(4)

    fun setVocalPreset(preset: DesktopVocalPreset, applyDefaultEcho: Boolean = false) {
        vocalPreset = preset
        if (applyDefaultEcho) {
            echoLevel = preset.defaultEchoLevel
        }
    }

    fun setVocalPreset(rawPreset: String?, applyDefaultEcho: Boolean = false): DesktopVocalPreset {
        val resolved = DesktopVocalPreset.fromString(rawPreset)
        setVocalPreset(resolved, applyDefaultEcho)
        return resolved
    }

    fun setMonitorEnabled(enabled: Boolean): Boolean {
        isMonitorEnabled = enabled
        return if (enabled) {
            startMonitorOutputLine()
        } else {
            stopMonitorOutputLine()
            false
        }
    }

    fun resetDspState() {
        synchronized(dspLock) {
            delayBuffer.fill(0f)
            writeIndex = 0
            gateGain = 1.0f
            prevSample = 0f
            lastPeakLevel = 0f
        }
    }

    /**
     * Runs the active vocal DSP chain on [input] and writes processed 16-bit PCM into [output].
     */
    fun processPcmBuffer(
        input: ShortArray,
        output: ShortArray,
        length: Int = minOf(input.size, output.size)
    ): DesktopMicFxDspResult {
        val preset = vocalPreset
        val delaySamples = ((sampleRate * preset.delayMs) / 1000).coerceIn(0, delayBuffer.size - 1)
        val effectiveEcho = if (preset == DesktopVocalPreset.DRY) 0.0f else echoLevel
        val effectiveTone = if (isTonePresenceEnabled) preset.toneBoost else 1.0f

        synchronized(dspLock) {
            val res = processEnhancedDsp(
                input = input,
                output = output,
                length = length,
                delayBuffer = delayBuffer,
                writeIndex = writeIndex,
                delaySamples = delaySamples,
                gain = micVolume,
                echoLevel = effectiveEcho,
                decayRate = preset.decayRate,
                echoMixRatio = preset.echoMixRatio,
                toneBoost = effectiveTone,
                isNoiseGateEnabled = isNoiseGateEnabled,
                noiseGateThreshold = noiseGateThreshold,
                initialGateGain = gateGain,
                initialPrevSample = prevSample
            )
            writeIndex = res.writeIndex
            gateGain = res.lastGateGain
            prevSample = res.lastPrevSample
            lastPeakLevel = res.peakLevel
            return res
        }
    }

    /**
     * Convenience helper returning a freshly sized processed ShortArray.
     */
    fun processPcmCopy(input: ShortArray, length: Int = input.size): ShortArray {
        val safeLen = length.coerceIn(0, input.size)
        val out = ShortArray(safeLen)
        processPcmBuffer(input, out, safeLen)
        return out
    }

    /**
     * Non-blocking hook called from DesktopMicrophoneCapture thread.
     * Enqueues FX-processed audio to the dedicated SourceDataLine writer thread without stalling YIN pitch analysis.
     */
    fun submitCapturedPcm(
        samples: ShortArray,
        sampleCount: Int,
        returnProcessedCopy: Boolean = false
    ): ShortArray? {
        val safeCount = sampleCount.coerceIn(0, samples.size)
        if (safeCount <= 0) return null
        val wantMonitor = isMonitorEnabled
        if (!wantMonitor && !returnProcessedCopy) return null

        val outCopy: ShortArray?
        val pcmBytes: ByteArray?

        synchronized(dspLock) {
            if (dspScratchShort.size < safeCount) {
                dspScratchShort = ShortArray(safeCount)
            }
            processPcmBuffer(samples, dspScratchShort, safeCount)

            outCopy = if (returnProcessedCopy) dspScratchShort.copyOf(safeCount) else null
            pcmBytes = if (wantMonitor) {
                ByteArray(safeCount * 2).also { bytes ->
                    for (i in 0 until safeCount) {
                        val s = dspScratchShort[i].toInt()
                        bytes[i * 2] = (s and 0xFF).toByte()
                        bytes[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
                    }
                }
            } else null
        }

        if (pcmBytes != null) {
            if (!isOutputLoopRunning.get()) {
                startMonitorOutputLine()
            }
            if (isOutputLoopRunning.get()) {
                while (!monitorQueue.offer(pcmBytes)) {
                    monitorQueue.poll() // Drop oldest queued frame so capture thread never blocks
                }
            }
        }

        return outCopy
    }

    private fun startMonitorOutputLine(): Boolean {
        synchronized(lineLock) {
            if (isOutputLoopRunning.get() && monitorLine?.isOpen == true) return true
            stopMonitorOutputLineLocked()

            return try {
                val format = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
                val info = DataLine.Info(SourceDataLine::class.java, format)
                val line = AudioSystem.getLine(info) as SourceDataLine
                line.open(format, 8192)
                line.start()
                monitorLine = line
                monitorQueue.clear()
                isOutputLoopRunning.set(true)

                monitorThread = Thread({
                    runMonitorOutputLoop(line)
                }, "BosSingMicMonitorOut").apply {
                    isDaemon = true
                    priority = Thread.MAX_PRIORITY - 1
                    start()
                }
                true
            } catch (_: Exception) {
                isOutputLoopRunning.set(false)
                monitorLine = null
                false
            }
        }
    }

    private fun runMonitorOutputLoop(line: SourceDataLine) {
        try {
            while (isOutputLoopRunning.get() && !Thread.currentThread().isInterrupted) {
                val chunk = monitorQueue.take()
                if (!isOutputLoopRunning.get()) break
                if (line.isOpen) {
                    line.write(chunk, 0, chunk.size)
                }
            }
        } catch (_: InterruptedException) {
            // Normal shutdown
        } catch (_: Exception) {
            // Audio device removed or closed
        }
    }

    private fun stopMonitorOutputLine() {
        synchronized(lineLock) {
            stopMonitorOutputLineLocked()
        }
    }

    private fun stopMonitorOutputLineLocked() {
        isOutputLoopRunning.set(false)
        monitorQueue.clear()
        try {
            monitorLine?.stop()
            monitorLine?.flush()
            monitorLine?.close()
        } catch (_: Exception) {}
        monitorLine = null
        monitorThread?.interrupt()
        monitorThread = null
    }

    fun close() {
        isMonitorEnabled = false
        stopMonitorOutputLine()
        resetDspState()
    }
}
