package com.example.midikaraokeplayer.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Vocal Reverb & Echo presets matching popular Pinoy videoke and professional stage settings.
 */
enum class VocalReverbPreset(
    val id: String,
    val displayName: String,
    val delayMs: Int,
    val decayRate: Float,
    val echoMix: Float,
    val toneBoost: Float,
    val description: String
) {
    CLASSIC_VIDEOKE("classic", "Classic Videoke", 160, 0.45f, 0.75f, 1.15f, "Authentic Pinoy videoke slapback echo"),
    CONCERT_ARENA("concert", "Concert Arena", 230, 0.58f, 0.85f, 1.25f, "Lush spatial decay for power ballads"),
    STUDIO_PRO("studio", "Studio Pro", 85, 0.32f, 0.55f, 1.30f, "Crisp articulation & warm presence"),
    CATHEDRAL_HALL("cathedral", "Cathedral Hall", 320, 0.65f, 0.90f, 1.10f, "Expansive ambient reverb tail"),
    DRY_CLEAN("dry", "Dry / Clean", 0, 0.0f, 0.0f, 1.0f, "Direct vocal without reflections");

    companion object {
        fun fromId(id: String?): VocalReverbPreset {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CLASSIC_VIDEOKE
        }
    }
}

/**
 * Data structure returned by enhanced DSP processing containing updated write pointer,
 * peak volume level for VU metering, and filter memory states.
 */
data class DspProcessResult(
    val writeIndex: Int,
    val peakLevel: Float,
    val lastGateGain: Float,
    val lastPrevSample: Float
)

/**
 * Real-time low-latency Karaoke Microphone Audio Engine with digital Echo DSP,
 * multi-mode Vocal Reverb presets, Smart Noise Gate (anti-hum), Tone Shimmer Presence,
 * and Phase 17 Vocal Pitch Detection (YIN Autocorrelation).
 *
 * Captures live microphone voice input, applies real-time Echo Delay & Gain,
 * streams processed vocals to speaker output, and extracts fundamental pitch (F0)
 * on a dedicated low-priority worker thread to eliminate audio dropouts.
 */
class KaraokeMicEngine {

    companion object {
        private const val TAG = "KaraokeMicEngine"
        private const val DIAG_TAG = "PitchDiag"
        private const val DIAG_LOG_INTERVAL_MS = 500L

        const val SAMPLE_RATE = 16000
        const val FALLBACK_SAMPLE_RATE_44K = 44100
        const val FALLBACK_SAMPLE_RATE_48K = 48000
        const val CHANNEL_IN = AudioFormat.CHANNEL_IN_MONO
        const val CHANNEL_OUT = AudioFormat.CHANNEL_OUT_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val CHUNK_SIZE = 512
        const val PITCH_BUFFER_SIZE = 1024
        const val MAX_DELAY_MS = 500
        const val DEFAULT_DELAY_MS = 160 // Classic videoke echo timing
        private const val SOFT_KNEE_THRESHOLD = 0.80f * 32767f
        private const val SOFT_KNEE_HEADROOM = 32767f - SOFT_KNEE_THRESHOLD

        /**
         * Smooth C1-continuous soft-knee peak limiter.
         * Leaves samples within 80% full scale bit-for-bit untouched while gently compressing peaks
         * above 80% so loud vocal shouts never hard-clip or wrap around.
         */
        internal fun softLimitSample(sample: Float): Float {
            val absVal = abs(sample)
            if (absVal <= SOFT_KNEE_THRESHOLD) return sample
            val excess = absVal - SOFT_KNEE_THRESHOLD
            val limitedAbs = SOFT_KNEE_THRESHOLD + SOFT_KNEE_HEADROOM * kotlin.math.tanh(excess / SOFT_KNEE_HEADROOM)
            val signed = if (sample >= 0f) limitedAbs else -limitedAbs
            return signed.coerceIn(-32767f, 32767f)
        }

        internal fun audioSourceName(source: Int): String = when (source) {
            MediaRecorder.AudioSource.DEFAULT -> "DEFAULT(0)"
            MediaRecorder.AudioSource.MIC -> "MIC(1)"
            MediaRecorder.AudioSource.CAMCORDER -> "CAMCORDER(5)"
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> "VOICE_RECOGNITION(6)"
            MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "VOICE_COMMUNICATION(7)"
            MediaRecorder.AudioSource.UNPROCESSED -> "UNPROCESSED(9)"
            else -> "SOURCE($source)"
        }

        /**
         * Anti-aliased box-integrating downsampler from [sourceSampleRate] to [targetSampleRate] (16 kHz).
         * Integrates all source samples spanning each output sample window so high-frequency energy
         * is low-pass filtered instead of aliasing into the vocal fundamental band (60 Hz - 1100 Hz).
         */
        internal fun downsampleToTargetRate(
            sourceBuffer: ShortArray,
            sourceLength: Int,
            sourceSampleRate: Int,
            targetBuffer: ShortArray,
            maxTargetLength: Int = targetBuffer.size,
            targetSampleRate: Int = SAMPLE_RATE
        ): Int {
            if (sourceLength <= 0 || maxTargetLength <= 0) return 0
            if (sourceSampleRate <= 0 || sourceSampleRate == targetSampleRate) {
                val count = minOf(sourceLength, maxTargetLength, targetBuffer.size)
                System.arraycopy(sourceBuffer, 0, targetBuffer, 0, count)
                return count
            }

            val ratio = sourceSampleRate.toDouble() / targetSampleRate.toDouble()
            val outCount = minOf((sourceLength / ratio).toInt(), maxTargetLength, targetBuffer.size)
            for (i in 0 until outCount) {
                val startPos = i * ratio
                val endPos = (i + 1) * ratio
                val startIdx = startPos.toInt().coerceIn(0, sourceLength - 1)
                val endIdx = endPos.toInt().coerceIn(startIdx, sourceLength - 1)

                var weightedSum = 0.0
                var weightTotal = 0.0
                for (srcIdx in startIdx..endIdx) {
                    val segStart = maxOf(startPos, srcIdx.toDouble())
                    val segEnd = minOf(endPos, (srcIdx + 1).toDouble())
                    val weight = (segEnd - segStart).coerceAtLeast(1e-4)
                    weightedSum += sourceBuffer[srcIdx].toDouble() * weight
                    weightTotal += weight
                }
                val avg = if (weightTotal > 0.0) (weightedSum / weightTotal) else sourceBuffer[startIdx].toDouble()
                targetBuffer[i] = avg.toInt().coerceIn(-32768, 32767).toShort()
            }
            return outCount
        }

        /**
         * Computes normalized RMS energy (0.0 .. 1.0) of a 16-bit PCM buffer segment.
         */
        internal fun calculateNormalizedRms(buffer: ShortArray, length: Int = buffer.size): Float {
            val n = minOf(length, buffer.size)
            if (n <= 0) return 0f
            var sumSq = 0.0
            for (i in 0 until n) {
                val norm = buffer[i] / 32768.0
                sumSq += norm * norm
            }
            return sqrt(sumSq / n).toFloat()
        }

        /**
         * Pure DSP processing function separated for unit testing and deterministic math.
         */
        fun processDsp(
            input: ShortArray,
            output: ShortArray,
            length: Int,
            delayBuffer: FloatArray,
            writeIndex: Int,
            delaySamples: Int,
            gain: Float,
            echoLevel: Float,
            decayRate: Float = 0.45f
        ): Int {
            var currWrite = writeIndex
            val bufferSize = delayBuffer.size

            for (i in 0 until length) {
                val dry = input[i] * gain
                val readPos = (currWrite - delaySamples + bufferSize) % bufferSize
                val delayed = delayBuffer[readPos]

                val wet = dry + delayed * (echoLevel * 0.75f)
                val clamped = wet.coerceIn(-32767f, 32767f)
                output[i] = clamped.toInt().toShort()

                // Feedback into delay buffer with decay
                val feedback = (dry * 0.85f + delayed * (decayRate * echoLevel)).coerceIn(-32767f, 32767f)
                delayBuffer[currWrite] = feedback

                currWrite = (currWrite + 1) % bufferSize
            }
            return currWrite
        }

        /**
         * Enhanced DSP function with Smart Noise Gate, Tone Shimmer Presence boost,
         * configurable delay decay/mix ratios, and peak level metering.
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
            decayRate: Float = 0.45f,
            echoMixRatio: Float = 0.75f,
            toneBoost: Float = 1.0f,
            isNoiseGateEnabled: Boolean = true,
            noiseGateThreshold: Float = 0.015f,
            initialGateGain: Float = 1.0f,
            initialPrevSample: Float = 0.0f,
            sampleRateHz: Int = SAMPLE_RATE
        ): DspProcessResult {
            var currWrite = writeIndex
            val bufferSize = delayBuffer.size
            var currentGateGain = initialGateGain
            var prevSample = initialPrevSample
            var peakShort = 0

            val safeRate = sampleRateHz.coerceAtLeast(SAMPLE_RATE)
            val rateRatio = SAMPLE_RATE.toDouble() / safeRate.toDouble()
            val attackCoeff = if (safeRate == SAMPLE_RATE) 0.25f else (1.0 - Math.pow(0.75, rateRatio)).toFloat()
            val releaseCoeff = if (safeRate == SAMPLE_RATE) 0.003f else (1.0 - Math.pow(0.997, rateRatio)).toFloat()
            val toneRateScale = if (safeRate == SAMPLE_RATE) 1.0f else (safeRate.toFloat() / SAMPLE_RATE.toFloat()).coerceIn(1.0f, 3.0f)

            // 1. Calculate peak signal for noise gate & VU meter
            for (i in 0 until length) {
                val absVal = abs(input[i].toInt())
                if (absVal > peakShort) peakShort = absVal
            }
            val normalizedPeak = (peakShort / 32767f).coerceIn(0f, 1f)

            // 2. Compute Target Noise Gate Gain
            val targetGateGain = if (!isNoiseGateEnabled) {
                1.0f
            } else if (normalizedPeak >= noiseGateThreshold) {
                1.0f
            } else {
                0.0f
            }

            // 3. Process Audio Samples
            for (i in 0 until length) {
                // Smooth envelope for Noise Gate (prevent clicks/pops)
                if (targetGateGain > currentGateGain) {
                    currentGateGain += (targetGateGain - currentGateGain) * attackCoeff
                } else {
                    currentGateGain += (targetGateGain - currentGateGain) * releaseCoeff
                }
                if (currentGateGain < 0.001f) currentGateGain = 0f

                val effectiveGain = gain * currentGateGain

                // Vocal presence / tone shimmer
                val rawDry = input[i] * effectiveGain
                val highFreq = rawDry - prevSample
                val dryWithTone = if (toneBoost > 1.0f && effectiveGain > 0.001f) {
                    rawDry + (highFreq * (toneBoost - 1.0f) * 0.35f * toneRateScale)
                } else {
                    rawDry
                }
                prevSample = rawDry

                // Delay reflection
                val readPos = if (bufferSize > 0) (currWrite - delaySamples + bufferSize) % bufferSize else 0
                val delayed = if (delaySamples > 0 && bufferSize > 0) delayBuffer[readPos] else 0f

                val wet = dryWithTone + delayed * (echoLevel * echoMixRatio)
                val limited = softLimitSample(wet)
                output[i] = limited.toInt().toShort()

                // Feedback loop into delay buffer
                val feedback = if (delaySamples > 0 && bufferSize > 0) {
                    (dryWithTone * 0.85f + delayed * (decayRate * echoLevel)).coerceIn(-32767f, 32767f)
                } else {
                    0f
                }
                if (bufferSize > 0) {
                    delayBuffer[currWrite] = feedback
                    currWrite = (currWrite + 1) % bufferSize
                }
            }

            return DspProcessResult(
                writeIndex = currWrite,
                peakLevel = normalizedPeak,
                lastGateGain = currentGateGain,
                lastPrevSample = prevSample
            )
        }
    }

    private val lifecycleLock = Any()
    private val audioTrackLock = Any()
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var processingThread: Thread? = null
    private var audioManager: AudioManager? = null
    @Volatile
    private var lastContext: Context? = null
    // Bluetooth music uses A2DP/BLE rather than HFP/SCO so MIDI music stays stereo high-fidelity.
    @Volatile
    private var delayBufferDirty = false

    val isRunning = AtomicBoolean(false)
    var performanceRecorder: KaraokePerformanceRecorder? = null

    @Volatile
    var isMicEnabled: Boolean = false
        set(value) {
            field = value
            if (value && isRunning.get()) {
                startAudioTrackIfNeeded()
            } else if (!value) {
                stopAudioTrack()
            }
        }

    @Volatile
    var micVolume: Float = 1.0f // 0.0f to 1.5f

    @Volatile
    var echoLevel: Float = 0.40f // 0.0f to 1.0f (0 = dry, 1 = maximum echo)

    @Volatile
    var echoDelayMs: Int = DEFAULT_DELAY_MS

    @Volatile
    var vocalPreset: VocalReverbPreset = VocalReverbPreset.CLASSIC_VIDEOKE
        set(value) {
            field = value
            echoDelayMs = value.delayMs
        }

    @Volatile
    var isNoiseGateEnabled: Boolean = true

    @Volatile
    var noiseGateThreshold: Float = 0.015f

    @Volatile
    var isTonePresenceEnabled: Boolean = true

    // Real-time Mic Input Level flow (0.0f to 1.0f) for UI VU metering
    private val _micLevelFlow = MutableStateFlow(0f)
    val micLevelFlow: StateFlow<Float> = _micLevelFlow.asStateFlow()

    // Real-time Mic RMS Level flow for diagnostic monitor
    private val _micRmsFlow = MutableStateFlow(0f)
    val micRmsFlow: StateFlow<Float> = _micRmsFlow.asStateFlow()

    @Volatile
    var isPitchDetectionEnabled: Boolean = true

    @Volatile
    var targetGuideFrequencyHz: Float = 0.0f

    // Real-time Pitch Detection flow
    private val _pitchFlow = MutableStateFlow<PitchResult?>(null)
    val pitchFlow: StateFlow<PitchResult?> = _pitchFlow.asStateFlow()

    private val pitchDetector = PitchDetector(sampleRate = SAMPLE_RATE, minRmsThreshold = 0.0002f)
    private var pitchExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "KaraokePitchWorker").apply {
            priority = Thread.MIN_PRIORITY
            isDaemon = true
        }
    }
    private val isPitchAnalyzing = AtomicBoolean(false)

    @Volatile
    private var monitorSampleRate: Int = SAMPLE_RATE

    @Volatile
    private var delayBuffer = FloatArray((FALLBACK_SAMPLE_RATE_48K * MAX_DELAY_MS) / 1000)
    private var writePosition = 0

    private fun ensureDelayBufferCapacity(rateHz: Int) {
        val requiredSize = ((maxOf(FALLBACK_SAMPLE_RATE_48K, rateHz).toLong() * MAX_DELAY_MS) / 1000L).toInt()
        if (delayBuffer.size < requiredSize) {
            delayBuffer = FloatArray(requiredSize)
            writePosition = 0
            delayBufferDirty = false
        }
    }

    private fun startAudioTrackIfNeeded() = synchronized(audioTrackLock) {
        if (!isMicEnabled || !isRunning.get()) return
        val targetRate = monitorSampleRate.coerceAtLeast(SAMPLE_RATE)
        val existingTrack = audioTrack
        if (existingTrack != null && existingTrack.state == AudioTrack.STATE_INITIALIZED) {
            if (existingTrack.sampleRate == targetRate) {
                if (existingTrack.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    try { existingTrack.play() } catch (_: Exception) {}
                }
                return
            } else {
                try { existingTrack.stop() } catch (_: Exception) {}
                try { existingTrack.release() } catch (_: Exception) {}
                audioTrack = null
            }
        }

        try {
            val isBtOutput = lastContext?.let { AndroidAudioRouteMonitor.isBluetoothOutputActive(it) } == true
            val minTrackBuf = AudioTrack.getMinBufferSize(targetRate, CHANNEL_OUT, ENCODING)
            val framesPerChunkAtRate = ((CHUNK_SIZE.toLong() * targetRate) / SAMPLE_RATE).toInt().coerceAtLeast(CHUNK_SIZE)
            val baseBuf = if (minTrackBuf > 0) {
                minTrackBuf.coerceAtLeast(framesPerChunkAtRate * 2)
            } else {
                framesPerChunkAtRate * 4
            }
            val trackBufSize = if (isBtOutput) baseBuf * 2 else baseBuf

            val attrBuilder = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isBtOutput) {
                attrBuilder.setFlags(AudioAttributes.FLAG_LOW_LATENCY)
            }
            val audioAttributes = attrBuilder.build()

            val audioFormat = AudioFormat.Builder()
                .setSampleRate(targetRate)
                .setEncoding(ENCODING)
                .setChannelMask(CHANNEL_OUT)
                .build()

            val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AudioTrack.Builder()
                    .setAudioAttributes(audioAttributes)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(trackBufSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(
                        if (isBtOutput) AudioTrack.PERFORMANCE_MODE_NONE else AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
                    )
                    .build()
            } else {
                @Suppress("DEPRECATION")
                AudioTrack(
                    audioAttributes,
                    audioFormat,
                    trackBufSize,
                    AudioTrack.MODE_STREAM,
                    AudioManager.AUDIO_SESSION_ID_GENERATE
                )
            }

            if (track.state == AudioTrack.STATE_INITIALIZED) {
                track.play()
                audioTrack = track
            } else {
                track.release()
            }
        } catch (_: Exception) {}
    }

    private fun stopAudioTrack() = synchronized(audioTrackLock) {
        try {
            audioTrack?.stop()
        } catch (_: Exception) {}
        try {
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null
    }

    /**
     * Checks whether RECORD_AUDIO permission has been granted by the user.
     */
    fun hasPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Inspects and logs hardware audio pre-processing effects (NS, AEC, AGC) attached to [audioSessionId].
     * On Samsung Galaxy S9 and similar OEM devices, hardware NoiseSuppressor or AcousticEchoCanceler
     * on default MIC paths can attenuate sustained vocal pitch during concurrent music playback.
     */
    private fun inspectAndConfigureAudioEffects(audioSessionId: Int, selectedSource: Int) {
        val nsAvailable = try { NoiseSuppressor.isAvailable() } catch (_: Throwable) { false }
        val aecAvailable = try { AcousticEchoCanceler.isAvailable() } catch (_: Throwable) { false }
        val agcAvailable = try { AutomaticGainControl.isAvailable() } catch (_: Throwable) { false }

        var nsEnabledStatus = "N/A"
        var aecEnabledStatus = "N/A"
        var agcEnabledStatus = "N/A"

        if (audioSessionId > 0) {
            if (nsAvailable) {
                var ns: NoiseSuppressor? = null
                try {
                    ns = NoiseSuppressor.create(audioSessionId)
                    if (ns != null) {
                        val before = ns.enabled
                        if (before) ns.enabled = false
                        nsEnabledStatus = "was=$before,now=${ns.enabled}"
                    }
                } catch (t: Throwable) {
                    nsEnabledStatus = "err=${t.javaClass.simpleName}"
                } finally {
                    try { ns?.release() } catch (_: Throwable) {}
                }
            }
            if (aecAvailable) {
                var aec: AcousticEchoCanceler? = null
                try {
                    aec = AcousticEchoCanceler.create(audioSessionId)
                    if (aec != null) {
                        val before = aec.enabled
                        if (before) aec.enabled = false
                        aecEnabledStatus = "was=$before,now=${aec.enabled}"
                    }
                } catch (t: Throwable) {
                    aecEnabledStatus = "err=${t.javaClass.simpleName}"
                } finally {
                    try { aec?.release() } catch (_: Throwable) {}
                }
            }
            if (agcAvailable) {
                var agc: AutomaticGainControl? = null
                try {
                    agc = AutomaticGainControl.create(audioSessionId)
                    if (agc != null) {
                        val before = agc.enabled
                        if (before) agc.enabled = false
                        agcEnabledStatus = "was=$before,now=${agc.enabled}"
                    }
                } catch (t: Throwable) {
                    agcEnabledStatus = "err=${t.javaClass.simpleName}"
                } finally {
                    try { agc?.release() } catch (_: Throwable) {}
                }
            }
        }

        Log.i(
            DIAG_TAG,
            "AudioEffects session=$audioSessionId source=${audioSourceName(selectedSource)} | " +
                "NS(avail=$nsAvailable, $nsEnabledStatus) " +
                "AEC(avail=$aecAvailable, $aecEnabledStatus) " +
                "AGC(avail=$agcAvailable, $agcEnabledStatus)"
        )
    }

    /**
     * Starts the live microphone capture, echo DSP, and pitch detection loop.
     * Automatically configures Bluetooth SCO and USB microphone routing when connected.
     */
    @SuppressLint("MissingPermission")
    fun start(context: Context): Result<Unit> = synchronized(lifecycleLock) {
        if (isRunning.get()) return Result.success(Unit)

        val permissionGranted = hasPermission(context)
        Log.i(
            DIAG_TAG,
            "Device=${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}) | " +
                "Android=${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) | " +
                "RECORD_AUDIO=$permissionGranted"
        )

        if (!permissionGranted) {
            Log.w(TAG, "start() failed: RECORD_AUDIO permission not granted")
            return Result.failure(SecurityException("Microphone permission (RECORD_AUDIO) not granted."))
        }

        return runCatching {
            lastContext = context.applicationContext ?: context
            val audioMgr = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager = audioMgr

            val nativeRate = audioMgr?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
                ?: FALLBACK_SAMPLE_RATE_48K
            val nativeFramesPerBuf = audioMgr?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER) ?: "unknown"
            Log.i(
                DIAG_TAG,
                "AudioManager properties: nativeOutputSampleRate=$nativeRate, framesPerBuffer=$nativeFramesPerBuf, mode=${audioMgr?.mode}"
            )

            // Prioritize VOICE_RECOGNITION and UNPROCESSED before MIC/VOICE_COMMUNICATION.
            // On Samsung Galaxy S9 (SM-G960/SM-G965) and similar phones, AudioSource.MIC and VOICE_COMMUNICATION
            // engage aggressive stereo speaker barge-in noise suppression that strips vocal pitch during music playback.
            // Android CDD 5.4.2 guarantees VOICE_RECOGNITION disables noise suppression/AGC DSP for voice analysis.
            val sourcesToTry = buildList {
                add(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    val unprocessedSupported = audioMgr?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED)
                    if (unprocessedSupported.equals("true", ignoreCase = true)) {
                        add(MediaRecorder.AudioSource.UNPROCESSED)
                    }
                }
                add(MediaRecorder.AudioSource.MIC)
                add(MediaRecorder.AudioSource.DEFAULT)
                add(MediaRecorder.AudioSource.CAMCORDER)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    add(MediaRecorder.AudioSource.UNPROCESSED)
                }
                add(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
            }.distinct()

            // Try 44,100 Hz (Android CDD universal baseline), native sample rate, 48,000 Hz, and 16,000 Hz.
            // Searching source-first across compatible sample rates ensures we obtain a clean VOICE_RECOGNITION
            // capture path even on devices whose HAL only supports 44.1 kHz or 48 kHz for VOICE_RECOGNITION.
            val ratesToTry = listOf(
                FALLBACK_SAMPLE_RATE_44K,
                nativeRate,
                FALLBACK_SAMPLE_RATE_48K,
                SAMPLE_RATE
            ).filter { it > 0 }.distinct()

            var record: AudioRecord? = null
            var requestedSampleRate = SAMPLE_RATE
            var actualSampleRate = SAMPLE_RATE
            var selectedSource = MediaRecorder.AudioSource.VOICE_RECOGNITION
            var selectedBufferSize = 0
            var initialWarmupRead = 0

            val probeBuf = ShortArray(256)

            sourceLoop@ for (source in sourcesToTry) {
                for (rate in ratesToTry) {
                    val minRecordBuf = AudioRecord.getMinBufferSize(rate, CHANNEL_IN, ENCODING)
                    if (minRecordBuf <= 0) {
                        Log.d(
                            DIAG_TAG,
                            "Skipping unsupported config: source=${audioSourceName(source)} requestedRate=$rate minBuf=$minRecordBuf"
                        )
                        continue
                    }
                    val framesPerChunkAtRate = ((CHUNK_SIZE.toLong() * rate) / SAMPLE_RATE).toInt().coerceAtLeast(CHUNK_SIZE)
                    val recordBufSize = (minRecordBuf * 2).coerceAtLeast(framesPerChunkAtRate * 4)

                    val candidate = tryCreateAndVerifyRecord(
                        source = source,
                        requestedRate = rate,
                        recordBufSize = recordBufSize,
                        probeBuf = probeBuf
                    )
                    if (candidate != null) {
                        record = candidate.first
                        initialWarmupRead = candidate.second
                        requestedSampleRate = rate
                        actualSampleRate = candidate.first.sampleRate.takeIf { it > 0 } ?: rate
                        selectedSource = source
                        selectedBufferSize = recordBufSize
                        break@sourceLoop
                    }
                }
            }

            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                record?.release()
                Log.e(TAG, "AudioRecord failed to initialize across all sources/rates.")
                throw IllegalStateException("AudioRecord failed to initialize.")
            }

            // Route to preferred input device if a dedicated external USB microphone is attached
            var preferredDeviceDesc = "default"
            if (audioMgr != null) {
                try {
                    val inputDevices = audioMgr.getDevices(AudioManager.GET_DEVICES_INPUTS)
                    val inputSummary = inputDevices.joinToString { dev ->
                        "type=${dev.type}(${dev.productName})"
                    }
                    Log.i(DIAG_TAG, "Available input devices: [$inputSummary]")
                    val usbMic = inputDevices.firstOrNull {
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && it.type == AudioDeviceInfo.TYPE_USB_HEADSET) ||
                            it.type == AudioDeviceInfo.TYPE_USB_DEVICE
                    }
                    if (usbMic != null) {
                        record.preferredDevice = usbMic
                        preferredDeviceDesc = "USB(${usbMic.productName},type=${usbMic.type})"
                    }
                } catch (_: Exception) {}
            }

            inspectAndConfigureAudioEffects(record.audioSessionId, selectedSource)

            Log.i(
                DIAG_TAG,
                "AudioRecord READY | source=${audioSourceName(selectedSource)} | " +
                    "requestedRate=$requestedSampleRate Hz | actualRate=$actualSampleRate Hz | " +
                    "channelMask=$CHANNEL_IN (MONO) | encoding=$ENCODING (PCM_16BIT) | " +
                    "bufferSizeBytes=$selectedBufferSize | state=${record.state} | " +
                    "recordingState=${record.recordingState} | warmupRead=$initialWarmupRead samples | " +
                    "routing=$preferredDeviceDesc"
            )

            audioRecord = record
            monitorSampleRate = actualSampleRate
            ensureDelayBufferCapacity(actualSampleRate)
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                record.startRecording()
            }
            if (isMicEnabled) {
                startAudioTrackIfNeeded()
            }
            isRunning.set(true)

            if (pitchExecutor.isShutdown) {
                pitchExecutor = Executors.newSingleThreadExecutor { runnable ->
                    Thread(runnable, "KaraokePitchWorker").apply {
                        priority = Thread.MIN_PRIORITY
                        isDaemon = true
                    }
                }
            }

            val captureRate = actualSampleRate
            val activeSource = selectedSource
            val activeBufBytes = selectedBufferSize

            processingThread = Thread {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                val paddedChunkCapacity = CHUNK_SIZE + 16
                val inChunk = ShortArray(paddedChunkCapacity)
                val outChunk = ShortArray(paddedChunkCapacity)

                // Allocate capture buffer sized to match ~32ms (CHUNK_SIZE @ 16kHz) at the actual AudioRecord sample rate
                val rawChunkSamples = if (captureRate != SAMPLE_RATE) {
                    kotlin.math.ceil(CHUNK_SIZE.toDouble() * captureRate.toDouble() / SAMPLE_RATE.toDouble())
                        .toInt()
                        .coerceAtLeast(CHUNK_SIZE)
                } else {
                    CHUNK_SIZE
                }
                val rawCaptureBuffer = if (captureRate != SAMPLE_RATE) ShortArray(rawChunkSamples) else null
                val monitorOutChunk = if (rawCaptureBuffer != null) ShortArray(rawCaptureBuffer.size) else outChunk

                // Accumulator buffer for pitch analysis (1024 samples @ 16kHz = 64ms window)
                val pitchAccumulator = ShortArray(PITCH_BUFFER_SIZE)
                val pitchWorkerBuffer = ShortArray(PITCH_BUFFER_SIZE)

                var gateGain = 1.0f
                var prevSample = 0.0f
                var lastDiagLogElapsedMs = 0L
                var totalChunksRead = 0L
                var nonPositiveReadCount = 0L

                while (isRunning.get()) {
                    val activeRecord = audioRecord ?: break

                    val rawReadCount: Int
                    val read: Int
                    if (captureRate != SAMPLE_RATE && rawCaptureBuffer != null) {
                        val rawRead = activeRecord.read(rawCaptureBuffer, 0, rawCaptureBuffer.size)
                        rawReadCount = rawRead
                        if (rawRead <= 0) {
                            nonPositiveReadCount++
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastDiagLogElapsedMs >= DIAG_LOG_INTERVAL_MS) {
                                lastDiagLogElapsedMs = now
                                Log.w(
                                    DIAG_TAG,
                                    "AudioRecord.read returned $rawRead (nonPositiveCount=$nonPositiveReadCount) | " +
                                        "source=${audioSourceName(activeSource)} actualRate=$captureRate " +
                                        "state=${activeRecord.state} recState=${activeRecord.recordingState}"
                                )
                            }
                            try { Thread.sleep(15) } catch (_: InterruptedException) { break }
                            continue
                        }
                        read = downsampleToTargetRate(
                            sourceBuffer = rawCaptureBuffer,
                            sourceLength = rawRead,
                            sourceSampleRate = captureRate,
                            targetBuffer = inChunk,
                            maxTargetLength = paddedChunkCapacity,
                            targetSampleRate = SAMPLE_RATE
                        )
                    } else {
                        val directRead = activeRecord.read(inChunk, 0, CHUNK_SIZE)
                        rawReadCount = directRead
                        if (directRead <= 0) {
                            nonPositiveReadCount++
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastDiagLogElapsedMs >= DIAG_LOG_INTERVAL_MS) {
                                lastDiagLogElapsedMs = now
                                Log.w(
                                    DIAG_TAG,
                                    "AudioRecord.read returned $directRead (nonPositiveCount=$nonPositiveReadCount) | " +
                                        "source=${audioSourceName(activeSource)} actualRate=$captureRate " +
                                        "state=${activeRecord.state} recState=${activeRecord.recordingState}"
                                )
                            }
                            try { Thread.sleep(15) } catch (_: InterruptedException) { break }
                            continue
                        }
                        read = directRead
                    }

                    if (read <= 0) continue
                    totalChunksRead++

                    // Compute peakShort and RMS from live mic input for VU metering, vocal scoring, and diagnostics
                    var peakShort = 0
                    for (i in 0 until read) {
                        val absVal = abs(inChunk[i].toInt())
                        if (absVal > peakShort) peakShort = absVal
                    }
                    val rawPeak = (peakShort / 3200f).coerceIn(0f, 1f)
                    val currentPeak = if (rawPeak < 0.002f) 0f else (kotlin.math.round(rawPeak * 200f) / 200f)
                    if (_micLevelFlow.value != currentPeak) {
                        _micLevelFlow.value = currentPeak
                    }

                    val monitorInput = rawCaptureBuffer ?: inChunk
                    val monitorRead = if (rawCaptureBuffer != null) rawReadCount else read

                    if (isMicEnabled) {
                        val activeTrack = synchronized(audioTrackLock) {
                            val t = audioTrack
                            if (t != null && t.state == AudioTrack.STATE_INITIALIZED) t else null
                        }
                        if (activeTrack != null) {
                            val preset = vocalPreset
                            val delaySamples = if (preset.delayMs > 0 && delayBuffer.isNotEmpty()) {
                                ((captureRate.toLong() * preset.delayMs) / 1000L).toInt().coerceIn(100, delayBuffer.size - 1)
                            } else {
                                0
                            }
                            val toneMultiplier = if (isTonePresenceEnabled) preset.toneBoost else 1.0f

                            val dspResult = processEnhancedDsp(
                                input = monitorInput,
                                output = monitorOutChunk,
                                length = monitorRead,
                                delayBuffer = delayBuffer,
                                writeIndex = writePosition,
                                delaySamples = delaySamples,
                                gain = micVolume,
                                echoLevel = if (preset == VocalReverbPreset.DRY_CLEAN) 0f else echoLevel,
                                decayRate = preset.decayRate,
                                echoMixRatio = preset.echoMix,
                                toneBoost = toneMultiplier,
                                isNoiseGateEnabled = isNoiseGateEnabled,
                                noiseGateThreshold = noiseGateThreshold,
                                initialGateGain = gateGain,
                                initialPrevSample = prevSample,
                                sampleRateHz = captureRate
                            )
                            writePosition = dspResult.writeIndex
                            gateGain = dspResult.lastGateGain
                            prevSample = dspResult.lastPrevSample
                            if (delaySamples > 0) {
                                delayBufferDirty = true
                            }

                            if (isMicEnabled && isRunning.get()) {
                                try {
                                    // Non-blocking write prevents Bluetooth/HAL stalls from freezing AudioRecord,
                                    // pitch detection, and performance recording on KaraokeMicDspThread.
                                    val written = activeTrack.write(
                                        monitorOutChunk,
                                        0,
                                        monitorRead,
                                        AudioTrack.WRITE_NON_BLOCKING
                                    )
                                    if (written == AudioTrack.ERROR_DEAD_OBJECT) {
                                        stopAudioTrack()
                                        startAudioTrackIfNeeded()
                                    }
                                } catch (_: Exception) {}
                            }
                        }
                    } else {
                        // Speaker monitor muted: do NOT write silence to AudioTrack.
                        if (delayBufferDirty) {
                            delayBuffer.fill(0f)
                            delayBufferDirty = false
                        }
                    }

                    // Phase 27 Performance Audio Recording: pass 16kHz-normalized PCM to recorder
                    val rec = performanceRecorder
                    if (rec != null && rec.isRecording.get()) {
                        if (isMicEnabled) {
                            val recLen = if (captureRate != SAMPLE_RATE) {
                                downsampleToTargetRate(
                                    sourceBuffer = monitorOutChunk,
                                    sourceLength = monitorRead,
                                    sourceSampleRate = captureRate,
                                    targetBuffer = outChunk,
                                    maxTargetLength = paddedChunkCapacity,
                                    targetSampleRate = SAMPLE_RATE
                                )
                            } else {
                                monitorRead
                            }
                            rec.writePcmData(outChunk, recLen)
                        } else {
                            rec.writePcmData(inChunk, read)
                        }
                    }

                    // Real-Time Vocal Pitch Detection: runs continuously from raw 16kHz-normalized microphone input
                    // with 50% sliding-window overlap on every audio chunk (~32ms)
                    if (isPitchDetectionEnabled && !pitchExecutor.isShutdown) {
                        val slideSize = minOf(read, PITCH_BUFFER_SIZE)
                        System.arraycopy(pitchAccumulator, slideSize, pitchAccumulator, 0, PITCH_BUFFER_SIZE - slideSize)
                        System.arraycopy(inChunk, 0, pitchAccumulator, PITCH_BUFFER_SIZE - slideSize, slideSize)

                        // Concurrency gate: if worker thread is still computing pitch for previous frame,
                        // drop this frame instead of queueing unbounded tasks.
                        if (isPitchAnalyzing.compareAndSet(false, true)) {
                            System.arraycopy(pitchAccumulator, 0, pitchWorkerBuffer, 0, PITCH_BUFFER_SIZE)
                            val chunkPeakShortSnap = peakShort
                            val chunkPeakNormSnap = currentPeak
                            val rawReadSnap = rawReadCount
                            val downsampledReadSnap = read
                            val chunkIndexSnap = totalChunksRead
                            try {
                                pitchExecutor.execute {
                                    try {
                                        // YIN CMNDF is scale-invariant; pass unclipped 16-bit PCM directly
                                        // so mixed-amplitude sliding windows are never hard-clipped.
                                        val windowRms = calculateNormalizedRms(pitchWorkerBuffer, PITCH_BUFFER_SIZE)
                                        _micRmsFlow.value = windowRms
                                        val result = pitchDetector.detectPitch(pitchWorkerBuffer, targetGuideFreqHz = targetGuideFrequencyHz)
                                        _pitchFlow.value = result

                                        val now = SystemClock.elapsedRealtime()
                                        if (now - lastDiagLogElapsedMs >= DIAG_LOG_INTERVAL_MS) {
                                            lastDiagLogElapsedMs = now
                                            val classification = when {
                                                windowRms < 0.0002f -> "SILENCE"
                                                result == null -> "UNVOICED_OR_LOW_CLARITY"
                                                else -> "VALID_PITCH"
                                            }
                                            val freqStr = result?.let { String.format(Locale.US, "%.1fHz", it.frequencyHz) } ?: "none"
                                            val noteStr = result?.noteName ?: "-"
                                            val confStr = result?.let { String.format(Locale.US, "%.2f", it.clarity) } ?: "0.00"
                                            val rmsStr = String.format(Locale.US, "%.5f", windowRms)
                                            val peakStr = String.format(Locale.US, "%.4f", chunkPeakNormSnap)

                                            Log.d(
                                                DIAG_TAG,
                                                "Frame#$chunkIndexSnap | src=${audioSourceName(activeSource)} " +
                                                    "rate=${captureRate}->${SAMPLE_RATE}Hz buf=${activeBufBytes}B | " +
                                                    "read=$rawReadSnap(${downsampledReadSnap}@16k) " +
                                                    "state=${activeRecord.state}/${activeRecord.recordingState} | " +
                                                    "rms=$rmsStr peakShort=$chunkPeakShortSnap peakLvl=$peakStr | " +
                                                    "pitch=$freqStr ($noteStr) conf=$confStr status=$classification"
                                            )
                                        }
                                    } finally {
                                        isPitchAnalyzing.set(false)
                                    }
                                }
                            } catch (_: Exception) {
                                isPitchAnalyzing.set(false)
                            }
                        }
                    }
                }
            }.apply {
                name = "KaraokeMicDspThread"
                isDaemon = true
                start()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun tryCreateAndVerifyRecord(
        source: Int,
        requestedRate: Int,
        recordBufSize: Int,
        probeBuf: ShortArray
    ): Pair<AudioRecord, Int>? {
        // 1. Try modern AudioRecord.Builder
        try {
            val candidate = AudioRecord.Builder()
                .setAudioSource(source)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(ENCODING)
                        .setSampleRate(requestedRate)
                        .setChannelMask(CHANNEL_IN)
                        .build()
                )
                .setBufferSizeInBytes(recordBufSize)
                .build()
            val verified = verifyCandidateRecord(candidate, source, requestedRate, recordBufSize, probeBuf, isLegacy = false)
            if (verified != null) return verified
        } catch (t: Throwable) {
            Log.d(DIAG_TAG, "Builder failed for source=${audioSourceName(source)} rate=$requestedRate: ${t.message}")
        }

        // 2. Fallback to legacy constructor
        try {
            @Suppress("DEPRECATION")
            val candidate = AudioRecord(source, requestedRate, CHANNEL_IN, ENCODING, recordBufSize)
            val verified = verifyCandidateRecord(candidate, source, requestedRate, recordBufSize, probeBuf, isLegacy = true)
            if (verified != null) return verified
        } catch (t: Throwable) {
            Log.d(DIAG_TAG, "Legacy ctor failed for source=${audioSourceName(source)} rate=$requestedRate: ${t.message}")
        }

        return null
    }

    private fun verifyCandidateRecord(
        candidate: AudioRecord,
        source: Int,
        requestedRate: Int,
        recordBufSize: Int,
        probeBuf: ShortArray,
        isLegacy: Boolean
    ): Pair<AudioRecord, Int>? {
        try {
            if (candidate.state != AudioRecord.STATE_INITIALIZED) {
                Log.d(
                    DIAG_TAG,
                    "Candidate uninitialized (${if (isLegacy) "legacy" else "builder"}): " +
                        "source=${audioSourceName(source)} reqRate=$requestedRate state=${candidate.state}"
                )
                candidate.release()
                return null
            }

            candidate.startRecording()
            if (candidate.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                Log.d(
                    DIAG_TAG,
                    "Candidate failed to enter RECORDSTATE_RECORDING: " +
                        "source=${audioSourceName(source)} reqRate=$requestedRate recState=${candidate.recordingState}"
                )
                try { candidate.stop() } catch (_: Exception) {}
                candidate.release()
                return null
            }

            // Perform a quick synchronous probe read to confirm the Samsung/OEM AudioHAL
            // actually delivers PCM samples for this (source, rate) pair.
            val probeSamples = minOf(probeBuf.size, recordBufSize / 2).coerceAtLeast(64)
            val probeRead = candidate.read(probeBuf, 0, probeSamples)
            val actualRate = candidate.sampleRate
            if (probeRead > 0 && actualRate > 0) {
                Log.i(
                    TAG,
                    "AudioRecord acquired (${if (isLegacy) "legacy" else "builder"})! " +
                        "source=${audioSourceName(source)}, requestedRate=$requestedRate, actualRate=$actualRate, " +
                        "bufferSize=$recordBufSize, probeRead=$probeRead"
                )
                return candidate to probeRead
            } else {
                Log.w(
                    DIAG_TAG,
                    "Candidate probe read failed (probeRead=$probeRead, actualRate=$actualRate) for " +
                        "source=${audioSourceName(source)} reqRate=$requestedRate; releasing and trying next."
                )
                try { candidate.stop() } catch (_: Exception) {}
                candidate.release()
                return null
            }
        } catch (t: Throwable) {
            Log.w(
                DIAG_TAG,
                "Candidate verification exception for source=${audioSourceName(source)} reqRate=$requestedRate: ${t.message}"
            )
            try { candidate.stop() } catch (_: Exception) {}
            try { candidate.release() } catch (_: Exception) {}
            return null
        }
    }

    /**
     * Stops the audio capture and playback loop.
     */
    fun stop() = synchronized(lifecycleLock) {
        val wasRunning = isRunning.getAndSet(false)
        val recordToStop = audioRecord
        val threadToStop = processingThread
        if (!wasRunning && recordToStop == null && threadToStop == null) {
            return
        }

        Log.i(TAG, "stop() called (wasRunning=$wasRunning).")
        _pitchFlow.value = null
        _micLevelFlow.value = 0f
        isPitchAnalyzing.set(false)

        // Stop AudioRecord BEFORE joining processingThread so any blocking AudioRecord.read()
        // inside Samsung/OEM AudioHAL unblocks immediately.
        try {
            recordToStop?.stop()
        } catch (_: Exception) {}

        try {
            threadToStop?.interrupt()
            threadToStop?.join(500)
        } catch (_: Exception) {}
        processingThread = null

        try {
            recordToStop?.release()
        } catch (_: Exception) {}
        audioRecord = null

        stopAudioTrack()
        delayBuffer.fill(0f)
        delayBufferDirty = false
        writePosition = 0
        monitorSampleRate = SAMPLE_RATE
    }

    /**
     * Releases all audio resources and clears delay memory.
     */
    fun release() = synchronized(lifecycleLock) {
        stop()
        try {
            pitchExecutor.shutdownNow()
        } catch (_: Exception) {}
        delayBuffer.fill(0f)
        writePosition = 0
        _micLevelFlow.value = 0f
    }
}
