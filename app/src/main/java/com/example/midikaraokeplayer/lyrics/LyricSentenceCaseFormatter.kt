package com.example.midikaraokeplayer.lyrics

import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.LyricSyllable
import java.util.Locale

/**
 * Presentation-layer Sentence Case formatter for karaoke lyrics.
 *
 * Responsibilities:
 * - Converts all-uppercase, all-lowercase, title-cased, or inconsistent lyric text into
 *   consistent Sentence Case (e.g., "I LOVE YOU" -> "I love you", "when i see you" -> "When I see you").
 * - Preserves exact character length (`formatted.length == original.length`) so syllable spans,
 *   timestamps, character progress interpolation, and line breaks remain 1:1 synchronized.
 * - Capitalizes standalone English first-person pronoun "I" and its contractions ("I'm", "I'll", "I've", "I'd").
 * - Preserves sentence boundaries across `.`, `!`, `?`, and `…`, handling multiple sentences in a single line.
 * - Preserves contractions and apostrophes in both English ("don't", "can't", "believin'")
 *   and Filipino/Tagalog ("'yo", "'di", "sa'yo", "ba't", "pa'no").
 * - Preserves known uppercase acronyms (DJ, TV, USA, UK, OPM, VIP, etc.) and intentional
 *   mixed-case proper names (McCartney, YouTube, iPhone, etc.).
 * - Respects sentence continuity across rolling MIDI lyric events/fragments so mid-sentence
 *   syllable updates are not treated as new sentences automatically.
 * - Idempotent across repeated Compose recompositions.
 */
object LyricSentenceCaseFormatter {

    /**
     * Unambiguous uppercase acronyms and Roman numerals that are not ordinary English or Tagalog words.
     */
    private val KNOWN_ACRONYMS = setOf(
        "DJ", "TV", "KTV", "USA", "UK", "UAE", "USB", "VIP", "OPM", "BGV",
        "LRC", "MIDI", "OK", "DVD", "MP3", "MP4", "NYC", "BGC", "FBI",
        "CIA", "NASA", "YMCA", "USSR", "CEO", "DIY", "GPS", "SMS", "SOS",
        "II", "III", "IV", "VI", "VII", "VIII", "IX"
    )

    /**
     * Canonical duet / speaker prefix tags recognized at the beginning of a lyric line.
     */
    private val DUET_PREFIX_CANONICAL = mapOf(
        "p1" to "P1",
        "p2" to "P2",
        "s1" to "S1",
        "s2" to "S2",
        "m" to "M",
        "f" to "F",
        "male" to "Male",
        "female" to "Female",
        "boy" to "Boy",
        "girl" to "Girl",
        "guy" to "Guy",
        "gal" to "Gal",
        "both" to "Both",
        "duet" to "Duet",
        "all" to "All",
        "together" to "Together",
        "chorus" to "Chorus"
    )

    private val INTENTIONAL_MIXED_CASE_REGEXES = listOf(
        // Scottish/Irish Mc/Mac names: McCartney, McDonald, MacArthur, McCoy
        Regex("""^Ma?c[A-Z][a-z]{2,}$"""),
        // Particle prefixes: DeLa, LaSalle, VanHalen, FitzGerald
        Regex("""^(?:De|La|Le|Di|Van|Von|Fitz)[A-Z][a-z]{2,}$"""),
        // Irish O' names: O'Connor, O'Brien
        Regex("""^O['\u2019][A-Z][a-z]{2,}$"""),
        // CamelCase compounds/brands: YouTube, TikTok, SoundFont, PlayStation
        Regex("""^[A-Z][a-z]{2,}[A-Z][a-z]{2,}$"""),
        // i-prefixed brands: iPhone, iPad, iPod
        Regex("""^i[A-Z][a-z]{2,}$""")
    )

    /**
     * Formats a single lyric text string into Sentence Case while preserving exact character length.
     *
     * @param text The raw lyric string.
     * @param startsNewSentence True if the beginning of [text] starts a new sentence.
     */
    fun formatText(text: String, startsNewSentence: Boolean = true): String {
        if (text.isEmpty()) return text

        val n = text.length
        val out = StringBuilder(n)
        var i = 0
        var atSentenceStart = startsNewSentence

        // Check for an optional leading duet speaker tag (e.g., "P1: ", "(Male) ", "[Both] ")
        val duetEnd = consumeLeadingDuetPrefix(text, out)
        if (duetEnd > 0) {
            i = duetEnd
            // Keep atSentenceStart = startsNewSentence so the first lyric word after the duet tag is capitalized
        }

        while (i < n) {
            val c = text[i]

            // 1. Preserve inline LRC timestamp tags such as [00:12.34] without altering sentence state
            if (c == '[') {
                val closeIdx = text.indexOf(']', i + 1)
                if (closeIdx > i + 1 && isTimestampTagContent(text, i + 1, closeIdx)) {
                    out.append(text, i, closeIdx + 1)
                    i = closeIdx + 1
                    continue
                }
            }

            // 2. Line breaks start a new sentence unless the preceding non-space character was a hyphen
            if (c == '\n' || c == '\r') {
                val prevNonSpace = findPreviousNonWhitespace(text, i - 1)
                if (prevNonSpace != '-') {
                    atSentenceStart = true
                }
                out.append(c)
                i++
                continue
            }

            // 3. Terminal sentence punctuation triggers sentence start for the next alphabetic word
            if (c == '!' || c == '?' || c == '\u2026') {
                out.append(c)
                atSentenceStart = true
                i++
                continue
            }

            if (c == '.') {
                out.append(c)
                val prevIsDigit = i > 0 && text[i - 1].isDigit()
                val nextIsDigit = i + 1 < n && text[i + 1].isDigit()
                val isDecimalPoint = prevIsDigit && nextIsDigit
                if (!isDecimalPoint) {
                    atSentenceStart = true
                }
                i++
                continue
            }

            // 4. Word token (letters/digits with optional internal apostrophes like DON'T, I'M, SA'YO)
            if (c.isLetterOrDigit()) {
                val tokenStart = i
                i++
                while (i < n) {
                    val ch = text[i]
                    if (ch.isLetterOrDigit()) {
                        i++
                    } else if (isApostrophe(ch) && i + 1 < n && text[i + 1].isLetterOrDigit()) {
                        // Internal apostrophe inside a contraction or word (e.g., don't, I'm, sa'yo, 90's)
                        i++
                    } else {
                        break
                    }
                }
                val token = text.substring(tokenStart, i)
                val containsLetter = token.any { it.isLetter() }

                if (!containsLetter) {
                    // Pure numeric token (e.g., "1", "2", "1999"): preserve unchanged and do not consume atSentenceStart
                    out.append(token)
                } else {
                    val isFirstWordOfSentence = atSentenceStart
                    atSentenceStart = false
                    val isPrecededByAttachedApostrophe = tokenStart > 0 &&
                        isApostrophe(text[tokenStart - 1]) &&
                        (tokenStart == 1 || !text[tokenStart - 2].isLetterOrDigit())
                    val isFollowedByHyphenatedLetter = i + 1 < n && text[i] == '-' && text[i + 1].isLetter()

                    out.append(
                        formatWordToken(
                            token = token,
                            isFirstWordOfSentence = isFirstWordOfSentence,
                            isPrecededByAttachedApostrophe = isPrecededByAttachedApostrophe,
                            isFollowedByHyphenatedLetter = isFollowedByHyphenatedLetter
                        )
                    )
                }
                continue
            }

            // 5. All other characters (spaces, commas, quotes, leading/trailing apostrophes, parentheses, symbols)
            out.append(c)
            i++
        }

        return out.toString()
    }

    /**
     * Formats a [LyricLine] at the display layer while keeping [LyricLine.syllables]
     * character-aligned with [LyricLine.text] for 60 FPS syllable sweep rendering.
     */
    fun formatLine(line: LyricLine, startsNewSentence: Boolean = true): LyricLine {
        if (line.text.isEmpty() && line.syllables.isEmpty()) return line

        val formattedText = formatText(line.text, startsNewSentence = startsNewSentence)
        if (line.syllables.isEmpty()) {
            return if (formattedText == line.text) line else line.copy(text = formattedText)
        }

        val formattedSyllables = formatSyllablesAligned(
            originalLineText = line.text,
            formattedLineText = formattedText,
            syllables = line.syllables,
            startsNewSentence = startsNewSentence
        )

        return if (formattedText == line.text && formattedSyllables == line.syllables) {
            line
        } else {
            line.copy(text = formattedText, syllables = formattedSyllables)
        }
    }

    /**
     * Formats a list of [LyricLine]s for display.
     *
     * By default, each displayed karaoke line begins with a capital letter unless the previous
     * line explicitly ends with an unfinished word/phrase hyphen continuation (`-` or `—`).
     * When [continuousAcrossUnpunctuatedLines] is true, sentence continuity also flows across
     * consecutive lines that do not end with terminal punctuation (`.`, `!`, `?`, `…`) unless
     * separated by a stanza pause (>= 2800ms).
     */
    fun formatLines(
        lines: List<LyricLine>,
        continuousAcrossUnpunctuatedLines: Boolean = false
    ): List<LyricLine> {
        if (lines.isEmpty()) return lines

        val result = ArrayList<LyricLine>(lines.size)
        var nextStartsSentence = true

        for (index in lines.indices) {
            val line = lines[index]
            if (index > 0) {
                val prevLine = lines[index - 1]
                val prevTrimmed = prevLine.text.trimEnd()
                val endsWithHyphenContinuation = prevTrimmed.endsWith("-") || prevTrimmed.endsWith("\u2014")
                nextStartsSentence = when {
                    endsWithHyphenContinuation -> false
                    continuousAcrossUnpunctuatedLines -> {
                        val gapMs = line.timestampMs - prevLine.endTimestampMs
                        gapMs >= 2800L || endsWithTerminalPunctuation(prevTrimmed)
                    }
                    else -> true
                }
            }

            result.add(formatLine(line, startsNewSentence = nextStartsSentence))
        }

        return result
    }

    /**
     * Formats a sequence of rolling MIDI lyric updates / syllable or phrase fragments
     * belonging to a continuous lyric stream without treating every fragment as a new sentence.
     *
     * Examples:
     * - `["WHEN", " I", " SEE", " YOU"]` -> `["When", " I", " see", " you"]`
     * - `["YOU ARE", "MY EVERYTHING"]` -> `["You are", "my everything"]`
     * - `["PANG", "A", "KO", " SA", " 'YO"]` -> `["Pang", "a", "ko", " sa", " 'yo"]`
     */
    fun formatFragments(
        fragments: List<String>,
        startsNewSentence: Boolean = true
    ): List<String> {
        if (fragments.isEmpty()) return fragments

        // Determine whether fragments already carry their own boundary spaces (standard MIDI syllable events)
        // or whether they are space-trimmed word/phrase updates that need virtual spaces between fragments.
        val hasExplicitBoundarySpaces = fragments.any {
            it.isNotEmpty() && (it.first().isWhitespace() || it.last().isWhitespace())
        }
        val hasInternalSpaces = fragments.any { it.trim().contains(' ') }

        val insertVirtualSpaces = !hasExplicitBoundarySpaces && (hasInternalSpaces || looksLikeSeparateWords(fragments))

        val combinedBuilder = StringBuilder()
        val startOffsets = IntArray(fragments.size)
        val lengths = IntArray(fragments.size)

        for (idx in fragments.indices) {
            if (idx > 0 && insertVirtualSpaces) {
                combinedBuilder.append(' ')
            }
            startOffsets[idx] = combinedBuilder.length
            lengths[idx] = fragments[idx].length
            combinedBuilder.append(fragments[idx])
        }

        val formattedCombined = formatText(
            text = combinedBuilder.toString(),
            startsNewSentence = startsNewSentence
        )

        return List(fragments.size) { idx ->
            val start = startOffsets[idx]
            val end = start + lengths[idx]
            formattedCombined.substring(start, end)
        }
    }

    private fun formatSyllablesAligned(
        originalLineText: String,
        formattedLineText: String,
        syllables: List<LyricSyllable>,
        startsNewSentence: Boolean
    ): List<LyricSyllable> {
        if (syllables.isEmpty()) return syllables

        // Fast path: map each syllable to its exact character span in formattedLineText
        if (originalLineText.isNotEmpty() && originalLineText.length == formattedLineText.length) {
            val aligned = ArrayList<LyricSyllable>(syllables.size)
            var prevEndChar = 0
            var allMatched = true

            for (syl in syllables) {
                if (syl.text.isEmpty()) {
                    aligned.add(syl)
                    continue
                }
                val matchIdx = originalLineText.indexOf(syl.text, prevEndChar, ignoreCase = true)
                if (matchIdx >= 0 && matchIdx + syl.text.length <= formattedLineText.length) {
                    val newSylText = formattedLineText.substring(matchIdx, matchIdx + syl.text.length)
                    aligned.add(if (newSylText == syl.text) syl else syl.copy(text = newSylText))
                    prevEndChar = matchIdx + syl.text.length
                } else {
                    allMatched = false
                    break
                }
            }

            if (allMatched) {
                return aligned
            }
        }

        // Fallback: format syllable texts as continuous rolling fragments
        val formattedTexts = formatFragments(
            fragments = syllables.map { it.text },
            startsNewSentence = startsNewSentence
        )
        return syllables.mapIndexed { idx, syl ->
            val newText = formattedTexts[idx]
            if (newText == syl.text) syl else syl.copy(text = newText)
        }
    }

    private fun formatWordToken(
        token: String,
        isFirstWordOfSentence: Boolean,
        isPrecededByAttachedApostrophe: Boolean,
        isFollowedByHyphenatedLetter: Boolean
    ): String {
        val upperToken = token.uppercase(Locale.ROOT)
        val normalizedUpper = upperToken.replace('\u2019', '\'')

        // 1. Standalone English pronoun "I" and its contractions ("I'm", "I'll", "I've", "I'd").
        // Exclude tokens preceded by a leading apostrophe (e.g., "'i") or followed by a Tagalog prefix hyphen (e.g., "i-ibigin" mid-sentence).
        if (!isPrecededByAttachedApostrophe) {
            if (normalizedUpper == "I" && (!isFollowedByHyphenatedLetter || isFirstWordOfSentence)) {
                return "I"
            }
            if (normalizedUpper == "I'M" || normalizedUpper == "I'LL" || normalizedUpper == "I'VE" || normalizedUpper == "I'D") {
                val apos = token[1]
                val suffix = token.substring(2).lowercase(Locale.ROOT)
                return "I$apos$suffix"
            }
        }

        // 2. Known uppercase acronyms (e.g., DJ, TV, USA, UK, OPM, VIP) and possessive forms (DJ's, TV's)
        if (KNOWN_ACRONYMS.contains(normalizedUpper)) {
            return upperToken
        }
        val aposIdx = normalizedUpper.indexOf('\'')
        if (aposIdx > 0) {
            val baseUpper = normalizedUpper.substring(0, aposIdx)
            val suffixUpper = normalizedUpper.substring(aposIdx + 1)
            if (KNOWN_ACRONYMS.contains(baseUpper) && suffixUpper == "S") {
                val apos = token[aposIdx]
                return "${baseUpper}${apos}s"
            }
        }

        // 3. Intentional mixed-case proper names / brand names (e.g., McCartney, YouTube, iPhone)
        if (isIntentionalMixedCaseName(token)) {
            return token
        }

        // 4. Digit-prefixed tokens such as "1ST", "2ND", "3RD", "4TH", "90'S", "80S"
        if (token[0].isDigit()) {
            return token.lowercase(Locale.ROOT)
        }

        // 5. Ordinary word or contraction: Sentence start capitalizes the first alphabetic character;
        //    mid-sentence converts to lowercase.
        val lowerToken = token.lowercase(Locale.ROOT)
        if (!isFirstWordOfSentence) {
            return lowerToken
        }

        val firstLetterIdx = lowerToken.indexOfFirst { it.isLetter() }
        if (firstLetterIdx < 0) return lowerToken

        val chars = lowerToken.toCharArray()
        chars[firstLetterIdx] = chars[firstLetterIdx].uppercaseChar()
        return String(chars)
    }

    private fun isIntentionalMixedCaseName(token: String): Boolean {
        if (token.length < 4) return false
        val hasUpper = token.any { it.isUpperCase() }
        val hasLower = token.any { it.isLowerCase() }
        if (!hasUpper || !hasLower) return false

        return INTENTIONAL_MIXED_CASE_REGEXES.any { it.matches(token) }
    }

    private fun consumeLeadingDuetPrefix(text: String, out: StringBuilder): Int {
        val n = text.length
        var idx = 0
        while (idx < n && text[idx].isWhitespace()) {
            idx++
        }
        if (idx >= n) return 0

        val openChar = text[idx]
        val hasBracket = openChar == '(' || openChar == '['
        val wordStart = if (hasBracket) idx + 1 else idx
        var wordEnd = wordStart
        while (wordEnd < n && (text[wordEnd].isLetterOrDigit())) {
            wordEnd++
        }
        if (wordEnd == wordStart) return 0

        val candidate = text.substring(wordStart, wordEnd).lowercase(Locale.ROOT)
        val canonical = DUET_PREFIX_CANONICAL[candidate] ?: return 0

        if (hasBracket) {
            val expectedClose = if (openChar == '(') ')' else ']'
            if (wordEnd >= n || text[wordEnd] != expectedClose) return 0
            var afterClose = wordEnd + 1
            if (afterClose < n && text[afterClose] == ':') {
                afterClose++
            }
            if (afterClose >= n || !text[afterClose].isWhitespace()) return 0
            out.append(text, 0, wordStart)
            out.append(canonical)
            out.append(text, wordEnd, afterClose)
            return afterClose
        } else {
            if (wordEnd >= n || text[wordEnd] != ':') return 0
            val afterColon = wordEnd + 1
            out.append(text, 0, wordStart)
            out.append(canonical)
            out.append(':')
            return afterColon
        }
    }

    private fun isTimestampTagContent(text: String, start: Int, end: Int): Boolean {
        var hasDigit = false
        var hasColon = false
        for (k in start until end) {
            val ch = text[k]
            when {
                ch.isDigit() -> hasDigit = true
                ch == ':' -> hasColon = true
                ch == '.' || ch.isWhitespace() -> {}
                else -> return false
            }
        }
        return hasDigit && hasColon
    }

    private fun endsWithTerminalPunctuation(trimmedText: String): Boolean {
        for (k in trimmedText.length - 1 downTo 0) {
            val ch = trimmedText[k]
            if (ch == '"' || ch == '\'' || ch == '\u2019' || ch == '\u201D' || ch == ')' || ch == ']') {
                continue
            }
            return ch == '.' || ch == '!' || ch == '?' || ch == '\u2026'
        }
        return false
    }

    private fun looksLikeSeparateWords(fragments: List<String>): Boolean {
        if (fragments.size <= 1) return false
        // If fragments contain common standalone words like "I", "YOU", "LOVE", "WHEN", "SEE", "ARE", "MY", "THE"
        // and no fragment starts/ends with a hyphen, treat them as separate word tokens.
        val commonWords = setOf(
            "I", "YOU", "LOVE", "WHEN", "SEE", "ARE", "MY", "THE", "TO", "IN",
            "ON", "OF", "AND", "FOR", "WITH", "ME", "WE", "HE", "SHE", "IT",
            "KO", "MO", "SA", "ANG", "NA", "NG", "MGA", "AKO", "IKAW"
        )
        return fragments.any { commonWords.contains(it.trim().uppercase(Locale.ROOT)) }
    }

    private fun findPreviousNonWhitespace(text: String, fromIndex: Int): Char? {
        var k = fromIndex
        while (k >= 0) {
            if (!text[k].isWhitespace()) return text[k]
            k--
        }
        return null
    }

    private fun isApostrophe(c: Char): Boolean {
        return c == '\'' || c == '\u2019' || c == '\u2018'
    }
}
