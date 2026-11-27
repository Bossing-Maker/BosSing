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
import java.io.ByteArrayInputStream
import java.io.File
import javax.sound.midi.*

/**
 * High-fidelity Desktop MIDI playback and synthesis engine.
 * Powered by DesktopAudioEngine (rust_core SoundFont synth + WASAPI audio output)
 * with javax.sound.midi fallback, real-time key transposition, tempo modulation,
 * melody guide track solo/mute, arcade coin credits, synchronized sweeping lyrics,
 * 4-3-2-1 countdown, and arcade score celebration.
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

    private var sequencer: Sequencer? = null
    var synthesizer: Synthesizer? = null
        private set
    var windowsReceiver: Receiver? = null
        private set
    private var activeSoundbank: Soundbank? = null
    var transposingRouter: TransposingReceiver? = null
        private set

    var activeMelodyChannel: Int = 0
        private set

    var synthEngine: String = "GERVILL"
        private set

    var activeSoundFontPath: String = ""
        private set

    val isSoundFontActive: Boolean
        get() = activeSoundbank != null || (DesktopRustBridge.isRustLoaded && activeSoundFontPath.isNotBlank())

    val activeSoundFontName: String?
        get() = activeSoundbank?.name ?: if (activeSoundFontPath.isNotBlank()) File(activeSoundFontPath).name else null

    val activeInstrumentCount: Int
        get() = if (DesktopRustBridge.isRustLoaded) DesktopRustBridge.getRustInstrumentCount().let { if (it > 0) it else (activeSoundbank?.instruments?.size ?: (synthesizer?.loadedInstruments?.size ?: 0)) }
                else (activeSoundbank?.instruments?.size ?: (synthesizer?.loadedInstruments?.size ?: 0))

    val activeSoundFontInstrumentCount: Int
        get() = if (DesktopRustBridge.isRustLoaded) DesktopRustBridge.getRustInstrumentCount().let { if (it > 0) it else (activeSoundbank?.instruments?.size ?: 0) }
                else (activeSoundbank?.instruments?.size ?: 0)

    val isWindowsSynthActive: Boolean
        get() = windowsReceiver != null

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

    /**
     * Applies persistent stage settings to playback engine state and updates synth channels.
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
        applyCurrentReverb()
    }

    /**
     * Applies calculated CC 7 volume to synthesizer and native Windows MIDI channels
     * based on master volume, guide mode, active melody channel, and vocal ducking factor.
     */
    fun applyCurrentChannelVolumes() {
        val baseMasterVol = _playbackState.value.volume.coerceIn(0f, 1.5f)
        val duckedMasterVol = if (isVocalDuckingEnabled) (baseMasterVol * currentDuckingFactor) else baseMasterVol
        val masterMidiVol = (duckedMasterVol.coerceIn(0f, 1f) * 127).toInt()

        val guideVol = when (melodyGuideMode) {
            "OFF" -> 0.0f
            "SOFT" -> (softGuideVolume.coerceIn(0f, 1f) * duckedMasterVol.coerceIn(0f, 1f))
            else -> duckedMasterVol.coerceIn(0f, 1f)
        }
        val guideMidiVol = (guideVol * 127).toInt()

        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setVolume(duckedMasterVol)
        }

        synthesizer?.channels?.let { channels ->
            for (ch in channels.indices) {
                val chObj = channels[ch] ?: continue
                val volToSet = if (ch == activeMelodyChannel) {
                    if (_playbackState.value.isMelodyMuted) 0 else guideMidiVol
                } else {
                    masterMidiVol
                }
                chObj.controlChange(7, volToSet)
            }
        }

        windowsReceiver?.let { recv ->
            for (ch in 0 until 16) {
                val volToSet = if (ch == activeMelodyChannel) {
                    if (_playbackState.value.isMelodyMuted) 0 else guideMidiVol
                } else {
                    masterMidiVol
                }
                try {
                    recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 7, volToSet) }, -1)
                } catch (_: Exception) {}
            }
        }
    }

    /**
     * Applies CC 91 Reverb level to synthesizer and native Windows MIDI channels.
     */
    fun applyCurrentReverb() {
        val midiVal = (midiReverbLevel.coerceIn(0f, 1f) * 127).toInt()
        synthesizer?.channels?.forEach { ch ->
            ch?.controlChange(91, midiVal)
        }
        windowsReceiver?.let { recv ->
            for (ch in 0 until 16) {
                try {
                    recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 91, midiVal) }, -1)
                } catch (_: Exception) {}
            }
        }
    }

    /**
     * Intercepts MIDI messages from the sequencer and applies:
     * 1. Real-time pitch transposition (-6 to +6 semitones) to all instrumental channels except channel 9 (percussion)
     * 2. Melody guide track mute/solo filtering (suppressing Note On/Off on activeMelodyChannel)
     * 3. Real-time volume CC 7 and Reverb CC 91 scaling
     * 4. Fan-out to both Gervill software SoundFont synth and Windows GS Wavetable synth
     */
    inner class TransposingReceiver : Receiver {
        override fun send(message: MidiMessage?, timeStamp: Long) {
            if (message == null) return
            val processed = if (message is ShortMessage) {
                val cmd = message.command
                val ch = message.channel
                val data1 = message.data1
                val data2 = message.data2

                // Filter melody track if muted (Solo / A Cappella mode)
                if (_playbackState.value.isMelodyMuted && ch == activeMelodyChannel) {
                    if (cmd == ShortMessage.NOTE_ON || cmd == ShortMessage.NOTE_OFF || cmd == ShortMessage.POLY_PRESSURE) {
                        return // Suppressed!
                    }
                }

                // Scale incoming volume CC 7 according to masterVolume & guide settings
                if (cmd == ShortMessage.CONTROL_CHANGE && data1 == 7) {
                    val masterVol = _playbackState.value.volume.coerceIn(0f, 1.5f)
                    val targetVol = if (ch == activeMelodyChannel) {
                        if (_playbackState.value.isMelodyMuted) 0.0f
                        else if (melodyGuideMode == "SOFT") (data2 / 127.0f) * softGuideVolume.coerceIn(0f, 1f) * masterVol
                        else (data2 / 127.0f) * masterVol
                    } else {
                        (data2 / 127.0f) * masterVol
                    }
                    val scaledMidiVol = (targetVol * 127).toInt().coerceIn(0, 127)
                    try {
                        ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, scaledMidiVol) }
                    } catch (_: Exception) { message }
                }
                // Scale incoming reverb CC 91 according to midiReverbLevel
                else if (cmd == ShortMessage.CONTROL_CHANGE && data1 == 91) {
                    val scaledReverb = ((data2 / 127.0f) * midiReverbLevel.coerceIn(0f, 1f) * 127).toInt().coerceIn(0, 127)
                    try {
                        ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, scaledReverb) }
                    } catch (_: Exception) { message }
                }
                // Transpose instrumental tracks (exclude Channel 9 - Standard GM Drums/Percussion)
                else if (_playbackState.value.currentKey != 0 && ch != 9 && (cmd == ShortMessage.NOTE_ON || cmd == ShortMessage.NOTE_OFF || cmd == ShortMessage.POLY_PRESSURE)) {
                    val key = _playbackState.value.currentKey
                    val shifted = (data1 + key).coerceIn(0, 127)
                    try {
                        ShortMessage().apply { setMessage(cmd, ch, shifted, data2) }
                    } catch (_: Exception) { message }
                } else {
                    message
                }
            } else {
                message
            }

            try { synthesizer?.receiver?.send(processed, timeStamp) } catch (_: Exception) {}
            try { windowsReceiver?.send(processed, timeStamp) } catch (_: Exception) {}
        }

        override fun close() {}
    }

    init {
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.initialize(44100)
        }

        try {
            // 1. Open unconnected sequencer (prevents duplicate phantom synthesizer)
            val seq = MidiSystem.getSequencer(false)
            seq.open()
            sequencer = seq

            // 2. Open software synthesizer (Gervill) for custom SoundFont (.sf2) rendering
            val synth = MidiSystem.getSynthesizer()
            synth.open()
            synthesizer = synth

            // 3. Connect sequencer transmitter to Windows native hardware MIDI device (Microsoft GS Wavetable Synth)
            try {
                val winRecv = MidiSystem.getReceiver()
                if (winRecv != null && winRecv != synth.receiver) {
                    windowsReceiver = winRecv
                    println("Windows native MIDI synth connected: ${winRecv.javaClass.simpleName}")
                }
            } catch (e: Exception) {
                println("Windows native MIDI receiver notice: ${e.message}")
            }

            // 4. Wire the Transposing and Melody-Filtering router between Sequencer and Synthesizers
            val router = TransposingReceiver()
            transposingRouter = router
            try {
                val seqTransmitter = seq.transmitter
                seqTransmitter.receiver = router
            } catch (e: Exception) {
                println("Transposing router transmitter notice: ${e.message}")
            }

            // Pre-warm all 16 MIDI channels with Expression 127 & active volume/reverb settings
            synth.channels?.forEach { ch ->
                ch?.controlChange(11, 127) // Expression
            }
            windowsReceiver?.let { recv ->
                for (ch in 0 until 16) {
                    try {
                        recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 11, 127) }, -1)
                    } catch (_: Exception) {}
                }
            }
            applyCurrentChannelVolumes()
            applyCurrentReverb()
        } catch (e: Exception) {
            println("MidiSystem initialization notice: ${e.message}")
        }
    }

    /**
     * Loads a custom SoundFont file (.sf2) into the desktop synthesizer without unloading the default soundbank.
     */
    fun loadSoundFont(sf2File: File): Boolean {
        if (!sf2File.exists() || sf2File.length() < 100) return false
        var rustFontLoaded = false
        if (DesktopRustBridge.isRustLoaded) {
            rustFontLoaded = DesktopAudioEngine.loadSoundFont(sf2File.absolutePath)
        }
        val synthOk = try {
            val synth = synthesizer ?: return rustFontLoaded
            val sb = MidiSystem.getSoundbank(sf2File)
            if (sb.instruments.isNotEmpty()) {
                val ok = synth.loadAllInstruments(sb)
                activeSoundbank = sb
                synth.channels?.forEach { ch ->
                    ch?.controlChange(11, 127)
                }
                ok
            } else false
        } catch (e: Exception) {
            false
        }
        val success = rustFontLoaded || synthOk
        if (success) {
            activeSoundFontPath = sf2File.absolutePath
            applyCurrentChannelVolumes()
            applyCurrentReverb()
            val instCount = activeInstrumentCount
            showHudMessage("🎹 LOADED $instCount INST — ${sf2File.name}")
        }
        return success
    }

    fun loadSoundFontBytes(sf2Data: ByteArray, sfName: String = "custom.sf2"): Boolean {
        if (sf2Data.size < 100) return false
        var ok = false
        if (DesktopRustBridge.isRustLoaded) {
            ok = DesktopAudioEngine.loadSoundFontBytes(sf2Data)
        }
        if (ok) {
            activeSoundFontPath = sfName
            showHudMessage("🎹 LOADED SOUNDFONT BYTES — $sfName")
        }
        return ok
    }

    fun resetToDefaultSoundFont(): Boolean {
        activeSoundbank = null
        activeSoundFontPath = ""
        synthesizer?.let { synth ->
            try {
                synth.unloadAllInstruments(synth.defaultSoundbank)
                synth.loadAllInstruments(synth.defaultSoundbank)
            } catch (_: Exception) {}
        }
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
     * Plays MIDI bytes directly from memory (extracted from songs.blob or loose .mid file).
     */
    fun playMidi(midiBytes: ByteArray, songItem: DesktopSongItem? = null): Boolean {
        lastPlayMidiOnEdt = javax.swing.SwingUtilities.isEventDispatchThread()
        lastPlayMidiThreadName = Thread.currentThread().name
        return try {
            stop()

            // Reset Expression (CC 11) to 127 on all 16 channels
            synthesizer?.channels?.forEach { ch ->
                ch?.controlChange(11, 127) // Expression
            }
            windowsReceiver?.let { recv ->
                for (ch in 0 until 16) {
                    try {
                        recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 11, 127) }, -1)
                    } catch (_: Exception) {}
                }
            }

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

            val sequence = runCatching { MidiSystem.getSequence(ByteArrayInputStream(midiBytes)) }.getOrNull()
            if (sequence != null) {
                sequencer?.sequence = sequence
                if (durMs <= 0L) {
                    durMs = (sequence.microsecondLength / 1000L).coerceAtLeast(0L)
                }
                if (!rustPlayOk) {
                    sequencer?.start()
                }
            }

            if (durMs <= 0L && parsedLyrics.lines.isNotEmpty()) {
                durMs = (parsedLyrics.lines.lastOrNull()?.timestampMs ?: 0L) + 5000L
            }

            // Apply preserved master volume, reverb level, and melody guide channel volume!
            applyCurrentChannelVolumes()
            applyCurrentReverb()

            pitchScorer.resetAccumulators()
            pitchScorer.updatePlaybackContext(0L, parsedLyrics, _playbackState.value.currentKey)

            _playbackState.value = _playbackState.value.copy(
                isPlaying = true,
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
            true
        } catch (e: Exception) {
            false
        }
    }

    fun pause() {
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.pause()
        }
        sequencer?.stop()
        _playbackState.value = _playbackState.value.copy(isPlaying = false)
        stopProgressPoller()
    }

    fun resume() {
        var resumed = false
        if (DesktopRustBridge.isRustLoaded) {
            resumed = DesktopAudioEngine.play()
        }
        val seq = sequencer
        if (seq != null && seq.sequence != null) {
            seq.start()
            resumed = true
        }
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
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.stop()
        }
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            currentPositionMs = 0L,
            countdownRemaining = 0,
            sweepProgress = 0f,
            isScoreVisible = false,
            scoreResult = null,
            currentSong = null
        )
        try {
            sequencer?.stop()
            sequencer?.tickPosition = 0
            silenceAllChannels()
        } catch (_: Exception) {}
    }

    fun seek(positionMs: Long) {
        val clampedMs = positionMs.coerceIn(0L, _playbackState.value.durationMs.coerceAtLeast(0L))
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.seekMs(clampedMs)
        }
        try {
            sequencer?.microsecondPosition = clampedMs * 1000L
        } catch (_: Exception) {}
        _playbackState.value = _playbackState.value.copy(currentPositionMs = clampedMs)
    }

    private fun stopSequencerForCelebration() {
        stopProgressPoller()
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.stop()
        }
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            currentPositionMs = 0L,
            countdownRemaining = 0,
            sweepProgress = 0f
        )
        try {
            sequencer?.stop()
            sequencer?.tickPosition = 0
            silenceAllChannels()
        } catch (_: Exception) {}
    }

    fun silenceAllChannels() {
        for (ch in 0 until 16) {
            silenceChannel(ch)
        }
    }

    fun silenceChannel(ch: Int) {
        try {
            val msg123 = ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 123, 0) }
            val msg120 = ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 120, 0) }
            synthesizer?.receiver?.send(msg123, -1)
            synthesizer?.receiver?.send(msg120, -1)
            windowsReceiver?.send(msg123, -1)
            windowsReceiver?.send(msg120, -1)
        } catch (_: Exception) {}
    }

    fun setKey(semitones: Int) {
        val clamped = semitones.coerceIn(-6, 6)
        if (_playbackState.value.currentKey != clamped) {
            silenceAllChannels()
            _playbackState.value = _playbackState.value.copy(currentKey = clamped)
            if (DesktopRustBridge.isRustLoaded) {
                DesktopAudioEngine.setTranspose(clamped)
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
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setTempoScale(factor)
        }
        sequencer?.tempoFactor = factor
        val pct = clamped * 2
        val sign = if (pct > 0) "+$pct%" else if (pct < 0) "$pct%" else "STANDARD (0%)"
        showHudMessage("TEMPO: $sign")
    }

    fun setMelodyMute(muted: Boolean) {
        if (muted) {
            silenceChannel(activeMelodyChannel)
        }
        _playbackState.value = _playbackState.value.copy(isMelodyMuted = muted)
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setMelodyMute(activeMelodyChannel, muted)
        }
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
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.setVolume(clamped)
        }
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
        if (DesktopRustBridge.isRustLoaded) {
            DesktopAudioEngine.shutdown()
        }
        pitchScorer.stop()
        scope.cancel()
        try { windowsReceiver?.close() } catch (_: Exception) {}
        try { sequencer?.close() } catch (_: Exception) {}
        try { synthesizer?.close() } catch (_: Exception) {}
    }

    private fun startProgressPoller() {
        stopProgressPoller()
        progressJob = scope.launch {
            while (isActive) {
                val isRust = DesktopRustBridge.isRustLoaded
                val isPlaying = if (isRust) {
                    DesktopAudioEngine.isPlaying()
                } else {
                    sequencer?.isRunning ?: false
                }
                val posMs = if (isRust) {
                    DesktopAudioEngine.getPositionMs()
                } else {
                    ((sequencer?.microsecondPosition ?: 0L) / 1000L).coerceAtLeast(0L)
                }.coerceAtLeast(0L)
                val durMs = if (isRust) {
                    val rDur = DesktopAudioEngine.getDurationMs()
                    if (rDur > 0L) rDur else _playbackState.value.durationMs
                } else {
                    _playbackState.value.durationMs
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
                            duckingTargetFactor = 0.88f // -12% gentle ducking during active singing
                        } else if (now - lastVocalDetectedTimeMs > 400L) {
                            duckingTargetFactor = 1.0f // Restore normal volume after 400ms hangover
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

                    // Calculate 4-3-2-1 countdown cue before upcoming line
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
                    // Song completed! Trigger score celebration
                    triggerScoreCelebration()
                    break
                }
                delay(20) // ~50 Hz polling tick loop
            }
        }
    }

    private fun stopProgressPoller() {
        progressJob?.cancel()
        progressJob = null
    }
}
