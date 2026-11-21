package com.example.midikaraokeplayer.library

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater

class BlobSongLibraryRepositoryTest {

    private lateinit var testDir: File

    @Before
    fun setUp() {
        testDir = File(System.getProperty("java.io.tmpdir"), "blob_test_${System.currentTimeMillis()}")
        testDir.mkdirs()
    }

    @Test
    fun testLoadIndexAndExtractMidi() {
        val idxFile = File(testDir, "songs.idx")
        val blobFile = File(testDir, "songs.blob")

        // 1. Create a dummy ZLIB compressed payload for song #101
        val dummyMidiText = "MThd\u0000\u0000\u0000\u0006\u0000\u0001\u0000\u0001\u0000\u0060MTrk\u0000\u0000\u0000\u0004\u0000\u00FF\u002F\u0000"
        val rawMidiBytes = dummyMidiText.toByteArray(StandardCharsets.ISO_8859_1)

        val deflater = Deflater()
        deflater.setInput(rawMidiBytes)
        deflater.finish()
        val compStream = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            compStream.write(buf, 0, count)
        }
        deflater.end()
        val compBytes = compStream.toByteArray()

        blobFile.writeBytes(compBytes)

        // 2. Build 116-byte index record for song #101
        val idxBuffer = ByteBuffer.allocate(8 + 116).order(ByteOrder.LITTLE_ENDIAN)
        idxBuffer.put("SHUB".toByteArray(StandardCharsets.US_ASCII))
        idxBuffer.putInt(1) // 1 song

        // Record 1: ID 101, Title: "Pusong Bato", Artist: "Renee dela Rosa", Offset 0, Length compBytes.size
        idxBuffer.putInt(101)

        val titleBytes = ByteArray(52)
        val rawTitle = "Pusong Bato".toByteArray(StandardCharsets.UTF_8)
        System.arraycopy(rawTitle, 0, titleBytes, 0, rawTitle.size)
        idxBuffer.put(titleBytes)

        val artistBytes = ByteArray(52)
        val rawArtist = "Renee dela Rosa".toByteArray(StandardCharsets.UTF_8)
        System.arraycopy(rawArtist, 0, artistBytes, 0, rawArtist.size)
        idxBuffer.put(artistBytes)

        idxBuffer.putInt(compBytes.size) // compressed length
        idxBuffer.putInt(rawMidiBytes.size) // uncompressed length

        idxFile.writeBytes(idxBuffer.array())

        // 3. Test Load Index
        val repository = BlobSongLibraryRepository()
        val loaded = repository.loadIndex(idxFile, blobFile)
        assertTrue("Index load must succeed", loaded)
        assertEquals(1, repository.totalSongCount)

        // 4. Test ID Lookup & Search
        val entry = repository.findSongById(101)
        assertNotNull("Song #101 must be found", entry)
        assertEquals("Pusong Bato", entry?.title)
        assertEquals("Renee dela Rosa", entry?.artist)

        val searchResults = repository.searchSongs("Pusong")
        assertEquals(1, searchResults.size)
        assertEquals("blob_101", searchResults[0].id)

        // 5. Test Extract MIDI Bytes
        val extractedMidi = repository.extractMidiBytes(101)
        assertNotNull("Extracted MIDI payload must not be null", extractedMidi)
        assertArrayEquals(rawMidiBytes, extractedMidi)
    }
}
