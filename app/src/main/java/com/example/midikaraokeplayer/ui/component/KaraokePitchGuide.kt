package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.player.MelodyNote
import com.example.midikaraokeplayer.player.MidiMelodyExtractor
import com.example.midikaraokeplayer.player.PitchResult
import kotlin.math.abs

/**
 * Historical pitch sample for flowing vocal tracer tail.
 */
private data class PitchTrailPoint(
    val timeMs: Long,
    val normalizedPitch: Float,
    val isMatch: Boolean,
    val hasTarget: Boolean,
)

/**
 * Sleek, high-precision Live Vocal Pitch Visualizer Ribbon.
 *
 * Visual System:
 * 1. Target melody note blocks scroll smoothly from right to left toward the singing playhead cursor.
 * 2. Real-time singer pitch orb tracks vocal pitch against target note.
 * 3. Color feedback:
 *    - PITCH MATCH: Electric Neon Green (#00E676) orb + glowing halo + green cursor + match badge.
 *    - PITCH MISMATCH (Off-Pitch): Vivid Neon Red (#FF3B30) orb + red warning halo + red deviation ray + mismatch badge.
 *    - FREE SINGING (No active note): Electric Sky Cyan (#00D9FF) orb.
 * 4. Flowing historical vocal pitch trail behind the singer cursor (Green for match, Red for mismatch).
 */
@Composable
fun KaraokePitchGuide(
    melodyNotes: List<MelodyNote>,
    currentPositionMs: Long,
    singerPitch: PitchResult?,
    isPlaying: Boolean,
    isDuetBattle: Boolean = false,
    duetSinger1Name: String = "Singer 1",
    duetSinger2Name: String = "Singer 2",
    modifier: Modifier = Modifier
) {
    if (!isPlaying && melodyNotes.isEmpty() && singerPitch == null) return

    val visibleNotes = remember(melodyNotes, currentPositionMs) {
        MidiMelodyExtractor.getVisibleNotes(
            notes = melodyNotes,
            positionMs = currentPositionMs,
            pastMs = 1200L,
            futureMs = 3800L
        )
    }

    val activeNote = remember(visibleNotes, currentPositionMs) {
        // 1. Current note being played
        visibleNotes.firstOrNull { (currentPositionMs in it.startMs..it.endMs) }
            // 2. Or note within singing latch window (+/- 350ms) to bridge syllable gaps
            ?: visibleNotes.firstOrNull { (currentPositionMs in (it.startMs - 250L)..(it.endMs + 350L)) }
            // 3. Or nearest active melody note within 800ms
            ?: visibleNotes.minByOrNull { minOf(abs(it.startMs - currentPositionMs), abs(it.endMs - currentPositionMs)) }
                ?.takeIf { minOf(abs(it.startMs - currentPositionMs), abs(it.endMs - currentPositionMs)) <= 800L }
    }

    // Determine if singer is on-pitch (+/- 1.35 semitones tolerance)
    val isPitchMatch = remember(singerPitch, activeNote) {
        if (singerPitch == null) false
        else if (activeNote != null) abs(singerPitch.midiNote - activeNote.noteNumber) <= 1.35f
        else true // Free singing mode when no target note is active
    }

    // Dynamic pitch note range centered around active melody
    val centerPitch = remember(visibleNotes, activeNote, singerPitch) {
        activeNote?.noteNumber ?: visibleNotes.firstOrNull()?.noteNumber ?: singerPitch?.midiNote?.toInt() ?: 60
    }
    val minPitch = centerPitch - 12 // 1 octave below
    val maxPitch = centerPitch + 12 // 1 octave above
    val pitchSpan = (maxPitch - minPitch).coerceAtLeast(12)

    // Flowing vocal tracer trail
    val pitchTrail = remember { mutableStateListOf<PitchTrailPoint>() }

    LaunchedEffect(currentPositionMs, singerPitch) {
        if (singerPitch != null && singerPitch.frequencyHz >= 55f) {
            val norm = ((singerPitch.midiNote - minPitch) / pitchSpan.toFloat()).coerceIn(0f, 1f)
            pitchTrail.add(
                PitchTrailPoint(
                    timeMs = currentPositionMs,
                    normalizedPitch = norm,
                    isMatch = isPitchMatch,
                    hasTarget = activeNote != null
                )
            )
            // Keep recent trail (~1200ms)
            while (pitchTrail.size > 24 || (pitchTrail.isNotEmpty() && currentPositionMs - pitchTrail.first().timeMs > 1400L)) {
                pitchTrail.removeAt(0)
            }
        } else {
            // Trim old points when silent
            if (pitchTrail.isNotEmpty() && currentPositionMs - pitchTrail.last().timeMs > 600L) {
                pitchTrail.clear()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(Color(0xE60D1726), RoundedCornerShape(10.dp))
            .border(1.2.dp, Color(0x664A6382), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height

            val cursorRatio = 0.25f
            val cursorX = canvasWidth * cursorRatio
            val windowPastMs = 1200f
            val windowFutureMs = 3800f
            val totalWindowMs = windowPastMs + windowFutureMs

            // 1. Subtle octave grid guide lines
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            val lineCount = 3
            for (i in 1..lineCount) {
                val y = canvasHeight * (i.toFloat() / (lineCount + 1))
                drawLine(
                    color = Color(0x1FFFFFFF),
                    start = Offset(0f, y),
                    end = Offset(canvasWidth, y),
                    strokeWidth = 1f,
                    pathEffect = dashEffect
                )
            }

            // 2. Playhead cursor vertical line
            val cursorColor = when {
                singerPitch != null && isPitchMatch -> Color(0xFF00E676) // Vivid Green
                singerPitch != null -> Color(0xFFFF3B30) // Vivid Red when singer is off-pitch!
                else -> Color(0x8800D9FF) // Cyan playhead when singer is silent
            }
            drawLine(
                color = cursorColor,
                start = Offset(cursorX, 0f),
                end = Offset(cursorX, canvasHeight),
                strokeWidth = if (singerPitch != null) 2.5f else 1.5f
            )

            // 3. Draw Target Melody Note Blocks
            var activeTargetY = -1f
            for (note in visibleNotes) {
                val timeOffsetMs = note.startMs - currentPositionMs
                val noteStartX = cursorX + (timeOffsetMs / totalWindowMs) * canvasWidth
                val noteDurationMs = note.durationMs.toFloat()
                val noteWidth = ((noteDurationMs / totalWindowMs) * canvasWidth).coerceAtLeast(8f)

                val normalizedPitch = (note.noteNumber - minPitch).toFloat() / pitchSpan.toFloat()
                val noteY = canvasHeight - (normalizedPitch * (canvasHeight - 16f) + 8f)

                val isCurrentTarget = activeNote?.startMs == note.startMs
                if (isCurrentTarget) {
                    activeTargetY = noteY
                }

                val blockColor = when {
                    isCurrentTarget && isPitchMatch -> Color(0xFF00E676) // Neon Green Hit
                    isCurrentTarget -> Color(0xFF00D9FF) // Active Target Cyan
                    else -> Color(0xFF2C4A70) // Future/Past melody note
                }

                drawRoundRect(
                    color = blockColor,
                    topLeft = Offset(noteStartX, noteY - 5f),
                    size = Size(noteWidth, 10f),
                    cornerRadius = CornerRadius(5f, 5f)
                )

                if (isCurrentTarget) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(noteStartX, noteY - 5f),
                        size = Size(noteWidth, 10f),
                        cornerRadius = CornerRadius(5f, 5f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8f)
                    )
                }
            }

            // 4. Draw Flowing Historical Pitch Trail behind cursor
            if (pitchTrail.size > 1) {
                for (i in 0 until pitchTrail.size - 1) {
                    val p1 = pitchTrail[i]
                    val p2 = pitchTrail[i + 1]

                    val age1 = (currentPositionMs - p1.timeMs).toFloat().coerceAtLeast(0f)
                    val age2 = (currentPositionMs - p2.timeMs).toFloat().coerceAtLeast(0f)

                    val x1 = cursorX - (age1 / totalWindowMs) * canvasWidth
                    val x2 = cursorX - (age2 / totalWindowMs) * canvasWidth

                    if (x1 < 0f && x2 < 0f) continue

                    val y1 = canvasHeight - (p1.normalizedPitch * (canvasHeight - 16f) + 8f)
                    val y2 = canvasHeight - (p2.normalizedPitch * (canvasHeight - 16f) + 8f)

                    val trailColor = if (p2.isMatch) Color(0xFF00E676) else Color(0xFFFF3B30)

                    val alphaFactor = (1f - (age2 / windowPastMs)).coerceIn(0.1f, 0.9f)
                    drawLine(
                        color = trailColor.copy(alpha = alphaFactor * 0.75f),
                        start = Offset(x1.coerceAtLeast(0f), y1),
                        end = Offset(x2.coerceAtLeast(0f), y2),
                        strokeWidth = 3.5f
                    )
                }
            }

            // 5. Draw Live Singer Pitch Orb & Match / Mismatch Indicators
            if (singerPitch != null && singerPitch.frequencyHz >= 55f) {
                val singerNormPitch = ((singerPitch.midiNote - minPitch) / pitchSpan.toFloat()).coerceIn(0f, 1f)
                val singerY = canvasHeight - (singerNormPitch * (canvasHeight - 16f) + 8f)

                if (isDuetBattle) {
                    // Dual Orbs: Singer 1 Cyan (#00F5FF) and Singer 2 Gold (#FFD700)
                    val s1Color = Color(0xFF00F5FF)
                    val s2Color = Color(0xFFFFD700)

                    // Singer 1 Cyan Orb (Offset left by 6px)
                    drawCircle(color = s1Color.copy(alpha = 0.35f), radius = 13f, center = Offset(cursorX - 6f, singerY))
                    drawCircle(color = s1Color, radius = 5.5f, center = Offset(cursorX - 6f, singerY))
                    drawCircle(color = Color.White, radius = 2.2f, center = Offset(cursorX - 6f, singerY))

                    // Singer 2 Gold Orb (Offset right by 6px)
                    drawCircle(color = s2Color.copy(alpha = 0.35f), radius = 13f, center = Offset(cursorX + 6f, singerY))
                    drawCircle(color = s2Color, radius = 5.5f, center = Offset(cursorX + 6f, singerY))
                    drawCircle(color = Color.White, radius = 2.2f, center = Offset(cursorX + 6f, singerY))
                } else {
                    val orbColor = if (activeNote == null) Color(0xFF00D9FF) else if (isPitchMatch) Color(0xFF00E676) else Color(0xFFFF3B30)

                    // If mismatching an active target note, draw vertical deviation guide ray
                    if (!isPitchMatch && activeTargetY > 0f) {
                        val rayColor = Color(0xFFFF3B30).copy(alpha = 0.85f)
                        val guideDash = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                        drawLine(
                            color = rayColor,
                            start = Offset(cursorX, singerY),
                            end = Offset(cursorX, activeTargetY),
                            strokeWidth = 2.5f,
                            pathEffect = guideDash
                        )

                        // Target alignment pip
                        drawCircle(
                            color = Color(0xFFFF3B30),
                            radius = 4f,
                            center = Offset(cursorX, activeTargetY)
                        )
                    }

                    // Outer ambient glow
                    drawCircle(
                        color = orbColor.copy(alpha = 0.40f),
                        radius = if (isPitchMatch) 14f else 12f,
                        center = Offset(cursorX, singerY)
                    )

                    // Secondary intense pulse ring
                    drawCircle(
                        color = orbColor.copy(alpha = 0.80f),
                        radius = if (isPitchMatch) 8.5f else 7.5f,
                        center = Offset(cursorX, singerY)
                    )

                    // Solid center orb
                    drawCircle(
                        color = orbColor,
                        radius = 5.5f,
                        center = Offset(cursorX, singerY)
                    )

                    // Hot white sparkle core
                    drawCircle(
                        color = Color.White,
                        radius = 2.5f,
                        center = Offset(cursorX, singerY)
                    )
                }
            }
        }

        // Status Badges: Target Note vs Singer Live Pitch
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 6.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (activeNote != null) {
                Text(
                    text = "TARGET: ${activeNote.noteName}",
                    color = Color(0xFF00D9FF),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            if (singerPitch != null) {
                val statusText: String
                val statusColor: Color

                if (activeNote == null) {
                    statusText = "● VOICE: ${singerPitch.noteName}"
                    statusColor = Color(0xFF00D9FF)
                } else if (isPitchMatch) {
                    statusText = "● MATCH! (${singerPitch.noteName})"
                    statusColor = Color(0xFF00E676) // Vivid Green
                } else {
                    val targetInfo = " (Need ${activeNote.noteName})"
                    statusText = "● MISMATCH: ${singerPitch.noteName}$targetInfo"
                    statusColor = Color(0xFFFF3B30) // Vivid Red
                }

                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            } else {
                Text(
                    text = if (activeNote != null) "(Sing!)" else "🎤 PITCH GUIDE READY",
                    color = Color(0x9900D9FF),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
