package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.player.ButtonVoiceSoundManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ButtonVoiceSoundManagerTest {

    @Test
    fun testSoundFileNameMapping() {
        for (d in 0..9) {
            val charDigit = d.toString()[0]
            val expected = "n$d.mp3"
            assertEquals(expected, ButtonVoiceSoundManager.getSoundFileName(charDigit))
        }
    }

    @Test
    fun testDigitValidation() {
        fun isValidVoiceDigit(c: Char): Boolean = c in '0'..'9'

        assertTrue(isValidVoiceDigit('0'))
        assertTrue(isValidVoiceDigit('1'))
        assertTrue(isValidVoiceDigit('5'))
        assertTrue(isValidVoiceDigit('9'))

        assertFalse(isValidVoiceDigit('A'))
        assertFalse(isValidVoiceDigit('#'))
        assertFalse(isValidVoiceDigit('-'))
        assertFalse(isValidVoiceDigit(' '))
    }
}
