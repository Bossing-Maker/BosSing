package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.util.MidiTransposer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class MidiTransposerTest {

    /**
     * Helper to build a valid minimal Standard MIDI Format 0 file with 1 track.
     */
    private fun createSampleMidiBytes(
        channel1Note: Int,
        channel10DrumNote: Int,
        usPerQuarter: Int = 500000
    ): ByteArray {
        val out = ByteArrayOutputStream()

        // 1. MThd Header (Format 0, 1 Track, 120 ticks/quarter)
        out.write("MThd".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, 6)) // Header length
        out.write(byteArrayOf(0, 0)) // Format 0
        out.write(byteArrayOf(0, 1)) // 1 track
        out.write(byteArrayOf(0, 120.toByte())) // 120 division

        // 2. Track Data
        val trackData = ByteArrayOutputStream()

        // Set Tempo: Delta 0, FF 51 03 <usPerQuarter>
        trackData.write(0) // delta 0
        trackData.write(0xFF)
        trackData.write(0x51)
        trackData.write(0x03)
        trackData.write((usPerQuarter shr 16) and 0xFF)
        trackData.write((usPerQuarter shr 8) and 0xFF)
        trackData.write(usPerQuarter and 0xFF)

        // Note On: Delta 0, Channel 0 (Melodic instrument, e.g. Piano), Note channel1Note, Velocity 64
        trackData.write(0) // delta 0
        trackData.write(0x90) // Note On Channel 0
        trackData.write(channel1Note)
        trackData.write(64)

        // Note On: Delta 0, Channel 9 (MIDI Channel 10, Drums), Note channel10DrumNote, Velocity 100
        trackData.write(0) // delta 0
        trackData.write(0x99) // Note On Channel 9 (Drums)
        trackData.write(channel10DrumNote)
        trackData.write(100)

        // End of Track: Delta 120, FF 2F 00
        trackData.write(120) // delta 120
        trackData.write(0xFF)
        trackData.write(0x2F)
        trackData.write(0x00)

        val trackBytes = trackData.toByteArray()

        // Write MTrk chunk
        out.write("MTrk".toByteArray(Charsets.US_ASCII))
        val len = trackBytes.size
        out.write(byteArrayOf(
            ((len shr 24) and 0xFF).toByte(),
            ((len shr 16) and 0xFF).toByte(),
            ((len shr 8) and 0xFF).toByte(),
            (len and 0xFF).toByte()
        ))
        out.write(trackBytes)

        return out.toByteArray()
    }

    @Test
    fun testPitchTranspositionShiftsMelodyAndProtectsDrums() {
        val originalBytes = createSampleMidiBytes(
            channel1Note = 60, // Middle C
            channel10DrumNote = 36 // Bass Drum (Channel 10)
        )

        // Transpose up by +2 semitones
        val transposedBytes = MidiTransposer.processMidi(originalBytes, semitones = 2)

        assertNotNull(transposedBytes)
        assertEquals(originalBytes.size, transposedBytes.size)

        // Find Note On channel 0 (0x90)
        var melodyNoteIndex = -1
        var drumNoteIndex = -1
        for (i in transposedBytes.indices) {
            if (transposedBytes[i] == 0x90.toByte()) {
                melodyNoteIndex = i + 1
            }
            if (transposedBytes[i] == 0x99.toByte()) {
                drumNoteIndex = i + 1
            }
        }

        // Channel 0 Note should be transposed: 60 + 2 = 62 (D)
        assertEquals(62, transposedBytes[melodyNoteIndex].toInt())

        // Channel 9 (Drums) Note MUST NOT be transposed: remains 36
        assertEquals(36, transposedBytes[drumNoteIndex].toInt())
    }

    @Test
    fun testDownwardTransposition() {
        val originalBytes = createSampleMidiBytes(
            channel1Note = 65, // F
            channel10DrumNote = 38 // Snare (Channel 10)
        )

        // Transpose down by -3 semitones
        val transposedBytes = MidiTransposer.processMidi(originalBytes, semitones = -3)

        var melodyNoteIndex = -1
        var drumNoteIndex = -1
        for (i in transposedBytes.indices) {
            if (transposedBytes[i] == 0x90.toByte()) {
                melodyNoteIndex = i + 1
            }
            if (transposedBytes[i] == 0x99.toByte()) {
                drumNoteIndex = i + 1
            }
        }

        // 65 - 3 = 62 (D)
        assertEquals(62, transposedBytes[melodyNoteIndex].toInt())
        // Drum stays 38
        assertEquals(38, transposedBytes[drumNoteIndex].toInt())
    }

    @Test
    fun testTempoAdjustmentScalesMicroseconds() {
        // Original 500,000 us (120 BPM)
        val originalBytes = createSampleMidiBytes(channel1Note = 60, channel10DrumNote = 36, usPerQuarter = 500000)

        // Speed up by 1.25x (+25% faster -> lower usPerQuarter)
        val fasterBytes = MidiTransposer.processMidi(originalBytes, semitones = 0, tempoMultiplier = 1.25f)

        // Find 0xFF 0x51 0x03
        var tempoIndex = -1
        for (i in 0 until fasterBytes.size - 5) {
            if (fasterBytes[i] == 0xFF.toByte() && fasterBytes[i + 1] == 0x51.toByte() && fasterBytes[i + 2] == 0x03.toByte()) {
                tempoIndex = i + 3
                break
            }
        }

        val fasterUs = ((fasterBytes[tempoIndex].toInt() and 0xFF) shl 16) or
                ((fasterBytes[tempoIndex + 1].toInt() and 0xFF) shl 8) or
                (fasterBytes[tempoIndex + 2].toInt() and 0xFF)

        // 500,000 / 1.25 = 400,000
        assertEquals(400000, fasterUs)
    }

    /**
     * Builds a Format 1 Multi-Track Standard MIDI file:
     * Track 0: Tempo and Info
     * Track 1: Backing Piano (Channel 0)
     * Track 2: Lead Vocal Guide (Optional track name and/or lyrics)
     * Track 3: Drums (Channel 9)
     */
    private fun createMultiTrackMidiBytes(
        melodyTrackName: String? = "Melody Guide",
        melodyLyric: String? = null,
        pianoNote: Int = 60,
        melodyNote: Int = 72,
        drumNote: Int = 36
    ): ByteArray {
        val out = ByteArrayOutputStream()

        // 1. MThd Header (Format 1, 4 Tracks, 120 ticks/quarter)
        out.write("MThd".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, 6))
        out.write(byteArrayOf(0, 1)) // Format 1
        out.write(byteArrayOf(0, 4)) // 4 tracks
        out.write(byteArrayOf(0, 120.toByte())) // 120 division

        // Track 0: Tempo
        val trk0 = ByteArrayOutputStream()
        trk0.write(0) // delta 0
        trk0.write(0xFF); trk0.write(0x51); trk0.write(0x03)
        trk0.write(byteArrayOf(0x07, 0xA1.toByte(), 0x20)) // 500,000 us
        trk0.write(0) // delta 0
        trk0.write(0xFF); trk0.write(0x2F); trk0.write(0x00) // End
        writeTrackChunk(out, trk0.toByteArray())

        // Track 1: Backing Piano (Channel 0, Note 60, Vel 64)
        val trk1 = ByteArrayOutputStream()
        trk1.write(0)
        trk1.write(0x90); trk1.write(pianoNote); trk1.write(64)
        trk1.write(120)
        trk1.write(0xFF); trk1.write(0x2F); trk1.write(0x00)
        writeTrackChunk(out, trk1.toByteArray())

        // Track 2: Melody / Vocal Guide (Channel 3, Note 72, Vel 80)
        val trk2 = ByteArrayOutputStream()
        if (melodyTrackName != null) {
            val nameBytes = melodyTrackName.toByteArray(Charsets.US_ASCII)
            trk2.write(0)
            trk2.write(0xFF); trk2.write(0x03); trk2.write(nameBytes.size)
            trk2.write(nameBytes)
        }
        if (melodyLyric != null) {
            val lyricBytes = melodyLyric.toByteArray(Charsets.US_ASCII)
            trk2.write(0)
            trk2.write(0xFF); trk2.write(0x05); trk2.write(lyricBytes.size)
            trk2.write(lyricBytes)
        }
        trk2.write(0)
        trk2.write(0x93); trk2.write(melodyNote); trk2.write(80) // Note On Ch 3, Vel 80
        trk2.write(120)
        trk2.write(0xFF); trk2.write(0x2F); trk2.write(0x00)
        writeTrackChunk(out, trk2.toByteArray())

        // Track 3: Drums (Channel 9, Note 36, Vel 100)
        val trk3 = ByteArrayOutputStream()
        trk3.write(0)
        trk3.write(0x99); trk3.write(drumNote); trk3.write(100) // Drums Ch 9, Vel 100
        trk3.write(120)
        trk3.write(0xFF); trk3.write(0x2F); trk3.write(0x00)
        writeTrackChunk(out, trk3.toByteArray())

        return out.toByteArray()
    }

    private fun writeTrackChunk(out: ByteArrayOutputStream, trackBytes: ByteArray) {
        out.write("MTrk".toByteArray(Charsets.US_ASCII))
        val len = trackBytes.size
        out.write(byteArrayOf(
            ((len shr 24) and 0xFF).toByte(),
            ((len shr 16) and 0xFF).toByte(),
            ((len shr 8) and 0xFF).toByte(),
            (len and 0xFF).toByte()
        ))
        out.write(trackBytes)
    }

    @Test
    fun testMelodyGuideMutingFormat1WithTrackName() {
        val midiBytes = createMultiTrackMidiBytes(
            melodyTrackName = "Lead Vocal Melody",
            pianoNote = 60,
            melodyNote = 72,
            drumNote = 36
        )

        // When muteMelody = true: Melody velocity becomes 0, piano and drums unchanged
        val mutedBytes = MidiTransposer.processMidi(midiBytes, semitones = 0, muteMelody = true)

        // Locate Note On events:
        // Ch 0 (Piano): 0x90 60 <vel>
        // Ch 3 (Melody): 0x93 72 <vel>
        // Ch 9 (Drums): 0x99 36 <vel>
        var pianoVel = -1
        var melodyVel = -1
        var drumVel = -1

        for (i in 0 until mutedBytes.size - 2) {
            if (mutedBytes[i] == 0x90.toByte() && mutedBytes[i + 1] == 60.toByte()) {
                pianoVel = mutedBytes[i + 2].toInt()
            }
            if (mutedBytes[i] == 0x93.toByte() && mutedBytes[i + 1] == 72.toByte()) {
                melodyVel = mutedBytes[i + 2].toInt()
            }
            if (mutedBytes[i] == 0x99.toByte() && mutedBytes[i + 1] == 36.toByte()) {
                drumVel = mutedBytes[i + 2].toInt()
            }
        }

        assertEquals("Melody Note On velocity must be 0 (muted)", 0, melodyVel)
        assertEquals("Piano Note On velocity must remain 64", 64, pianoVel)
        assertEquals("Drum Note On velocity must remain 100", 100, drumVel)

        // When muteMelody = false: Melody velocity remains 80
        val unmutedBytes = MidiTransposer.processMidi(midiBytes, semitones = 0, muteMelody = false)
        var unmutedMelodyVel = -1
        for (i in 0 until unmutedBytes.size - 2) {
            if (unmutedBytes[i] == 0x93.toByte() && unmutedBytes[i + 1] == 72.toByte()) {
                unmutedMelodyVel = unmutedBytes[i + 2].toInt()
            }
        }
        assertEquals("Melody Note On velocity must remain 80 when unmuted", 80, unmutedMelodyVel)

        // Phase 21 Option A: When melodyVolumeMultiplier = 0.35f: Melody velocity is scaled (80 * 0.35 = 28)
        val softBytes = MidiTransposer.processMidi(
            midiBytes = midiBytes,
            semitones = 0,
            muteMelody = false,
            melodyVolumeMultiplier = 0.35f
        )
        var softMelodyVel = -1
        var softPianoVel = -1
        var softDrumVel = -1
        for (i in 0 until softBytes.size - 2) {
            if (softBytes[i] == 0x90.toByte() && softBytes[i + 1] == 60.toByte()) {
                softPianoVel = softBytes[i + 2].toInt()
            }
            if (softBytes[i] == 0x93.toByte() && softBytes[i + 1] == 72.toByte()) {
                softMelodyVel = softBytes[i + 2].toInt()
            }
            if (softBytes[i] == 0x99.toByte() && softBytes[i + 1] == 36.toByte()) {
                softDrumVel = softBytes[i + 2].toInt()
            }
        }
        assertEquals("Melody Note On velocity must be scaled to 28 for soft guide", 28, softMelodyVel)
        assertEquals("Piano Note On velocity must remain 64", 64, softPianoVel)
        assertEquals("Drum Note On velocity must remain 100", 100, softDrumVel)
    }

    @Test
    fun testMelodyGuideMutingWithLyrics() {
        // Track without "Melody" in name, but has lyric events (.KAR format)
        val midiBytes = createMultiTrackMidiBytes(
            melodyTrackName = "Track 2",
            melodyLyric = "Hello",
            pianoNote = 60,
            melodyNote = 72,
            drumNote = 36
        )

        val mutedBytes = MidiTransposer.processMidi(midiBytes, semitones = 0, muteMelody = true)

        var pianoVel = -1
        var melodyVel = -1
        for (i in 0 until mutedBytes.size - 2) {
            if (mutedBytes[i] == 0x90.toByte() && mutedBytes[i + 1] == 60.toByte()) {
                pianoVel = mutedBytes[i + 2].toInt()
            }
            if (mutedBytes[i] == 0x93.toByte() && mutedBytes[i + 1] == 72.toByte()) {
                melodyVel = mutedBytes[i + 2].toInt()
            }
        }

        assertEquals("Melody detected by lyrics must be muted", 0, melodyVel)
        assertEquals("Piano must remain unmuted", 64, pianoVel)
    }

    @Test
    fun testMelodyGuideMutingFormat0() {
        val originalBytes = createSampleMidiBytes(channel1Note = 60, channel10DrumNote = 36)
        // In createSampleMidiBytes: Ch 0 has note 60 (vel 64), Ch 9 has note 36 (vel 100).
        // For Format 0 fallback: Channel 0 is detected as lead melodic channel.
        val mutedBytes = MidiTransposer.processMidi(originalBytes, semitones = 0, muteMelody = true)

        var ch0Vel = -1
        var drumVel = -1
        for (i in 0 until mutedBytes.size - 2) {
            if (mutedBytes[i] == 0x90.toByte() && mutedBytes[i + 1] == 60.toByte()) {
                ch0Vel = mutedBytes[i + 2].toInt()
            }
            if (mutedBytes[i] == 0x99.toByte() && mutedBytes[i + 1] == 36.toByte()) {
                drumVel = mutedBytes[i + 2].toInt()
            }
        }

        assertEquals("Format 0 melodic note must be muted", 0, ch0Vel)
        assertEquals("Drums must remain untouched", 100, drumVel)
    }

    @Test
    fun testTransposeAndMelodyMuteTogether() {
        val midiBytes = createMultiTrackMidiBytes(
            melodyTrackName = "Vocal Track",
            pianoNote = 60,
            melodyNote = 72,
            drumNote = 36
        )

        // Transpose +3 semitones AND mute melody
        val processedBytes = MidiTransposer.processMidi(midiBytes, semitones = 3, muteMelody = true)

        var pianoNote = -1
        var pianoVel = -1
        var melodyVel = -1
        var drumNote = -1
        var drumVel = -1

        for (i in 0 until processedBytes.size - 2) {
            if (processedBytes[i] == 0x90.toByte()) {
                pianoNote = processedBytes[i + 1].toInt()
                pianoVel = processedBytes[i + 2].toInt()
            }
            if (processedBytes[i] == 0x93.toByte()) {
                melodyVel = processedBytes[i + 2].toInt()
            }
            if (processedBytes[i] == 0x99.toByte()) {
                drumNote = processedBytes[i + 1].toInt()
                drumVel = processedBytes[i + 2].toInt()
            }
        }

        assertEquals("Piano note transposed: 60 + 3 = 63", 63, pianoNote)
        assertEquals("Piano velocity untouched", 64, pianoVel)
        assertEquals("Melody velocity muted to 0", 0, melodyVel)
        assertEquals("Drum note untouched", 36, drumNote)
        assertEquals("Drum velocity untouched", 100, drumVel)
    }
}
