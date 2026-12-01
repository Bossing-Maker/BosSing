package com.example.midikaraokeplayer.desktop.player

import com.example.midikaraokeplayer.desktop.audio.DesktopArcadeSound
import com.example.midikaraokeplayer.desktop.audio.DesktopAudioEngine
import com.example.midikaraokeplayer.desktop.audio.DesktopBassMidiSynthesizer
import com.example.midikaraokeplayer.desktop.audio.DesktopButtonVoiceManager
import com.example.midikaraokeplayer.desktop.audio.DesktopMicFxEngine
import com.example.midikaraokeplayer.desktop.audio.DesktopPerformanceRecorder
import com.example.midikaraokeplayer.desktop.audio.DesktopPitchScorer
import com.example.midikaraokeplayer.desktop.audio.DesktopVocalEqPreset
import com.example.midikaraokeplayer.desktop.audio.DesktopVocalPreset
import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge
import com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor
import com.example.midikaraokeplayer.desktop.lyrics.LrcParser
import com.example.midikaraokeplayer.desktop.model.DesktopBattleHelper
import com.example.midikaraokeplayer.desktop.model.DesktopDareEvaluation
import com.example.midikaraokeplayer.desktop.model.DesktopLyricLine
import com.example.midikaraokeplayer.desktop.model.DesktopLyricsData
import com.example.midikaraokeplayer.desktop.model.DesktopRouletteDare
import com.example.midikaraokeplayer.desktop.model.DesktopScoreResult
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import com.example.midikaraokeplayer.desktop.score.DesktopScoreEngine
import com.example.midikaraokeplayer.desktop.score.DuetTurnResolver
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import kotlin.math.pow

/**
 * High-fidelity Desktop MIDI playback and synthesis engine.
 * Powered by DesktopAudioEngine (rust_core SoundFont synth + WASAPI audio output)
 * with real-time key transposition, tempo modulation, melody guide track solo/mute,
 * arcade coin credits, synchronized sweeping lyrics, 3-2-1 countdown, and arcade score celebration.
 */
class DesktopMidiPlayer(
    val scoreEngine: DesktopScoreEngine = DesktopScoreEngine(),
    val pitchScorer: DesktopPitchScorer = DesktopPitchScorer()
) {

    data class State(
        val isPlaying: Boolean = false,
        val currentPositionMs: Long = 0L,
        val durationMs: Long = 0L,
        val currentKey: Int = 0,
        val currentTempo: Int = 0,
        val volume: Float = 1.0f,
        val isMuted: Boolean = false,
        val isMelodyMuted: Boolean = false,
        val isCoinMode: Boolean = false,
        val coinCredits: Int = 0,
        val currentSong: DesktopSongItem? = null,
        val currentSinger: String? = null,
        val lyricsData: DesktopLyricsData = DesktopLyricsData(),
        val activeLine: DesktopLyricLine? = null,
        val nextLine: DesktopLyricLine? = null,
        val sweepProgress: Float = 0f,
        val countdownRemaining: Int = 0,
        val upcomingLineIndex: Int = -1,
        val isCountdownEnabled: Boolean = true,
        val scoreResult: DesktopScoreResult? = null,
        val isScoreVisible: Boolean = false,
        val isSoundFontLoading: Boolean = false,
        val activePartyDare: DesktopRouletteDare? = null
    )

    val crowdRatingManager: DesktopCrowdRatingManager = DesktopCrowdRatingManager()
    val battleVoteManager: DesktopBattleVoteManager = DesktopBattleVoteManager()
    val micFxEngine: DesktopMicFxEngine = DesktopMicFxEngine()
    val buttonVoiceManager: DesktopButtonVoiceManager = DesktopButtonVoiceManager()
    val performanceRecorder: DesktopPerformanceRecorder = DesktopPerformanceRecorder()

    private val _playbackState = MutableStateFlow(State())
    val playbackState: StateFlow<State> = _playbackState.asStateFlow()

    private val _hudMessage = MutableStateFlow<String?>(null)
    val hudMessage: StateFlow<String?> = _hudMessage.asStateFlow()
    private var hudDismissJob: Job? = null

    var activeMelodyChannel: Int = 0
        private set

    var synthEngine: String = "GERVILL"
        private set

    var activeSoundFontPath: String = ""
        private set

    @Volatile
    private var lastLoadedMidiBytes: ByteArray? = null

    val isBassMidiAvailable: Boolean
        get() = DesktopBassMidiSynthesizer.isAvailable

    val isUsingBassMidi: Boolean
        get() = synthEngine == "BASSMIDI" && DesktopBassMidiSynthesizer.isAvailable

    val isSoundFontActive: Boolean
        get() = activeSoundFontPath.isNotBlank() && (isUsingBassMidi || DesktopRustBridge.isRustLoaded)

    val activeSoundFontName: String?
        get() = if (activeSoundFontPath.isNotBlank()) File(activeSoundFontPath).name else null

    val activeInstrumentCount: Int
        get() = when {
            isUsingBassMidi -> {
                val bassCount = DesktopBassMidiSynthesizer.getInstrumentCount()
                if (bassCount > 0) bassCount else DesktopRustBridge.getRustInstrumentCount()
            }
            DesktopRustBridge.isRustLoaded -> DesktopRustBridge.getRustInstrumentCount()
            else -> 0
        }

    val activeSoundFontInstrumentCount: Int
        get() = activeInstrumentCount

    val isWindowsSynthActive: Boolean
        get() = isUsingBassMidi

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var progressJob: Job? = null
    private val pollerStateLock = Any()
    private val pollerEpoch = java.util.concurrent.atomic.AtomicLong(0L)
    private val transportFadeGen = java.util.concurrent.atomic.AtomicLong(0L)
    private val fadeCancelGen = java.util.concurrent.atomic.AtomicLong(0L)
    private val fadeStateLock = Any()
    @Volatile
    private var activeFadeOutGain: Float = -1f
    @Volatile
    var isFadingOut: Boolean = false
        private set
    private var scoreCelebrationJob: Job? = null
    private val isCelebratingScore = java.util.concurrent.atomic.AtomicBoolean(false)

    var onSongFinished: (() -> Unit)? = null
    var onGetActiveSingerName: (() -> String?)? = null
    var onPerformanceCompleted: ((songNumber: Int, title: String, singerName: String?, score: Int) -> Unit)? = null
    var onResolveLyricsDirs: (() -> List<File>)? = null
    var onSongStarted: ((DesktopSongItem) -> Unit)? = null

    var scoreCelebrationDurationMs: Long = 7500L

    /** Smooth song fade-out duration (ms) on stop, pause, cancel, and song skip/switch. */
    @Volatile
    var fadeOutDurationMs: Long = 750L

    /** Smooth song fade-in duration (ms) on resume after pause. */
    @Volatile
    var fadeInDurationMs: Long = 65L

    /** Silent tail drain wait (ms) at zero gain so WASAPI/BASS ring buffers and reverb flush cleanly. */
    @Volatile
    internal var fadeDrainWaitMs: Long = 75L

    @Volatile
    internal var lastFadeOutSteps: List<Float> = emptyList()
        private set

    @Volatile
    internal var lastPlayMidiOnEdt: Boolean? = null
        private set

    @Volatile
    internal var lastPlayMidiThreadName: String? = null
        private set

    var midiReverbLevel: Float = 0.35f
        private set

    var bassBoostDb: Float = 0.0f
        private set

    var softGuideVolume: Float = 0.35f
        private set

    var guideMelodyVolume: Float = 1.0f
        private set

    var melodyGuideMode: String = "AUTO"
        private set

    var isVocalDuckingEnabled: Boolean = true
        private set

    var maxPolyphony: Int = 64
        private set

    @Volatile
    var currentDuckingFactor: Float = 1.0f
        private set

    private var duckingTargetFactor: Float = 1.0f
    private var lastVocalDetectedTimeMs: Long = 0L
    private var lastDuetSampleTimeMs: Long = 0L
    private var lastDuetPitchTsMs: Long = -1L

    private var globalDuetEnabled: Boolean = false
    private var globalDuetP1: String = "Player 1"
    private var globalDuetP2: String = "Player 2"

    var isCountdownEnabled: Boolean = true
        private set

    fun setCountdownEnabled(enabled: Boolean) {
        isCountdownEnabled = enabled
        _playbackState.value = _playbackState.value.copy(
            isCountdownEnabled = enabled,
            countdownRemaining = if (enabled) _playbackState.value.countdownRemaining else 0,
            upcomingLineIndex = if (enabled) _playbackState.value.upcomingLineIndex else -1
        )
    }

    fun setDuetBattleEnabled(enabled: Boolean) {
        scoreEngine.setDuetBattleEnabled(enabled)
        showHudMessage("DUET BATTLE MODE: ${if (enabled) "ON" else "OFF"}")
    }

    fun setDuetPlayerNames(player1Name: String, player2Name: String) {
        scoreEngine.setDuetPlayerNames(player1Name, player2Name)
    }

    fun resetDuetBattleScores() {
        scoreEngine.resetDuetBattleScores()
        showHudMessage("DUET BATTLE SCORES RESET")
    }

    fun setVocalDuckingEnabled(enabled: Boolean) {
        isVocalDuckingEnabled = enabled
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setVocalDuckingEnabled(enabled)
        }
        if (!enabled) {
            duckingTargetFactor = 1.0f
            currentDuckingFactor = 1.0f
        }
        applyCurrentChannelVolumes()
    }

    fun setMicMonitorEnabled(enabled: Boolean): Boolean {
        val active = micFxEngine.setMonitorEnabled(enabled)
        if (enabled && !pitchScorer.micCapture.isActive) {
            pitchScorer.start()
        }
        showHudMessage("MIC MONITOR: ${if (enabled) "ON" else "OFF"}")
        return active
    }

    fun setMicVolume(vol: Float) {
        micFxEngine.micVolume = vol
    }

    fun setEchoLevel(level: Float) {
        micFxEngine.echoLevel = level
    }

    fun setVocalPreset(preset: DesktopVocalPreset, applyDefaultEcho: Boolean = false) {
        micFxEngine.setVocalPreset(preset, applyDefaultEcho)
        showHudMessage("VOCAL PRESET: ${preset.displayName.uppercase()}")
    }

    fun setVocalPreset(rawPreset: String?, applyDefaultEcho: Boolean = false): DesktopVocalPreset {
        val resolved = micFxEngine.setVocalPreset(rawPreset, applyDefaultEcho)
        showHudMessage("VOCAL PRESET: ${resolved.displayName.uppercase()}")
        return resolved
    }

    fun setNoiseGateEnabled(enabled: Boolean) {
        micFxEngine.isNoiseGateEnabled = enabled
    }

    fun setNoiseGateThreshold(threshold: Float) {
        micFxEngine.noiseGateThreshold = threshold
    }

    fun setTonePresenceEnabled(enabled: Boolean) {
        micFxEngine.isTonePresenceEnabled = enabled
    }

    fun setVocalEqBands(lowDb: Float, midDb: Float, highDb: Float) {
        micFxEngine.setVocalEqBands(lowDb, midDb, highDb)
    }

    fun setVocalEqLowDb(db: Float) {
        micFxEngine.setVocalEqLowDb(db)
    }

    fun setVocalEqMidDb(db: Float) {
        micFxEngine.setVocalEqMidDb(db)
    }

    fun setVocalEqHighDb(db: Float) {
        micFxEngine.setVocalEqHighDb(db)
    }

    fun setVocalEqPreset(preset: DesktopVocalEqPreset): DesktopVocalEqPreset {
        val applied = micFxEngine.setVocalEqPreset(preset)
        showHudMessage("VOCAL EQ: ${applied.displayName.uppercase()}")
        return applied
    }

    fun setVocalEqPreset(rawPreset: String?): DesktopVocalEqPreset {
        val applied = micFxEngine.setVocalEqPreset(rawPreset)
        showHudMessage("VOCAL EQ: ${applied.displayName.uppercase()}")
        return applied
    }

    fun resetVocalEq() {
        micFxEngine.resetVocalEq()
        showHudMessage("VOCAL EQ: FLAT (0 dB)")
    }

    fun setKeypadVoiceEnabled(enabled: Boolean) {
        buttonVoiceManager.isEnabled = enabled
        scoreEngine.isDigitVoiceEnabled = enabled
    }

    fun playDigitVoice(digit: Char): Boolean {
        return buttonVoiceManager.playDigit(digit)
    }

    fun startRecording(songTitle: String? = _playbackState.value.currentSong?.title): File? {
        if (!pitchScorer.micCapture.isActive) {
            pitchScorer.start()
        }
        val file = performanceRecorder.startRecording(songTitle)
        if (file != null) {
            showHudMessage("RECORDING STARTED: ${file.name}")
        } else {
            showHudMessage("RECORDING FAILED TO START")
        }
        return file
    }

    fun stopRecording(): File? {
        val file = performanceRecorder.stopRecording()
        if (file != null) {
            showHudMessage("RECORDING SAVED: ${file.name}")
        }
        return file
    }

    fun toggleRecording(): Boolean {
        return if (performanceRecorder.isRecording.get()) {
            stopRecording()
            false
        } else {
            startRecording()
            performanceRecorder.isRecording.get()
        }
    }

    fun setMaxPolyphony(voices: Int): Boolean {
        val clamped = voices.coerceIn(16, 512)
        maxPolyphony = clamped
        val rustOk = if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setMaxPolyphony(clamped)
        } else false
        val bassOk = if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.setMaxPolyphony(clamped)
        } else false
        showHudMessage("MAX POLYPHONY: $clamped VOICES")
        return if (isUsingBassMidi) bassOk else rustOk
    }

    fun triggerAudioPanic(): Boolean {
        val bassOk = if (isUsingBassMidi) {
            DesktopBassMidiSynthesizer.triggerAudioPanic()
        } else false
        val rustOk = if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.triggerAudioPanic()
        } else false
        showHudMessage("AUDIO PANIC: ALL NOTES SILENCED")
        return if (isUsingBassMidi) bassOk else rustOk
    }

    fun getAvailableOutputDevices(): List<String> = DesktopAudioEngine.listOutputDevices()

    fun getActiveOutputDeviceName(): String = DesktopAudioEngine.getActiveOutputDeviceName()

    fun setAudioOutputDevice(deviceName: String): Boolean {
        val cleaned = deviceName.trim()
        val ok = if (isUsingBassMidi) {
            stopProgressPoller()
            DesktopAudioEngine.setOutputDevice(cleaned)
            rebindActiveBassMidiPlayback()
        } else {
            DesktopAudioEngine.setOutputDevice(cleaned)
        }
        if (micFxEngine.isMonitorEnabled) {
            micFxEngine.restartMonitorOutputLine()
        }
        val label = if (cleaned.isBlank()) {
            val active = DesktopAudioEngine.getActiveOutputDeviceName()
            if (active.isNotBlank()) "AUTO ($active)" else "AUTO (SYSTEM DEFAULT)"
        } else {
            cleaned
        }
        showHudMessage("AUDIO OUTPUT: $label")
        return ok
    }

    fun cycleAudioOutputDevice(direction: Int = 1): String {
        val devices = getAvailableOutputDevices()
        val options = listOf("") + devices
        val current = com.example.midikaraokeplayer.desktop.audio.DesktopAudioDeviceHelper.preferredOutputDeviceName
        val curIdx = options.indexOfFirst { it.equals(current, ignoreCase = true) }.let { if (it >= 0) it else 0 }
        val step = if (direction < 0) -1 else 1
        val nextIdx = (curIdx + step + options.size) % options.size
        val nextDevice = options[nextIdx]
        setAudioOutputDevice(nextDevice)
        return nextDevice
    }

    private fun rebindActiveBassMidiPlayback(): Boolean {
        val bytes = lastLoadedMidiBytes
        val st = _playbackState.value
        val hasTrack = bytes != null && (st.currentSong != null || st.isPlaying || st.currentPositionMs > 0L)
        val wasPlaying = st.isPlaying
        val tempoScale = 1.0f + (st.currentTempo * 0.02f)

        if (wasPlaying) stopProgressPoller()
        var reboundPlaying = false
        val result = synchronized(pollerStateLock) {
            val posMs = if (hasTrack) DesktopBassMidiSynthesizer.getPositionMs().coerceAtLeast(st.currentPositionMs) else 0L
            val reinitOk = DesktopBassMidiSynthesizer.reinitialize(44100)
            if (!reinitOk) return@synchronized false
            if (hasTrack) {
                ensureBassSoundFontMounted()
                if (DesktopBassMidiSynthesizer.loadMidiBytes(bytes)) {
                    DesktopBassMidiSynthesizer.setMaxPolyphony(maxPolyphony)
                    DesktopBassMidiSynthesizer.setTranspose(st.currentKey)
                    DesktopBassMidiSynthesizer.setSpeed(tempoScale)
                    applyCurrentChannelVolumes()
                    applyCurrentReverb()
                    if (posMs > 0L) DesktopBassMidiSynthesizer.seekMs(posMs)
                    val actualPos = DesktopBassMidiSynthesizer.getPositionMs().coerceAtLeast(posMs)
                    DesktopAudioEngine.resetBassPositionAnchor(actualPos)
                    reboundPlaying = if (wasPlaying) DesktopBassMidiSynthesizer.play() else false
                }
            }
            true
        }
        if (wasPlaying && reboundPlaying) {
            startProgressPoller()
        } else if (wasPlaying && hasTrack) {
            _playbackState.value = _playbackState.value.copy(isPlaying = false)
        }
        return result
    }

    fun restartAudioStream(): Boolean {
        val ok = if (isUsingBassMidi) {
            rebindActiveBassMidiPlayback()
        } else if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.restartAudioStream()
        } else false
        if (micFxEngine.isMonitorEnabled) {
            micFxEngine.restartMonitorOutputLine()
        }
        showHudMessage(if (ok) "AUDIO STREAM RESTARTED" else "AUDIO STREAM RESTART FAILED")
        return ok
    }

    val scoringDifficulty: String
        get() = pitchScorer.scoringDifficulty

    fun setScoringDifficulty(difficulty: String) {
        pitchScorer.setScoringDifficulty(difficulty)
    }

    init {
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.initialize(44100)
        }
        pitchScorer.micCapture.onRawPcmBuffer = { samples, sampleCount ->
            val needRec = performanceRecorder.isRecording.get()
            val processed = micFxEngine.submitCapturedPcm(
                samples = samples,
                sampleCount = sampleCount,
                returnProcessedCopy = needRec
            )
            if (needRec) {
                performanceRecorder.writePcmData(processed ?: samples, sampleCount)
            }
        }
    }

    /**
     * Applies persistent stage settings to playback engine state and updates native synth engine.
     */
    fun applyStageSettings(settings: com.example.midikaraokeplayer.desktop.model.DesktopStageSettings) {
        isCountdownEnabled = settings.isCountdownEnabled
        _playbackState.value = _playbackState.value.copy(
            volume = settings.masterVolume.coerceIn(0f, 1.5f),
            isCoinMode = settings.isCoinMode,
            isMelodyMuted = (settings.melodyGuideMode == "OFF"),
            isCountdownEnabled = settings.isCountdownEnabled
        )
        midiReverbLevel = settings.midiReverbLevel.coerceIn(0f, 1.0f)
        bassBoostDb = settings.bassBoostDb.coerceIn(0f, 12.0f)
        softGuideVolume = settings.softGuideVolume.coerceIn(0f, 1.0f)
        guideMelodyVolume = settings.guideMelodyVolume.coerceIn(0f, 1.0f)
        melodyGuideMode = if (settings.melodyGuideMode in listOf("OFF", "SOFT", "FULL", "AUTO")) settings.melodyGuideMode else "AUTO"
        isVocalDuckingEnabled = settings.isVocalDuckingEnabled
        maxPolyphony = settings.maxPolyphony.coerceIn(16, 512)
        pitchScorer.setScoringDifficulty(settings.scoringDifficulty)
        micFxEngine.micVolume = settings.micVolume.coerceIn(0f, 1.5f)
        micFxEngine.echoLevel = settings.echoLevel.coerceIn(0f, 1.0f)
        micFxEngine.setVocalPreset(settings.vocalPreset, applyDefaultEcho = false)
        micFxEngine.isNoiseGateEnabled = settings.isNoiseGateEnabled
        micFxEngine.noiseGateThreshold = settings.noiseGateThreshold.coerceIn(0.001f, 0.20f)
        micFxEngine.isTonePresenceEnabled = settings.isTonePresenceEnabled
        micFxEngine.setVocalEqBands(settings.vocalEqLowDb, settings.vocalEqMidDb, settings.vocalEqHighDb)
        micFxEngine.setMonitorEnabled(settings.isMicMonitorEnabled)
        if (!settings.isMicEnabled && pitchScorer.micCapture.isActive) {
            pitchScorer.stop()
        }
        buttonVoiceManager.isEnabled = settings.isKeypadVoiceEnabled
        scoreEngine.isDigitVoiceEnabled = settings.isKeypadVoiceEnabled
        globalDuetEnabled = settings.isDuetBattleEnabled
        globalDuetP1 = settings.duetPlayer1Name
        globalDuetP2 = settings.duetPlayer2Name
        if (!scoreEngine.duetBattleState.value.isTrackBattleOverride) {
            scoreEngine.configureDuetBattle(
                enabled = settings.isDuetBattleEnabled,
                player1Name = settings.duetPlayer1Name,
                player2Name = settings.duetPlayer2Name
            )
        }
        if (settings.synthEngine.isNotBlank()) {
            setSynthEngine(settings.synthEngine)
        }
        val currentPrefOut = com.example.midikaraokeplayer.desktop.audio.DesktopAudioDeviceHelper.preferredOutputDeviceName
        if (!currentPrefOut.equals(settings.audioOutputDeviceName.trim(), ignoreCase = true)) {
            setAudioOutputDevice(settings.audioOutputDeviceName)
        }

        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setMaxPolyphony(maxPolyphony)
        }
        if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.setMaxPolyphony(maxPolyphony)
        }
        applyCurrentChannelVolumes()
        applyCurrentReverb()
        applyCurrentBassBoost()
    }

    /**
     * Applies master volume, guide melody gain, vocal ducking toggle, and melody mute state to active audio engine.
     */
    fun applyCurrentChannelVolumes() {
        val baseMasterVol = if (_playbackState.value.isMuted) 0.0f else _playbackState.value.volume.coerceIn(0f, 1.5f)
        val effectiveGuideVol = when (melodyGuideMode) {
            "OFF" -> 0.0f
            "SOFT" -> (softGuideVolume * guideMelodyVolume).coerceIn(0f, 1.0f)
            else -> guideMelodyVolume.coerceIn(0f, 1.0f)
        }

        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setMasterMusicVolume(baseMasterVol)
            DesktopAudioEngine.setGuideMelodyVolume(effectiveGuideVol)
            DesktopAudioEngine.setMelodyMute(activeMelodyChannel, _playbackState.value.isMelodyMuted)
            DesktopAudioEngine.setVocalDuckingEnabled(isVocalDuckingEnabled)
        }
        if (DesktopBassMidiSynthesizer.isAvailable) {
            val duckedMaster = baseMasterVol * if (isVocalDuckingEnabled) currentDuckingFactor else 1.0f
            DesktopBassMidiSynthesizer.setVolume(duckedMaster)
            DesktopBassMidiSynthesizer.setMelodyControl(
                channel = activeMelodyChannel,
                muted = _playbackState.value.isMelodyMuted,
                guideGain = effectiveGuideVol
            )
        }
    }

    fun applyCurrentReverb() {
        val clamped = midiReverbLevel.coerceIn(0f, 1.0f)
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setMusicReverb(clamped)
        }
        if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.setReverbLevel(clamped)
        }
    }

    fun applyCurrentBassBoost() {
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setBassBoostDb(bassBoostDb.coerceIn(0f, 12.0f))
        }
    }

    /**
     * Loads a custom SoundFont file (.sf2) into active native synth(s).
     */
    fun loadSoundFont(sf2File: File): Boolean {
        if (!sf2File.exists() || sf2File.length() < 100) return false
        val rustLoaded = DesktopAudioEngine.loadSoundFont(sf2File.absolutePath)
        val bassLoaded = if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.loadSoundFont(sf2File)
        } else false
        val loaded = if (isUsingBassMidi) (bassLoaded || rustLoaded) else rustLoaded
        if (loaded) {
            activeSoundFontPath = sf2File.absolutePath
            applyCurrentChannelVolumes()
            val instCount = activeInstrumentCount
            showHudMessage("LOADED $instCount INST — ${sf2File.name}")
        }
        return loaded
    }

    @JvmOverloads
    fun loadSoundFontAsync(
        sf2File: File,
        showHud: Boolean = true,
        onResult: ((Boolean) -> Unit)? = null
    ): java.util.concurrent.CompletableFuture<Boolean> {
        if (!sf2File.exists() || sf2File.length() < 100) {
            onResult?.invoke(false)
            return java.util.concurrent.CompletableFuture.completedFuture(false)
        }
        _playbackState.value = _playbackState.value.copy(isSoundFontLoading = true)
        return DesktopAudioEngine.loadSoundFontAsync(sf2File.absolutePath).thenApply { rustLoaded ->
            val bassLoaded = if (DesktopBassMidiSynthesizer.isAvailable) {
                DesktopBassMidiSynthesizer.loadSoundFont(sf2File)
            } else false
            val loaded = if (isUsingBassMidi) (bassLoaded || rustLoaded) else rustLoaded
            if (loaded) {
                activeSoundFontPath = sf2File.absolutePath
                applyCurrentChannelVolumes()
                if (showHud) {
                    val instCount = activeInstrumentCount
                    showHudMessage("LOADED $instCount INST — ${sf2File.name}")
                }
            }
            _playbackState.value = _playbackState.value.copy(isSoundFontLoading = DesktopAudioEngine.isSoundFontLoading)
            onResult?.invoke(loaded)
            loaded
        }.exceptionally {
            _playbackState.value = _playbackState.value.copy(isSoundFontLoading = DesktopAudioEngine.isSoundFontLoading)
            onResult?.invoke(false)
            false
        }
    }

    fun loadSoundFontBytes(sf2Data: ByteArray, sfName: String = "custom.sf2"): Boolean {
        if (sf2Data.size < 100) return false
        val rustLoaded = DesktopAudioEngine.loadSoundFontBytes(sf2Data)
        val bassLoaded = if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.loadSoundFontBytes(sf2Data, sfName)
        } else false
        val loaded = if (isUsingBassMidi) (bassLoaded || rustLoaded) else rustLoaded
        if (loaded) {
            activeSoundFontPath = sfName
            applyCurrentChannelVolumes()
            showHudMessage("LOADED SOUNDFONT BYTES — $sfName")
        }
        return loaded
    }

    @JvmOverloads
    fun loadSoundFontBytesAsync(
        sf2Data: ByteArray,
        sfName: String = "custom.sf2",
        onResult: ((Boolean) -> Unit)? = null
    ): java.util.concurrent.CompletableFuture<Boolean> {
        if (sf2Data.size < 100) {
            onResult?.invoke(false)
            return java.util.concurrent.CompletableFuture.completedFuture(false)
        }
        _playbackState.value = _playbackState.value.copy(isSoundFontLoading = true)
        return DesktopAudioEngine.loadSoundFontBytesAsync(sf2Data).thenApply { rustLoaded ->
            val bassLoaded = if (DesktopBassMidiSynthesizer.isAvailable) {
                DesktopBassMidiSynthesizer.loadSoundFontBytes(sf2Data, sfName)
            } else false
            val loaded = if (isUsingBassMidi) (bassLoaded || rustLoaded) else rustLoaded
            if (loaded) {
                activeSoundFontPath = sfName
                applyCurrentChannelVolumes()
                showHudMessage("LOADED SOUNDFONT BYTES — $sfName")
            }
            _playbackState.value = _playbackState.value.copy(isSoundFontLoading = DesktopAudioEngine.isSoundFontLoading)
            onResult?.invoke(loaded)
            loaded
        }.exceptionally {
            _playbackState.value = _playbackState.value.copy(isSoundFontLoading = DesktopAudioEngine.isSoundFontLoading)
            onResult?.invoke(false)
            false
        }
    }

    fun resetToDefaultSoundFont(): Boolean {
        activeSoundFontPath = ""
        if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.resetSoundFont()
        }
        showHudMessage("RESTORED DEFAULT GM SOUNDBANK")
        return true
    }

    fun setSynthEngine(engine: String) {
        val sanitized = when (engine.trim().uppercase()) {
            "BASSMIDI", "BASS", "BASSMIDI_HD", "BASSMIDI HD" -> "BASSMIDI"
            "RUSTYSYNTH", "RUST", "RUSTYSYNTH + WASAPI" -> "RUSTYSYNTH"
            "FLUIDSYNTH", "FLUID" -> "FLUIDSYNTH"
            else -> "GERVILL"
        }
        val previous = synthEngine
        if (previous != sanitized) {
            switchLoadedTrackBetweenEngines(previousEngine = previous, targetEngine = sanitized)
        } else {
            synthEngine = sanitized
            DesktopAudioEngine.activeSynthBackend = if (sanitized == "BASSMIDI") {
                DesktopAudioEngine.DesktopSynthBackend.BASSMIDI
            } else {
                DesktopAudioEngine.DesktopSynthBackend.RUSTYSYNTH
            }
        }
    }

    fun toggleSynthEngine(): String {
        val next = if (synthEngine == "BASSMIDI") "RUSTYSYNTH" else "BASSMIDI"
        setSynthEngine(next)
        if (synthEngine == "BASSMIDI") {
            if (DesktopBassMidiSynthesizer.isAvailable) {
                ensureBassSoundFontMounted()
                if (DesktopBassMidiSynthesizer.hasLoadedSoundFont()) {
                    val instCount = DesktopBassMidiSynthesizer.getInstrumentCount()
                    showHudMessage("SYNTH ENGINE: BASSMIDI HD ($instCount INST)")
                } else {
                    showHudMessage("BASSMIDI ACTIVE — SELECT .SF2 SOUNDFONT BANK")
                }
            } else {
                showHudMessage("BASSMIDI DLLS MISSING (libs/x64) — RUSTYSYNTH FALLBACK")
            }
        } else {
            showHudMessage("SYNTH ENGINE: RUSTYSYNTH + WASAPI")
        }
        return synthEngine
    }

    private fun ensureBassSoundFontMounted(): Boolean {
        if (!DesktopBassMidiSynthesizer.isAvailable) return false
        val path = activeSoundFontPath
        if (path.isNotBlank()) {
            if (DesktopBassMidiSynthesizer.activeSoundFontPath == path && DesktopBassMidiSynthesizer.hasLoadedSoundFont()) {
                return true
            }
            val file = File(path)
            if (file.exists() && file.isFile && DesktopBassMidiSynthesizer.loadSoundFont(file)) {
                return true
            }
        }
        if (DesktopBassMidiSynthesizer.hasLoadedSoundFont()) {
            return true
        }
        // Auto-discover default .sf2/.sf3 bank so BASSMIDI never plays silent
        val banks = com.example.midikaraokeplayer.desktop.audio.DesktopSoundFontManager.scanBanks()
        for (bank in banks) {
            val file = File(bank.path)
            if (file.exists() && file.isFile && DesktopBassMidiSynthesizer.loadSoundFont(file)) {
                activeSoundFontPath = file.absolutePath
                return true
            }
        }
        return false
    }

    private fun switchLoadedTrackBetweenEngines(previousEngine: String, targetEngine: String) {
        val bytes = lastLoadedMidiBytes
        val st = _playbackState.value
        val hasSong = bytes != null && (st.currentSong != null || st.isPlaying || st.currentPositionMs > 0L)
        if (!hasSong) {
            synthEngine = targetEngine
            DesktopAudioEngine.activeSynthBackend = if (targetEngine == "BASSMIDI") {
                DesktopAudioEngine.DesktopSynthBackend.BASSMIDI
            } else {
                DesktopAudioEngine.DesktopSynthBackend.RUSTYSYNTH
            }
            return
        }

        val wasPlaying = st.isPlaying
        val tempoScale = 1.0f + (st.currentTempo * 0.02f)

        // Pause the progress poller BEFORE stopping the outgoing audio backend so the poller
        // cannot observe a momentary isPlaying() == false state and end the song prematurely.
        cancelActiveFadeOut()
        stopProgressPoller()
        synchronized(pollerStateLock) {
            val liveOutgoingPosMs = if (previousEngine == "BASSMIDI" && DesktopBassMidiSynthesizer.isAvailable) {
                DesktopBassMidiSynthesizer.getPositionMs().coerceAtLeast(st.currentPositionMs)
            } else {
                DesktopAudioEngine.getPlaybackPositionMs(st.currentPositionMs).coerceAtLeast(st.currentPositionMs)
            }.coerceIn(0L, st.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)

            DesktopAudioEngine.stop()
            if (DesktopBassMidiSynthesizer.isAvailable) {
                DesktopBassMidiSynthesizer.stop()
                DesktopBassMidiSynthesizer.releaseStream()
            }

            synthEngine = targetEngine
            DesktopAudioEngine.activeSynthBackend = if (targetEngine == "BASSMIDI") {
                DesktopAudioEngine.DesktopSynthBackend.BASSMIDI
            } else {
                DesktopAudioEngine.DesktopSynthBackend.RUSTYSYNTH
            }

            var switchedOk = false
            if (isUsingBassMidi) {
                val sfReady = ensureBassSoundFontMounted()
                if (sfReady && DesktopBassMidiSynthesizer.loadMidiBytes(bytes)) {
                    DesktopBassMidiSynthesizer.setMaxPolyphony(maxPolyphony)
                    DesktopBassMidiSynthesizer.setTranspose(st.currentKey)
                    DesktopBassMidiSynthesizer.setSpeed(tempoScale)
                    applyCurrentChannelVolumes()
                    applyCurrentReverb()
                    if (liveOutgoingPosMs > 0L) DesktopBassMidiSynthesizer.seekMs(liveOutgoingPosMs)
                    val actualBassPos = DesktopBassMidiSynthesizer.getPositionMs().coerceAtLeast(liveOutgoingPosMs)
                    DesktopAudioEngine.resetBassPositionAnchor(actualBassPos)
                    switchedOk = if (wasPlaying) DesktopBassMidiSynthesizer.play() else true
                }
                if (!switchedOk) {
                    DesktopBassMidiSynthesizer.stop()
                    DesktopBassMidiSynthesizer.releaseStream()
                    showHudMessage("BASSMIDI SWITCH FAILED — KEEPING RUSTYSYNTH")
                }
            }

            if (!switchedOk && DesktopRustBridge.isRustLoaded && DesktopAudioEngine.loadMidiBytes(bytes)) {
                synthEngine = "RUSTYSYNTH"
                DesktopAudioEngine.activeSynthBackend = DesktopAudioEngine.DesktopSynthBackend.RUSTYSYNTH
                DesktopAudioEngine.setMaxPolyphony(maxPolyphony)
                DesktopAudioEngine.setTranspose(st.currentKey)
                DesktopAudioEngine.setTempoScale(tempoScale)
                applyCurrentChannelVolumes()
                applyCurrentReverb()
                applyCurrentBassBoost()
                if (liveOutgoingPosMs > 0L) DesktopAudioEngine.seekMs(liveOutgoingPosMs)
                val actualRustPos = DesktopAudioEngine.getPositionMs().coerceAtLeast(liveOutgoingPosMs)
                DesktopAudioEngine.resetPositionAnchor(actualRustPos)
                switchedOk = if (wasPlaying) DesktopAudioEngine.play() else true
            }

            val finalPos = if (isUsingBassMidi) {
                DesktopBassMidiSynthesizer.getPositionMs().coerceAtLeast(liveOutgoingPosMs)
            } else {
                DesktopAudioEngine.getPositionMs().coerceAtLeast(liveOutgoingPosMs)
            }
            val (active, next) = st.lyricsData.getActiveAndNextLines(finalPos)
            _playbackState.value = _playbackState.value.copy(
                isPlaying = wasPlaying && switchedOk,
                currentPositionMs = finalPos,
                activeLine = active,
                nextLine = next,
                sweepProgress = active?.getSweepProgress(finalPos) ?: 0f
            )
        }

        if (wasPlaying && _playbackState.value.isPlaying) {
            startProgressPoller()
        }
    }

    /**
     * Plays MIDI bytes directly from memory via active native sequencer (BASSMIDI HD or RustySynth + WASAPI).
     */
    @JvmOverloads
    fun playMidi(
        midiBytes: ByteArray,
        songItem: DesktopSongItem? = null,
        singerName: String? = null,
        battleP1: String? = null,
        battleP2: String? = null,
        dare: DesktopRouletteDare? = null
    ): Boolean {
        lastPlayMidiOnEdt = javax.swing.SwingUtilities.isEventDispatchThread()
        lastPlayMidiThreadName = Thread.currentThread().name
        return try {
            stop(fadeOut = true)
            cancelActiveFadeOut()
            lastLoadedMidiBytes = midiBytes
            crowdRatingManager.resetForNewSong()
            battleVoteManager.resetForNewSong()

            // Extract synchronized lyrics (or companion .lrc) and melody notes
            val lyricsDirs = onResolveLyricsDirs?.invoke() ?: emptyList()
            val parsedLyrics = DesktopLyricsExtractor.loadLyricsForTrack(midiBytes, songItem, lyricsDirs)
            activeMelodyChannel = parsedLyrics.melodyChannel
            if (songItem != null) {
                onSongStarted?.invoke(songItem)
            }

            var durMs = 0L
            var playOk = false
            val tempoScale = 1.0f + (_playbackState.value.currentTempo * 0.02f)
            val attemptedBass = isUsingBassMidi

            if (attemptedBass) {
                val sfReady = ensureBassSoundFontMounted()
                if (sfReady) {
                    val loadedBass = DesktopBassMidiSynthesizer.loadMidiBytes(midiBytes)
                    if (loadedBass) {
                        DesktopBassMidiSynthesizer.setMaxPolyphony(maxPolyphony)
                        DesktopBassMidiSynthesizer.setTranspose(_playbackState.value.currentKey)
                        DesktopBassMidiSynthesizer.setSpeed(tempoScale)
                        applyCurrentChannelVolumes()
                        applyCurrentReverb()
                        DesktopAudioEngine.resetBassPositionAnchor(0L)
                        playOk = DesktopBassMidiSynthesizer.play()
                        durMs = DesktopBassMidiSynthesizer.getDurationMs()
                    }
                } else {
                    showHudMessage("NO .SF2 SOUNDFONT FOR BASSMIDI — USING RUSTYSYNTH")
                }
            }

            if (!playOk && DesktopRustBridge.isRustLoaded) {
                val loadedRust = DesktopAudioEngine.loadMidiBytes(midiBytes)
                if (loadedRust) {
                    DesktopAudioEngine.setTranspose(_playbackState.value.currentKey)
                    DesktopAudioEngine.setTempoScale(tempoScale)
                    applyCurrentChannelVolumes()
                    applyCurrentReverb()
                    applyCurrentBassBoost()
                    playOk = DesktopAudioEngine.play()
                    durMs = DesktopAudioEngine.getDurationMs()
                    if (playOk && attemptedBass) {
                        synthEngine = "RUSTYSYNTH"
                        DesktopAudioEngine.activeSynthBackend = DesktopAudioEngine.DesktopSynthBackend.RUSTYSYNTH
                    }
                }
            }

            if (durMs <= 0L && parsedLyrics.lines.isNotEmpty()) {
                durMs = (parsedLyrics.lines.lastOrNull()?.timestampMs ?: 0L) + 5000L
            }

            applyCurrentChannelVolumes()

            pitchScorer.resetAccumulators()
            pitchScorer.updatePlaybackContext(0L, parsedLyrics, _playbackState.value.currentKey)
            scoreEngine.resetDuetBattleScores()
            lastDuetSampleTimeMs = 0L
            lastDuetPitchTsMs = -1L

            val explicitP1 = battleP1?.trim()?.takeIf { it.isNotBlank() }
            val explicitP2 = battleP2?.trim()?.takeIf { it.isNotBlank() }
            val rawSinger = singerName?.trim()?.ifBlank { null }
                ?: onGetActiveSingerName?.invoke()?.trim()?.ifBlank { null }
            val parsedPair = if (explicitP1 != null && explicitP2 != null) {
                explicitP1 to explicitP2
            } else {
                DesktopBattleHelper.parseBattleSingers(rawSinger)
            }
            val resolvedSinger = when {
                parsedPair != null && rawSinger.isNullOrBlank() -> "${parsedPair.first} vs ${parsedPair.second}"
                parsedPair != null && explicitP1 != null && explicitP2 != null &&
                    DesktopBattleHelper.parseBattleSingers(rawSinger) == null -> "${parsedPair.first} vs ${parsedPair.second}"
                else -> rawSinger
            }
            if (parsedPair != null) {
                scoreEngine.configureTrackBattle(
                    enabled = true,
                    player1Name = parsedPair.first,
                    player2Name = parsedPair.second,
                    isTrackOverride = true
                )
            } else {
                scoreEngine.configureTrackBattle(
                    enabled = globalDuetEnabled,
                    player1Name = globalDuetP1,
                    player2Name = globalDuetP2,
                    isTrackOverride = false
                )
            }

            val (initialCountdown, initialUpcomingIdx) = computePreLyricCountdown(0L, parsedLyrics, isCountdownEnabled)

            _playbackState.value = _playbackState.value.copy(
                isPlaying = playOk,
                currentPositionMs = 0L,
                durationMs = durMs,
                currentSong = songItem,
                currentSinger = resolvedSinger,
                lyricsData = parsedLyrics,
                activeLine = parsedLyrics.lines.firstOrNull(),
                nextLine = parsedLyrics.lines.getOrNull(1),
                sweepProgress = 0f,
                countdownRemaining = initialCountdown,
                upcomingLineIndex = initialUpcomingIdx,
                isCountdownEnabled = isCountdownEnabled,
                isScoreVisible = false,
                scoreResult = null,
                activePartyDare = dare
            )

            startProgressPoller()
            playOk
        } catch (e: Exception) {
            false
        }
    }

    private enum class FadeOutcome {
        SKIPPED,
        COMPLETED,
        SUPERSEDED_BY_FADE_OUT,
        CANCELLED_BY_RESUME_OR_VOLUME
    }

    private fun cancelActiveFadeOut() {
        synchronized(fadeStateLock) {
            fadeCancelGen.incrementAndGet()
            transportFadeGen.incrementAndGet()
            isFadingOut = false
            activeFadeOutGain = -1f
        }
    }

    /**
     * Smoothly tapers active music volume down to 0 over [fadeOutDurationMs] using a perceptual
     * exponential power curve `(1 - t)^2.2` so Stop, Pause, Cancel, and Skip transitions are
     * audibly smooth over both WASAPI/RustySynth ring buffers and BASSMIDI streams (including Bluetooth).
     * Concurrent fade-out calls never jump gain back up to 100%, continuing monotonically from
     * [activeFadeOutGain].
     */
    private fun performSmoothSongFadeOut(): FadeOutcome {
        val durationMs = fadeOutDurationMs.coerceIn(0L, 2500L)
        val st = _playbackState.value
        val baseMasterVol = if (st.isMuted) 0.0f else st.volume.coerceIn(0f, 1.5f)
        val usingBass = isUsingBassMidi && DesktopBassMidiSynthesizer.isAvailable
        val backendPlaying = if (usingBass) {
            DesktopBassMidiSynthesizer.isPlaying()
        } else {
            DesktopRustBridge.isRustLoaded && DesktopAudioEngine.isPlaying()
        }

        val myCancelGen: Long
        val myGen: Long
        val startGain: Float
        val wasAlreadyFading: Boolean
        synchronized(fadeStateLock) {
            wasAlreadyFading = isFadingOut && activeFadeOutGain >= 0f
            if (durationMs <= 0L || (!st.isPlaying && !wasAlreadyFading) || baseMasterVol <= 0.001f || !backendPlaying) {
                isFadingOut = false
                activeFadeOutGain = -1f
                return FadeOutcome.SKIPPED
            }
            myCancelGen = fadeCancelGen.get()
            myGen = transportFadeGen.incrementAndGet()
            startGain = if (wasAlreadyFading) minOf(baseMasterVol, activeFadeOutGain) else baseMasterVol
            isFadingOut = true
            activeFadeOutGain = startGain
        }

        if (startGain <= 0.001f) {
            if (DesktopRustBridge.isRustLoaded) DesktopAudioEngine.setMasterMusicVolume(0.0f)
            if (usingBass) DesktopBassMidiSynthesizer.setTransientOutputVolume(0.0f)
            lastFadeOutSteps = listOf(0.0f)
            return if (fadeCancelGen.get() != myCancelGen) {
                FadeOutcome.CANCELLED_BY_RESUME_OR_VOLUME
            } else if (transportFadeGen.get() != myGen) {
                FadeOutcome.SUPERSEDED_BY_FADE_OUT
            } else {
                FadeOutcome.COMPLETED
            }
        }

        stopProgressPoller()

        val steps = (durationMs / 15L).toInt().coerceIn(5, 60)
        val stepSleepMs = (durationMs / steps).coerceAtLeast(4L)
        val duckFactor = if (isVocalDuckingEnabled) currentDuckingFactor else 1.0f
        val recordedSteps = ArrayList<Float>(steps)

        for (step in 1..steps) {
            if (fadeCancelGen.get() != myCancelGen) {
                lastFadeOutSteps = recordedSteps
                return FadeOutcome.CANCELLED_BY_RESUME_OR_VOLUME
            }
            if (transportFadeGen.get() != myGen) {
                lastFadeOutSteps = recordedSteps
                return FadeOutcome.SUPERSEDED_BY_FADE_OUT
            }

            val progress = step.toFloat() / steps.toFloat()
            val taper = if (step == steps) 0.0f else (1.0f - progress).pow(2.2f).coerceIn(0f, 1f)
            val gain = (startGain * taper).coerceIn(0f, 1.5f)
            synchronized(fadeStateLock) {
                if (fadeCancelGen.get() != myCancelGen) {
                    lastFadeOutSteps = recordedSteps
                    return FadeOutcome.CANCELLED_BY_RESUME_OR_VOLUME
                }
                if (transportFadeGen.get() != myGen) {
                    lastFadeOutSteps = recordedSteps
                    return FadeOutcome.SUPERSEDED_BY_FADE_OUT
                }
                activeFadeOutGain = gain
            }
            recordedSteps.add(gain)

            if (DesktopRustBridge.isRustLoaded) {
                DesktopAudioEngine.setMasterMusicVolume(gain)
            }
            if (usingBass) {
                val bassGain = (gain * duckFactor).coerceIn(0f, 1.5f)
                if (step < steps) {
                    // Use BASS_ChannelSlideAttribute per step so BASS interpolates smoothly between
                    // exponential keyframes instead of cancelling itself via BASS_ChannelSetAttribute.
                    DesktopBassMidiSynthesizer.slideVolumeTo(bassGain, stepSleepMs.toInt())
                } else {
                    DesktopBassMidiSynthesizer.setTransientOutputVolume(0.0f)
                }
            }
            if (step < steps) {
                try {
                    Thread.sleep(stepSleepMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    lastFadeOutSteps = recordedSteps
                    return FadeOutcome.CANCELLED_BY_RESUME_OR_VOLUME
                }
            }
        }
        lastFadeOutSteps = recordedSteps
        return when {
            fadeCancelGen.get() != myCancelGen -> FadeOutcome.CANCELLED_BY_RESUME_OR_VOLUME
            transportFadeGen.get() != myGen -> FadeOutcome.SUPERSEDED_BY_FADE_OUT
            else -> FadeOutcome.COMPLETED
        }
    }

    /**
     * Keeps output gain at zero while WASAPI / BASS ring buffers and RustySynth reverb tails
     * drain silently, then restores saved channel volumes + reverb without a tail pop-back.
     */
    private fun drainSilentlyAndRestoreVolumes(cancelSnapshot: Long) {
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setMasterMusicVolume(0.0f)
            DesktopAudioEngine.setMusicReverb(0.0f)
        }
        if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.setTransientOutputVolume(0.0f)
        }
        val totalWaitMs = fadeDrainWaitMs.coerceIn(0L, 250L)
        var remaining = totalWaitMs
        while (remaining > 0L) {
            if (fadeCancelGen.get() != cancelSnapshot) return
            val slice = remaining.coerceAtMost(15L)
            try {
                Thread.sleep(slice)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
            remaining -= slice
        }
        if (fadeCancelGen.get() != cancelSnapshot) return
        synchronized(fadeStateLock) {
            if (fadeCancelGen.get() != cancelSnapshot) return
            isFadingOut = false
            activeFadeOutGain = -1f
        }
        applyCurrentChannelVolumes()
        applyCurrentReverb()
    }

    @JvmOverloads
    fun pause(fadeOut: Boolean = true) {
        val cancelSnapshot = fadeCancelGen.get()
        val outcome = if (fadeOut) performSmoothSongFadeOut() else FadeOutcome.SKIPPED
        if (outcome == FadeOutcome.CANCELLED_BY_RESUME_OR_VOLUME ||
            outcome == FadeOutcome.SUPERSEDED_BY_FADE_OUT
        ) {
            return
        }
        val didFade = (outcome == FadeOutcome.COMPLETED)
        synchronized(pollerStateLock) {
            stopProgressPoller()
            if (didFade && isUsingBassMidi && DesktopBassMidiSynthesizer.isAvailable) {
                // Brief settle at 0.0f before pausing BASS stream so mixer outputs silent samples cleanly
                try { Thread.sleep(35L) } catch (_: InterruptedException) {}
            }
            if (isUsingBassMidi) {
                DesktopBassMidiSynthesizer.pause()
            } else {
                DesktopAudioEngine.pause()
            }
            _playbackState.value = _playbackState.value.copy(isPlaying = false)
        }
        if (didFade) {
            drainSilentlyAndRestoreVolumes(cancelSnapshot)
        } else {
            synchronized(fadeStateLock) {
                isFadingOut = false
                activeFadeOutGain = -1f
            }
        }
    }

    fun resume() {
        cancelActiveFadeOut()
        val myCancelSnapshot = fadeCancelGen.get()
        val st = _playbackState.value
        val targetMasterVol = if (st.isMuted) 0.0f else st.volume.coerceIn(0f, 1.5f)
        val fadeInMs = fadeInDurationMs.coerceIn(0L, 300L)
        val doFadeIn = fadeInMs > 0L && targetMasterVol > 0.001f

        val resumed = synchronized(pollerStateLock) {
            applyCurrentReverb()
            applyCurrentBassBoost()
            if (doFadeIn) {
                if (DesktopRustBridge.isRustLoaded) {
                    DesktopAudioEngine.setMasterMusicVolume(0.0f)
                }
                if (DesktopBassMidiSynthesizer.isAvailable) {
                    DesktopBassMidiSynthesizer.setTransientOutputVolume(0.0f)
                }
            } else {
                applyCurrentChannelVolumes()
            }
            val ok = if (isUsingBassMidi) {
                DesktopAudioEngine.resetBassPositionAnchor(DesktopBassMidiSynthesizer.getPositionMs().coerceAtLeast(0L))
                DesktopBassMidiSynthesizer.play(restoreSavedVolume = !doFadeIn)
            } else {
                DesktopAudioEngine.play()
            }
            if (ok) {
                _playbackState.value = _playbackState.value.copy(isPlaying = true)
            }
            ok
        }

        if (resumed) {
            if (doFadeIn) {
                val steps = (fadeInMs / 15L).toInt().coerceIn(3, 12)
                val stepSleepMs = (fadeInMs / steps).coerceAtLeast(4L)
                val duckFactor = if (isVocalDuckingEnabled) currentDuckingFactor else 1.0f
                for (step in 1..steps) {
                    if (fadeCancelGen.get() != myCancelSnapshot) return
                    val frac = step.toFloat() / steps.toFloat()
                    val g = (targetMasterVol * frac).coerceIn(0f, 1.5f)
                    if (DesktopRustBridge.isRustLoaded) {
                        DesktopAudioEngine.setMasterMusicVolume(g)
                    }
                    if (isUsingBassMidi && DesktopBassMidiSynthesizer.isAvailable) {
                        val bg = (g * duckFactor).coerceIn(0f, 1.5f)
                        if (step < steps) {
                            DesktopBassMidiSynthesizer.slideVolumeTo(bg, stepSleepMs.toInt())
                        } else {
                            DesktopBassMidiSynthesizer.setTransientOutputVolume(bg)
                        }
                    }
                    if (step < steps) {
                        try { Thread.sleep(stepSleepMs) } catch (_: InterruptedException) { break }
                    }
                }
            }
            if (fadeCancelGen.get() == myCancelSnapshot) {
                applyCurrentChannelVolumes()
            }
            startProgressPoller()
        } else {
            applyCurrentChannelVolumes()
        }
    }

    @JvmOverloads
    fun stop(fadeOut: Boolean = true) {
        isCelebratingScore.set(false)
        scoreCelebrationJob?.cancel()
        scoreCelebrationJob = null
        val cancelSnapshot: Long
        val outcome: FadeOutcome
        if (fadeOut) {
            cancelSnapshot = fadeCancelGen.get()
            outcome = performSmoothSongFadeOut()
            if (outcome == FadeOutcome.CANCELLED_BY_RESUME_OR_VOLUME ||
                outcome == FadeOutcome.SUPERSEDED_BY_FADE_OUT
            ) {
                return
            }
        } else {
            cancelActiveFadeOut()
            cancelSnapshot = fadeCancelGen.get()
            outcome = FadeOutcome.SKIPPED
        }
        val didFade = (outcome == FadeOutcome.COMPLETED)
        synchronized(pollerStateLock) {
            stopProgressPoller()
            lastLoadedMidiBytes = null
            if (didFade && isUsingBassMidi && DesktopBassMidiSynthesizer.isAvailable) {
                try { Thread.sleep(35L) } catch (_: InterruptedException) {}
            }
            DesktopAudioEngine.stop()
            if (DesktopRustBridge.isRustLoaded && didFade) {
                DesktopAudioEngine.triggerAudioPanic()
            }
            if (DesktopBassMidiSynthesizer.isAvailable) {
                DesktopBassMidiSynthesizer.stop()
                DesktopBassMidiSynthesizer.releaseStream()
            }
            scoreEngine.configureTrackBattle(
                enabled = globalDuetEnabled,
                player1Name = globalDuetP1,
                player2Name = globalDuetP2,
                isTrackOverride = false
            )
            _playbackState.value = _playbackState.value.copy(
                isPlaying = false,
                currentPositionMs = 0L,
                countdownRemaining = 0,
                upcomingLineIndex = -1,
                sweepProgress = 0f,
                isScoreVisible = false,
                scoreResult = null,
                currentSong = null,
                currentSinger = null,
                activePartyDare = null
            )
        }
        if (didFade) {
            drainSilentlyAndRestoreVolumes(cancelSnapshot)
        } else {
            synchronized(fadeStateLock) {
                isFadingOut = false
                activeFadeOutGain = -1f
            }
            applyCurrentChannelVolumes()
            applyCurrentReverb()
        }
    }

    /**
     * Cancels the currently active song with a smooth fade-out.
     */
    @JvmOverloads
    fun cancelSong(showHud: Boolean = true): Boolean {
        val hadActive = _playbackState.value.isPlaying || _playbackState.value.currentSong != null
        stop(fadeOut = true)
        if (hadActive && showHud) {
            showHudMessage("SONG CANCELLED")
        }
        return hadActive
    }

    fun seek(positionMs: Long) {
        val clampedMs = positionMs.coerceIn(0L, _playbackState.value.durationMs.coerceAtLeast(0L))
        if (isUsingBassMidi) {
            DesktopBassMidiSynthesizer.seekMs(clampedMs)
            DesktopAudioEngine.resetBassPositionAnchor(DesktopBassMidiSynthesizer.getPositionMs().coerceAtLeast(0L))
        } else {
            DesktopAudioEngine.seekMs(clampedMs)
        }
        val lyrics = _playbackState.value.lyricsData
        val (active, next) = lyrics.getActiveAndNextLines(clampedMs)
        val sweep = active?.getSweepProgress(clampedMs) ?: 0f
        val (countdown, upcomingIdx) = computePreLyricCountdown(clampedMs, lyrics, isCountdownEnabled)
        pitchScorer.updatePlaybackContext(clampedMs, lyrics, _playbackState.value.currentKey)
        _playbackState.value = _playbackState.value.copy(
            currentPositionMs = clampedMs,
            activeLine = active,
            nextLine = next,
            sweepProgress = sweep,
            countdownRemaining = countdown,
            upcomingLineIndex = upcomingIdx
        )
    }

    /**
     * Loads an external `.lrc` file for the currently active song while preserving MIDI melody notes.
     */
    fun loadExternalLrc(file: File): Result<DesktopLyricsData> {
        return runCatching {
            val parsed = LrcParser.parseFile(file)
            if (!parsed.hasLyrics) {
                throw IllegalArgumentException("The selected .lrc file does not contain valid synchronized lyrics.")
            }
            val current = _playbackState.value
            val merged = parsed.copy(
                melodyNotes = current.lyricsData.melodyNotes,
                melodyChannel = current.lyricsData.melodyChannel
            )
            val posMs = current.currentPositionMs
            val (active, next) = merged.getActiveAndNextLines(posMs)
            val sweep = active?.getSweepProgress(posMs) ?: 0f
            val (countdown, upcomingIdx) = computePreLyricCountdown(posMs, merged, isCountdownEnabled)
            pitchScorer.updatePlaybackContext(posMs, merged, current.currentKey)
            _playbackState.value = current.copy(
                lyricsData = merged,
                activeLine = active,
                nextLine = next,
                sweepProgress = sweep,
                countdownRemaining = countdown,
                upcomingLineIndex = upcomingIdx
            )
            showHudMessage("LOADED .LRC: ${file.name}")
            merged
        }
    }

    private fun stopSequencerForCelebration() {
        stopProgressPoller()
        val cancelSnapshot = fadeCancelGen.get()
        val outcome = performSmoothSongFadeOut()
        DesktopAudioEngine.stop()
        if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.stop()
        }
        if (outcome == FadeOutcome.COMPLETED) {
            drainSilentlyAndRestoreVolumes(cancelSnapshot)
        } else {
            applyCurrentChannelVolumes()
        }
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            currentPositionMs = 0L,
            countdownRemaining = 0,
            upcomingLineIndex = -1,
            sweepProgress = 0f
        )
    }

    fun silenceAllChannels() {
        if (DesktopRustBridge.isRustLoaded) {
            for (ch in 0 until 16) {
                DesktopAudioEngine.setMelodyMute(ch, true)
            }
        }
        if (DesktopBassMidiSynthesizer.isAvailable) {
            for (ch in 0 until 16) {
                DesktopBassMidiSynthesizer.setChannelMute(ch, true)
            }
        }
    }

    fun silenceChannel(ch: Int) {
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setMelodyMute(ch, true)
        }
        if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.setChannelMute(ch, true)
        }
    }

    fun setKey(semitones: Int) {
        val clamped = semitones.coerceIn(-6, 6)
        if (_playbackState.value.currentKey != clamped) {
            _playbackState.value = _playbackState.value.copy(currentKey = clamped)
            DesktopAudioEngine.setTranspose(clamped)
            if (DesktopBassMidiSynthesizer.isAvailable) {
                DesktopBassMidiSynthesizer.setTranspose(clamped)
            }
            pitchScorer.updatePlaybackContext(_playbackState.value.currentPositionMs, _playbackState.value.lyricsData, clamped)
            val sign = if (clamped > 0) "+$clamped" else if (clamped < 0) "$clamped" else "ORIGINAL (0)"
            showHudMessage("KEY TRANSPOSE: $sign")
        }
    }

    fun setTempo(tempoOffset: Int) {
        val clamped = tempoOffset.coerceIn(-20, 20)
        _playbackState.value = _playbackState.value.copy(currentTempo = clamped)
        val factor = 1.0f + (clamped * 0.02f)
        DesktopAudioEngine.setTempoScale(factor)
        if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.setSpeed(factor)
        }
        val pct = clamped * 2
        val sign = if (pct > 0) "+$pct%" else if (pct < 0) "$pct%" else "STANDARD (0%)"
        showHudMessage("TEMPO: $sign")
    }

    fun setMelodyMute(muted: Boolean) {
        _playbackState.value = _playbackState.value.copy(isMelodyMuted = muted)
        DesktopAudioEngine.setMelodyMute(activeMelodyChannel, muted)
        applyCurrentChannelVolumes()
        showHudMessage("MELODY GUIDE: ${if (muted) "MUTED (SOLO)" else "ENABLED (GUIDE)"}")
    }

    fun toggleMelodyMute(): Boolean {
        val newMuted = !_playbackState.value.isMelodyMuted
        setMelodyMute(newMuted)
        return newMuted
    }

    fun setCoinMode(enabled: Boolean) {
        _playbackState.value = _playbackState.value.copy(isCoinMode = enabled)
        showHudMessage("MODE: ${if (enabled) "COIN OPERATED (1 CREDIT / SONG)" else "FREEPLAY"}")
    }

    fun insertCoin(amount: Int = 1) {
        val newCredits = (_playbackState.value.coinCredits + amount).coerceAtLeast(0)
        _playbackState.value = _playbackState.value.copy(coinCredits = newCredits)
        DesktopArcadeSound.playCoinChime()
        showHudMessage("$amount CREDIT${if (amount > 1) "S" else ""} ADDED! (TOTAL: $newCredits)")
    }

    fun canPlayOrReserve(): Boolean {
        if (!_playbackState.value.isCoinMode) return true
        return _playbackState.value.coinCredits > 0
    }

    fun consumeCreditIfRequired(): Boolean {
        if (!_playbackState.value.isCoinMode) return true
        if (_playbackState.value.coinCredits > 0) {
            val rem = _playbackState.value.coinCredits - 1
            _playbackState.value = _playbackState.value.copy(coinCredits = rem)
            showHudMessage("1 CREDIT CONSUMED (REMAINING: $rem)")
            return true
        } else {
            DesktopArcadeSound.playBuzzerTone()
            showHudMessage("INSERT COIN TO SING! (0 CREDITS)")
            return false
        }
    }

    fun showHudMessage(msg: String) {
        _hudMessage.value = msg
        hudDismissJob?.cancel()
        hudDismissJob = scope.launch {
            delay(2400)
            if (_hudMessage.value == msg) {
                _hudMessage.value = null
            }
        }
    }

    fun setVolume(vol: Float) {
        cancelActiveFadeOut()
        val clamped = vol.coerceIn(0f, 1.5f)
        _playbackState.value = _playbackState.value.copy(
            volume = clamped,
            isMuted = if (clamped > 0.001f) false else _playbackState.value.isMuted
        )
        applyCurrentChannelVolumes()
    }

    fun setMasterMuted(muted: Boolean) {
        cancelActiveFadeOut()
        _playbackState.value = _playbackState.value.copy(isMuted = muted)
        applyCurrentChannelVolumes()
        showHudMessage(if (muted) "MASTER AUDIO: MUTED" else "MASTER AUDIO: UNMUTED (${(_playbackState.value.volume * 100).toInt()}%)")
    }

    fun toggleMasterMute(): Boolean {
        val nextMuted = !_playbackState.value.isMuted
        setMasterMuted(nextMuted)
        return nextMuted
    }

    fun setMasterMusicVolume(gain: Float) {
        setVolume(gain)
    }

    fun setGuideMelodyVolume(gain: Float) {
        guideMelodyVolume = gain.coerceIn(0f, 1.0f)
        applyCurrentChannelVolumes()
    }

    fun setReverbLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1.0f)
        midiReverbLevel = clamped
        applyCurrentReverb()
    }

    fun setBassBoostDb(db: Float) {
        bassBoostDb = db.coerceIn(0f, 12.0f)
        applyCurrentBassBoost()
    }

    fun setSoftGuideVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1.0f)
        softGuideVolume = clamped
        applyCurrentChannelVolumes()
    }

    fun setMelodyGuideMode(mode: String, softVol: Float = softGuideVolume) {
        melodyGuideMode = if (mode in listOf("OFF", "SOFT", "FULL", "AUTO")) mode else "AUTO"
        softGuideVolume = softVol.coerceIn(0f, 1.0f)
        val isMuted = (melodyGuideMode == "OFF")
        _playbackState.value = _playbackState.value.copy(isMelodyMuted = isMuted)
        DesktopAudioEngine.setMelodyMute(activeMelodyChannel, isMuted)
        applyCurrentChannelVolumes()
        showHudMessage("MELODY GUIDE: $melodyGuideMode")
    }

    fun cycleMelodyGuideMode(): String {
        val modes = listOf("OFF", "SOFT", "FULL", "AUTO")
        val curIdx = modes.indexOf(melodyGuideMode).let { if (it >= 0) it else 3 }
        val nextMode = modes[(curIdx + 1) % modes.size]
        setMelodyGuideMode(nextMode, softGuideVolume)
        return nextMode
    }

    fun setMelodyChannelVolume(vol: Float) {
        setSoftGuideVolume(vol)
    }

    fun triggerScoreCelebration() {
        if (!isCelebratingScore.compareAndSet(false, true)) return
        scoreCelebrationJob?.cancel()
        stopSequencerForCelebration()
        val vocalScore = pitchScorer.computeFinalPerformanceScore()
        val baseResult = scoreEngine.evaluateScore(vocalScore)
        val duet = scoreEngine.duetBattleState.value
        val battleMatch = if (duet.isEnabled) {
            val s1Base = if (duet.player1VoicedFrames > 0) duet.player1Score else baseResult.score
            val s2Base = if (duet.player2VoicedFrames > 0) duet.player2Score else baseResult.score
            DesktopBattleHelper.calculateBattleMatch(
                singer1 = duet.player1Name,
                singer2 = duet.player2Name,
                baseScore = baseResult.score,
                votes1 = battleVoteManager.votes1,
                votes2 = battleVoteManager.votes2,
                score1Base = s1Base,
                score2Base = s2Base
            )
        } else {
            null
        }
        val dareEval = _playbackState.value.activePartyDare?.let {
            DesktopDareEvaluation.evaluate(baseResult.score, it)
        }
        val result = baseResult.copy(
            battleMatch = battleMatch,
            dareEvaluation = dareEval
        )
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            isScoreVisible = true,
            scoreResult = result
        )

        // Save genuine performance score to Hall of Fame
        if (vocalScore != null) {
            val song = _playbackState.value.currentSong
            val singer = _playbackState.value.currentSinger ?: onGetActiveSingerName?.invoke()
            if (song != null) {
                com.example.midikaraokeplayer.desktop.model.DesktopHallOfFameManager.saveRecord(
                    songNumber = song.songNumber,
                    songTitle = song.title,
                    singerName = singer,
                    score = vocalScore
                )
                onPerformanceCompleted?.invoke(song.songNumber, song.title, singer ?: "Guest Singer", vocalScore)
            }
        }
        scoreCelebrationJob = scope.launch {
            try {
                val delayMs = scoreCelebrationDurationMs.coerceAtLeast(0L)
                if (delayMs > 0L) {
                    delay(delayMs)
                }
                if (!isActive || !isCelebratingScore.compareAndSet(true, false)) return@launch
                scoreEngine.configureTrackBattle(
                    enabled = globalDuetEnabled,
                    player1Name = globalDuetP1,
                    player2Name = globalDuetP2,
                    isTrackOverride = false
                )
                _playbackState.value = _playbackState.value.copy(
                    isScoreVisible = false,
                    currentSong = null,
                    currentSinger = null,
                    activePartyDare = null
                )
                onSongFinished?.invoke()
            } catch (_: CancellationException) {
                isCelebratingScore.set(false)
            }
        }
    }

    fun close() {
        performanceRecorder.close()
        micFxEngine.close()
        buttonVoiceManager.close()
        stop(fadeOut = false)
        DesktopAudioEngine.shutdown()
        pitchScorer.stop()
        scope.cancel()
    }

    private fun startProgressPoller() {
        stopProgressPoller()
        val epoch = pollerEpoch.incrementAndGet()
        progressJob = scope.launch {
            while (isActive && pollerEpoch.get() == epoch) {
                val usingBass = isUsingBassMidi
                val isPlaying = if (usingBass) {
                    DesktopBassMidiSynthesizer.isPlaying()
                } else {
                    DesktopAudioEngine.isPlaying()
                }
                val posMs = (if (usingBass) {
                    DesktopBassMidiSynthesizer.getPositionMs()
                } else {
                    DesktopAudioEngine.getPositionMs()
                }).coerceAtLeast(0L)
                val durMs = (if (usingBass) {
                    DesktopBassMidiSynthesizer.getDurationMs()
                } else {
                    DesktopAudioEngine.getDurationMs()
                }).let {
                    if (it > 0L) it else _playbackState.value.durationMs
                }

                if (isPlaying) {
                    val lyrics = _playbackState.value.lyricsData
                    val livePitchPosMs = DesktopAudioEngine.getPlaybackPositionMs(posMs)
                    pitchScorer.updatePlaybackContext(livePitchPosMs, lyrics, _playbackState.value.currentKey)

                    // Real-time vocal ducking smoothing
                    if (isVocalDuckingEnabled) {
                        val isSinging = pitchScorer.scoreState.value.isSinging
                        val now = System.currentTimeMillis()
                        if (isSinging) {
                            lastVocalDetectedTimeMs = now
                            duckingTargetFactor = 0.88f
                        } else if (now - lastVocalDetectedTimeMs > 400L) {
                            duckingTargetFactor = 1.0f
                        }

                        val diff = duckingTargetFactor - currentDuckingFactor
                        if (kotlin.math.abs(diff) > 0.005f) {
                            currentDuckingFactor += diff * 0.25f
                            applyCurrentChannelVolumes()
                        } else if (currentDuckingFactor != duckingTargetFactor) {
                            currentDuckingFactor = duckingTargetFactor
                            applyCurrentChannelVolumes()
                        }
                    }

                    val (active, next) = lyrics.getActiveAndNextLines(posMs)
                    val sweep = active?.getSweepProgress(posMs) ?: 0f

                    val (countdown, upcomingIdx) = computePreLyricCountdown(posMs, lyrics, isCountdownEnabled)

                    if (scoreEngine.duetBattleState.value.isEnabled) {
                        val activeIdx = when {
                            active != null -> lyrics.lines.indexOf(active).coerceAtLeast(0)
                            upcomingIdx >= 0 -> upcomingIdx
                            else -> 0
                        }
                        val turn = DuetTurnResolver.resolveTurn(lyrics.lines, activeIdx, posMs)
                        scoreEngine.setActiveDuetTurn(turn)

                        val scoreState = pitchScorer.scoreState.value
                        val latestPitchTs = pitchScorer.getPitchHistorySnapshot().lastOrNull()?.timestampMs
                        val nowMs = System.currentTimeMillis()
                        if (scoreState.isSinging && scoreState.rating != null &&
                            ((latestPitchTs != null && latestPitchTs != lastDuetPitchTsMs) || (nowMs - lastDuetSampleTimeMs >= 100L))
                        ) {
                            if (latestPitchTs != null) lastDuetPitchTsMs = latestPitchTs
                            lastDuetSampleTimeMs = nowMs
                            scoreEngine.recordDuetPitchSample(turn, scoreState.rating, pitchScorer.scoringDifficulty)
                        }
                    }

                    synchronized(pollerStateLock) {
                        val stillPlaying = if (isUsingBassMidi) {
                            DesktopBassMidiSynthesizer.isPlaying()
                        } else {
                            DesktopAudioEngine.isPlaying()
                        }
                        if (isActive && pollerEpoch.get() == epoch && stillPlaying) {
                            _playbackState.value = _playbackState.value.copy(
                                currentPositionMs = posMs,
                                durationMs = durMs,
                                isPlaying = true,
                                activeLine = active,
                                nextLine = next,
                                sweepProgress = sweep,
                                countdownRemaining = countdown,
                                upcomingLineIndex = upcomingIdx,
                                isCountdownEnabled = isCountdownEnabled
                            )
                        }
                    }
                } else if (
                    pollerEpoch.get() == epoch &&
                    _playbackState.value.isPlaying &&
                    (_playbackState.value.currentPositionMs > 1500L || (usingBass && DesktopBassMidiSynthesizer.isComplete()))
                ) {
                    triggerScoreCelebration()
                    break
                }
                delay(20)
            }
        }
    }

    private fun stopProgressPoller() {
        pollerEpoch.incrementAndGet()
        progressJob?.cancel()
        progressJob = null
    }

    companion object {
        const val LONG_INSTRUMENTAL_BREAK_MS = 8000L
        const val COUNTDOWN_WINDOW_MS = 3000L

        /**
         * Computes the 3-2-1 pre-lyric countdown step and upcoming line index.
         * Triggers 3-2-1 during the final 3 seconds before the first lyric line starts,
         * and after long instrumental breaks (> 8 seconds before the next lyric line).
         */
        fun computePreLyricCountdown(
            posMs: Long,
            lyrics: DesktopLyricsData,
            isCountdownEnabled: Boolean = true
        ): Pair<Int, Int> {
            if (!isCountdownEnabled || lyrics.lines.isEmpty()) return 0 to -1
            val lines = lyrics.lines

            // 1. Pre-first-line intro countdown
            val firstLine = lines[0]
            if (posMs < firstLine.timestampMs) {
                val gapToFirst = firstLine.timestampMs - posMs
                if (gapToFirst in 1L..COUNTDOWN_WINDOW_MS) {
                    val step = (((gapToFirst - 1L) / 1000L) + 1L).toInt().coerceIn(1, 3)
                    return step to 0
                }
                return 0 to -1
            }

            // 2. Long instrumental break countdown (> 8000 ms between prev line end and next line start)
            for (i in 1 until lines.size) {
                val prevLine = lines[i - 1]
                val nextLine = lines[i]
                val prevEndMs = prevLine.endTimestampMs.coerceAtLeast(prevLine.timestampMs)
                if (posMs <= prevEndMs) return 0 to -1
                if (posMs < nextLine.timestampMs) {
                    val breakDurationMs = nextLine.timestampMs - prevEndMs
                    if (breakDurationMs > LONG_INSTRUMENTAL_BREAK_MS) {
                        val gapToNext = nextLine.timestampMs - posMs
                        if (gapToNext in 1L..COUNTDOWN_WINDOW_MS) {
                            val step = (((gapToNext - 1L) / 1000L) + 1L).toInt().coerceIn(1, 3)
                            return step to i
                        }
                    }
                    return 0 to -1
                }
            }

            return 0 to -1
        }
    }
}
