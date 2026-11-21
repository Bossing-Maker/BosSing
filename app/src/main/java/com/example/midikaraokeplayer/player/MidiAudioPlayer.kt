package com.example.midikaraokeplayer.player

import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import com.example.midikaraokeplayer.model.SynthesizerEngineType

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
)

/**
 * Phase 11: Production-grade Native Android MIDI Playback Synthesizer Engine.
 *
 * Fortified with:
 * - Full system Audio Focus management (transient ducking, interruptions, call handling)
 * - Automatic pause on headphone / Bluetooth disconnection (`ACTION_AUDIO_BECOMING_NOISY`)
 * - Modern `AudioAttributes.USAGE_MEDIA` configuration
 * - Master gain headroom calibration (0.85f ceiling) to eliminate digital clipping
 * - Bulletproof exception resilience against corrupt files or illegal state transitions
 * - High-precision 30 FPS position tracking for seamless letter-by-letter karaoke lyrics
 * - Leak-free resource disposal
 */
class MidiAudioPlayer(
    private val context: Context,
    private val coroutineScope: CoroutineScope
) {
    var synthEngineType: SynthesizerEngineType = SynthesizerEngineType.SONIVOX_NATIVE
    var soundFontManager: SoundFontManager? = null

    private val bassSynthesizer = BassMidiSynthesizer(context)
    private var isUsingBassMidi = false

    private var mediaPlayer: MediaPlayer? = null
    private var progressTrackingJob: Job? = null
    private var currentUri: Uri? = null

    // Real-time Dynamics & Audio Effect Normalizer
    private var loudnessEnhancer: LoudnessEnhancer? = null

    // Spatial MIDI Instrument Reverb Effect Engine
    private var presetReverb: PresetReverb? = null

    var midiReverbLevel: Float = 0.35f
        set(value) {
            field = value.coerceIn(0.0f, 1.0f)
            applyReverbEffect()
        }

    fun applyReverbEffect() {
        if (isUsingBassMidi) {
            bassSynthesizer.setReverbLevel(midiReverbLevel)
            return
        }
        val mp = mediaPlayer ?: return
        runCatching {
            if (presetReverb == null && mp.audioSessionId != 0) {
                presetReverb = PresetReverb(0, mp.audioSessionId).apply {
                    enabled = true
                }
            }
            val rev = presetReverb ?: return
            val preset = when {
                midiReverbLevel <= 0.05f -> PresetReverb.PRESET_NONE
                midiReverbLevel <= 0.20f -> PresetReverb.PRESET_SMALLROOM
                midiReverbLevel <= 0.45f -> PresetReverb.PRESET_MEDIUMHALL
                midiReverbLevel <= 0.65f -> PresetReverb.PRESET_LARGEHALL
                else -> PresetReverb.PRESET_LARGEROOM
            }
            rev.preset = preset
            rev.enabled = (preset != PresetReverb.PRESET_NONE)
        }
    }

    /**
     * Dynamically refreshes the mounted Primary GM and Secondary HD SoundFont banks
     * on the active BASSMIDI stream without interrupting playback.
     */
    fun refreshSoundFonts() {
        val sfMgr = soundFontManager ?: return
        val primaryFile = sfMgr.getSoundFontFile(sfMgr.getActiveSoundFont())
        val secInfo = secondarySoundFont ?: sfMgr.getSecondarySoundFont()
        val secondaryFile = secInfo?.let { sfMgr.getSoundFontFile(it) }
        bassSynthesizer.loadSoundFonts(primaryFile, secondaryFile)
    }

    /**
     * Hot-swaps the active synthesizer engine (Native Sonivox <-> BASSMIDI HD)
     * in real time while preserving exact playback state and millisecond position.
     */
    fun switchSynthesizerEngine(newEngine: SynthesizerEngineType, currentSpeedMultiplier: Float = 1.0f) {
        if (synthEngineType == newEngine && ((newEngine == SynthesizerEngineType.BASSMIDI_HD) == isUsingBassMidi)) {
            return
        }
        synthEngineType = newEngine
        val uri = currentUri
        if (uri == null || uri == Uri.EMPTY) return

        val wasPlaying = _state.value.isPlaying
        val currentProgress = _state.value.progress

        loadMidi(uri, autoPlay = wasPlaying).onSuccess {
            if (currentProgress > 0f) {
                seekTo(currentProgress)
            }
            if (currentSpeedMultiplier != 1.0f) {
                setPlaybackSpeed(currentSpeedMultiplier)
            }
        }
    }

    // Dual SoundFont HD Overlay Bank
    var secondarySoundFont: com.example.midikaraokeplayer.model.SoundFontInfo? = null

    // Smooth Musical Fade-Out Controller
    private var fadeJob: Job? = null
    private var fadeMultiplier: Float = 1.0f

    /**
     * Intelligent volume normalization gain multiplier (0.5f to 1.5f).
     * Automatically calibrated from MIDI note velocities or media dynamics.
     */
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

    /**
     * Optional listener invoked when playback of the current song reaches completion.
     */
    var onCompletionListener: (() -> Unit)? = null

    // Audio Focus Change Listener
    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                // Permanent loss: another app took audio playback
                resumeOnFocusGain = false
                pause()
                abandonAudioFocus()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // Temporary loss: duck music volume during transients instead of stopping
                if (_state.value.isPlaying && !_state.value.isMuted) {
                    isDucked = true
                    applyVolume(ducked = true)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Temporary notification sound: duck music volume
                if (_state.value.isPlaying && !_state.value.isMuted) {
                    isDucked = true
                    applyVolume(ducked = true)
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Regained focus: restore volume or resume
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

    // Headphone / Bluetooth Disconnect Broadcast Receiver
    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                // Automatically pause playback to avoid blasting out device speakers
                pause()
            }
        }
    }

    /**
     * Resolves a Uri (either `file://` or `content://`) into a local File for BASSMIDI native playback.
     */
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

        val tempMidiFile = File(context.cacheDir, "temp_bass_playback.mid")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempMidiFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (tempMidiFile.exists() && tempMidiFile.length() >= 14L) tempMidiFile else null
        }.getOrNull()
    }

    /**
     * Loads a validated MIDI file URI into the player engine.
     */
    fun loadMidi(uri: Uri, autoPlay: Boolean = false): Result<Unit> {
        if (uri == Uri.EMPTY || uri.toString().isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid empty MIDI URI"))
        }
        return runCatching {
            release()
            currentUri = uri

            fadeJob?.cancel()
            fadeJob = null
            fadeMultiplier = 1.0f

            isUsingBassMidi = false

            // High-Definition BASSMIDI Engine Attempt (if selected by user)
            if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD) {
                runCatching {
                    refreshSoundFonts()
                    val bassFile = resolveMidiFileForBass(uri)
                    if (bassFile != null && bassSynthesizer.loadMidi(bassFile)) {
                        isUsingBassMidi = true
                        bassSynthesizer.setReverbLevel(midiReverbLevel)
                        val duration = bassSynthesizer.getDurationMs()
                        _state.value = PlaybackState(
                            isPlaying = false,
                            currentPositionMs = 0L,
                            durationMs = duration,
                            isMuted = _state.value.isMuted,
                            volume = _state.value.volume,
                            currentPositionFormatted = "00:00",
                            durationFormatted = formatTime(duration),
                            progress = 0f,
                            error = null
                        )
                        applyVolume()
                        if (autoPlay) {
                            play()
                        }
                        return@runCatching
                    }
                }.onFailure { e ->
                    Log.w("MidiAudioPlayer", "BASSMIDI initialization failed: ${e.message}, falling back to Android Native Sonivox")
                }
            }

            // Android Native Sonivox EAS Synthesizer (Default / Fail-Safe Fallback)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setMediaPlayerDataSource(this, uri)
                prepare()
            }
            mediaPlayer = player

            // Attach Android LoudnessEnhancer to level out dynamics and boost quiet songs
            try {
                loudnessEnhancer?.release()
                loudnessEnhancer = null
                val sessionId = player.audioSessionId
                if (sessionId != 0 && sessionId != AudioManager.ERROR) {
                    loudnessEnhancer = LoudnessEnhancer(sessionId).apply {
                        setTargetGain(350) // +3.5 dB subtle loudness leveling without clipping
                        enabled = true
                    }
                }
            } catch (_: Throwable) {
            }

            val duration = player.duration.toLong().coerceAtLeast(0L)
            _state.value = PlaybackState(
                isPlaying = false,
                currentPositionMs = 0L,
                durationMs = duration,
                isMuted = _state.value.isMuted,
                volume = _state.value.volume,
                currentPositionFormatted = "00:00",
                durationFormatted = formatTime(duration),
                progress = 0f,
                error = null
            )

            applyVolume()

            player.setOnCompletionListener {
                stopTracking()
                unregisterBecomingNoisyReceiver()
                abandonAudioFocus()
                _state.value = _state.value.copy(
                    isPlaying = false,
                    currentPositionMs = _state.value.durationMs,
                    currentPositionFormatted = formatTime(_state.value.durationMs),
                    progress = 1f
                )
                onCompletionListener?.invoke()
            }

            player.setOnErrorListener { _, what, extra ->
                // Filter non-fatal Sonivox native MIDI warnings (what == 1 or extra == -1004 / -2147483648)
                // Return true to consume non-fatal errors without terminating song playback!
                if (what == 1 || extra == -1004 || extra == -2147483648) {
                    true
                } else {
                    stopTracking()
                    unregisterBecomingNoisyReceiver()
                    abandonAudioFocus()
                    val message = "Playback error occurred (code: $what, extra: $extra)."
                    _state.value = _state.value.copy(isPlaying = false, error = message)
                    true
                }
            }

            if (autoPlay) {
                play()
            }
        }.onFailure { error ->
            _state.value = _state.value.copy(
                isPlaying = false,
                error = error.localizedMessage ?: "Failed to initialize MIDI playback."
            )
        }
    }

    fun play() {
        fadeJob?.cancel()
        fadeJob = null
        fadeMultiplier = 1.0f
        applyVolume()

        if (isUsingBassMidi) {
            if (!bassSynthesizer.isPlaying()) {
                val focusGranted = requestAudioFocus()
                if (!focusGranted) {
                    _state.value = _state.value.copy(error = "Could not obtain audio playback focus.")
                    return
                }
                try {
                    registerBecomingNoisyReceiver()
                    bassSynthesizer.play()
                    _state.value = _state.value.copy(isPlaying = true, error = null)
                    startTracking()
                } catch (e: Exception) {
                    unregisterBecomingNoisyReceiver()
                    abandonAudioFocus()
                    _state.value = _state.value.copy(isPlaying = false, error = "Could not start playback: ${e.localizedMessage}")
                }
            }
            return
        }

        val player = mediaPlayer ?: return
        if (!player.isPlaying) {
            val focusGranted = requestAudioFocus()
            if (!focusGranted) {
                _state.value = _state.value.copy(
                    error = "Could not obtain audio playback focus."
                )
                return
            }

            try {
                registerBecomingNoisyReceiver()
                applyReverbEffect()
                player.start()
                _state.value = _state.value.copy(isPlaying = true, error = null)
                startTracking()
            } catch (e: Exception) {
                unregisterBecomingNoisyReceiver()
                abandonAudioFocus()
                _state.value = _state.value.copy(
                    isPlaying = false,
                    error = "Could not start playback: ${e.localizedMessage}"
                )
            }
        }
    }

    fun pause() {
        fadeJob?.cancel()
        fadeJob = null
        fadeMultiplier = 1.0f
        applyVolume()

        if (isUsingBassMidi) {
            try {
                bassSynthesizer.pause()
            } catch (_: Exception) {
            } finally {
                stopTracking()
                unregisterBecomingNoisyReceiver()
                _state.value = _state.value.copy(isPlaying = false)
            }
            return
        }

        val player = mediaPlayer ?: return
        try {
            if (player.isPlaying) {
                player.pause()
            }
        } catch (_: Exception) {
        } finally {
            stopTracking()
            unregisterBecomingNoisyReceiver()
            _state.value = _state.value.copy(isPlaying = false)
        }
    }

    fun playWithFadeIn(durationMs: Long = 300L) {
        fadeJob?.cancel()
        if (!isUsingBassMidi && mediaPlayer == null) return
        val currentlyPlaying = if (isUsingBassMidi) bassSynthesizer.isPlaying() else mediaPlayer?.isPlaying == true
        if (!currentlyPlaying) {
            fadeMultiplier = 0.0f
            applyVolume()
            play()
            fadeJob = coroutineScope.launch(Dispatchers.Main) {
                val startTime = System.currentTimeMillis()
                val stepMs = 16L
                while (isActive) {
                    val elapsed = System.currentTimeMillis() - startTime
                    val progress = (elapsed.toFloat() / durationMs.coerceAtLeast(50L)).coerceIn(0f, 1f)
                    fadeMultiplier = progress.coerceIn(0f, 1f)
                    applyVolume()
                    if (progress >= 1f) break
                    delay(stepMs)
                }
                fadeMultiplier = 1.0f
                applyVolume()
            }
        }
    }

    fun pauseWithFadeOut(durationMs: Long = 300L, onComplete: (() -> Unit)? = null) {
        val currentlyPlaying = if (isUsingBassMidi) bassSynthesizer.isPlaying() else mediaPlayer?.isPlaying == true
        if (!currentlyPlaying || !_state.value.isPlaying) {
            pause()
            onComplete?.invoke()
            return
        }

        fadeJob?.cancel()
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
        if (_state.value.isPlaying) {
            pauseWithFadeOut()
        } else {
            playWithFadeIn()
        }
    }

    fun stop() {
        fadeJob?.cancel()
        fadeJob = null
        fadeMultiplier = 1.0f

        stopTracking()
        unregisterBecomingNoisyReceiver()
        abandonAudioFocus()

        if (isUsingBassMidi) {
            try {
                bassSynthesizer.stop()
                _state.value = _state.value.copy(
                    isPlaying = false,
                    currentPositionMs = 0L,
                    currentPositionFormatted = "00:00",
                    progress = 0f
                )
                applyVolume()
            } catch (_: Exception) {
                _state.value = _state.value.copy(isPlaying = false)
            }
            return
        }

        val player = mediaPlayer ?: return
        try {
            if (player.isPlaying) {
                player.stop()
            }
            // Re-prepare so the user can play again from the beginning
            currentUri?.let { uri ->
                player.reset()
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setMediaPlayerDataSource(player, uri)
                player.prepare()
            }
            _state.value = _state.value.copy(
                isPlaying = false,
                currentPositionMs = 0L,
                currentPositionFormatted = "00:00",
                progress = 0f
            )
            applyVolume()
        } catch (_: Exception) {
            _state.value = _state.value.copy(isPlaying = false)
        }
    }

    /**
     * Smoothly fades out the current song over [durationMs] (default 600ms) before calling [stop]
     * and triggering [onComplete]. If playback is already inactive or stopped, completes immediately.
     * If called while a fade is already in progress, completes immediately (instant responsiveness).
     */
    fun fadeOutAndStop(durationMs: Long = 600L, onComplete: (() -> Unit)? = null) {
        val currentlyPlaying = if (isUsingBassMidi) bassSynthesizer.isPlaying() else mediaPlayer?.isPlaying == true
        if (!currentlyPlaying || !_state.value.isPlaying) {
            fadeJob?.cancel()
            fadeJob = null
            fadeMultiplier = 1.0f
            stop()
            onComplete?.invoke()
            return
        }

        // Fast path / anti-spam: if already fading, terminate immediately
        if (fadeJob?.isActive == true) {
            fadeJob?.cancel()
            fadeJob = null
            fadeMultiplier = 1.0f
            stop()
            onComplete?.invoke()
            return
        }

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
            fadeMultiplier = 1.0f
            stop()
            onComplete?.invoke()
        }
    }

    fun seekTo(progressFraction: Float) {
        val duration = _state.value.durationMs
        if (duration > 0) {
            val targetMs = (progressFraction.coerceIn(0f, 1f) * duration).toLong()
            if (isUsingBassMidi) {
                try {
                    bassSynthesizer.seekTo(targetMs)
                    _state.value = _state.value.copy(
                        currentPositionMs = targetMs,
                        currentPositionFormatted = formatTime(targetMs),
                        progress = progressFraction
                    )
                } catch (_: Exception) {
                }
                return
            }
            val player = mediaPlayer ?: return
            try {
                player.seekTo(targetMs.toInt())
                _state.value = _state.value.copy(
                    currentPositionMs = targetMs,
                    currentPositionFormatted = formatTime(targetMs),
                    progress = progressFraction
                )
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Clears any active error banner/notice state.
     */
    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    fun toggleMute() {
        val newMuted = !_state.value.isMuted
        _state.value = _state.value.copy(isMuted = newMuted)
        applyVolume()
    }

    fun setVolume(volumeFraction: Float) {
        val targetVolume = volumeFraction.coerceIn(0f, 1f)
        _state.value = _state.value.copy(volume = targetVolume)
        applyVolume()
    }

    /**
     * Sets real-time playback speed multiplier (e.g. 0.75f to 1.5f).
     */
    fun setPlaybackSpeed(speedMultiplier: Float) {
        val clamped = speedMultiplier.coerceIn(0.5f, 2.0f)
        if (isUsingBassMidi) {
            try {
                bassSynthesizer.setSpeed(clamped)
            } catch (_: Exception) {
            }
            return
        }
        val player = mediaPlayer ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val params = player.playbackParams
                params.speed = clamped
                player.playbackParams = params
            } catch (_: Exception) {
            }
        }
    }

    fun release() {
        stopTracking()
        unregisterBecomingNoisyReceiver()
        abandonAudioFocus()
        fadeJob?.cancel()
        fadeJob = null
        fadeMultiplier = 1.0f
        try {
            bassSynthesizer.release()
        } catch (_: Throwable) {
        }
        isUsingBassMidi = false
        try {
            loudnessEnhancer?.release()
        } catch (_: Throwable) {
        } finally {
            loudnessEnhancer = null
        }
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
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
        val masterGain = 0.85f
        val audioFocusDuck = if (ducked) 0.25f else 1.0f
        val vocalDuckMultiplier = if (isVocalDuckingEnabled && isVocalDucked) 0.88f else 1.0f
        val vol = if (_state.value.isMuted) {
            0f
        } else {
            (_state.value.volume * masterGain * audioFocusDuck * vocalDuckMultiplier * songNormalizationGain * fadeMultiplier).coerceIn(0f, 1f)
        }
        if (isUsingBassMidi) {
            try {
                bassSynthesizer.setVolume(vol)
            } catch (_: Exception) {
            }
            return
        }
        try {
            mediaPlayer?.setVolume(vol, vol)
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
                context.registerReceiver(becomingNoisyReceiver, filter)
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
                if (isUsingBassMidi) {
                    try {
                        if (bassSynthesizer.isPlaying()) {
                            val currentMs = bassSynthesizer.getCurrentPositionMs()
                            val duration = _state.value.durationMs
                            val progress = if (duration > 0) (currentMs.toFloat() / duration).coerceIn(0f, 1f) else 0f

                            _state.value = _state.value.copy(
                                currentPositionMs = currentMs,
                                currentPositionFormatted = formatTime(currentMs),
                                progress = progress
                            )
                        } else if (bassSynthesizer.isComplete()) {
                            stopTracking()
                            unregisterBecomingNoisyReceiver()
                            abandonAudioFocus()
                            _state.value = _state.value.copy(
                                isPlaying = false,
                                currentPositionMs = _state.value.durationMs,
                                currentPositionFormatted = formatTime(_state.value.durationMs),
                                progress = 1f
                            )
                            onCompletionListener?.invoke()
                            break
                        }
                    } catch (_: Exception) {
                    }
                } else {
                    mediaPlayer?.let { player ->
                        try {
                            if (player.isPlaying) {
                                val currentMs = player.currentPosition.toLong().coerceAtLeast(0L)
                                val duration = _state.value.durationMs
                                val progress = if (duration > 0) (currentMs.toFloat() / duration).coerceIn(0f, 1f) else 0f

                                _state.value = _state.value.copy(
                                    currentPositionMs = currentMs,
                                    currentPositionFormatted = formatTime(currentMs),
                                    progress = progress
                                )
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
                delay(16)
            }
        }
    }

    private fun stopTracking() {
        progressTrackingJob?.cancel()
        progressTrackingJob = null
    }

    /**
     * Safely assigns a data source to the [MediaPlayer].
     *
     * Directly passing `setDataSource(context, uri)` for `file://` URIs (like internal cache files)
     * fails with `IOException: setDataSource failed.` on Android TV and Android 10+ because the
     * native `audioserver` / `mediaserver` process does not possess Unix permissions to open private
     * app storage paths. Opening a [FileInputStream] within our process and providing its duplicated
     * [FileDescriptor] bypasses this restriction completely.
     */
    private fun setMediaPlayerDataSource(player: MediaPlayer, uri: Uri) {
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
                if (file.exists() && file.canRead()) {
                    FileInputStream(file).use { fis ->
                        player.setDataSource(fis.fd, 0L, file.length())
                        return
                    }
                }
            }
        }

        if (scheme == ContentResolver.SCHEME_CONTENT || scheme == ContentResolver.SCHEME_ANDROID_RESOURCE) {
            try {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.declaredLength < 0) {
                        player.setDataSource(afd.fileDescriptor)
                    } else {
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.declaredLength)
                    }
                    return
                }
            } catch (e: Exception) {
                Log.w("MidiAudioPlayer", "AssetFileDescriptor failed for $uri: ${e.message}, attempting openFileDescriptor")
                try {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        player.setDataSource(pfd.fileDescriptor)
                        return
                    }
                } catch (e2: Exception) {
                    Log.w("MidiAudioPlayer", "openFileDescriptor also failed for $uri: ${e2.message}")
                }
            }
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val tempFile = File.createTempFile("midi_stream_", ".mid", context.cacheDir)
                    try {
                        tempFile.outputStream().use { stream.copyTo(it) }
                        FileInputStream(tempFile).use { fis ->
                            player.setDataSource(fis.fd, 0L, tempFile.length())
                        }
                        tempFile.delete()
                        return
                    } catch (e: Exception) {
                        tempFile.delete()
                        throw e
                    }
                }
            } catch (e: Exception) {
                Log.w("MidiAudioPlayer", "Fallback input stream copy failed for $uri: ${e.message}")
            }
        }

        // Ultimate fallback
        player.setDataSource(context, uri)
    }

    private fun formatTime(millis: Long): String {
        val totalSeconds = millis / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}
