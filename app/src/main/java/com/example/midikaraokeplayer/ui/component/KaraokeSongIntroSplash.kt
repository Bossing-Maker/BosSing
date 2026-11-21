package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.SoftWhite

/**
 * Pure helper for calculating the introductory title/artist splash timing.
 */
object SongIntroTimingHelper {

    /**
     * Calculates the timestamp (in ms) when the song intro splash should fade out.
     *
     * @param firstLyricStartMs Timestamp in ms when the first synchronized lyric starts.
     *                          Pass Long.MAX_VALUE or -1 if the song has no lyrics.
     * @param leadTimeMs How many milliseconds before the first lyric the title should clear
     *                   (default 3000ms = 3.0 seconds ahead of singing).
     * @param minDisplayMs Minimum duration to show title even if intro is short (default 1000ms).
     * @param maxDisplayMs Maximum duration to show title if intro is very long (default 45000ms).
     */
    fun calculateCutoffMs(
        firstLyricStartMs: Long,
        leadTimeMs: Long = 3000L,
        minDisplayMs: Long = 1000L,
        maxDisplayMs: Long = 45000L
    ): Long {
        if (firstLyricStartMs <= 0L || firstLyricStartMs == Long.MAX_VALUE) {
            // Instrumental or song without lyrics: display title for 6 seconds
            return 6000L
        }
        if (firstLyricStartMs <= 3500L) {
            // Short intro: display until shortly before singing begins
            return (firstLyricStartMs - 600L).coerceAtLeast(0L)
        }
        val idealCutoff = firstLyricStartMs - leadTimeMs
        return idealCutoff.coerceAtLeast(minDisplayMs).coerceAtMost(maxDisplayMs)
    }

    /**
     * Determines whether the intro splash should currently be visible.
     */
    fun shouldShowIntro(
        isSongActive: Boolean,
        currentPositionMs: Long,
        cutoffMs: Long
    ): Boolean {
        return isSongActive && currentPositionMs in 0L..cutoffMs
    }
}

/**
 * Centered Song Title & Artist Intro Splash.
 * Displays before the singing begins during the song intro music,
 * then smoothly fades away with precise timing right before the lyrics start.
 */
@Composable
fun KaraokeSongIntroSplash(
    title: String,
    artist: String,
    isVisible: Boolean,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    singerName: String? = null
) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = com.example.midikaraokeplayer.ui.theme.KaraokeTheme.deviceType == com.example.midikaraokeplayer.ui.theme.DeviceType.TV ||
            configuration.screenHeightDp >= 500 ||
            (context.packageManager != null && !context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN) && configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)

    val titleSize = if (isTv) 52.sp else if (isLandscape) 36.sp else 26.sp
    val titleStroke = if (isTv) 11f else if (isLandscape) 8f else 6.5f
    val artistSize = if (isTv) 30.sp else if (isLandscape) 22.sp else 17.sp
    val artistStroke = if (isTv) 7.5f else if (isLandscape) 6f else 5f
    val singerSize = if (isTv) 30.sp else if (isLandscape) 22.sp else 16.sp
    val singerStroke = if (isTv) 7.5f else if (isLandscape) 6f else 5f

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(350)) + scaleIn(initialScale = 0.94f, animationSpec = tween(350)),
        exit = fadeOut(animationSpec = tween(350)) + scaleOut(targetScale = 1.04f, animationSpec = tween(350)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTv) 40.dp else if (isLandscape) 32.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 1. Song Title (Large, Bold, Centered, Outlined)
            IntroOutlinedText(
                text = title.ifBlank { "Karaoke Song" },
                textColor = SoftWhite,
                outlineColor = Color.Black,
                strokeWidth = titleStroke,
                fontSize = titleSize,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2
            )

            // 2. Artist Name (Directly beneath Title, Vivid Cyan, Outlined)
            val displayArtist = if (artist.isBlank() || artist.equals("Unknown Artist", ignoreCase = true)) {
                ""
            } else {
                artist
            }
            if (displayArtist.isNotEmpty()) {
                Box(modifier = Modifier.padding(top = if (isTv) 12.dp else if (isLandscape) 8.dp else 5.dp)) {
                    IntroOutlinedText(
                        text = displayArtist,
                        textColor = NeonCyan,
                        outlineColor = Color.Black,
                        strokeWidth = artistStroke,
                        fontSize = artistSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // 3. Phase 24: Party Singer Name Tag (Vivid Gold, Outlined)
            val cleanSinger = singerName?.trim() ?: ""
            if (cleanSinger.isNotEmpty()) {
                val formattedSinger = if (cleanSinger.startsWith("🎤 ")) cleanSinger.removePrefix("🎤 ") else cleanSinger
                Box(modifier = Modifier.padding(top = if (isTv) 14.dp else if (isLandscape) 10.dp else 6.dp)) {
                    IntroOutlinedText(
                        text = "🎤 SINGER: $formattedSinger",
                        textColor = com.example.midikaraokeplayer.ui.theme.NeonGold,
                        outlineColor = Color.Black,
                        strokeWidth = singerStroke,
                        fontSize = singerSize,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }

            // 4. Vocal Key Transpose Suggestions (Male / Female Hints)
            val keyHint = remember(artist, title) {
                com.example.midikaraokeplayer.util.SongKeyHintResolver.resolveKeyHint(artist, title)
            }
            Box(modifier = Modifier.padding(top = if (isTv) 12.dp else if (isLandscape) 8.dp else 4.dp)) {
                IntroOutlinedText(
                    text = "${keyHint.maleHintText}   |   ${keyHint.femaleHintText}",
                    textColor = com.example.midikaraokeplayer.ui.theme.VividNeonGreen,
                    outlineColor = Color.Black,
                    strokeWidth = if (isTv) 6f else 4f,
                    fontSize = if (isTv) 18.sp else if (isLandscape) 14.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun IntroOutlinedText(
    text: String,
    textColor: Color,
    outlineColor: Color,
    strokeWidth: Float,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    maxLines: Int = 2
) {
    Box(contentAlignment = Alignment.Center) {
        // Outer Stroke for 100% legibility on any background video
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = PoppinsFontFamily,
            textAlign = TextAlign.Center,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = outlineColor,
                drawStyle = Stroke(width = strokeWidth)
            )
        )
        // Inner Fill + Drop Shadow
        Text(
            text = text,
            color = textColor,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = PoppinsFontFamily,
            textAlign = TextAlign.Center,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                drawStyle = Fill,
                shadow = Shadow(
                    color = outlineColor.copy(alpha = 0.95f),
                    offset = Offset(2f, 2f),
                    blurRadius = 6f
                )
            )
        )
    }
}
