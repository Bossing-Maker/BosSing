package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.model.LiveReaction
import kotlin.math.PI
import kotlin.math.sin

/**
 * Phase 24: Live Floating Reactions TV Screen Overlay.
 *
 * Renders real-time crowd emoji particles floating gracefully upward on the right side
 * of the screen without obstructing central lyrics, plus a dynamic Combo Multiplier badge.
 */
@Composable
fun KaraokeLiveReactionsOverlay(
    reactions: List<LiveReaction>,
    comboCount: Int,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidthPx = constraints.maxWidth.toFloat()
        val totalHeightPx = constraints.maxHeight.toFloat()

        // 1. Floating Reaction Particles
        reactions.forEach { reaction ->
            key(reaction.id) {
                SingleFloatingReactionParticle(
                    reaction = reaction,
                    totalWidthPx = totalWidthPx,
                    totalHeightPx = totalHeightPx
                )
            }
        }

        // 2. Crowd Hype Combo Multiplier Badge
        AnimatedVisibility(
            visible = comboCount >= 3,
            enter = fadeIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + scaleIn(),
            exit = fadeOut(tween(300)) + scaleOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 28.dp, bottom = 44.dp)
        ) {
            val scaleAnim by animateFloatAsState(
                targetValue = if (comboCount % 2 == 0) 1.08f else 1.0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy),
                label = "comboScale"
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .scale(scaleAnim)
                    .shadow(16.dp, RoundedCornerShape(16.dp), spotColor = Color(0xFFFF9100))
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFD50000),
                                Color(0xFFFF6D00),
                                Color(0xFFFFD600)
                            )
                        ),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .border(1.5.dp, Color(0xFFFFFFFF), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (comboCount >= 15) "🌟" else "🔥",
                    fontSize = 20.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$comboCount" + "x HYPE!",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

@Composable
private fun SingleFloatingReactionParticle(
    reaction: LiveReaction,
    totalWidthPx: Float,
    totalHeightPx: Float
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(reaction.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 2400,
                easing = LinearEasing
            )
        )
    }

    val frac = progress.value

    // Calculate alpha: fade-in during 0..0.15, stay solid, then fade out during 0.70..1.0
    val alpha = when {
        frac < 0.15f -> (frac / 0.15f).coerceIn(0f, 1f)
        frac > 0.70f -> (1f - (frac - 0.70f) / 0.30f).coerceIn(0f, 1f)
        else -> 1f
    }

    // Pop-in scale bounce
    val scale = when {
        frac < 0.15f -> 0.4f + (frac / 0.15f) * 0.85f // 0.4 -> 1.25
        frac < 0.30f -> 1.25f - ((frac - 0.15f) / 0.15f) * 0.25f // 1.25 -> 1.0
        else -> 1.0f + (frac - 0.30f) * 0.2f // slow grow
    }

    // Horizontal placement and gentle sinusoidal sway
    val baseX = totalWidthPx * reaction.startXFraction
    val swayX = sin(frac * 3f * PI.toFloat()) * 26f
    val currentX = (baseX + swayX).coerceIn(40f, totalWidthPx - 100f)

    // Vertical translation floating upward
    val startY = totalHeightPx * 0.85f
    val currentY = startY - (frac * totalHeightPx * 0.65f)

    Box(
        modifier = Modifier
            .offset { IntOffset(currentX.toInt(), currentY.toInt()) }
            .alpha(alpha)
            .scale(scale)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = reaction.emoji,
                fontSize = 40.sp,
                modifier = Modifier.shadow(8.dp, spotColor = Color(0xFF00F5A0))
            )

            if (!reaction.senderName.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .background(
                            color = Color(0xDD0E1424),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .border(1.dp, Color(0xFF00BFFF), RoundedCornerShape(10.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = reaction.senderName,
                        color = Color(0xFF00F5A0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp
                    )
                }
            }
        }
    }
}
