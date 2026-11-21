package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.midikaraokeplayer.player.KaraokeCountdownManager
import com.example.midikaraokeplayer.ui.theme.DeviceType
import com.example.midikaraokeplayer.ui.theme.KaraokeTheme
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.SoftWhite

/**
 * Animated Instrumental Break Badge.
 * Displayed during musical interludes and guitar solos when no singing is required.
 * Auto-scales smoothly between Android Phone (Landscape/Portrait) and 10-foot Android TV screens.
 */
@Composable
fun KaraokeInstrumentalBadge(
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    nextLyricPreview: String? = null,
    currentSinger: String? = null
) {
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    val isTv = isLandscape && (KaraokeTheme.deviceType == DeviceType.TV ||
            configuration.smallestScreenWidthDp >= 600 ||
            (context.packageManager != null && !context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)))

    val badgeCornerRadius = if (isTv) 28.dp else if (isLandscape) 18.dp else 14.dp
    val badgeBorderWidth = if (isTv) 3.5.dp else if (isLandscape) 2.dp else 1.5.dp
    val badgeShadowElevation = if (isTv) 32.dp else 16.dp
    val badgeHorizontalPadding = if (isTv) 56.dp else if (isLandscape) 28.dp else 18.dp
    val badgeVerticalPadding = if (isTv) 20.dp else if (isLandscape) 10.dp else 7.dp

    val noteFontSize = if (isTv) 46.sp else if (isLandscape) 22.sp else 16.sp
    val instrumentalFontSize = if (isTv) 40.sp else if (isLandscape) 18.sp else 13.sp
    val instrumentalLetterSpacing = if (isTv) 6.sp else if (isLandscape) 2.5.sp else 2.sp
    val noteSpacing = if (isTv) 16.dp else 8.dp

    val singerFontSize = if (isTv) 24.sp else if (isLandscape) 14.sp else 12.sp
    val singerHorizontalPadding = if (isTv) 24.dp else 14.dp
    val singerVerticalPadding = if (isTv) 8.dp else 4.dp
    val singerCornerRadius = if (isTv) 16.dp else 10.dp

    val previewFontSize = if (isTv) 24.sp else if (isLandscape) 13.sp else 11.sp
    val previewHorizontalPadding = if (isTv) 26.dp else 14.dp
    val previewVerticalPadding = if (isTv) 8.dp else 4.dp
    val previewCornerRadius = if (isTv) 14.dp else 8.dp
    val previewMarginTop = if (isTv) 16.dp else 8.dp

    val infiniteTransition = rememberInfiniteTransition(label = "InstrumentalPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Column(
        modifier = modifier.scale(pulseScale),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (!currentSinger.isNullOrBlank()) {
            val cleanSinger = currentSinger.trim()
            val formattedSinger = if (cleanSinger.startsWith("🎤 ")) cleanSinger.removePrefix("🎤 ") else cleanSinger
            Box(
                modifier = Modifier
                    .padding(bottom = if (isTv) 12.dp else 6.dp)
                    .clip(RoundedCornerShape(singerCornerRadius))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = singerHorizontalPadding, vertical = singerVerticalPadding)
            ) {
                Text(
                    text = "🎤 $formattedSinger, get ready!",
                    color = NeonGold,
                    fontSize = singerFontSize,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PoppinsFontFamily
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(badgeCornerRadius))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xF0080E1C),
                            Color(0xE013233C),
                            Color(0xF0080E1C)
                        )
                    )
                )
                .border(
                    BorderStroke(
                        width = badgeBorderWidth,
                        brush = Brush.horizontalGradient(listOf(NeonCyan, NeonGold, NeonCyan))
                    ),
                    RoundedCornerShape(badgeCornerRadius)
                )
                .shadow(badgeShadowElevation, RoundedCornerShape(badgeCornerRadius), spotColor = NeonCyan)
                .padding(
                    horizontal = badgeHorizontalPadding,
                    vertical = badgeVerticalPadding
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(noteSpacing)
            ) {
                Text(
                    text = "♪",
                    color = NeonGold,
                    fontSize = noteFontSize,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "INSTRUMENTAL",
                    color = Color.White,
                    fontSize = instrumentalFontSize,
                    fontWeight = FontWeight.Black,
                    fontFamily = PoppinsFontFamily,
                    letterSpacing = instrumentalLetterSpacing
                )
                Text(
                    text = "♪",
                    color = NeonGold,
                    fontSize = noteFontSize,
                    fontWeight = FontWeight.Black
                )
            }
        }

        if (!nextLyricPreview.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(previewMarginTop))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(previewCornerRadius))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = previewHorizontalPadding, vertical = previewVerticalPadding)
            ) {
                Text(
                    text = "Up Next: \"$nextLyricPreview\"",
                    color = SoftWhite.copy(alpha = 0.85f),
                    fontSize = previewFontSize,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = PoppinsFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * High-Impact Animated Lead-In Countdown (4, 3, 2, 1, GO!).
 *
 * Uses custom high-resolution graphics from `/sdcard/BosSing/CountDown/`:
 * - Countdown_4.png
 * - Countdown_3.png
 * - Countdown_2.png
 * - Countdown_1.png
 * - Countdown_0.png (GO!)
 */
@Composable
fun KaraokeCountdownOverlay(
    step: Int, // 4, 3, 2, 1, 0 (GO!)
    countdownManager: KaraokeCountdownManager,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    sizeDp: androidx.compose.ui.unit.Dp? = null
) {
    if (step !in 0..4) return

    val bounceScale = remember { Animatable(0.70f) }

    // Trigger bouncy pop on each countdown step transition
    LaunchedEffect(step) {
        bounceScale.snapTo(0.70f)
        bounceScale.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        )
    }

    val imageSize = sizeDp ?: if (isLandscape) {
        if (step == 0) 300.dp else 240.dp
    } else {
        if (step == 0) 200.dp else 160.dp
    }

    val shadowElevation = if (sizeDp != null) 6.dp else (if (isLandscape) 28.dp else 16.dp)

    Box(
        modifier = modifier
            .scale(bounceScale.value),
        contentAlignment = Alignment.Center
    ) {
        val customBitmap = remember(step) {
            countdownManager.getImageForStep(step)
        }

        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = if (step == 0) "GO!" else "Countdown $step",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(imageSize)
                    .shadow(shadowElevation, CircleShape, spotColor = if (step == 0) NeonGold else NeonCyan)
            )
        } else {
            // Memory-safe Vector/Text Badge fallback if bitmap decoding failed or memory is tight
            Box(
                modifier = Modifier
                    .size(imageSize)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                if (step == 0) Color(0xFFFFD700) else Color(0xFF00E5FF),
                                if (step == 0) Color(0xFFFF6D00) else Color(0xFF0055FF)
                            )
                        )
                    )
                    .border(
                        BorderStroke(2.dp, Color.White),
                        CircleShape
                    )
                    .shadow(shadowElevation, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (step == 0) "GO!" else step.toString(),
                    color = Color.White,
                    fontSize = (imageSize.value * 0.45f).sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = PoppinsFontFamily
                )
            }
        }
    }
}
