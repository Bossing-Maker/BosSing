package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.model.LiveGreeting
import com.example.midikaraokeplayer.model.LiveGreetingType
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily

/**
 * Phase 29: Live On-Screen TV Greeting / Marquee Banner (Classic Videoke Feature).
 *
 * Renders an authentic commercial videoke style glowing neon ticker across the TV screen,
 * displaying greetings, dedications, and smartphone QR check-in arrival announcements sent in real time.
 */
@Composable
fun BoxScope.KaraokeLiveGreetingMarqueeBanner(
    activeGreetings: List<LiveGreeting>,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val latestGreeting = activeGreetings.lastOrNull()

    AnimatedVisibility(
        visible = latestGreeting != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(
                horizontal = if (isLandscape) 32.dp else 12.dp,
                vertical = if (isLandscape) 18.dp else 8.dp
            )
    ) {
        if (latestGreeting != null) {
            val isCheckIn = latestGreeting.type == LiveGreetingType.CHECK_IN

            val senderText = if (!latestGreeting.senderName.isNullOrBlank() && !isCheckIn) {
                "  — from ${latestGreeting.senderName.trim()} 💖"
            } else ""

            val fullMarqueeText = if (isCheckIn) {
                "${latestGreeting.message.trim()}        "
            } else {
                "💌  ${latestGreeting.message.trim()}$senderText        "
            }

            val badgeText = if (isCheckIn) "👋 WELCOME" else "💌 GREETING"

            val badgeGradient = if (isCheckIn) {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF00E676), // Vibrant Neon Emerald
                        Color(0xFF00B0FF)  // Electric Cyan
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFFB300), // Golden Warm
                        Color(0xFFFF6D00)
                    )
                )
            }

            val borderBrush = if (isCheckIn) {
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF00E676),
                        Color(0xFF00E5FF),
                        Color(0xFFFFD700),
                        Color(0xFF00E676)
                    )
                )
            } else {
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFFFD700),
                        Color(0xFFFF4081),
                        Color(0xFF00E5FF),
                        Color(0xFFFFD700)
                    )
                )
            }

            val bgColors = if (isCheckIn) {
                listOf(
                    Color(0xFF061A14).copy(alpha = 0.95f),
                    Color(0xFF0A2233).copy(alpha = 0.95f),
                    Color(0xFF061A14).copy(alpha = 0.95f)
                )
            } else {
                listOf(
                    Color(0xFF1F0A1D).copy(alpha = 0.95f),
                    Color(0xFF0F172A).copy(alpha = 0.95f),
                    Color(0xFF1F0A1D).copy(alpha = 0.95f)
                )
            }

            val spotColor = if (isCheckIn) Color(0xFF00E676) else Color(0xFFFFD700)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isLandscape) 46.dp else 40.dp)
                    .shadow(16.dp, RoundedCornerShape(24.dp), spotColor = spotColor)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.horizontalGradient(colors = bgColors))
                    .border(
                        BorderStroke(
                            width = 1.8.dp,
                            brush = borderBrush
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Left Videoke Tag Badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(badgeGradient)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = badgeText,
                            color = Color.Black,
                            fontSize = if (isLandscape) 12.sp else 10.5.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = PoppinsFontFamily,
                            letterSpacing = 1.sp
                        )
                    }

                    // Scrolling Marquee Text Content
                    Text(
                        text = fullMarqueeText,
                        color = Color.White,
                        fontSize = if (isLandscape) 16.sp else 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                velocity = if (isLandscape) 85.dp else 65.dp
                            )
                    )
                }
            }
        }
    }
}
