package com.example.midikaraokeplayer

import java.io.File
import java.nio.ByteBuffer

/**
 * Native Rust Engine Bridge for BosSingKaraokePC & Android.
 * Dynamically loads rust_core.dll on Windows (or librust_core.so on Android/Linux)
 * and exposes ultra-fast native JNI bindings matching Java_com_example_midikaraokeplayer_RustBridge_...
 */
object RustBridge {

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

        val baseDir = File(System.getProperty("user.dir") ?: ".")

        val pathsToTry = listOf(
            File(baseDir, "rust_core/target/release/$libName"),
            File(baseDir, "rust_core/target/debug/$libName"),
            File(baseDir, libName),
            File(baseDir, "lib/$libName"),
            File(baseDir, "build/install/desktop/$libName"),
            File("E:/MidiKaraokePlayer/rust_core/target/release/$libName")
        )

        for (file in pathsToTry) {
            if (file.exists() && file.isFile) {
                try {
                    System.load(file.absolutePath)
                    isRustLoaded = true
                    println("🦀 Native $libName loaded successfully from: ${file.absolutePath}")
                    return true
                } catch (e: Throwable) {
                    println("⚠️ Could not load $libName from ${file.absolutePath}: ${e.message}")
                }
            }
        }

        try {
            System.loadLibrary("rust_core")
            isRustLoaded = true
            println("🦀 Native rust_core loaded via System.loadLibrary")
            return true
        } catch (e: Throwable) {
            println("ℹ️ Native $libName not loaded; running with pure Kotlin desktop engine.")
            return false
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

    external fun ping(input: String): String

    external fun extractSongFromBlob(blobPath: String, offset: Long, compressedLength: Int): ByteArray?

    external fun extractSongFromBlobViaDirectBuffer(
        blobPath: String,
        offset: Long,
        compressedLength: Int,
        directBuffer: ByteBuffer,
        bufferCapacity: Int
    ): Int

    external fun initSearchIndex(indexBytes: ByteArray?): Boolean

    external fun isSearchIndexInitialized(): Boolean

    external fun getSearchIndexMemoryBytes(): Long

    external fun fuzzySearchInitializedCatalog(query: String, maxResults: Int): IntArray?

    external fun fuzzySearchIndexBinary(indexBytes: ByteArray?, query: String, maxResults: Int): IntArray?

    external fun searchIndexBinary(indexBytes: ByteArray?, query: String, maxResults: Int): IntArray?

    external fun detectPitch(
        pcm: ShortArray,
        length: Int,
        sampleRate: Int,
        threshold: Float,
        minRmsThreshold: Float
    ): FloatArray?

    external fun processMidi(
        midiBytes: ByteArray,
        semitones: Int,
        tempoMultiplier: Float,
        muteMelody: Boolean,
        melodyVolumeMultiplier: Float
    ): ByteArray?

    external fun extractMelodyNotes(midiBytes: ByteArray): LongArray?

    external fun calculateMidiVolumeNormalizationGain(midiBytes: ByteArray): Float

    external fun extractLyricsRaw(midiBytes: ByteArray): String?

    external fun extractZipFile(zipPath: String, targetDir: String, progressCallback: Any? = null): Boolean

    external fun generateTextSongbook(
        numbers: IntArray,
        titles: Array<String>,
        artists: Array<String>,
        dateStr: String
    ): String?
}
