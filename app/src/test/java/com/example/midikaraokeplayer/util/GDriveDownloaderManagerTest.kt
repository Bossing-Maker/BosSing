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
        tempDir.deleteRecursively()
    }

    @Test
    fun testZipExtractorBlocksZipSlipTraversal() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "zip_slip_test_${System.currentTimeMillis()}")
        tempDir.mkdirs()
        try {
            val zipFile = File(tempDir, "evil.zip")
            val outDir = File(tempDir, "output")
            val escapedFile = File(tempDir, "pwned.txt")
            assertFalse(escapedFile.exists())

            val bos = ByteArrayOutputStream()
            ZipOutputStream(bos).use { zos ->
                zos.putNextEntry(ZipEntry("../../pwned.txt"))
                zos.write("malicious".toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            val zipBytes = bos.toByteArray()
            zipFile.writeBytes(zipBytes)

            val fileSuccess = BosSingZipExtractor.extractZipFile(zipFile, outDir)
            assertFalse("extractZipFile must reject Zip Slip path traversal", fileSuccess)
            assertFalse("Escaped file must not be created via extractZipFile", escapedFile.exists())

            val streamSuccess = BosSingZipExtractor.extractZipStream(zipBytes.inputStream(), outDir)
            assertFalse("extractZipStream must reject Zip Slip path traversal", streamSuccess)
            assertFalse("Escaped file must not be created via extractZipStream", escapedFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testResolveRedirectUrlAndCookieForwardingPolicy() {
        val base = java.net.URL("https://drive.usercontent.google.com/download?id=123")
        val relative = GDriveDownloaderManager.resolveRedirectUrl(base, "/uc?export=download&id=123")
        assertEquals("https://drive.usercontent.google.com/uc?export=download&id=123", relative.toString())

        val absolute = GDriveDownloaderManager.resolveRedirectUrl(base, "https://doc-00-docs.googleusercontent.com/docs/securesc/abc")
        assertEquals("doc-00-docs.googleusercontent.com", absolute.host)

        assertTrue(GDriveDownloaderManager.shouldForwardCookiesOnRedirect("drive.usercontent.google.com", "drive.google.com"))
        assertTrue(GDriveDownloaderManager.shouldForwardCookiesOnRedirect("drive.google.com", "doc-00-docs.googleusercontent.com"))
        assertFalse(GDriveDownloaderManager.shouldForwardCookiesOnRedirect("drive.google.com", "evil.example.com"))
        assertFalse(GDriveDownloaderManager.shouldForwardCookiesOnRedirect("evil.example.com", "drive.google.com"))
    }
}
