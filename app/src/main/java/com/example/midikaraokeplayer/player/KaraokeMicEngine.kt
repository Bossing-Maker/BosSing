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
import android.os.Build
import android.os.Process
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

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
        const val SAMPLE_RATE = 16000
        const val CHANNEL_IN = AudioFormat.CHANNEL_IN_MONO
        const val CHANNEL_OUT = AudioFormat.CHANNEL_OUT_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val CHUNK_SIZE = 512
        const val PITCH_BUFFER_SIZE = 512
        const val MAX_DELAY_MS = 500
        const val DEFAULT_DELAY_MS = 160 // Classic videoke echo timing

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
            initialPrevSample: Float = 0.0f
        ): DspProcessResult {
            var currWrite = writeIndex
            val bufferSize = delayBuffer.size
            var currentGateGain = initialGateGain
            var prevSample = initialPrevSample
            var peakShort = 0

            // 1. Calculate peak signal for noise gate & VU meter
            for (i in 0 until length) {
                val absVal = kotlin.math.abs(input[i].toInt())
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
                    currentGateGain += (targetGateGain - currentGateGain) * 0.25f
                } else {
                    currentGateGain += (targetGateGain - currentGateGain) * 0.003f
                }
                if (currentGateGain < 0.001f) currentGateGain = 0f

                val effectiveGain = gain * currentGateGain

                // Vocal presence / tone shimmer
                val rawDry = input[i] * effectiveGain
                val highFreq = rawDry - prevSample
                val dryWithTone = if (toneBoost > 1.0f && effectiveGain > 0.001f) {
                    rawDry + (highFreq * (toneBoost - 1.0f) * 0.35f)
                } else {
                    rawDry
                }
                prevSample = rawDry

                // Delay reflection
                val readPos = if (bufferSize > 0) (currWrite - delaySamples + bufferSize) % bufferSize else 0
                val delayed = if (delaySamples > 0 && bufferSize > 0) delayBuffer[readPos] else 0f

                val wet = dryWithTone + delayed * (echoLevel * echoMixRatio)
                val clamped = wet.coerceIn(-32767f, 32767f)
                output[i] = clamped.toInt().toShort()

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

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var processingThread: Thread? = null
    private var audioManager: AudioManager? = null
    private var isBluetoothScoActive = false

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

    @Volatile
    var isPitchDetectionEnabled: Boolean = true

    // Real-time Pitch Detection flow
    private val _pitchFlow = MutableStateFlow<PitchResult?>(null)
    val pitchFlow: StateFlow<PitchResult?> = _pitchFlow.asStateFlow()

    private val pitchDetector = PitchDetector(sampleRate = SAMPLE_RATE)
    private var pitchExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "KaraokePitchWorker").apply {
            priority = Thread.MIN_PRIORITY
            isDaemon = true
        }
    }
    private val isPitchAnalyzing = AtomicBoolean(false)

    private val delayBuffer = FloatArray((SAMPLE_RATE * MAX_DELAY_MS) / 1000)
    private var writePosition = 0

    @Synchronized
    private fun startAudioTrackIfNeeded() {
        if (!isMicEnabled) return
        if (audioTrack != null && audioTrack?.state == AudioTrack.STATE_INITIALIZED) {
            if (audioTrack?.playState != AudioTrack.PLAYSTATE_PLAYING) {
                try { audioTrack?.play() } catch (_: Exception) {}
            }
            return
        }

        try {
            val minTrackBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_OUT, ENCODING)
            val trackBufSize = (minTrackBuf * 2).coerceAtLeast(CHUNK_SIZE * 4)

            val attrBuilder = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                attrBuilder.setFlags(AudioAttributes.FLAG_LOW_LATENCY)
            }
            val audioAttributes = attrBuilder.build()

            val audioFormat = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(ENCODING)
                .setChannelMask(CHANNEL_OUT)
                .build()

            val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AudioTrack.Builder()
                    .setAudioAttributes(audioAttributes)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(trackBufSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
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

    @Synchronized
    private fun stopAudioTrack() {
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
     * Starts the live microphone capture, echo DSP, and pitch detection loop.
     * Automatically configures Bluetooth SCO and USB microphone routing when connected.
     */
    @SuppressLint("MissingPermission")
    fun start(context: Context): Result<Unit> {
        if (isRunning.get()) return Result.success(Unit)

        if (!hasPermission(context)) {
            return Result.failure(SecurityException("Microphone permission (RECORD_AUDIO) not granted."))
        }

        return runCatching {
            val audioMgr = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager = audioMgr

            var hasBtMic = false
            if (audioMgr != null) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val commDevices = audioMgr.availableCommunicationDevices
                        val btCommDevice = commDevices.firstOrNull {
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                        }
                        if (btCommDevice != null) {
                            audioMgr.setCommunicationDevice(btCommDevice)
                            hasBtMic = true
                            isBluetoothScoActive = true
                        }
                    }
                    if (!hasBtMic) {
                        val devices = audioMgr.getDevices(AudioManager.GET_DEVICES_INPUTS)
                        val hasBt = devices.any {
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
                        }
                        if (hasBt) {
                            @Suppress("DEPRECATION")
                            audioMgr.startBluetoothSco()
                            @Suppress("DEPRECATION")
                            audioMgr.isBluetoothScoOn = true
                            isBluetoothScoActive = true
                        }
                    }
                } catch (_: Exception) {}
            }

            val minRecordBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_IN, ENCODING)
            val recordBufSize = (minRecordBuf * 2).coerceAtLeast(CHUNK_SIZE * 4)

            val sourcesToTry = if (isBluetoothScoActive) {
                listOf(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.MIC,
                    MediaRecorder.AudioSource.DEFAULT
                )
            } else {
                listOf(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.MIC,
                    MediaRecorder.AudioSource.CAMCORDER,
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    MediaRecorder.AudioSource.DEFAULT
                )
            }

            var record: AudioRecord? = null
            for (source in sourcesToTry) {
                try {
                    val candidate = AudioRecord.Builder()
                        .setAudioSource(source)
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(ENCODING)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(CHANNEL_IN)
                                .build()
                        )
                        .setBufferSizeInBytes(recordBufSize)
                        .build()
                    if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                        record = candidate
                        break
                    } else {
                        candidate.release()
                    }
                } catch (_: Exception) {}
            }

            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                record?.release()
                throw IllegalStateException("AudioRecord failed to initialize.")
            }

            // Route to preferred input device:
            // Priority 1: Bluetooth microphone (SCO, BLE Headset)
            // Priority 2: USB microphone / sound card (USB Headset, USB Device)
            // Priority 3: Built-in TV / Remote microphone (TYPE_BUILTIN_MIC)
            // Priority 4: Any input device that is NOT TYPE_WIRED_HEADSET
            //
            // CRITICAL FIX FOR 3.5mm-to-RCA TV AUDIO CABLE (TRRS 4-pole plug):
            // When connecting the TV's headphone jack to a speaker using a 4-pole TRRS 3.5mm plug,
            // Android OS falsely detects a wired headset with a microphone (TYPE_WIRED_HEADSET).
            // Because the RCA cable only carries L/R audio to the speaker, the mic pin is an open circuit (silence)!
            // If we don't explicitly override the device, Android routes AudioRecord to the silent 3.5mm jack.
            // By actively preferring TYPE_BUILTIN_MIC / Bluetooth / USB, we ensure singing is captured!
            if (audioMgr != null) {
                try {
                    val inputDevices = audioMgr.getDevices(AudioManager.GET_DEVICES_INPUTS)
                    val targetDevice = inputDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
                    } ?: inputDevices.firstOrNull {
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && it.type == AudioDeviceInfo.TYPE_USB_HEADSET) ||
                        it.type == AudioDeviceInfo.TYPE_USB_DEVICE
                    } ?: inputDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC
                    } ?: inputDevices.firstOrNull {
                        it.type != AudioDeviceInfo.TYPE_WIRED_HEADSET
                    }
                    if (targetDevice != null) {
                        record.preferredDevice = targetDevice
                    }
                } catch (_: Exception) {}
            }

            audioRecord = record
            audioRecord?.startRecording()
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

            processingThread = Thread {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                val inChunk = ShortArray(CHUNK_SIZE)
                val outChunk = ShortArray(CHUNK_SIZE)

                // Accumulator buffer for pitch analysis
                val pitchAccumulator = ShortArray(PITCH_BUFFER_SIZE)
                var pitchAccumPos = 0
                val pitchWorkerBuffer = ShortArray(PITCH_BUFFER_SIZE)

                var gateGain = 1.0f
                var prevSample = 0.0f

                while (isRunning.get()) {
                    val record = audioRecord ?: break

                    val read = record.read(inChunk, 0, CHUNK_SIZE)
                    if (read <= 0) {
                        try {
                            Thread.sleep(15)
                        } catch (_: InterruptedException) {
                            break
                        }
                        continue
                    }

                    if (isMicEnabled) {
                        val track = audioTrack
                        if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                            val preset = vocalPreset
                            val delaySamples = if (preset.delayMs > 0) {
                                ((SAMPLE_RATE * preset.delayMs) / 1000).coerceIn(100, delayBuffer.size - 1)
                            } else {
                                0
                            }
                            val toneMultiplier = if (isTonePresenceEnabled) preset.toneBoost else 1.0f

                            val dspResult = processEnhancedDsp(
                                input = inChunk,
                                output = outChunk,
                                length = read,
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
                                initialPrevSample = prevSample
                            )
                            writePosition = dspResult.writeIndex
                            gateGain = dspResult.lastGateGain
                            prevSample = dspResult.lastPrevSample
                            _micLevelFlow.value = dspResult.peakLevel

                            track.write(outChunk, 0, read)
                        }
                    } else {
                        // Speaker monitor muted: do NOT write silence to AudioTrack.
                        delayBuffer.fill(0f)
                        var peakShort = 0
                        for (i in 0 until read) {
                            val absVal = kotlin.math.abs(inChunk[i].toInt())
                            if (absVal > peakShort) peakShort = absVal
                        }
                        _micLevelFlow.value = (peakShort / 32767f).coerceIn(0f, 1f)
                    }

                    // Phase 27 Performance Audio Recording: pass live PCM to recorder
                    val rec = performanceRecorder
                    if (rec != null && rec.isRecording.get()) {
                        rec.writePcmData(if (isMicEnabled) outChunk else inChunk, read)
                    }

                    // Real-Time Vocal Pitch Detection: runs continuously from raw microphone input
                    // regardless of whether speaker monitoring/echo is muted or unmuted.
                    if (isPitchDetectionEnabled && !pitchExecutor.isShutdown) {
                        val toCopy = minOf(read, PITCH_BUFFER_SIZE - pitchAccumPos)
                        System.arraycopy(inChunk, 0, pitchAccumulator, pitchAccumPos, toCopy)
                        pitchAccumPos += toCopy

                        if (pitchAccumPos >= PITCH_BUFFER_SIZE) {
                            pitchAccumPos = 0

                            // Concurrency gate: if worker thread is still computing pitch for previous frame,
                            // drop this frame instead of queueing unbounded tasks.
                            // This prevents 100% CPU starvation, input lag, and Bluetooth packet drops on Android TV.
                            if (isPitchAnalyzing.compareAndSet(false, true)) {
                                System.arraycopy(pitchAccumulator, 0, pitchWorkerBuffer, 0, PITCH_BUFFER_SIZE)
                                try {
                                    pitchExecutor.execute {
                                        try {
                                            val result = pitchDetector.detectPitch(pitchWorkerBuffer)
                                            _pitchFlow.value = result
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
                }
            }.apply {
                name = "KaraokeMicDspThread"
                isDaemon = true
                start()
            }
        }
    }

    /**
     * Stops the audio capture and playback loop.
     */
    fun stop() {
        isRunning.set(false)
        _pitchFlow.value = null
        _micLevelFlow.value = 0f
        isPitchAnalyzing.set(false)

        if (isBluetoothScoActive) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager?.clearCommunicationDevice()
                }
                @Suppress("DEPRECATION")
                audioManager?.stopBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager?.isBluetoothScoOn = false
            } catch (_: Exception) {}
            isBluetoothScoActive = false
        }

        try {
            processingThread?.interrupt()
            processingThread?.join(500)
        } catch (_: Exception) {}
        processingThread = null

        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        audioRecord?.release()
        audioRecord = null

        stopAudioTrack()
    }

    /**
     * Releases all audio resources and clears delay memory.
     */
    fun release() {
        stop()
        try {
            pitchExecutor.shutdownNow()
        } catch (_: Exception) {}
        delayBuffer.fill(0f)
        writePosition = 0
        _micLevelFlow.value = 0f
    }
}
