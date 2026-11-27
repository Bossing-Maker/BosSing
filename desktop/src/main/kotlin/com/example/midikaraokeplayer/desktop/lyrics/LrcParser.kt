package com.example.midikaraokeplayer.desktop.lyrics

import com.example.midikaraokeplayer.desktop.model.DesktopLyricLine
import com.example.midikaraokeplayer.desktop.model.DesktopLyricsData
import com.example.midikaraokeplayer.desktop.model.DesktopLyricsSource
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

/**
 * Standard .LRC lyrics file parser for :desktop.
 * Supports:
 * - Multi-timestamp line tags: [mm:ss.xx], [mm:ss.xxx], [mm:ss]
 * - Unicode text (Filipino/Tagalog, English, Spanish, CJK, etc.)
 * - Metadata header tags: [ti:Title], [ar:Artist], [offset:+/-ms]
 * - Chronological line sorting & duration computation
 */
object LrcParser {

    private val TIME_TAG_PATTERN = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val META_TAG_PATTERN = Pattern.compile("\\[([a-zA-Z]+):(.*)]")

    fun parse(inputStream: InputStream): DesktopLyricsData {
        val lines = mutableListOf<DesktopLyricLine>()
        var title: String? = null
        var artist: String? = null
        var offsetMs = 0L

        val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))
        reader.useLines { rawLines ->
            for (rawLine in rawLines) {
                var line = rawLine.trim()
                if (line.isEmpty()) continue

                if (line.startsWith("\uFEFF")) {
                    line = line.substring(1).trim()
                }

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

                    val totalMs = (min * 60L * 1000L) + (sec * 1000L) + fracMs
                    timestamps.add(totalMs)
                    lastTagEnd = timeMatcher.end()
                }

                if (timestamps.isNotEmpty()) {
                    val text = line.substring(lastTagEnd).trim()
                    for (ts in timestamps) {
                        lines.add(
                            DesktopLyricLine(
                                timestampMs = (ts + offsetMs).coerceAtLeast(0L),
                                text = text
                            )
                        )
                    }
                }
            }
        }

        lines.sortBy { it.timestampMs }

        val finalizedLines = lines.mapIndexed { index, line ->
            val nextStart = if (index + 1 < lines.size) lines[index + 1].timestampMs else (line.timestampMs + 4000L)
            val dur = (nextStart - line.timestampMs).coerceIn(800L, 8000L)
            line.copy(durationMs = dur)
        }

        return DesktopLyricsData(
            lines = finalizedLines,
            source = if (finalizedLines.isNotEmpty()) DesktopLyricsSource.EXTERNAL_LRC else DesktopLyricsSource.NONE,
            title = title,
            artist = artist,
            offsetMs = offsetMs
        )
    }

    fun parseFile(file: File): DesktopLyricsData {
        if (!file.exists() || !file.isFile || file.length() == 0L) return DesktopLyricsData()
        return file.inputStream().use { parse(it) }
    }

    fun parseString(lrcContent: String): DesktopLyricsData {
        return parse(lrcContent.byteInputStream(StandardCharsets.UTF_8))
    }
}
