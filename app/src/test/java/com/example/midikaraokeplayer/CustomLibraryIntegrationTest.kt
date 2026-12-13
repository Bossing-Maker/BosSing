package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.library.CustomBlobLibraryReader
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

class CustomLibraryIntegrationTest {

    @Test
    fun testCustomBlobSongItemConversion() {
        val entry = com.example.midikaraokeplayer.library.CustomBlobSongEntry(
            songNumber = 79049,
            rawTitle = "079049 - The Lazy Song - Bruno Mars",
            cleanTitle = "The Lazy Song",
            cleanArtist = "Bruno Mars",
            filename = "079049 - The Lazy Song - Bruno Mars.mid",
            offset = 123456L,
            length = 45000,
            sha256 = "dummy_sha256"
        )

        val songItem = entry.toSongItem("/storage/emulated/0/BosSing/songs.blob")

        assertEquals(79049, songItem.songNumber)
        assertEquals("The Lazy Song", songItem.title)
        assertEquals("Bruno Mars", songItem.artist)
        assertEquals(SongMediaType.CUSTOM_BLOB, songItem.mediaType)
        assertTrue(songItem.isAvailable)
        assertEquals(123456L, songItem.blobOffset)
        assertEquals(45000, songItem.blobLength)
        assertEquals("/storage/emulated/0/BosSing/songs.blob", songItem.uriString)
        assertFalse(songItem.isFavorite)
    }

    @Test
    fun testSongbookFilteringAndSearching() {
        val songs = listOf(
            SongItem(
                id = "custom_blob_1_0",
                title = "Trust in Me",
                artist = "Francesca Beghe",
                uriString = "/storage/emulated/0/BosSing/songs.blob",
                mediaType = SongMediaType.CUSTOM_BLOB,
                songNumber = 1,
                blobOffset = 0L,
                blobLength = 46363
            ),
            SongItem(
                id = "custom_blob_2_46363",
                title = "Boom Boom Boom",
                artist = "Venga Boys",
                uriString = "/storage/emulated/0/BosSing/songs.blob",
                mediaType = SongMediaType.CUSTOM_BLOB,
                songNumber = 2,
                blobOffset = 46363L,
                blobLength = 57309
            ),
            SongItem(
                id = "custom_blob_5_166060",
                title = "The Power of Goodbye",
                artist = "Madonna",
                uriString = "/storage/emulated/0/BosSing/songs.blob",
                mediaType = SongMediaType.CUSTOM_BLOB,
                songNumber = 5,
                blobOffset = 166060L,
                blobLength = 50988,
                isFavorite = true
            )
        )

        // 1. Search by Number "5"
        val query5 = "5"
        val found5 = songs.filter {
            it.title.contains(query5, ignoreCase = true) ||
            it.artist.contains(query5, ignoreCase = true) ||
            (it.songNumber != null && it.songNumber.toString().contains(query5))
        }
        assertEquals(1, found5.size)
        assertEquals("The Power of Goodbye", found5[0].title)

        // 2. Search by Artist "Madonna"
        val queryMadonna = "madonna"
        val foundMadonna = songs.filter {
            it.artist.contains(queryMadonna, ignoreCase = true)
        }
        assertEquals(1, foundMadonna.size)
        assertEquals(5, foundMadonna[0].songNumber)

        // 3. Search by Title "Boom"
        val queryBoom = "boom"
        val foundBoom = songs.filter {
            it.title.contains(queryBoom, ignoreCase = true)
        }
        assertEquals(1, foundBoom.size)
        assertEquals(2, foundBoom[0].songNumber)

        // 4. Favorites filtering
        val favs = songs.filter { it.isFavorite }
        assertEquals(1, favs.size)
        assertEquals("The Power of Goodbye", favs[0].title)
    }

    @Test
    fun testRealLibraryIndexLoadIfPresent() {
        val outDir = System.getenv("BOSSING_DATA_CREATOR_OUT")?.takeIf { it.isNotBlank() } ?: return
        val indexFile = File(outDir, "songs.idx")
        val blobFile = File(outDir, "songs.blob")

        if (!indexFile.exists() || !blobFile.exists()) {
            println("Skipping real library test: files not at ${indexFile.absolutePath}")
            return
        }

        val entries = CustomBlobLibraryReader.parseIndex(indexFile).getOrThrow()
        assertEquals(47997, entries.size)

        val first = entries[0]
        val firstItem = first.toSongItem(blobFile.absolutePath)
        assertEquals(1, firstItem.songNumber)
        assertEquals("Trust in Me", firstItem.title)
        assertEquals("Francesca Beghe", firstItem.artist)
        assertEquals(SongMediaType.CUSTOM_BLOB, firstItem.mediaType)
        assertTrue(firstItem.isAvailable)

        val song5 = entries.find { it.songNumber == 5 }
        assertNotNull(song5)
        val song5Item = song5!!.toSongItem(blobFile.absolutePath)
        assertEquals(5, song5Item.songNumber)
        assertEquals("The Power of Goodbye", song5Item.title)
        assertEquals("Madonna", song5Item.artist)
    }

    @Test
    fun testNumericDialingLookupAndQueueReservation() {
        val testCatalog = listOf(
            SongItem(
                id = "custom_blob_1",
                title = "Trust in Me",
                artist = "Francesca Beghe",
                uriString = "/path/songs.blob",
                mediaType = SongMediaType.CUSTOM_BLOB,
                songNumber = 1,
                blobOffset = 0L,
                blobLength = 46363
            ),
            SongItem(
                id = "custom_blob_79049",
                title = "The Lazy Song",
                artist = "Bruno Mars",
                uriString = "/path/songs.blob",
                mediaType = SongMediaType.CUSTOM_BLOB,
                songNumber = 79049,
                blobOffset = 500000L,
                blobLength = 45000
            )
        )

        val map = testCatalog.filter { it.songNumber != null }.associateBy { it.songNumber!! }

        // Test Dial #79049
        val song79049 = map[79049]
        assertNotNull(song79049)
        assertEquals("The Lazy Song", song79049?.title)
        assertEquals("Bruno Mars", song79049?.artist)

        // Test Dial #999999 (non-existent)
        val nonExistent = map[999999]
        assertEquals(null, nonExistent)

        // Test Queue reservation and progression
        val queue = mutableListOf<SongItem>()
        queue.add(song79049!!)
        assertEquals(1, queue.size)

        // Next song played from queue
        val nextInQueue = queue.removeFirstOrNull()
        assertEquals("The Lazy Song", nextInQueue?.title)
        assertEquals(0, queue.size)
    }
}

