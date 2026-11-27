package com.example.midikaraokeplayer.player

import com.example.midikaraokeplayer.util.MidiTransposer
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * Represents a musical melody note with absolute start and end millisecond timestamps.
 */
data class MelodyNote(
    val startMs: Long,
    val endMs: Long,
    val noteNumber: Int,
    val noteName: String,
    val channel: Int = 0
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(50L)
}

/**
 * High-performance parser that extracts the synchronized lead vocal melody notes
 * from Standard MIDI Files (Format 0 & Format 1).
 *
 * Used by the Phase 17 Pitch Visualizer to display scrolling melody pitch blocks
 * and evaluate real-time singing pitch accuracy.
 */
object MidiMelodyExtractor {

    private data class TempoChange(
        val tick: Long,
        val usPerQuarter: Long
    )

    private data class ActiveNote(
        val startTick: Long,
        val channel: Int
    )

    /**
     * Extracts melody notes from raw MIDI bytes, sorted by start timestamp in milliseconds.
     */
    fun extractMelodyNotes(midiBytes: ByteArray): List<MelodyNote> {
        if (midiBytes.size < 14) return emptyList()

        if (com.example.midikaraokeplayer.RustBridge.USE_RUST_MELODY_EXTRACTOR) {
            val flatArray = runCatching {
                com.example.midikaraokeplayer.RustBridge.extractMelodyNotes(midiBytes)
            }.getOrNull()

            if (flatArray != null) {
                val notes = ArrayList<MelodyNote>(flatArray.size / 4)
                var i = 0
                while (i + 3 < flatArray.size) {
                    val startMs = flatArray[i]
                    val endMs = flatArray[i + 1]
                    val noteNum = flatArray[i + 2].toInt()
                    val ch = flatArray[i + 3].toInt()
                    notes.add(
                        MelodyNote(
                            startMs = startMs,
                            endMs = endMs,
                            noteNumber = noteNum,
                            noteName = PitchDetector.midiToNoteName(noteNum),
                            channel = ch
                        )
                    )
                    i += 4
                }
                return notes
            }
        }

        val stream = ByteArrayInputStream(midiBytes)

        val headerTag = ByteArray(4)
        if (stream.read(headerTag) < 4 || !headerTag.contentEquals("MThd".toByteArray(StandardCharsets.US_ASCII))) {
            return emptyList()
        }

        read32(stream) // Header length (6)
        read16(stream) // Format
        val numTracks = read16(stream)
        val rawDivision = read16(stream)

        val timeDivision = if (rawDivision and 0x8000 == 0) {
            rawDivision.coerceAtLeast(1)
        } else {
            120
        }

        // First pass: identify melody tracks/channels using MidiTransposer heuristics
        val melodyTarget = MidiTransposer.detectMelody(midiBytes, numTracks)

        // Read all tracks and collect tempo map
        val tempoChanges = mutableListOf<TempoChange>()
        tempoChanges.add(TempoChange(0L, 500000L)) // Default 120 BPM

        val trackDataList = mutableListOf<ByteArray>()

        for (t in 0 until numTracks) {
            if (stream.available() < 8) break

            val trackTag = ByteArray(4)
            if (stream.read(trackTag) < 4 || !trackTag.contentEquals("MTrk".toByteArray(StandardCharsets.US_ASCII))) {
                break
            }

            val trackLen = read32(stream).toInt()
            if (trackLen < 0 || trackLen > stream.available()) break

            val trackBytes = ByteArray(trackLen)
            val readCount = stream.read(trackBytes)
            if (readCount < trackLen) break

            trackDataList.add(trackBytes)
            collectTempoEvents(trackBytes, tempoChanges)
        }

        tempoChanges.sortBy { it.tick }

        // Second pass: extract note on/off events from melody tracks
        val rawNotes = mutableListOf<MelodyNote>()

        val targetTracks = if (melodyTarget.melodyTracks.isNotEmpty()) {
            melodyTarget.melodyTracks
        } else {
            // If no specific track identified, inspect non-drum tracks
            trackDataList.indices.toSet()
        }

        for (trackIndex in targetTracks) {
            if (trackIndex in trackDataList.indices) {
                parseTrackNotes(
                    trackData = trackDataList[trackIndex],
                    targetChannels = melodyTarget.melodyChannels,
                    timeDivision = timeDivision,
                    tempoMap = tempoChanges,
                    outNotes = rawNotes
                )
            }
        }

        // Robust multi-track/multi-channel fallback:
        // If targeted parsing yielded 0 notes, parse all tracks across all non-drum channels
        if (rawNotes.isEmpty()) {
            for (trackIndex in trackDataList.indices) {
                parseTrackNotes(
                    trackData = trackDataList[trackIndex],
                    targetChannels = emptySet(), // accept all non-drum channels
                    timeDivision = timeDivision,
                    tempoMap = tempoChanges,
                    outNotes = rawNotes
                )
            }
        }

        // Prioritize vocal/melody frequency range (MIDI 40 to 96, E2 to C7)
        val vocalRangeNotes = rawNotes.filter { it.noteNumber in 40..96 }
        val candidates = if (vocalRangeNotes.isNotEmpty()) vocalRangeNotes else rawNotes

        // If target melody channels were found, prefer them if they have notes
        val filtered = if (melodyTarget.melodyChannels.isNotEmpty()) {
            val channelNotes = candidates.filter { it.channel in melodyTarget.melodyChannels }
            if (channelNotes.isNotEmpty()) channelNotes else candidates
        } else {
            candidates
        }

        return filtered.sortedBy { it.startMs }
    }

    /**
     * Returns the target melody note currently active at [positionMs], if any.
     */
    fun getActiveNote(notes: List<MelodyNote>, positionMs: Long): MelodyNote? {
        // Binary search or direct scan for small visible window
        return notes.firstOrNull { positionMs in it.startMs..it.endMs }
    }

    /**
     * Returns the target melody note active around [positionMs] with lead/lag tolerance
     * to compensate for Bluetooth audio transmission delay and natural vocal anticipation/sustain.
     */
    fun getActiveNoteWithTolerance(
        notes: List<MelodyNote>,
        positionMs: Long,
        toleranceBeforeMs: Long = 120L,
        toleranceAfterMs: Long = 200L
    ): MelodyNote? {
        val exact = notes.firstOrNull { positionMs in it.startMs..it.endMs }
        if (exact != null) return exact
        return notes.firstOrNull { positionMs in (it.startMs - toleranceBeforeMs)..(it.endMs + toleranceAfterMs) }
    }

    /**
     * Returns melody notes visible in the time window [positionMs - pastMs] to [positionMs + futureMs].
     */
    fun getVisibleNotes(
        notes: List<MelodyNote>,
        positionMs: Long,
        pastMs: Long = 1000L,
        futureMs: Long = 3000L
    ): List<MelodyNote> {
        val minTime = positionMs - pastMs
        val maxTime = positionMs + futureMs
        return notes.filter { it.endMs >= minTime && it.startMs <= maxTime }
    }

    private fun collectTempoEvents(trackData: ByteArray, tempoChanges: MutableList<TempoChange>) {
        val stream = ByteArrayInputStream(trackData)
        var currentTick = 0L

        while (stream.available() > 0) {
            val delta = readVarLen(stream)
            currentTick += delta

            val status = stream.read()
            if (status == -1) break

            if (status == 0xFF) {
                val metaType = stream.read()
                val len = readVarLen(stream).toInt()
                val metaData = ByteArray(len.coerceAtLeast(0))
                if (len > 0) stream.read(metaData)

                if (metaType == 0x51 && len == 3) {
                    val us = ((metaData[0].toInt() and 0xFF) shl 16) or
                            ((metaData[1].toInt() and 0xFF) shl 8) or
                            (metaData[2].toInt() and 0xFF)
                    tempoChanges.add(TempoChange(currentTick, us.toLong()))
                } else if (metaType == 0x2F) {
                    break
                }
            } else if (status in 0xF0..0xF7) {
                val len = readVarLen(stream)
                stream.skip(len)
            } else {
                val command = status and 0xF0
                if (status and 0x80 != 0) {
                    when (command) {
                        0xC0, 0xD0 -> stream.read()
                        0x80, 0x90, 0xA0, 0xB0, 0xE0 -> {
                            stream.read()
                            stream.read()
                        }
                    }
                }
            }
        }
    }

    private fun parseTrackNotes(
        trackData: ByteArray,
        targetChannels: Set<Int>,
        timeDivision: Int,
        tempoMap: List<TempoChange>,
        outNotes: MutableList<MelodyNote>
    ) {
        val stream = ByteArrayInputStream(trackData)
        var currentTick = 0L
        var runningStatus = 0

        // Map key: (channel shl 8) or noteNumber -> ActiveNote(startTick)
        val activeNotes = mutableMapOf<Int, ActiveNote>()

        while (stream.available() > 0) {
            val delta = readVarLen(stream)
            currentTick += delta

            var status = stream.read()
            if (status == -1) break

            var data1 = -1
            if (status and 0x80 == 0) {
                data1 = status
                status = runningStatus
            } else {
                runningStatus = status
            }

            if (status == 0xFF) {
                stream.read() // metaType
                val len = readVarLen(stream)
                stream.skip(len)
                continue
            }

            if (status in 0xF0..0xF7) {
                val len = readVarLen(stream)
                stream.skip(len)
                continue
            }

            val command = status and 0xF0
            val channel = status and 0x0F

            // Exclude drum channel (channel 9 / General MIDI channel 10)
            if (channel == 9) {
                if (data1 == -1) stream.read()
                if (command != 0xC0 && command != 0xD0) stream.read()
                continue
            }

            if (targetChannels.isNotEmpty() && channel !in targetChannels) {
                if (data1 == -1) stream.read()
                if (command != 0xC0 && command != 0xD0) stream.read()
                continue
            }

            val note = if (data1 != -1) data1 else stream.read()
            val velocity = if (command == 0xC0 || command == 0xD0) 0 else stream.read()

            val noteKey = (channel shl 8) or (note and 0x7F)

            when (command) {
                0x90 -> {
                    if (velocity > 0) {
                        // Note On
                        activeNotes[noteKey] = ActiveNote(startTick = currentTick, channel = channel)
                    } else {
                        // Note On with velocity 0 is Note Off
                        activeNotes.remove(noteKey)?.let { active ->
                            val startMs = tickToMs(active.startTick, timeDivision, tempoMap)
                            val endMs = tickToMs(currentTick, timeDivision, tempoMap)
                            if (endMs > startMs) {
                                outNotes.add(
                                    MelodyNote(
                                        startMs = startMs,
                                        endMs = endMs,
                                        noteNumber = note,
                                        noteName = PitchDetector.midiToNoteName(note),
                                        channel = channel
                                    )
                                )
                            }
                        }
                    }
                }
                0x80 -> {
                    // Note Off
                    activeNotes.remove(noteKey)?.let { active ->
                        val startMs = tickToMs(active.startTick, timeDivision, tempoMap)
                        val endMs = tickToMs(currentTick, timeDivision, tempoMap)
                        if (endMs > startMs) {
                            outNotes.add(
                                MelodyNote(
                                    startMs = startMs,
                                    endMs = endMs,
                                    noteNumber = note,
                                    noteName = PitchDetector.midiToNoteName(note),
                                    channel = channel
                                )
                            )
                        }
                    }
                }
            }
        }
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

    /**
     * Calculates an intelligent volume normalization gain multiplier (0.65f to 1.35f)
     * based on average note-on velocities across all active MIDI tracks.
     * Songs authored quietly (<70 average velocity) are boosted up to 1.35x.
     * Songs authored very hot (>100 average velocity) are slightly attenuated to prevent digital clipping.
     */
    fun calculateMidiVolumeNormalizationGain(midiBytes: ByteArray): Float {
        if (midiBytes.size < 14) return 1.0f

        if (com.example.midikaraokeplayer.RustBridge.USE_RUST_MELODY_EXTRACTOR) {
            val rustGain = runCatching {
                com.example.midikaraokeplayer.RustBridge.calculateMidiVolumeNormalizationGain(midiBytes)
            }.getOrNull()
            if (rustGain != null) return rustGain
        }

        return runCatching {
            val stream = ByteArrayInputStream(midiBytes)
            val headerTag = ByteArray(4)
            if (stream.read(headerTag) < 4 || !headerTag.contentEquals("MThd".toByteArray(StandardCharsets.US_ASCII))) {
                return 1.0f
            }
            read32(stream) // length
            read16(stream) // format
            val numTracks = read16(stream)
            read16(stream) // division

            var totalVelocity = 0L
            var noteCount = 0

            for (t in 0 until numTracks) {
                if (stream.available() < 8) break
                val trackTag = ByteArray(4)
                if (stream.read(trackTag) < 4 || !trackTag.contentEquals("MTrk".toByteArray(StandardCharsets.US_ASCII))) {
                    break
                }
                val trackLen = read32(stream).toInt()
                if (trackLen < 0 || trackLen > stream.available()) break
                val trackBytes = ByteArray(trackLen)
                val readCount = stream.read(trackBytes)
                if (readCount < trackLen) break

                val trackStream = ByteArrayInputStream(trackBytes)
                var runningStatus = 0
                while (trackStream.available() > 0) {
                    readVarLen(trackStream) // delta
                    var status = trackStream.read()
                    if (status == -1) break
                    var data1 = -1
                    if (status and 0x80 == 0) {
                        data1 = status
                        status = runningStatus
                    } else {
                        runningStatus = status
                    }
                    if (status == 0xFF) {
                        trackStream.read() // meta
                        val len = readVarLen(trackStream)
                        trackStream.skip(len)
                        continue
                    }
                    if (status in 0xF0..0xF7) {
                        val len = readVarLen(trackStream)
                        trackStream.skip(len)
                        continue
                    }
                    val command = status and 0xF0
                    if (data1 == -1) trackStream.read()
                    val d2 = if (command == 0xC0 || command == 0xD0) 0 else trackStream.read()

                    if (command == 0x90 && d2 > 0) {
                        totalVelocity += d2
                        noteCount++
                    }
                }
            }

            if (noteCount < 10) return 1.0f
            val avgVelocity = totalVelocity.toFloat() / noteCount
            // Reference target nominal velocity is 85
            val targetGain = 85f / avgVelocity
            // Clamp safely between 0.65f (-3.7dB) and 1.35f (+2.6dB)
            targetGain.coerceIn(0.65f, 1.35f)
        }.getOrDefault(1.0f)
    }
}
