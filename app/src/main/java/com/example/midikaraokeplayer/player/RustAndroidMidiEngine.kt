package com.example.midikaraokeplayer.player

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import android.util.Log
import com.example.midikaraokeplayer.RustBridge
import com.example.midikaraokeplayer.model.RustAudioBufferProfile
import com.example.midikaraokeplayer.model.RustAudioTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Android Rust Audio Port (Phase 2):
 * Drives `rust_core`'s `rustysynth` SoundFont synthesizer and MIDI sequencer via JNI,
 * streaming interleaved 16-bit stereo PCM frames into a configurable [AudioTrack] on
 * a dedicated `THREAD_PRIORITY_URGENT_AUDIO` thread with:
 * - Thread-safe async SoundFont hot-swapping (pause/drain render loop during `initAndroidRustEngine`)
 * - Configurable polyphony cap (32 / 64 / 128 / 256 voices)
 * - Persisted Android 7.0 / TV Box buffer profiles (`LOW_LATENCY`, `BALANCED`, `TV_BOX_SAFE`)
 *   and selectable sample rates (`44100 Hz` / `48000 Hz`)
 * - AudioTrack underrun / write-error / stall recovery
 * - Automatic & manual Audio Panic (`nativeTriggerAudioPanic`)
 */
class RustAndroidMidiEngine(private val context: Context) {

    companion object {
        private const val TAG = "RustAndroidMidiEngine"
        private const val CHANNELS = 2
        private const val PREFS_NAME = "rust_audio_prefs"
        private const val KEY_ACTIVE_SF_PATH = "active_rust_sf_path"
        private const val KEY_MAX_POLYPHONY = "rust_max_polyphony"
        private const val KEY_BUFFER_PROFILE = "rust_buffer_profile"
        private const val KEY_SAMPLE_RATE = "rust_sample_rate"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val streamLock = Any()
    private val sfSwapLock = Any()
    private val renderPauseLock = ReentrantLock()
    private val renderPauseCondition = renderPauseLock.newCondition()
    private val renderIdleLock = ReentrantLock()
    private val renderIdleCondition = renderIdleLock.newCondition()

    private val isThreadAlive = AtomicBoolean(false)
    private val isStreamingActive = AtomicBoolean(false)
    private val inRenderIteration = AtomicBoolean(false)
    private val isPlaybackComplete = AtomicBoolean(false)
    private val isReleased = AtomicBoolean(false)

    @Volatile
    private var audioTrack: AudioTrack? = null
    private var renderThread: Thread? = null

    @Volatile
    var sampleRate: Int = loadInitialSampleRate()
        private set

    @Volatile
    var maxPolyphony: Int = loadInitialMaxPolyphony()
        private set

    @Volatile
    var bufferProfile: RustAudioBufferProfile = loadInitialBufferProfile()
        private set

    @Volatile
    private var loadedSfPath: String? = prefs.getString(KEY_ACTIVE_SF_PATH, null)?.takeIf {
        it.isNotBlank() && File(it).exists()
    }

    @Volatile
    private var loadedSfDisplayName: String = loadedSfPath?.let { File(it).name } ?: "Default"

    @Volatile
    private var hasMidiLoaded: Boolean = false

    @Volatile
    private var lastTransposeSemitones: Int = 0

    @Volatile
    private var lastTempoScale: Float = 1.0f

    @Volatile
    private var lastMelodyGuideMode: Int = 0

    @Volatile
    private var lastCustomMelodyVolume: Float = 0.35f

    @Volatile
    private var lastMasterVolume: Float = 1.0f

    @Volatile
    private var lastReverbLevel: Float = 0.35f

    @Volatile
    private var isSoundFontLoading: Boolean = false

    @Volatile
    private var loadingSoundFontName: String? = null

    @Volatile
    private var isBluetoothOutputActive: Boolean = false

    @Volatile
    private var preferredOutputDevice: AudioDeviceInfo? = null

    private val _telemetry = MutableStateFlow(buildTelemetrySnapshot())
    val telemetry: StateFlow<RustAudioTelemetry> = _telemetry.asStateFlow()

    private fun isAndroid7OrTvDevice(): Boolean {
        val isApi24Or25 = Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTv = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        return isApi24Or25 || isTv
    }

    private fun isLowRamOrLegacyApiDevice(): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice == true
        return Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1 || isLowRam
    }

    private fun resolveDeviceNativeSampleRate(): Int {
        if (isAndroid7OrTvDevice()) return 44100
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val nativeRate = runCatching {
            am?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
        }.getOrNull()
        return if (nativeRate == 48000) 48000 else 44100
    }

    private fun loadInitialSampleRate(): Int {
        val saved = prefs.getInt(KEY_SAMPLE_RATE, -1)
        return if (saved == 44100 || saved == 48000) saved else resolveDeviceNativeSampleRate()
    }

    private fun loadInitialMaxPolyphony(): Int {
        val saved = prefs.getInt(KEY_MAX_POLYPHONY, -1)
        return if (saved in RustAudioBufferProfile.SUPPORTED_POLYPHONY_OPTIONS) {
            saved
        } else if (isAndroid7OrTvDevice() || isLowRamOrLegacyApiDevice()) {
            64
        } else {
            128
        }
    }

    private fun loadInitialBufferProfile(): RustAudioBufferProfile {
        val savedId = prefs.getString(KEY_BUFFER_PROFILE, null)
        return if (!savedId.isNullOrBlank()) {
            RustAudioBufferProfile.fromId(savedId)
        } else if (isAndroid7OrTvDevice()) {
            RustAudioBufferProfile.TV_BOX_SAFE
        } else {
            RustAudioBufferProfile.BALANCED
        }
    }

    private fun buildTelemetrySnapshot(): RustAudioTelemetry {
        val nativePath = runCatching { RustBridge.nativeGetActiveSoundFontPath() }.getOrDefault("")
        val resolvedPath = nativePath.ifBlank { loadedSfPath.orEmpty() }
        val sfName = if (resolvedPath.isNotBlank()) {
            File(resolvedPath).name
        } else {
            loadedSfDisplayName
        }
        return RustAudioTelemetry(
            activeSoundFontName = sfName,
            activeSoundFontPath = resolvedPath,
            sampleRateHz = sampleRate,
            maxPolyphony = maxPolyphony,
            bufferProfile = bufferProfile,
            isSoundFontLoading = isSoundFontLoading,
            loadingSoundFontName = loadingSoundFontName
        )
    }

    private fun emitTelemetry() {
        _telemetry.value = buildTelemetrySnapshot()
    }

    /**
     * Safely pauses and drains the `AudioTrack` render thread before executing [block]
     * (e.g. `initAndroidRustEngine`, polyphony rebuild, or AudioTrack recreation),
     * preventing JNI race conditions and audio pops, then resumes cleanly if playback was active.
     */
    private inline fun <T> withPausedAudioRender(block: () -> T): T {
        val wasStreaming = isStreamingActive.getAndSet(false)
        renderPauseLock.withLock {
            renderPauseCondition.signalAll()
        }

        if (wasStreaming || inRenderIteration.get()) {
            synchronized(streamLock) {
                runCatching {
                    audioTrack?.pause()
                    audioTrack?.flush()
                }
            }
            val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(250L)
            renderIdleLock.withLock {
                while (inRenderIteration.get()) {
                    val remaining = deadlineNs - System.nanoTime()
                    if (remaining <= 0L) break
                    try {
                        renderIdleCondition.await(remaining, TimeUnit.NANOSECONDS)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
            }
        }

        runCatching { RustBridge.nativeTriggerAudioPanic() }

        return try {
            block()
        } finally {
            if (wasStreaming && hasMidiLoaded && isThreadAlive.get() && !isReleased.get()) {
                if (ensureAudioTrackAndThread()) {
                    synchronized(streamLock) {
                        if (!isReleased.get() && isThreadAlive.get()) {
                            runCatching { audioTrack?.play() }
                        }
                    }
                    if (!isReleased.get() && isThreadAlive.get()) {
                        isStreamingActive.set(true)
                        renderPauseLock.withLock {
                            renderPauseCondition.signalAll()
                        }
                    }
                }
            }
        }
    }

    /**
     * Initializes the native Rust synthesizer at the configured sample rate and polyphony,
     * optionally mounting a SoundFont (.sf2/.sf3) file path.
     */
    fun initialize(soundFontPath: String = ""): Boolean {
        val effectivePath = soundFontPath.trim().ifBlank { loadedSfPath.orEmpty() }
        val targetRate = sampleRate
        val targetPolyphony = maxPolyphony

        val ok = synchronized(sfSwapLock) {
            withPausedAudioRender {
                runCatching {
                    RustBridge.nativeSetMaxPolyphony(targetPolyphony)
                    RustBridge.initAndroidRustEngine(effectivePath, targetRate)
                }.getOrElse { e ->
                    Log.e(TAG, "initAndroidRustEngine failed: ${e.message}")
                    false
                }
            }
        }

        if (ok && effectivePath.isNotBlank() && File(effectivePath).exists()) {
            loadedSfPath = effectivePath
            loadedSfDisplayName = File(effectivePath).name
            prefs.edit().putString(KEY_ACTIVE_SF_PATH, effectivePath).apply()
        }
        emitTelemetry()
        return ok
    }

    /**
     * Loads a SoundFont (.sf2 / .sf3) file into the Rust synthesizer.
     * Intended to be called off the UI thread (`Dispatchers.IO`).
     * Pauses/drains the `AudioTrack` render loop safely during `initAndroidRustEngine(...)`.
     */
    fun loadSoundFont(soundFontFile: File?, displayName: String? = null): Boolean {
        if (isReleased.get()) return false
        if (soundFontFile == null || !soundFontFile.exists() || soundFontFile.length() < 100L) {
            Log.w(TAG, "Invalid SoundFont file for RustySynth: ${soundFontFile?.absolutePath}")
            return false
        }
        if (soundFontFile.extension.equals("sf3", ignoreCase = true)) {
            Log.w(TAG, "RustySynth does not support compressed .sf3 SoundFonts (${soundFontFile.name}); please select an uncompressed .sf2 SoundFont.")
            return false
        }
        val path = soundFontFile.absolutePath
        val targetRate = sampleRate
        val targetPolyphony = maxPolyphony
        val label = displayName?.takeIf { it.isNotBlank() } ?: soundFontFile.name

        if (path == loadedSfPath &&
            hasLoadedSoundFont() &&
            runCatching { RustBridge.nativeGetSampleRate() }.getOrDefault(targetRate) == targetRate &&
            runCatching { RustBridge.nativeGetMaxPolyphony() }.getOrDefault(targetPolyphony) == targetPolyphony
        ) {
            emitTelemetry()
            return true
        }

        isSoundFontLoading = true
        loadingSoundFontName = label
        emitTelemetry()

        return try {
            val ok = synchronized(sfSwapLock) {
                if (isReleased.get()) {
                    false
                } else {
                    withPausedAudioRender {
                        val loaded = runCatching {
                            RustBridge.nativeSetMaxPolyphony(targetPolyphony)
                            RustBridge.initAndroidRustEngine(path, targetRate)
                        }.getOrElse { e ->
                            Log.e(TAG, "Failed loading SoundFont '$path': ${e.message}")
                            false
                        }
                        if (loaded && runCatching { RustBridge.nativeGetRustInstrumentCount() }.getOrDefault(0) > 0) {
                            reapplyActivePlaybackParameters()
                            true
                        } else {
                            false
                        }
                    }
                }
            }

            if (ok) {
                loadedSfPath = path
                loadedSfDisplayName = soundFontFile.name
                prefs.edit().putString(KEY_ACTIVE_SF_PATH, path).apply()
                Log.i(TAG, "Loaded RustySynth SoundFont '$path' at ${targetRate}Hz (${targetPolyphony} voices)")
                true
            } else {
                false
            }
        } finally {
            isSoundFontLoading = false
            loadingSoundFontName = null
            emitTelemetry()
        }
    }

    fun hasLoadedSoundFont(): Boolean {
        return !loadedSfPath.isNullOrBlank() && runCatching {
            RustBridge.nativeGetRustInstrumentCount() > 0
        }.getOrDefault(false)
    }

    /**
     * Updates max polyphony (32 / 64 / 128 / 256 voices), persists it, and applies to native Rust synth.
     */
    fun setMaxPolyphony(voices: Int): Boolean {
        val valid = if (voices in RustAudioBufferProfile.SUPPORTED_POLYPHONY_OPTIONS) {
            voices
        } else {
            RustAudioBufferProfile.SUPPORTED_POLYPHONY_OPTIONS.minByOrNull { kotlin.math.abs(it - voices) } ?: 64
        }
        maxPolyphony = valid
        prefs.edit().putInt(KEY_MAX_POLYPHONY, valid).apply()

        val ok = synchronized(sfSwapLock) {
            withPausedAudioRender {
                val applied = runCatching { RustBridge.nativeSetMaxPolyphony(valid) }.getOrDefault(false)
                if (applied) {
                    reapplyActivePlaybackParameters()
                }
                applied
            }
        }
        emitTelemetry()
        return ok
    }

    /**
     * Updates the persisted AudioTrack buffer profile (`LOW_LATENCY`, `BALANCED`, `TV_BOX_SAFE`)
     * and rebuilds the `AudioTrack` cleanly if active.
     */
    fun setBufferProfile(profile: RustAudioBufferProfile): Boolean {
        if (bufferProfile == profile) {
            emitTelemetry()
            return true
        }
        bufferProfile = profile
        prefs.edit().putString(KEY_BUFFER_PROFILE, profile.id).apply()

        val ok = synchronized(sfSwapLock) {
            withPausedAudioRender {
                if (audioTrack != null) {
                    rebuildAudioTrackLocked()
                } else {
                    true
                }
            }
        }
        emitTelemetry()
        return ok
    }

    /**
     * Updates the persisted output sample rate (`44100 Hz` or `48000 Hz`), re-syncs the native synth,
     * and rebuilds the `AudioTrack` cleanly if active.
     */
    fun setSampleRate(newSampleRate: Int): Boolean {
        val validRate = if (newSampleRate == 48000) 48000 else 44100
        if (sampleRate == validRate) {
            emitTelemetry()
            return true
        }
        sampleRate = validRate
        prefs.edit().putInt(KEY_SAMPLE_RATE, validRate).apply()

        val ok = synchronized(sfSwapLock) {
            withPausedAudioRender {
                val sfPath = loadedSfPath.orEmpty()
                val nativeOk = runCatching {
                    RustBridge.nativeSetMaxPolyphony(maxPolyphony)
                    RustBridge.initAndroidRustEngine(sfPath, validRate)
                }.getOrDefault(false)
                if (nativeOk) {
                    reapplyActivePlaybackParameters()
                }
                if (audioTrack != null) {
                    rebuildAudioTrackLocked() && nativeOk
                } else {
                    nativeOk
                }
            }
        }
        emitTelemetry()
        return ok
    }

    private fun reapplyActivePlaybackParameters() {
        runCatching {
            RustBridge.nativeSetRustTranspose(lastTransposeSemitones)
            RustBridge.nativeSetRustTempoScale(lastTempoScale)
            RustBridge.nativeSetRustMelodyGuideMode(-1, lastMelodyGuideMode, lastCustomMelodyVolume)
            RustBridge.nativeSetMasterMusicVolume(lastMasterVolume)
            RustBridge.nativeSetRustMusicReverb(lastReverbLevel)
        }
    }

    /**
     * Loads raw MIDI bytes into the Rust sequencer and prepares the AudioTrack output stream.
     */
    fun loadMidiBytes(midiBytes: ByteArray): Boolean {
        if (midiBytes.size < 14) return false
        releaseStream()

        if (!hasLoadedSoundFont()) {
            initialize("")
        }

        val loaded = runCatching {
            RustBridge.nativeLoadRustMidiBytes(midiBytes)
        }.getOrElse { e ->
            Log.e(TAG, "nativeLoadRustMidiBytes failed: ${e.message}")
            false
        }

        if (!loaded) return false

        hasMidiLoaded = true
        isPlaybackComplete.set(false)
        reapplyActivePlaybackParameters()

        val ready = ensureAudioTrackAndThread()
        emitTelemetry()
        return ready
    }

    /**
     * Re-configures the AudioTrack (and auto sample rate if not manually overridden)
     * when Bluetooth / USB / Wired audio routes connect or disconnect.
     */
    fun handleAudioRouteChanged(route: AudioRouteInfo, device: AudioDeviceInfo?): Boolean {
        isBluetoothOutputActive = route.isBluetoothOutput
        preferredOutputDevice = device
        val hasExplicitRatePref = prefs.contains(KEY_SAMPLE_RATE)
        val targetRate = if (!hasExplicitRatePref && !isAndroid7OrTvDevice()) {
            route.recommendedSampleRateHz
        } else {
            sampleRate
        }
        return synchronized(sfSwapLock) {
            withPausedAudioRender {
                if (targetRate != sampleRate) {
                    sampleRate = targetRate
                    val sfPath = loadedSfPath.orEmpty()
                    val nativeOk = runCatching {
                        RustBridge.nativeSetMaxPolyphony(maxPolyphony)
                        RustBridge.initAndroidRustEngine(sfPath, targetRate)
                    }.getOrDefault(false)
                    if (nativeOk) {
                        reapplyActivePlaybackParameters()
                    }
                }
                if (audioTrack != null) {
                    rebuildAudioTrackLocked()
                } else {
                    true
                }
            }
        }.also {
            emitTelemetry()
            Log.i(
                TAG,
                "Updated RustAudioTrack for route '${route.deviceName ?: "default"}' bt=${route.isBluetoothOutput} sr=${sampleRate}Hz"
            )
        }
    }

    private fun createConfiguredAudioTrack(): AudioTrack? {
        val sr = sampleRate
        val profile = bufferProfile
        val btActive = isBluetoothOutputActive
        val effectiveMultiplier = if (btActive) maxOf(profile.multiplier, 2.0f) else profile.multiplier
        val chunkFrames = profile.chunkFrames
        val frameBytes = CHANNELS * 2
        val rawMinBytes = AudioTrack.getMinBufferSize(
            sr,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val safeMinBytes = if (rawMinBytes <= 0) {
            chunkFrames * frameBytes * 2
        } else {
            rawMinBytes.coerceAtLeast(chunkFrames * frameBytes)
        }
        val scaledBytes = (safeMinBytes * effectiveMultiplier).toInt()
        val alignedBytes = ((scaledBytes + frameBytes - 1) / frameBytes) * frameBytes
        val targetBufferBytes = maxOf(alignedBytes, chunkFrames * frameBytes * 2)

        val track = runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sr)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()

            val builder = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(targetBufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val perfMode = if (!btActive && profile == RustAudioBufferProfile.LOW_LATENCY) {
                    AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
                } else {
                    AudioTrack.PERFORMANCE_MODE_NONE
                }
                builder.setPerformanceMode(perfMode)
            }
            builder.build()
        }.getOrElse { e ->
            Log.e(TAG, "Failed to create AudioTrack: ${e.message}")
            return null
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            Log.e(TAG, "AudioTrack failed to initialize (state=${track.state})")
            return null
        }
        preferredOutputDevice?.let { dev ->
            runCatching { track.setPreferredDevice(dev) }
        }
        Log.i(TAG, "AudioTrack initialized: sr=${sr}Hz profile=${profile.name} bt=$btActive minBytes=$safeMinBytes bufferBytes=$targetBufferBytes")
        return track
    }

    private fun rebuildAudioTrackLocked(): Boolean {
        synchronized(streamLock) {
            audioTrack?.let { oldTrack ->
                runCatching {
                    oldTrack.pause()
                    oldTrack.flush()
                    oldTrack.stop()
                }
                runCatching { oldTrack.release() }
            }
            audioTrack = createConfiguredAudioTrack()
            return audioTrack != null
        }
    }

    private fun recoverAudioTrack(failedTrack: AudioTrack): Boolean {
        synchronized(streamLock) {
            if (audioTrack !== failedTrack) {
                return audioTrack != null
            }
            runCatching {
                failedTrack.pause()
                failedTrack.flush()
                failedTrack.stop()
            }
            runCatching { failedTrack.release() }
            val replacement = createConfiguredAudioTrack()
            audioTrack = replacement
            if (replacement != null && isStreamingActive.get()) {
                runCatching { replacement.play() }
            }
            return replacement != null
        }
    }

    private fun ensureAudioTrackAndThreadLocked(): Boolean {
        if (isReleased.get()) return false
        val existing = audioTrack
        if (existing == null || existing.state != AudioTrack.STATE_INITIALIZED) {
            if (existing != null) {
                runCatching {
                    existing.pause()
                    existing.flush()
                    existing.stop()
                }
                runCatching { existing.release() }
                audioTrack = null
            }
            audioTrack = createConfiguredAudioTrack() ?: return false
        }

        if (!isThreadAlive.get()) {
            isThreadAlive.set(true)
            val thread = Thread({ runAudioRenderLoop() }, "RustySynth-AudioTrack").apply {
                isDaemon = true
            }
            renderThread = thread
            thread.start()
        }
        return true
    }

    private fun ensureAudioTrackAndThread(): Boolean {
        synchronized(streamLock) {
            return ensureAudioTrackAndThreadLocked()
        }
    }

    private fun runAudioRenderLoop() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }

        // Reusable PCM buffer: zero per-frame allocations on the audio thread
        var pcmBuffer = ShortArray(bufferProfile.chunkFrames * CHANNELS)
        var consecutiveWriteIssues = 0

        while (isThreadAlive.get() && !isReleased.get() && !Thread.currentThread().isInterrupted) {
            if (!isStreamingActive.get()) {
                consecutiveWriteIssues = 0
                renderPauseLock.withLock {
                    while (isThreadAlive.get() && !isReleased.get() && !isStreamingActive.get()) {
                        try {
                            renderPauseCondition.await(50L, TimeUnit.MILLISECONDS)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            return
                        }
                    }
                }
                continue
            }

            val desiredSamples = bufferProfile.chunkFrames * CHANNELS
            if (pcmBuffer.size != desiredSamples) {
                pcmBuffer = ShortArray(desiredSamples)
            }

            inRenderIteration.set(true)
            try {
                if (!isStreamingActive.get() || !isThreadAlive.get() || isReleased.get()) {
                    continue
                }

                val track = synchronized(streamLock) {
                    val current = audioTrack
                    if (current == null || current.state != AudioTrack.STATE_INITIALIZED) {
                        if (ensureAudioTrackAndThreadLocked()) {
                            audioTrack?.also { created ->
                                if (isStreamingActive.get()) {
                                    runCatching { created.play() }
                                }
                            }
                        } else {
                            null
                        }
                    } else {
                        if (current.playState != AudioTrack.PLAYSTATE_PLAYING && isStreamingActive.get()) {
                            runCatching { current.play() }
                        }
                        current
                    }
                }

                if (track == null) {
                    isStreamingActive.set(false)
                    runCatching { RustBridge.nativePauseRustSequencer() }
                    continue
                }

                val framesRendered = runCatching {
                    RustBridge.renderAndroidAudioFrames(pcmBuffer)
                }.getOrDefault(0)

                if (framesRendered > 0 && isStreamingActive.get() && isThreadAlive.get() && !isReleased.get()) {
                    val samplesToWrite = (framesRendered * CHANNELS).coerceAtMost(pcmBuffer.size)
                    val written = runCatching {
                        track.write(pcmBuffer, 0, samplesToWrite, AudioTrack.WRITE_BLOCKING)
                    }.getOrDefault(AudioTrack.ERROR_INVALID_OPERATION)

                    if (!isStreamingActive.get() || !isThreadAlive.get() || isReleased.get()) {
                        consecutiveWriteIssues = 0
                        continue
                    }

                    if (written < 0) {
                        consecutiveWriteIssues++
                        Log.w(TAG, "AudioTrack write error: $written (attempt $consecutiveWriteIssues)")
                        val recovered = recoverAudioTrack(track)
                        if (recovered) {
                            consecutiveWriteIssues = 0
                        } else if (consecutiveWriteIssues >= 3) {
                            Log.e(TAG, "AudioTrack recovery failed after $consecutiveWriteIssues attempts; pausing playback")
                            isStreamingActive.set(false)
                            runCatching { RustBridge.nativePauseRustSequencer() }
                            consecutiveWriteIssues = 0
                        } else {
                            try {
                                Thread.sleep(25L)
                            } catch (_: InterruptedException) {
                                Thread.currentThread().interrupt()
                                return
                            }
                        }
                    } else if (written == 0) {
                        consecutiveWriteIssues++
                        if (consecutiveWriteIssues >= 15) {
                            Log.w(TAG, "AudioTrack write stalled (0 samples x $consecutiveWriteIssues); recreating AudioTrack")
                            val recovered = recoverAudioTrack(track)
                            if (!recovered) {
                                isStreamingActive.set(false)
                                runCatching { RustBridge.nativePauseRustSequencer() }
                            }
                            consecutiveWriteIssues = 0
                        } else {
                            try {
                                Thread.sleep(2L)
                            } catch (_: InterruptedException) {
                                Thread.currentThread().interrupt()
                                return
                            }
                        }
                    } else {
                        consecutiveWriteIssues = 0
                        var offset = written
                        while (offset < samplesToWrite && isStreamingActive.get() && isThreadAlive.get() && !isReleased.get()) {
                            val rem = runCatching {
                                track.write(pcmBuffer, offset, samplesToWrite - offset, AudioTrack.WRITE_BLOCKING)
                            }.getOrDefault(AudioTrack.ERROR_INVALID_OPERATION)
                            if (rem < 0) {
                                if (isStreamingActive.get() && isThreadAlive.get() && !isReleased.get()) {
                                    recoverAudioTrack(track)
                                }
                                break
                            } else if (rem == 0) {
                                try {
                                    Thread.sleep(5L)
                                } catch (_: InterruptedException) {
                                    Thread.currentThread().interrupt()
                                    return
                                }
                            } else {
                                offset += rem
                            }
                        }
                    }
                }
            } finally {
                inRenderIteration.set(false)
                renderIdleLock.withLock {
                    renderIdleCondition.signalAll()
                }
            }

            val stillPlaying = runCatching { RustBridge.nativeIsRustSequencerPlaying() }.getOrDefault(false)
            if (!stillPlaying && isStreamingActive.get()) {
                val dur = getDurationMs()
                val pos = getCurrentPositionMs()
                if (dur > 0L && pos >= dur - 200L) {
                    isPlaybackComplete.set(true)
                    isStreamingActive.set(false)
                    synchronized(streamLock) {
                        runCatching { audioTrack?.pause() }
                    }
                }
            }
        }
    }

    fun play(): Boolean {
        if (isReleased.get() || !hasMidiLoaded) return false
        if (!ensureAudioTrackAndThread()) return false

        isPlaybackComplete.set(false)
        val started = runCatching { RustBridge.nativePlayRustSequencer() }.getOrDefault(false)
        if (!started) return false

        synchronized(streamLock) {
            if (isReleased.get()) return false
            runCatching { audioTrack?.play() }
        }
        isStreamingActive.set(true)
        renderPauseLock.withLock {
            renderPauseCondition.signalAll()
        }
        return true
    }

    fun pause(): Boolean {
        isStreamingActive.set(false)
        renderPauseLock.withLock {
            renderPauseCondition.signalAll()
        }
        val paused = runCatching { RustBridge.nativePauseRustSequencer() }.getOrDefault(false)
        synchronized(streamLock) {
            runCatching { audioTrack?.pause() }
        }
        return paused
    }

    fun stop(): Boolean {
        isStreamingActive.set(false)
        isPlaybackComplete.set(false)
        renderPauseLock.withLock {
            renderPauseCondition.signalAll()
        }
        synchronized(streamLock) {
            runCatching {
                audioTrack?.pause()
                audioTrack?.flush()
            }
        }
        if (inRenderIteration.get()) {
            val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(100L)
            renderIdleLock.withLock {
                while (inRenderIteration.get()) {
                    val remaining = deadlineNs - System.nanoTime()
                    if (remaining <= 0L) break
                    try {
                        renderIdleCondition.await(remaining, TimeUnit.NANOSECONDS)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
            }
        }
        val stopped = runCatching {
            val stopOk = RustBridge.nativeStopRustAudioSequencer()
            RustBridge.nativeTriggerAudioPanic()
            stopOk
        }.getOrDefault(false)
        synchronized(streamLock) {
            runCatching {
                audioTrack?.pause()
                audioTrack?.flush()
            }
        }
        return stopped
    }

    fun seekTo(positionMs: Long): Boolean {
        val clamped = positionMs.coerceAtLeast(0L)
        isPlaybackComplete.set(false)
        val ok = runCatching {
            RustBridge.nativeTriggerAudioPanic()
            RustBridge.nativeSeekRustSequencerMs(clamped)
        }.getOrDefault(false)
        if (!isStreamingActive.get()) {
            synchronized(streamLock) {
                runCatching { audioTrack?.flush() }
            }
        }
        return ok
    }

    fun setKeyTranspose(semitones: Int): Boolean {
        val clamped = semitones.coerceIn(-6, 6)
        lastTransposeSemitones = clamped
        return runCatching { RustBridge.nativeSetRustTranspose(clamped) }.getOrDefault(false)
    }

    fun setTempoScale(scale: Float): Boolean {
        val clamped = scale.coerceIn(0.5f, 2.0f)
        lastTempoScale = clamped
        return runCatching { RustBridge.nativeSetRustTempoScale(clamped) }.getOrDefault(false)
    }

    fun setMelodyGuideMode(mode: Int, customVolume: Float = 0.35f, channelHint: Int = -1): Boolean {
        lastMelodyGuideMode = mode
        lastCustomMelodyVolume = customVolume
        return runCatching {
            RustBridge.nativeSetRustMelodyGuideMode(channelHint, mode, customVolume)
        }.getOrDefault(false)
    }

    fun setMasterVolume(volumeFraction: Float): Boolean {
        val clamped = volumeFraction.coerceIn(0f, 1.5f)
        lastMasterVolume = clamped
        return runCatching { RustBridge.nativeSetMasterMusicVolume(clamped) }.getOrDefault(false)
    }

    fun setReverbLevel(level: Float): Boolean {
        val clamped = level.coerceIn(0f, 1f)
        lastReverbLevel = clamped
        return runCatching { RustBridge.nativeSetRustMusicReverb(clamped) }.getOrDefault(false)
    }

    fun setVocalDuckingEnabled(enabled: Boolean): Boolean {
        return runCatching { RustBridge.nativeSetVocalDuckingEnabled(enabled) }.getOrDefault(false)
    }

    fun triggerAudioPanic(): Boolean {
        return runCatching { RustBridge.nativeTriggerAudioPanic() }.getOrDefault(false)
    }

    fun getDurationMs(): Long {
        return runCatching { RustBridge.nativeGetRustSequencerDurationMs() }.getOrDefault(0L)
    }

    fun getCurrentPositionMs(): Long {
        return runCatching { RustBridge.nativeGetRustSequencerPositionMs() }.getOrDefault(0L)
    }

    fun isPlaying(): Boolean {
        return isStreamingActive.get() && runCatching { RustBridge.nativeIsRustSequencerPlaying() }.getOrDefault(false)
    }

    fun isComplete(): Boolean {
        if (isPlaybackComplete.get()) return true
        val dur = getDurationMs()
        val pos = getCurrentPositionMs()
        val seqPlaying = runCatching { RustBridge.nativeIsRustSequencerPlaying() }.getOrDefault(false)
        return hasMidiLoaded && !isStreamingActive.get() && !seqPlaying && dur > 0L && pos >= dur - 200L
    }

    fun releaseStream() {
        isStreamingActive.set(false)
        isThreadAlive.set(false)
        hasMidiLoaded = false
        isPlaybackComplete.set(false)

        renderPauseLock.withLock {
            renderPauseCondition.signalAll()
        }

        synchronized(streamLock) {
            runCatching {
                audioTrack?.pause()
                audioTrack?.flush()
            }
        }

        val threadToJoin = renderThread
        renderThread = null
        if (threadToJoin != null && threadToJoin !== Thread.currentThread()) {
            threadToJoin.interrupt()
            runCatching { threadToJoin.join(300L) }
        }

        runCatching {
            RustBridge.nativeStopRustAudioSequencer()
            RustBridge.nativeTriggerAudioPanic()
        }

        synchronized(streamLock) {
            audioTrack?.let { track ->
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                }
                runCatching { track.release() }
            }
            audioTrack = null
        }
    }

    fun release() {
        isReleased.set(true)
        releaseStream()
    }
}
