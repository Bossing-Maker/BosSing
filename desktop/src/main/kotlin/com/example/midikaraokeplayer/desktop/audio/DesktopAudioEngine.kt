package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge

/**
 * Desktop Audio Engine Router for BosSingKaraokePC (:desktop).
 * Routes playback, synth, audio output, transport controls, and live karaoke settings
 * directly to DesktopRustBridge (rust_core native DLL / shared library).
 */
object DesktopAudioEngine {

    val isRustAvailable: Boolean
        get() = DesktopRustBridge.isRustLoaded

    fun initialize(sampleRate: Int = 44100): Boolean {
        if (!isRustAvailable) return false
        val initOk = DesktopRustBridge.initRustSynth(sampleRate)
        val streamOk = DesktopRustBridge.startRustAudioStream()
        return initOk || streamOk
    }

    fun loadSoundFont(sfPath: String): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.loadRustSoundFont(sfPath)
    }

    fun loadSoundFontBytes(sf2Data: ByteArray): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.loadRustSoundFont(sf2Data)
    }

    fun loadMidiBytes(midiBytes: ByteArray): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.loadRustMidiBytes(midiBytes)
    }

    fun play(): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.playRustSequencer()
    }

    fun pause(): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.pauseRustSequencer()
    }

    fun stop(): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.stopRustSequencer()
    }

    fun seekMs(positionMs: Long): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.seekRustSequencerMs(positionMs)
    }

    fun setTranspose(semitones: Int): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setRustTranspose(semitones)
    }

    fun setTempoScale(scale: Float): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setRustTempoScale(scale)
    }

    fun setMelodyMute(channel: Int, muted: Boolean): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setRustMelodyMute(channel, muted)
    }

    fun setVolume(volume: Float): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setRustAudioVolume(volume)
    }

    fun getPositionMs(): Long {
        if (!isRustAvailable) return 0L
        return DesktopRustBridge.getRustSequencerPositionMs()
    }

    fun getDurationMs(): Long {
        if (!isRustAvailable) return 0L
        return DesktopRustBridge.getRustSequencerDurationMs()
    }

    fun isPlaying(): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.isRustSequencerPlaying()
    }

    fun isAudioStreamRunning(): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.isRustAudioStreamRunning()
    }

    fun shutdown(): Boolean {
        if (!isRustAvailable) return false
        val stopSeq = DesktopRustBridge.stopRustSequencer()
        val stopStream = DesktopRustBridge.stopRustAudioStream()
        return stopSeq || stopStream
    }
}
