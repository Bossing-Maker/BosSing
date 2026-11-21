package com.example.midikaraokeplayer.lyrics

import android.content.Context
import android.net.Uri
import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.LyricsData
import com.example.midikaraokeplayer.model.LyricsSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages karaoke lyrics state, automatic embedded extraction,
 * external .LRC file loading, and real-time playback synchronization.
 */
class LyricsManager(private val context: Context) {

    private val _lyricsState = MutableStateFlow(LyricsData())
    val lyricsState: StateFlow<LyricsData> = _lyricsState.asStateFlow()

    /**
     * High-speed in-memory lyric extractor.
     * Extracts embedded lyrics directly from raw MIDI bytes without re-reading from disk/USB.
     */
    fun onMidiLoaded(rawBytes: ByteArray, companionUri: Uri? = null): LyricsData {
        val extracted = MidiLyricsExtractor.parseMidiBytes(rawBytes)
        if (extracted.hasLyrics) {
            _lyricsState.value = extracted
            return extracted
        }

        if (companionUri != null) {
            findCompanionLrcUri(companionUri)?.let { lrcUri ->
                loadExternalLrc(lrcUri).getOrNull()?.let { lrcData ->
                    if (lrcData.hasLyrics) {
                        return lrcData
                    }
                }
            }
        }

        val result = LyricsData(lines = emptyList(), source = LyricsSource.NONE)
        _lyricsState.value = result
        return result
    }

    /**
     * Attempts to extract embedded lyrics from the selected MIDI file.
     * If no embedded lyrics exist, automatically checks for a companion .lrc file
     * (e.g. MySong.mid -> MySong.lrc in the same directory).
     * If no lyrics exist anywhere, state is set to [LyricsSource.NONE].
     */
    fun onMidiLoaded(uri: Uri): LyricsData {
        // 1. Check embedded MIDI lyrics (Meta 0x05 / 0x01)
        val extracted = MidiLyricsExtractor.extractLyrics(context, uri).getOrNull()
        if (extracted != null && extracted.hasLyrics) {
            _lyricsState.value = extracted
            return extracted
        }

        // 2. Check for companion .lrc file with matching base name
        findCompanionLrcUri(uri)?.let { lrcUri ->
            loadExternalLrc(lrcUri).getOrNull()?.let { lrcData ->
                if (lrcData.hasLyrics) {
                    return lrcData
                }
            }
        }

        val result = LyricsData(lines = emptyList(), source = LyricsSource.NONE)
        _lyricsState.value = result
        return result
    }

    /**
     * Finds a companion .lrc file in the same directory as the given media file.
     */
    fun findCompanionLrcUri(uri: Uri): Uri? {
        if (uri.scheme == "file") {
            val path = uri.path ?: return null
            val file = java.io.File(path)
            val parent = file.parentFile ?: return null
            val baseName = file.nameWithoutExtension
            val candidates = listOf(
                java.io.File(parent, "$baseName.lrc"),
                java.io.File(parent, "$baseName.LRC"),
                java.io.File(parent, "$baseName.txt")
            )
            for (c in candidates) {
                if (c.exists() && c.isFile && c.length() > 0) {
                    return Uri.fromFile(c)
                }
            }
        }
        return null
    }

    /**
     * Loads an external .LRC lyrics file.
     */
    fun loadExternalLrc(uri: Uri): Result<LyricsData> {
        return runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open .lrc file stream.")
            val parsed = stream.use { LrcParser.parse(it) }
            if (!parsed.hasLyrics) {
                throw IllegalArgumentException("The selected .lrc file does not contain valid synchronized lyrics.")
            }
            _lyricsState.value = parsed
            parsed
        }
    }

    /**
     * Clears current lyrics and resets to [LyricsSource.NONE].
     */
    fun clearLyrics() {
        _lyricsState.value = LyricsData(lines = emptyList(), source = LyricsSource.NONE)
    }

    /**
     * Adjusts the global timing offset in milliseconds (positive = earlier, negative = later).
     */
    fun adjustOffset(deltaMs: Long) {
        val current = _lyricsState.value
        if (current.hasLyrics) {
            val updatedLines = current.lines.map {
                it.copy(timestampMs = (it.timestampMs + deltaMs).coerceAtLeast(0L))
            }
            _lyricsState.value = current.copy(
                lines = updatedLines,
                offsetMs = current.offsetMs + deltaMs
            )
        }
    }

    companion object {
        /**
         * Calculates the currently active lyric line index based on song position in milliseconds.
         */
        fun findActiveIndex(lines: List<LyricLine>, currentPositionMs: Long): Int {
            if (lines.isEmpty()) return 0
            if (currentPositionMs < lines.first().timestampMs) return 0
            if (currentPositionMs >= lines.last().timestampMs) return lines.lastIndex

            var low = 0
            var high = lines.size - 1

            while (low <= high) {
                val mid = (low + high) ushr 1
                val midLine = lines[mid]

                if (midLine.timestampMs <= currentPositionMs) {
                    if (mid == lines.lastIndex || lines[mid + 1].timestampMs > currentPositionMs) {
                        return mid
                    }
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }

            return 0
        }
    }
}
