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

        // 1. Application installation / executable directory & bin subdirectories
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

        // 2. Development build path
        candidatePaths.add(File(workDir, "rust_core/target/release/$libName"))
        candidatePaths.add(File(workDir.parentFile ?: workDir, "rust_core/target/release/$libName"))
        candidatePaths.add(File(appRoot, "rust_core/target/release/$libName"))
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

    @JvmStatic external fun nativeIsRustAudioStreamRunning(): Boolean

    @JvmStatic external fun nativeSetRustAudioVolume(volume: Float): Boolean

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

    fun isRustAudioStreamRunning(): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeIsRustAudioStreamRunning() }.getOrDefault(false)
    }

    fun setRustAudioVolume(volume: Float): Boolean {
        if (!isRustLoaded) return false
        return runCatching { nativeSetRustAudioVolume(volume) }.getOrDefault(false)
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
}

