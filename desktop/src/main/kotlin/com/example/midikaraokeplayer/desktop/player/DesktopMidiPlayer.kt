package com.example.midikaraokeplayer.desktop.player

import com.example.midikaraokeplayer.desktop.audio.DesktopArcadeSound
import com.example.midikaraokeplayer.desktop.audio.DesktopPitchScorer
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
 * Powered by javax.sound.midi with SoundFont (.sf2) support, real-time key transposition,
 * tempo modulation, melody guide track solo/mute, arcade coin credits, synchronized sweeping lyrics,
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

    val isSoundFontActive: Boolean
        get() = activeSoundbank != null

    val activeSoundFontName: String?
        get() = activeSoundbank?.name

    val activeInstrumentCount: Int
        get() = activeSoundbank?.instruments?.size ?: (synthesizer?.loadedInstruments?.size ?: 0)

    val isWindowsSynthActive: Boolean
        get() = windowsReceiver != null

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var progressJob: Job? = null

    var onSongFinished: (() -> Unit)? = null

    /**
     * Intercepts MIDI messages from the sequencer and applies:
     * 1. Real-time pitch transposition (-6 to +6 semitones) to all instrumental channels except channel 9 (percussion)
     * 2. Melody guide track mute/solo filtering (suppressing Note On/Off on activeMelodyChannel)
     * 3. Fan-out to both Gervill software SoundFont synth and Windows GS Wavetable synth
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

                // Transpose instrumental tracks (exclude Channel 9 - Standard GM Drums/Percussion)
                val key = _playbackState.value.currentKey
                if (key != 0 && ch != 9 && (cmd == ShortMessage.NOTE_ON || cmd == ShortMessage.NOTE_OFF || cmd == ShortMessage.POLY_PRESSURE)) {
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

            // Pre-warm all 16 MIDI channels to volume 127 & expression 127
            synth.channels?.forEach { ch ->
                ch?.controlChange(7, 127)  // Volume
                ch?.controlChange(11, 127) // Expression
            }
            windowsReceiver?.let { recv ->
                for (ch in 0 until 16) {
                    try {
                        recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 7, 127) }, -1)
                        recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 11, 127) }, -1)
                    } catch (_: Exception) {}
                }
            }
        } catch (e: Exception) {
            println("MidiSystem initialization notice: ${e.message}")
        }
    }

    /**
     * Loads a custom SoundFont file (.sf2) into the desktop synthesizer without unloading the default soundbank.
     */
    fun loadSoundFont(sf2File: File): Boolean {
        if (!sf2File.exists() || sf2File.length() < 100) return false
        return try {
            val synth = synthesizer ?: return false
            val sb = MidiSystem.getSoundbank(sf2File)
            val ok = synth.loadAllInstruments(sb)
            activeSoundbank = sb
            // Ensure all 16 channels are at volume 127
            synth.channels?.forEach { ch ->
                ch?.controlChange(7, 127)
                ch?.controlChange(11, 127)
            }
            println("SoundFont active: ${sb.name} (instruments: ${sb.instruments.size})")
            ok
        } catch (e: Exception) {
            println("Failed loading SoundFont ${sf2File.name}: ${e.message}")
            false
        }
    }

    /**
     * Plays MIDI bytes directly from memory (extracted from songs.blob or loose .mid file).
     */
    fun playMidi(midiBytes: ByteArray, songItem: DesktopSongItem? = null): Boolean {
        val seq = sequencer ?: return false
        return try {
            stop()

            // Ensure synth channels are unmuted and at max volume
            synthesizer?.channels?.forEach { ch ->
                ch?.controlChange(7, 127)  // Volume
                ch?.controlChange(11, 127) // Expression
            }
            windowsReceiver?.let { recv ->
                for (ch in 0 until 16) {
                    try {
                        recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 7, 127) }, -1)
                        recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 11, 127) }, -1)
                    } catch (_: Exception) {}
                }
            }

            val sequence = MidiSystem.getSequence(ByteArrayInputStream(midiBytes))
            seq.sequence = sequence
            val durMs = (sequence.microsecondLength / 1000L).coerceAtLeast(0L)

            // Extract synchronized lyrics and melody notes from MIDI bytes
            val parsedLyrics = DesktopLyricsExtractor.parseMidiBytes(midiBytes)
            activeMelodyChannel = parsedLyrics.melodyChannel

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

            seq.start()
            startProgressPoller()
            true
        } catch (e: Exception) {
            false
        }
    }

    fun pause() {
        sequencer?.stop()
        _playbackState.value = _playbackState.value.copy(isPlaying = false)
        stopProgressPoller()
    }

    fun resume() {
        val seq = sequencer ?: return
        if (seq.sequence != null) {
            seq.start()
            _playbackState.value = _playbackState.value.copy(isPlaying = true)
            startProgressPoller()
        }
    }

    fun stop() {
        stopProgressPoller()
        try {
            sequencer?.stop()
            sequencer?.tickPosition = 0
            silenceAllChannels()
        } catch (_: Exception) {}
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            currentPositionMs = 0L,
            countdownRemaining = 0,
            sweepProgress = 0f
        )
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
            pitchScorer.updatePlaybackContext(_playbackState.value.currentPositionMs, _playbackState.value.lyricsData, clamped)
            val sign = if (clamped > 0) "+$clamped" else if (clamped < 0) "$clamped" else "ORIGINAL (0)"
            showHudMessage("KEY TRANSPOSE: $sign")
        }
    }

    fun setTempo(tempoOffset: Int) {
        val clamped = tempoOffset.coerceIn(-20, 20)
        _playbackState.value = _playbackState.value.copy(currentTempo = clamped)
        val factor = 1.0f + (clamped * 0.02f)
        sequencer?.tempoFactor = factor
        val pct = clamped * 2
        val sign = if (pct > 0) "+$pct%" else if (pct < 0) "$pct%" else "STANDARD (0%)"
        showHudMessage("TEMPO: $sign")
    }

    fun toggleMelodyMute(): Boolean {
        val newMuted = !_playbackState.value.isMelodyMuted
        if (newMuted) {
            silenceChannel(activeMelodyChannel)
        }
        _playbackState.value = _playbackState.value.copy(isMelodyMuted = newMuted)
        showHudMessage("MELODY GUIDE: ${if (newMuted) "MUTED (SOLO)" else "ENABLED (GUIDE)"}")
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
        val midiVol = (clamped.coerceIn(0f, 1f) * 127).toInt()
        synthesizer?.channels?.forEach { ch ->
            ch?.controlChange(7, midiVol)
        }
        windowsReceiver?.let { recv ->
            for (ch in 0 until 16) {
                try {
                    recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, ch, 7, midiVol) }, -1)
                } catch (_: Exception) {}
            }
        }
    }

    fun setReverbLevel(level: Float) {
        val midiVal = (level.coerceIn(0f, 1f) * 127).toInt()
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

    fun setMelodyChannelVolume(vol: Float) {
        val midiVol = (vol.coerceIn(0f, 1f) * 127).toInt()
        synthesizer?.channels?.getOrNull(activeMelodyChannel)?.controlChange(7, midiVol)
        windowsReceiver?.let { recv ->
            try {
                recv.send(ShortMessage().apply { setMessage(ShortMessage.CONTROL_CHANGE, activeMelodyChannel, 7, midiVol) }, -1)
            } catch (_: Exception) {}
        }
    }

    fun triggerScoreCelebration() {
        scope.launch {
            stop()
            val vocalScore = pitchScorer.computeFinalPerformanceScore()
            val result = scoreEngine.evaluateScore(vocalScore)
            _playbackState.value = _playbackState.value.copy(
                isScoreVisible = true,
                scoreResult = result
            )
            delay(7500)
            _playbackState.value = _playbackState.value.copy(isScoreVisible = false)
            onSongFinished?.invoke()
        }
    }

    fun close() {
        stop()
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
                val seq = sequencer
                if (seq != null && seq.isRunning) {
                    val posMs = (seq.microsecondPosition / 1000L).coerceAtLeast(0L)
                    val lyrics = _playbackState.value.lyricsData
                    pitchScorer.updatePlaybackContext(posMs, lyrics, _playbackState.value.currentKey)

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
                        isPlaying = true,
                        activeLine = active,
                        nextLine = next,
                        sweepProgress = sweep,
                        countdownRemaining = countdown
                    )
                } else if (seq != null && !seq.isRunning && _playbackState.value.isPlaying && _playbackState.value.currentPositionMs > 1500L) {
                    // Song completed! Trigger score celebration
                    triggerScoreCelebration()
                    break
                }
                delay(60) // 16 FPS poll for fluid lyric sweeping
            }
        }
    }

    private fun stopProgressPoller() {
        progressJob?.cancel()
        progressJob = null
    }
}
