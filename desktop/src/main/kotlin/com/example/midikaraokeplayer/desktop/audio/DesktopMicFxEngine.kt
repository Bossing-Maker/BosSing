package com.example.midikaraokeplayer.desktop.audio

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.SourceDataLine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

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
 * 3-Band Vocal Equalizer presets (Low 120Hz Shelf, Mid 1.25kHz Peaking, High 4.5kHz Shelf).
 */
enum class DesktopVocalEqPreset(
    val id: String,
    val displayName: String,
    val lowDb: Float,
    val midDb: Float,
    val highDb: Float
) {
    FLAT("flat", "Flat (0dB)", 0.0f, 0.0f, 0.0f),
    WARM("warm", "Warm Ballad", 3.5f, 1.0f, -1.5f),
    BRIGHT("bright", "Crystal Air", -1.5f, 2.0f, 4.5f),
    KARAOKE("karaoke", "Videoke Punch", 2.5f, 3.0f, 3.5f),
    PRESENCE("presence", "Stage Cut", -2.5f, 4.5f, 3.0f),
    CUSTOM("custom", "Custom", 0.0f, 0.0f, 0.0f);

    companion object {
        val selectablePresets: List<DesktopVocalEqPreset> = listOf(
            FLAT, WARM, BRIGHT, KARAOKE, PRESENCE
        )

        fun fromString(raw: String?): DesktopVocalEqPreset {
            val clean = raw?.trim()?.lowercase() ?: return FLAT
            return entries.firstOrNull {
                it.name.equals(clean, ignoreCase = true) ||
                    it.id.equals(clean, ignoreCase = true) ||
                    it.displayName.equals(clean, ignoreCase = true)
            } ?: FLAT
        }

        fun matchingPreset(lowDb: Float, midDb: Float, highDb: Float): DesktopVocalEqPreset {
            return selectablePresets.firstOrNull { preset ->
                abs(preset.lowDb - lowDb) <= 0.25f &&
                    abs(preset.midDb - midDb) <= 0.25f &&
                    abs(preset.highDb - highDb) <= 0.25f
            } ?: CUSTOM
        }
    }
}

/**
 * Non-allocating 2nd-order IIR Biquad filter (Transposed Direct Form II) using
 * Robert Bristow-Johnson Audio EQ Cookbook shelving/peaking coefficients.
 */
class VocalEqBiquad(
    private val type: BandType,
    private val centerHz: Float,
    private val q: Float
) {
    enum class BandType { LOW_SHELF, PEAKING, HIGH_SHELF }

    private var b0 = 1.0f
    private var b1 = 0.0f
    private var b2 = 0.0f
    private var a1 = 0.0f
    private var a2 = 0.0f
    private var z1 = 0.0f
    private var z2 = 0.0f
    var isBypassed: Boolean = true
        private set

    fun configure(sampleRate: Int, gainDb: Float) {
        val clampedDb = if (gainDb.isFinite()) gainDb.coerceIn(-12.0f, 12.0f) else 0.0f
        if (abs(clampedDb) < 0.05f) {
            b0 = 1.0f
            b1 = 0.0f
            b2 = 0.0f
            a1 = 0.0f
            a2 = 0.0f
            isBypassed = true
            return
        }

        val sr = sampleRate.coerceIn(16000, 192000).toDouble()
        val fc = centerHz.toDouble().coerceIn(20.0, sr * 0.45)
        val w0 = 2.0 * PI * fc / sr
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * q.toDouble().coerceIn(0.2, 8.0))
        val amp = 10.0.pow(clampedDb.toDouble() / 40.0)

        val rawB0: Double
        val rawB1: Double
        val rawB2: Double
        val rawA0: Double
        val rawA1: Double
        val rawA2: Double

        when (type) {
            BandType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(amp) * alpha
                rawB0 = amp * ((amp + 1.0) - (amp - 1.0) * cosW0 + twoSqrtAAlpha)
                rawB1 = 2.0 * amp * ((amp - 1.0) - (amp + 1.0) * cosW0)
                rawB2 = amp * ((amp + 1.0) - (amp - 1.0) * cosW0 - twoSqrtAAlpha)
                rawA0 = (amp + 1.0) + (amp - 1.0) * cosW0 + twoSqrtAAlpha
                rawA1 = -2.0 * ((amp - 1.0) + (amp + 1.0) * cosW0)
                rawA2 = (amp + 1.0) + (amp - 1.0) * cosW0 - twoSqrtAAlpha
            }
            BandType.PEAKING -> {
                rawB0 = 1.0 + alpha * amp
                rawB1 = -2.0 * cosW0
                rawB2 = 1.0 - alpha * amp
                rawA0 = 1.0 + alpha / amp
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha / amp
            }
            BandType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(amp) * alpha
                rawB0 = amp * ((amp + 1.0) + (amp - 1.0) * cosW0 + twoSqrtAAlpha)
                rawB1 = -2.0 * amp * ((amp - 1.0) + (amp + 1.0) * cosW0)
                rawB2 = amp * ((amp + 1.0) + (amp - 1.0) * cosW0 - twoSqrtAAlpha)
                rawA0 = (amp + 1.0) - (amp - 1.0) * cosW0 + twoSqrtAAlpha
                rawA1 = 2.0 * ((amp - 1.0) - (amp + 1.0) * cosW0)
                rawA2 = (amp + 1.0) - (amp - 1.0) * cosW0 - twoSqrtAAlpha
            }
        }

        val invA0 = if (abs(rawA0) > 1e-9) 1.0 / rawA0 else 1.0
        b0 = (rawB0 * invA0).toFloat()
        b1 = (rawB1 * invA0).toFloat()
        b2 = (rawB2 * invA0).toFloat()
        a1 = (rawA1 * invA0).toFloat()
        a2 = (rawA2 * invA0).toFloat()
        isBypassed = false
    }

    fun processSample(x: Float): Float {
        if (isBypassed) return x
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return if (y.isFinite()) y else x
    }

    fun resetState() {
        z1 = 0.0f
        z2 = 0.0f
    }
}

/**
 * 3-Band Vocal EQ Chain:
 * - Low Shelf @ 120 Hz (Warmth & body)
 * - Mid Peaking @ 1250 Hz (Vocal presence & clarity)
 * - High Shelf @ 4500 Hz (Air & brilliance)
 */
class DesktopVocalEqChain(val sampleRate: Int = 44100) {
    private val lowBand = VocalEqBiquad(VocalEqBiquad.BandType.LOW_SHELF, 120.0f, 0.707f)
    private val midBand = VocalEqBiquad(VocalEqBiquad.BandType.PEAKING, 1250.0f, 1.0f)
    private val highBand = VocalEqBiquad(VocalEqBiquad.BandType.HIGH_SHELF, 4500.0f, 0.707f)

    @Volatile
    var isEnabled: Boolean = true

    val isActive: Boolean
        get() = isEnabled && (!lowBand.isBypassed || !midBand.isBypassed || !highBand.isBypassed)

    fun configure(lowDb: Float, midDb: Float, highDb: Float) {
        lowBand.configure(sampleRate, lowDb)
        midBand.configure(sampleRate, midDb)
        highBand.configure(sampleRate, highDb)
    }

    fun processSample(input: Float): Float {
        if (!isActive) return input
        var s = lowBand.processSample(input)
        s = midBand.processSample(s)
        s = highBand.processSample(s)
        return s
    }

    fun resetState() {
        lowBand.resetState()
        midBand.resetState()
        highBand.resetState()
    }
}

/**
 * Real-time Desktop Vocal FX DSP & Low-Latency Live Mic Monitor Engine.
 * Mirrors :app's KaraokeMicEngine without blocking capture or YIN pitch detection,
 * and adds a 3-Band Biquad Vocal Equalizer.
 */
class DesktopMicFxEngine(
    val sampleRate: Int = DEFAULT_SAMPLE_RATE
) {
    companion object {
        const val DEFAULT_SAMPLE_RATE = 44100
        const val MAX_DELAY_MS = 500
        const val MIN_EQ_DB = -12.0f
        const val MAX_EQ_DB = 12.0f

        /**
         * Deterministic, non-allocating enhanced DSP processor for unit testing & live monitor path:
         * - Smart Noise Gate (anti-hum with smooth attack/release envelope)
         * - High-frequency vocal shimmer / tone presence boost
         * - Optional 3-Band Biquad Vocal Equalizer (Low / Mid / High)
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
            initialPrevSample: Float = 0.0f,
            vocalEqChain: DesktopVocalEqChain? = null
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

                val eqProcessedDry = if (vocalEqChain != null && vocalEqChain.isActive && effectiveGain > 0.001f) {
                    vocalEqChain.processSample(dryWithTone)
                } else {
                    dryWithTone
                }

                val readPos = if (bufferSize > 0) (currWrite - safeDelaySamples + bufferSize) % bufferSize else 0
                val rawDelayed = if (safeDelaySamples > 0 && bufferSize > 0) delayBuffer[readPos] else 0f
                val delayed = if (rawDelayed.isFinite()) rawDelayed else 0f

                val wet = eqProcessedDry + delayed * (safeEcho * safeMix)
                val safeWet = if (wet.isFinite()) wet.coerceIn(-32767f, 32767f) else 0f
                output[i] = safeWet.toInt().toShort()

                val rawFeedback = if (safeDelaySamples > 0 && bufferSize > 0 && safeEcho > 0.0001f) {
                    eqProcessedDry * 0.85f + delayed * (safeDecay * safeEcho)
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

    private val vocalEqChain = DesktopVocalEqChain(sampleRate.coerceAtLeast(16000))

    @Volatile
    var vocalEqLowDb: Float = 0.0f
        private set

    @Volatile
    var vocalEqMidDb: Float = 0.0f
        private set

    @Volatile
    var vocalEqHighDb: Float = 0.0f
        private set

    @Volatile
    var vocalEqPreset: DesktopVocalEqPreset = DesktopVocalEqPreset.FLAT
        private set

    var isVocalEqEnabled: Boolean
        get() = vocalEqChain.isEnabled
        set(value) {
            vocalEqChain.isEnabled = value
        }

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

    fun setVocalEqBands(lowDb: Float, midDb: Float, highDb: Float) {
        val safeLow = if (lowDb.isFinite()) lowDb.coerceIn(MIN_EQ_DB, MAX_EQ_DB) else 0.0f
        val safeMid = if (midDb.isFinite()) midDb.coerceIn(MIN_EQ_DB, MAX_EQ_DB) else 0.0f
        val safeHigh = if (highDb.isFinite()) highDb.coerceIn(MIN_EQ_DB, MAX_EQ_DB) else 0.0f
        synchronized(dspLock) {
            vocalEqLowDb = safeLow
            vocalEqMidDb = safeMid
            vocalEqHighDb = safeHigh
            vocalEqChain.configure(safeLow, safeMid, safeHigh)
            vocalEqPreset = DesktopVocalEqPreset.matchingPreset(safeLow, safeMid, safeHigh)
        }
    }

    fun setVocalEqLowDb(db: Float) {
        setVocalEqBands(db, vocalEqMidDb, vocalEqHighDb)
    }

    fun setVocalEqMidDb(db: Float) {
        setVocalEqBands(vocalEqLowDb, db, vocalEqHighDb)
    }

    fun setVocalEqHighDb(db: Float) {
        setVocalEqBands(vocalEqLowDb, vocalEqMidDb, db)
    }

    fun setVocalEqPreset(preset: DesktopVocalEqPreset): DesktopVocalEqPreset {
        val target = if (preset == DesktopVocalEqPreset.CUSTOM) vocalEqPreset else preset
        synchronized(dspLock) {
            vocalEqLowDb = target.lowDb
            vocalEqMidDb = target.midDb
            vocalEqHighDb = target.highDb
            vocalEqChain.configure(target.lowDb, target.midDb, target.highDb)
            vocalEqPreset = target
        }
        return target
    }

    fun setVocalEqPreset(rawPreset: String?): DesktopVocalEqPreset {
        val resolved = DesktopVocalEqPreset.fromString(rawPreset)
        return setVocalEqPreset(resolved)
    }

    fun resetVocalEq() {
        synchronized(dspLock) {
            vocalEqLowDb = 0.0f
            vocalEqMidDb = 0.0f
            vocalEqHighDb = 0.0f
            vocalEqChain.configure(0.0f, 0.0f, 0.0f)
            vocalEqChain.resetState()
            vocalEqPreset = DesktopVocalEqPreset.FLAT
        }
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
            vocalEqChain.resetState()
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
                initialPrevSample = prevSample,
                vocalEqChain = vocalEqChain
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

    fun restartMonitorOutputLine(): Boolean {
        if (!isMonitorEnabled) return false
        return startMonitorOutputLine(forceReopen = true)
    }

    private fun startMonitorOutputLine(forceReopen: Boolean = false): Boolean {
        synchronized(lineLock) {
            if (!forceReopen && isOutputLoopRunning.get() && monitorLine?.isOpen == true) return true
            stopMonitorOutputLineLocked()

            return try {
                val stereoFormat = AudioFormat(sampleRate.toFloat(), 16, 2, true, false)
                val monoFormat = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
                // Prefer stereo output so Bluetooth A2DP speakers that reject mono SourceDataLine play cleanly
                val opened = DesktopAudioDeviceHelper.openSourceDataLine(
                    preferredFormats = listOf(stereoFormat, monoFormat),
                    bufferSizeBytes = 8192
                ) ?: run {
                    System.err.println("⚠️ Mic Monitor: No audio output device available for monitor line.")
                    isOutputLoopRunning.set(false)
                    monitorLine = null
                    return false
                }
                val (line, openedFormat) = opened
                monitorLine = line
                monitorQueue.clear()
                isOutputLoopRunning.set(true)

                monitorThread = Thread({
                    runMonitorOutputLoop(line, openedFormat.channels == 2)
                }, "BosSingMicMonitorOut").apply {
                    isDaemon = true
                    priority = Thread.MAX_PRIORITY - 1
                    start()
                }
                true
            } catch (e: Exception) {
                System.err.println("⚠️ Mic Monitor open failed: ${e.message}")
                isOutputLoopRunning.set(false)
                monitorLine = null
                false
            }
        }
    }

    private fun runMonitorOutputLoop(line: SourceDataLine, upmixStereo: Boolean) {
        try {
            while (isOutputLoopRunning.get() && !Thread.currentThread().isInterrupted) {
                val chunk = monitorQueue.take()
                if (!isOutputLoopRunning.get()) break
                if (line.isOpen) {
                    val outBytes = if (upmixStereo) {
                        DesktopAudioDeviceHelper.upmixMono16LeToStereo16Le(chunk)
                    } else {
                        chunk
                    }
                    line.write(outBytes, 0, outBytes.size)
                }
            }
        } catch (_: InterruptedException) {
            // Normal shutdown
        } catch (e: Exception) {
            System.err.println("⚠️ Mic Monitor audio stream disconnected: ${e.message}")
            if (isOutputLoopRunning.get() && isMonitorEnabled) {
                Thread {
                    try {
                        Thread.sleep(250)
                        if (isMonitorEnabled) {
                            startMonitorOutputLine(forceReopen = true)
                        }
                    } catch (_: Exception) {}
                }.apply { isDaemon = true; start() }
            }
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
