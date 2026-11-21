package com.example.midikaraokeplayer.util

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GDriveDownloaderManagerTest {

    @Test
    fun testDirectDownloadUrlFormat() {
        val fileId = "1a2b3c4d5e6f7g8h9i0j"
        val url = GDriveDownloaderManager.getDirectDownloadUrl(fileId)
        assertTrue(url.contains("1a2b3c4d5e6f7g8h9i0j"))
        assertTrue(url.contains("export=download"))
    }

    @Test
    fun testZipExtractor() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "zip_test_${System.currentTimeMillis()}")
        tempDir.mkdirs()

        val zipFile = File(tempDir, "test.zip")
        val outDir = File(tempDir, "output")

        val bos = ByteArrayOutputStream()
        val zos = ZipOutputStream(bos)

        val entry = ZipEntry("BosSing/test.txt")
        zos.putNextEntry(entry)
        zos.write("Hello BosSing".toByteArray(Charsets.UTF_8))
        zos.closeEntry()
        zos.close()

        zipFile.writeBytes(bos.toByteArray())

        val success = BosSingZipExtractor.extractZipFile(zipFile, outDir)
        assertTrue("Zip extraction must succeed", success)

        val extractedFile = File(outDir, "test.txt")
        assertTrue("Extracted file must exist", extractedFile.exists())
        assertEquals("Hello BosSing", extractedFile.readText())
    }
}
