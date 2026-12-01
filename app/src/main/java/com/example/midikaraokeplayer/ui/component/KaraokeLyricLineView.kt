package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.lyrics.LyricSentenceCaseFormatter
import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.player.KaraokeCountdownManager
import com.example.midikaraokeplayer.ui.theme.LyricPureBlue
import com.example.midikaraokeplayer.ui.theme.RadioCanadaFontFamily
import com.example.midikaraokeplayer.ui.theme.TextWhite

/**
 * Broadcast-Grade High-Legibility Karaoke Lyric Line Renderer.
 *
 * Visual Architecture:
 * - Font: Radio Canada (Bold 700) for broadcast clarity and high legibility across screens
 * - Highlight Color: Pure Blue #0000FF (rgb(0, 0, 255))
 * - High-Contrast Drop Shadow: Deep Black Offset(3f, 4f) with blurRadius 8f for floating 3D elevation
 * - Contrast Protection: Multi-contour framing ensuring #0000FF is razor-sharp over both light and dark video backgrounds
 * - Timing: Liquid 60 FPS polling with +80ms vocal attack lookahead and seamless word space sweeping
 */
@Composable
fun KaraokeLyricLineView(
    line: LyricLine,
    currentPositionMs: Long,
    isActive: Boolean,
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Bold,
    modifier: Modifier = Modifier,
    isPast: Boolean = false,
    activeColor: Color = LyricPureBlue,
    singingLetterColor: Color = Color(0xFF2979FF),
    inactiveColor: Color = TextWhite,
    inactiveAlpha: Float = if (isPast) 0.65f else 1.0f,
    textAlign: TextAlign = TextAlign.Center,
    maxLines: Int = 2,
    fontFamily: FontFamily = RadioCanadaFontFamily,
    outlineThickness: Float? = null,
    countdownStep: Int? = null,
    countdownManager: KaraokeCountdownManager? = null,
    isDuetBattle: Boolean = false,
    duetLineIndex: Int = 0,
    allLines: List<LyricLine> = emptyList(),
    singer1Name: String = "Singer 1",
    singer2Name: String = "Singer 2",
    singer1Color: Color = Color(0xFF00F5FF),
    singer2Color: Color = Color(0xFFFF1744)
) {
    val displayLine = remember(line) {
        LyricSentenceCaseFormatter.formatLine(line)
    }

    val (lineActiveColor, lineSingingColor) = if (isDuetBattle) {
        val turn = if (allLines.isNotEmpty() && duetLineIndex in allLines.indices) {
            DuetStanzaResolver.resolveTurn(allLines, duetLineIndex)
        } else {
            val textLower = displayLine.text.trim().lowercase(java.util.Locale.ROOT)
            when {
                textLower.startsWith("both:") || textLower.startsWith("duet:") || textLower.startsWith("together:") || textLower.startsWith("all:") -> DuetSingerTurn.BOTH
                textLower.startsWith("p2:") || textLower.startsWith("s2:") || textLower.startsWith("2:") || textLower.startsWith("female:") || textLower.startsWith("🔴") || textLower.startsWith("🟡") || textLower.startsWith("🔵") -> DuetSingerTurn.SINGER_2
                else -> DuetSingerTurn.SINGER_1
            }
        }
        when (turn) {
            DuetSingerTurn.SINGER_1 -> Pair(singer1Color, Color(0xFF80FFFF)) // Cyan Blue + Glowing Light Cyan
            DuetSingerTurn.SINGER_2 -> Pair(singer2Color, Color(0xFFFF8A80)) // Neon Red + Glowing Light Red
            DuetSingerTurn.BOTH -> Pair(Color(0xFFFFD700), Color(0xFFFFF59D))     // Neon Gold + Glowing Light Gold
        }
    } else {
        Pair(activeColor, singingLetterColor)
    }

    val text = displayLine.text
    if (text.isEmpty()) {
        Text(text = " ", fontSize = fontSize, fontFamily = fontFamily)
        return
    }

    val charCount = text.length
    val strokeWidthOuter = outlineThickness ?: (fontSize.value * 0.20f).coerceIn(4f, 10f)
    val strokeWidthInner = strokeWidthOuter * 0.5f
    val lineHeight = (fontSize.value * 1.3f).sp

    // Crisp high-contrast drop shadow for broadcast visibility over video backgrounds
    val lyricDropShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.95f),
            offset = Offset(3f, 4f),
            blurRadius = 8f
        )
    }

    var firstCharRect by remember(text) { mutableStateOf<Rect?>(null) }
    val onTextLayoutCallback: (TextLayoutResult) -> Unit = { layoutResult ->
        runCatching {
            if (layoutResult.lineCount > 0 && layoutResult.layoutInput.text.isNotEmpty()) {
                val firstCharIdx = text.indexOfFirst { !it.isWhitespace() }.takeIf { it >= 0 } ?: 0
                if (firstCharIdx < layoutResult.layoutInput.text.length) {
                    firstCharRect = layoutResult.getBoundingBox(firstCharIdx)
                }
            }
        }
    }

    if (!isActive) {
        // Inactive line (Upcoming or Previous): Solid Black Outline + Pure White Fill + Deep Drop Shadow
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            // Layer 1: Solid Black Outer Stroke with Drop Shadow
            Text(
                text = text,
                color = Color.Black.copy(alpha = inactiveAlpha),
                fontSize = fontSize,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                textAlign = textAlign,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                lineHeight = lineHeight,
                onTextLayout = onTextLayoutCallback,
                style = TextStyle(
                    color = Color.Black.copy(alpha = inactiveAlpha),
                    drawStyle = Stroke(
                        width = strokeWidthOuter,
                        join = StrokeJoin.Round
                    ),
                    shadow = lyricDropShadow
                )
            )
            // Layer 2: Pure White Fill with Drop Shadow
            Text(
                text = text,
                color = inactiveColor.copy(alpha = inactiveAlpha),
                fontSize = fontSize,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                textAlign = textAlign,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                lineHeight = lineHeight,
                style = TextStyle(
                    color = inactiveColor.copy(alpha = inactiveAlpha),
                    drawStyle = Fill,
                    shadow = lyricDropShadow
                )
            )

            // Dynamic Lead-in Countdown (4, 3, 2, 1, GO!) positioned above the upper first letter
            if (countdownStep != null && countdownStep in 0..4 && countdownManager != null) {
                val density = LocalDensity.current
                val countdownSize = (fontSize.value * 1.05f).dp
                val rect = firstCharRect

                if (rect != null) {
                    val xDp = with(density) { rect.left.toDp() }
                    val yDp = with(density) { rect.top.toDp() } - countdownSize - 3.dp

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = xDp, y = yDp)
                    ) {
                        KaraokeCountdownOverlay(
                            step = countdownStep,
                            countdownManager = countdownManager,
                            sizeDp = countdownSize
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = -countdownSize - 3.dp)
                    ) {
                        KaraokeCountdownOverlay(
                            step = countdownStep,
                            countdownManager = countdownManager,
                            sizeDp = countdownSize
                        )
                    }
                }
            }
        }
        return
    }

    // Fine-tuned Vocal Attack Lookahead (+80ms) for natural singing sync
    val vocalAttackLeadMs = 80L
    val effectivePositionMs = currentPositionMs + vocalAttackLeadMs

    // Active line: Calculate continuous character progress [0.0f .. charCount.toFloat()]
    val charProgress: Float = when {
        effectivePositionMs < displayLine.timestampMs -> 0f
        effectivePositionMs >= displayLine.endTimestampMs -> charCount.toFloat()
        displayLine.syllables.isNotEmpty() -> {
            var progress = 0f
            var prevEndChar = 0
            var prevEndMs = displayLine.timestampMs
            var matched = false

            for (i in displayLine.syllables.indices) {
                val syl = displayLine.syllables[i]
                val sStartChar = text.indexOf(syl.text, prevEndChar).takeIf { it >= 0 } ?: prevEndChar
                val sEndChar = (sStartChar + syl.text.length).coerceAtMost(charCount)

                // Smooth continuous interpolation across inter-syllable spaces and pauses
                if (sStartChar > prevEndChar && effectivePositionMs < syl.startMs) {
                    if (effectivePositionMs >= prevEndMs) {
                        val gapDuration = (syl.startMs - prevEndMs).coerceAtLeast(1L)
                        val gapFraction = ((effectivePositionMs - prevEndMs).toFloat() / gapDuration).coerceIn(0f, 1f)
                        progress = prevEndChar + gapFraction * (sStartChar - prevEndChar)
                        matched = true
                        break
                    }
                }

                if (effectivePositionMs < syl.startMs) {
                    matched = true
                    break
                } else if (effectivePositionMs >= syl.startMs + syl.durationMs) {
                    progress = sEndChar.toFloat()
                    prevEndChar = sEndChar
                    prevEndMs = syl.startMs + syl.durationMs
                } else {
                    val fraction = ((effectivePositionMs - syl.startMs).toFloat() / syl.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                    progress = sStartChar + fraction * (sEndChar - sStartChar)
                    matched = true
                    break
                }
            }
            if (!matched && effectivePositionMs >= displayLine.timestampMs) {
                progress = charCount.toFloat()
            }
            progress.coerceIn(0f, charCount.toFloat())
        }
        else -> {
            // Line-level interpolation (e.g. from .lrc file without syllable breakdown)
            val fraction = ((effectivePositionMs - displayLine.timestampMs).toFloat() / displayLine.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
            (fraction * charCount).coerceIn(0f, charCount.toFloat())
        }
    }

    val highlightedCount = charProgress.toInt().coerceIn(0, charCount)
    val isSingingCurrentChar = effectivePositionMs >= displayLine.timestampMs &&
        effectivePositionMs < displayLine.endTimestampMs &&
        highlightedCount < charCount

    // Memoize AnnotatedString by character index so 60Hz ticks that stay on the same character
    // do zero string/span allocations, and use at most 3 substring spans instead of per-char spans.
    val annotatedString = remember(
        text,
        highlightedCount,
        isSingingCurrentChar,
        lineActiveColor,
        lineSingingColor,
        fontWeight,
        fontFamily
    ) {
        buildAnnotatedString {
            if (highlightedCount > 0) {
                withStyle(
                    SpanStyle(
                        color = lineActiveColor,
                        fontWeight = fontWeight,
                        fontFamily = fontFamily
                    )
                ) {
                    append(text, 0, highlightedCount)
                }
            }
            if (isSingingCurrentChar) {
                withStyle(
                    SpanStyle(
                        color = lineSingingColor,
                        fontWeight = fontWeight,
                        fontFamily = fontFamily
                    )
                ) {
                    append(text, highlightedCount, highlightedCount + 1)
                }
                if (highlightedCount + 1 < charCount) {
                    withStyle(
                        SpanStyle(
                            color = TextWhite,
                            fontWeight = fontWeight,
                            fontFamily = fontFamily
                        )
                    ) {
                        append(text, highlightedCount + 1, charCount)
                    }
                }
            } else if (highlightedCount < charCount) {
                withStyle(
                    SpanStyle(
                        color = TextWhite,
                        fontWeight = fontWeight,
                        fontFamily = fontFamily
                    )
                ) {
                    append(text, highlightedCount, charCount)
                }
            }
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Layer 1 (Back): Solid Black Outer Stroke with Drop Shadow
        Text(
            text = text,
            color = Color.Black,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            lineHeight = lineHeight,
            onTextLayout = onTextLayoutCallback,
            style = TextStyle(
                color = Color.Black,
                drawStyle = Stroke(
                    width = strokeWidthOuter,
                    join = StrokeJoin.Round
                ),
                shadow = lyricDropShadow
            )
        )
        // Layer 2 (Middle): Crisp White Inner Contour for #0000FF contrast over dark video backgrounds
        Text(
            text = text,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            lineHeight = lineHeight,
            style = TextStyle(
                color = Color.White,
                drawStyle = Stroke(
                    width = strokeWidthInner,
                    join = StrokeJoin.Round
                )
            )
        )
        // Layer 3 (Front): Foreground Fill with Letter-by-Letter Highlights
        Text(
            text = annotatedString,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            lineHeight = lineHeight,
            style = TextStyle(
                drawStyle = Fill
            )
        )

        // Dynamic Lead-in Countdown (4, 3, 2, 1, GO!) positioned above the upper first letter
        if (countdownStep != null && countdownStep in 0..4 && countdownManager != null) {
            val density = LocalDensity.current
            val countdownSize = (fontSize.value * 1.05f).dp
            val rect = firstCharRect

            if (rect != null) {
                val xDp = with(density) { rect.left.toDp() }
                val yDp = with(density) { rect.top.toDp() } - countdownSize - 3.dp

                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = xDp, y = yDp)
                ) {
                    KaraokeCountdownOverlay(
                        step = countdownStep,
                        countdownManager = countdownManager,
                        sizeDp = countdownSize
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = -countdownSize - 3.dp)
                ) {
                    KaraokeCountdownOverlay(
                        step = countdownStep,
                        countdownManager = countdownManager,
                        sizeDp = countdownSize
                    )
                }
            }
        }
    }
}
