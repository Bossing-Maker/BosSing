package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily

/**
 * Phase 50: 🎤 "Get Ready / On-Deck" Next Singer Stage Alert (Arcade Videoke Style).
 *
 * Appears dynamically when the active song passes 85% completion, alerting the room
 * and upcoming singer to grab the microphone ahead of time.
 */
@Composable
fun BoxScope.KaraokeUpNextAlertBanner(
    nextSong: SongItem?,
    isVisible: Boolean,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isVisible && nextSong != null,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = tween(450, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(350)),
        exit = slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(400, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(300)),
        modifier = modifier
            .align(Alignment.TopCenter)
            .padding(
                top = if (isLandscape) 52.dp else 44.dp,
                start = 16.dp,
                end = 16.dp
            )
    ) {
        if (nextSong != null) {
            val hasSinger = !nextSong.reservedBy.isNullOrBlank()
            val singerName = nextSong.reservedBy?.trim() ?: ""

            // Glowing arcade border gradient
            val borderBrush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFFFFD700), // Gold
                    Color(0xFF00E5FF), // Cyan
                    Color(0xFFFF4081), // Pink
                    Color(0xFFFFD700)
                )
            )

            // Deep glassmorphic pill background
            val bgBrush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xF20B1326),
                    Color(0xF8111D38),
                    Color(0xF20B1326)
                )
            )

            Box(
                modifier = Modifier
                    .shadow(16.dp, RoundedCornerShape(22.dp), spotColor = Color(0xFF00E5FF))
                    .clip(RoundedCornerShape(22.dp))
                    .background(bgBrush)
                    .border(1.5.dp, borderBrush, RoundedCornerShape(22.dp))
                    .padding(horizontal = if (isLandscape) 18.dp else 12.dp, vertical = if (isLandscape) 8.dp else 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Pulsing Microphone / On-Deck Badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFFFD700), Color(0xFFFF9100))
                                )
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🎤 UP NEXT",
                            color = Color(0xFF0B101C),
                            fontSize = if (isLandscape) 11.sp else 9.5.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = PoppinsFontFamily
                        )
                    }

                    // Singer & Song Details
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 2.dp)
                    ) {
                        if (hasSinger) {
                            Text(
                                text = singerName,
                                color = Color(0xFFFFD700),
                                fontSize = if (isLandscape) 13.5.sp else 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = PoppinsFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "—",
                                color = Color(0xFF8F9CAE),
                                fontSize = if (isLandscape) 13.sp else 11.sp,
                                fontWeight = FontWeight.Normal
                            )
                        }

                        Text(
                            text = "'${nextSong.title}'",
                            color = Color.White,
                            fontSize = if (isLandscape) 13.5.sp else 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PoppinsFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Prompt Badge: "Grab the Mic! 🌟"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF102A24))
                            .border(1.dp, Color(0xFF00E676).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 7.dp, vertical = 2.5.dp)
                    ) {
                        Text(
                            text = "🌟 Grab the mic!",
                            color = Color(0xFF00E676),
                            fontSize = if (isLandscape) 10.5.sp else 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PoppinsFontFamily
                        )
                    }
                }
            }
        }
    }
}
