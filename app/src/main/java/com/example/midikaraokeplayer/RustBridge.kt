package com.example.midikaraokeplayer

import java.nio.ByteBuffer
import java.nio.ByteOrder

object RustBridge {
    /**
     * Master toggle for Rust native archive unpacker.
     * Set to false to immediately fall back to the original Kotlin unpacker.
     */
    const val USE_RUST_ARCHIVE_UNPACKER = true

    /** Compatibility alias */
    const val USE_RUST_UNPACKER = USE_RUST_ARCHIVE_UNPACKER

    /**
     * Master toggle for Rust native song index search & filtering.
     * Set to false to immediately fall back to the original Kotlin search loop.
     */
    const val USE_RUST_SONG_SEARCH = true

    /** Compatibility alias */
    const val USE_RUST_SEARCH = USE_RUST_SONG_SEARCH

    /**
     * Master toggle for Rust native real-time pitch detection.
     * Set to false to fall back to pure Kotlin pitch detection.
     */
    const val USE_RUST_PITCH_DETECTOR = true
    const val USE_RUST_PITCH = USE_RUST_PITCH_DETECTOR

    /**
     * Master toggle for Rust native MIDI pitch transposer & tempo scaling engine.
     * Set to false to fall back to pure Kotlin MIDI transposer.
     */
    const val USE_RUST_MIDI_TRANSPOSER = true
    const val USE_RUST_TRANSPOSER = USE_RUST_MIDI_TRANSPOSER

    /**
     * Master toggle for Rust native lead vocal melody note extraction & volume gain calculation.
     */
    const val USE_RUST_MELODY_EXTRACTOR = true
    const val USE_RUST_MELODY = USE_RUST_MELODY_EXTRACTOR

    /**
     * Master toggle for Rust native synchronized lyric parsing.
     */
    const val USE_RUST_LYRIC_EXTRACTOR = true
    const val USE_RUST_LYRICS = USE_RUST_LYRIC_EXTRACTOR

    /**
     * Master toggle for Rust native ZIP archive extraction.
     */
    const val USE_RUST_ZIP_EXTRACTOR = true
    const val USE_RUST_ZIP = USE_RUST_ZIP_EXTRACTOR

    /**
     * Master toggle for Rust native Songbook Catalog Exporter.
     */
    const val USE_RUST_SONGBOOK_EXPORTER = true
    const val USE_RUST_SONGBOOK = USE_RUST_SONGBOOK_EXPORTER

    /** Alias for backwards compatibility */
    const val USE_RUST_ENGINE = USE_RUST_UNPACKER

    /**
     * Default capacity (256 KB) for the reusable direct ByteBuffer used across JNI unpacks.
     * Automatically grows up to MAX_DIRECT_UNPACK_BYTES (4 MB) only if a larger song is encountered.
     */
    private const val INITIAL_DIRECT_UNPACK_BYTES = 256 * 1024
    private const val MAX_DIRECT_UNPACK_BYTES = 4 * 1024 * 1024

    private val unpackBufferLock = Any()
    private var sharedDirectUnpackBuffer: ByteBuffer? = null

    init {
        System.loadLibrary("rust_core")
    }

    external fun ping(input: String): String

    /**
     * Extracts and decompresses a single song from a blob file path via fast native streaming seek.
     * Does NOT load the entire archive into memory.
     * Returns null safely on failure without crashing.
     */
    external fun extractSongFromBlob(blobPath: String, offset: Long, compressedLength: Int): ByteArray?

    /**
     * Zero-JNI-array transfer: extracts and decompresses a single song from a blob file path
     * directly into a caller-reused direct [ByteBuffer].
     * Returns the number of decompressed bytes written, or -1 on error / insufficient capacity.
     */
    external fun extractSongFromBlobIntoDirectBuffer(
        blobPath: String,
        offset: Long,
        compressedLength: Int,
        outBuffer: ByteBuffer
    ): Int

    /**
     * Zero-JNI-array transfer: extracts and decompresses a single song from a blob file path
     * directly to [outputPath] on disk in native code without allocating a JVM [ByteArray].
     * Returns the number of decompressed bytes written, or -1 on error.
     */
    external fun extractSongFromBlobToFile(
        blobPath: String,
        offset: Long,
        compressedLength: Int,
        outputPath: String
    ): Int

    /**
     * Extracts and decompresses a single song using a borrowed raw OS file descriptor (`ParcelFileDescriptor.fd`).
     *
     * FD Ownership Contract (Borrowed FD Model):
     * - Rust borrows [fd] via `std::mem::ManuallyDrop<std::fs::File>` for the duration of the synchronous JNI call
     *   and NEVER calls `close(fd)` or `dup(fd)`.
     * - The Kotlin caller retains exclusive ownership of the [android.os.ParcelFileDescriptor] and MUST close it
     *   (e.g. via `contentResolver.openFileDescriptor(uri, "r")?.use { pfd -> ... }`).
     */
    external fun extractSongFromBlobFd(fd: Int, offset: Long, compressedLength: Int): ByteArray?

    /**
     * Zero-JNI-array transfer: extracts and decompresses a single song from a borrowed raw OS file descriptor
     * (`ParcelFileDescriptor.fd`) directly into a caller-reused direct [ByteBuffer].
     * Rust never closes [fd]; the Kotlin caller closes the [android.os.ParcelFileDescriptor] via `.use {}`.
     * Returns the number of decompressed bytes written, or -1 on error / insufficient capacity.
     */
    external fun extractSongFromBlobFdIntoDirectBuffer(
        fd: Int,
        offset: Long,
        compressedLength: Int,
        outBuffer: ByteBuffer
    ): Int

    /**
     * Zero-JNI-array transfer: extracts and decompresses a single song from a borrowed raw OS file descriptor
     * (`ParcelFileDescriptor.fd`) directly to [outputPath] on disk in native code without allocating a JVM [ByteArray].
     * Rust never closes [fd]; the Kotlin caller closes the [android.os.ParcelFileDescriptor] via `.use {}`.
     * Returns the number of decompressed bytes written, or -1 on error.
     */
    external fun extractSongFromBlobFdToFile(
        fd: Int,
        offset: Long,
        compressedLength: Int,
        outputPath: String
    ): Int

    private fun ensureDirectBufferLocked(minCapacity: Int): ByteBuffer {
        val targetCap = minCapacity.coerceIn(INITIAL_DIRECT_UNPACK_BYTES, MAX_DIRECT_UNPACK_BYTES)
        val existing = sharedDirectUnpackBuffer
        if (existing != null && existing.isDirect && existing.capacity() >= targetCap) {
            existing.clear()
            return existing
        }
        val allocated = ByteBuffer.allocateDirect(targetCap).order(ByteOrder.BIG_ENDIAN)
        sharedDirectUnpackBuffer = allocated
        return allocated
    }

    /**
     * Extracts a song from a `.blob` file path into a single reused direct [ByteBuffer] across JNI
     * (avoiding `NewByteArray` + `SetByteArrayRegion` JNI allocations), and returns a sized [ByteArray].
     */
    fun extractSongFromBlobViaDirectBuffer(
        blobPath: String,
        offset: Long,
        compressedLength: Int
    ): ByteArray? {
        if (offset < 0L || compressedLength <= 0) return null
        synchronized(unpackBufferLock) {
            val estimatedCap = (compressedLength * 4).coerceIn(INITIAL_DIRECT_UNPACK_BYTES, MAX_DIRECT_UNPACK_BYTES)
            var directBuf = ensureDirectBufferLocked(estimatedCap)
            var written = extractSongFromBlobIntoDirectBuffer(blobPath, offset, compressedLength, directBuf)
            if (written < 0 && directBuf.capacity() < MAX_DIRECT_UNPACK_BYTES) {
                directBuf = ensureDirectBufferLocked(MAX_DIRECT_UNPACK_BYTES)
                written = extractSongFromBlobIntoDirectBuffer(blobPath, offset, compressedLength, directBuf)
            }
            if (written <= 0 || written > directBuf.capacity()) return null
            directBuf.position(0)
            directBuf.limit(written)
            val out = ByteArray(written)
            directBuf.get(out, 0, written)
            return out
        }
    }

    /**
     * Extracts a song from a borrowed raw file descriptor (`pfd.fd >= 0`) into a single reused direct [ByteBuffer]
     * across JNI (avoiding `NewByteArray` + `SetByteArrayRegion` JNI allocations), and returns a sized [ByteArray].
     * Rust borrows [fd] via `ManuallyDrop<File>` and never closes it.
     */
    fun extractSongFromBlobFdViaDirectBuffer(
        fd: Int,
        offset: Long,
        compressedLength: Int
    ): ByteArray? {
        if (fd < 0 || offset < 0L || compressedLength <= 0) return null
        synchronized(unpackBufferLock) {
            val estimatedCap = (compressedLength * 4).coerceIn(INITIAL_DIRECT_UNPACK_BYTES, MAX_DIRECT_UNPACK_BYTES)
            var directBuf = ensureDirectBufferLocked(estimatedCap)
            var written = extractSongFromBlobFdIntoDirectBuffer(fd, offset, compressedLength, directBuf)
            if (written < 0 && directBuf.capacity() < MAX_DIRECT_UNPACK_BYTES) {
                directBuf = ensureDirectBufferLocked(MAX_DIRECT_UNPACK_BYTES)
                written = extractSongFromBlobFdIntoDirectBuffer(fd, offset, compressedLength, directBuf)
            }
            if (written <= 0 || written > directBuf.capacity()) return null
            directBuf.position(0)
            directBuf.limit(written)
            val out = ByteArray(written)
            directBuf.get(out, 0, written)
            return out
        }
    }

    /**
     * Resolves a `content://` or `file://` URI via [android.content.ContentResolver], acquires a read-only
     * [android.os.ParcelFileDescriptor] (`"r"`), validates `pfd.fd >= 0`, and extracts/decompresses the song
     * entry using the borrowed-FD native Rust unpacker.
     *
     * Always closes the [android.os.ParcelFileDescriptor] via `.use {}` on both success and error paths,
     * and catches `SecurityException` / `FileNotFoundException` / `IOException` if a USB drive is unplugged.
     */
    fun extractSongFromUri(
        contentResolver: android.content.ContentResolver,
        uri: android.net.Uri,
        offset: Long,
        compressedLength: Int
    ): ByteArray? {
        if (offset < 0L || compressedLength <= 0) return null
        return try {
            contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val rawFd = pfd.fd
                if (rawFd < 0) return@use null
                extractSongFromBlobFdViaDirectBuffer(rawFd, offset, compressedLength)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Forwarding alias for extractSongFromBlob.
     */
    external fun unpackSongFromBlob(blobPath: String, offset: Long, length: Int): ByteArray?

    /**
     * High-speed native ZLIB decompressor for raw byte payloads.
     */
    external fun decompressZlib(compressed: ByteArray): ByteArray?

    /**
     * Initializes the contiguous memory search index from `songs.idx` bytes.
     * Stores normalized titles and artists in a single contiguous buffer (~2 MB total RAM).
     */
    external fun initSearchIndex(indexBytes: ByteArray): Boolean

    /**
     * Checks whether the native Rust contiguous search index is already initialized in memory.
     */
    external fun isSearchIndexInitialized(): Boolean

    /**
     * Returns the total memory footprint of the contiguous native search index in bytes.
     */
    external fun getSearchIndexMemoryBytes(): Long

    /**
     * Queries the pre-initialized native search index directly without passing or holding
     * the 5.5 MB `songs.idx` [ByteArray] across the JNI boundary.
     * Returns bounded top-N (default 50, max 100) matching song IDs ranked by relevance.
     */
    external fun fuzzySearchInitializedCatalog(query: String, maxResults: Int): IntArray?

    /**
     * High-speed native binary index search.
     */
    external fun searchIndexBinary(indexBytes: ByteArray?, query: String, maxResults: Int): IntArray?

    /**
     * High-speed native fuzzy catalog search across 45,000+ songs:
     * - Uses single contiguous text buffer & zero per-keystroke allocations.
     * - Fast first pass for song numbers/prefixes before fuzzy scoring.
     * - Bounded top-N (default 50, max 100) results ranked by relevance.
     */
    external fun fuzzySearchIndexBinary(indexBytes: ByteArray?, query: String, maxResults: Int): IntArray?

    /**
     * Real-time native Rust YIN Pitch Detector JNI binding.
     * Returns FloatArray [frequencyHz, midiNote, clarity, rmsEnergy, centsOff] or null.
     */
    external fun detectPitch(
        pcm: ShortArray,
        length: Int,
        sampleRate: Int,
        threshold: Float,
        minRmsThreshold: Float
    ): FloatArray?

    /**
     * Native Rust MIDI pitch transposer, tempo scaling, and lead melody guide track muting JNI binding.
     * Returns modified byte array or null.
     */
    external fun processMidi(
        midiBytes: ByteArray,
        semitones: Int,
        tempoMultiplier: Float,
        muteMelody: Boolean,
        melodyVolumeMultiplier: Float
    ): ByteArray?

    /**
     * Native Rust Melody Notes Extractor JNI binding.
     * Returns flat LongArray of quadruples: [startMs, endMs, noteNumber, channel] or null.
     */
    external fun extractMelodyNotes(midiBytes: ByteArray): LongArray?

    /**
     * Native Rust MIDI Volume Normalization Gain JNI binding.
     * Returns float volume multiplier (0.65f to 1.35f).
     */
    external fun calculateMidiVolumeNormalizationGain(midiBytes: ByteArray): Float

    /**
     * Native Rust Synchronized Karaoke Lyric Data Extractor JNI binding.
     * Returns formatted string stream containing division, tempo map, and raw lyric tokens or null.
     */
    external fun extractLyricsRaw(midiBytes: ByteArray): String?

    /**
     * Native Rust ZIP archive extractor JNI binding.
     * Extracts zip file to target directory with real-time entry and progress callback.
     */
    external fun extractZipFile(zipPath: String, targetDir: String, progressCallback: Any? = null): Boolean

    /**
     * Native Rust Songbook Text Generator JNI binding.
     * Sorts, deduplicates, and formats catalog into a printable text songbook.
     */
    external fun generateTextSongbook(
        numbers: IntArray,
        titles: Array<String>,
        artists: Array<String>,
        dateStr: String
    ): String?

    external fun nativeInitRustSynth(sampleRate: Int): Boolean

    external fun nativeLoadRustSoundFont(sfPath: String): Boolean

    external fun nativeLoadRustSoundFontBytes(sf2Data: ByteArray): Boolean

    external fun nativeGetRustInstrumentCount(): Int

    external fun nativeSendRustMidiEvent(status: Int, data1: Int, data2: Int): Boolean

    external fun nativeRenderAudioPcm(outBuffer: FloatArray): Int

    external fun nativeResetRustSynth(): Boolean

    external fun initAndroidRustEngine(sfPath: String, sampleRate: Int): Boolean

    external fun renderAndroidAudioFrames(outBuffer: ShortArray): Int

    external fun nativeLoadRustMidiBytes(midiBytes: ByteArray): Boolean

    external fun nativePlayRustSequencer(): Boolean

    external fun nativePauseRustSequencer(): Boolean

    external fun nativeStopRustAudioSequencer(): Boolean

    external fun nativeStopRustSequencer(): Boolean

    external fun nativeSeekRustSequencerMs(positionMs: Long): Boolean

    external fun nativeSetRustTranspose(semitones: Int): Boolean

    external fun nativeSetRustTempoScale(scale: Float): Boolean

    external fun nativeSetRustMelodyMute(channel: Int, muted: Boolean): Boolean

    external fun nativeSetRustMelodyGuideMode(channel: Int, mode: Int, customVolume: Float): Boolean

    external fun nativeGetRustSequencerPositionMs(): Long

    external fun nativeGetRustSequencerDurationMs(): Long

    external fun nativeIsRustSequencerPlaying(): Boolean

    external fun nativeSetMasterMusicVolume(gain: Float): Boolean

    external fun nativeSetRustGuideMelodyVolume(gain: Float): Boolean

    external fun nativeSetRustMusicReverb(amount: Float): Boolean

    external fun nativeSetBassBoostDb(db: Float): Boolean

    external fun nativeSetVocalDuckingEnabled(enabled: Boolean): Boolean

    external fun nativeUpdateMicActivityLevel(rms: Float): Boolean

    external fun nativeTriggerAudioPanic(): Boolean

    external fun nativeGetSampleRate(): Int

    external fun nativeGetActiveSoundFontPath(): String

    external fun nativeSetMaxPolyphony(voices: Int): Boolean

    external fun nativeGetMaxPolyphony(): Int
}
