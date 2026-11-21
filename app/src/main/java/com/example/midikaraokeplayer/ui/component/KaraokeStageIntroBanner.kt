package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily

/**
 * Stage intro data model for visual display.
 */
data class StageIntroInfo(
    val singerName: String?,
    val songTitle: String,
    val artist: String?,
    val tagPhrase: String
)

/**
 * Phase 30: 🎙️ Stage Voice Announcer & Singer Intro Greeting Banner.
 *
 * Displays a concert stage callout on the TV screen introducing the next singer
 * during the musical song intro.
 */
@Composable
fun BoxScope.KaraokeStageIntroBanner(
    stageIntro: StageIntroInfo?,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = stageIntro != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn() + scaleIn(initialScale = 0.85f),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier
            .align(Alignment.TopCenter)
            .padding(top = if (isLandscape) 52.dp else 70.dp)
            .padding(horizontal = 24.dp)
    ) {
        if (stageIntro != null) {
            val singer = stageIntro.singerName?.trim()?.ifBlank { null }
            val hasSinger = !singer.isNullOrBlank()

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .shadow(24.dp, RoundedCornerShape(20.dp), spotColor = Color(0xFFFFD700))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1F0F08).copy(alpha = 0.96f),
                                Color(0xFF0F172A).copy(alpha = 0.96f)
                            )
                        )
                    )
                    .border(
                        BorderStroke(
                            width = 2.dp,
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFFFFD700),
                                    Color(0xFFFF4081),
                                    Color(0xFF00E5FF),
                                    Color(0xFFFFD700)
                                )
                            )
                        ),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Top Pill Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFFFF9100), Color(0xFFFFD700))
                                    )
                                )
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "🎙️ NEXT ON STAGE",
                                color = Color.Black,
                                fontSize = if (isLandscape) 11.5.sp else 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp,
                                fontFamily = PoppinsFontFamily
                            )
                        }

                        Text(
                            text = "👏 Bigyan ng mainit na palakpakan!",
                            color = Color(0xFF00E5FF),
                            fontSize = if (isLandscape) 13.sp else 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PoppinsFontFamily
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Singer Name Callout
                    Text(
                        text = if (hasSinger) "🎤 $singer" else "🎶 NOW SINGING",
                        color = Color(0xFFFFD700),
                        fontSize = if (isLandscape) 26.sp else 21.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = PoppinsFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    // Song Title & Artist
                    val artistStr = if (!stageIntro.artist.isNullOrBlank()) " • ${stageIntro.artist}" else ""
                    Text(
                        text = "${stageIntro.songTitle}$artistStr",
                        color = Color.White,
                        fontSize = if (isLandscape) 16.sp else 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PoppinsFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
