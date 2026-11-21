package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.player.PitchResult
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.SoftWhite
import com.example.midikaraokeplayer.ui.theme.VividNeonGreen

/**
 * Ultra-Minimalist Duet Battle Stage Overlay.
 *
 * Design:
 * - Top Center: Clean text header "🩵 Singer 1   VS   💛 Singer 2"
 * - Below Header: ONLY the glowing voice pitch ORB moving dynamically to live singer voice pitch!
 * - Zero boxes, zero target blocks, zero background grid lines.
 */
@Composable
fun KaraokeDuetBattleMinimalOverlay(
    singer1Name: String = "Singer 1",
    singer2Name: String = "Singer 2",
    singerPitch: PitchResult? = null,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val s1Clean = singer1Name.trim().removePrefix("🎤").removePrefix("⚔️").trim().ifBlank { "Singer 1" }
    val s2Clean = singer2Name.trim().removePrefix("🎤").removePrefix("⚔️").trim().ifBlank { "Singer 2" }

    // Pitch Range Mapping for Orb (C3=48 to C6=84)
    val pitchNorm = if (singerPitch != null && singerPitch.frequencyHz >= 55f) {
        ((singerPitch.midiNote - 48f) / 36f).coerceIn(0.05f, 0.95f)
    } else {
        0.50f
    }

    val animatedPitchNorm by animateFloatAsState(
        targetValue = pitchNorm,
        animationSpec = tween(durationMillis = 150),
        label = "pitchNorm"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = if (isLandscape) 4.dp else 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        // 1. TOP CENTER HEADER: "🩵 JUAN   VS   💛 PEDRO"
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Text(
                text = "🩵 $s1Clean",
                color = NeonCyan,
                fontSize = if (isLandscape) 14.sp else 12.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.End
            )
            Text(
                text = "  VS  ",
                color = SoftWhite.copy(alpha = 0.9f),
                fontSize = if (isLandscape) 13.sp else 11.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "💛 $s2Clean",
                color = NeonGold,
                fontSize = if (isLandscape) 14.sp else 12.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Start
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        // 2. BELOW HEADER: GLOWING VOICE PITCH ORB ONLY (Canvas without any boxes!)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isLandscape) 28.dp else 22.dp)
        ) {
            val width = size.width
            val height = size.height
            val orbX = width * animatedPitchNorm

            val orbColor = if (singerPitch != null && singerPitch.frequencyHz >= 55f) {
                VividNeonGreen
            } else {
                NeonCyan.copy(alpha = 0.6f)
            }

            if (singerPitch != null && singerPitch.frequencyHz >= 55f) {
                // Outer Glow Ring
                drawCircle(
                    color = orbColor.copy(alpha = 0.35f),
                    radius = 12f,
                    center = Offset(orbX, height / 2f)
                )
                // Pulse Ring
                drawCircle(
                    color = orbColor.copy(alpha = 0.75f),
                    radius = 7.5f,
                    center = Offset(orbX, height / 2f)
                )
                // Solid Center Orb
                drawCircle(
                    color = orbColor,
                    radius = 5.0f,
                    center = Offset(orbX, height / 2f)
                )
                // Core Sparkle
                drawCircle(
                    color = Color.White,
                    radius = 2.2f,
                    center = Offset(orbX, height / 2f)
                )
            }
        }
    }
}
