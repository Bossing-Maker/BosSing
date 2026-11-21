package com.example.midikaraokeplayer.util

import org.junit.Assert.*
import org.junit.Test

class SongKeyHintResolverTest {

    @Test
    fun testFemaleArtistKeyHint() {
        val result = SongKeyHintResolver.resolveKeyHint("Whitney Houston", "I Will Always Love You")
        assertTrue(result.isFemaleOriginal)
        assertEquals(-3, result.maleKeyHint)
        assertEquals(0, result.femaleKeyHint)
        assertEquals("👨 Male: Key -3", result.maleHintText)
    }

    @Test
    fun testMaleArtistKeyHint() {
        val result = SongKeyHintResolver.resolveKeyHint("Air Supply", "Making Love Out of Nothing")
        assertFalse(result.isFemaleOriginal)
        assertEquals(0, result.maleKeyHint)
        assertEquals(3, result.femaleKeyHint)
        assertEquals("👩 Female: Key +3", result.femaleHintText)
    }
}
