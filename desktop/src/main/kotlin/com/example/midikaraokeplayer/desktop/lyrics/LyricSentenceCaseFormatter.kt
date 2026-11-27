package com.example.midikaraokeplayer.desktop.lyrics

import com.example.midikaraokeplayer.desktop.model.DesktopLyricLine
import com.example.midikaraokeplayer.desktop.model.DesktopLyricSyllable
import java.util.Locale

/**
 * Presentation-layer Sentence Case formatter for desktop karaoke lyrics.
 *
 * Preserves exact character length (`formatted.length == original.length`) so syllable spans,
 * timestamps, and sweep interpolation remain 1:1 synchronized.
 */
object LyricSentenceCaseFormatter {

    private val KNOWN_ACRONYMS = setOf(
        "DJ", "TV", "KTV", "USA", "UK", "UAE", "USB", "VIP", "OPM", "BGV",
        "LRC", "MIDI", "OK", "DVD", "MP3", "MP4", "NYC", "BGC", "FBI",
        "CIA", "NASA", "YMCA", "USSR", "CEO", "DIY", "GPS", "SMS", "SOS",
        "II", "III", "IV", "VI", "VII", "VIII", "IX"
    )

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
        Regex("""^Ma?c[A-Z][a-z]{2,}$"""),
        Regex("""^(?:De|La|Le|Di|Van|Von|Fitz)[A-Z][a-z]{2,}$"""),
        Regex("""^O['\u2019][A-Z][a-z]{2,}$"""),
        Regex("""^[A-Z][a-z]{2,}[A-Z][a-z]{2,}$"""),
        Regex("""^i[A-Z][a-z]{2,}$""")
    )

    fun formatText(text: String, startsNewSentence: Boolean = true): String {
        if (text.isEmpty()) return text

        val n = text.length
        val out = StringBuilder(n)
        var i = 0
        var atSentenceStart = startsNewSentence

        val duetEnd = consumeLeadingDuetPrefix(text, out)
        if (duetEnd > 0) {
            i = duetEnd
        }

        while (i < n) {
            val c = text[i]

            if (c == '[') {
                val closeIdx = text.indexOf(']', i + 1)
                if (closeIdx > i + 1 && isTimestampTagContent(text, i + 1, closeIdx)) {
                    out.append(text, i, closeIdx + 1)
                    i = closeIdx + 1
                    continue
                }
            }

            if (c == '\n' || c == '\r') {
                val prevNonSpace = findPreviousNonWhitespace(text, i - 1)
                if (prevNonSpace != '-') {
                    atSentenceStart = true
                }
                out.append(c)
                i++
                continue
            }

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

            if (c.isLetterOrDigit()) {
                val tokenStart = i
                i++
                while (i < n) {
                    val ch = text[i]
                    if (ch.isLetterOrDigit()) {
                        i++
                    } else if (isApostrophe(ch) && i + 1 < n && text[i + 1].isLetterOrDigit()) {
                        i++
                    } else {
                        break
                    }
                }
                val token = text.substring(tokenStart, i)
                val containsLetter = token.any { it.isLetter() }

                if (!containsLetter) {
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

            out.append(c)
            i++
        }

        return out.toString()
    }

    fun formatLine(line: DesktopLyricLine, startsNewSentence: Boolean = true): DesktopLyricLine {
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

    fun formatLines(
        lines: List<DesktopLyricLine>,
        continuousAcrossUnpunctuatedLines: Boolean = false
    ): List<DesktopLyricLine> {
        if (lines.isEmpty()) return lines

        val result = ArrayList<DesktopLyricLine>(lines.size)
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

    fun formatFragments(
        fragments: List<String>,
        startsNewSentence: Boolean = true
    ): List<String> {
        if (fragments.isEmpty()) return fragments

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
        syllables: List<DesktopLyricSyllable>,
        startsNewSentence: Boolean
    ): List<DesktopLyricSyllable> {
        if (syllables.isEmpty()) return syllables

        if (originalLineText.isNotEmpty() && originalLineText.length == formattedLineText.length) {
            val aligned = ArrayList<DesktopLyricSyllable>(syllables.size)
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

        if (isIntentionalMixedCaseName(token)) {
            return token
        }

        if (token[0].isDigit()) {
            return token.lowercase(Locale.ROOT)
        }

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
        while (wordEnd < n && text[wordEnd].isLetterOrDigit()) {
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
