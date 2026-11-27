package com.example.midikaraokeplayer.desktop.player

import com.example.midikaraokeplayer.desktop.audio.DesktopArcadeSound
import com.example.midikaraokeplayer.desktop.audio.DesktopAudioEngine
import com.example.midikaraokeplayer.desktop.audio.DesktopPitchScorer
import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge
import com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricsExtractor
import com.example.midikaraokeplayer.desktop.model.DesktopLyricLine
import com.example.midikaraokeplayer.desktop.model.DesktopLyricsData
import com.example.midikaraokeplayer.desktop.model.DesktopScoreResult
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import com.example.midikaraokeplayer.desktop.score.DesktopScoreEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * High-fidelity Desktop MIDI playback and synthesis engine.
 * Powered by DesktopAudioEngine (rust_core SoundFont synth + WASAPI audio output)
 * with real-time key transposition, tempo modulation, melody guide track solo/mute,
 * arcade coin credits, synchronized sweeping lyrics, 4-3-2-1 countdown, and arcade score celebration.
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
        val lyricsData: DesktopLyricsData = DesktopLyricsData(),
        val activeLine: DesktopLyricLine? = null,
        val nextLine: DesktopLyricLine? = null,
        val sweepProgress: Float = 0f,
        val countdownRemaining: Int = 0,
        val scoreResult: DesktopScoreResult? = null,
        val isScoreVisible: Boolean = false
    )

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

    val isSoundFontActive: Boolean
        get() = DesktopRustBridge.isRustLoaded && activeSoundFontPath.isNotBlank()

    val activeSoundFontName: String?
        get() = if (activeSoundFontPath.isNotBlank()) File(activeSoundFontPath).name else null

    val activeInstrumentCount: Int
        get() = if (DesktopRustBridge.isRustLoaded) DesktopRustBridge.getRustInstrumentCount() else 0

    val activeSoundFontInstrumentCount: Int
        get() = if (DesktopRustBridge.isRustLoaded) DesktopRustBridge.getRustInstrumentCount() else 0

    val isWindowsSynthActive: Boolean
        get() = false

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var progressJob: Job? = null
    private var scoreCelebrationJob: Job? = null
    private val isCelebratingScore = java.util.concurrent.atomic.AtomicBoolean(false)

    var onSongFinished: (() -> Unit)? = null
    var onGetActiveSingerName: (() -> String?)? = null
    var onPerformanceCompleted: ((songNumber: Int, title: String, singerName: String?, score: Int) -> Unit)? = null

    var scoreCelebrationDurationMs: Long = 7500L

    @Volatile
    internal var lastPlayMidiOnEdt: Boolean? = null
        private set

    @Volatile
    internal var lastPlayMidiThreadName: String? = null
        private set

    var midiReverbLevel: Float = 0.35f
        private set

    var softGuideVolume: Float = 0.35f
        private set

    var melodyGuideMode: String = "AUTO"
        private set

    var isVocalDuckingEnabled: Boolean = true
        private set

    @Volatile
    var currentDuckingFactor: Float = 1.0f
        private set

    private var duckingTargetFactor: Float = 1.0f
    private var lastVocalDetectedTimeMs: Long = 0L

    fun setVocalDuckingEnabled(enabled: Boolean) {
        isVocalDuckingEnabled = enabled
        if (!enabled) {
            duckingTargetFactor = 1.0f
            currentDuckingFactor = 1.0f
            applyCurrentChannelVolumes()
        }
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
    }

    /**
     * Applies persistent stage settings to playback engine state and updates native synth engine.
     */
    fun applyStageSettings(settings: com.example.midikaraokeplayer.desktop.model.DesktopStageSettings) {
        _playbackState.value = _playbackState.value.copy(
            volume = settings.masterVolume.coerceIn(0f, 1.5f),
            isCoinMode = settings.isCoinMode,
            isMelodyMuted = (settings.melodyGuideMode == "OFF")
        )
        midiReverbLevel = settings.midiReverbLevel.coerceIn(0f, 1.0f)
        softGuideVolume = settings.softGuideVolume.coerceIn(0f, 1.0f)
        melodyGuideMode = if (settings.melodyGuideMode in listOf("OFF", "SOFT", "FULL", "AUTO")) settings.melodyGuideMode else "AUTO"
        isVocalDuckingEnabled = settings.isVocalDuckingEnabled
        pitchScorer.setScoringDifficulty(settings.scoringDifficulty)
        if (settings.synthEngine.isNotBlank()) {
            setSynthEngine(settings.synthEngine)
        }

        applyCurrentChannelVolumes()
    }

    /**
     * Applies master volume and melody mute state directly to DesktopAudioEngine.
     */
    fun applyCurrentChannelVolumes() {
        val baseMasterVol = _playbackState.value.volume.coerceIn(0f, 1.5f)
        val duckedMasterVol = if (isVocalDuckingEnabled) (baseMasterVol * currentDuckingFactor) else baseMasterVol

        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setVolume(duckedMasterVol)
            DesktopAudioEngine.setMelodyMute(activeMelodyChannel, _playbackState.value.isMelodyMuted)
        }
    }

    fun applyCurrentReverb() {
        // Preserved for settings consistency
    }

    /**
     * Loads a custom SoundFont file (.sf2) into DesktopAudioEngine native synth.
     */
    fun loadSoundFont(sf2File: File): Boolean {
        if (!sf2File.exists() || sf2File.length() < 100) return false
        val loaded = DesktopAudioEngine.loadSoundFont(sf2File.absolutePath)
        if (loaded) {
            activeSoundFontPath = sf2File.absolutePath
            applyCurrentChannelVolumes()
            val instCount = activeInstrumentCount
            showHudMessage("🎹 LOADED $instCount INST — ${sf2File.name}")
        }
        return loaded
    }

    fun loadSoundFontBytes(sf2Data: ByteArray, sfName: String = "custom.sf2"): Boolean {
        if (sf2Data.size < 100) return false
        val loaded = DesktopAudioEngine.loadSoundFontBytes(sf2Data)
        if (loaded) {
            activeSoundFontPath = sfName
            showHudMessage("🎹 LOADED SOUNDFONT BYTES — $sfName")
        }
        return loaded
    }

    fun resetToDefaultSoundFont(): Boolean {
        activeSoundFontPath = ""
        showHudMessage("🎹 RESTORED DEFAULT GM SOUNDBANK")
        return true
    }

    fun setSynthEngine(engine: String) {
        val sanitized = when (engine.trim().uppercase()) {
            "BASSMIDI", "BASS" -> "BASSMIDI"
            "FLUIDSYNTH", "FLUID" -> "FLUIDSYNTH"
            else -> "GERVILL"
        }
        synthEngine = sanitized
    }

    /**
     * Plays MIDI bytes directly from memory via DesktopAudioEngine native sequencer.
     */
    fun playMidi(midiBytes: ByteArray, songItem: DesktopSongItem? = null): Boolean {
        lastPlayMidiOnEdt = javax.swing.SwingUtilities.isEventDispatchThread()
        lastPlayMidiThreadName = Thread.currentThread().name
        return try {
            stop()

            // Extract synchronized lyrics and melody notes from MIDI bytes
            val parsedLyrics = DesktopLyricsExtractor.parseMidiBytes(midiBytes)
            activeMelodyChannel = parsedLyrics.melodyChannel

            var durMs = 0L
            var rustPlayOk = false

            if (DesktopRustBridge.isRustLoaded) {
                val loadedRust = DesktopAudioEngine.loadMidiBytes(midiBytes)
                if (loadedRust) {
                    DesktopAudioEngine.setTranspose(_playbackState.value.currentKey)
                    val tempoScale = 1.0f + (_playbackState.value.currentTempo * 0.02f)
                    DesktopAudioEngine.setTempoScale(tempoScale)
                    DesktopAudioEngine.setMelodyMute(activeMelodyChannel, _playbackState.value.isMelodyMuted)
                    DesktopAudioEngine.setVolume(_playbackState.value.volume)
                    rustPlayOk = DesktopAudioEngine.play()
                    durMs = DesktopAudioEngine.getDurationMs()
                }
            }

            if (durMs <= 0L && parsedLyrics.lines.isNotEmpty()) {
                durMs = (parsedLyrics.lines.lastOrNull()?.timestampMs ?: 0L) + 5000L
            }

            applyCurrentChannelVolumes()

            pitchScorer.resetAccumulators()
            pitchScorer.updatePlaybackContext(0L, parsedLyrics, _playbackState.value.currentKey)

            _playbackState.value = _playbackState.value.copy(
                isPlaying = rustPlayOk,
                currentPositionMs = 0L,
                durationMs = durMs,
                currentSong = songItem,
                lyricsData = parsedLyrics,
                activeLine = parsedLyrics.lines.firstOrNull(),
                nextLine = parsedLyrics.lines.getOrNull(1),
                sweepProgress = 0f,
                countdownRemaining = 0,
                isScoreVisible = false,
                scoreResult = null
            )

            startProgressPoller()
            rustPlayOk
        } catch (e: Exception) {
            false
        }
    }

    fun pause() {
        DesktopAudioEngine.pause()
        _playbackState.value = _playbackState.value.copy(isPlaying = false)
        stopProgressPoller()
    }

    fun resume() {
        val resumed = DesktopAudioEngine.play()
        if (resumed) {
            _playbackState.value = _playbackState.value.copy(isPlaying = true)
            startProgressPoller()
        }
    }

    fun stop() {
        isCelebratingScore.set(false)
        scoreCelebrationJob?.cancel()
        scoreCelebrationJob = null
        stopProgressPoller()
        DesktopAudioEngine.stop()
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            currentPositionMs = 0L,
            countdownRemaining = 0,
            sweepProgress = 0f,
            isScoreVisible = false,
            scoreResult = null,
            currentSong = null
        )
    }

    fun seek(positionMs: Long) {
        val clampedMs = positionMs.coerceIn(0L, _playbackState.value.durationMs.coerceAtLeast(0L))
        DesktopAudioEngine.seekMs(clampedMs)
        _playbackState.value = _playbackState.value.copy(currentPositionMs = clampedMs)
    }

    private fun stopSequencerForCelebration() {
        stopProgressPoller()
        DesktopAudioEngine.stop()
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            currentPositionMs = 0L,
            countdownRemaining = 0,
            sweepProgress = 0f
        )
    }

    fun silenceAllChannels() {
        if (DesktopRustBridge.isRustLoaded) {
            for (ch in 0 until 16) {
                DesktopAudioEngine.setMelodyMute(ch, true)
            }
        }
    }

    fun silenceChannel(ch: Int) {
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setMelodyMute(ch, true)
        }
    }

    fun setKey(semitones: Int) {
        val clamped = semitones.coerceIn(-6, 6)
        if (_playbackState.value.currentKey != clamped) {
            _playbackState.value = _playbackState.value.copy(currentKey = clamped)
            DesktopAudioEngine.setTranspose(clamped)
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
        val pct = clamped * 2
        val sign = if (pct > 0) "+$pct%" else if (pct < 0) "$pct%" else "STANDARD (0%)"
        showHudMessage("TEMPO: $sign")
    }

    fun setMelodyMute(muted: Boolean) {
        _playbackState.value = _playbackState.value.copy(isMelodyMuted = muted)
        DesktopAudioEngine.setMelodyMute(activeMelodyChannel, muted)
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
        showHudMessage("🪙 $amount CREDIT${if (amount > 1) "S" else ""} ADDED! (TOTAL: $newCredits)")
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
            showHudMessage("🪙 1 CREDIT CONSUMED (REMAINING: $rem)")
            return true
        } else {
            DesktopArcadeSound.playBuzzerTone()
            showHudMessage("⚠️ INSERT COIN TO SING! (0 CREDITS)")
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
        val clamped = vol.coerceIn(0f, 1.5f)
        _playbackState.value = _playbackState.value.copy(volume = clamped)
        DesktopAudioEngine.setVolume(clamped)
        applyCurrentChannelVolumes()
    }

    fun setReverbLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1.0f)
        midiReverbLevel = clamped
        applyCurrentReverb()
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
        setMelodyMute(isMuted)
        applyCurrentChannelVolumes()
    }

    fun setMelodyChannelVolume(vol: Float) {
        setSoftGuideVolume(vol)
    }

    fun triggerScoreCelebration() {
        if (!isCelebratingScore.compareAndSet(false, true)) return
        scoreCelebrationJob?.cancel()
        stopSequencerForCelebration()
        val vocalScore = pitchScorer.computeFinalPerformanceScore()
        val result = scoreEngine.evaluateScore(vocalScore)
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            isScoreVisible = true,
            scoreResult = result
        )

        // Save genuine performance score to Hall of Fame
        if (vocalScore != null) {
            val song = _playbackState.value.currentSong
            val singer = onGetActiveSingerName?.invoke()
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
                _playbackState.value = _playbackState.value.copy(
                    isScoreVisible = false,
                    currentSong = null
                )
                onSongFinished?.invoke()
            } catch (_: CancellationException) {
                isCelebratingScore.set(false)
            }
        }
    }

    fun close() {
        stop()
        DesktopAudioEngine.shutdown()
        pitchScorer.stop()
        scope.cancel()
    }

    private fun startProgressPoller() {
        stopProgressPoller()
        progressJob = scope.launch {
            while (isActive) {
                val isPlaying = DesktopAudioEngine.isPlaying()
                val posMs = DesktopAudioEngine.getPositionMs().coerceAtLeast(0L)
                val durMs = DesktopAudioEngine.getDurationMs().let {
                    if (it > 0L) it else _playbackState.value.durationMs
                }

                if (isPlaying) {
                    val lyrics = _playbackState.value.lyricsData
                    pitchScorer.updatePlaybackContext(posMs, lyrics, _playbackState.value.currentKey)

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

                    val countdown = if (active != null && posMs < active.timestampMs) {
                        val gap = active.timestampMs - posMs
                        if (gap in 500L..4200L) {
                            ((gap / 1000L) + 1).toInt().coerceIn(1, 4)
                        } else 0
                    } else 0

                    _playbackState.value = _playbackState.value.copy(
                        currentPositionMs = posMs,
                        durationMs = durMs,
                        isPlaying = true,
                        activeLine = active,
                        nextLine = next,
                        sweepProgress = sweep,
                        countdownRemaining = countdown
                    )
                } else if (_playbackState.value.isPlaying && _playbackState.value.currentPositionMs > 1500L) {
                    triggerScoreCelebration()
                    break
                }
                delay(20)
            }
        }
    }

    private fun stopProgressPoller() {
        progressJob?.cancel()
        progressJob = null
    }
}
