package com.example.midikaraokeplayer.desktop.lyrics

import com.example.midikaraokeplayer.desktop.model.DesktopLyricLine
import com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable
import com.example.midikaraokeplayer.desktop.model.DesktopLyricsData
import com.example.midikaraokeplayer.desktop.model.DesktopLyricsSource
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

/**
 * Standard and Enhanced .LRC lyrics file parser for :desktop.
 * Supports:
 * - Multi-timestamp line tags: [mm:ss.xx], [mm:ss.xxx], [mm:ss]
 * - Enhanced LRC inline syllable/word tags: <mm:ss.xx>, <mm:ss.xxx>, <mm:ss>
 * - Unicode text (Filipino/Tagalog, English, Spanish, CJK, etc.)
 * - Metadata header tags: [ti:Title], [ar:Artist], [offset:+/-ms]
 * - Chronological line sorting & duration computation
 */
object LrcParser {

    private val TIME_TAG_PATTERN = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val INLINE_TIME_TAG_PATTERN = Pattern.compile("<(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?>")
    private val META_TAG_PATTERN = Pattern.compile("\\[([a-zA-Z]+):(.*)]")

    private fun parseTagMs(minStr: String?, secStr: String?, fracStr: String?): Long {
        val min = minStr?.toLongOrNull() ?: 0L
        val sec = secStr?.toLongOrNull() ?: 0L
        val fracMs = when {
            fracStr == null -> 0L
            fracStr.length == 1 -> (fracStr.toLongOrNull() ?: 0L) * 100
            fracStr.length == 2 -> (fracStr.toLongOrNull() ?: 0L) * 10
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return (min * 60L * 1000L) + (sec * 1000L) + fracMs
    }

    private fun parseInlineSyllables(
        rawBody: String,
        lineStartMs: Long,
        offsetMs: Long
    ): Pair<String, List<DesktopLyricSyllable>> {
        val inlineMatcher = INLINE_TIME_TAG_PATTERN.matcher(rawBody)
        if (!inlineMatcher.find()) {
            return rawBody.trim() to emptyList()
        }

        inlineMatcher.reset()
        val rawSegments = mutableListOf<Pair<Long, String>>()
        var curStartMs = lineStartMs
        var cursor = 0

        while (inlineMatcher.find()) {
            val segText = rawBody.substring(cursor, inlineMatcher.start())
            if (segText.isNotEmpty()) {
                rawSegments.add(curStartMs to segText)
            }
            curStartMs = (parseTagMs(inlineMatcher.group(1), inlineMatcher.group(2), inlineMatcher.group(3)) + offsetMs)
                .coerceAtLeast(0L)
            cursor = inlineMatcher.end()
        }
        if (cursor < rawBody.length) {
            val tail = rawBody.substring(cursor)
            if (tail.isNotEmpty()) {
                rawSegments.add(curStartMs to tail)
            }
        }

        if (rawSegments.isEmpty()) {
            return "" to emptyList()
        }

        // Trim outer whitespace cleanly so syllable substrings align 1:1 with trimmed line text
        val firstTrimmed = rawSegments[0].second.trimStart()
        if (firstTrimmed.isEmpty() && rawSegments.size > 1) {
            rawSegments.removeAt(0)
        } else {
            rawSegments[0] = rawSegments[0].first to firstTrimmed
        }
        if (rawSegments.isNotEmpty()) {
            val lastIdx = rawSegments.lastIndex
            val lastTrimmed = rawSegments[lastIdx].second.trimEnd()
            if (lastTrimmed.isEmpty() && rawSegments.size > 1) {
                rawSegments.removeAt(lastIdx)
            } else {
                rawSegments[lastIdx] = rawSegments[lastIdx].first to lastTrimmed
            }
        }

        val cleanText = rawSegments.joinToString("") { it.second }
        val syllables = rawSegments.mapIndexed { idx, (startMs, segText) ->
            val durMs = if (idx + 1 < rawSegments.size) {
                (rawSegments[idx + 1].first - startMs).coerceAtLeast(25L)
            } else {
                400L
            }
            DesktopLyricSyllable(text = segText, startMs = startMs, durationMs = durMs)
        }
        return cleanText to syllables
    }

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
                    val totalMs = parseTagMs(timeMatcher.group(1), timeMatcher.group(2), timeMatcher.group(3))
                    timestamps.add(totalMs)
                    lastTagEnd = timeMatcher.end()
                }

                if (timestamps.isNotEmpty()) {
                    val rawBody = line.substring(lastTagEnd)
                    val firstBaseTs = (timestamps.first() + offsetMs).coerceAtLeast(0L)
                    val (cleanText, baseSyllables) = parseInlineSyllables(rawBody, firstBaseTs, offsetMs)
                    for (ts in timestamps) {
                        val lineStartMs = (ts + offsetMs).coerceAtLeast(0L)
                        val deltaMs = lineStartMs - firstBaseTs
                        val shiftedSyllables = if (baseSyllables.isEmpty() || deltaMs == 0L) {
                            baseSyllables
                        } else {
                            baseSyllables.map { syl ->
                                syl.copy(startMs = (syl.startMs + deltaMs).coerceAtLeast(0L))
                            }
                        }
                        lines.add(
                            DesktopLyricLine(
                                timestampMs = lineStartMs,
                                text = cleanText,
                                syllables = shiftedSyllables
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
            val updatedSyllables = if (line.syllables.isNotEmpty()) {
                val lastIdx = line.syllables.lastIndex
                val lastSyl = line.syllables[lastIdx]
                val lineEnd = line.timestampMs + dur
                val lastDur = (lineEnd - lastSyl.startMs).coerceIn(150L, 2500L)
                line.syllables.mapIndexed { sIdx, s ->
                    if (sIdx == lastIdx) s.copy(durationMs = lastDur) else s
                }
            } else {
                emptyList()
            }
            line.copy(durationMs = dur, syllables = updatedSyllables)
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
