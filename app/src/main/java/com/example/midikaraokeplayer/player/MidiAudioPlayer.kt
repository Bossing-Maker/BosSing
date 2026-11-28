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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import com.example.midikaraokeplayer.model.MelodyGuideMode
import com.example.midikaraokeplayer.model.RustAudioBufferProfile
import com.example.midikaraokeplayer.model.RustAudioTelemetry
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
) {
    /**
     * Synchronizes [PlaybackState] on a tracking tick when the native playback engine is actively playing.
     */
    fun onEngineTrackingTick(currentMs: Long, isFadingOut: Boolean = false): PlaybackState {
        val safePosition = currentMs.coerceAtLeast(0L)
        val computedProgress = if (durationMs > 0) (safePosition.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        return copy(
            isPlaying = !isFadingOut,
            currentPositionMs = safePosition,
            currentPositionFormatted = formatDurationTime(safePosition),
            progress = computedProgress
        )
    }

    /**
     * Transitions [PlaybackState] when playback reaches natural completion.
     */
    fun onPlaybackCompleted(): PlaybackState {
        return copy(
            isPlaying = false,
            currentPositionMs = durationMs,
            currentPositionFormatted = formatDurationTime(durationMs),
            progress = 1f
        )
    }

    /**
     * Transitions [PlaybackState] when playback is stopped and rewound to 00:00.
     */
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
    var synthEngineType: SynthesizerEngineType = SynthesizerEngineType.BASSMIDI_HD
    var soundFontManager: SoundFontManager? = null
        set(value) {
            field = value
            value?.onSoundFontChangedListener = {
                refreshSoundFonts()
            }
        }

    private val bassSynthesizer = BassMidiSynthesizer(context)
    private val rustSynthesizer = RustAndroidMidiEngine(context)
    private val soundFontLoadMutex = Mutex()
    private val playerLock = Any()
    private val playbackSessionId = AtomicLong(0L)
    private val engineSwitchGeneration = AtomicLong(0L)
    private var engineSwitchJob: Job? = null

    val rustTelemetry: StateFlow<RustAudioTelemetry> = rustSynthesizer.telemetry
    @Volatile
    private var isUsingBassMidi = false
    @Volatile
    private var isUsingRustSynth = false

    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    private var progressTrackingJob: Job? = null
    @Volatile
    private var currentUri: Uri? = null

    // Real-time Dynamics & Audio Effect Normalizer
    private var loudnessEnhancer: LoudnessEnhancer? = null

    // Spatial MIDI Instrument Reverb Effect Engine
    private var presetReverb: PresetReverb? = null

    /**
     * Dedicated BASSMIDI Output Gain Multiplier (0.5f to 2.5f).
     * 1.0f = Standard, 1.5f = +3.5 dB (Sonivox Match), 2.0f = Maximum Loudness (+6 dB).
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
            if (isUsingRustSynth) {
                rustSynthesizer.setReverbLevel(midiReverbLevel)
                return
            }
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
    }

    /**
     * Preloads / refreshes SoundFonts synchronously (for background IO coroutines).
     */
    fun refreshSoundFontsSync(): Boolean {
        val sfMgr = soundFontManager ?: return false
        val activeSf = sfMgr.getActiveSoundFont()
        val primaryFile = sfMgr.getSoundFontFile(activeSf)
        val secInfo = secondarySoundFont ?: sfMgr.getSecondarySoundFont()
        val secondaryFile = secInfo?.let { sfMgr.getSoundFontFile(it) }
        var ok = true
        if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
            ok = rustSynthesizer.loadSoundFont(primaryFile, activeSf.name)
        }
        if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD || bassSynthesizer.hasLoadedSoundFonts()) {
            val bassOk = bassSynthesizer.loadSoundFonts(primaryFile, secondaryFile)
            if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD) {
                ok = bassOk
            }
        }
        return ok
    }

    /**
     * Dynamically refreshes the mounted Primary GM and Secondary HD SoundFont banks
     * on the active synthesizer off the UI thread (`Dispatchers.IO`) without freezing playback.
     */
    fun refreshSoundFonts(onComplete: ((Boolean, String) -> Unit)? = null) {
        val sfMgr = soundFontManager ?: return
        val activeSf = sfMgr.getActiveSoundFont()
        val secInfo = secondarySoundFont ?: sfMgr.getSecondarySoundFont()
        coroutineScope.launch(Dispatchers.IO) {
            val ok = soundFontLoadMutex.withLock {
                val primaryFile = sfMgr.getSoundFontFile(activeSf)
                val secondaryFile = secInfo?.let { sfMgr.getSoundFontFile(it) }
                var result = true
                if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                    result = rustSynthesizer.loadSoundFont(primaryFile, activeSf.name)
                }
                if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD || bassSynthesizer.hasLoadedSoundFonts()) {
                    val bassOk = bassSynthesizer.loadSoundFonts(primaryFile, secondaryFile)
                    if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD) {
                        result = bassOk
                    }
                }
                result
            }
            if (onComplete != null) {
                withContext(Dispatchers.Main) {
                    onComplete(ok, activeSf.name)
                }
            }
        }
    }

    /**
     * Hot-swaps the active synthesizer engine (BASSMIDI HD <-> RustySynth Beta <-> Native Sonivox)
     * in real time while preserving exact playback state and millisecond position.
     */
    fun switchSynthesizerEngine(newEngine: SynthesizerEngineType, currentSpeedMultiplier: Float = 1.0f) {
        val (alreadyOnRequested, uri, expectedSessionId, wasPlaying, currentProgress) = synchronized(playerLock) {
            val already = synthEngineType == newEngine && when (newEngine) {
                SynthesizerEngineType.BASSMIDI_HD -> isUsingBassMidi && !isUsingRustSynth
                SynthesizerEngineType.RUSTYSYNTH_BETA -> isUsingRustSynth && !isUsingBassMidi
                SynthesizerEngineType.SONIVOX_NATIVE -> !isUsingBassMidi && !isUsingRustSynth
            }
            val current = currentUri
            val playing = isEngineActivelyPlayingLocked() || _state.value.isPlaying
            val prog = _state.value.progress
            if (!already) {
                synthEngineType = newEngine
            }
            Tuple5(already, current, playbackSessionId.get(), playing, prog)
        }
        if (alreadyOnRequested) {
            return
        }

        val switchGen = engineSwitchGeneration.incrementAndGet()
        synchronized(playerLock) {
            engineSwitchJob?.cancel()
            engineSwitchJob = null
        }

        if (uri == null || uri == Uri.EMPTY) {
            if (newEngine == SynthesizerEngineType.RUSTYSYNTH_BETA && !rustSynthesizer.hasLoadedSoundFont()) {
                refreshSoundFonts()
            }
            return
        }

        val needsAsyncSfLoad = (newEngine == SynthesizerEngineType.RUSTYSYNTH_BETA && !rustSynthesizer.hasLoadedSoundFont()) ||
            (newEngine == SynthesizerEngineType.BASSMIDI_HD && !bassSynthesizer.hasLoadedSoundFonts())

        if (needsAsyncSfLoad) {
            val job = coroutineScope.launch(Dispatchers.IO) {
                soundFontLoadMutex.withLock {
                    if (engineSwitchGeneration.get() == switchGen && synthEngineType == newEngine) {
                        refreshSoundFontsSync()
                    }
                }
                withContext(Dispatchers.Main) {
                    if (engineSwitchGeneration.get() != switchGen ||
                        synthEngineType != newEngine ||
                        playbackSessionId.get() != expectedSessionId ||
                        currentUri != uri
                    ) {
                        return@withContext
                    }
                    val stillPlaying = wasPlaying && (isEngineActivelyPlaying() || _state.value.isPlaying)
                    loadMidi(uri, autoPlay = stillPlaying).onSuccess {
                        if (currentProgress > 0f) {
                            seekTo(currentProgress)
                        }
                        if (currentSpeedMultiplier != 1.0f) {
                            setPlaybackSpeed(currentSpeedMultiplier)
                        }
                    }
                }
            }
            synchronized(playerLock) {
                engineSwitchJob = job
            }
            return
        }

        loadMidi(uri, autoPlay = wasPlaying).onSuccess {
            if (currentProgress > 0f) {
                seekTo(currentProgress)
            }
            if (currentSpeedMultiplier != 1.0f) {
                setPlaybackSpeed(currentSpeedMultiplier)
            }
        }
    }

    private data class Tuple5<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )

    fun isUsingRustAudioEngine(): Boolean = isUsingRustSynth

    fun setKeyTranspose(semitones: Int) {
        rustSynthesizer.setKeyTranspose(semitones)
    }

    fun setMelodyGuideMode(mode: MelodyGuideMode, customVolume: Float) {
        val modeInt = when (mode) {
            MelodyGuideMode.OFF -> 0
            MelodyGuideMode.SOFT -> 1
            MelodyGuideMode.FULL -> 2
            MelodyGuideMode.AUTO -> 3
        }
        rustSynthesizer.setMelodyGuideMode(modeInt, customVolume)
    }

    fun triggerAudioPanic(): Boolean {
        return if (isUsingRustSynth || synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
            rustSynthesizer.triggerAudioPanic()
        } else {
            false
        }
    }

    fun setRustMaxPolyphony(voices: Int) {
        coroutineScope.launch(Dispatchers.IO) {
            soundFontLoadMutex.withLock {
                rustSynthesizer.setMaxPolyphony(voices)
            }
        }
    }

    fun setRustBufferProfile(profile: RustAudioBufferProfile) {
        coroutineScope.launch(Dispatchers.IO) {
            soundFontLoadMutex.withLock {
                rustSynthesizer.setBufferProfile(profile)
            }
        }
    }

    fun setRustSampleRate(sampleRateHz: Int) {
        coroutineScope.launch(Dispatchers.IO) {
            soundFontLoadMutex.withLock {
                rustSynthesizer.setSampleRate(sampleRateHz)
            }
        }
    }

    // Dual SoundFont HD Overlay Bank
    var secondarySoundFont: com.example.midikaraokeplayer.model.SoundFontInfo? = null

    // Smooth Musical Fade-Out Controller
    private var fadeJob: Job? = null
    @Volatile
    private var isFadingOut: Boolean = false
    private var fadeMultiplier: Float = 1.0f

    /**
     * Returns true when the underlying native playback engine (BASSMIDI, RustySynth, or MediaPlayer)
     * is actively playing audio.
     */
    fun isEngineActivelyPlaying(): Boolean = synchronized(playerLock) {
        isEngineActivelyPlayingLocked()
    }

    private fun isEngineActivelyPlayingLocked(): Boolean {
        return when {
            isUsingRustSynth -> runCatching { rustSynthesizer.isPlaying() }.getOrDefault(false)
            isUsingBassMidi -> runCatching { bassSynthesizer.isPlaying() }.getOrDefault(false)
            else -> runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)
        }
    }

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

    private fun resolveMidiBytesForRust(uri: Uri): ByteArray? {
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
                    return runCatching { file.readBytes() }.getOrNull()
                }
            }
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()?.takeIf { it.size >= 14 }
    }

    /**
     * Loads a validated MIDI file URI into the player engine.
     */
    fun loadMidi(uri: Uri, autoPlay: Boolean = false): Result<Unit> {
        if (uri == Uri.EMPTY || uri.toString().isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid empty MIDI URI"))
        }

        val requestedEngine = synthEngineType
        if (requestedEngine == SynthesizerEngineType.RUSTYSYNTH_BETA && !rustSynthesizer.hasLoadedSoundFont()) {
            refreshSoundFontsSync()
        } else if (requestedEngine == SynthesizerEngineType.BASSMIDI_HD && !bassSynthesizer.hasLoadedSoundFonts()) {
            refreshSoundFontsSync()
        }

        return synchronized(playerLock) {
            runCatching {
                playbackSessionId.incrementAndGet()
                // Keep SoundFonts cached in memory between songs to eliminate multi-second reloading delays
                releasePlaybackLocked(keepSoundFonts = true)
                currentUri = uri

                fadeJob?.cancel()
                fadeJob = null
                isFadingOut = false
                fadeMultiplier = 1.0f

                isUsingBassMidi = false
                isUsingRustSynth = false

                val activeEngine = synthEngineType

                // Experimental RustySynth (rust_core + AudioTrack PCM Bridge)
                if (activeEngine == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                    runCatching {
                        val midiBytes = resolveMidiBytesForRust(uri)
                        if (midiBytes != null && rustSynthesizer.loadMidiBytes(midiBytes)) {
                            isUsingRustSynth = true
                            rustSynthesizer.setReverbLevel(midiReverbLevel)
                            rustSynthesizer.setVocalDuckingEnabled(isVocalDuckingEnabled)
                            val duration = rustSynthesizer.getDurationMs()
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
                        }
                    }.onFailure { e ->
                        isUsingRustSynth = false
                        Log.w("MidiAudioPlayer", "RustySynth initialization failed: ${e.message}, falling back")
                    }
                }

                // High-Definition BASSMIDI Engine Attempt (Default)
                if (!isUsingRustSynth && activeEngine == SynthesizerEngineType.BASSMIDI_HD) {
                    runCatching {
                        val bassFile = resolveMidiFileForBass(uri)
                        if (bassFile != null && bassSynthesizer.loadMidi(bassFile)) {
                            isUsingBassMidi = true
                            bassSynthesizer.setReverbLevel(midiReverbLevel)
                            val duration = bassSynthesizer.getDurationMs()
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
                        }
                    }.onFailure { e ->
                        isUsingBassMidi = false
                        Log.w("MidiAudioPlayer", "BASSMIDI initialization failed: ${e.message}, falling back to Android Native Sonivox")
                    }
                }

                if (!isUsingBassMidi && !isUsingRustSynth) {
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

                    player.setOnCompletionListener {
                        synchronized(playerLock) {
                            stopTracking()
                            unregisterBecomingNoisyReceiver()
                            abandonAudioFocus()
                            _state.update { it.onPlaybackCompleted() }
                        }
                        onCompletionListener?.invoke()
                    }

                    player.setOnErrorListener { _, what, extra ->
                        // Filter non-fatal Sonivox native MIDI warnings (what == 1 or extra == -1004 / -2147483648)
                        // Return true to consume non-fatal errors without terminating song playback!
                        if (what == 1 || extra == -1004 || extra == -2147483648) {
                            true
                        } else {
                            synchronized(playerLock) {
                                stopTracking()
                                unregisterBecomingNoisyReceiver()
                                abandonAudioFocus()
                                val message = "Playback error occurred (code: $what, extra: $extra)."
                                _state.update { it.copy(isPlaying = false, error = message) }
                            }
                            true
                        }
                    }

                    if (autoPlay) {
                        playLocked()
                    }
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        isPlaying = false,
                        error = error.localizedMessage ?: "Failed to initialize MIDI playback."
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

        if (isUsingRustSynth) {
            if (!rustSynthesizer.isPlaying()) {
                val focusGranted = requestAudioFocus()
                if (!focusGranted) {
                    _state.update { it.copy(error = "Could not obtain audio playback focus.") }
                    return
                }
                try {
                    registerBecomingNoisyReceiver()
                    val started = rustSynthesizer.play()
                    val nowPlaying = started || rustSynthesizer.isPlaying()
                    _state.update {
                        it.copy(
                            isPlaying = nowPlaying,
                            error = if (nowPlaying) null else "Could not start playback."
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
            return
        }

        if (isUsingBassMidi) {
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
                            error = if (nowPlaying) null else "Could not start playback."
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
            return
        }

        val player = mediaPlayer ?: return
        if (!player.isPlaying) {
            val focusGranted = requestAudioFocus()
            if (!focusGranted) {
                _state.update {
                    it.copy(error = "Could not obtain audio playback focus.")
                }
                return
            }

            try {
                registerBecomingNoisyReceiver()
                applyReverbEffect()
                player.start()
                _state.update { it.copy(isPlaying = true, error = null) }
                startTracking()
            } catch (e: Exception) {
                unregisterBecomingNoisyReceiver()
                abandonAudioFocus()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        error = "Could not start playback: ${e.localizedMessage}"
                    )
                }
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

            if (isUsingRustSynth) {
                try {
                    rustSynthesizer.pause()
                } catch (_: Exception) {
                } finally {
                    stopTracking()
                    unregisterBecomingNoisyReceiver()
                    _state.update { it.copy(isPlaying = false) }
                }
                return
            }

            if (isUsingBassMidi) {
                try {
                    bassSynthesizer.pause()
                } catch (_: Exception) {
                } finally {
                    stopTracking()
                    unregisterBecomingNoisyReceiver()
                    _state.update { it.copy(isPlaying = false) }
                }
                return
            }

            val player = mediaPlayer
            if (player == null) {
                stopTracking()
                unregisterBecomingNoisyReceiver()
                _state.update { it.copy(isPlaying = false) }
                return
            }
            try {
                if (player.isPlaying) {
                    player.pause()
                }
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
        if (!isUsingBassMidi && !isUsingRustSynth && mediaPlayer == null) return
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
            engineSwitchGeneration.incrementAndGet()
            engineSwitchJob?.cancel()
            engineSwitchJob = null

            fadeJob?.cancel()
            fadeJob = null
            isFadingOut = false
            fadeMultiplier = 1.0f

            stopTracking()
            unregisterBecomingNoisyReceiver()
            abandonAudioFocus()

            if (isUsingRustSynth) {
                try {
                    rustSynthesizer.stop()
                    _state.update { it.onPlaybackStopped() }
                    applyVolumeLocked()
                } catch (_: Exception) {
                    _state.update { it.copy(isPlaying = false) }
                }
                return
            }

            if (isUsingBassMidi) {
                try {
                    bassSynthesizer.stop()
                    _state.update { it.onPlaybackStopped() }
                    applyVolumeLocked()
                } catch (_: Exception) {
                    _state.update { it.copy(isPlaying = false) }
                }
                return
            }

            val player = mediaPlayer
            if (player == null) {
                _state.update { it.onPlaybackStopped() }
                return
            }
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
                _state.update { it.onPlaybackStopped() }
                applyVolumeLocked()
            } catch (_: Exception) {
                _state.update { it.copy(isPlaying = false) }
            }
        }
    }

    /**
     * Smoothly fades out the current song over [durationMs] (default 600ms) before calling [stop]
     * and triggering [onComplete]. If playback is already inactive or stopped, completes immediately.
     * If called while a fade is already in progress, completes immediately (instant responsiveness).
     */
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

        // Fast path / anti-spam: if already fading, terminate immediately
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
                if (isUsingRustSynth) {
                    try {
                        rustSynthesizer.seekTo(targetMs)
                        _state.update {
                            it.copy(
                                currentPositionMs = targetMs,
                                currentPositionFormatted = formatTime(targetMs),
                                progress = progressFraction
                            )
                        }
                    } catch (_: Exception) {
                    }
                    return
                }
                if (isUsingBassMidi) {
                    try {
                        bassSynthesizer.seekTo(targetMs)
                        _state.update {
                            it.copy(
                                currentPositionMs = targetMs,
                                currentPositionFormatted = formatTime(targetMs),
                                progress = progressFraction
                            )
                        }
                    } catch (_: Exception) {
                    }
                    return
                }
                val player = mediaPlayer ?: return
                try {
                    player.seekTo(targetMs.toInt())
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

    /**
     * Clears any active error banner/notice state.
     */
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

    /**
     * Sets real-time playback speed multiplier (e.g. 0.75f to 1.5f).
     */
    fun setPlaybackSpeed(speedMultiplier: Float) {
        val clamped = speedMultiplier.coerceIn(0.5f, 2.0f)
        synchronized(playerLock) {
            if (isUsingRustSynth || synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                try {
                    rustSynthesizer.setTempoScale(clamped)
                } catch (_: Exception) {
                }
                if (isUsingRustSynth) return
            }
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
                rustSynthesizer.releaseStream()
            } else {
                rustSynthesizer.release()
            }
        } catch (_: Throwable) {
        }
        isUsingRustSynth = false
        try {
            if (keepSoundFonts) {
                bassSynthesizer.releaseStream()
            } else {
                bassSynthesizer.release()
            }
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
            presetReverb?.release()
        } catch (_: Throwable) {
        } finally {
            presetReverb = null
        }
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
    }

    fun releasePlayback(keepSoundFonts: Boolean = true) {
        synchronized(playerLock) {
            playbackSessionId.incrementAndGet()
            engineSwitchGeneration.incrementAndGet()
            engineSwitchJob?.cancel()
            engineSwitchJob = null
            releasePlaybackLocked(keepSoundFonts)
        }
    }

    fun release() {
        releasePlayback(keepSoundFonts = false)
    }

    var isVocalDuckingEnabled: Boolean = true
        set(value) {
            field = value
            rustSynthesizer.setVocalDuckingEnabled(value)
        }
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
        val vol = if (_state.value.isMuted) {
            0f
        } else {
            (_state.value.volume * masterGain * audioFocusDuck * vocalDuckMultiplier * songNormalizationGain * fadeMultiplier).coerceIn(0f, 1f)
        }
        if (isUsingRustSynth) {
            try {
                val rustVol = (vol * bassMidiGainMultiplier.coerceAtMost(1.5f)).coerceIn(0f, 1.5f)
                rustSynthesizer.setMasterVolume(rustVol)
            } catch (_: Exception) {
            }
            return
        }
        if (isUsingBassMidi) {
            try {
                // Apply the user's customizable BASSMIDI output gain booster (0.5x to 2.5x)
                val bassVol = (vol * bassMidiGainMultiplier).coerceIn(0f, 2.5f)
                bassSynthesizer.setVolume(bassVol)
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
                var completed = false
                synchronized(playerLock) {
                    if (isUsingRustSynth) {
                        try {
                            if (rustSynthesizer.isPlaying()) {
                                val currentMs = rustSynthesizer.getCurrentPositionMs()
                                _state.update { it.onEngineTrackingTick(currentMs, isFadingOut) }
                            } else if (rustSynthesizer.isComplete()) {
                                stopTracking()
                                unregisterBecomingNoisyReceiver()
                                abandonAudioFocus()
                                _state.update { it.onPlaybackCompleted() }
                                completed = true
                            } else if (!isFadingOut && _state.value.isPlaying) {
                                _state.update { it.copy(isPlaying = false) }
                            }
                        } catch (_: Exception) {
                        }
                    } else if (isUsingBassMidi) {
                        try {
                            if (bassSynthesizer.isPlaying()) {
                                val currentMs = bassSynthesizer.getCurrentPositionMs()
                                _state.update { it.onEngineTrackingTick(currentMs, isFadingOut) }
                            } else if (bassSynthesizer.isComplete()) {
                                stopTracking()
                                unregisterBecomingNoisyReceiver()
                                abandonAudioFocus()
                                _state.update { it.onPlaybackCompleted() }
                                completed = true
                            } else if (!isFadingOut && _state.value.isPlaying) {
                                _state.update { it.copy(isPlaying = false) }
                            }
                        } catch (_: Exception) {
                        }
                    } else {
                        mediaPlayer?.let { player ->
                            try {
                                if (player.isPlaying) {
                                    val currentMs = player.currentPosition.toLong().coerceAtLeast(0L)
                                    _state.update { it.onEngineTrackingTick(currentMs, isFadingOut) }
                                }
                            } catch (_: Exception) {
                            }
                        }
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
