package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.lyrics.LyricSentenceCaseFormatter
import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.LyricSyllable
import com.example.midikaraokeplayer.ui.component.AlternatingLyricsResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricSentenceCaseFormatterTest {

    @Test
    fun testRequiredSentenceCaseExamples() {
        assertEquals("I love you", LyricSentenceCaseFormatter.formatText("I LOVE YOU"))
        assertEquals("I love you", LyricSentenceCaseFormatter.formatText("i love you"))
        assertEquals("You are my everything", LyricSentenceCaseFormatter.formatText("YOU ARE MY EVERYTHING"))
        assertEquals("When I see you", LyricSentenceCaseFormatter.formatText("when i see you"))
    }

    @Test
    fun testUppercaseLowercaseAndMixedCaseNormalization() {
        // All-uppercase
        assertEquals("Hold me close tonight", LyricSentenceCaseFormatter.formatText("HOLD ME CLOSE TONIGHT"))
        assertEquals("Never gonna give you up", LyricSentenceCaseFormatter.formatText("NEVER GONNA GIVE YOU UP"))

        // All-lowercase
        assertEquals("Take my hand and lead the way", LyricSentenceCaseFormatter.formatText("take my hand and lead the way"))
        assertEquals("Hawakan mo ang aking kamay", LyricSentenceCaseFormatter.formatText("hawakan mo ang aking kamay"))

        // Title-case and random mixed-case (sponge-case) must not capitalize every word
        assertEquals("When I see you", LyricSentenceCaseFormatter.formatText("When I See You"))
        assertEquals("You are my everything", LyricSentenceCaseFormatter.formatText("You Are My Everything"))
        assertEquals("When I see you", LyricSentenceCaseFormatter.formatText("wHeN i SeE yOu"))
        assertEquals("I love you so much", LyricSentenceCaseFormatter.formatText("i LoVe YoU sO mUcH"))
    }

    @Test
    fun testMultipleSentencesAndPunctuationBoundaries() {
        assertEquals(
            "Wait! Don't go. I need you?",
            LyricSentenceCaseFormatter.formatText("WAIT! DON'T GO. I NEED YOU?")
        )
        assertEquals(
            "Hello... Is it me you're looking for?",
            LyricSentenceCaseFormatter.formatText("HELLO... IS IT ME YOU'RE LOOKING FOR?")
        )
        assertEquals(
            "Oh! I love you, my darling!",
            LyricSentenceCaseFormatter.formatText("oh! i love you, my darling!")
        )
        assertEquals(
            "\"I love you,\" she said. \"Do you love me?\"",
            LyricSentenceCaseFormatter.formatText("\"I LOVE YOU,\" SHE SAID. \"DO YOU LOVE ME?\"")
        )
        assertEquals(
            "(When I see you) I smile",
            LyricSentenceCaseFormatter.formatText("(WHEN I SEE YOU) I SMILE")
        )
    }

    @Test
    fun testEnglishAndFilipinoContractionsAndApostrophes() {
        // English contractions
        assertEquals("Don't stop believin'", LyricSentenceCaseFormatter.formatText("DON'T STOP BELIEVIN'"))
        assertEquals("Can't we be lovers", LyricSentenceCaseFormatter.formatText("can't we be lovers"))
        assertEquals("I'm yours and you're mine", LyricSentenceCaseFormatter.formatText("i'm yours and you're mine"))
        assertEquals("I'll be there, I've waited, I'd stay", LyricSentenceCaseFormatter.formatText("I'LL BE THERE, I'VE WAITED, I'D STAY"))

        // Filipino / Tagalog contractions and apostrophes
        assertEquals("Pangako sa 'yo", LyricSentenceCaseFormatter.formatText("PANGAKO SA 'YO"))
        assertEquals("Pangako sa 'yo", LyricSentenceCaseFormatter.formatText("pangako sa 'yo"))
        assertEquals("Sa'yo pa rin ang puso ko", LyricSentenceCaseFormatter.formatText("SA'YO PA RIN ANG PUSO KO"))
        assertEquals("'Di ko kayang tanggapin", LyricSentenceCaseFormatter.formatText("'DI KO KAYANG TANGGAPIN"))
        assertEquals("'Di ko kayang tanggapin", LyricSentenceCaseFormatter.formatText("'di ko kayang tanggapin"))
        assertEquals("Ba't 'di pa sabihin", LyricSentenceCaseFormatter.formatText("BA'T 'DI PA SABIHIN"))
        assertEquals("Kung i-ibigin mo", LyricSentenceCaseFormatter.formatText("KUNG I-IBIGIN MO"))
    }

    @Test
    fun testAcronymsMixedCaseNamesNumbersAndMetadata() {
        // Known acronyms
        assertEquals("Sing on TV with the DJ tonight", LyricSentenceCaseFormatter.formatText("SING ON TV WITH THE DJ TONIGHT"))
        assertEquals("Best OPM karaoke in the USA and UK", LyricSentenceCaseFormatter.formatText("best opm karaoke in the usa and uk"))
        assertEquals("It's OK to be a VIP", LyricSentenceCaseFormatter.formatText("IT'S OK TO BE A VIP"))

        // Intentional mixed-case proper names
        assertEquals("Written by McCartney on YouTube", LyricSentenceCaseFormatter.formatText("WRITTEN BY McCartney ON YouTube"))
        assertEquals("Sent from my iPhone", LyricSentenceCaseFormatter.formatText("SENT FROM MY iPhone"))

        // Numbers, decimals, and inline LRC timestamps
        assertEquals("(1, 2, 3) Let's go!", LyricSentenceCaseFormatter.formatText("(1, 2, 3) LET'S GO!"))
        assertEquals("24/7 I think of you", LyricSentenceCaseFormatter.formatText("24/7 i think of you"))
        assertEquals("[00:15.50]Hawakan mo ang aking kamay", LyricSentenceCaseFormatter.formatText("[00:15.50]HAWAKAN MO ANG AKING KAMAY"))

        // Duet speaker tags
        assertEquals("P1: I love you", LyricSentenceCaseFormatter.formatText("P1: I LOVE YOU"))
        assertEquals("P2: You are my everything", LyricSentenceCaseFormatter.formatText("p2: you are my everything"))
        assertEquals("Both: When I see you", LyricSentenceCaseFormatter.formatText("BOTH: WHEN I SEE YOU"))
        assertEquals("(Male) I love you", LyricSentenceCaseFormatter.formatText("(MALE) I LOVE YOU"))
    }

    @Test
    fun testRollingLyricFragmentsAndMidiSyllableContinuity() {
        // Separate MIDI lyric events with boundary spaces must not capitalize every event
        val midiWordEvents = listOf("WHEN", " I", " SEE", " YOU")
        assertEquals(
            listOf("When", " I", " see", " you"),
            LyricSentenceCaseFormatter.formatFragments(midiWordEvents)
        )

        // Sub-word MIDI syllables (e.g., "PANG" + "A" + "KO" + " SA" + " 'YO")
        val midiSubWordSyllables = listOf("PANG", "A", "KO", " SA", " 'YO")
        assertEquals(
            listOf("Pang", "a", "ko", " sa", " 'yo"),
            LyricSentenceCaseFormatter.formatFragments(midiSubWordSyllables)
        )

        // Space-trimmed rolling phrase updates within the same sentence
        val rollingPhraseUpdates = listOf("YOU ARE", "MY EVERYTHING")
        assertEquals(
            listOf("You are", "my everything"),
            LyricSentenceCaseFormatter.formatFragments(rollingPhraseUpdates)
        )

        // Rolling updates with a sentence boundary mid-stream
        val multiSentenceFragments = listOf("WAIT!", " DON'T", " GO.", " I", " NEED", " YOU")
        assertEquals(
            listOf("Wait!", " Don't", " go.", " I", " need", " you"),
            LyricSentenceCaseFormatter.formatFragments(multiSentenceFragments)
        )

        // LyricLine with syllables maintains 1:1 character alignment and timestamps
        val rawLine = LyricLine(
            timestampMs = 1000L,
            durationMs = 2000L,
            text = "YOU ARE MY EVERYTHING",
            syllables = listOf(
                LyricSyllable("YOU", 1000L, 400L),
                LyricSyllable(" ARE", 1400L, 400L),
                LyricSyllable(" MY", 1800L, 400L),
                LyricSyllable(" EVER", 2200L, 400L),
                LyricSyllable("YTHING", 2600L, 400L)
            )
        )
        val formattedLine = LyricSentenceCaseFormatter.formatLine(rawLine)
        assertEquals("You are my everything", formattedLine.text)
        assertEquals(rawLine.text.length, formattedLine.text.length)
        assertEquals(1000L, formattedLine.timestampMs)
        assertEquals(2000L, formattedLine.durationMs)
        assertEquals(listOf("You", " are", " my", " ever", "ything"), formattedLine.syllables.map { it.text })

        // Verify KaraokeLyricLineView indexOf syllable lookup finds every syllable at exact offset
        var prevEnd = 0
        for (syl in formattedLine.syllables) {
            val idx = formattedLine.text.indexOf(syl.text, prevEnd)
            assertTrue("Syllable '${syl.text}' must match in '${formattedLine.text}' from $prevEnd", idx >= 0)
            prevEnd = idx + syl.text.length
        }
        assertEquals(formattedLine.text.length, prevEnd)
    }

    @Test
    fun testTwoLineRollingKaraokeAndIdempotency() {
        val rawLines = listOf(
            LyricLine(timestampMs = 1000L, durationMs = 2000L, text = "I LOVE YOU"),
            LyricLine(timestampMs = 3500L, durationMs = 2500L, text = "YOU ARE MY EVERYTHING"),
            LyricLine(timestampMs = 6500L, durationMs = 2000L, text = "when i see you"),
            LyricLine(timestampMs = 9000L, durationMs = 2000L, text = "i love you")
        )

        val formattedLines = LyricSentenceCaseFormatter.formatLines(rawLines)
        assertEquals("I love you", formattedLines[0].text)
        assertEquals("You are my everything", formattedLines[1].text)
        assertEquals("When I see you", formattedLines[2].text)
        assertEquals("I love you", formattedLines[3].text)

        // Verify compatibility with two-line AlternatingLyricsResolver
        val state0 = AlternatingLyricsResolver.resolve(formattedLines, activeIndex = 0)
        assertEquals("I love you", state0.slot1Line?.text)
        assertEquals("You are my everything", state0.slot2Line?.text)
        assertTrue(state0.isSlot1Active)

        // Verify idempotency across repeated recompositions
        val recomposedOnce = LyricSentenceCaseFormatter.formatLines(formattedLines)
        val recomposedTwice = LyricSentenceCaseFormatter.formatLines(recomposedOnce)
        assertEquals(formattedLines, recomposedOnce)
        assertEquals(formattedLines, recomposedTwice)
    }
}
