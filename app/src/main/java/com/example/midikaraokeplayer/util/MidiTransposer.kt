package com.example.midikaraokeplayer.util

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

/**
 * High-performance Standard MIDI File (SMF Format 0 & Format 1) Pitch Transposition
 * and Tempo Adjustment Engine.
 *
 * Features:
 * 1. Pitch Transposition: Transposes melodic Note On (0x90..0x9F), Note Off (0x80..0x8F),
 *    and Polyphonic Key Pressure (0xA0..0xAF) events by +/- semitones (e.g. -6 to +6).
 * 2. General MIDI Drum Channel 10 Protection: MIDI Channel 10 (channel index 9) is strictly
 *    preserved so drum kit hits (kick, snare, hi-hat) do NOT shift pitch.
 * 3. Running Status Support: Fully handles standard MIDI running status byte compression.
 * 4. Tempo Adjustment: Scales Meta Event 0x51 (Set Tempo, microseconds per quarter note)
 *    by the requested tempo multiplier.
 * 5. In-place / Zero-allocation: Modifies note and tempo bytes directly in cloned array without
 *    altering chunk lengths or corrupting delta-times.
 */
object MidiTransposer {

    private val MELODY_NAME_KEYWORDS = listOf(
        "melody", "vocal", "lead", "guide", "voice", "singer", "solo", "melodia", "melodie", "voz", "tune"
    )

    data class MelodyTarget(
        val melodyTracks: Set<Int>,
        val melodyChannels: Set<Int>
    )

    /**
     * Pitch transposition, tempo scaling, and vocal melody guide track muting
     * for Standard MIDI Files (SMF Format 0 & Format 1).
     *
     * @param midiBytes The raw MIDI file bytes.
     * @param semitones Semitone shift (e.g. -6 to +6). 0 means no pitch shift.
     * @param tempoMultiplier Playback speed multiplier (e.g. 1.0f = normal, 1.1f = +10%).
     * @param muteMelody When true, identifies and silences the lead vocal melody track/channel
     *                   by zeroing out Note On velocities while leaving backing instruments,
     *                   drums (channel 10), and lyrics intact.
     * @param melodyVolumeMultiplier Velocity multiplier for melody notes (0.0f = mute, 0.35f = soft guide, 1.0f = full).
     * @return Transposed, tempo-adjusted, and optionally melody-scaled MIDI byte array.
     */
    fun processMidi(
        midiBytes: ByteArray,
        semitones: Int,
        tempoMultiplier: Float = 1.0f,
        muteMelody: Boolean = false,
        melodyVolumeMultiplier: Float = if (muteMelody) 0.0f else 1.0f
    ): ByteArray {
        val effectiveMelodyMultiplier = if (muteMelody) 0.0f else melodyVolumeMultiplier.coerceIn(0.0f, 1.0f)
        val shouldScaleMelody = effectiveMelodyMultiplier < 0.999f

        if (semitones == 0 && (tempoMultiplier in 0.999f..1.001f) && !shouldScaleMelody) {
            return midiBytes.clone()
        }
        if (midiBytes.size < 14) return midiBytes.clone()

        if (com.example.midikaraokeplayer.RustBridge.USE_RUST_MIDI_TRANSPOSER) {
            val rustBytes = runCatching {
                com.example.midikaraokeplayer.RustBridge.processMidi(
                    midiBytes = midiBytes,
                    semitones = semitones,
                    tempoMultiplier = tempoMultiplier,
                    muteMelody = muteMelody,
                    melodyVolumeMultiplier = melodyVolumeMultiplier
                )
            }.getOrNull()

            if (rustBytes != null) {
                return rustBytes
            }
        }

        val output = midiBytes.clone()
        val stream = ByteArrayInputStream(output)

        // Verify MThd
        val header = ByteArray(4)
        if (stream.read(header) < 4 || !header.contentEquals("MThd".toByteArray(StandardCharsets.US_ASCII))) {
            return output
        }

        read32(stream) // Header length (6)
        read16(stream) // Format
        val numTracks = read16(stream)
        read16(stream) // Time division

        // Pre-scan for melody track / channel if melody scaling or muting is requested
        val melodyTarget = if (shouldScaleMelody) {
            detectMelody(midiBytes, numTracks)
        } else {
            MelodyTarget(emptySet(), emptySet())
        }

        // Process each MTrk chunk
        for (t in 0 until numTracks) {
            if (stream.available() < 8) break

            val trackTag = ByteArray(4)
            if (stream.read(trackTag) < 4 || !trackTag.contentEquals("MTrk".toByteArray(StandardCharsets.US_ASCII))) {
                break
            }

            val trackLen = read32(stream).toInt()
            val trackStartIndex = output.size - stream.available()
            val trackEndIndex = trackStartIndex + trackLen

            var runningStatus = 0

            while (stream.available() > (output.size - trackEndIndex).coerceAtLeast(0)) {
                readVarLen(stream) // Skip delta-time

                if (stream.available() <= (output.size - trackEndIndex)) break

                val statusBytePos = output.size - stream.available()
                var status = stream.read()
                if (status == -1) break

                var isRunningStatus = false
                var data1Pos = -1
                var data1 = -1

                if (status and 0x80 == 0) {
                    // Running status: status byte is actually data1 of runningStatus
                    isRunningStatus = true
                    data1Pos = statusBytePos
                    data1 = status
                    status = runningStatus
                } else {
                    runningStatus = status
                }

                if (status == 0xFF) {
                    // Meta Event: 0xFF <type> <len> <data>
                    val metaType = stream.read()
                    val metaLen = readVarLen(stream).toInt()
                    val metaDataPos = output.size - stream.available()

                    if (metaType == 0x51 && metaLen == 3 && tempoMultiplier !in 0.999f..1.001f) {
                        // Set Tempo: 3 bytes (microseconds per quarter note)
                        val originalUs = ((output[metaDataPos].toInt() and 0xFF) shl 16) or
                                ((output[metaDataPos + 1].toInt() and 0xFF) shl 8) or
                                (output[metaDataPos + 2].toInt() and 0xFF)

                        val newUs = (originalUs / tempoMultiplier).toLong().coerceIn(100_000L, 2_000_000L).toInt()
                        output[metaDataPos] = ((newUs shr 16) and 0xFF).toByte()
                        output[metaDataPos + 1] = ((newUs shr 8) and 0xFF).toByte()
                        output[metaDataPos + 2] = (newUs and 0xFF).toByte()
                    }

                    if (metaLen > 0) {
                        stream.skip(metaLen.toLong())
                    }
                    if (metaType == 0x2F) {
                        // End of track
                        break
                    }
                } else if (status in 0xF0..0xF7) {
                    // SysEx Event
                    val len = readVarLen(stream)
                    stream.skip(len)
                } else {
                    // Channel voice message
                    val command = status and 0xF0
                    val channel = status and 0x0F

                    if (!isRunningStatus) {
                        data1Pos = output.size - stream.available()
                        data1 = stream.read()
                    }

                    when (command) {
                        0x80, 0x90, 0xA0 -> {
                            // Note Off, Note On, Polyphonic Key Pressure
                            // data1 is Note Number (0..127)
                            if (semitones != 0 && channel != 9 && data1Pos in output.indices) {
                                // Channel 9 is MIDI Channel 10 (drums) - NEVER transpose drums!
                                val transposed = (data1 + semitones).coerceIn(0, 127)
                                output[data1Pos] = transposed.toByte()
                            }
                            // Read data2 (velocity / pressure)
                            val data2Pos = output.size - stream.available()
                            val originalVel = stream.read()

                            // Scale or mute melody guide track / channel
                            if (command == 0x90 && shouldScaleMelody && channel != 9) {
                                val isMelodyTarget = if (melodyTarget.melodyTracks.isNotEmpty()) {
                                    t in melodyTarget.melodyTracks
                                } else {
                                    channel in melodyTarget.melodyChannels
                                }
                                if (isMelodyTarget && data2Pos in output.indices && originalVel > 0) {
                                    if (effectiveMelodyMultiplier <= 0f) {
                                        // Zero out Note On velocity (silences note in all MIDI synthesizers)
                                        output[data2Pos] = 0.toByte()
                                    } else {
                                        // Scale Note On velocity (e.g. 80 * 0.35f = 28)
                                        val scaledVel = (originalVel * effectiveMelodyMultiplier).toInt().coerceIn(1, 127)
                                        output[data2Pos] = scaledVel.toByte()
                                    }
                                }
                            }
                        }
                        0xB0, 0xE0 -> {
                            // Control Change, Pitch Bend (2 data bytes)
                            stream.read()
                        }
                        0xC0, 0xD0 -> {
                            // Program Change, Channel Pressure (1 data byte, already read as data1)
                        }
                    }
                }
            }

            // Ensure stream is positioned at the start of next track
            val remainingInTrack = trackEndIndex - (output.size - stream.available())
            if (remainingInTrack > 0) {
                stream.skip(remainingInTrack.toLong())
            }
        }

        return output
    }

    /**
     * Inspects track names, lyric events, and note distributions to identify
     * the lead vocal guide track(s) or channel(s).
     */
    fun detectMelody(midiBytes: ByteArray, numTracks: Int): MelodyTarget {
        if (midiBytes.size < 14) return MelodyTarget(emptySet(), emptySet())

        val stream = ByteArrayInputStream(midiBytes)
        stream.skip(14) // Skip MThd header

        val trackMelodyName = mutableSetOf<Int>()
        val trackHasLyrics = mutableSetOf<Int>()
        val trackChannels = Array(numTracks) { mutableSetOf<Int>() }
        val allChannelNoteCounts = IntArray(16)

        for (t in 0 until numTracks) {
            if (stream.available() < 8) break

            val trackTag = ByteArray(4)
            if (stream.read(trackTag) < 4 || !trackTag.contentEquals("MTrk".toByteArray(StandardCharsets.US_ASCII))) {
                break
            }

            val trackLen = read32(stream).toInt()
            val trackStartIndex = midiBytes.size - stream.available()
            val trackEndIndex = trackStartIndex + trackLen

            var runningStatus = 0

            while (stream.available() > (midiBytes.size - trackEndIndex).coerceAtLeast(0)) {
                readVarLen(stream) // Skip delta

                if (stream.available() <= (midiBytes.size - trackEndIndex)) break

                var status = stream.read()
                if (status == -1) break

                var isRunningStatus = false
                if (status and 0x80 == 0) {
                    isRunningStatus = true
                    status = runningStatus
                } else {
                    runningStatus = status
                }

                if (status == 0xFF) {
                    val metaType = stream.read()
                    val metaLen = readVarLen(stream).toInt()
                    val metaData = ByteArray(metaLen.coerceAtLeast(0))
                    if (metaLen > 0) {
                        stream.read(metaData)
                    }

                    if (metaType == 0x03) {
                        // Track Name: check if it contains vocal/melody keywords
                        val name = String(metaData, StandardCharsets.ISO_8859_1).lowercase()
                        if (MELODY_NAME_KEYWORDS.any { name.contains(it) }) {
                            trackMelodyName.add(t)
                        }
                    } else if (metaType == 0x05) {
                        // Lyric Event
                        trackHasLyrics.add(t)
                    } else if (metaType == 0x01) {
                        // Text Event - check if lyric-like
                        val text = String(metaData, StandardCharsets.ISO_8859_1)
                        if (isLikelyLyric(text)) {
                            trackHasLyrics.add(t)
                        }
                    } else if (metaType == 0x2F) {
                        break
                    }
                } else if (status in 0xF0..0xF7) {
                    val len = readVarLen(stream)
                    stream.skip(len)
                } else {
                    val command = status and 0xF0
                    val channel = status and 0x0F

                    if (!isRunningStatus) {
                        stream.read() // data1
                    }

                    when (command) {
                        0x80, 0x90, 0xA0 -> {
                            val vel = stream.read()
                            if (command == 0x90 && vel > 0 && channel != 9) {
                                trackChannels[t].add(channel)
                                allChannelNoteCounts[channel]++
                            }
                        }
                        0xB0, 0xE0 -> {
                            stream.read()
                        }
                        0xC0, 0xD0 -> {
                            // 1 data byte
                        }
                    }
                }
            }

            val remaining = trackEndIndex - (midiBytes.size - stream.available())
            if (remaining > 0) {
                stream.skip(remaining.toLong())
            }
        }

        val resolvedTracks = mutableSetOf<Int>()
        val resolvedChannels = mutableSetOf<Int>()

        if (numTracks > 1) {
            // Priority 1: Tracks explicitly named Melody / Vocal / Lead with notes
            val namedTracksWithNotes = trackMelodyName.filter { trackChannels[it].isNotEmpty() }
            if (namedTracksWithNotes.isNotEmpty()) {
                resolvedTracks.addAll(namedTracksWithNotes)
                namedTracksWithNotes.forEach { resolvedChannels.addAll(trackChannels[it]) }
            } else {
                // Priority 2: Tracks containing lyric events and notes (.KAR karaoke files)
                val lyricTracksWithNotes = trackHasLyrics.filter { trackChannels[it].isNotEmpty() }
                if (lyricTracksWithNotes.isNotEmpty()) {
                    resolvedTracks.addAll(lyricTracksWithNotes)
                    lyricTracksWithNotes.forEach { resolvedChannels.addAll(trackChannels[it]) }
                }
            }
        }

        // Priority 3: Fallback for Format 0 or tracks without names/lyrics
        if (resolvedTracks.isEmpty() && resolvedChannels.isEmpty()) {
            // General MIDI Karaoke standard: Channel 3 (0-indexed = Channel 4) is Melody
            if (allChannelNoteCounts[3] > 0) {
                resolvedChannels.add(3)
            } else if (allChannelNoteCounts[0] > 0) {
                // Channel 0 (0-indexed = Channel 1) fallback
                resolvedChannels.add(0)
            }
        }

        return MelodyTarget(resolvedTracks, resolvedChannels)
    }

    private fun isLikelyLyric(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("@") || trimmed.startsWith("#") || trimmed.startsWith("©")) return false
        return trimmed.length <= 40
    }

    private fun read16(stream: ByteArrayInputStream): Int {
        val b1 = stream.read()
        val b2 = stream.read()
        return ((b1 and 0xFF) shl 8) or (b2 and 0xFF)
    }

    private fun read32(stream: ByteArrayInputStream): Long {
        val b1 = stream.read().toLong() and 0xFF
        val b2 = stream.read().toLong() and 0xFF
        val b3 = stream.read().toLong() and 0xFF
        val b4 = stream.read().toLong() and 0xFF
        return (b1 shl 24) or (b2 shl 16) or (b3 shl 8) or b4
    }

    private fun readVarLen(stream: ByteArrayInputStream): Long {
        var value = 0L
        while (true) {
            val byte = stream.read()
            if (byte == -1) break
            value = (value shl 7) or ((byte and 0x7F).toLong())
            if ((byte and 0x80) == 0) break
        }
        return value
    }
}
