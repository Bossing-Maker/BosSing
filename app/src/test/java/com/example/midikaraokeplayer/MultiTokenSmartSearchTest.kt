package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.library.SongLibraryManager
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Unit tests verifying Multi-Token Smart Search Engine ("Artist + Song" out-of-order matching).
 */
class MultiTokenSmartSearchTest {

    @Test
    fun testTokenizeQuery() {
        val tokens1 = SongLibraryManager.tokenizeQuery("sinatra my way")
        assertEquals(listOf("sinatra", "my", "way"), tokens1)

        val tokens2 = SongLibraryManager.tokenizeQuery("queen - bohemian / rhapsody")
        assertEquals(listOf("queen", "bohemian", "rhapsody"), tokens2)

        val tokens3 = SongLibraryManager.tokenizeQuery("   aegis    luha   ")
        assertEquals(listOf("aegis", "luha"), tokens3)

        val tokens4 = SongLibraryManager.tokenizeQuery("")
        assertTrue(tokens4.isEmpty())

        val tokens5 = SongLibraryManager.tokenizeQuery("   ")
        assertTrue(tokens5.isEmpty())
    }

    @Test
    fun testCleanToken() {
        assertEquals("dont", SongLibraryManager.cleanToken("don't"))
        assertEquals("dont", SongLibraryManager.cleanToken("don’t"))
        assertEquals("its", SongLibraryManager.cleanToken("it's"))
        assertEquals("queen", SongLibraryManager.cleanToken("\"queen\""))
        assertEquals("sinatra", SongLibraryManager.cleanToken("sinatra"))
    }

    @Test
    fun testSearchIndexEntryCleanFields() {
        val song1 = SongItem(
            id = "1",
            title = "Don't Stop Believin'",
            artist = "Journey",
            uriString = "content://test/1",
            mediaType = SongMediaType.MIDI,
            songNumber = 101
        )
        val entry1 = SongLibraryManager.SearchIndexEntry(
            song = song1,
            titleLower = song1.title.lowercase(Locale.ROOT),
            artistLower = song1.artist.lowercase(Locale.ROOT),
            numberStr = song1.songNumber?.toString()
        )
        assertEquals("dont stop believin", entry1.titleClean)
        assertEquals("journey", entry1.artistClean)

        val song2 = SongItem(
            id = "2",
            title = "My Way",
            artist = "Frank Sinatra",
            uriString = "content://test/2",
            mediaType = SongMediaType.MIDI,
            songNumber = 102
        )
        val entry2 = SongLibraryManager.SearchIndexEntry(
            song = song2,
            titleLower = song2.title.lowercase(Locale.ROOT),
            artistLower = song2.artist.lowercase(Locale.ROOT),
            numberStr = song2.songNumber?.toString()
        )
        assertEquals("my way", entry2.titleClean)
        assertEquals("frank sinatra", entry2.artistClean)
    }

    @Test
    fun testMultiTokenMatchingAcrossArtistAndTitle() {
        val songs = listOf(
            SongItem(id = "1", title = "My Way", artist = "Frank Sinatra", uriString = "test", mediaType = SongMediaType.MIDI, songNumber = 100),
            SongItem(id = "2", title = "Bohemian Rhapsody", artist = "Queen", uriString = "test", mediaType = SongMediaType.MIDI, songNumber = 200),
            SongItem(id = "3", title = "All Out of Love", artist = "Air Supply", uriString = "test", mediaType = SongMediaType.MIDI, songNumber = 300),
            SongItem(id = "4", title = "Don't Stop Believin'", artist = "Journey", uriString = "test", mediaType = SongMediaType.MIDI, songNumber = 400),
            SongItem(id = "5", title = "214", artist = "Rivermaya", uriString = "test", mediaType = SongMediaType.MIDI, songNumber = 500)
        )

        val indexEntries = songs.map { s ->
            val tLower = s.title.lowercase(Locale.ROOT)
            val aLower = s.artist.lowercase(Locale.ROOT)
            SongLibraryManager.SearchIndexEntry(
                song = s,
                titleLower = tLower,
                artistLower = aLower,
                numberStr = s.songNumber?.toString(),
                titleClean = SongLibraryManager.cleanToken(tLower),
                artistClean = SongLibraryManager.cleanToken(aLower)
            )
        }

        fun searchInIndex(query: String): List<SongItem> {
            val q = query.trim().lowercase(Locale.ROOT)
            val qClean = SongLibraryManager.cleanToken(q)
            val tokens = SongLibraryManager.tokenizeQuery(q)
            val cleanTokens = tokens.map { SongLibraryManager.cleanToken(it) }
            val isMulti = tokens.size > 1

            val direct = mutableListOf<SongItem>()
            val cross = mutableListOf<SongItem>()
            val seen = mutableSetOf<String>()

            for (entry in indexEntries) {
                val song = entry.song
                val isDirect = entry.titleLower.contains(q) || entry.titleClean.contains(qClean) ||
                        entry.artistLower.contains(q) || entry.artistClean.contains(qClean) ||
                        (entry.numberStr != null && entry.numberStr.contains(q))

                if (isDirect) {
                    if (seen.add(song.id)) direct.add(song)
                } else if (isMulti) {
                    var matchAll = true
                    for (i in tokens.indices) {
                        val t = tokens[i]
                        val ct = cleanTokens[i]
                        val inT = entry.titleLower.contains(t) || entry.titleClean.contains(ct)
                        val inA = entry.artistLower.contains(t) || entry.artistClean.contains(ct)
                        val inN = entry.numberStr != null && entry.numberStr.contains(t)
                        if (!inT && !inA && !inN) {
                            matchAll = false
                            break
                        }
                    }
                    if (matchAll && seen.add(song.id)) {
                        cross.add(song)
                    }
                }
            }
            return direct + cross
        }

        // 1. "Artist + Song" out of order
        val res1 = searchInIndex("sinatra my way")
        assertEquals(1, res1.size)
        assertEquals("My Way", res1[0].title)

        val res2 = searchInIndex("my way sinatra")
        assertEquals(1, res2.size)
        assertEquals("My Way", res2[0].title)

        // 2. Partial tokens across artist & title
        val res3 = searchInIndex("queen bohem")
        assertEquals(1, res3.size)
        assertEquals("Bohemian Rhapsody", res3[0].title)

        // 3. Typo/apostrophe resilience: "dont stop" matches "Don't Stop Believin'"
        val res4 = searchInIndex("dont stop")
        assertEquals(1, res4.size)
        assertEquals("Don't Stop Believin'", res4[0].title)

        // 4. Out of order words in title
        val res5 = searchInIndex("love out")
        assertEquals(1, res5.size)
        assertEquals("All Out of Love", res5[0].title)

        // 5. Song title number + artist
        val res6 = searchInIndex("214 rivermaya")
        assertEquals(1, res6.size)
        assertEquals("214", res6[0].title)

        // 6. Non-matching query returns empty
        val res7 = searchInIndex("queen metallica")
        assertTrue(res7.isEmpty())
    }
}
