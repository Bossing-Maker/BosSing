package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.bridge.DesktopRustBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Desktop Audio Engine Router for BosSingKaraokePC (:desktop).
 * Routes playback, synth, audio output, transport controls, and live karaoke settings
 * directly to DesktopRustBridge (rust_core native DLL / shared library).
 */
object DesktopAudioEngine {

    val isRustAvailable: Boolean
        get() = DesktopRustBridge.isRustLoaded

    private val soundFontExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BosSing-SoundFontLoader").apply { isDaemon = true }
    }

    private val activeSoundFontLoadCount = AtomicInteger(0)
    private val _isSoundFontLoadingFlow = MutableStateFlow(false)
    val isSoundFontLoadingFlow: StateFlow<Boolean> = _isSoundFontLoadingFlow.asStateFlow()

    val isSoundFontLoading: Boolean
        get() = _isSoundFontLoadingFlow.value

    @Volatile
    var onSoundFontLoadingStateChanged: ((Boolean) -> Unit)? = null

    fun initialize(sampleRate: Int = 44100): Boolean {
        if (!isRustAvailable) return false
        val initOk = DesktopRustBridge.initRustSynth(sampleRate)
        val streamOk = DesktopRustBridge.startRustAudioStream()
        return initOk || streamOk
    }

    fun restartAudioStream(): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.restartRustAudioStream()
    }

    fun listOutputDevices(): List<String> {
        val rustDevices = if (isRustAvailable) DesktopRustBridge.listRustOutputDevices() else emptyList()
        if (rustDevices.isNotEmpty()) return rustDevices
        return DesktopAudioDeviceHelper.listOutputDeviceNames()
    }

    fun getActiveOutputDeviceName(): String {
        if (isRustAvailable) {
            val active = DesktopRustBridge.getActiveRustOutputDevice()
            if (active.isNotBlank()) return active
        }
        return DesktopAudioDeviceHelper.preferredOutputDeviceName
    }

    fun setOutputDevice(deviceName: String): Boolean {
        val cleaned = deviceName.trim()
        DesktopAudioDeviceHelper.preferredOutputDeviceName = cleaned
        val bassOk = if (DesktopBassMidiSynthesizer.isAvailable) {
            DesktopBassMidiSynthesizer.setOutputDevice(cleaned)
        } else true
        val rustOk = if (isRustAvailable) {
            DesktopRustBridge.setRustOutputDevice(cleaned)
        } else true
        return bassOk && rustOk
    }

    fun loadSoundFont(sfPath: String): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.loadRustSoundFont(sfPath)
    }

    fun loadSoundFontBytes(sf2Data: ByteArray): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.loadRustSoundFontBytes(sf2Data)
    }

    @JvmOverloads
    fun loadSoundFontAsync(
        sfPath: String,
        onComplete: ((Boolean) -> Unit)? = null
    ): CompletableFuture<Boolean> {
        return runAsyncSoundFontLoad(
            loadBlock = { loadSoundFont(sfPath) },
            onComplete = onComplete
        )
    }

    @JvmOverloads
    fun loadSoundFontBytesAsync(
        sf2Data: ByteArray,
        onComplete: ((Boolean) -> Unit)? = null
    ): CompletableFuture<Boolean> {
        return runAsyncSoundFontLoad(
            loadBlock = { loadSoundFontBytes(sf2Data) },
            onComplete = onComplete
        )
    }

    private fun runAsyncSoundFontLoad(
        loadBlock: () -> Boolean,
        onComplete: ((Boolean) -> Unit)?
    ): CompletableFuture<Boolean> {
        if (activeSoundFontLoadCount.incrementAndGet() == 1) {
            _isSoundFontLoadingFlow.value = true
            onSoundFontLoadingStateChanged?.invoke(true)
        }
        return CompletableFuture.supplyAsync({
            try {
                loadBlock()
            } finally {
                if (activeSoundFontLoadCount.decrementAndGet() <= 0) {
                    activeSoundFontLoadCount.set(0)
                    _isSoundFontLoadingFlow.value = false
                    onSoundFontLoadingStateChanged?.invoke(false)
                }
            }
        }, soundFontExecutor).whenComplete { result, _ ->
            onComplete?.invoke(result == true)
        }
    }

    @Volatile
    private var currentTempoScale: Float = 1.0f

    @Volatile
    private var lastSyncedRustPosMs: Long = 0L

    @Volatile
    private var lastSyncedWallNanos: Long = 0L

    @Volatile
    private var lastSyncedBassPosMs: Long = 0L

    @Volatile
    private var lastSyncedBassWallNanos: Long = 0L

    internal fun resetPositionAnchor(positionMs: Long = 0L) {
        lastSyncedRustPosMs = positionMs.coerceAtLeast(0L)
        lastSyncedWallNanos = 0L
    }

    internal fun resetBassPositionAnchor(positionMs: Long = 0L) {
        lastSyncedBassPosMs = positionMs.coerceAtLeast(0L)
        lastSyncedBassWallNanos = 0L
    }

    fun loadMidiBytes(midiBytes: ByteArray): Boolean {
        if (!isRustAvailable) return false
        resetPositionAnchor(0L)
        return DesktopRustBridge.loadRustMidiBytes(midiBytes)
    }

    fun play(): Boolean {
        if (!isRustAvailable) return false
        resetPositionAnchor(getPositionMs())
        return DesktopRustBridge.playRustSequencer()
    }

    fun pause(): Boolean {
        if (!isRustAvailable) return false
        val paused = DesktopRustBridge.pauseRustSequencer()
        resetPositionAnchor(getPositionMs())
        return paused
    }

    fun stop(): Boolean {
        if (!isRustAvailable) return false
        val stopped = DesktopRustBridge.stopRustSequencer()
        resetPositionAnchor(0L)
        return stopped
    }

    fun seekMs(positionMs: Long): Boolean {
        if (!isRustAvailable) return false
        val clamped = positionMs.coerceAtLeast(0L)
        val ok = DesktopRustBridge.seekRustSequencerMs(clamped)
        resetPositionAnchor(DesktopRustBridge.getRustSequencerPositionMs().coerceAtLeast(0L))
        return ok
    }

    fun setTranspose(semitones: Int): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setRustTranspose(semitones)
    }

    fun setTempoScale(scale: Float): Boolean {
        val clampedScale = scale.coerceIn(0.5f, 2.0f)
        currentTempoScale = clampedScale
        if (isUsingBassMidi) {
            resetBassPositionAnchor(DesktopBassMidiSynthesizer.getPositionMs().coerceAtLeast(0L))
        }
        if (!isRustAvailable) return false
        val ok = DesktopRustBridge.setRustTempoScale(clampedScale)
        resetPositionAnchor(getPositionMs())
        return ok
    }

    fun getTempoScale(): Float = currentTempoScale

    fun setMelodyMute(channel: Int, muted: Boolean): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setRustMelodyMute(channel, muted)
    }

    fun setVolume(volume: Float): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setRustAudioVolume(volume)
    }

    fun setMasterMusicVolume(gain: Float): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setMasterMusicVolume(gain.coerceIn(0.0f, 1.5f))
    }

    fun getMasterMusicVolume(): Float {
        if (!isRustAvailable) return 1.0f
        return DesktopRustBridge.getMasterMusicVolume()
    }

    fun setGuideMelodyVolume(gain: Float): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setGuideMelodyVolume(gain.coerceIn(0.0f, 1.0f))
    }

    fun getGuideMelodyVolume(): Float {
        if (!isRustAvailable) return 1.0f
        return DesktopRustBridge.getGuideMelodyVolume()
    }

    fun setMusicReverb(amount: Float): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setMusicReverb(amount.coerceIn(0.0f, 1.0f))
    }

    fun getMusicReverb(): Float {
        if (!isRustAvailable) return 0.35f
        return DesktopRustBridge.getMusicReverb()
    }

    fun setBassBoostDb(db: Float): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setBassBoostDb(db.coerceIn(0.0f, 12.0f))
    }

    fun getBassBoostDb(): Float {
        if (!isRustAvailable) return 0.0f
        return DesktopRustBridge.getBassBoostDb()
    }

    fun setVocalDuckingEnabled(enabled: Boolean): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setVocalDuckingEnabled(enabled)
    }

    fun isVocalDuckingEnabled(): Boolean {
        if (!isRustAvailable) return true
        return DesktopRustBridge.isVocalDuckingEnabled()
    }

    fun updateMicActivityLevel(rms: Float): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.updateMicActivityLevel(rms.coerceIn(0.0f, 1.0f))
    }

    fun getCurrentDuckingGain(): Float {
        if (!isRustAvailable) return 1.0f
        return DesktopRustBridge.getCurrentDuckingGain()
    }

    fun getCurrentMelodyDuckingGain(): Float {
        if (!isRustAvailable) return 1.0f
        return DesktopRustBridge.getCurrentMelodyDuckingGain()
    }

    fun getPositionMs(): Long {
        if (!isRustAvailable) return 0L
        return DesktopRustBridge.getRustSequencerPositionMs()
    }

    /**
     * Returns the authoritative active sequencer (BASSMIDI HD or RustySynth) playback position in
     * song-timeline milliseconds, with bounded sub-buffer tempo-scaled interpolation between audio
     * frames so 60 FPS lyric sweep animations stay locked to audio without jitter or drift.
     */
    fun getPlaybackPositionMs(fallbackPositionMs: Long = 0L): Long {
        if (isUsingBassMidi) {
            val bassPos = DesktopBassMidiSynthesizer.getPositionMs().coerceAtLeast(0L)
            if (!DesktopBassMidiSynthesizer.isPlaying()) {
                resetBassPositionAnchor(bassPos)
                return if (bassPos > 0L) bassPos else fallbackPositionMs.coerceAtLeast(0L)
            }
            val nowNanos = System.nanoTime()
            if (bassPos != lastSyncedBassPosMs || lastSyncedBassWallNanos == 0L) {
                lastSyncedBassPosMs = bassPos
                lastSyncedBassWallNanos = nowNanos
                return bassPos
            }
            val microDeltaMs = ((nowNanos - lastSyncedBassWallNanos) / 1_000_000.0 * currentTempoScale)
                .toLong()
                .coerceIn(0L, 25L)
            val interpolated = bassPos + microDeltaMs
            val dur = DesktopBassMidiSynthesizer.getDurationMs()
            return if (dur > 0L) interpolated.coerceAtMost(dur) else interpolated
        }
        if (!isRustAvailable) return fallbackPositionMs.coerceAtLeast(0L)
        val rustPos = DesktopRustBridge.getRustSequencerPositionMs().coerceAtLeast(0L)
        if (!isPlaying()) {
            resetPositionAnchor(rustPos)
            return if (rustPos > 0L) rustPos else fallbackPositionMs.coerceAtLeast(0L)
        }
        val nowNanos = System.nanoTime()
        if (rustPos != lastSyncedRustPosMs || lastSyncedWallNanos == 0L) {
            lastSyncedRustPosMs = rustPos
            lastSyncedWallNanos = nowNanos
            return rustPos
        }
        if (!isAudioStreamRunning()) {
            return rustPos
        }
        val microDeltaMs = ((nowNanos - lastSyncedWallNanos) / 1_000_000.0 * currentTempoScale)
            .toLong()
            .coerceIn(0L, 25L)
        val interpolated = rustPos + microDeltaMs
        val dur = getDurationMs()
        return if (dur > 0L) interpolated.coerceAtMost(dur) else interpolated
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

    fun setMaxPolyphony(voices: Int): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.setMaxPolyphony(voices.coerceIn(16, 512))
    }

    fun getMaxPolyphony(): Int {
        if (!isRustAvailable) return 64
        return DesktopRustBridge.getMaxPolyphony()
    }

    fun getSampleRate(): Int {
        if (!isRustAvailable) return 44100
        return DesktopRustBridge.getSampleRate()
    }

    fun getActiveSoundFontPath(): String {
        if (!isRustAvailable) return ""
        return DesktopRustBridge.getActiveSoundFontPath()
    }

    fun getInstrumentCount(): Int {
        if (!isRustAvailable) return 0
        return DesktopRustBridge.getRustInstrumentCount()
    }

    fun triggerAudioPanic(): Boolean {
        if (!isRustAvailable) return false
        return DesktopRustBridge.triggerAudioPanic()
    }

    enum class DesktopSynthBackend {
        RUSTYSYNTH,
        BASSMIDI
    }

    @Volatile
    var activeSynthBackend: DesktopSynthBackend = DesktopSynthBackend.RUSTYSYNTH

    val isUsingBassMidi: Boolean
        get() = activeSynthBackend == DesktopSynthBackend.BASSMIDI && DesktopBassMidiSynthesizer.isAvailable

    data class EngineTelemetry(
        val engineName: String,
        val sampleRateHz: Int,
        val maxPolyphony: Int,
        val isStreamRunning: Boolean,
        val instrumentCount: Int,
        val activeSoundFontPath: String
    )

    fun getEngineTelemetry(): EngineTelemetry {
        if (isUsingBassMidi) {
            val bassInstCount = DesktopBassMidiSynthesizer.getInstrumentCount()
            val bassSfPath = DesktopBassMidiSynthesizer.activeSoundFontPath
            return EngineTelemetry(
                engineName = "BASSMIDI HD (Win64)",
                sampleRateHz = getSampleRate(),
                maxPolyphony = DesktopBassMidiSynthesizer.getMaxPolyphony(),
                isStreamRunning = DesktopBassMidiSynthesizer.isInitialized || DesktopBassMidiSynthesizer.isPlaying(),
                instrumentCount = if (bassInstCount > 0) bassInstCount else getInstrumentCount(),
                activeSoundFontPath = bassSfPath.ifBlank { getActiveSoundFontPath() }
            )
        }
        return EngineTelemetry(
            engineName = if (isRustAvailable) "RustySynth + WASAPI" else "Rust Engine Offline",
            sampleRateHz = getSampleRate(),
            maxPolyphony = getMaxPolyphony(),
            isStreamRunning = isAudioStreamRunning(),
            instrumentCount = getInstrumentCount(),
            activeSoundFontPath = getActiveSoundFontPath()
        )
    }

    fun shutdown(): Boolean {
        DesktopBassMidiSynthesizer.shutdown()
        if (!isRustAvailable) return false
        val stopSeq = DesktopRustBridge.stopRustSequencer()
        val stopStream = DesktopRustBridge.stopRustAudioStream()
        return stopSeq || stopStream
    }
}
