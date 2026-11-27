package com.example.midikaraokeplayer.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import android.util.Log
import com.example.midikaraokeplayer.RustBridge
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Android Rust Audio Port (Phase 1):
 * Drives `rust_core`'s `rustysynth` SoundFont synthesizer and MIDI sequencer via JNI,
 * streaming interleaved 16-bit stereo PCM frames into a low-latency [AudioTrack] on
 * a dedicated `THREAD_PRIORITY_URGENT_AUDIO` thread with zero per-frame allocations.
 */
class RustAndroidMidiEngine(private val context: Context) {

    companion object {
        private const val TAG = "RustAndroidMidiEngine"
        private const val CHUNK_FRAMES = 512
        private const val CHANNELS = 2
    }

    private val streamLock = Any()
    private val renderPauseLock = ReentrantLock()
    private val renderPauseCondition = renderPauseLock.newCondition()
    private val isThreadAlive = AtomicBoolean(false)
    private val isStreamingActive = AtomicBoolean(false)
    private val isPlaybackComplete = AtomicBoolean(false)

    private var audioTrack: AudioTrack? = null
    private var renderThread: Thread? = null

    @Volatile
    var sampleRate: Int = resolvePreferredSampleRate()
        private set

    @Volatile
    private var loadedSfPath: String? = null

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

    private fun resolvePreferredSampleRate(): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val nativeRate = runCatching {
            am?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
        }.getOrNull()
        return if (nativeRate == 48000) 48000 else 44100
    }

    /**
     * Initializes the native Rust synthesizer at 44100 Hz or 48000 Hz,
     * optionally mounting a SoundFont (.sf2/.sf3) file path.
     */
    fun initialize(soundFontPath: String = ""): Boolean {
        val targetRate = resolvePreferredSampleRate()
        sampleRate = targetRate
        val ok = runCatching {
            RustBridge.initAndroidRustEngine(soundFontPath, targetRate)
        }.getOrElse { e ->
            Log.e(TAG, "initAndroidRustEngine failed: ${e.message}")
            false
        }
        if (ok && soundFontPath.isNotBlank()) {
            loadedSfPath = soundFontPath
        }
        return ok
    }

    /**
     * Loads a SoundFont (.sf2 / .sf3) file into the Rust synthesizer.
     * Avoids redundant reloads if the same valid SoundFont is already mounted.
     */
    fun loadSoundFont(soundFontFile: File?): Boolean {
        if (soundFontFile == null || !soundFontFile.exists() || soundFontFile.length() < 100L) {
            Log.w(TAG, "Invalid SoundFont file for RustySynth: ${soundFontFile?.absolutePath}")
            return false
        }
        val path = soundFontFile.absolutePath
        val targetRate = resolvePreferredSampleRate()
        sampleRate = targetRate

        if (path == loadedSfPath && hasLoadedSoundFont() && runCatching { RustBridge.nativeGetSampleRate() }.getOrDefault(targetRate) == targetRate) {
            return true
        }

        val ok = runCatching {
            RustBridge.initAndroidRustEngine(path, targetRate)
        }.getOrElse { e ->
            Log.e(TAG, "Failed loading SoundFont '$path': ${e.message}")
            false
        }

        if (ok && runCatching { RustBridge.nativeGetRustInstrumentCount() }.getOrDefault(0) > 0) {
            loadedSfPath = path
            Log.i(TAG, "Loaded RustySynth SoundFont '$path' at ${targetRate}Hz")
            return true
        }
        return false
    }

    fun hasLoadedSoundFont(): Boolean {
        return !loadedSfPath.isNullOrBlank() && runCatching {
            RustBridge.nativeGetRustInstrumentCount() > 0
        }.getOrDefault(false)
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

        // Apply active playback parameters immediately after loading
        runCatching {
            RustBridge.nativeSetRustTranspose(lastTransposeSemitones)
            RustBridge.nativeSetRustTempoScale(lastTempoScale)
            RustBridge.nativeSetRustMelodyGuideMode(-1, lastMelodyGuideMode, lastCustomMelodyVolume)
            RustBridge.nativeSetMasterMusicVolume(lastMasterVolume)
            RustBridge.nativeSetRustMusicReverb(lastReverbLevel)
        }

        return ensureAudioTrackAndThread()
    }

    fun loadMidiFile(file: File): Boolean {
        if (!file.exists() || !file.canRead() || file.length() < 14L) return false
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return false
        return loadMidiBytes(bytes)
    }

    private fun ensureAudioTrackAndThread(): Boolean {
        synchronized(streamLock) {
            if (audioTrack == null) {
                val sr = sampleRate
                val minBytes = AudioTrack.getMinBufferSize(
                    sr,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(CHUNK_FRAMES * CHANNELS * 2)
                val targetBufferBytes = maxOf(minBytes, CHUNK_FRAMES * CHANNELS * 2 * 4)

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
                        builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    }
                    builder.build()
                }.getOrElse { e ->
                    Log.e(TAG, "Failed to create AudioTrack: ${e.message}")
                    return false
                }

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    runCatching { track.release() }
                    Log.e(TAG, "AudioTrack failed to initialize (state=${track.state})")
                    return false
                }
                audioTrack = track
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
    }

    private fun runAudioRenderLoop() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }

        // Reusable PCM buffer: zero per-frame allocations on the audio thread
        val pcmBuffer = ShortArray(CHUNK_FRAMES * CHANNELS)

        while (isThreadAlive.get() && !Thread.currentThread().isInterrupted) {
            if (!isStreamingActive.get()) {
                renderPauseLock.withLock {
                    while (isThreadAlive.get() && !isStreamingActive.get()) {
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

            val track = audioTrack ?: continue
            val framesRendered = runCatching {
                RustBridge.renderAndroidAudioFrames(pcmBuffer)
            }.getOrDefault(0)

            if (framesRendered > 0) {
                val samplesToWrite = (framesRendered * CHANNELS).coerceAtMost(pcmBuffer.size)
                val written = runCatching {
                    track.write(pcmBuffer, 0, samplesToWrite, AudioTrack.WRITE_BLOCKING)
                }.getOrDefault(-1)

                if (written < 0) {
                    Log.w(TAG, "AudioTrack write error: $written")
                    isStreamingActive.set(false)
                }
            }

            val stillPlaying = runCatching { RustBridge.nativeIsRustSequencerPlaying() }.getOrDefault(false)
            if (!stillPlaying && isStreamingActive.get()) {
                val dur = getDurationMs()
                val pos = getCurrentPositionMs()
                if (dur > 0L && pos >= dur - 200L) {
                    isPlaybackComplete.set(true)
                    isStreamingActive.set(false)
                    runCatching { track.pause() }
                }
            }
        }
    }

    fun play(): Boolean {
        if (!hasMidiLoaded) return false
        if (!ensureAudioTrackAndThread()) return false

        isPlaybackComplete.set(false)
        val started = runCatching { RustBridge.nativePlayRustSequencer() }.getOrDefault(false)
        if (!started) return false

        synchronized(streamLock) {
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
        val paused = runCatching { RustBridge.nativePauseRustSequencer() }.getOrDefault(false)
        synchronized(streamLock) {
            runCatching { audioTrack?.pause() }
        }
        renderPauseLock.withLock {
            renderPauseCondition.signalAll()
        }
        return paused
    }

    fun stop(): Boolean {
        isStreamingActive.set(false)
        isPlaybackComplete.set(false)
        val stopped = runCatching {
            RustBridge.nativeStopRustAudioSequencer()
            RustBridge.nativeTriggerAudioPanic()
        }.getOrDefault(false)
        synchronized(streamLock) {
            runCatching {
                audioTrack?.pause()
                audioTrack?.flush()
            }
        }
        renderPauseLock.withLock {
            renderPauseCondition.signalAll()
        }
        return stopped
    }

    fun seekTo(positionMs: Long): Boolean {
        val clamped = positionMs.coerceAtLeast(0L)
        isPlaybackComplete.set(false)
        val ok = runCatching { RustBridge.nativeSeekRustSequencerMs(clamped) }.getOrDefault(false)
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

    fun updateMicActivityLevel(rms: Float): Boolean {
        return runCatching { RustBridge.nativeUpdateMicActivityLevel(rms) }.getOrDefault(false)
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
        releaseStream()
        loadedSfPath = null
    }
}
