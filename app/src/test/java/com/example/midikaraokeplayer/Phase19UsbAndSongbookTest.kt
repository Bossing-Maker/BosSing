package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.library.SongbookExporter
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phase 19: Unit tests for USB Storage Scanner & Songbook Exporter.
 */
class Phase19UsbAndSongbookTest {

    private val sampleSongs = listOf(
        SongItem(
            id = "1",
            title = "My Way",
            artist = "Frank Sinatra",
            uriString = "file:///storage/usb/My_Way.mid",
            mediaType = SongMediaType.MIDI,
            songNumber = 100001
        ),
        SongItem(
            id = "2",
            title = "Anak",
            artist = "Freddie Aguilar",
            uriString = "file:///storage/usb/Anak.kar",
            mediaType = SongMediaType.MIDI,
            songNumber = 100002
        ),
        SongItem(
            id = "3",
            title = "Dancing Queen",
            artist = "ABBA",
            uriString = "file:///storage/usb/Dancing_Queen.mid",
            mediaType = SongMediaType.MIDI,
            songNumber = 79
        )
    )

    @Test
    fun testGenerateHtmlSongbookContent() {
        val html = SongbookExporter.generateHtmlSongbook(sampleSongs)

        assertNotNull(html)
        assertTrue("Should contain header", html.contains("BosSing Karaoke Songbook"))
        assertTrue("Should contain Frank Sinatra", html.contains("Frank Sinatra"))
        assertTrue("Should contain Freddie Aguilar", html.contains("Freddie Aguilar"))
        assertTrue("Should contain 6-digit formatted number 100001", html.contains("100001"))
        assertTrue("Should contain 6-digit padded number 000079", html.contains("000079"))
        assertTrue("Should contain search input", html.contains("id=\"searchBox\""))
        assertTrue("Should contain print stylesheet", html.contains("@media print"))
        assertTrue("Should contain song grid", html.contains("song-grid"))
        assertTrue("Should contain alpha tabs", html.contains("class=\"alpha-btn"))
        assertTrue("Should contain RSV action button", html.contains("btn-rsv"))
    }

    @Test
    fun testGenerateTextSongbookContent() {
        val txt = SongbookExporter.generateTextSongbook(sampleSongs)

        assertNotNull(txt)
        assertTrue("Should contain ASCII banner", txt.contains("BOSSING KARAOKE OFFICIAL SONGBOOK"))
        assertTrue("Should contain columns header", txt.contains("SONG #   | SONG TITLE"))
        assertTrue("Should contain formatted 100001", txt.contains("100001"))
        assertTrue("Should contain formatted 000079", txt.contains("000079"))
        assertTrue("Should contain Anak", txt.contains("Anak"))
        assertTrue("Should contain My Way", txt.contains("My Way"))
    }

    @Test
    fun testExportSongbookToFileSystem() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "bossing_test_songbook_${System.currentTimeMillis()}")
        tempDir.mkdirs()

        try {
            val htmlContent = SongbookExporter.generateHtmlSongbook(sampleSongs)
            val textContent = SongbookExporter.generateTextSongbook(sampleSongs)

            val htmlFile = File(tempDir, "BosSing_Songbook.html")
            val textFile = File(tempDir, "BosSing_Songbook.txt")

            htmlFile.writeText(htmlContent)
            textFile.writeText(textContent)

            assertTrue("HTML file should exist", htmlFile.exists())
            assertTrue("Text file should exist", textFile.exists())
            assertTrue("HTML file should have content", htmlFile.length() > 500)
            assertTrue("Text file should have content", textFile.length() > 200)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testUsbScannerDirectoryAccessibility() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "usb_test_dir_${System.currentTimeMillis()}")
        tempDir.mkdirs()
        try {
            assertTrue("Created directory should be accessible", com.example.midikaraokeplayer.library.UsbStorageScanner.isDirectoryAccessible(tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testFindCustomBlobFilesSubfolderAndCaseInsensitive() {
        val tempUsb = File(System.getProperty("java.io.tmpdir"), "usb_mount_test_${System.currentTimeMillis()}")
        val dataDir = File(tempUsb, "BosSing/Data")
        dataDir.mkdirs()

        try {
            // Create dummy SONGS.IDX and SONGS.BLOB with uppercase extension
            val idx = File(dataDir, "SONGS.IDX")
            val blob = File(dataDir, "SONGS.BLOB")
            idx.writeText("{\"songs\":[]}")
            blob.writeBytes(byteArrayOf(0x4D, 0x4B, 0x42, 0x4C, 0x00, 0x01, 0x00, 0x00))

            val found = com.example.midikaraokeplayer.library.UsbStorageScanner.findCustomBlobFiles(tempUsb)
            assertNotNull("Should find custom blob pair in BosSing/Data even with uppercase extensions", found)
            assertEquals("Index file should match", idx.canonicalPath, found!!.first.canonicalPath)
            assertEquals("Blob file should match", blob.canonicalPath, found.second.canonicalPath)
        } finally {
            tempUsb.deleteRecursively()
        }
    }

    @Test
    fun testStreamingWriteTextSongbookMatchesContent() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "bossing_stream_songbook_${System.currentTimeMillis()}")
        tempDir.mkdirs()
        try {
            val textFile = File(tempDir, "Streamed_Songbook.txt")
            SongbookExporter.writeTextSongbookToFile(sampleSongs, textFile)
            assertTrue("Streamed text file should exist", textFile.exists())
            val content = textFile.readText(Charsets.UTF_8)
            assertTrue(content.contains("BOSSING KARAOKE OFFICIAL SONGBOOK"))
            assertTrue(content.contains("100001"))
            assertTrue(content.contains("Anak"))
            assertTrue(content.contains("000079"))
            assertTrue(content.contains("My Way"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}

