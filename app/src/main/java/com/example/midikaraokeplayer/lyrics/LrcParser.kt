package com.example.midikaraokeplayer.lyrics

import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.LyricsData
import com.example.midikaraokeplayer.model.LyricsSource
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

/**
 * Standard .LRC lyrics file parser.
 * Supports:
 * - Multi-timestamp line tags: [mm:ss.xx], [mm:ss.xxx], [mm:ss]
 * - Unicode text (Filipino/Tagalog, English, Spanish, CJK, etc.)
 * - Metadata header tags: [ti:Title], [ar:Artist], [offset:+/-ms]
 * - Chronological line sorting
 */
object LrcParser {

    private val TIME_TAG_PATTERN = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val META_TAG_PATTERN = Pattern.compile("\\[([a-zA-Z]+):(.*)]")

    /**
     * Parses an LRC file from an [InputStream].
     */
    fun parse(inputStream: InputStream): LyricsData {
        val lines = mutableListOf<LyricLine>()
        var title: String? = null
        var artist: String? = null
        var offsetMs = 0L

        // Read using UTF-8 with BOM stripping
        val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))
        reader.useLines { rawLines ->
            for (rawLine in rawLines) {
                var line = rawLine.trim()
                if (line.isEmpty()) continue

                // Remove UTF-8 BOM if present at the start of the first line
                if (line.startsWith("\uFEFF")) {
                    line = line.substring(1).trim()
                }

                // Check for metadata tags (e.g., [ti:Song Title], [ar:Artist], [offset:500])
                val metaMatcher = META_TAG_PATTERN.matcher(line)
                if (metaMatcher.matches()) {
                    val tag = metaMatcher.group(1)?.lowercase() ?: ""
                    val value = metaMatcher.group(2)?.trim() ?: ""
                    when (tag) {
                        "ti" -> title = value
                        "ar" -> artist = value
                        "offset" -> offsetMs = value.toLongOrNull() ?: 0L
                    }
                    continue
                }

                // Check for time tags (could be multiple per line: [00:12.34][00:45.67] lyrics)
                val timeMatcher = TIME_TAG_PATTERN.matcher(line)
                val timestamps = mutableListOf<Long>()
                var lastTagEnd = 0

                while (timeMatcher.find()) {
                    val min = timeMatcher.group(1)?.toLongOrNull() ?: 0L
                    val sec = timeMatcher.group(2)?.toLongOrNull() ?: 0L
                    val fracStr = timeMatcher.group(3)

                    val fracMs = when {
                        fracStr == null -> 0L
                        fracStr.length == 1 -> (fracStr.toLongOrNull() ?: 0L) * 100
                        fracStr.length == 2 -> (fracStr.toLongOrNull() ?: 0L) * 10
                        else -> fracStr.take(3).toLongOrNull() ?: 0L
                    }

                    val totalMs = (min * 60 * 1000) + (sec * 1000) + fracMs
                    timestamps.add(totalMs)
                    lastTagEnd = timeMatcher.end()
                }

                if (timestamps.isNotEmpty()) {
                    val text = line.substring(lastTagEnd).trim()
                    // Don't discard empty lines if they act as musical breaks, but clean up punctuation
                    for (ts in timestamps) {
                        lines.add(LyricLine(timestampMs = ts + offsetMs, text = text))
                    }
                }
            }
        }

        // Sort chronologically by timestamp
        lines.sortBy { it.timestampMs }

        // Compute line durations based on subsequent lines and heal any split words
        val finalizedLines = lines.mapIndexed { index, line ->
            val nextStart = if (index + 1 < lines.size) lines[index + 1].timestampMs else (line.timestampMs + 4000L)
            val dur = (nextStart - line.timestampMs).coerceIn(800L, 8000L)
            MidiLyricsExtractor.healSplitWords(line.copy(durationMs = dur))
        }

        return LyricsData(
            lines = finalizedLines,
            source = if (finalizedLines.isNotEmpty()) LyricsSource.EXTERNAL_LRC else LyricsSource.NONE,
            title = title,
            artist = artist,
            offsetMs = offsetMs
        )
    }

    /**
     * Parses an LRC string directly.
     */
    fun parseString(lrcContent: String): LyricsData {
        return parse(lrcContent.byteInputStream(StandardCharsets.UTF_8))
    }
}
