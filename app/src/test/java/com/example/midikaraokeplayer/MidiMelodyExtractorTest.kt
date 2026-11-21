package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.player.MidiMelodyExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class MidiMelodyExtractorTest {

    private fun writeVarLen(out: ByteArrayOutputStream, value: Long) {
        var buffer = value and 0x7F
        val bytes = mutableListOf<Byte>()
        bytes.add(buffer.toByte())
        var v = value ushr 7
        while (v > 0) {
            buffer = (v and 0x7F) or 0x80
            bytes.add(buffer.toByte())
            v = v ushr 7
        }
        for (i in bytes.size - 1 downTo 0) {
            out.write(bytes[i].toInt())
        }
    }

    private fun createMelodyMidiBytes(notes: List<Triple<Int, Int, Int>>): ByteArray {
        val out = ByteArrayOutputStream()

        // 1. MThd Header (Format 0, 1 Track, 120 ticks/quarter)
        out.write("MThd".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, 6))
        out.write(byteArrayOf(0, 0)) // Format 0
        out.write(byteArrayOf(0, 1)) // 1 track
        out.write(byteArrayOf(0, 120.toByte())) // 120 division (at 120 BPM: 120 ticks = 500ms)

        val trackData = ByteArrayOutputStream()

        // Set Tempo: Delta 0, FF 51 03 07 A1 20 (500,000 us = 120 BPM)
        writeVarLen(trackData, 0)
        trackData.write(0xFF)
        trackData.write(0x51)
        trackData.write(0x03)
        trackData.write(0x07)
        trackData.write(0xA1)
        trackData.write(0x20)

        // Write notes: triple of (deltaTick, noteNumber, isNoteOn)
        for (note in notes) {
            writeVarLen(trackData, note.first.toLong()) // proper VLQ delta tick
            if (note.third > 0) {
                trackData.write(0x90) // Note On Channel 0
                trackData.write(note.second)
                trackData.write(note.third) // velocity
            } else {
                trackData.write(0x80) // Note Off Channel 0
                trackData.write(note.second)
                trackData.write(0)
            }
        }

        // End of Track: Delta 0, FF 2F 00
        writeVarLen(trackData, 0)
        trackData.write(0xFF)
        trackData.write(0x2F)
        trackData.write(0x00)

        val trackBytes = trackData.toByteArray()
        out.write("MTrk".toByteArray(Charsets.US_ASCII))
        out.write((trackBytes.size shr 24) and 0xFF)
        out.write((trackBytes.size shr 16) and 0xFF)
        out.write((trackBytes.size shr 8) and 0xFF)
        out.write(trackBytes.size and 0xFF)
        out.write(trackBytes)

        return out.toByteArray()
    }

    @Test
    fun testExtractMelodyNotesSingleNote() {
        // Note 60 (C4) on at delta 0, off at delta 120 (500ms duration)
        val midi = createMelodyMidiBytes(
            listOf(
                Triple(0, 60, 80),   // Note On 60
                Triple(120, 60, 0)   // Note Off 60 after 120 ticks
            )
        )

        val notes = MidiMelodyExtractor.extractMelodyNotes(midi)
        assertEquals(1, notes.size)
        val note = notes[0]
        assertEquals(60, note.noteNumber)
        assertEquals("C4", note.noteName)
        assertEquals(0L, note.startMs)
        assertEquals(500L, note.endMs)
    }

    @Test
    fun testExtractMultipleNotesInSequence() {
        // C4 (60) for 120 ticks, then D4 (62) for 120 ticks
        val midi = createMelodyMidiBytes(
            listOf(
                Triple(0, 60, 80),    // Note On 60 at 0ms
                Triple(120, 60, 0),   // Note Off 60 at 500ms
                Triple(0, 62, 85),    // Note On 62 at 500ms
                Triple(120, 62, 0)    // Note Off 62 at 1000ms
            )
        )

        val notes = MidiMelodyExtractor.extractMelodyNotes(midi)
        assertEquals(2, notes.size)
        assertEquals("C4", notes[0].noteName)
        assertEquals(0L, notes[0].startMs)
        assertEquals(500L, notes[0].endMs)

        assertEquals("D4", notes[1].noteName)
        assertEquals(500L, notes[1].startMs)
        assertEquals(1000L, notes[1].endMs)
    }

    @Test
    fun testGetActiveNoteAndVisibleNotes() {
        val midi = createMelodyMidiBytes(
            listOf(
                Triple(0, 60, 80),
                Triple(240, 60, 0), // 0 to 1000ms
                Triple(0, 64, 80),
                Triple(240, 64, 0)  // 1000ms to 2000ms
            )
        )

        val notes = MidiMelodyExtractor.extractMelodyNotes(midi)
        val activeAt300 = MidiMelodyExtractor.getActiveNote(notes, 300L)
        assertNotNull(activeAt300)
        assertEquals(60, activeAt300?.noteNumber)

        val activeAt1500 = MidiMelodyExtractor.getActiveNote(notes, 1500L)
        assertNotNull(activeAt1500)
        assertEquals(64, activeAt1500?.noteNumber)

        val visible = MidiMelodyExtractor.getVisibleNotes(notes, 800L, pastMs = 1000L, futureMs = 1500L)
        assertEquals(2, visible.size)

        // Bluetooth latency tolerance: after note 64 ends at 2000ms, 2100ms is within 200ms lag window
        assertNull("Exact active note at 2100ms should be null", MidiMelodyExtractor.getActiveNote(notes, 2100L))
        val toleranceMatch = MidiMelodyExtractor.getActiveNoteWithTolerance(notes, 2100L, toleranceBeforeMs = 120L, toleranceAfterMs = 200L)
        assertNotNull("Should match note 64 with 200ms lag tolerance", toleranceMatch)
        assertEquals(64, toleranceMatch?.noteNumber)

        // Beyond tolerance window (> 2200ms)
        assertNull("Beyond tolerance window should be null", MidiMelodyExtractor.getActiveNoteWithTolerance(notes, 2300L, toleranceBeforeMs = 120L, toleranceAfterMs = 200L))
    }

    @Test
    fun testFallbackWhenTargetMelodyTrackHasNoNotes() {
        // Multi-track Format 1: Track 0 has tempo, Track 1 has note on channel 2
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, 6, 0, 1, 0, 2, 0, 120.toByte())) // Format 1, 2 tracks, 120 div

        // Track 0: Tempo
        val t0 = ByteArrayOutputStream()
        writeVarLen(t0, 0)
        t0.write(byteArrayOf(0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20))
        writeVarLen(t0, 0)
        t0.write(byteArrayOf(0xFF.toByte(), 0x2F, 0x00))
        val b0 = t0.toByteArray()
        out.write("MTrk".toByteArray(Charsets.US_ASCII))
        out.write((b0.size shr 24) and 0xFF)
        out.write((b0.size shr 16) and 0xFF)
        out.write((b0.size shr 8) and 0xFF)
        out.write(b0.size and 0xFF)
        out.write(b0)

        // Track 1: Notes on channel 3 (not standard melody channel 0)
        val t1 = ByteArrayOutputStream()
        writeVarLen(t1, 0)
        t1.write(0x93) // Note On Channel 3
        t1.write(65) // F4
        t1.write(90) // vel
        writeVarLen(t1, 120)
        t1.write(0x83) // Note Off Channel 3
        t1.write(65)
        t1.write(0)
        writeVarLen(t1, 0)
        t1.write(byteArrayOf(0xFF.toByte(), 0x2F, 0x00))
        val b1 = t1.toByteArray()
        out.write("MTrk".toByteArray(Charsets.US_ASCII))
        out.write((b1.size shr 24) and 0xFF)
        out.write((b1.size shr 16) and 0xFF)
        out.write((b1.size shr 8) and 0xFF)
        out.write(b1.size and 0xFF)
        out.write(b1)

        val notes = MidiMelodyExtractor.extractMelodyNotes(out.toByteArray())
        assertEquals("Should extract notes using multi-track fallback", 1, notes.size)
        assertEquals(65, notes[0].noteNumber)
        assertEquals("F4", notes[0].noteName)
    }

    @Test
    fun testVolumeNormalizationGainQuietSong() {
        // 12 notes with quiet velocity (50)
        val quietNotes = (1..12).flatMap { idx ->
            listOf(
                Triple(0, 60 + (idx % 8), 50),
                Triple(120, 60 + (idx % 8), 0)
            )
        }
        val bytes = createMelodyMidiBytes(quietNotes)
        val gain = MidiMelodyExtractor.calculateMidiVolumeNormalizationGain(bytes)
        org.junit.Assert.assertTrue("Quiet song should receive a boost gain > 1.0f (got $gain)", gain > 1.2f)
        org.junit.Assert.assertTrue("Boost gain should be capped at 1.35f (got $gain)", gain <= 1.35f)
    }

    @Test
    fun testVolumeNormalizationGainLoudSong() {
        // 12 notes with loud velocity (120)
        val loudNotes = (1..12).flatMap { idx ->
            listOf(
                Triple(0, 60 + (idx % 8), 120),
                Triple(120, 60 + (idx % 8), 0)
            )
        }
        val bytes = createMelodyMidiBytes(loudNotes)
        val gain = MidiMelodyExtractor.calculateMidiVolumeNormalizationGain(bytes)
        org.junit.Assert.assertTrue("Loud song should receive an attenuation gain < 1.0f (got $gain)", gain < 0.85f)
        org.junit.Assert.assertTrue("Gain should not fall below 0.65f floor (got $gain)", gain >= 0.65f)
    }

    @Test
    fun testVolumeNormalizationGainInvalidOrEmpty() {
        assertEquals(1.0f, MidiMelodyExtractor.calculateMidiVolumeNormalizationGain(ByteArray(0)), 0.001f)
        assertEquals(1.0f, MidiMelodyExtractor.calculateMidiVolumeNormalizationGain(ByteArray(10)), 0.001f)
    }
}
