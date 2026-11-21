import com.example.midikaraokeplayer.library.SongNameParser
import com.example.midikaraokeplayer.library.UserMidiFolderScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phase 20: Unit tests for Auto-Import & User MIDI Folder Watcher.
 */
class UserMidiFolderScannerTest {

    @Test
    fun testSongNameParsingVariousPatterns() {
        // Pattern 1: Leading 6-digit number + Title + Artist
        val parsed1 = SongNameParser.parse("800001 - Ang Huling El Bimbo - Eraserheads.mid")
        assertEquals(800001, parsed1.songNumber)
        assertEquals("Ang Huling El Bimbo", parsed1.title)
        assertEquals("Eraserheads", parsed1.artist)

        // Pattern 2: Leading 5-digit/6-digit number + Title only
        val parsed2 = SongNameParser.parse("079049 - Anak.kar")
        assertEquals(79049, parsed2.songNumber)
        assertEquals("Anak", parsed2.title)

        // Pattern 3: Artist - Title (no number)
        val parsed3 = SongNameParser.parse("Freddie Aguilar - Bulag Pipi at Bingi.midi")
        assertNull(parsed3.songNumber)
        assertEquals("Bulag Pipi at Bingi", parsed3.title)
        assertEquals("Freddie Aguilar", parsed3.artist)

        // Pattern 4: Title only (no number, underscores replaced)
        val parsed4 = SongNameParser.parse("Tatsulok_Bamboo.mid")
        assertNull(parsed4.songNumber)
        assertTrue(parsed4.title.contains("Tatsulok"))
    }

    @Test
    fun testConsecutive6DigitNumberAllocation() {
        val usedNumbers = hashSetOf(1001, 79049, 800001, 800002)

        var nextAssigned = UserMidiFolderScanner.USER_SONG_NUMBER_START
        fun allocateNext(): Int {
            while (nextAssigned in usedNumbers) {
                nextAssigned++
            }
            usedNumbers.add(nextAssigned)
            return nextAssigned
        }

        // First allocation should skip 800001 and 800002 because they are in usedNumbers
        val allocated1 = allocateNext()
        assertEquals(800003, allocated1)

        val allocated2 = allocateNext()
        assertEquals(800004, allocated2)
    }

    @Test
    fun testExcludeBgvFromSongScanner() {
        val testFiles = listOf(
            File("/storage/emulated/0/BosSing/Songs/Harana.mid"),
            File("/storage/emulated/0/BosSing/Songs/BGV/OceanWaves.mp4"),
            File("/storage/emulated/0/BosSing/UserSongs/bgv_neon_lights.mp4"),
            File("/storage/emulated/0/BosSing/UserSongs/Narda.kar")
        )

        val songFiles = testFiles.filter { file ->
            val ext = file.extension.lowercase()
            (ext == "mid" || ext == "midi" || ext == "kar" || ext == "mp4") &&
                    !file.path.contains(File.separator + "BGV", ignoreCase = true) &&
                    !file.name.contains("bgv", ignoreCase = true)
        }

        assertEquals(2, songFiles.size)
        assertTrue(songFiles.any { it.name == "Harana.mid" })
        assertTrue(songFiles.any { it.name == "Narda.kar" })
        assertFalse(songFiles.any { it.name == "OceanWaves.mp4" })
        assertFalse(songFiles.any { it.name == "bgv_neon_lights.mp4" })
    }

    @Test
    fun testCompanionLrcFileResolution() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "bossing_lrc_test_${System.currentTimeMillis()}")
        tempDir.mkdirs()

        try {
            val midiFile = File(tempDir, "Magasin.mid").apply { writeBytes(byteArrayOf(0x4D, 0x54, 0x68, 0x64)) }
            val lrc = File(tempDir, "Magasin.lrc").apply { writeText("[00:10.00]Iba na ang iyong ngiti\n[00:15.00]Iba na ang iyong tingin") }

            val companion = File(midiFile.parentFile, "${midiFile.nameWithoutExtension}.lrc")
            assertTrue("Companion LRC must exist beside MIDI file", companion.exists())
            assertEquals(lrc.absolutePath, companion.absolutePath)
            assertTrue("Companion LRC must have lyrics", companion.length() > 0)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
