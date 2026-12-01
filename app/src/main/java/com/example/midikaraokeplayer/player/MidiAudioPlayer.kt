package com.example.midikaraokeplayer.player

import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.midikaraokeplayer.model.MelodyGuideMode
import com.example.midikaraokeplayer.model.RustAudioBufferProfile
import com.example.midikaraokeplayer.model.RustAudioTelemetry
import com.example.midikaraokeplayer.model.SynthesizerEngineType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * State representing playback engine status.
 */
data class PlaybackState(
    val isPlaying: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isMuted: Boolean = false,
    val volume: Float = 1.0f,
    val currentPositionFormatted: String = "00:00",
    val durationFormatted: String = "00:00",
    val progress: Float = 0f,
    val error: String? = null
) {
    fun onEngineTrackingTick(currentMs: Long, isFadingOut: Boolean = false): PlaybackState {
        val safePosition = currentMs.coerceAtLeast(0L)
        val computedProgress = if (durationMs > 0) (safePosition.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        val formatted = if (safePosition / 1000L == currentPositionMs / 1000L && currentPositionFormatted.isNotEmpty()) {
            currentPositionFormatted
        } else {
            formatDurationTime(safePosition)
        }
        return copy(
            isPlaying = !isFadingOut,
            currentPositionMs = safePosition,
            currentPositionFormatted = formatted,
            progress = computedProgress
        )
    }

    fun onPlaybackCompleted(): PlaybackState {
        return copy(
            isPlaying = false,
            currentPositionMs = durationMs,
            currentPositionFormatted = formatDurationTime(durationMs),
            progress = 1f
        )
    }

    fun onPlaybackStopped(): PlaybackState {
        return copy(
            isPlaying = false,
            currentPositionMs = 0L,
            currentPositionFormatted = "00:00",
            progress = 0f
        )
    }

    companion object {
        fun formatDurationTime(millis: Long): String {
            val totalSeconds = millis.coerceAtLeast(0L) / 1000
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }
}

/**
 * Production-grade BASSMIDI Native Synthesizer Player Engine.
 *
 * Consolidated single audio engine architecture:
 * - High-definition BASSMIDI software synthesis for rich General MIDI arrangements
 * - Full system Audio Focus management (transient ducking, interruptions, call handling)
 * - Automatic pause on headphone / Bluetooth disconnection (`ACTION_AUDIO_BECOMING_NOISY`)
 * - Master gain headroom calibration to eliminate digital clipping
 * - High-precision 60 FPS position tracking for seamless karaoke lyrics
 * - Memory-safe resource disposal
 */
class MidiAudioPlayer(
    private val context: Context,
    private val coroutineScope: CoroutineScope
) {
    var synthEngineType: SynthesizerEngineType = SynthesizerEngineType.BASSMIDI_HD

    var soundFontManager: SoundFontManager? = null
        set(value) {
            field = value
            value?.onSoundFontChangedListener = {
                refreshSoundFonts()
            }
        }

    private val bassSynthesizer = BassMidiSynthesizer(context)
    private val audioRouteMonitor = AndroidAudioRouteMonitor(context)
    private val soundFontLoadMutex = Mutex()
    private val playerLock = Any()
    private val playbackSessionId = AtomicLong(0L)
    private val bassTempFileGen = AtomicLong(0L)

    @Volatile
    private var lastBassTempFile: File? = null

    val rustTelemetry: StateFlow<RustAudioTelemetry> = MutableStateFlow(
        RustAudioTelemetry(
            activeSoundFontName = "BASSMIDI SoundFont",
            activeSoundFontPath = "",
            sampleRateHz = 44100,
            maxPolyphony = 128,
            bufferProfile = RustAudioBufferProfile.BALANCED,
            isSoundFontLoading = false,
            loadingSoundFontName = null
        )
    ).asStateFlow()

    val audioRouteInfo: StateFlow<AudioRouteInfo> = audioRouteMonitor.routeInfo

    init {
        audioRouteMonitor.start { route ->
            coroutineScope.launch(Dispatchers.IO) {
                handleAudioRouteChanged(route)
            }
        }
    }

    private fun handleAudioRouteChanged(route: AudioRouteInfo) {
        bassSynthesizer.handleAudioRouteChanged(route)
    }

    private var progressTrackingJob: Job? = null

    @Volatile
    private var currentUri: Uri? = null

    /**
     * Dedicated BASSMIDI Output Gain Multiplier (0.5f to 2.5f).
     * 1.0f = Standard, 1.5f = +3.5 dB, 2.0f = Maximum Loudness (+6 dB).
     */
    var bassMidiGainMultiplier: Float = 1.45f
        set(value) {
            field = value.coerceIn(0.5f, 2.5f)
            applyVolume()
        }

    var midiReverbLevel: Float = 0.35f
        set(value) {
            field = value.coerceIn(0.0f, 1.0f)
            applyReverbEffect()
        }

    fun applyReverbEffect() {
        synchronized(playerLock) {
            bassSynthesizer.setReverbLevel(midiReverbLevel)
        }
    }

    /**
     * Preloads / refreshes SoundFonts synchronously.
     */
    fun refreshSoundFontsSync(): Boolean {
        val sfMgr = soundFontManager ?: SoundFontManager(context).also { soundFontManager = it }
        val activeSf = sfMgr.getActiveSoundFont()
        val primaryFile = sfMgr.getSoundFontFile(activeSf)
        return bassSynthesizer.loadSoundFonts(primaryFile)
    }

    /**
     * Dynamically refreshes the mounted General MIDI SoundFont bank
     * on BASSMIDI off the UI thread (`Dispatchers.IO`) without freezing playback.
     */
    fun refreshSoundFonts(onComplete: ((Boolean, String) -> Unit)? = null) {
        val sfMgr = soundFontManager ?: SoundFontManager(context).also { soundFontManager = it }
        val activeSf = sfMgr.getActiveSoundFont()
        coroutineScope.launch(Dispatchers.IO) {
            val ok = soundFontLoadMutex.withLock {
                val primaryFile = sfMgr.getSoundFontFile(activeSf)
                bassSynthesizer.loadSoundFonts(primaryFile)
            }
            if (onComplete != null) {
                withContext(Dispatchers.Main) {
                    onComplete(ok, activeSf.name)
                }
            }
        }
    }

    fun switchSynthesizerEngine(newEngine: SynthesizerEngineType, currentSpeedMultiplier: Float = 1.0f) {
        synthEngineType = SynthesizerEngineType.BASSMIDI_HD
    }

    fun isUsingRustAudioEngine(): Boolean = false

    fun setKeyTranspose(semitones: Int) {}

    fun setMelodyGuideMode(mode: MelodyGuideMode, customVolume: Float) {}

    fun triggerAudioPanic(): Boolean = false

    fun setRustMaxPolyphony(voices: Int) {}

    fun setRustBufferProfile(profile: RustAudioBufferProfile) {}

    fun setRustSampleRate(sampleRateHz: Int) {}

    var secondarySoundFont: com.example.midikaraokeplayer.model.SoundFontInfo? = null

    // Smooth Musical Fade Controller
    private var fadeJob: Job? = null
    @Volatile
    private var isFadingOut: Boolean = false
    private var fadeMultiplier: Float = 1.0f

    fun isEngineActivelyPlaying(): Boolean = synchronized(playerLock) {
        runCatching { bassSynthesizer.isPlaying() }.getOrDefault(false)
    }

    var songNormalizationGain: Float = 1.0f
        set(value) {
            field = value.coerceIn(0.5f, 1.5f)
            applyVolume()
        }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var resumeOnFocusGain = false
    private var isDucked = false
    private var isBecomingNoisyRegistered = false

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _positionMsFlow = MutableStateFlow(0L)
    val positionMsFlow: StateFlow<Long> = _positionMsFlow.asStateFlow()

    var onCompletionListener: (() -> Unit)? = null

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                pause()
                abandonAudioFocus()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_state.value.isPlaying && !_state.value.isMuted) {
                    isDucked = true
                    applyVolume(ducked = true)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (_state.value.isPlaying && !_state.value.isMuted) {
                    isDucked = true
                    applyVolume(ducked = true)
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (isDucked) {
                    isDucked = false
                    applyVolume(ducked = false)
                }
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    play()
                }
            }
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pause()
            }
        }
    }

    private fun resolveMidiFileForBass(uri: Uri): File? {
        val scheme = uri.scheme
        if (scheme == ContentResolver.SCHEME_FILE || scheme == null || scheme.isEmpty()) {
            val candidatePaths = listOfNotNull(
                uri.path,
                uri.path?.let { Uri.decode(it) },
                uri.encodedPath,
                uri.toString().removePrefix("file://")
            ).distinct()

            for (p in candidatePaths) {
                val file = File(p)
                if (file.exists() && file.canRead() && file.length() >= 14L) {
                    return file
                }
            }
        }

        val gen = bassTempFileGen.incrementAndGet()
        val tempMidiFile = File(context.cacheDir, "temp_bass_playback_$gen.mid")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempMidiFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (tempMidiFile.exists() && tempMidiFile.length() >= 14L) {
                tempMidiFile
            } else {
                runCatching { tempMidiFile.delete() }
                null
            }
        }.getOrElse {
            runCatching { tempMidiFile.delete() }
            null
        }
    }

    private val loadIoLock = Any()

    fun loadMidi(uri: Uri, autoPlay: Boolean = false): Result<Unit> {
        if (uri == Uri.EMPTY || uri.toString().isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid empty MIDI URI"))
        }

        if (!bassSynthesizer.hasLoadedSoundFonts()) {
            refreshSoundFontsSync()
        }

        val preResolvedBassFile = synchronized(loadIoLock) {
            runCatching { resolveMidiFileForBass(uri) }.getOrNull()
        }

        return synchronized(playerLock) {
            runCatching {
                playbackSessionId.incrementAndGet()
                releasePlaybackLocked(keepSoundFonts = true)
                val oldTemp = lastBassTempFile
                if (preResolvedBassFile != null && preResolvedBassFile.name.startsWith("temp_bass_playback_")) {
                    lastBassTempFile = preResolvedBassFile
                    if (oldTemp != null && oldTemp.absolutePath != preResolvedBassFile.absolutePath) {
                        runCatching { oldTemp.delete() }
                    }
                } else if (oldTemp != null) {
                    lastBassTempFile = null
                    runCatching { oldTemp.delete() }
                }
                currentUri = uri

                fadeJob?.cancel()
                fadeJob = null
                isFadingOut = false
                fadeMultiplier = 1.0f

                val bassFile = preResolvedBassFile ?: resolveMidiFileForBass(uri)
                    ?: throw IllegalStateException("Could not open MIDI file source")

                if (!bassSynthesizer.loadMidi(bassFile)) {
                    throw IllegalStateException("BASSMIDI failed to load MIDI stream")
                }

                bassSynthesizer.setReverbLevel(midiReverbLevel)
                val duration = bassSynthesizer.getDurationMs()
                _positionMsFlow.value = 0L
                _state.update { current ->
                    PlaybackState(
                        isPlaying = false,
                        currentPositionMs = 0L,
                        durationMs = duration,
                        isMuted = current.isMuted,
                        volume = current.volume,
                        currentPositionFormatted = "00:00",
                        durationFormatted = formatTime(duration),
                        progress = 0f,
                        error = null
                    )
                }
                applyVolumeLocked()
                if (autoPlay) {
                    playLocked()
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        isPlaying = false,
                        error = error.localizedMessage ?: "Failed to initialize BASSMIDI playback."
                    )
                }
            }
        }
    }

    fun play() {
        synchronized(playerLock) {
            playLocked()
        }
    }

    private fun playLocked() {
        fadeJob?.cancel()
        fadeJob = null
        isFadingOut = false
        fadeMultiplier = 1.0f
        applyVolumeLocked()

        if (!bassSynthesizer.isPlaying()) {
            val focusGranted = requestAudioFocus()
            if (!focusGranted) {
                _state.update { it.copy(error = "Could not obtain audio playback focus.") }
                return
            }
            try {
                registerBecomingNoisyReceiver()
                val started = bassSynthesizer.play()
                val nowPlaying = started || bassSynthesizer.isPlaying()
                _state.update {
                    it.copy(
                        isPlaying = nowPlaying,
                        error = if (nowPlaying) null else "Could not start BASSMIDI playback."
                    )
                }
                if (nowPlaying) {
                    startTracking()
                }
            } catch (e: Exception) {
                unregisterBecomingNoisyReceiver()
                abandonAudioFocus()
                _state.update { it.copy(isPlaying = false, error = "Could not start playback: ${e.localizedMessage}") }
            }
        } else {
            _state.update { it.copy(isPlaying = true, error = null) }
            if (progressTrackingJob?.isActive != true) {
                startTracking()
            }
        }
    }

    fun pause() {
        synchronized(playerLock) {
            fadeJob?.cancel()
            fadeJob = null
            isFadingOut = false
            fadeMultiplier = 1.0f
            applyVolumeLocked()

            try {
                bassSynthesizer.pause()
            } catch (_: Exception) {
            } finally {
                stopTracking()
                unregisterBecomingNoisyReceiver()
                _state.update { it.copy(isPlaying = false) }
            }
        }
    }

    fun playWithFadeIn(durationMs: Long = 300L) {
        val wasFadingOut = isFadingOut
        fadeJob?.cancel()
        fadeJob = null
        isFadingOut = false
        val currentlyPlaying = isEngineActivelyPlaying()
        if (!currentlyPlaying || wasFadingOut) {
            val initialFade = if (wasFadingOut) fadeMultiplier.coerceIn(0f, 1f) else 0.0f
            play()
            fadeMultiplier = initialFade
            applyVolume()
            fadeJob = coroutineScope.launch(Dispatchers.Main) {
                val startTime = System.currentTimeMillis()
                val stepMs = 16L
                while (isActive) {
                    val elapsed = System.currentTimeMillis() - startTime
                    val progress = (elapsed.toFloat() / durationMs.coerceAtLeast(50L)).coerceIn(0f, 1f)
                    fadeMultiplier = (initialFade + (1f - initialFade) * progress).coerceIn(0f, 1f)
                    applyVolume()
                    if (progress >= 1f) break
                    delay(stepMs)
                }
                fadeMultiplier = 1.0f
                applyVolume()
            }
        } else {
            play()
        }
    }

    fun pauseWithFadeOut(durationMs: Long = 300L, onComplete: (() -> Unit)? = null) {
        val currentlyPlaying = isEngineActivelyPlaying()
        if (!currentlyPlaying || !_state.value.isPlaying || isFadingOut) {
            pause()
            onComplete?.invoke()
            return
        }

        fadeJob?.cancel()
        isFadingOut = true
        _state.update { it.copy(isPlaying = false) }
        fadeJob = coroutineScope.launch(Dispatchers.Main) {
            val startMultiplier = fadeMultiplier
            val startTime = System.currentTimeMillis()
            val stepMs = 16L
            while (isActive) {
                val elapsed = System.currentTimeMillis() - startTime
                val progress = (elapsed.toFloat() / durationMs.coerceAtLeast(50L)).coerceIn(0f, 1f)
                fadeMultiplier = (startMultiplier * (1f - progress)).coerceIn(0f, 1f)
                applyVolume()
                if (progress >= 1f) break
                delay(stepMs)
            }
            pause()
            fadeMultiplier = 1.0f
            applyVolume()
            onComplete?.invoke()
        }
    }

    fun togglePlayPause() {
        val activelyPlaying = (isEngineActivelyPlaying() || _state.value.isPlaying) && !isFadingOut
        if (activelyPlaying) {
            pauseWithFadeOut()
        } else {
            playWithFadeIn()
        }
    }

    fun stop() {
        synchronized(playerLock) {
            playbackSessionId.incrementAndGet()

            fadeJob?.cancel()
            fadeJob = null
            isFadingOut = false
            fadeMultiplier = 1.0f

            stopTracking()
            unregisterBecomingNoisyReceiver()
            abandonAudioFocus()

            try {
                bassSynthesizer.stop()
                _positionMsFlow.value = 0L
                _state.update { it.onPlaybackStopped() }
                applyVolumeLocked()
            } catch (_: Exception) {
                _state.update { it.copy(isPlaying = false) }
            }
        }
    }

    fun fadeOutAndStop(durationMs: Long = 600L, onComplete: (() -> Unit)? = null) {
        val currentlyPlaying = isEngineActivelyPlaying()
        if (!currentlyPlaying || !_state.value.isPlaying) {
            fadeJob?.cancel()
            fadeJob = null
            isFadingOut = false
            fadeMultiplier = 1.0f
            stop()
            onComplete?.invoke()
            return
        }

        if (fadeJob?.isActive == true) {
            fadeJob?.cancel()
            fadeJob = null
            isFadingOut = false
            fadeMultiplier = 1.0f
            stop()
            onComplete?.invoke()
            return
        }

        isFadingOut = true
        _state.update { it.copy(isPlaying = false) }
        fadeJob = coroutineScope.launch(Dispatchers.Main) {
            val startMultiplier = fadeMultiplier
            val startTime = System.currentTimeMillis()
            val stepMs = 20L
            while (isActive) {
                val elapsed = System.currentTimeMillis() - startTime
                val progress = (elapsed.toFloat() / durationMs.coerceAtLeast(100L)).coerceIn(0f, 1f)
                fadeMultiplier = (startMultiplier * (1f - progress)).coerceIn(0f, 1f)
                applyVolume()
                if (progress >= 1f) break
                delay(stepMs)
            }
            isFadingOut = false
            fadeMultiplier = 1.0f
            stop()
            onComplete?.invoke()
        }
    }

    fun seekTo(progressFraction: Float) {
        synchronized(playerLock) {
            val duration = _state.value.durationMs
            if (duration > 0) {
                val targetMs = (progressFraction.coerceIn(0f, 1f) * duration).toLong()
                try {
                    bassSynthesizer.seekTo(targetMs)
                    _positionMsFlow.value = targetMs
                    _state.update {
                        it.copy(
                            currentPositionMs = targetMs,
                            currentPositionFormatted = formatTime(targetMs),
                            progress = progressFraction
                        )
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun toggleMute() {
        _state.update { it.copy(isMuted = !it.isMuted) }
        applyVolume()
    }

    fun setVolume(volumeFraction: Float) {
        val targetVolume = volumeFraction.coerceIn(0f, 1f)
        _state.update { it.copy(volume = targetVolume) }
        applyVolume()
    }

    fun setPlaybackSpeed(speedMultiplier: Float) {
        val clamped = speedMultiplier.coerceIn(0.5f, 2.0f)
        synchronized(playerLock) {
            try {
                bassSynthesizer.setSpeed(clamped)
            } catch (_: Exception) {
            }
        }
    }

    private fun releasePlaybackLocked(keepSoundFonts: Boolean = true) {
        stopTracking()
        unregisterBecomingNoisyReceiver()
        abandonAudioFocus()
        fadeJob?.cancel()
        fadeJob = null
        isFadingOut = false
        fadeMultiplier = 1.0f
        _state.update { it.copy(isPlaying = false) }
        try {
            if (keepSoundFonts) {
                bassSynthesizer.releaseStream()
            } else {
                bassSynthesizer.release()
            }
        } catch (_: Throwable) {
        }
    }

    fun releasePlayback(keepSoundFonts: Boolean = true) {
        synchronized(playerLock) {
            playbackSessionId.incrementAndGet()
            releasePlaybackLocked(keepSoundFonts)
        }
    }

    fun release() {
        audioRouteMonitor.stop()
        releasePlayback(keepSoundFonts = false)
        lastBassTempFile?.let { runCatching { it.delete() } }
        lastBassTempFile = null
    }

    var isVocalDuckingEnabled: Boolean = true
    var isVocalDucked: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                applyVolume()
            }
        }

    private fun applyVolume(ducked: Boolean = isDucked) {
        synchronized(playerLock) {
            applyVolumeLocked(ducked)
        }
    }

    private fun applyVolumeLocked(ducked: Boolean = isDucked) {
        val masterGain = 0.85f
        val audioFocusDuck = if (ducked) 0.25f else 1.0f
        val vocalDuckMultiplier = if (isVocalDuckingEnabled && isVocalDucked) 0.88f else 1.0f
        val baseVol = if (_state.value.isMuted) {
            0f
        } else {
            (_state.value.volume * masterGain * audioFocusDuck * vocalDuckMultiplier * songNormalizationGain * fadeMultiplier).coerceAtLeast(0f)
        }
        try {
            val bassVol = (baseVol * bassMidiGainMultiplier).coerceIn(0f, 2.5f)
            bassSynthesizer.setVolume(bassVol)
        } catch (_: Exception) {
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()
            audioFocusRequest = request
            am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(audioFocusChangeListener)
        }
    }

    private fun registerBecomingNoisyReceiver() {
        if (!isBecomingNoisyRegistered) {
            try {
                val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                androidx.core.content.ContextCompat.registerReceiver(
                    context,
                    becomingNoisyReceiver,
                    filter,
                    androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
                )
                isBecomingNoisyRegistered = true
            } catch (_: Exception) {
            }
        }
    }

    private fun unregisterBecomingNoisyReceiver() {
        if (isBecomingNoisyRegistered) {
            try {
                context.unregisterReceiver(becomingNoisyReceiver)
            } catch (_: Exception) {
            } finally {
                isBecomingNoisyRegistered = false
            }
        }
    }

    private fun startTracking() {
        stopTracking()
        progressTrackingJob = coroutineScope.launch(Dispatchers.Main) {
            while (isActive) {
                var completed = false
                synchronized(playerLock) {
                    try {
                        if (bassSynthesizer.isPlaying()) {
                            val currentMs = bassSynthesizer.getCurrentPositionMs().coerceAtLeast(0L)
                            _positionMsFlow.value = currentMs
                            val curState = _state.value
                            if (curState.currentPositionMs != currentMs || curState.isPlaying != !isFadingOut) {
                                _state.update { it.onEngineTrackingTick(currentMs, isFadingOut) }
                            }
                        } else if (bassSynthesizer.isComplete()) {
                            stopTracking()
                            unregisterBecomingNoisyReceiver()
                            abandonAudioFocus()
                            _positionMsFlow.value = _state.value.durationMs
                            _state.update { it.onPlaybackCompleted() }
                            completed = true
                        } else if (!isFadingOut && _state.value.isPlaying) {
                            _state.update { it.copy(isPlaying = false) }
                        }
                    } catch (_: Exception) {
                    }
                }
                if (completed) {
                    onCompletionListener?.invoke()
                    break
                }
                delay(16)
            }
        }
    }

    private fun stopTracking() {
        progressTrackingJob?.cancel()
        progressTrackingJob = null
    }

    private fun formatTime(millis: Long): String {
        val totalSeconds = millis / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}
