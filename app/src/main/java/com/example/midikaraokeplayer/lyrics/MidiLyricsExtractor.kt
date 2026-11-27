package com.example.midikaraokeplayer.lyrics

import android.content.Context
import android.net.Uri
import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.LyricsData
import com.example.midikaraokeplayer.model.LyricsSource
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Extracts and reconstructs synchronized karaoke lyrics from Standard MIDI Files
 * (SMF Format 0, Format 1, and .KAR files).
 *
 * Supports:
 * - Meta Event 0x05 (Lyric) and Meta Event 0x01 (Text)
 * - Multi-track tempo map tracking (0x51 Set Tempo) for exact millisecond calculations
 * - Syllable reassembly into natural lyric lines (handling '/', '\', whitespace, and time gap boundaries)
 * - Resilient charset decoding (UTF-8 with Windows-1252/ISO-8859-1 fallback)
 */
object MidiLyricsExtractor {

    private data class RawLyricToken(
        val tick: Long,
        val text: String
    )

    private data class TempoChange(
        val tick: Long,
        val usPerQuarter: Long
    )

    /**
     * Extracts lyrics from a MIDI file Uri.
     */
    fun extractLyrics(context: Context, uri: Uri): Result<LyricsData> {
        return runCatching {
            val bytes = try {
                if (uri.scheme == "file") {
                    val path = uri.path
                    if (path != null && java.io.File(path).exists()) {
                        java.io.File(path).readBytes()
                    } else {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
            } catch (_: Exception) {
                null
            } ?: throw IllegalStateException("Could not read MIDI file bytes.")
            parseMidiBytes(bytes)
        }
    }

    /**
     * Parses raw MIDI byte array and extracts assembled synchronized lyric lines.
     */
    fun parseMidiBytes(data: ByteArray): LyricsData {
        if (data.size < 14) return LyricsData(lines = emptyList(), source = LyricsSource.NONE)

        if (com.example.midikaraokeplayer.RustBridge.USE_RUST_LYRIC_EXTRACTOR) {
            val rustPayload = runCatching {
                com.example.midikaraokeplayer.RustBridge.extractLyricsRaw(data)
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
                    return LyricsData(
                        lines = assembledLines,
                        source = if (assembledLines.isNotEmpty()) LyricsSource.EMBEDDED_MIDI else LyricsSource.NONE
                    )
                }
            }
        }

        val stream = ByteArrayInputStream(data)

        // 1. Read MThd Chunk
        val headerTag = ByteArray(4)
        stream.read(headerTag)
        if (!headerTag.contentEquals("MThd".toByteArray(StandardCharsets.US_ASCII))) {
            return LyricsData(lines = emptyList(), source = LyricsSource.NONE)
        }

        read32(stream) // Header length (usually 6)
        val format = read16(stream)
        val numTracks = read16(stream)
        val rawDivision = read16(stream)

        // Division: ticks per quarter note
        val timeDivision = if (rawDivision and 0x8000 == 0) {
            rawDivision.coerceAtLeast(1)
        } else {
            // SMPTE fallback
            120
        }

        val tempoChanges = mutableListOf<TempoChange>()
        val rawTokens = mutableListOf<RawLyricToken>()

        // Initial default tempo: 120 BPM (500,000 microseconds per quarter note)
        tempoChanges.add(TempoChange(tick = 0L, usPerQuarter = 500000L))

        // 2. Iterate through all tracks
        for (t in 0 until numTracks) {
            if (stream.available() < 8) break

            val trackTag = ByteArray(4)
            stream.read(trackTag)
            val trackLen = read32(stream).toInt()

            if (!trackTag.contentEquals("MTrk".toByteArray(StandardCharsets.US_ASCII))) {
                // Skip unknown chunk
                if (trackLen > 0) stream.skip(trackLen.toLong())
                continue
            }

            val trackBytes = ByteArray(trackLen)
            val readCount = stream.read(trackBytes)
            if (readCount < trackLen) break

            parseTrackEvents(trackBytes, tempoChanges, rawTokens)
        }

        if (rawTokens.isEmpty()) {
            return LyricsData(lines = emptyList(), source = LyricsSource.NONE)
        }

        // Sort tempo changes by tick
        tempoChanges.sortBy { it.tick }

        // Sort tokens by tick
        rawTokens.sortBy { it.tick }

        // 3. Convert ticks to milliseconds and assemble syllables into lines
        val assembledLines = assembleSyllablesIntoLines(rawTokens, timeDivision, tempoChanges)

        return LyricsData(
            lines = assembledLines,
            source = if (assembledLines.isNotEmpty()) LyricsSource.EMBEDDED_MIDI else LyricsSource.NONE
        )
    }

    private fun parseTrackEvents(
        trackData: ByteArray,
        tempoChanges: MutableList<TempoChange>,
        rawTokens: MutableList<RawLyricToken>
    ) {
        val stream = ByteArrayInputStream(trackData)
        var currentTick = 0L
        var runningStatus = 0

        while (stream.available() > 0) {
            val delta = readVarLen(stream)
            currentTick += delta

            var status = stream.read()
            if (status == -1) break

            if (status and 0x80 == 0) {
                // Running status
                val data1 = status
                status = runningStatus
                handleChannelEvent(status, data1, stream)
                continue
            }

            runningStatus = status

            when {
                status == 0xFF -> {
                    // Meta Event: 0xFF <type> <len> <data>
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
                            // Text event (commonly used in .KAR and format 0/1 MIDI karaoke files)
                            val text = decodeText(metaData)
                            // Filter out copyright notices, title cards, or track names in text events
                            if (isLikelyLyricText(text)) {
                                rawTokens.add(RawLyricToken(tick = currentTick, text = text))
                            }
                        }
                        0x2F -> {
                            // End of track
                            return
                        }
                    }
                }
                status in 0xF0..0xF7 -> {
                    // SysEx
                    val len = readVarLen(stream)
                    stream.skip(len)
                }
                else -> {
                    // Standard channel voice messages
                    val data1 = stream.read()
                    handleChannelEvent(status, data1, stream)
                }
            }
        }
    }

    private fun handleChannelEvent(status: Int, data1: Int, stream: InputStream) {
        val command = status and 0xF0
        when (command) {
            0xC0, 0xD0 -> {
                // Program Change or Channel Aftertouch (1 data byte, already read as data1)
            }
            0x80, 0x90, 0xA0, 0xB0, 0xE0 -> {
                // Note Off, Note On, Key Aftertouch, Control Change, Pitch Bend (2 data bytes)
                stream.read()
            }
        }
    }

    private fun isLikelyLyricText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        // Exclude common sequence markers
        if (trimmed.startsWith("@") || trimmed.startsWith("#") || trimmed.startsWith("Copy") || trimmed.startsWith("(C)")) {
            return false
        }
        return true
    }

    private fun decodeText(bytes: ByteArray): String {
        return try {
            val utf8 = String(bytes, StandardCharsets.UTF_8)
            if (utf8.contains('\uFFFD')) {
                // Fallback to Windows-1252 / ISO-8859-1 for older localized .kar files
                String(bytes, Charset.forName("windows-1252"))
            } else {
                utf8
            }
        } catch (_: Exception) {
            String(bytes, StandardCharsets.ISO_8859_1)
        }
    }

    /**
     * Groups raw syllables/words into full displayable karaoke lyric lines with syllable-level timing.
     * Intelligently builds complete, natural sentences (e.g. merging short phrases like "TILA IBON"
     * and "KUNG LUMIPAT" into "TILA IBON KUNG LUMIPAT") rather than breaking prematurely on every slash or measure.
     */
    private fun assembleSyllablesIntoLines(
        tokens: List<RawLyricToken>,
        timeDivision: Int,
        tempoChanges: List<TempoChange>
    ): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        val currentLineBuilder = StringBuilder()
        val currentSyllables = mutableListOf<com.example.midikaraokeplayer.model.LyricSyllable>()
        var currentLineStartTick = -1L
        var lastTokenTick = 0L

        fun flushLine() {
            val lineText = currentLineBuilder.toString().trim()
            if (lineText.isNotEmpty() && currentLineStartTick != -1L) {
                val lineStartMs = tickToMs(currentLineStartTick, timeDivision, tempoChanges)

                // Compute exact durations for each syllable
                val finalizedSyllables = mutableListOf<com.example.midikaraokeplayer.model.LyricSyllable>()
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

                val rawLine = LyricLine(
                    timestampMs = lineStartMs,
                    text = lineText,
                    durationMs = lineDuration,
                    syllables = finalizedSyllables
                )
                lines.add(healSplitWords(rawLine))
            }
            currentLineBuilder.clear()
            currentSyllables.clear()
            currentLineStartTick = -1L
        }

        for (token in tokens) {
            val raw = token.text
            val isHardBreak = raw.startsWith("\\") || raw.contains("\n") || raw.contains("\r")
            val isSlash = raw.startsWith("/")
            val cleanText = raw.replace("/", "").replace("\\", "").replace("\r", "").replace("\n", "")

            val currentMs = tickToMs(token.tick, timeDivision, tempoChanges)
            val lastMs = if (currentLineStartTick != -1L) tickToMs(lastTokenTick, timeDivision, tempoChanges) else 0L
            val timeGapMs = if (currentLineStartTick != -1L) currentMs - lastMs else 0L

            // Break on:
            // 1) Explicit stanza/newline break (\, \n, \r), OR
            // 2) Musical cadence slash (/), OR
            // 3) Long musical pause (> 2500ms)
            val shouldBreak = (isHardBreak || isSlash || timeGapMs > 2500L) && currentLineBuilder.isNotEmpty()

            if (shouldBreak) {
                flushLine()
            }

            if (currentLineStartTick == -1L) {
                currentLineStartTick = token.tick
            }

            if (cleanText.isNotEmpty()) {
                val isAfterPunctuation = currentLineBuilder.isNotEmpty() &&
                        ",.!?;:".contains(currentLineBuilder.last())
                val isExplicitPhraseGap = timeGapMs > 1800L &&
                        cleanText.length > 1 &&
                        !isSplitSyllable(currentLineBuilder.toString(), cleanText)

                // Detect CamelCase or glued pronoun/word boundaries in MIDI karaoke tokens:
                // e.g. "When" + "I" -> "When I", "Should" + "I" -> "Should I", "Pag-ibig" + "Ko" -> "Pag-ibig Ko"
                // In .kar/MIDI files, an uppercase letter starting a new token after a lowercase letter
                // (or after a multi-letter word) indicates a new word that was missing a space.
                val prevChar = if (currentLineBuilder.isNotEmpty()) currentLineBuilder.last() else ' '
                val firstCleanChar = cleanText.first()
                val lastWordInBuilder = currentLineBuilder.toString().substringAfterLast(' ')
                val isCamelCaseWordBoundary = currentLineBuilder.isNotEmpty() &&
                        prevChar.isLetter() &&
                        prevChar != '\'' && prevChar != '-' &&
                        firstCleanChar.isUpperCase() &&
                        (prevChar.isLowerCase() || (lastWordInBuilder.length >= 2 && cleanText == "I"))

                val needsSpace = currentLineBuilder.isNotEmpty() &&
                        !currentLineBuilder.endsWith(" ") &&
                        !cleanText.startsWith(" ") &&
                        (isAfterPunctuation || isExplicitPhraseGap || isCamelCaseWordBoundary)

                val textToAppend = if (needsSpace) " $cleanText" else cleanText
                currentLineBuilder.append(textToAppend)
                currentSyllables.add(
                    com.example.midikaraokeplayer.model.LyricSyllable(
                        text = textToAppend,
                        startMs = currentMs
                    )
                )
            }
            lastTokenTick = token.tick
        }

        flushLine()

        // Pass 1: Consolidate only tiny 1-word fragments into natural phrases
        val consolidatedLines = consolidateIntoSentences(lines)

        // Pass 2: Ensure Songhubs-style 3-to-4 words per line phrasing for long sentences
        val phrasedLines = splitLongPhrases(consolidatedLines).toMutableList()

        // Clamp line durations so they smoothly connect to the next line without overflowing
        for (i in 0 until phrasedLines.size - 1) {
            val nextStart = phrasedLines[i + 1].timestampMs
            val maxAllowedDur = (nextStart - phrasedLines[i].timestampMs).coerceAtLeast(500L)
            if (phrasedLines[i].durationMs > maxAllowedDur) {
                phrasedLines[i] = phrasedLines[i].copy(durationMs = maxAllowedDur)
            }
        }

        // Pass 3: Final pass to ensure all lines and syllables have split words healed
        return phrasedLines.map { healSplitWords(it) }
    }

    /**
     * Consolidates tiny single-word orphan fragments into complete phrases
     * while preserving 3-to-4 word Songhubs line structure.
     */
    private fun consolidateIntoSentences(rawLines: List<LyricLine>): List<LyricLine> {
        if (rawLines.size <= 1) return rawLines

        val consolidated = mutableListOf<LyricLine>()
        var current = rawLines[0]

        for (i in 1 until rawLines.size) {
            val next = rawLines[i]
            val currentTrim = current.text.trim()
            val nextTrim = next.text.trim()

            val currentWords = currentTrim.split("\\s+".toRegex()).filter { it.isNotEmpty() }
            val nextWords = nextTrim.split("\\s+".toRegex()).filter { it.isNotEmpty() }

            // Only merge truly tiny orphan tokens (e.g. single 1-word syllable or < 8 chars)
            val isCurrentTinyOrphan = currentWords.size <= 1 || currentTrim.length < 8
            val combinedLength = currentTrim.length + 1 + nextTrim.length
            val combinedWords = currentWords.size + nextWords.size
            val timeGap = next.timestampMs - current.endTimestampMs

            // Target 3 to 4 words per line (Songhubs style) - never exceed 4 words when merging
            val shouldMerge = isCurrentTinyOrphan && (timeGap in -500L..2500L) && combinedLength <= 26 && combinedWords <= 4

            if (shouldMerge) {
                val isSplit = isSplitSyllable(currentTrim, nextTrim)
                val separator = if (isSplit) "" else if (current.text.endsWith(" ") || next.text.startsWith(" ")) "" else " "
                val mergedText = "${current.text}$separator${next.text}".trim()

                val mergedSyllables = mutableListOf<com.example.midikaraokeplayer.model.LyricSyllable>()
                mergedSyllables.addAll(current.syllables)

                if (separator.isNotEmpty() && mergedSyllables.isNotEmpty()) {
                    val lastIdx = mergedSyllables.size - 1
                    val lastSyl = mergedSyllables[lastIdx]
                    mergedSyllables[lastIdx] = lastSyl.copy(text = lastSyl.text + separator)
                }
                mergedSyllables.addAll(next.syllables)

                val newEndMs = maxOf(current.endTimestampMs, next.endTimestampMs)
                current = healSplitWords(current.copy(
                    text = mergedText,
                    durationMs = (newEndMs - current.timestampMs).coerceAtLeast(1000L),
                    syllables = mergedSyllables
                ))
            } else {
                consolidated.add(current)
                current = next
            }
        }
        consolidated.add(current)
        return consolidated
    }

    /**
     * Ensures all lines conform to Songhubs-style concise lyrical phrasing (3 to 4 words per line).
     * If a single line has > 5 words and > 26 characters, splits it at natural word boundaries
     * while preserving precise syllable timing.
     */
    private fun splitLongPhrases(lines: List<LyricLine>): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        for (line in lines) {
            val words = line.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.size <= 5 || line.syllables.isEmpty()) {
                result.add(line)
                continue
            }

            // Split into phrases of 3 to 4 words
            val syllables = line.syllables
            var currentWordCount = 0
            val currentChunkSyllables = mutableListOf<com.example.midikaraokeplayer.model.LyricSyllable>()
            val chunkLines = mutableListOf<LyricLine>()

            for (i in syllables.indices) {
                val syl = syllables[i]
                currentChunkSyllables.add(syl)
                val isWordEnd = syl.text.endsWith(" ") ||
                        (i + 1 < syllables.size && syllables[i + 1].text.startsWith(" ")) ||
                        i == syllables.lastIndex
                if (isWordEnd) {
                    currentWordCount++
                }

                val remainingWords = words.size - chunkLines.sumOf { it.text.trim().split(Regex("\\s+")).size } - currentWordCount
                if (currentWordCount >= 4 || (currentWordCount >= 3 && remainingWords in 1..4)) {
                    val chunkText = currentChunkSyllables.joinToString("") { it.text }.trim()
                    if (chunkText.isNotEmpty()) {
                        val startMs = currentChunkSyllables.first().startMs
                        val endMs = currentChunkSyllables.last().let { it.startMs + it.durationMs }
                        chunkLines.add(
                            LyricLine(
                                timestampMs = startMs,
                                text = chunkText,
                                durationMs = (endMs - startMs).coerceAtLeast(800L),
                                syllables = currentChunkSyllables.toList()
                            )
                        )
                        currentChunkSyllables.clear()
                        currentWordCount = 0
                    }
                }
            }

            if (currentChunkSyllables.isNotEmpty()) {
                val chunkText = currentChunkSyllables.joinToString("") { it.text }.trim()
                if (chunkText.isNotEmpty()) {
                    val startMs = currentChunkSyllables.first().startMs
                    val endMs = currentChunkSyllables.last().let { it.startMs + it.durationMs }
                    chunkLines.add(
                        LyricLine(
                            timestampMs = startMs,
                            text = chunkText,
                            durationMs = (endMs - startMs).coerceAtLeast(800L),
                            syllables = currentChunkSyllables.toList()
                        )
                    )
                }
            }

            if (chunkLines.isNotEmpty()) {
                result.addAll(chunkLines)
            } else {
                result.add(line)
            }
        }
        return result
    }

    /**
     * Checks if two adjacent text fragments form a split word/syllable that should
     * be joined without whitespace (e.g. "pangak" + "o", "gab" + "i", "pus" + "o").
     */
    fun isSplitSyllable(prev: String, next: String): Boolean {
        if (prev.isEmpty() || next.isEmpty()) return false
        val p = prev.lowercase().trim().replace("'", "")
        val n = next.lowercase().trim().replace("'", "")

        // English contractions: e.g. "can" + "t" -> "can't", "don" + "t" -> "don't", "it" + "s" -> "it's"
        val englishContractionStems = listOf(
            "can", "don", "won", "didn", "isn", "aren", "wasn", "weren", "ain",
            "couldn", "wouldn", "shouldn", "hasn", "haven", "it", "that", "what",
            "there", "here", "let", "who", "how"
        )
        if (englishContractionStems.contains(p) && (n == "t" || n == "s" || n == "d")) {
            return true
        }

        // Single lowercase vowel orphan following a word ending in a consonant: e.g. "pangak" + "o", "gab" + "i", "pus" + "o"
        // Never treat uppercase "I" (English pronoun "I") as a split vowel suffix!
        val nextTrimmedRaw = next.trim().replace("'", "")
        if (nextTrimmedRaw != "I" && n.length == 1 && "aeiou".contains(n[0]) && p.isNotEmpty() && !"aeiou".contains(p.last())) {
            return true
        }

        // Specific Tagalog split combinations and particles (never arbitrary consonants)
        val combined = "$p$n"
        val knownCombined = listOf(
            "pangako", "gabi", "puso", "kita", "bakit", "buhay", "wala", "kaya", "kahit",
            "sandali", "hanggang", "minamahal", "pagkakataon", "ngitian", "masaya", "malaya",
            "umaga", "tama", "sama", "kasama", "kanino", "sino", "ano", "paano", "ganito",
            "ganyan", "noong", "ngayong", "habang", "kailang", "lamang", "lang", "mga",
            "cant", "dont", "wont", "didnt", "isnt", "arent", "wasnt", "werent", "aint",
            "couldnt", "wouldnt", "shouldnt", "hasnt", "havent", "din", "rin", "man", "kay"
        )
        return knownCombined.contains(combined)
    }

    /**
     * Post-processing sanitizer that detects and heals split/cut words
     * in both Filipino/Tagalog and English:
     * - Tagalog: "pangak o" -> "pangako", "gab i" -> "gabi", "pus o" -> "puso", "ikaw l ang" -> "ikaw lang"
     * - English: "can twe" -> "can't we", "can t we" -> "can't we", "don t" -> "don't", "it s" -> "it's"
     * Repairs both display text and syllable boundaries so karaoke text sweeping remains
     * perfectly synchronized.
     */
    fun healSplitWords(line: LyricLine): LyricLine {
        if (line.text.isEmpty()) return line

        val splitPatterns = listOf(
            // 0. Glued CamelCase or pronoun boundaries in English & Tagalog:
            // e.g., "WhenI" -> "When I", "ShouldI" -> "Should I", "CouldI" -> "Could I", "Pag-ibigKo" -> "Pag-ibig Ko"
            Regex("\\b(When|Should|Could|Would|Will|Can|Do|Did|Shall|May|Might|Must|If|As|Though|Since|Until|Before|After|While|Where|Why|How|What|Who|That|And|But|So|Or|Nor|Yet|For|Cause|'Cause|Bakit|Kung|Kahit|Kapag|Pag|Upang|Para|Dahil|Sana|Nang|Na|At|O)(I)\\b") to "$1 $2",
            Regex("([a-z])([A-Z][a-z']*)") to "$1 $2",
            Regex("([a-z]{2,})(I)\\b") to "$1 $2",

            // 1. English contractions mistakenly merged forward (e.g. "can twe" -> "can't we", "don tyou" -> "don't you")
            Regex("(?i)\\b(can|don|won|didn|isn|aren|wasn|weren|ain|couldn|wouldn|shouldn|hasn|haven)\\s+t([a-zA-Z]+)\\b") to "$1't $2",
            // 2. English contractions with space before 't' or 's' (e.g. "can t" -> "can't", "don t" -> "don't")
            Regex("(?i)\\b(can|don|won|didn|isn|aren|wasn|weren|ain|couldn|wouldn|shouldn|hasn|haven)\\s*['’]?\\s*t\\b") to "$1't",
            Regex("(?i)\\b(it|that|what|there|here|let|who|how)\\s+s([a-zA-Z]+)\\b") to "$1's $2",
            Regex("(?i)\\b(it|that|what|there|here|let|who|how|he|she)\\s*['’]?\\s*s\\b") to "$1's",
            Regex("(?i)\\b(I|you|he|she|we|they)\\s*['’]?\\s*d\\b") to "$1'd",
            Regex("(?i)\\bi\\s*['’]?\\s*m\\b") to "I'm",
            Regex("(?i)\\b(you|we|they)\\s*['’]?\\s*re\\b") to "$1're",
            Regex("(?i)\\b(I|you|we|they|could|would|should)\\s*['’]?\\s*ve\\b") to "$1've",
            Regex("(?i)\\b(I|you|he|she|we|they|it)\\s*['’]?\\s*ll\\b") to "$1'll",

            // 3. Known Tagalog / English syllable split patterns
            Regex("(?i)\\b(pangak)\\s+(o)\\b") to "$1$2",
            Regex("(?i)\\b(gab)\\s+(i)\\b") to "$1$2",
            Regex("(?i)\\b(pus)\\s+(o)\\b") to "$1$2",
            Regex("(?i)\\b(kit)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(bak)\\s+(it)\\b") to "$1$2",
            Regex("(?i)\\b(buh)\\s+(ay)\\b") to "$1$2",
            Regex("(?i)\\b(wal)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(kay)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(kahi)\\s+(t)\\b") to "$1$2",
            Regex("(?i)\\b(sand)\\s+(al)\\s+(i)\\b") to "$1$2$3",
            Regex("(?i)\\b(hangg)\\s+(ang)\\b") to "$1$2",
            Regex("(?i)\\b(minamah)\\s+(al)\\b") to "$1$2",
            Regex("(?i)\\b(pagkakata)\\s+(on)\\b") to "$1$2",
            Regex("(?i)\\b(ngiti)\\s+(an)\\b") to "$1$2",
            Regex("(?i)\\b(masay)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(malay)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(umag)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(tam)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(sam)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(kasam)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(kanin)\\s+(o)\\b") to "$1$2",
            Regex("(?i)\\b(sin)\\s+(o)\\b") to "$1$2",
            Regex("(?i)\\b(an)\\s+(o)\\b") to "$1$2",
            Regex("(?i)\\b(paan)\\s+(o)\\b") to "$1$2",
            Regex("(?i)\\b(ganit)\\s+(o)\\b") to "$1$2",
            Regex("(?i)\\b(gany)\\s+(an)\\b") to "$1$2",
            Regex("(?i)\\b(noon)\\s+(g)\\b") to "$1$2",
            Regex("(?i)\\b(ngayon)\\s+(g)\\b") to "$1$2",
            Regex("(?i)\\b(haban)\\s+(g)\\b") to "$1$2",
            Regex("(?i)\\b(kailan)\\s+(g)\\b") to "$1$2",
            Regex("(?i)\\b(laman)\\s+(g)\\b") to "$1$2",

            // 4. Specific Tagalog split particles (only genuine particles, never arbitrary English words)
            Regex("(?i)\\b(l)\\s+(ang)\\b") to "$1$2",
            Regex("(?i)\\b(m)\\s+(ga)\\b") to "$1$2",
            Regex("(?i)\\b(k)\\s+(ay)\\b") to "$1$2",
            Regex("(?i)\\b(s)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(p)\\s+(a)\\b") to "$1$2",
            Regex("(?i)\\b(n)\\s+(g)\\b") to "$1$2",
            Regex("(?i)\\b(d)\\s+(in)\\b") to "$1$2",
            Regex("(?i)\\b(r)\\s+(in)\\b") to "$1$2",
            Regex("(?i)\\b(m)\\s+(an)\\b") to "$1$2",

            // 5. Orphan lowercase 'i' or 'u' following a word ending in a consonant (never uppercase 'I' pronoun!):
            // e.g. "gab i" -> "gabi", but "When I" or "Should I" stays "When I" / "Should I"
            Regex("([a-zA-Z]+[b-df-hj-np-tv-zB-DF-HJ-NP-TV-Z])\\s+([iuU])\\b") to "$1$2"
        )

        var healedText = line.text
        for ((pattern, replacement) in splitPatterns) {
            healedText = healedText.replace(pattern, replacement)
        }

        if (healedText == line.text || line.syllables.isEmpty()) {
            return line.copy(text = healedText)
        }

        // Align syllable text to healed text by trimming spaces that were removed or inserting spaces/apostrophes
        val newSyllables = mutableListOf<com.example.midikaraokeplayer.model.LyricSyllable>()
        var textCursor = 0

        for (i in line.syllables.indices) {
            val syl = line.syllables[i]
            var sylText = syl.text

            // Check if leading space should be stripped
            if (sylText.startsWith(" ") && (textCursor >= healedText.length || healedText[textCursor] != ' ')) {
                sylText = sylText.substring(1)
            }

            // Check if a space was inserted at this boundary in healedText (e.g. "WhenI" -> "When I")
            if (textCursor < healedText.length && healedText[textCursor] == ' ' && !sylText.startsWith(" ")) {
                sylText = " $sylText"
            }

            // Check if apostrophe was inserted at this boundary in healedText (e.g. can't, don't, it's)
            if (textCursor < healedText.length && healedText[textCursor] == '\'' && !sylText.startsWith("'")) {
                sylText = "'$sylText"
            }

            // Check if trailing space should be stripped
            if (sylText.endsWith(" ")) {
                val expectedEndCursor = textCursor + sylText.length
                if (expectedEndCursor > healedText.length || healedText[expectedEndCursor - 1] != ' ') {
                    sylText = sylText.substring(0, sylText.length - 1)
                }
            }

            textCursor += sylText.length
            newSyllables.add(syl.copy(text = sylText))
        }

        return line.copy(text = healedText, syllables = newSyllables)
    }

    private fun tickToMs(tick: Long, timeDivision: Int, tempoMap: List<TempoChange>): Long {
        var accumulatedMs = 0.0
        var lastTick = 0L
        var currentUsPerQuarter = 500000L

        for (tempo in tempoMap) {
            if (tick <= tempo.tick) break
            val deltaTicks = tempo.tick - lastTick
            val msPerTick = currentUsPerQuarter.toDouble() / (timeDivision * 1000.0)
            accumulatedMs += deltaTicks * msPerTick
            lastTick = tempo.tick
            currentUsPerQuarter = tempo.usPerQuarter
        }

        val remainingTicks = tick - lastTick
        val msPerTick = currentUsPerQuarter.toDouble() / (timeDivision * 1000.0)
        accumulatedMs += remainingTicks * msPerTick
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
        return ((b1 and 0xFF) shl 8) or (b2 and 0xFF)
    }

    private fun read32(stream: InputStream): Long {
        val b1 = stream.read().toLong() and 0xFF
        val b2 = stream.read().toLong() and 0xFF
        val b3 = stream.read().toLong() and 0xFF
        val b4 = stream.read().toLong() and 0xFF
        return (b1 shl 24) or (b2 shl 16) or (b3 shl 8) or b4
    }
}
