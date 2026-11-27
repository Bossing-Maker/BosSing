package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.NeonRed
import com.example.midikaraokeplayer.ui.theme.SoftWhite
import com.example.midikaraokeplayer.ui.theme.VividNeonGreen

/**
 * On-Stage Live Dual Health / Score Bar Overlay for Duet Vocal Battles.
 * Renders real-time score progress bars for Singer 1 (Cyan Blue) vs Singer 2 (Neon Red) with central Neon Gold VS badge.
 */
@Composable
fun KaraokeDuetBattleScoreBarOverlay(
    singer1Name: String = "Singer 1",
    singer2Name: String = "Singer 2",
    singer1Score: Int = 0,
    singer2Score: Int = 0,
    isSinger1Active: Boolean = true,
    isSinger2Active: Boolean = false,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val s1Clean = singer1Name.trim().removePrefix("🎤").removePrefix("⚔️").trim().ifBlank { "Singer 1" }
    val s2Clean = singer2Name.trim().removePrefix("🎤").removePrefix("⚔️").trim().ifBlank { "Singer 2" }

    val s1Progress = (singer1Score.coerceIn(0, 100) / 100f)
    val s2Progress = (singer2Score.coerceIn(0, 100) / 100f)

    val animatedS1Progress by animateFloatAsState(
        targetValue = s1Progress,
        animationSpec = tween(durationMillis = 300),
        label = "s1Progress"
    )
    val animatedS2Progress by animateFloatAsState(
        targetValue = s2Progress,
        animationSpec = tween(durationMillis = 300),
        label = "s2Progress"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscape) 16.dp else 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xDD0D1322))
            .border(1.dp, Color(0xFF283750), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Singer Names Header Row with Active Glow (No 0pts text!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSinger1Active) NeonCyan.copy(alpha = 0.2f) else Color.Transparent)
                        .border(if (isSinger1Active) 1.dp else 0.dp, if (isSinger1Active) NeonCyan else Color.Transparent, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    val s1ScoreLabel = if (singer1Score > 0) " • $singer1Score" else ""
                    Text(
                        text = if (isSinger1Active) "🩵 $s1Clean (SINGING)$s1ScoreLabel" else "🩵 $s1Clean$s1ScoreLabel",
                        color = if (isSinger1Active) NeonCyan else SoftWhite.copy(alpha = 0.7f),
                        fontSize = if (isLandscape) 11.sp else 9.5.sp,
                        fontWeight = if (isSinger1Active) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSinger2Active) NeonRed.copy(alpha = 0.2f) else Color.Transparent)
                        .border(if (isSinger2Active) 1.dp else 0.dp, if (isSinger2Active) NeonRed else Color.Transparent, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    val s2ScoreLabel = if (singer2Score > 0) "$singer2Score • " else ""
                    Text(
                        text = if (isSinger2Active) "$s2ScoreLabel$s2Clean (SINGING) 🔴" else "$s2ScoreLabel$s2Clean 🔴",
                        color = if (isSinger2Active) NeonRed else SoftWhite.copy(alpha = 0.7f),
                        fontSize = if (isLandscape) 11.sp else 9.5.sp,
                        fontWeight = if (isSinger2Active) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Dual Progress Bars Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Singer 1 Health Bar (Cyan)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF161E2E))
                        .border(if (isSinger1Active) 1.5.dp else 0.5.dp, if (isSinger1Active) NeonCyan else NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedS1Progress.coerceIn(0.02f, 1.0f))
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF00B4D8), NeonCyan)
                                )
                            )
                    )
                }

                // CENTRAL NEON VS BADGE
                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E283C))
                        .border(1.5.dp, NeonGold, CircleShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "⚡ VS ⚡",
                        color = NeonGold,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                // Singer 2 Health Bar (Neon Red)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF161E2E))
                        .border(if (isSinger2Active) 1.5.dp else 0.5.dp, if (isSinger2Active) NeonRed else NeonRed.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedS2Progress.coerceIn(0.02f, 1.0f))
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFFFF5252), NeonRed)
                                )
                            )
                            .align(Alignment.CenterEnd)
                    )
                }
            }
        }
    }
}

/**
 * On-Stage Live Solo Health / Score Bar Overlay.
 * Renders a sleek real-time glowing score progress bar for solo singing.
 */
@Composable
fun KaraokeSoloScoreBarOverlay(
    singerName: String = "Solo Singer",
    score: Int = 0,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cleanName = singerName.trim().removePrefix("🎤").trim().ifBlank { "Solo Singer" }
    val progress = (score.coerceIn(0, 100) / 100f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 300),
        label = "soloProgress"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscape) 16.dp else 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xDD0D1322))
            .border(1.dp, Color(0xFF283750), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header Row: Singer Name and Live Score
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "🎤 $cleanName",
                    color = NeonCyan,
                    fontSize = if (isLandscape) 11.sp else 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val scoreLabel = if (score > 0) "$score pts" else "0 pts"
                Text(
                    text = "LIVE SCORE: $scoreLabel",
                    color = if (score > 0) VividNeonGreen else SoftWhite.copy(alpha = 0.7f),
                    fontSize = if (isLandscape) 11.sp else 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Glowing Progress Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF161E2E))
                    .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress.coerceIn(0.02f, 1.0f))
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF00B4D8), NeonCyan, VividNeonGreen)
                            )
                        )
                )
            }
        }
    }
}
