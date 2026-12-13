package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.library.CustomBlobLibraryReader
import com.example.midikaraokeplayer.model.SongMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

class CustomBlobLibraryReaderTest {

    @Test
    fun testSyntheticBlobHeaderValidation() {
        // 1. Valid Header: "MKBL" + version 1 (0x00 0x01)
        val validHeader = byteArrayOf('M'.code.toByte(), 'K'.code.toByte(), 'B'.code.toByte(), 'L'.code.toByte(), 0x00, 0x01)
        val result = CustomBlobLibraryReader.verifyBlobHeader(ByteArrayInputStream(validHeader))
        assertTrue("Valid header should succeed", result.isSuccess)
        assertEquals(1, result.getOrNull())

        // 2. Corrupted Magic: "XXXX" + version 1
        val corruptedMagic = byteArrayOf('X'.code.toByte(), 'X'.code.toByte(), 'X'.code.toByte(), 'X'.code.toByte(), 0x00, 0x01)
        val badMagicResult = CustomBlobLibraryReader.verifyBlobHeader(ByteArrayInputStream(corruptedMagic))
        assertFalse("Bad magic should fail", badMagicResult.isSuccess)

        // 3. Unsupported Version: "MKBL" + version 2 (0x00 0x02)
        val unsupportedVersion = byteArrayOf('M'.code.toByte(), 'K'.code.toByte(), 'B'.code.toByte(), 'L'.code.toByte(), 0x00, 0x02)
        val badVersionResult = CustomBlobLibraryReader.verifyBlobHeader(ByteArrayInputStream(unsupportedVersion))
        assertFalse("Unsupported version should fail", badVersionResult.isSuccess)

        // 4. Truncated Header: less than 6 bytes
        val truncatedHeader = byteArrayOf('M'.code.toByte(), 'K'.code.toByte(), 'B'.code.toByte())
        val truncatedResult = CustomBlobLibraryReader.verifyBlobHeader(ByteArrayInputStream(truncatedHeader))
        assertFalse("Truncated header should fail", truncatedResult.isSuccess)
    }

    @Test
    fun testSyntheticBlobExtraction() {
        val tempFile = File.createTempFile("test_blob_", ".blob").apply { deleteOnExit() }

        // Construct a mini blob:
        // Header: "MKBL" (4) + 0x00 0x01 (2)
        // Song 1: "MThd" + dummy bytes (16 bytes total)
        // Song 2: "MThd" + dummy bytes (20 bytes total)
        val dummySong1 = byteArrayOf(0x4D, 0x54, 0x68, 0x64, 0x00, 0x00, 0x00, 0x06, 0x00, 0x01, 0x00, 0x01, 0x01, 0xE0.toByte(), 0x00, 0x00)
        val dummySong2 = byteArrayOf(0x4D, 0x54, 0x68, 0x64, 0x00, 0x00, 0x00, 0x06, 0x00, 0x01, 0x00, 0x02, 0x01, 0xE0.toByte(), 0x00, 0x01, 0x02, 0x03, 0x04, 0x05)

        FileOutputStream(tempFile).use { fos ->
            fos.write("MKBL".toByteArray(StandardCharsets.US_ASCII))
            fos.write(0x00)
            fos.write(0x01)
            fos.write(dummySong1)
            fos.write(dummySong2)
        }

        // Verify header on file
        val headerResult = CustomBlobLibraryReader.verifyBlobHeader(tempFile)
        assertTrue(headerResult.isSuccess)
        assertEquals(1, headerResult.getOrNull())

        // Extract Song 1: offset = 6, length = dummySong1.size
        val song1Result = CustomBlobLibraryReader.extractSongBytes(tempFile, 6L, dummySong1.size)
        assertTrue("Song 1 extraction should succeed", song1Result.isSuccess)
        val song1Bytes = song1Result.getOrThrow()
        assertEquals(dummySong1.size, song1Bytes.size)
        assertTrue(song1Bytes.contentEquals(dummySong1))

        // Extract Song 2: offset = 6 + dummySong1.size, length = dummySong2.size
        val song2Result = CustomBlobLibraryReader.extractSongBytes(tempFile, 6L + dummySong1.size.toLong(), dummySong2.size)
        assertTrue("Song 2 extraction should succeed", song2Result.isSuccess)
        val song2Bytes = song2Result.getOrThrow()
        assertEquals(dummySong2.size, song2Bytes.size)
        assertTrue(song2Bytes.contentEquals(dummySong2))

        // Out of bounds extraction
        val outOfBounds = CustomBlobLibraryReader.extractSongBytes(tempFile, 99999L, 100)
        assertFalse("Out of bounds extraction should fail", outOfBounds.isSuccess)
    }

    @Test
    fun testParseIndexJsonStream() {
        val json = """
            {
              "format": "MidiKaraokeLibrary",
              "version": 1,
              "blob_file": "songs.blob",
              "song_count": 2,
              "songs": [
                {
                  "song_number": 1,
                  "title": "000001 - Trust in Me - Francesca Beghe",
                  "filename": "000001 - Trust in Me - Francesca Beghe.mid",
                  "offset": 0,
                  "length": 46363,
                  "sha256": "99f373601e9dffcc65d2bb0779c6ed0e58201d42b8f830c9290a7a7626ee131d"
                },
                {
                  "song_number": 2,
                  "title": "000002 - Boom Boom Boom - Venga Boys",
                  "filename": "000002 - Boom Boom Boom - Venga Boys.mid",
                  "offset": 46363,
                  "length": 57309,
                  "sha256": "20ce2c761ddaa5e628c70dfc4309bb1b785523af46d8bef7bcca10573f0391b8"
                }
              ]
            }
        """.trimIndent()

        val parseResult = CustomBlobLibraryReader.parseIndexStream(ByteArrayInputStream(json.toByteArray(StandardCharsets.UTF_8)))
        assertTrue("Index parsing should succeed", parseResult.isSuccess)

        val songs = parseResult.getOrThrow()
        assertEquals(2, songs.size)

        val song1 = songs[0]
        assertEquals(1, song1.songNumber)
        assertEquals("Trust in Me", song1.cleanTitle)
        assertEquals("Francesca Beghe", song1.cleanArtist)
        assertEquals(0L, song1.offset)
        assertEquals(46363, song1.length)

        val songItem1 = song1.toSongItem("/storage/emulated/0/BosSing/songs.blob")
        assertEquals(1, songItem1.songNumber)
        assertEquals("Trust in Me", songItem1.title)
        assertEquals("Francesca Beghe", songItem1.artist)
        assertEquals(SongMediaType.CUSTOM_BLOB, songItem1.mediaType)
        assertTrue(songItem1.isAvailable)
        assertEquals(0L, songItem1.blobOffset)
        assertEquals(46363, songItem1.blobLength)

        val song2 = songs[1]
        assertEquals(2, song2.songNumber)
        assertEquals("Boom Boom Boom", song2.cleanTitle)
        assertEquals("Venga Boys", song2.cleanArtist)
        assertEquals(46363L, song2.offset)
        assertEquals(57309, song2.length)
    }

    @Test
    fun testRealCustomLibraryIfPresent() {
        val outDir = System.getenv("BOSSING_DATA_CREATOR_OUT")?.takeIf { it.isNotBlank() } ?: return
        val indexFile = File(outDir, "songs.idx")
        val blobFile = File(outDir, "songs.blob")

        if (!indexFile.exists() || !blobFile.exists()) {
            println("Skipping real custom library test: files not found at ${indexFile.absolutePath}")
            return
        }

        println("Validating real custom library...")
        println("Index path: ${indexFile.absolutePath} (${indexFile.length()} bytes)")
        println("Blob path: ${blobFile.absolutePath} (${blobFile.length()} bytes)")

        // 1. Verify Blob Header on real 2.16 GB file
        val headerResult = CustomBlobLibraryReader.verifyBlobHeader(blobFile)
        assertTrue("Real blob header should be valid", headerResult.isSuccess)
        assertEquals(1, headerResult.getOrThrow())
        println("Blob header verified: MKBL Version 1 OK")

        // 2. Parse real 47,997 song index
        val startTime = System.currentTimeMillis()
        val indexResult = CustomBlobLibraryReader.parseIndex(indexFile)
        val elapsedMs = System.currentTimeMillis() - startTime

        assertTrue("Real index parse should succeed", indexResult.isSuccess)
        val songs = indexResult.getOrThrow()
        assertEquals(47997, songs.size)
        println("Parsed ${songs.size} songs in ${elapsedMs}ms! (Avg: ${(elapsedMs * 1000f) / songs.size} us/song)")

        // 3. Inspect Song #1
        val firstSong = songs[0]
        assertEquals(1, firstSong.songNumber)
        assertEquals("Trust in Me", firstSong.cleanTitle)
        assertEquals("Francesca Beghe", firstSong.cleanArtist)
        assertEquals(0L, firstSong.offset)
        assertEquals(46363, firstSong.length)

        // 4. Extract Song #1 MIDI bytes directly from 2.16 GB blob
        val extractStart = System.nanoTime()
        val song1BytesResult = CustomBlobLibraryReader.extractSongBytes(blobFile, firstSong.offset, firstSong.length)
        val extractNanos = System.nanoTime() - extractStart

        assertTrue("Song 1 extraction should succeed", song1BytesResult.isSuccess)
        val song1Bytes = song1BytesResult.getOrThrow()
        assertEquals(46363, song1Bytes.size)

        // Verify MThd header
        assertEquals(0x4D.toByte(), song1Bytes[0]) // M
        assertEquals(0x54.toByte(), song1Bytes[1]) // T
        assertEquals(0x68.toByte(), song1Bytes[2]) // h
        assertEquals(0x64.toByte(), song1Bytes[3]) // d
        println("Extracted Song #1 ('${firstSong.cleanTitle}') in ${extractNanos / 1_000_000.0}ms - Valid MThd MIDI confirmed!")

        // 5. Inspect and extract Song #5 ("The Power of Goodbye")
        val song5 = songs.find { it.songNumber == 5 }
        assertNotNull(song5)
        assertEquals("The Power of Goodbye", song5?.cleanTitle)
        assertEquals("Madonna", song5?.cleanArtist)

        val song5BytesResult = CustomBlobLibraryReader.extractSongBytes(blobFile, song5!!.offset, song5.length)
        assertTrue("Song 5 extraction should succeed", song5BytesResult.isSuccess)
        val song5Bytes = song5BytesResult.getOrThrow()
        assertEquals(song5.length, song5Bytes.size)
        assertEquals(0x4D.toByte(), song5Bytes[0])
        println("Extracted Song #5 ('${song5.cleanTitle}' by ${song5.cleanArtist}) - Valid MThd MIDI confirmed!")
    }
}
