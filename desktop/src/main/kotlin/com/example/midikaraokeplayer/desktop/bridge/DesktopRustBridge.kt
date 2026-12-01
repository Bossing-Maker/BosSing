package com.example.midikaraokeplayer.desktop.bridge

import java.io.File
import java.nio.ByteBuffer

typealias RustBridge = DesktopRustBridge

/**
 * Native Rust Audio Engine & Synthesizer Bridge for BosSingKaraokePC (:desktop).
 * Connects Kotlin to rust_core.dll native SoundFont 2/3 synth and PCM audio rendering routines.
 */
object DesktopRustBridge {

    @Volatile
    var isRustLoaded: Boolean = false
        private set

    init {
        loadNativeLibrary()
    }

    @Synchronized
    fun loadNativeLibrary(): Boolean {
        if (isRustLoaded) return true

        val osName = System.getProperty("os.name")?.lowercase() ?: ""
        val libName = when {
            osName.contains("win") -> "rust_core.dll"
            osName.contains("mac") -> "librust_core.dylib"
            else -> "librust_core.so"
        }

        val workDir = File(System.getProperty("user.dir") ?: ".")
        val appRoot = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()

        val jarDir = runCatching {
            DesktopRustBridge::class.java.protectionDomain?.codeSource?.location?.toURI()?.let { uri ->
                File(uri).let { if (it.isFile) it.parentFile else it }
            }
        }.getOrNull()

        val candidatePaths = mutableListOf<File>()

        // 1. Fresh development build path (prioritizing freshly compiled release DLL)
        candidatePaths.add(File(workDir, "rust_core/target/release/$libName"))
        candidatePaths.add(File(workDir.parentFile ?: workDir, "rust_core/target/release/$libName"))
        candidatePaths.add(File(appRoot, "rust_core/target/release/$libName"))

        // 2. Application installation / executable directory & bin subdirectories
        candidatePaths.add(File(workDir, libName))
        candidatePaths.add(File(workDir, "bin/$libName"))
        if (jarDir != null) {
            candidatePaths.add(File(jarDir, libName))
            candidatePaths.add(File(jarDir, "bin/$libName"))
            candidatePaths.add(File(jarDir.parentFile ?: jarDir, libName))
            candidatePaths.add(File(jarDir.parentFile ?: jarDir, "bin/$libName"))
        }
        candidatePaths.add(File(appRoot, libName))
        candidatePaths.add(File(appRoot, "bin/$libName"))
        candidatePaths.add(File(appRoot, "lib/$libName"))
        candidatePaths.add(File(workDir, "build/install/desktop/$libName"))
        candidatePaths.add(File(workDir, "build/install/desktop/bin/$libName"))
        candidatePaths.add(File(workDir, "build/install/desktop/$libName"))
        candidatePaths.add(File(workDir, "build/install/desktop/bin/$libName"))

        val pathsToTry = candidatePaths.distinctBy { candidate ->
            runCatching { candidate.canonicalPath.lowercase() }.getOrElse { candidate.absolutePath.lowercase() }
        }

        val diagnostics = mutableListOf<String>()

        for (file in pathsToTry) {
            if (file.exists() && file.isFile) {
                try {
                    System.load(file.absolutePath)
                    isRustLoaded = true
                    println("🦀 Native $libName loaded successfully into DesktopRustBridge from: ${file.absolutePath}")
                    return true
                } catch (e: Throwable) {
                    val diag = "⚠️ Could not load $libName from ${file.absolutePath}: ${e.message}"
                    println(diag)
                    diagnostics.add(diag)
                }
            } else {
                diagnostics.add("Missing candidate: ${file.absolutePath}")
            }
        }

        // 3. Fallback to System.loadLibrary("rust_core")
        return try {
            System.loadLibrary("rust_core")
            isRustLoaded = true
            println("🦀 Native rust_core loaded via System.loadLibrary")
            true
        } catch (e: Throwable) {
            println("ℹ️ Native $libName NOT loaded in DesktopRustBridge. Diagnostic Summary:\n" +
                    diagnostics.take(8).joinToString("\n  • ", prefix = "  • ") +
                    "\n  • System.loadLibrary(\"rust_core\") failed: ${e.message}")
            isRustLoaded = false
            false
        }
    }

    const val USE_RUST_ARCHIVE_UNPACKER = true
    const val USE_RUST_UNPACKER = true
    const val USE_RUST_SONG_SEARCH = true
    const val USE_RUST_SEARCH = true
    const val USE_RUST_PITCH_DETECTOR = true
    const val USE_RUST_MIDI_TRANSPOSER = true
    const val USE_RUST_MELODY_EXTRACTOR = true
    const val USE_RUST_LYRIC_EXTRACTOR = true
    const val USE_RUST_ZIP_EXTRACTOR = true
    const val USE_RUST_SONGBOOK_EXPORTER = true

    @JvmStatic external fun ping(input: String): String

    @JvmStatic external fun extractSongFromBlob(blobPath: String, offset: Long, compressedLength: Int): ByteArray?

    @JvmStatic external fun extractSongFromBlobViaDirectBuffer(
        blobPath: String,
        offset: Long,
        compressedLength: Int,
        directBuffer: ByteBuffer,
        bufferCapacity: Int
    ): Int

    @JvmStatic external fun initSearchIndex(indexBytes: ByteArray?): Boolean

    @JvmStatic external fun isSearchIndexInitialized(): Boolean

    @JvmStatic external fun getSearchIndexMemoryBytes(): Long

    @JvmStatic external fun fuzzySearchInitializedCatalog(query: String, maxResults: Int): IntArray?

    @JvmStatic external fun fuzzySearchIndexBinary(indexBytes: ByteArray?, query: String, maxResults: Int): IntArray?

    @JvmStatic external fun searchIndexBinary(indexBytes: ByteArray?, query: String, maxResults: Int): IntArray?

    @JvmStatic external fun detectPitch(
        pcm: ShortArray,
        length: Int,
        sampleRate: Int,
        threshold: Float,
        minRmsThreshold: Float
    ): FloatArray?

    @JvmStatic external fun processMidi(
        midiBytes: ByteArray,
        semitones: Int,
        tempoMultiplier: Float,
        muteMelody: Boolean,
        melodyVolumeMultiplier: Float
    ): ByteArray?

    @JvmStatic external fun extractMelodyNotes(midiBytes: ByteArray): LongArray?

    @JvmStatic external fun calculateMidiVolumeNormalizationGain(midiBytes: ByteArray): Float

    @JvmStatic external fun extractLyricsRaw(midiBytes: ByteArray): String?

    @JvmStatic external fun extractZipFile(zipPath: String, targetDir: String, progressCallback: Any? = null): Boolean

    @JvmStatic external fun generateTextSongbook(
        numbers: IntArray,
        titles: Array<String>,
        artists: Array<String>,
        dateStr: String
    ): String?

    @JvmStatic external fun nativeInitRustSynth(sampleRate: Int): Boolean

    @JvmStatic external fun nativeLoadRustSoundFont(sfPath: String): Boolean

    @JvmStatic external fun nativeLoadRustSoundFontBytes(sf2Data: ByteArray): Boolean

    @JvmStatic external fun nativeGetRustInstrumentCount(): Int

    @JvmStatic external fun nativeSendRustMidiEvent(status: Int, data1: Int, data2: Int): Boolean

    @JvmStatic external fun nativeRenderAudioPcm(outBuffer: FloatArray): Int

    @JvmStatic external fun nativeResetRustSynth(): Boolean

    @JvmStatic external fun nativeStartRustAudioStream(): Boolean

    @JvmStatic external fun nativeStopRustAudioStream(): Boolean

    @JvmStatic external fun nativeRestartRustAudioStream(): Boolean

    @JvmStatic external fun nativeIsRustAudioStreamRunning(): Boolean

    @JvmStatic external fun nativeSetRustAudioVolume(volume: Float): Boolean

    @JvmStatic external fun nativeListRustOutputDevices(): Array<String>?

    @JvmStatic external fun nativeGetActiveRustOutputDevice(): String?

    @JvmStatic external fun nativeSetRustOutputDevice(deviceName: String): Boolean

    @JvmStatic external fun nativeLoadRustMidiBytes(midiBytes: ByteArray): Boolean

    @JvmStatic external fun nativePlayRustSequencer(): Boolean

    @JvmStatic external fun nativePauseRustSequencer(): Boolean

    @JvmStatic external fun nativeStopRustSequencer(): Boolean

    @JvmStatic external fun nativeSeekRustSequencerMs(positionMs: Long): Boolean

    @JvmStatic external fun nativeSetRustTranspose(semitones: Int): Boolean

    @JvmStatic external fun nativeSetRustTempoScale(scale: Float): Boolean

    @JvmStatic external fun nativeSetRustMelodyMute(channel: Int, muted: Boolean): Boolean

    @JvmStatic external fun nativeGetRustSequencerPositionMs(): Long

    @JvmStatic external fun nativeGetRustSequencerDurationMs(): Long

    @JvmStatic external fun nativeIsRustSequencerPlaying(): Boolean

    @JvmStatic external fun nativeSetMasterMusicVolume(gain: Float): Boolean

    @JvmStatic external fun nativeGetMasterMusicVolume(): Float

    @JvmStatic external fun nativeSetGuideMelodyVolume(gain: Float): Boolean

    @JvmStatic external fun nativeGetGuideMelodyVolume(): Float

    @JvmStatic external fun nativeSetMusicReverb(amount: Float): Boolean

    @JvmStatic external fun nativeGetMusicReverb(): Float

    @JvmStatic external fun nativeSetBassBoostDb(db: Float): Boolean

    @JvmStatic external fun nativeGetBassBoostDb(): Float

    @JvmStatic external fun nativeSetVocalDuckingEnabled(enabled: Boolean): Boolean

    @JvmStatic external fun nativeIsVocalDuckingEnabled(): Boolean

    @JvmStatic external fun nativeUpdateMicActivityLevel(rms: Float): Boolean

    @JvmStatic external fun nativeGetCurrentDuckingGain(): Float

    @JvmStatic external fun nativeGetCurrentMelodyDuckingGain(): Float

    @JvmStatic external fun nativeSetMaxPolyphony(voices: Int): Boolean

    @JvmStatic external fun nativeGetMaxPolyphony(): Int

    @JvmStatic external fun nativeGetSampleRate(): Int

    @JvmStatic external fun nativeGetActiveSoundFontPath(): String

    @JvmStatic external fun nativeTriggerAudioPanic(): Boolean

    fun initRustSynth(sampleRate: Int): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeInitRustSynth(sampleRate) }.getOrDefault(false)
    }

    fun loadRustSoundFont(sfPath: String): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeLoadRustSoundFont(sfPath) }.getOrDefault(false)
    }

    fun loadRustSoundFont(sf2Data: ByteArray): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeLoadRustSoundFontBytes(sf2Data) }.getOrDefault(false)
    }

    fun loadRustSoundFontBytes(sf2Data: ByteArray): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeLoadRustSoundFontBytes(sf2Data) }.getOrDefault(false)
    }

    fun getRustInstrumentCount(): Int {
        if (!isRustLoaded) return 0
        return runCatching { nativeGetRustInstrumentCount() }.getOrDefault(0)
    }

    fun sendRustMidiEvent(status: Int, data1: Int, data2: Int): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSendRustMidiEvent(status, data1, data2) }.getOrDefault(false)
    }

    fun renderAudioPcm(outBuffer: FloatArray): Int {
        if (!isRustLoaded) return 0
        return runCatching { nativeRenderAudioPcm(outBuffer) }.getOrDefault(0)
    }

    fun resetRustSynth(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeResetRustSynth() }.getOrDefault(false)
    }

    fun startRustAudioStream(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeStartRustAudioStream() }.getOrDefault(false)
    }

    fun stopRustAudioStream(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeStopRustAudioStream() }.getOrDefault(false)
    }

    fun restartRustAudioStream(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeRestartRustAudioStream() }.getOrDefault(false)
    }

    fun isRustAudioStreamRunning(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeIsRustAudioStreamRunning() }.getOrDefault(false)
    }

    fun setRustAudioVolume(volume: Float): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetRustAudioVolume(volume) }.getOrDefault(false)
    }

    fun listRustOutputDevices(): List<String> {
        if (!isRustLoaded) return emptyList()
        return runCatching {
            nativeListRustOutputDevices()
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun getActiveRustOutputDevice(): String {
        if (!isRustLoaded) return ""
        return runCatching { nativeGetActiveRustOutputDevice()?.trim().orEmpty() }.getOrDefault("")
    }

    fun setRustOutputDevice(deviceName: String): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetRustOutputDevice(deviceName.trim()) }.getOrDefault(false)
    }

    fun loadRustMidiBytes(midiBytes: ByteArray): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeLoadRustMidiBytes(midiBytes) }.getOrDefault(false)
    }

    fun playRustSequencer(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativePlayRustSequencer() }.getOrDefault(false)
    }

    fun pauseRustSequencer(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativePauseRustSequencer() }.getOrDefault(false)
    }

    fun stopRustSequencer(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeStopRustSequencer() }.getOrDefault(false)
    }

    fun seekRustSequencerMs(positionMs: Long): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSeekRustSequencerMs(positionMs) }.getOrDefault(false)
    }

    fun setRustTranspose(semitones: Int): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetRustTranspose(semitones) }.getOrDefault(false)
    }

    fun setRustTempoScale(scale: Float): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetRustTempoScale(scale) }.getOrDefault(false)
    }

    fun setRustMelodyMute(channel: Int, muted: Boolean): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetRustMelodyMute(channel, muted) }.getOrDefault(false)
    }

    fun getRustSequencerPositionMs(): Long {
        if (!isRustLoaded) return 0L
        return runCatching { nativeGetRustSequencerPositionMs() }.getOrDefault(0L)
    }

    fun getRustSequencerDurationMs(): Long {
        if (!isRustLoaded) return 0L
        return runCatching { nativeGetRustSequencerDurationMs() }.getOrDefault(0L)
    }

    fun isRustSequencerPlaying(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeIsRustSequencerPlaying() }.getOrDefault(false)
    }

    fun setMasterMusicVolume(gain: Float): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetMasterMusicVolume(gain) }.getOrDefault(false)
    }

    fun getMasterMusicVolume(): Float {
        if (!isRustLoaded) return 1.0f
        return runCatching { nativeGetMasterMusicVolume() }.getOrDefault(1.0f)
    }

    fun setGuideMelodyVolume(gain: Float): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetGuideMelodyVolume(gain) }.getOrDefault(false)
    }

    fun getGuideMelodyVolume(): Float {
        if (!isRustLoaded) return 1.0f
        return runCatching { nativeGetGuideMelodyVolume() }.getOrDefault(1.0f)
    }

    fun setMusicReverb(amount: Float): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetMusicReverb(amount) }.getOrDefault(false)
    }

    fun getMusicReverb(): Float {
        if (!isRustLoaded) return 0.35f
        return runCatching { nativeGetMusicReverb() }.getOrDefault(0.35f)
    }

    fun setBassBoostDb(db: Float): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetBassBoostDb(db) }.getOrDefault(false)
    }

    fun getBassBoostDb(): Float {
        if (!isRustLoaded) return 0.0f
        return runCatching { nativeGetBassBoostDb() }.getOrDefault(0.0f)
    }

    fun setVocalDuckingEnabled(enabled: Boolean): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetVocalDuckingEnabled(enabled) }.getOrDefault(false)
    }

    fun isVocalDuckingEnabled(): Boolean {
        if (!isRustLoaded) return true
        return runCatching { nativeIsVocalDuckingEnabled() }.getOrDefault(true)
    }

    fun updateMicActivityLevel(rms: Float): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeUpdateMicActivityLevel(rms) }.getOrDefault(false)
    }

    fun getCurrentDuckingGain(): Float {
        if (!isRustLoaded) return 1.0f
        return runCatching { nativeGetCurrentDuckingGain() }.getOrDefault(1.0f)
    }

    fun getCurrentMelodyDuckingGain(): Float {
        if (!isRustLoaded) return 1.0f
        return runCatching { nativeGetCurrentMelodyDuckingGain() }.getOrDefault(1.0f)
    }

    fun setMaxPolyphony(voices: Int): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetMaxPolyphony(voices) }.getOrDefault(false)
    }

    fun getMaxPolyphony(): Int {
        if (!isRustLoaded) return 64
        return runCatching { nativeGetMaxPolyphony() }.getOrDefault(64)
    }

    fun getSampleRate(): Int {
        if (!isRustLoaded) return 44100
        return runCatching { nativeGetSampleRate() }.getOrDefault(44100)
    }

    fun getActiveSoundFontPath(): String {
        if (!isRustLoaded) return ""
        return runCatching { nativeGetActiveSoundFontPath() }.getOrDefault("")
    }

    fun triggerAudioPanic(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeTriggerAudioPanic() }.getOrDefault(false)
    }
}

