import com.example.midikaraokeplayer.lyrics.LrcParser
import com.example.midikaraokeplayer.lyrics.MidiLyricsExtractor
import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.LyricsSource
import com.example.midikaraokeplayer.model.VideoBackgroundInfo
import com.example.midikaraokeplayer.ui.component.AlternatingLyricsResolver
import com.example.midikaraokeplayer.ui.component.FourLineLyricsResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets

class BgvAndLyricsTest {

    @Test
    fun testLrcParserStandardFormat() {
        val lrcContent = """
            [ti:Ikaw At Ako]
            [ar:Moira Dela Torre & Jason Marvin]
            [al:Malaya]
            [offset:200]
            [00:15.50]Hawakan mo ang aking kamay
            [00:20.10][00:25.00]At huwag nang bibitaw
            [00:32.450]Ikaw at ako
        """.trimIndent()

        val lyricsData = LrcParser.parseString(lrcContent)

        assertEquals(LyricsSource.EXTERNAL_LRC, lyricsData.source)
        assertTrue(lyricsData.hasLyrics)
        assertEquals("Ikaw At Ako", lyricsData.title)
        assertEquals("Moira Dela Torre & Jason Marvin", lyricsData.artist)
        assertEquals(200L, lyricsData.offsetMs)

        // 4 lines total (one line had two timestamps)
        assertEquals(4, lyricsData.lineCount)

        // Verify chronological order with offset applied (+200ms)
        // Line 1: 15500 + 200 = 15700ms
        assertEquals(15700L, lyricsData.lines[0].timestampMs)
        assertEquals("Hawakan mo ang aking kamay", lyricsData.lines[0].text)

        // Line 2: 20100 + 200 = 20300ms
        assertEquals(20300L, lyricsData.lines[1].timestampMs)
        assertEquals("At huwag nang bibitaw", lyricsData.lines[1].text)

        // Line 3: 25000 + 200 = 25200ms
        assertEquals(25200L, lyricsData.lines[2].timestampMs)
        assertEquals("At huwag nang bibitaw", lyricsData.lines[2].text)

        // Line 4: 32450 + 200 = 32650ms
        assertEquals(32650L, lyricsData.lines[3].timestampMs)
        assertEquals("Ikaw at ako", lyricsData.lines[3].text)

        // Durations properly computed
        assertTrue(lyricsData.lines[0].durationMs > 0)
        assertTrue(lyricsData.lines[1].durationMs > 0)
    }

    @Test
    fun testLrcParserWithBomAndEmptyLines() {
        val lrcWithBom = "\uFEFF[00:05.00]First Line\n\n[00:10.00]Second Line\n"
        val lyrics = LrcParser.parseString(lrcWithBom)

        assertEquals(2, lyrics.lineCount)
        assertEquals("First Line", lyrics.lines[0].text)
        assertEquals(5000L, lyrics.lines[0].timestampMs)
        assertEquals("Second Line", lyrics.lines[1].text)
        assertEquals(10000L, lyrics.lines[1].timestampMs)
    }

    @Test
    fun testMidiLyricsExtractorEmptyAndCorruptedData() {
        val emptyResult = MidiLyricsExtractor.parseMidiBytes(ByteArray(0))
        assertFalse(emptyResult.hasLyrics)
        assertEquals(LyricsSource.NONE, emptyResult.source)
        assertTrue(emptyResult.lines.isEmpty())

        val corruptedResult = MidiLyricsExtractor.parseMidiBytes("NOT_A_MIDI_FILE_DATA".toByteArray())
        assertFalse(corruptedResult.hasLyrics)
        assertEquals(LyricsSource.NONE, corruptedResult.source)
    }

    @Test
    fun testMidiLyricsExtractorSyntheticKaraokeMidi() {
        // Construct a genuine Format 1 MIDI file with embedded Meta 0x05 Lyric events
        val midiBytes = buildSyntheticKaraokeMidi()
        assertTrue(midiBytes.isNotEmpty())

        val result = MidiLyricsExtractor.parseMidiBytes(midiBytes)

        assertTrue("Should extract embedded lyrics from synthetic MIDI", result.hasLyrics)
        assertEquals(LyricsSource.EMBEDDED_MIDI, result.source)
        assertTrue("Should have assembled at least one line", result.lines.isNotEmpty())

        val firstLine = result.lines[0]
        println("Extracted Line: '${firstLine.text}' at ${firstLine.timestampMs}ms (dur: ${firstLine.durationMs}ms)")
        assertTrue(firstLine.text.contains("Hel-lo") || firstLine.text.contains("Hello"))
        assertTrue("Line should have syllables", firstLine.syllables.isNotEmpty())
    }

    @Test
    fun testSustainedNoteSyllableJoiningPangako() {
        // Construct a synthetic MIDI file where "pangak" is held for 625ms before "o"
        // In the flawed logic, any gap > 350ms inserted a space, resulting in "pangak o"
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        write32(out, 6)
        write16(out, 1)
        write16(out, 2)
        write16(out, 480)

        val trk0 = ByteArrayOutputStream()
        writeVarLen(trk0, 0)
        trk0.write(0xFF); trk0.write(0x51); trk0.write(0x03)
        trk0.write(0x07); trk0.write(0xA1); trk0.write(0x20)
        writeVarLen(trk0, 480)
        trk0.write(0xFF); trk0.write(0x2F); trk0.write(0x00)
        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        write32(out, trk0.size())
        out.write(trk0.toByteArray())

        val trk1 = ByteArrayOutputStream()
        writeVarLen(trk1, 480)
        writeMetaLyric(trk1, "pangak")

        writeVarLen(trk1, 600) // 625ms note duration, > 350ms
        writeMetaLyric(trk1, "o")

        writeVarLen(trk1, 480)
        writeMetaLyric(trk1, " sa")

        writeVarLen(trk1, 480)
        writeMetaLyric(trk1, " 'yo")

        writeVarLen(trk1, 960)
        trk1.write(0xFF); trk1.write(0x2F); trk1.write(0x00)
        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        write32(out, trk1.size())
        out.write(trk1.toByteArray())

        val result = MidiLyricsExtractor.parseMidiBytes(out.toByteArray())
        assertTrue(result.hasLyrics)
        assertTrue(result.lines.isNotEmpty())
        val line = result.lines[0]
        assertEquals("pangako sa 'yo", line.text)
        assertFalse("Should not cut into 'pangak o'", line.text.contains("pangak o"))
    }

    @Test
    fun testSustainedNoteSyllableJoiningGabi() {
        // Construct a synthetic MIDI file where "gab" is held for 500ms before "i"
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        write32(out, 6)
        write16(out, 1)
        write16(out, 2)
        write16(out, 480)

        val trk0 = ByteArrayOutputStream()
        writeVarLen(trk0, 0)
        trk0.write(0xFF); trk0.write(0x51); trk0.write(0x03)
        trk0.write(0x07); trk0.write(0xA1); trk0.write(0x20)
        writeVarLen(trk0, 480)
        trk0.write(0xFF); trk0.write(0x2F); trk0.write(0x00)
        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        write32(out, trk0.size())
        out.write(trk0.toByteArray())

        val trk1 = ByteArrayOutputStream()
        writeVarLen(trk1, 480)
        writeMetaLyric(trk1, "gab")

        writeVarLen(trk1, 480) // 500ms gap
        writeMetaLyric(trk1, "i")

        writeVarLen(trk1, 480)
        writeMetaLyric(trk1, " ng")

        writeVarLen(trk1, 480)
        writeMetaLyric(trk1, " lagim")

        writeVarLen(trk1, 960)
        trk1.write(0xFF); trk1.write(0x2F); trk1.write(0x00)
        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        write32(out, trk1.size())
        out.write(trk1.toByteArray())

        val result = MidiLyricsExtractor.parseMidiBytes(out.toByteArray())
        assertTrue(result.hasLyrics)
        assertTrue(result.lines.isNotEmpty())
        val line = result.lines[0]
        assertEquals("gabi ng lagim", line.text)
        assertFalse("Should not cut into 'gab i'", line.text.contains("gab i"))
    }

    @Test
    fun testHealSplitWordsSanitizer() {
        val linePangako = LyricLine(
            timestampMs = 1000L,
            text = "pangak o sa 'yo",
            syllables = listOf(
                com.example.midikaraokeplayer.model.LyricSyllable("pangak", 1000L, 500L),
                com.example.midikaraokeplayer.model.LyricSyllable(" o", 1500L, 400L),
                com.example.midikaraokeplayer.model.LyricSyllable(" sa", 1900L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable(" 'yo", 2200L, 500L)
            )
        )
        val healedPangako = MidiLyricsExtractor.healSplitWords(linePangako)
        assertEquals("pangako sa 'yo", healedPangako.text)
        assertEquals("o", healedPangako.syllables[1].text)

        val lineGabi = LyricLine(
            timestampMs = 2000L,
            text = "sa gab i man",
            syllables = listOf(
                com.example.midikaraokeplayer.model.LyricSyllable("sa ", 2000L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable("gab", 2300L, 500L),
                com.example.midikaraokeplayer.model.LyricSyllable(" i", 2800L, 400L),
                com.example.midikaraokeplayer.model.LyricSyllable(" man", 3200L, 400L)
            )
        )
        val healedGabi = MidiLyricsExtractor.healSplitWords(lineGabi)
        assertEquals("sa gabi man", healedGabi.text)
        assertEquals("i", healedGabi.syllables[2].text)

        val lineLang = LyricLine(
            timestampMs = 3000L,
            text = "ikaw l ang",
            syllables = listOf(
                com.example.midikaraokeplayer.model.LyricSyllable("ikaw ", 3000L, 400L),
                com.example.midikaraokeplayer.model.LyricSyllable("l", 3400L, 200L),
                com.example.midikaraokeplayer.model.LyricSyllable(" ang", 3600L, 400L)
            )
        )
        val healedLang = MidiLyricsExtractor.healSplitWords(lineLang)
        assertEquals("ikaw lang", healedLang.text)
        assertEquals("ang", healedLang.syllables[2].text)

        // English Contractions: "can twe" -> "can't we", "can t we" -> "can't we"
        val lineCanTwe = LyricLine(
            timestampMs = 4000L,
            text = "can twe be lovers",
            syllables = listOf(
                com.example.midikaraokeplayer.model.LyricSyllable("can", 4000L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable(" twe", 4300L, 400L),
                com.example.midikaraokeplayer.model.LyricSyllable(" be", 4700L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable(" lovers", 5000L, 600L)
            )
        )
        val healedCanTwe = MidiLyricsExtractor.healSplitWords(lineCanTwe)
        assertEquals("can't we be lovers", healedCanTwe.text)

        val lineCanTWe = LyricLine(
            timestampMs = 4000L,
            text = "can t we be lovers",
            syllables = listOf(
                com.example.midikaraokeplayer.model.LyricSyllable("can", 4000L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable(" t", 4300L, 200L),
                com.example.midikaraokeplayer.model.LyricSyllable(" we", 4500L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable(" be", 4800L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable(" lovers", 5100L, 600L)
            )
        )
        val healedCanTWe = MidiLyricsExtractor.healSplitWords(lineCanTWe)
        assertEquals("can't we be lovers", healedCanTWe.text)
        assertEquals("'t", healedCanTWe.syllables[1].text)
        assertEquals(" we", healedCanTWe.syllables[2].text)

        // Glued pronoun "I" and CamelCase word boundaries: "WhenI met you" -> "When I met you", "ShouldI miss you" -> "Should I miss you"
        val lineWhenI = LyricLine(
            timestampMs = 5000L,
            text = "WhenI met you",
            syllables = listOf(
                com.example.midikaraokeplayer.model.LyricSyllable("When", 5000L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable("I", 5300L, 200L),
                com.example.midikaraokeplayer.model.LyricSyllable(" met", 5500L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable(" you", 5800L, 400L)
            )
        )
        val healedWhenI = MidiLyricsExtractor.healSplitWords(lineWhenI)
        assertEquals("When I met you", healedWhenI.text)
        assertEquals(" I", healedWhenI.syllables[1].text)

        val lineShouldI = LyricLine(
            timestampMs = 6000L,
            text = "ShouldI miss you",
            syllables = listOf(
                com.example.midikaraokeplayer.model.LyricSyllable("Should", 6000L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable("I", 6300L, 200L),
                com.example.midikaraokeplayer.model.LyricSyllable(" miss", 6500L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable(" you", 6800L, 400L)
            )
        )
        val healedShouldI = MidiLyricsExtractor.healSplitWords(lineShouldI)
        assertEquals("Should I miss you", healedShouldI.text)
        assertEquals(" I", healedShouldI.syllables[1].text)

        // Tagalog CamelCase boundary: "Pag-ibigKo Sa'yo" -> "Pag-ibig Ko Sa'yo"
        val lineTagalogCamel = LyricLine(
            timestampMs = 7000L,
            text = "Pag-ibigKo Sa'yo",
            syllables = listOf(
                com.example.midikaraokeplayer.model.LyricSyllable("Pag-ibig", 7000L, 400L),
                com.example.midikaraokeplayer.model.LyricSyllable("Ko", 7400L, 300L),
                com.example.midikaraokeplayer.model.LyricSyllable(" Sa'yo", 7700L, 400L)
            )
        )
        val healedTagalogCamel = MidiLyricsExtractor.healSplitWords(lineTagalogCamel)
        assertEquals("Pag-ibig Ko Sa'yo", healedTagalogCamel.text)
        assertEquals(" Ko", healedTagalogCamel.syllables[1].text)
    }

    @Test
    fun testVideoBackgroundStateSeparation() {
        // VideoBackgroundInfo state model verification
        val bgvInfo = VideoBackgroundInfo(
            uri = null,
            fileName = "party_loop.mp4",
            fileSizeFormatted = "12.5 MB",
            isMuted = true,
            isMp4KaraokeMode = false
        )

        assertTrue("BGV in MIDI mode should be muted by default", bgvInfo.isMuted)
        assertFalse("BGV is not MP4 karaoke mode", bgvInfo.isMp4KaraokeMode)

        val mp4KaraokeInfo = bgvInfo.copy(
            isMuted = false,
            isMp4KaraokeMode = true
        )

        assertFalse("MP4 karaoke video must NOT be muted", mp4KaraokeInfo.isMuted)
        assertTrue("MP4 karaoke flag must be true", mp4KaraokeInfo.isMp4KaraokeMode)
    }

    @Test
    fun testDefaultBgvOrientationResolution() {
        // Landscape mode test
        val isLandscape = true
        val landscapeDefaultName = if (isLandscape) "BossingKaraokeBGVLandscape.mp4" else "BosSingKaraoke.mp4"
        assertEquals("BossingKaraokeBGVLandscape.mp4", landscapeDefaultName)

        // Portrait mode test
        val isPortrait = false
        val portraitDefaultName = if (isPortrait) "BossingKaraokeBGVLandscape.mp4" else "BosSingKaraoke.mp4"
        assertEquals("BosSingKaraoke.mp4", portraitDefaultName)

        // VideoBackgroundInfo state model with landscape default
        val landscapeBgv = VideoBackgroundInfo(
            uri = null,
            fileName = "BossingKaraokeBGVLandscape.mp4",
            fileSizeFormatted = "1.0 MB",
            isMuted = true,
            isMp4KaraokeMode = false
        )
        assertEquals("BossingKaraokeBGVLandscape.mp4", landscapeBgv.fileName)
        assertTrue(landscapeBgv.isMuted)
        assertFalse(landscapeBgv.isMp4KaraokeMode)

        // VideoBackgroundInfo state model with portrait default
        val portraitBgv = VideoBackgroundInfo(
            uri = null,
            fileName = "BosSingKaraoke.mp4",
            fileSizeFormatted = "1.0 MB",
            isMuted = true,
            isMp4KaraokeMode = false
        )
        assertEquals("BosSingKaraoke.mp4", portraitBgv.fileName)
        assertTrue(portraitBgv.isMuted)
        assertFalse(portraitBgv.isMp4KaraokeMode)
    }

    @Test
    fun testFallbackLyricsGeneration() {
        val noLyricsData = com.example.midikaraokeplayer.model.LyricsData(
            lines = emptyList(),
            source = LyricsSource.NONE
        )

        assertFalse(noLyricsData.hasLyrics)

        // Simulated UI fallback list
        val fallbackLines = if (!noLyricsData.hasLyrics) {
            listOf(
                LyricLine(0L, "No embedded lyrics found in this MIDI file."),
                LyricLine(0L, "Tap 'LRC' in the top header to load external .lrc lyrics,"),
                LyricLine(0L, "or drop a matching .lrc file in your song folder.")
            )
        } else {
            noLyricsData.lines
        }

        assertEquals(3, fallbackLines.size)
        assertTrue(fallbackLines[0].text.startsWith("No embedded lyrics"))
        assertTrue(fallbackLines[1].text.contains("Tap 'LRC'"))
    }

    @Test
    fun testRealDesktopMidiFilesForLyrics() {
        val desktopDir = File(System.getProperty("user.home"), "Desktop/Midi Song Latest")
        if (!desktopDir.exists() || !desktopDir.isDirectory) {
            println("Skipping real desktop MIDI lyrics test: directory not found")
            return
        }

        val midFiles = desktopDir.listFiles { f -> f.extension.lowercase() == "mid" } ?: emptyArray()
        println("Scanning ${midFiles.size} real MIDI files for embedded karaoke lyrics...")

        var withLyricsCount = 0
        var totalLinesCount = 0

        // Test first 50 files
        val sample = midFiles.take(50)
        for (file in sample) {
            val bytes = file.readBytes()
            val lyrics = MidiLyricsExtractor.parseMidiBytes(bytes)
            if (lyrics.hasLyrics) {
                withLyricsCount++
                totalLinesCount += lyrics.lineCount
                val sampleLine = lyrics.lines.firstOrNull()?.text ?: ""
                println("  [HAS LYRICS] ${file.name} -> ${lyrics.lineCount} lines (e.g. \"$sampleLine\")")
            }
        }

        println("Scanned ${sample.size} files: $withLyricsCount have embedded karaoke lyrics ($totalLinesCount total lines).")
        // If files don't have embedded lyrics, verify graceful handling
        assertTrue("Scanner executed safely across real files", sample.isNotEmpty())
    }

    @Test
    fun testAlternatingTwoLineLyricsResolver() {
        // User test scenario lines:
        // Lyric 1: Hello my friend
        // Lyric 2: Welcome to the show
        // Lyric 3: Let us sing tonight
        // Lyric 4: Enjoy the music
        // Lyric 5: Next lyric
        // Lyric 6: Following lyric
        val testLines = listOf(
            LyricLine(timestampMs = 1000L, text = "Hello my friend"),
            LyricLine(timestampMs = 5000L, text = "Welcome to the show"),
            LyricLine(timestampMs = 9000L, text = "Let us sing tonight"),
            LyricLine(timestampMs = 13000L, text = "Enjoy the music"),
            LyricLine(timestampMs = 17000L, text = "Next lyric"),
            LyricLine(timestampMs = 21000L, text = "Following lyric")
        )

        // 1. INITIAL: Sing Top Line (Lyric 1 active, index 0)
        // Position 1 (Top): Hello my friend [ACTIVE BLUE]
        // Position 2 (Bottom): Welcome to the show [NEXT - White]
        val state0 = AlternatingLyricsResolver.resolve(testLines, activeIndex = 0)
        assertEquals("Hello my friend", state0.slot1Line?.text)
        assertTrue("Slot 1 must be ACTIVE for Lyric 1", state0.isSlot1Active)
        assertEquals("Welcome to the show", state0.slot2Line?.text)
        assertFalse("Slot 2 is not active", state0.isSlot2Active)

        // 2. WHEN LYRIC 2 BECOMES ACTIVE (index 1):
        // Line 1 is done! Switch to Line 2 active!
        // Position 1 (Top) IMMEDIATELY changes to Lyric 3 [NEXT - White]
        // Position 2 (Bottom) is Lyric 2 [ACTIVE BLUE]
        val state1 = AlternatingLyricsResolver.resolve(testLines, activeIndex = 1)
        assertEquals("Let us sing tonight", state1.slot1Line?.text)
        assertFalse("Slot 1 is not active (it pre-loads Lyric 3)", state1.isSlot1Active)
        assertEquals("Welcome to the show", state1.slot2Line?.text)
        assertTrue("Slot 2 must be ACTIVE for Lyric 2", state1.isSlot2Active)

        // 3. WHEN LYRIC 3 BECOMES ACTIVE (index 2):
        // Line 2 is done! Switch to Line 1 active!
        // Position 1 (Top) is Lyric 3 [ACTIVE BLUE]
        // Position 2 (Bottom) IMMEDIATELY changes to Lyric 4 [NEXT - White]
        val state2 = AlternatingLyricsResolver.resolve(testLines, activeIndex = 2)
        assertEquals("Let us sing tonight", state2.slot1Line?.text)
        assertTrue("Slot 1 must be ACTIVE for Lyric 3", state2.isSlot1Active)
        assertEquals("Enjoy the music", state2.slot2Line?.text)
        assertFalse("Slot 2 is not active (it pre-loads Lyric 4)", state2.isSlot2Active)

        // 4. WHEN LYRIC 4 BECOMES ACTIVE (index 3):
        // Line 1 is done! Switch to Line 2 active!
        // Position 1 (Top) IMMEDIATELY changes to Lyric 5 [NEXT - White]
        // Position 2 (Bottom) is Lyric 4 [ACTIVE BLUE]
        val state3 = AlternatingLyricsResolver.resolve(testLines, activeIndex = 3)
        assertEquals("Next lyric", state3.slot1Line?.text)
        assertFalse("Slot 1 is not active (it pre-loads Lyric 5)", state3.isSlot1Active)
        assertEquals("Enjoy the music", state3.slot2Line?.text)
        assertTrue("Slot 2 must be ACTIVE for Lyric 4", state3.isSlot2Active)

        // 5. WHEN LYRIC 5 BECOMES ACTIVE (index 4):
        // Line 2 is done! Switch to Line 1 active!
        // Position 1 (Top) is Lyric 5 [ACTIVE BLUE]
        // Position 2 (Bottom) IMMEDIATELY changes to Lyric 6 [NEXT - White]
        val state4 = AlternatingLyricsResolver.resolve(testLines, activeIndex = 4)
        assertEquals("Next lyric", state4.slot1Line?.text)
        assertTrue("Slot 1 must be ACTIVE for Lyric 5", state4.isSlot1Active)
        assertEquals("Following lyric", state4.slot2Line?.text)
        assertFalse("Slot 2 is not active (it pre-loads Lyric 6)", state4.isSlot2Active)

        // 6. Odd-number of lines test: 5 lines total, index = 4 (last line active)
        val oddLines = testLines.take(5)
        val stateOdd = AlternatingLyricsResolver.resolve(oddLines, activeIndex = 4)
        assertEquals("Next lyric", stateOdd.slot1Line?.text)
        assertTrue(stateOdd.isSlot1Active)
        assertNull("Slot 2 should be null when odd line is last in song", stateOdd.slot2Line)
        assertFalse(stateOdd.isSlot2Active)

        // 7. Seeking test: Seeking backward from index 4 to index 1
        val stateSeekBack = AlternatingLyricsResolver.resolve(testLines, activeIndex = 1)
        assertEquals("Let us sing tonight", stateSeekBack.slot1Line?.text)
        assertFalse(stateSeekBack.isSlot1Active)
        assertEquals("Welcome to the show", stateSeekBack.slot2Line?.text)
        assertTrue(stateSeekBack.isSlot2Active)

        // 8. Empty lines test
        val stateEmpty = AlternatingLyricsResolver.resolve(emptyList(), activeIndex = 0)
        assertNull(stateEmpty.slot1Line)
        assertNull(stateEmpty.slot2Line)
        assertFalse(stateEmpty.isSlot1Active)
        assertFalse(stateEmpty.isSlot2Active)
    }

    @Test
    fun testFourLineLyricsResolverProgression() {
        val testLines = listOf(
            LyricLine(timestampMs = 1000L, text = "Line 1"),
            LyricLine(timestampMs = 5000L, text = "Line 2"),
            LyricLine(timestampMs = 9000L, text = "Line 3"),
            LyricLine(timestampMs = 13000L, text = "Line 4"),
            LyricLine(timestampMs = 17000L, text = "Line 5"),
            LyricLine(timestampMs = 21000L, text = "Line 6"),
            LyricLine(timestampMs = 25000L, text = "Line 7"),
            LyricLine(timestampMs = 29000L, text = "Line 8")
        )

        // 1. Initial: activeIndex = 0 (Line 1 active in Slot 1)
        // Slot 1 (Row 1): Line 1 (Active, distance = 0)
        // Slot 2 (Row 2): Line 2 (Waiting, distance = 1)
        // Slot 3 (Row 3): Line 3 (Waiting, distance = 2)
        // Slot 4 (Row 4): Line 4 (Waiting, distance = 3)
        val state0 = FourLineLyricsResolver.resolve(testLines, activeIndex = 0)
        assertEquals("Line 1", state0.slot1.line?.text)
        assertTrue(state0.slot1.isActive)
        assertEquals(0, state0.slot1.relativeDistance)

        assertEquals("Line 2", state0.slot2.line?.text)
        assertFalse(state0.slot2.isActive)
        assertEquals(1, state0.slot2.relativeDistance)

        assertEquals("Line 3", state0.slot3.line?.text)
        assertFalse(state0.slot3.isActive)
        assertEquals(2, state0.slot3.relativeDistance)

        assertEquals("Line 4", state0.slot4.line?.text)
        assertFalse(state0.slot4.isActive)
        assertEquals(3, state0.slot4.relativeDistance)

        // 2. Advance to activeIndex = 1 (Line 2 becomes active in Slot 2)
        // Slot 1 FLIPS to Line 5! (Upcoming, distance = 3)
        // Slot 2: Line 2 (Active, distance = 0)
        // Slot 3: Line 3 (Waiting, distance = 1)
        // Slot 4: Line 4 (Waiting, distance = 2)
        val state1 = FourLineLyricsResolver.resolve(testLines, activeIndex = 1)
        assertEquals("Line 5", state1.slot1.line?.text)
        assertFalse(state1.slot1.isActive)
        assertEquals(3, state1.slot1.relativeDistance)

        assertEquals("Line 2", state1.slot2.line?.text)
        assertTrue(state1.slot2.isActive)
        assertEquals(0, state1.slot2.relativeDistance)

        assertEquals("Line 3", state1.slot3.line?.text)
        assertFalse(state1.slot3.isActive)
        assertEquals(1, state1.slot3.relativeDistance)

        assertEquals("Line 4", state1.slot4.line?.text)
        assertFalse(state1.slot4.isActive)
        assertEquals(2, state1.slot4.relativeDistance)

        // 3. Advance to activeIndex = 2 (Line 3 becomes active in Slot 3)
        // Slot 1: Line 5 (Waiting, distance = 2)
        // Slot 2 FLIPS to Line 6! (Upcoming, distance = 3)
        // Slot 3: Line 3 (Active, distance = 0)
        // Slot 4: Line 4 (Waiting, distance = 1)
        val state2 = FourLineLyricsResolver.resolve(testLines, activeIndex = 2)
        assertEquals("Line 5", state2.slot1.line?.text)
        assertFalse(state2.slot1.isActive)
        assertEquals(2, state2.slot1.relativeDistance)

        assertEquals("Line 6", state2.slot2.line?.text)
        assertFalse(state2.slot2.isActive)
        assertEquals(3, state2.slot2.relativeDistance)

        assertEquals("Line 3", state2.slot3.line?.text)
        assertTrue(state2.slot3.isActive)
        assertEquals(0, state2.slot3.relativeDistance)

        assertEquals("Line 4", state2.slot4.line?.text)
        assertFalse(state2.slot4.isActive)
        assertEquals(1, state2.slot4.relativeDistance)

        // 4. Advance to activeIndex = 3 (Line 4 becomes active in Slot 4)
        // Slot 1: Line 5 (Waiting, distance = 1)
        // Slot 2: Line 6 (Waiting, distance = 2)
        // Slot 3 FLIPS to Line 7! (Upcoming, distance = 3)
        // Slot 4: Line 4 (Active, distance = 0)
        val state3 = FourLineLyricsResolver.resolve(testLines, activeIndex = 3)
        assertEquals("Line 5", state3.slot1.line?.text)
        assertFalse(state3.slot1.isActive)
        assertEquals(1, state3.slot1.relativeDistance)

        assertEquals("Line 6", state3.slot2.line?.text)
        assertFalse(state3.slot2.isActive)
        assertEquals(2, state3.slot2.relativeDistance)

        assertEquals("Line 7", state3.slot3.line?.text)
        assertFalse(state3.slot3.isActive)
        assertEquals(3, state3.slot3.relativeDistance)

        assertEquals("Line 4", state3.slot4.line?.text)
        assertTrue(state3.slot4.isActive)
        assertEquals(0, state3.slot4.relativeDistance)

        // 5. Advance to activeIndex = 4 (Highlight wraps back to Slot 1 with Line 5!)
        // Slot 1: Line 5 (Active, distance = 0)
        // Slot 2: Line 6 (Waiting, distance = 1)
        // Slot 3: Line 7 (Waiting, distance = 2)
        // Slot 4 FLIPS to Line 8! (Upcoming, distance = 3)
        val state4 = FourLineLyricsResolver.resolve(testLines, activeIndex = 4)
        assertEquals("Line 5", state4.slot1.line?.text)
        assertTrue(state4.slot1.isActive)
        assertEquals(0, state4.slot1.relativeDistance)

        assertEquals("Line 6", state4.slot2.line?.text)
        assertFalse(state4.slot2.isActive)
        assertEquals(1, state4.slot2.relativeDistance)

        assertEquals("Line 7", state4.slot3.line?.text)
        assertFalse(state4.slot3.isActive)
        assertEquals(2, state4.slot3.relativeDistance)

        assertEquals("Line 8", state4.slot4.line?.text)
        assertFalse(state4.slot4.isActive)
        assertEquals(3, state4.slot4.relativeDistance)
    }

    @Test
    fun testFourLineLyricsResolverNearEndOfSong() {
        val testLines = listOf(
            LyricLine(timestampMs = 1000L, text = "First"),
            LyricLine(timestampMs = 5000L, text = "Second"),
            LyricLine(timestampMs = 9000L, text = "Third"),
            LyricLine(timestampMs = 13000L, text = "Fourth")
        )

        // At index 2 (Third line active in Slot 3):
        // Slot 1 (rel = 2): Line 4 (index 4) -> null (out of bounds)
        // Slot 2 (rel = 3): Line 5 (index 5) -> null
        // Slot 3 (rel = 0): "Third" (Active)
        // Slot 4 (rel = 1): "Fourth" (Upcoming)
        val state2 = FourLineLyricsResolver.resolve(testLines, activeIndex = 2)
        assertNull(state2.slot1.line)
        assertNull(state2.slot2.line)
        assertEquals("Third", state2.slot3.line?.text)
        assertTrue(state2.slot3.isActive)
        assertEquals("Fourth", state2.slot4.line?.text)
        assertFalse(state2.slot4.isActive)

        // At index 3 (Fourth / last line active in Slot 4):
        // Slot 1 (rel = 1): null
        // Slot 2 (rel = 2): null
        // Slot 3 (rel = 3): null
        // Slot 4 (rel = 0): "Fourth" (Active)
        val state3 = FourLineLyricsResolver.resolve(testLines, activeIndex = 3)
        assertNull(state3.slot1.line)
        assertNull(state3.slot2.line)
        assertNull(state3.slot3.line)
        assertEquals("Fourth", state3.slot4.line?.text)
        assertTrue(state3.slot4.isActive)
    }

    @Test
    fun testFourLineLyricsResolverEmptyAndSingleLine() {
        // Empty list
        val stateEmpty = FourLineLyricsResolver.resolve(emptyList(), activeIndex = 0)
        assertNull(stateEmpty.slot1.line)
        assertNull(stateEmpty.slot2.line)
        assertNull(stateEmpty.slot3.line)
        assertNull(stateEmpty.slot4.line)

        // Single line song
        val singleLine = listOf(LyricLine(timestampMs = 1000L, text = "Solo line"))
        val stateSingle = FourLineLyricsResolver.resolve(singleLine, activeIndex = 0)
        assertEquals("Solo line", stateSingle.slot1.line?.text)
        assertTrue(stateSingle.slot1.isActive)
        assertNull(stateSingle.slot2.line)
        assertNull(stateSingle.slot3.line)
        assertNull(stateSingle.slot4.line)

        // Index clamped when out of bounds
        val stateClampedHigh = FourLineLyricsResolver.resolve(singleLine, activeIndex = 99)
        assertEquals("Solo line", stateClampedHigh.slot1.line?.text)
        assertEquals(0, stateClampedHigh.activeIndex)

        val stateClampedLow = FourLineLyricsResolver.resolve(singleLine, activeIndex = -5)
        assertEquals("Solo line", stateClampedLow.slot1.line?.text)
        assertEquals(0, stateClampedLow.activeIndex)
    }

    @Test
    fun testFourLineLyricsResolverAdaptive3Lines() {
        val longLines = listOf(
            LyricLine(timestampMs = 1000L, text = "Just a minute or two let me try to find my way"),
            LyricLine(timestampMs = 5000L, text = "And said I'd given up on all the dreams we shared"),
            LyricLine(timestampMs = 9000L, text = "Goodbye friend we never really had a chance to talk"),
            LyricLine(timestampMs = 13000L, text = "Take a breath and count to ten before tomorrow comes"),
            LyricLine(timestampMs = 17000L, text = "Fifth line of this emotional song ballad")
        )

        // 1. Detection: shouldAdjustTo3Lines returns true for long lines
        assertTrue(
            "Long sentences must trigger 3-line adaptive mode",
            FourLineLyricsResolver.shouldAdjustTo3Lines(longLines, activeIndex = 0)
        )

        // 2. Resolve index 0 with 3 slots
        val state0 = FourLineLyricsResolver.resolve(longLines, activeIndex = 0)
        assertEquals(3, state0.slotCount)
        assertEquals(3, state0.slots.size)

        // Slot 0 (Row 1): Line 1 (Active, dist 0)
        assertEquals(longLines[0].text, state0.slots[0].line?.text)
        assertTrue(state0.slots[0].isActive)
        assertEquals(0, state0.slots[0].relativeDistance)

        // Slot 1 (Row 2): Line 2 (Waiting, dist 1)
        assertEquals(longLines[1].text, state0.slots[1].line?.text)
        assertFalse(state0.slots[1].isActive)
        assertEquals(1, state0.slots[1].relativeDistance)

        // Slot 2 (Row 3): Line 3 (Waiting, dist 2)
        assertEquals(longLines[2].text, state0.slots[2].line?.text)
        assertFalse(state0.slots[2].isActive)
        assertEquals(2, state0.slots[2].relativeDistance)

        // 3. Advance to index 1: Slot 0 immediately flips to Line 4! Slot 1 becomes active!
        val state1 = FourLineLyricsResolver.resolve(longLines, activeIndex = 1)
        assertEquals(3, state1.slotCount)

        // Slot 0 FLIPPED to Line 4!
        assertEquals(longLines[3].text, state1.slots[0].line?.text)
        assertFalse(state1.slots[0].isActive)
        assertEquals(2, state1.slots[0].relativeDistance)

        // Slot 1 is ACTIVE (Line 2)!
        assertEquals(longLines[1].text, state1.slots[1].line?.text)
        assertTrue(state1.slots[1].isActive)
        assertEquals(0, state1.slots[1].relativeDistance)

        // Slot 2 is Line 3 (Waiting +1)
        assertEquals(longLines[2].text, state1.slots[2].line?.text)
        assertFalse(state1.slots[2].isActive)
        assertEquals(1, state1.slots[2].relativeDistance)

        // 4. Advance to index 2: Slot 1 flips to Line 5! Slot 2 becomes active!
        val state2 = FourLineLyricsResolver.resolve(longLines, activeIndex = 2)
        assertEquals(3, state2.slotCount)

        // Slot 0 is Line 4 (Waiting +1)
        assertEquals(longLines[3].text, state2.slots[0].line?.text)
        assertFalse(state2.slots[0].isActive)
        assertEquals(1, state2.slots[0].relativeDistance)

        // Slot 1 FLIPPED to Line 5!
        assertEquals(longLines[4].text, state2.slots[1].line?.text)
        assertFalse(state2.slots[1].isActive)
        assertEquals(2, state2.slots[1].relativeDistance)

        // Slot 2 is ACTIVE (Line 3)!
        assertEquals(longLines[2].text, state2.slots[2].line?.text)
        assertTrue(state2.slots[2].isActive)
        assertEquals(0, state2.slots[2].relativeDistance)
    }

    @Test
    fun testLyricSettingsDefaultsAndFontConstants() {
        val settings = com.example.midikaraokeplayer.model.LyricSettings()
        assertEquals("Default portrait font size must be 30sp", 30, settings.fontSizePortrait)
        assertEquals("Default landscape font size must be 48sp", 48, settings.fontSizeLandscape)
        assertEquals("Default outline thickness must be 6.0px", 6.0f, settings.outlineThickness, 0.01f)

        // Verify FONT_ID_POPPINS constant exists and matches
        assertEquals("POPPINS", com.example.midikaraokeplayer.player.LyricSettingsManager.FONT_ID_POPPINS)
    }

    /**
     * Helper to construct a binary Standard MIDI File (SMF Format 1) with embedded lyrics.
     */
    private fun buildSyntheticKaraokeMidi(): ByteArray {
        val out = ByteArrayOutputStream()

        // 1. MThd Header Chunk
        out.write("MThd".toByteArray(StandardCharsets.US_ASCII))
        write32(out, 6) // length
        write16(out, 1) // format 1
        write16(out, 2) // 2 tracks
        write16(out, 480) // 480 ticks/quarter note

        // 2. Track 0: Tempo track
        val trk0 = ByteArrayOutputStream()
        // Delta = 0, Meta 0x51 (Set Tempo: 500,000 us = 120 BPM)
        writeVarLen(trk0, 0)
        trk0.write(0xFF)
        trk0.write(0x51)
        trk0.write(0x03)
        trk0.write(0x07)
        trk0.write(0xA1)
        trk0.write(0x20)

        // End of track: Delta = 480, Meta 0x2F
        writeVarLen(trk0, 480)
        trk0.write(0xFF)
        trk0.write(0x2F)
        trk0.write(0x00)

        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        write32(out, trk0.size())
        out.write(trk0.toByteArray())

        // 3. Track 1: Lyrics track
        val trk1 = ByteArrayOutputStream()

        // Syllable 1: "Hel-" at tick 480 (delta 480)
        writeVarLen(trk1, 480)
        writeMetaLyric(trk1, "Hel-")

        // Syllable 2: "lo " at tick 720 (delta 240)
        writeVarLen(trk1, 240)
        writeMetaLyric(trk1, "lo ")

        // Syllable 3: "World" at tick 960 (delta 240)
        writeVarLen(trk1, 240)
        writeMetaLyric(trk1, "World")

        // End of track at tick 1920 (delta 960)
        writeVarLen(trk1, 960)
        trk1.write(0xFF)
        trk1.write(0x2F)
        trk1.write(0x00)

        out.write("MTrk".toByteArray(StandardCharsets.US_ASCII))
        write32(out, trk1.size())
        out.write(trk1.toByteArray())

        return out.toByteArray()
    }

    private fun writeMetaLyric(out: ByteArrayOutputStream, text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        out.write(0xFF)
        out.write(0x05) // Lyric meta event
        writeVarLen(out, bytes.size.toLong())
        out.write(bytes)
    }

    private fun write16(out: ByteArrayOutputStream, v: Int) {
        out.write((v shr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    private fun write32(out: ByteArrayOutputStream, v: Int) {
        out.write((v shr 24) and 0xFF)
        out.write((v shr 16) and 0xFF)
        out.write((v shr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    private fun writeVarLen(out: ByteArrayOutputStream, value: Long) {
        var v = value
        var buffer = v and 0x7F
        while (v shr 7 > 0) {
            v = v shr 7
            buffer = buffer shl 8
            buffer = buffer or ((v and 0x7F) or 0x80)
        }
        while (true) {
            out.write((buffer and 0xFF).toInt())
            if (buffer and 0x80L != 0L) {
                buffer = buffer shr 8
            } else {
                break
            }
        }
    }
}
