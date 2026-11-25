package com.example.midikaraokeplayer.desktop.lyrics

import com.example.midikaraokeplayer.desktop.model.DesktopLyricLine
import com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable
import com.example.midikaraokeplayer.desktop.model.DesktopLyricsData
import com.example.midikaraokeplayer.desktop.model.DesktopMelodyNote
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Extracts and reconstructs synchronized karaoke lyrics from Standard MIDI Files
 * (SMF Format 0, Format 1, and .KAR files) with exact millisecond timings and syllable sweeps.
 */
object DesktopLyricsExtractor {

    private data class RawLyricToken(
        val tick: Long,
        val text: String
    )

    private data class RawNote(
        val channel: Int,
        val note: Int,
        val startTick: Long,
        var endTick: Long = 0L
    )

    private data class TempoChange(
        val tick: Long,
        val usPerQuarter: Long
    )

    fun parseMidiBytes(bytes: ByteArray): DesktopLyricsData {
        if (bytes.size < 14) return DesktopLyricsData()

        if (com.example.midikaraokeplayer.RustBridge.isRustLoaded) {
            val rustPayload = runCatching {
                com.example.midikaraokeplayer.RustBridge.extractLyricsRaw(bytes)
            }.getOrNull()

            if (!rustPayload.isNullOrEmpty()) {
                var timeDivision = 120
                val tempoChanges = mutableListOf<TempoChange>()
                val rawTokens = mutableListOf<RawLyricToken>()

                rustPayload.lineSequence().forEach { line ->
                    if (line.startsWith("DIV:")) {
                        timeDivision = line.substring(4).toIntOrNull()?.coerceAtLeast(1) ?: 120
                    } else if (line.startsWith("TEMPO:")) {
                        val parts = line.substring(6).split(',')
                        if (parts.size == 2) {
                            val tick = parts[0].toLongOrNull() ?: 0L
                            val us = parts[1].toLongOrNull() ?: 500000L
                            tempoChanges.add(TempoChange(tick, us))
                        }
                    } else if (line.startsWith("TOKEN:")) {
                        val tabIdx = line.indexOf('\t', 6)
                        if (tabIdx != -1) {
                            val tick = line.substring(6, tabIdx).toLongOrNull() ?: 0L
                            val text = line.substring(tabIdx + 1)
                            rawTokens.add(RawLyricToken(tick, text))
                        }
                    }
                }

                if (rawTokens.isNotEmpty()) {
                    tempoChanges.sortBy { it.tick }
                    rawTokens.sortBy { it.tick }
                    val assembledLines = assembleSyllablesIntoLines(rawTokens, timeDivision, tempoChanges)
                    return DesktopLyricsData(lines = assembledLines)
                }
            }
        }

        val stream = ByteArrayInputStream(bytes)

        // 1. Read MThd Chunk
        val headerTag = ByteArray(4)
        stream.read(headerTag)
        if (!headerTag.contentEquals("MThd".toByteArray(StandardCharsets.US_ASCII))) {
            return DesktopLyricsData()
        }

        read32(stream) // Header length (usually 6)
        read16(stream) // format
        val numTracks = read16(stream)
        val rawDivision = read16(stream)

        val timeDivision = if (rawDivision and 0x8000 == 0) {
            rawDivision.coerceAtLeast(1)
        } else {
            120
        }

        val tempoChanges = mutableListOf<TempoChange>()
        val rawTokens = mutableListOf<RawLyricToken>()
        val rawNotes = mutableListOf<RawNote>()

        // Default: 120 BPM (500,000 us per quarter)
        tempoChanges.add(TempoChange(tick = 0L, usPerQuarter = 500000L))

        // 2. Iterate through all tracks
        for (t in 0 until numTracks) {
            if (stream.available() < 8) break

            val trackTag = ByteArray(4)
            stream.read(trackTag)
            val trackLen = read32(stream).toInt()

            if (!trackTag.contentEquals("MTrk".toByteArray(StandardCharsets.US_ASCII))) {
                if (trackLen > 0) stream.skip(trackLen.toLong())
                continue
            }

            val trackBytes = ByteArray(trackLen)
            val readCount = stream.read(trackBytes)
            if (readCount < trackLen) break

            parseTrackEvents(trackBytes, timeDivision, tempoChanges, rawTokens, rawNotes)
        }

        tempoChanges.sortBy { it.tick }
        rawTokens.sortBy { it.tick }

        val assembledLines = if (rawTokens.isNotEmpty()) {
            assembleSyllablesIntoLines(rawTokens, timeDivision, tempoChanges)
        } else emptyList()

        val (melodyCh, melodyNotes) = extractMelodyNotes(rawNotes, rawTokens, timeDivision, tempoChanges)
        return DesktopLyricsData(lines = assembledLines, melodyNotes = melodyNotes, melodyChannel = melodyCh)
    }

    private fun parseTrackEvents(
        trackData: ByteArray,
        timeDivision: Int,
        tempoChanges: MutableList<TempoChange>,
        rawTokens: MutableList<RawLyricToken>,
        rawNotes: MutableList<RawNote>
    ) {
        val stream = ByteArrayInputStream(trackData)
        var currentTick = 0L
        var runningStatus = 0
        val activeNotes = mutableMapOf<Int, MutableMap<Int, Long>>() // channel -> (note -> startTick)

        while (stream.available() > 0) {
            val delta = readVarLen(stream)
            currentTick += delta

            var status = stream.read()
            if (status == -1) break

            if (status and 0x80 == 0) {
                val data1 = status
                status = runningStatus
                handleChannelEvent(status, data1, currentTick, stream, activeNotes, rawNotes)
                continue
            }

            runningStatus = status

            when {
                status == 0xFF -> {
                    val metaType = stream.read()
                    val length = readVarLen(stream).toInt()
                    val metaData = ByteArray(length)
                    if (length > 0) {
                        stream.read(metaData)
                    }

                    when (metaType) {
                        0x51 -> {
                            // Set Tempo: 3 bytes
                            if (length == 3) {
                                val usPerQuarter = ((metaData[0].toInt() and 0xFF) shl 16) or
                                        ((metaData[1].toInt() and 0xFF) shl 8) or
                                        (metaData[2].toInt() and 0xFF)
                                tempoChanges.add(TempoChange(tick = currentTick, usPerQuarter = usPerQuarter.toLong()))
                            }
                        }
                        0x05 -> {
                            // Lyric event
                            val text = decodeText(metaData)
                            if (text.isNotEmpty()) {
                                rawTokens.add(RawLyricToken(tick = currentTick, text = text))
                            }
                        }
                        0x01 -> {
                            // Text event (.KAR files)
                            val text = decodeText(metaData)
                            if (isLikelyLyricText(text)) {
                                rawTokens.add(RawLyricToken(tick = currentTick, text = text))
                            }
                        }
                        0x2F -> return
                    }
                }
                status in 0xF0..0xF7 -> {
                    val len = readVarLen(stream)
                    stream.skip(len)
                }
                else -> {
                    val data1 = stream.read()
                    handleChannelEvent(status, data1, currentTick, stream, activeNotes, rawNotes)
                }
            }
        }

        // Flush any unclosed notes at end of track
        for ((ch, map) in activeNotes) {
            for ((note, startTick) in map) {
                if (currentTick > startTick) {
                    rawNotes.add(RawNote(ch, note, startTick, currentTick))
                }
            }
        }
    }

    private fun handleChannelEvent(
        status: Int,
        data1: Int,
        currentTick: Long,
        stream: InputStream,
        activeNotes: MutableMap<Int, MutableMap<Int, Long>>,
        rawNotes: MutableList<RawNote>
    ) {
        val command = status and 0xF0
        val channel = status and 0x0F
        when (command) {
            0x90 -> {
                val velocity = stream.read()
                if (velocity > 0) {
                    val chMap = activeNotes.getOrPut(channel) { mutableMapOf() }
                    val prevStart = chMap.put(data1, currentTick)
                    if (prevStart != null && currentTick > prevStart) {
                        rawNotes.add(RawNote(channel, data1, prevStart, currentTick))
                    }
                } else {
                    val chMap = activeNotes[channel]
                    val start = chMap?.remove(data1)
                    if (start != null && currentTick > start) {
                        rawNotes.add(RawNote(channel, data1, start, currentTick))
                    }
                }
            }
            0x80 -> {
                val velocity = stream.read()
                val chMap = activeNotes[channel]
                val start = chMap?.remove(data1)
                if (start != null && currentTick > start) {
                    rawNotes.add(RawNote(channel, data1, start, currentTick))
                }
            }
            0xA0, 0xB0, 0xE0 -> {
                stream.read()
            }
            0xC0, 0xD0 -> {}
        }
    }

    private fun extractMelodyNotes(
        rawNotes: List<RawNote>,
        tokens: List<RawLyricToken>,
        timeDivision: Int,
        tempoChanges: List<TempoChange>
    ): Pair<Int, List<DesktopMelodyNote>> {
        if (rawNotes.isEmpty()) return Pair(0, emptyList())

        val tokenTicks = tokens.map { it.tick }
        val tolerance = (timeDivision / 2).coerceAtLeast(24)

        // Find channel that best aligns with vocal lyric timings
        val channelScores = mutableMapOf<Int, Int>()
        for (note in rawNotes) {
            if (note.channel == 9) continue // Percussion/Drum track
            if (note.note in 36..96) {
                val matchesLyric = tokenTicks.any { kotlin.math.abs(it - note.startTick) <= tolerance }
                val weight = if (matchesLyric) 15 else 1
                channelScores[note.channel] = (channelScores[note.channel] ?: 0) + weight
            }
        }

        val bestChannel = channelScores.maxByOrNull { it.value }?.key ?: 0

        val notes = rawNotes
            .filter { it.channel == bestChannel && it.note in 36..96 && it.endTick > it.startTick }
            .sortedBy { it.startTick }
            .map { note ->
                val startMs = tickToMs(note.startTick, timeDivision, tempoChanges)
                val endMs = tickToMs(note.endTick, timeDivision, tempoChanges)
                val durationMs = (endMs - startMs).coerceAtLeast(60L)
                DesktopMelodyNote(
                    noteNumber = note.note,
                    startMs = startMs,
                    durationMs = durationMs
                )
            }
        return Pair(bestChannel, notes)
    }

    private fun isLikelyLyricText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("@") || trimmed.startsWith("#") || trimmed.startsWith("Copy") || trimmed.startsWith("(C)")) {
            return false
        }
        return true
    }

    private fun decodeText(bytes: ByteArray): String {
        return try {
            val utf8 = String(bytes, StandardCharsets.UTF_8)
            if (utf8.contains('\uFFFD')) {
                String(bytes, Charset.forName("windows-1252"))
            } else {
                utf8
            }
        } catch (_: Exception) {
            String(bytes, StandardCharsets.ISO_8859_1)
        }
    }

    private fun assembleSyllablesIntoLines(
        tokens: List<RawLyricToken>,
        timeDivision: Int,
        tempoChanges: List<TempoChange>
    ): List<DesktopLyricLine> {
        val lines = mutableListOf<DesktopLyricLine>()
        val currentLineBuilder = StringBuilder()
        val currentSyllables = mutableListOf<DesktopLyricSyllable>()
        var currentLineStartTick = -1L
        var lastTokenTick = 0L

        fun flushLine() {
            val lineText = currentLineBuilder.toString().trim()
            if (lineText.isNotEmpty() && currentLineStartTick != -1L) {
                val lineStartMs = tickToMs(currentLineStartTick, timeDivision, tempoChanges)

                val finalizedSyllables = mutableListOf<DesktopLyricSyllable>()
                for (i in currentSyllables.indices) {
                    val syl = currentSyllables[i]
                    val nextStart = if (i + 1 < currentSyllables.size) {
                        currentSyllables[i + 1].startMs
                    } else {
                        val lastMs = tickToMs(lastTokenTick, timeDivision, tempoChanges)
                        (lastMs + 400L).coerceAtLeast(syl.startMs + 300L)
                    }
                    val dur = (nextStart - syl.startMs).coerceAtLeast(150L)
                    finalizedSyllables.add(syl.copy(durationMs = dur))
                }

                val lastSylEnd = finalizedSyllables.lastOrNull()?.let { it.startMs + it.durationMs } ?: (lineStartMs + 2000L)
                val lineDuration = (lastSylEnd - lineStartMs).coerceAtLeast(1000L)

                lines.add(
                    DesktopLyricLine(
                        timestampMs = lineStartMs,
                        text = lineText,
                        durationMs = lineDuration,
                        syllables = finalizedSyllables
                    )
                )
            }
            currentLineBuilder.clear()
            currentSyllables.clear()
            currentLineStartTick = -1L
        }

        for (token in tokens) {
            val raw = token.text
            val isExplicitBreak = raw.startsWith("/") || raw.startsWith("\\") || raw.contains("\n") || raw.contains("\r")
            val clean = raw.replace("/", "").replace("\\", "").replace("\r", "").replace("\n", "")

            if (isExplicitBreak && currentLineBuilder.isNotEmpty()) {
                flushLine()
            }

            if (clean.isNotEmpty()) {
                val tokenMs = tickToMs(token.tick, timeDivision, tempoChanges)
                if (currentLineStartTick == -1L) {
                    currentLineStartTick = token.tick
                }

                val prevChar = if (currentLineBuilder.isNotEmpty()) currentLineBuilder.last() else ' '
                val firstCleanChar = clean.first()
                val lastWordInBuilder = currentLineBuilder.toString().substringAfterLast(' ')
                val isCamelCaseWordBoundary = currentLineBuilder.isNotEmpty() &&
                        !currentLineBuilder.endsWith(" ") &&
                        !clean.startsWith(" ") &&
                        prevChar.isLetter() &&
                        prevChar != '\'' && prevChar != '-' &&
                        firstCleanChar.isUpperCase() &&
                        (prevChar.isLowerCase() || (lastWordInBuilder.length >= 2 && clean == "I"))

                val textToAppend = if (isCamelCaseWordBoundary) " $clean" else clean
                currentLineBuilder.append(textToAppend)
                currentSyllables.add(DesktopLyricSyllable(text = textToAppend, startMs = tokenMs, durationMs = 0L))
                lastTokenTick = token.tick
            }
        }

        flushLine()
        return lines
    }

    private fun tickToMs(tick: Long, timeDivision: Int, tempoChanges: List<TempoChange>): Long {
        if (tick <= 0L) return 0L

        var accumulatedMs = 0.0
        var prevTick = 0L
        var currentUsPerQuarter = 500000L

        for (change in tempoChanges) {
            if (change.tick >= tick) break
            val deltaTicks = change.tick - prevTick
            accumulatedMs += (deltaTicks * currentUsPerQuarter).toDouble() / (timeDivision * 1000.0)
            prevTick = change.tick
            currentUsPerQuarter = change.usPerQuarter
        }

        val remainingTicks = tick - prevTick
        accumulatedMs += (remainingTicks * currentUsPerQuarter).toDouble() / (timeDivision * 1000.0)
        return accumulatedMs.toLong()
    }

    private fun readVarLen(stream: InputStream): Long {
        var value = 0L
        var byte: Int
        do {
            byte = stream.read()
            if (byte == -1) break
            value = (value shl 7) or (byte and 0x7F).toLong()
        } while (byte and 0x80 != 0)
        return value
    }

    private fun read16(stream: InputStream): Int {
        val b1 = stream.read()
        val b2 = stream.read()
        return (b1 shl 8) or b2
    }

    private fun read32(stream: InputStream): Long {
        val b1 = stream.read().toLong()
        val b2 = stream.read().toLong()
        val b3 = stream.read().toLong()
        val b4 = stream.read().toLong()
        return (b1 shl 24) or (b2 shl 16) or (b3 shl 8) or b4
    }
}
