package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.library.BosSingDataAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

class BosSingDataAnalyzerTest {

    private val analyzer = BosSingDataAnalyzer()

    @Test
    fun testMalformedAndEmptyDataHandledSafely() {
        // 1. Empty input
        val emptyResult = analyzer.parseIndex(ByteArrayInputStream(ByteArray(0)))
        assertTrue("Empty stream should return empty song list", emptyResult.isEmpty())

        // 2. Truncated input (less than minimal header)
        val truncatedResult = analyzer.parseIndex(ByteArrayInputStream(ByteArray(100)))
        assertTrue("Truncated stream should return empty song list", truncatedResult.isEmpty())

        // 3. Non-existent file analysis
        val report = analyzer.analyze(File("non_existent_file.bin"))
        assertEquals(0, report.totalIndexedSongs)
        assertTrue(report.warnings.isNotEmpty())
    }

    @Test
    fun testActualDataFilesIfPresent() {
        val idxFile = File("src/main/assets/Data/shubidx")
        val blobFile = File("src/main/assets/Data/shubblob")

        if (!idxFile.exists()) {
            println("Skipping real file test: ${idxFile.absolutePath} not found in test runner working dir")
            return
        }

        // Test index parsing
        val songs = analyzer.parseIndex(idxFile)
        println("Discovered total songs in index: ${songs.size}")
        assertTrue("Index should contain thousands of songs", songs.size > 10000)

        // Verify specific known songs exist
        val eyeInTheSky = songs.find { it.title.equals("Eye in the Sky", ignoreCase = true) }
        assertNotNull("Should find 'Eye in the Sky'", eyeInTheSky)
        assertEquals("Alan Parson", eyeInTheSky?.artist)
        println("Found: ${eyeInTheSky?.songNumber} - ${eyeInTheSky?.title} by ${eyeInTheSky?.artist} (ID: ${eyeInTheSky?.songId})")

        val badMedicine = songs.find { it.title.equals("Bad Medicine", ignoreCase = true) }
        assertNotNull("Should find 'Bad Medicine'", badMedicine)
        assertEquals("Bon Jovi", badMedicine?.artist)
        println("Found: ${badMedicine?.songNumber} - ${badMedicine?.title} by ${badMedicine?.artist} (ID: ${badMedicine?.songId})")

        // If blob is present, analyze first 50 records non-destructively
        if (blobFile.exists()) {
            val report = analyzer.analyze(idxFile, blobFile, maxBlobRecords = 50)
            println("Blob scan report: ${report.totalBlobRecordsScanned} records scanned, ${report.matchedSongsCount} matched, ${report.unsupportedBlobCount} unsupported.")
            assertTrue("Should scan up to 50 records", report.totalBlobRecordsScanned in 1..50)
            assertTrue("Should match indexed songs in blob", report.matchedSongsCount > 0)
        }
    }

    @Test
    fun testSongNameParserPatterns() {
        val p1 = com.example.midikaraokeplayer.library.SongNameParser.parse("079049 - The Lazy Song - Bruno Mars.mid")
        assertEquals(79049, p1.songNumber)
        assertEquals("The Lazy Song", p1.title)
        assertEquals("Bruno Mars", p1.artist)

        val p2 = com.example.midikaraokeplayer.library.SongNameParser.parse("000119 - Jingle Bells - Christmas Song.mid")
        assertEquals(119, p2.songNumber)
        assertEquals("Jingle Bells", p2.title)
        assertEquals("Christmas Song", p2.artist)

        val p3 = com.example.midikaraokeplayer.library.SongNameParser.parse("Kamikazee - Narda (fix).mid")
        assertEquals(null, p3.songNumber)
        assertEquals("Narda (fix)", p3.title)
        assertEquals("Kamikazee", p3.artist)

        val p4 = com.example.midikaraokeplayer.library.SongNameParser.parse("000083 - Dawat Ko - Ilocano Song.mid")
        assertEquals(83, p4.songNumber)
        assertEquals("Dawat Ko", p4.title)
        assertEquals("Ilocano Song", p4.artist)
    }
}
