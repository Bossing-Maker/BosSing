package com.example.midikaraokeplayer.ui.component

import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.player.KaraokeCountdownManager
import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.LyricSettings
import com.example.midikaraokeplayer.ui.theme.DeviceClassification
import com.example.midikaraokeplayer.ui.theme.DeviceType
import com.example.midikaraokeplayer.ui.theme.KaraokeTheme
import com.example.midikaraokeplayer.ui.theme.KaraokeTypography
import com.example.midikaraokeplayer.ui.theme.RadioCanadaFontFamily
import com.example.midikaraokeplayer.ui.theme.TextWhite

/**
 * State representing the exact pair of visible lyric lines in Landscape Mode (Rolling Ping-Pong).
 */
data class AlternatingLyricsState(
    val slot1Line: LyricLine?,
    val isSlot1Active: Boolean,
    val slot2Line: LyricLine?,
    val isSlot2Active: Boolean
)

/**
 * Distinct singer turn identifiers in Duet Battle Mode.
 */
enum class DuetSingerTurn {
    SINGER_1,
    SINGER_2,
    BOTH
}

/**
 * Professional Duet Stanza Resolver for Duet Battle Mode.
 *
 * 1. Explicit Tag Parsing: Detects P1:, P2:, Both: tags in lyric lines.
 * 2. Relaxed 4-Line Stanzas (~25s per Singer): For standard songs without tags.
 *
 * Singer 1 Turn: Cyan Blue (#00F5FF)
 * Singer 2 Turn: Neon Red (#FF1744)
 * Both / Chorus: Neon Gold (#FFD700)
 */
object DuetStanzaResolver {
    fun resolveTurn(lines: List<LyricLine>, currentLineIndex: Int, currentPositionMs: Long = 0L): DuetSingerTurn {
        if (lines.isEmpty() || currentLineIndex !in lines.indices) {
            val timeStanza = (currentPositionMs / 15000L).toInt()
            return if (timeStanza % 2 == 0) DuetSingerTurn.SINGER_1 else DuetSingerTurn.SINGER_2
        }

        val currentLineText = lines[currentLineIndex].text.trim().lowercase(java.util.Locale.ROOT)
        when {
            currentLineText.startsWith("both:") || currentLineText.startsWith("duet:") || currentLineText.startsWith("together:") || currentLineText.startsWith("all:") -> return DuetSingerTurn.BOTH
            currentLineText.startsWith("p1:") || currentLineText.startsWith("s1:") || currentLineText.startsWith("1:") || currentLineText.startsWith("male:") || currentLineText.startsWith("🩵") || currentLineText.startsWith("🔵") -> return DuetSingerTurn.SINGER_1
            currentLineText.startsWith("p2:") || currentLineText.startsWith("s2:") || currentLineText.startsWith("2:") || currentLineText.startsWith("female:") || currentLineText.startsWith("🔴") || currentLineText.startsWith("🟡") -> return DuetSingerTurn.SINGER_2
        }

        val stanzaCount = getStanzaIndex(lines, currentLineIndex)
        return if (stanzaCount % 2 == 0) DuetSingerTurn.SINGER_1 else DuetSingerTurn.SINGER_2
    }

    fun getStanzaIndex(lines: List<LyricLine>, currentLineIndex: Int): Int {
        if (lines.isEmpty() || currentLineIndex !in lines.indices) return 0

        // 1. Explicit Tag Detection (P1:, P2:, Both:)
        val currentLineText = lines[currentLineIndex].text.trim().lowercase(java.util.Locale.ROOT)
        when {
            currentLineText.startsWith("p1:") || currentLineText.startsWith("s1:") || currentLineText.startsWith("1:") || currentLineText.startsWith("male:") || currentLineText.startsWith("🩵") || currentLineText.startsWith("🔵") -> return 0
            currentLineText.startsWith("p2:") || currentLineText.startsWith("s2:") || currentLineText.startsWith("2:") || currentLineText.startsWith("female:") || currentLineText.startsWith("🔴") || currentLineText.startsWith("🟡") -> return 1
            currentLineText.startsWith("both:") || currentLineText.startsWith("duet:") || currentLineText.startsWith("together:") || currentLineText.startsWith("all:") -> return 2
        }

        // 2. Relaxed 4-Line Stanzas (~25 Seconds per Singer) for standard songs
        var stanzaCount = 0
        var linesInStanza = 0
        for (i in 1..currentLineIndex) {
            val prevLine = lines[i - 1]
            val currLine = lines[i]
            val gapMs = currLine.timestampMs - prevLine.endTimestampMs
            linesInStanza++

            // Switch stanza every 4 lines OR on a major instrumental pause >= 2800ms
            if (linesInStanza >= 4 || gapMs >= 2800L) {
                stanzaCount++
                linesInStanza = 0
            }
        }
        return stanzaCount
    }
}

/**
 * Mathematical resolver for Landscape Mode: Rolling Ping-Pong Alternating Lyrics.
 *
 * Rules:
 * - When active index k is EVEN (0, 2, 4...):
 *     Slot 1 (Top): Active lyric (ACTIVE BLUE)
 *     Slot 2 (Bottom): Upcoming next lyric (WHITE)
 * - When active index k is ODD (1, 3, 5...):
 *     Slot 1 (Top): Upcoming next lyric (WHITE) (Changed immediately!)
 *     Slot 2 (Bottom): Active lyric (ACTIVE BLUE)
 * - The finished line never lingers as a dead past line; it immediately loads the next lyric
 *   ahead of time so the singer can read ahead!
 */
object AlternatingLyricsResolver {
    fun resolve(
        lines: List<LyricLine>,
        activeIndex: Int,
        isCountingDown: Boolean = false,
        upcomingIndex: Int = -1
    ): AlternatingLyricsState {
        if (lines.isEmpty()) {
            return AlternatingLyricsState(
                slot1Line = null,
                isSlot1Active = false,
                slot2Line = null,
                isSlot2Active = false
            )
        }

        // When counting down into a verse/chorus from intro or instrumental break:
        // Always place the upcoming line in Slot 1 (Top Line) and the following line in Slot 2 (Bottom Line)
        // so the countdown sits cleanly above the top line without obstruction!
        if (isCountingDown && upcomingIndex in lines.indices) {
            return AlternatingLyricsState(
                slot1Line = lines[upcomingIndex],
                isSlot1Active = true,
                slot2Line = lines.getOrNull(upcomingIndex + 1),
                isSlot2Active = false
            )
        }

        val clampedIndex = activeIndex.coerceIn(0, lines.lastIndex)
        val isTopActive = (clampedIndex % 2 == 0)

        val slot1Line: LyricLine?
        val slot2Line: LyricLine?
        val isSlot1Active: Boolean
        val isSlot2Active: Boolean

        if (isTopActive) {
            // Even index (0, 2, 4...): Sing Top Line, Bottom Line is Next
            slot1Line = lines.getOrNull(clampedIndex)
            slot2Line = lines.getOrNull(clampedIndex + 1)
            isSlot1Active = true
            isSlot2Active = false
        } else {
            // Odd index (1, 3, 5...): Sing Bottom Line, Top Line immediately changes to Next
            slot1Line = lines.getOrNull(clampedIndex + 1)
            slot2Line = lines.getOrNull(clampedIndex)
            isSlot1Active = false
            isSlot2Active = true
        }

        return AlternatingLyricsState(
            slot1Line = slot1Line,
            isSlot1Active = isSlot1Active,
            slot2Line = slot2Line,
            isSlot2Active = isSlot2Active
        )
    }
}

/**
 * State representing a single physical slot in the Rotating Carousel.
 *
 * @param line The LyricLine currently assigned to this slot (null if past end of song).
 * @param isActive True if this slot is currently the active singing line.
 * @param relativeDistance Relative chronological distance from the active line:
 *                         0 = currently singing (Active)
 *                         1 = immediate next line (+1)
 *                         2 = second upcoming line (+2)
 *                         3 = third upcoming line (+3)
 */
data class RotatingSlotState(
    val line: LyricLine?,
    val isActive: Boolean,
    val relativeDistance: Int
)

typealias FourLineSlotState = RotatingSlotState

/**
 * State representing the visible slots in Portrait Mode (Adaptive 4 or 3 Slot Carousel).
 */
data class AdaptiveLyricsState(
    val slotCount: Int, // 3 or 4
    val slots: List<RotatingSlotState>,
    val activeIndex: Int
) {
    // Backwards-compatible convenience accessors for 4-slot callers/tests:
    val slot1: RotatingSlotState get() = slots.getOrElse(0) { RotatingSlotState(null, false, 0) }
    val slot2: RotatingSlotState get() = slots.getOrElse(1) { RotatingSlotState(null, false, 1) }
    val slot3: RotatingSlotState get() = slots.getOrElse(2) { RotatingSlotState(null, false, 2) }
    val slot4: RotatingSlotState get() = slots.getOrElse(3) { RotatingSlotState(null, false, 3) }
}

typealias FourLineLyricsState = AdaptiveLyricsState

/**
 * Mathematical resolver for Portrait Mode: Adaptive 4-or-3 Slot Circular Ring Buffer.
 *
 * Rules:
 * - Default: 4 lines whenever possible.
 * - When sentences are long (> 30 characters or > 6 words in the active window):
 *   gracefully adapts to 3 lines, giving each line 33% more vertical space and 2-line wrapping room.
 * - Fixed physical slots rotate sequentially: activeSlot = activeIndex % slotCount.
 * - When a line finishes singing, its slot immediately flips to pre-load the next upcoming line.
 *
 * Universal Mathematical formula for slot `s` (where s in 0 until slotCount):
 *   relativeDistance = (s - (activeIndex % slotCount) + slotCount) % slotCount
 *   lineIndex = activeIndex + relativeDistance
 *   line = lines.getOrNull(lineIndex)
 *   isActive = (relativeDistance == 0)
 */
object FourLineLyricsResolver {
    /**
     * Inspects active line and upcoming preview lines.
     * Returns true if sentences are long and need adjusting to 3 lines with 2-line wrapping.
     */
    fun shouldAdjustTo3Lines(lines: List<LyricLine>, activeIndex: Int): Boolean {
        if (lines.isEmpty()) return false
        val clampedIndex = activeIndex.coerceIn(0, lines.lastIndex)
        // Inspect active line and next 2 upcoming lines
        val window = (0..2).mapNotNull { offset -> lines.getOrNull(clampedIndex + offset) }
        return window.any { line ->
            line.text.length > 30 || line.text.trim().split(Regex("\\s+")).size > 6
        }
    }

    fun resolve(lines: List<LyricLine>, activeIndex: Int, forceSlotCount: Int? = null): AdaptiveLyricsState {
        val slotCount = forceSlotCount ?: if (shouldAdjustTo3Lines(lines, activeIndex)) 3 else 4
        if (lines.isEmpty()) {
            val emptySlots = (0 until slotCount).map { i ->
                RotatingSlotState(null, false, i)
            }
            return AdaptiveLyricsState(slotCount, emptySlots, activeIndex)
        }

        val clampedIndex = activeIndex.coerceIn(0, lines.lastIndex)
        val activeSlot = clampedIndex % slotCount

        val slots = (0 until slotCount).map { slotIndex ->
            val relativeDistance = (slotIndex - activeSlot + slotCount) % slotCount
            val targetLineIndex = clampedIndex + relativeDistance
            val targetLine = lines.getOrNull(targetLineIndex)
            RotatingSlotState(
                line = targetLine,
                isActive = (relativeDistance == 0),
                relativeDistance = relativeDistance
            )
        }

        return AdaptiveLyricsState(
            slotCount = slotCount,
            slots = slots,
            activeIndex = clampedIndex
        )
    }
}

/**
 * Adaptive Karaoke Lyrics Display:
 * - Portrait Mode: Adaptive 4-or-3 Slot Circular Ring Buffer (Rotating Waterfall Carousel)
 *   with tight cohesive line spacing and automatic overlap prevention.
 * - Landscape Mode: 2-Line Alternating Ping-Pong Teleprompter optimized for wide displays.
 *
 * Smooth fade transitions when slots update.
 * 100% transparent background for video backgrounds (BGV).
 */
@Composable
fun KaraokeRollingLyricsView(
    lines: List<LyricLine>,
    activeLyricIndex: Int,
    currentPositionMs: Long,
    onSeekToLine: (LyricLine) -> Unit,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    lyricSettings: LyricSettings = LyricSettings(),
    lyricFontFamily: FontFamily = RadioCanadaFontFamily,
    countdownStep: Int = -1,
    countdownManager: KaraokeCountdownManager? = null,
    upcomingLyricIndex: Int = -1,
    isDuetBattle: Boolean = false,
    duetSinger1Name: String = "Singer 1",
    duetSinger2Name: String = "Singer 2",
    isLyricScrimEnabled: Boolean = false
) {
    val typo = KaraokeTheme.typography
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isTv = KaraokeTheme.deviceType == DeviceType.TV ||
            DeviceClassification.detectDeviceType(context, configuration) == DeviceType.TV ||
            configuration.screenHeightDp >= 500 ||
            (context.packageManager != null && !context.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) && configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
    val configuredSize = if (isLandscape) lyricSettings.fontSizeLandscape.sp else lyricSettings.fontSizePortrait.sp
    val upcomingFontSize = (configuredSize.value * 0.85f).sp
    val upcomingFontWeight = typo.upcomingLyrics.fontWeight ?: FontWeight.SemiBold

    if (lines.isEmpty()) {
        val emptyActiveFontSize = if (isTv && isLandscape) {
            (configuredSize.value * 1.60f).coerceIn(74f, 160f).sp
        } else {
            configuredSize
        }
        val emptyUpcomingFontSize = (emptyActiveFontSize.value * 0.85f).sp
        val emptyOutline = if (isTv) (lyricSettings.outlineThickness * 1.35f).coerceIn(5f, 16f) else lyricSettings.outlineThickness
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 6.dp)
            ) {
                KaraokeLyricLineView(
                    line = LyricLine(0L, "Waiting for song..."),
                    currentPositionMs = currentPositionMs,
                    isActive = false,
                    fontSize = emptyUpcomingFontSize,
                    fontWeight = upcomingFontWeight,
                    fontFamily = lyricFontFamily,
                    outlineThickness = emptyOutline
                )
                KaraokeLyricLineView(
                    line = LyricLine(0L, "Select or dial a song to begin"),
                    currentPositionMs = currentPositionMs,
                    isActive = false,
                    fontSize = (emptyUpcomingFontSize.value * 0.75f).sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = lyricFontFamily,
                    outlineThickness = emptyOutline
                )
            }
        }
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        val displayLines = remember(lines) {
            com.example.midikaraokeplayer.lyrics.LyricSentenceCaseFormatter.formatLines(lines)
        }
        if (isLandscape) {
            LandscapeTwoLineLyrics(
                lines = displayLines,
                activeLyricIndex = activeLyricIndex,
                currentPositionMs = currentPositionMs,
                onSeekToLine = onSeekToLine,
                modifier = Modifier.fillMaxSize(),
                lyricSettings = lyricSettings,
                lyricFontFamily = lyricFontFamily,
                configuredSize = configuredSize,
                typo = typo,
                isTv = isTv,
                countdownStep = countdownStep,
                countdownManager = countdownManager,
                upcomingLyricIndex = upcomingLyricIndex,
                isDuetBattle = isDuetBattle,
                duetSinger1Name = duetSinger1Name,
                duetSinger2Name = duetSinger2Name,
                isLyricScrimEnabled = isLyricScrimEnabled
            )
        } else {
            PortraitAdaptiveLyrics(
                lines = displayLines,
                activeLyricIndex = activeLyricIndex,
                currentPositionMs = currentPositionMs,
                onSeekToLine = onSeekToLine,
                modifier = Modifier.fillMaxSize(),
                lyricSettings = lyricSettings,
                lyricFontFamily = lyricFontFamily,
                configuredSize = configuredSize,
                typo = typo,
                countdownStep = countdownStep,
                countdownManager = countdownManager,
                upcomingLyricIndex = upcomingLyricIndex,
                isDuetBattle = isDuetBattle,
                duetSinger1Name = duetSinger1Name,
                duetSinger2Name = duetSinger2Name,
                isLyricScrimEnabled = isLyricScrimEnabled
            )
        }
    }
}

/**
 * Portrait Adaptive Lyrics (4 lines default, adjusts to 3 when sentences are long):
 * - Active Slot rotates sequentially: Slot 1 -> Slot 2 -> Slot 3 -> (Slot 4) -> Slot 1...
 * - When a slot finishes singing, it immediately flips to load the next upcoming line ahead of time.
 * - Tight, cohesive line spacing (6dp-8dp) centered cleanly on stage.
 * - When sentences are long, adjusts to 3 lines with 2-line wrapping to prevent word truncation.
 */
@Composable
private fun PortraitAdaptiveLyrics(
    lines: List<LyricLine>,
    activeLyricIndex: Int,
    currentPositionMs: Long,
    onSeekToLine: (LyricLine) -> Unit,
    modifier: Modifier = Modifier,
    lyricSettings: LyricSettings,
    lyricFontFamily: FontFamily,
    configuredSize: TextUnit,
    typo: KaraokeTypography,
    countdownStep: Int = -1,
    countdownManager: KaraokeCountdownManager? = null,
    upcomingLyricIndex: Int = -1,
    isDuetBattle: Boolean = false,
    duetSinger1Name: String = "Singer 1",
    duetSinger2Name: String = "Singer 2",
    isLyricScrimEnabled: Boolean = false
) {
    val adaptiveState = remember(lines, activeLyricIndex) {
        FourLineLyricsResolver.resolve(lines, activeLyricIndex)
    }

    val slotCount = adaptiveState.slotCount
    val is3LineMode = (slotCount == 3)
    val maxTextLines = if (is3LineMode) 2 else 1

    val activeFontWeight = typo.activeLyrics.fontWeight ?: FontWeight.Bold
    val upcomingFontWeight = typo.upcomingLyrics.fontWeight ?: FontWeight.SemiBold

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val availableHeight = maxHeight
        // Compute safe non-overlapping font ceiling based on available portrait stage height:
        // In 4-line mode, 4 single-line slots + 6dp gaps fit cleanly up to (availableHeight - 36dp) / 5.4f
        // In 3-line mode (with potential 2-line wrap), fit cleanly up to (availableHeight - 30dp) / 6.2f
        val safeStageHeight = (availableHeight.value - 32f).coerceAtLeast(120f)
        val heightBasedMax = if (is3LineMode) {
            (safeStageHeight / 5.8f).coerceIn(22f, 38f)
        } else {
            (safeStageHeight / 5.2f).coerceIn(24f, 44f)
        }
        val actualActiveFontSize = configuredSize.value.coerceIn(22f, heightBasedMax).sp
        val actualUpcomingFontSize = (actualActiveFontSize.value * 0.90f).sp

        // Helper to compute visual styling based on chronological distance (0 = active, 1 = +1, 2 = +2, 3 = +3)
        fun getSlotStyle(distance: Int): Triple<TextUnit, FontWeight, Float> {
            return when (distance) {
                0 -> Triple(actualActiveFontSize, activeFontWeight, 1.0f)
                1 -> Triple(actualUpcomingFontSize, upcomingFontWeight, 0.96f)
                2 -> Triple((actualUpcomingFontSize.value * 0.95f).sp, FontWeight.SemiBold, 0.86f)
                else -> Triple((actualUpcomingFontSize.value * 0.90f).sp, FontWeight.Medium, 0.72f)
            }
        }

        // TIGHT, COHESIVE LINE SPACING:
        // Centered cleanly in the middle of the portrait video stage.
        // Optional Feathered Lyric Contrast Scrim (active only when explicitly toggled on):
        val hasAnyLyrics = adaptiveState.slots.any { it.line != null && it.line.text.isNotEmpty() }
        if (isLyricScrimEnabled && hasAnyLyrics) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )
                    .heightIn(min = (actualActiveFontSize.value * (slotCount + 1)).dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (is3LineMode) 8.dp else 6.dp)
        ) {
            val targetUpcomingLine = lines.getOrNull(upcomingLyricIndex)
            adaptiveState.slots.forEach { slot ->
                val (fontSize, fontWeight, alpha) = getSlotStyle(slot.relativeDistance)
                val isCountdownTarget = countdownStep in 0..4 && targetUpcomingLine != null && slot.line == targetUpcomingLine
                PortraitLyricSlot(
                    slot = slot,
                    currentPositionMs = currentPositionMs,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    alpha = alpha,
                    fontFamily = lyricFontFamily,
                    lyricSettings = lyricSettings,
                    onSeekToLine = onSeekToLine,
                    maxLines = maxTextLines,
                    countdownStep = if (isCountdownTarget) countdownStep else null,
                    countdownManager = if (isCountdownTarget) countdownManager else null,
                    allLines = lines,
                    isDuetBattle = isDuetBattle,
                    duetSinger1Name = duetSinger1Name,
                    duetSinger2Name = duetSinger2Name
                )
            }
        }
    }
}

/**
 * Individual isolated slot in the Portrait Teleprompter.
 */
@Composable
private fun PortraitLyricSlot(
    slot: RotatingSlotState,
    currentPositionMs: Long,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    alpha: Float,
    fontFamily: FontFamily,
    lyricSettings: LyricSettings,
    onSeekToLine: (LyricLine) -> Unit,
    maxLines: Int,
    countdownStep: Int? = null,
    countdownManager: KaraokeCountdownManager? = null,
    allLines: List<LyricLine> = emptyList(),
    isDuetBattle: Boolean = false,
    duetSinger1Name: String = "Singer 1",
    duetSinger2Name: String = "Singer 2",
    modifier: Modifier = Modifier
) {
    val minSlotHeight = (fontSize.value * 1.25f).dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minSlotHeight),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = slot.line,
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
            },
            label = "PortraitLyricSlotTransition"
        ) { targetLine ->
            if (targetLine != null && targetLine.text.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            onSeekToLine(targetLine)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val targetLineIdx = allLines.indexOfFirst { it.timestampMs == targetLine.timestampMs && it.text == targetLine.text }
                        .let { if (it >= 0) it else allLines.indexOfFirst { l -> l.text == targetLine.text } }
                        .coerceAtLeast(0)
                    KaraokeLyricLineView(
                        line = targetLine,
                        currentPositionMs = currentPositionMs,
                        isActive = slot.isActive,
                        isPast = false,
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                        activeColor = lyricSettings.highlightColor,
                        singingLetterColor = Color(0xFF2979FF),
                        inactiveColor = TextWhite,
                        inactiveAlpha = alpha,
                        textAlign = TextAlign.Center,
                        maxLines = maxLines,
                        fontFamily = fontFamily,
                        outlineThickness = lyricSettings.outlineThickness,
                        countdownStep = countdownStep,
                        countdownManager = countdownManager,
                        isDuetBattle = isDuetBattle,
                        duetLineIndex = targetLineIdx,
                        allLines = allLines,
                        singer1Name = duetSinger1Name,
                        singer2Name = duetSinger2Name
                    )
                }
            } else {
                // Invisible placeholder keeping slot balanced
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = minSlotHeight))
            }
        }
    }
}

/**
 * Landscape Mode: Prominent 2-Line Alternating Ping-Pong Teleprompter.
 */
@Composable
private fun LandscapeTwoLineLyrics(
    lines: List<LyricLine>,
    activeLyricIndex: Int,
    currentPositionMs: Long,
    onSeekToLine: (LyricLine) -> Unit,
    modifier: Modifier = Modifier,
    lyricSettings: LyricSettings,
    lyricFontFamily: FontFamily,
    configuredSize: TextUnit,
    typo: KaraokeTypography,
    isTv: Boolean,
    countdownStep: Int = -1,
    countdownManager: KaraokeCountdownManager? = null,
    upcomingLyricIndex: Int = -1,
    isDuetBattle: Boolean = false,
    duetSinger1Name: String = "Singer 1",
    duetSinger2Name: String = "Singer 2",
    isLyricScrimEnabled: Boolean = false
) {
    // Android TV 10-foot viewing scale:
    // When rendered on Android TV, scale up 2-line lyrics by 1.60x so they are bold, prominent, and legible from across the room.
    // On phones in landscape, keep exact configuredSize (default 48sp) as the user confirmed it is "fit and good".
    val activeFontSize = if (isTv) {
        (configuredSize.value * 1.60f).coerceIn(74f, 160f).sp
    } else {
        configuredSize
    }
    val upcomingFontSize = (activeFontSize.value * 0.85f).sp
    val activeFontWeight = typo.activeLyrics.fontWeight ?: FontWeight.Bold
    val upcomingFontWeight = typo.upcomingLyrics.fontWeight ?: FontWeight.SemiBold
    val effectiveOutline = if (isTv) {
        (lyricSettings.outlineThickness * 1.35f).coerceIn(5f, 16f)
    } else {
        lyricSettings.outlineThickness
    }
    val slotMinHeight = if (isTv) 96.dp else 56.dp
    val lineSpacing = if (isTv) 10.dp else 6.dp

    // Resolve the exact alternating 2-line ping-pong state
    val isCountingDown = countdownStep in 0..4
    val state = remember(lines, activeLyricIndex, isCountingDown, upcomingLyricIndex) {
        AlternatingLyricsResolver.resolve(
            lines = lines,
            activeIndex = activeLyricIndex,
            isCountingDown = isCountingDown,
            upcomingIndex = upcomingLyricIndex
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Optional Feathered Lyric Contrast Scrim (active only when explicitly toggled on):
        // Soft feathered gradient backing ensuring 100% lyric legibility over high-brightness or white video scenes
        val hasActiveLyrics = (state.slot1Line != null && state.slot1Line.text.isNotEmpty()) ||
                (state.slot2Line != null && state.slot2Line.text.isNotEmpty())
        if (isLyricScrimEnabled && hasActiveLyrics) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTv) 16.dp else 8.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )
                    .heightIn(min = (slotMinHeight * 2) + lineSpacing + 28.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTv) 32.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(lineSpacing)
        ) {
            // Position 1 (Slot 1 - Top Line)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = slotMinHeight),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = state.slot1Line,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                    },
                    label = "LyricSlot1Transition"
                ) { targetLine ->
                    if (targetLine != null && targetLine.text.isNotEmpty()) {
                        val isActive = state.isSlot1Active
                        val fontSize = if (isActive) activeFontSize else upcomingFontSize
                        val fontWeight = if (isActive) activeFontWeight else upcomingFontWeight

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    onSeekToLine(targetLine)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val targetLineIdx = lines.indexOfFirst { it.timestampMs == targetLine.timestampMs && it.text == targetLine.text }
                                .let { if (it >= 0) it else lines.indexOfFirst { l -> l.text == targetLine.text } }
                                .coerceAtLeast(0)
                            KaraokeLyricLineView(
                                line = targetLine,
                                currentPositionMs = currentPositionMs,
                                isActive = isActive,
                                isPast = false,
                                fontSize = fontSize,
                                fontWeight = fontWeight,
                                activeColor = lyricSettings.highlightColor,
                                singingLetterColor = Color(0xFF2979FF),
                                inactiveColor = TextWhite,
                                inactiveAlpha = 1.0f,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                fontFamily = lyricFontFamily,
                                outlineThickness = effectiveOutline,
                                countdownStep = if (isCountingDown) countdownStep else null,
                                countdownManager = if (isCountingDown) countdownManager else null,
                                isDuetBattle = isDuetBattle,
                                duetLineIndex = targetLineIdx,
                                allLines = lines,
                                singer1Name = duetSinger1Name,
                                singer2Name = duetSinger2Name
                            )
                        }
                    } else {
                        // Empty spacer maintaining 2-line layout balance
                        Box(modifier = Modifier.heightIn(min = slotMinHeight))
                    }
                }
            }

            // Position 2 (Slot 2 - Bottom Line)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = slotMinHeight),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = state.slot2Line,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                    },
                    label = "LyricSlot2Transition"
                ) { targetLine ->
                    if (targetLine != null && targetLine.text.isNotEmpty()) {
                        val isActive = state.isSlot2Active
                        val fontSize = if (isActive) activeFontSize else upcomingFontSize
                        val fontWeight = if (isActive) activeFontWeight else upcomingFontWeight

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    onSeekToLine(targetLine)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val targetLineIdx = lines.indexOfFirst { it.timestampMs == targetLine.timestampMs && it.text == targetLine.text }
                                .let { if (it >= 0) it else lines.indexOfFirst { l -> l.text == targetLine.text } }
                                .coerceAtLeast(0)
                            KaraokeLyricLineView(
                                line = targetLine,
                                currentPositionMs = currentPositionMs,
                                isActive = isActive,
                                isPast = false,
                                fontSize = fontSize,
                                fontWeight = fontWeight,
                                activeColor = lyricSettings.highlightColor,
                                singingLetterColor = Color(0xFF2979FF),
                                inactiveColor = TextWhite,
                                inactiveAlpha = 1.0f,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                fontFamily = lyricFontFamily,
                                outlineThickness = effectiveOutline,
                                isDuetBattle = isDuetBattle,
                                duetLineIndex = targetLineIdx,
                                allLines = lines,
                                singer1Name = duetSinger1Name,
                                singer2Name = duetSinger2Name
                            )
                        }
                    } else {
                        // Empty spacer maintaining 2-line layout balance
                        Box(modifier = Modifier.heightIn(min = slotMinHeight))
                    }
                }
            }
        }
    }
}

