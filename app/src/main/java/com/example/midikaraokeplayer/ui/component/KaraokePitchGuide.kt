package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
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
import java.util.Locale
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
    micPeakLevel: Float = 0f,
    micRmsLevel: Float = 0f,
    micStatus: String = "ACTIVE",
    battleS1VoicedFrames: Int = 0,
    battleS1MatchedFrames: Int = 0,
    battleS1Score: Int = 0,
    battleS2VoicedFrames: Int = 0,
    battleS2MatchedFrames: Int = 0,
    battleS2Score: Int = 0,
    currentSingerTurn: String = "SINGER_1",
    pitchFlow: StateFlow<PitchResult?>? = null,
    micLevelFlow: StateFlow<Float>? = null,
    micRmsFlow: StateFlow<Float>? = null,
    isMicRunningProvider: (() -> Boolean)? = null,
    modifier: Modifier = Modifier
) {
    val activeSingerPitch = if (pitchFlow != null) pitchFlow.collectAsState().value else singerPitch
    val activeMicPeakLevel = if (micLevelFlow != null) micLevelFlow.collectAsState().value else micPeakLevel
    val activeMicRmsLevel = if (micRmsFlow != null) micRmsFlow.collectAsState().value else micRmsLevel

    val activeMicStatus = if (isMicRunningProvider != null) {
        if (isMicRunningProvider()) (if (activeMicPeakLevel > 0.0005f) "ACTIVE" else "NO INPUT") else "OFF"
    } else {
        micStatus
    }

    var isDiagOpen by rememberSaveable { mutableStateOf(false) }

    var lastValidPitch by remember { mutableStateOf<PitchResult?>(null) }
    var lastValidTimestampStr by remember { mutableStateOf("") }
    var lastValidTimeMs by remember { mutableLongStateOf(0L) }
    var displayTimestamp by remember { mutableStateOf("") }

    var uiMicPeak by remember { mutableFloatStateOf(0f) }
    var uiMicRms by remember { mutableFloatStateOf(0f) }
    var uiMicStatus by remember { mutableStateOf("ACTIVE") }
    var uiSingerPitch by remember { mutableStateOf<PitchResult?>(null) }
    var uiS1Voiced by remember { mutableIntStateOf(0) }
    var uiS1Matched by remember { mutableIntStateOf(0) }
    var uiS1Score by remember { mutableIntStateOf(0) }
    var uiS2Voiced by remember { mutableIntStateOf(0) }
    var uiS2Matched by remember { mutableIntStateOf(0) }
    var uiS2Score by remember { mutableIntStateOf(0) }
    var uiTurn by remember { mutableStateOf("SINGER_1") }

    LaunchedEffect(activeSingerPitch) {
        val currentPitch = activeSingerPitch
        if (currentPitch != null && currentPitch.frequencyHz >= 55f) {
            val now = System.currentTimeMillis()
            lastValidPitch = currentPitch
            lastValidTimeMs = SystemClock.elapsedRealtime()
            lastValidTimestampStr = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(now))
        }
    }

    LaunchedEffect(isDiagOpen) {
        if (isDiagOpen) {
            while (true) {
                displayTimestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
                uiMicPeak = activeMicPeakLevel
                uiMicRms = activeMicRmsLevel
                uiMicStatus = activeMicStatus
                uiSingerPitch = activeSingerPitch
                uiS1Voiced = battleS1VoicedFrames
                uiS1Matched = battleS1MatchedFrames
                uiS1Score = battleS1Score
                uiS2Voiced = battleS2VoicedFrames
                uiS2Matched = battleS2MatchedFrames
                uiS2Score = battleS2Score
                uiTurn = currentSingerTurn
                delay(500L) // 500 ms throttled UI refresh loop for human observation
            }
        }
    }

    val visibleNotes = remember(melodyNotes, currentPositionMs) {
        MidiMelodyExtractor.getVisibleNotes(
            notes = melodyNotes,
            positionMs = currentPositionMs,
            pastMs = 1200L,
            futureMs = 3800L
        )
    }

    val activeNote = remember(visibleNotes, currentPositionMs, isPlaying) {
        if (!isPlaying) {
            null // Suspend target note matching when playback is paused!
        } else {
            // 1. Current note being played
            visibleNotes.firstOrNull { (currentPositionMs in it.startMs..it.endMs) }
                // 2. Or note within singing latch window (+/- 350ms) to bridge syllable gaps
                ?: visibleNotes.firstOrNull { (currentPositionMs in (it.startMs - 250L)..(it.endMs + 350L)) }
                // 3. Or nearest active melody note within 800ms
                ?: visibleNotes.minByOrNull { minOf(abs(it.startMs - currentPositionMs), abs(it.endMs - currentPositionMs)) }
                    ?.takeIf { minOf(abs(it.startMs - currentPositionMs), abs(it.endMs - currentPositionMs)) <= 800L }
        }
    }

    // Determine if singer is on-pitch (+/- 1.35 semitones tolerance)
    val isPitchMatch = remember(activeSingerPitch, activeNote) {
        val currentPitch = activeSingerPitch
        if (currentPitch == null) false
        else if (activeNote != null) abs(currentPitch.midiNote - activeNote.noteNumber) <= 1.35f
        else true // Free singing mode when no target note is active
    }

    // Dynamic pitch note range centered around active melody
    val centerPitch = remember(visibleNotes, activeNote, activeSingerPitch) {
        activeNote?.noteNumber ?: visibleNotes.firstOrNull()?.noteNumber ?: activeSingerPitch?.midiNote?.toInt() ?: 60
    }
    val minPitch = centerPitch - 12 // 1 octave below
    val maxPitch = centerPitch + 12 // 1 octave above
    val pitchSpan = (maxPitch - minPitch).coerceAtLeast(12)

    // Flowing vocal tracer trail
    val pitchTrail = remember { mutableStateListOf<PitchTrailPoint>() }

    LaunchedEffect(currentPositionMs, activeSingerPitch) {
        val currentPitch = activeSingerPitch
        if (currentPitch != null && currentPitch.frequencyHz >= 55f) {
            val norm = ((currentPitch.midiNote - minPitch) / pitchSpan.toFloat()).coerceIn(0f, 1f)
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
            val currentPitchSnap = activeSingerPitch
            val cursorColor = when {
                currentPitchSnap != null && isPitchMatch -> Color(0xFF00E676) // Vivid Green
                currentPitchSnap != null -> Color(0xFFFF3B30) // Vivid Red when singer is off-pitch!
                else -> Color(0x8800D9FF) // Cyan playhead when singer is silent
            }
            drawLine(
                color = cursorColor,
                start = Offset(cursorX, 0f),
                end = Offset(cursorX, canvasHeight),
                strokeWidth = if (currentPitchSnap != null) 2.5f else 1.5f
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
            if (currentPitchSnap != null && currentPitchSnap.frequencyHz >= 55f) {
                val singerNormPitch = ((currentPitchSnap.midiNote - minPitch) / pitchSpan.toFloat()).coerceIn(0f, 1f)
                val singerY = canvasHeight - (singerNormPitch * (canvasHeight - 16f) + 8f)

                if (isDuetBattle) {
                    // Dual Orbs: Singer 1 Cyan Blue (#00F5FF) and Singer 2 Neon Red (#FF1744)
                    val s1Color = Color(0xFF00F5FF)
                    val s2Color = Color(0xFFFF1744)

                    // Target deviation guide ray if pitch mismatch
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
                        drawCircle(
                            color = Color(0xFFFF3B30),
                            radius = 4f,
                            center = Offset(cursorX, activeTargetY)
                        )
                    }

                    // Singer 1 Cyan Orb (Offset left by 7px) with ambient glow & hot core
                    drawCircle(color = s1Color.copy(alpha = if (isPitchMatch) 0.50f else 0.25f), radius = 14f, center = Offset(cursorX - 7f, singerY))
                    drawCircle(color = s1Color.copy(alpha = 0.85f), radius = 8.5f, center = Offset(cursorX - 7f, singerY))
                    drawCircle(color = s1Color, radius = 5.5f, center = Offset(cursorX - 7f, singerY))
                    drawCircle(color = Color.White, radius = 2.2f, center = Offset(cursorX - 7f, singerY))

                    // Singer 2 Neon Red Orb (Offset right by 7px) with ambient glow & hot core
                    drawCircle(color = s2Color.copy(alpha = if (isPitchMatch) 0.50f else 0.25f), radius = 14f, center = Offset(cursorX + 7f, singerY))
                    drawCircle(color = s2Color.copy(alpha = 0.85f), radius = 8.5f, center = Offset(cursorX + 7f, singerY))
                    drawCircle(color = s2Color, radius = 5.5f, center = Offset(cursorX + 7f, singerY))
                    drawCircle(color = Color.White, radius = 2.2f, center = Offset(cursorX + 7f, singerY))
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

            val badgePitch = activeSingerPitch
            if (badgePitch != null) {
                val statusText: String
                val statusColor: Color

                if (!isPlaying) {
                    statusText = "● PAUSED (${badgePitch.noteName})"
                    statusColor = Color(0xFF00D9FF) // Cyan neutral when paused
                } else if (activeNote == null) {
                    statusText = "● VOICE: ${badgePitch.noteName}"
                    statusColor = Color(0xFF00D9FF)
                } else if (isPitchMatch) {
                    statusText = "● MATCH! (${badgePitch.noteName})"
                    statusColor = Color(0xFF00E676) // Vivid Green
                } else {
                    val targetInfo = " (Need ${activeNote.noteName})"
                    statusText = "● MISMATCH: ${badgePitch.noteName}$targetInfo"
                    statusColor = Color(0xFFFF3B30) // Vivid Red
                }

                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            } else {
                val idleStatus = when {
                    !isPlaying -> "🎤 PAUSED"
                    activeNote != null -> "● WAITING"
                    else -> "🎤 PITCH GUIDE READY"
                }
                Text(
                    text = idleStatus,
                    color = Color(0xAA00D9FF),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Diagnostic Overlay Toggle Chip: [ 🐛 DIAG ]
            Text(
                text = if (isDiagOpen) "🐛 DIAG ▲" else "🐛 DIAG ▼",
                color = if (isDiagOpen) Color(0xFF00F5FF) else Color(0xAA8F9CAE),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isDiagOpen) Color(0x4400F5FF) else Color(0x221E293B))
                    .border(0.8.dp, if (isDiagOpen) Color(0xFF00F5FF) else Color(0x448F9CAE), RoundedCornerShape(4.dp))
                    .clickable { isDiagOpen = !isDiagOpen }
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }

        // Live Pitch Diagnostic Monitor Overlay Panel
        if (isDiagOpen) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(bottom = 58.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xF0080E1A))
                    .border(1.2.dp, Color(0xFF00F5FF), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "🐛 LIVE PITCH DIAGNOSTICS",
                                color = Color(0xFF00F5FF),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (displayTimestamp.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "@ $displayTimestamp",
                                    color = Color(0xAA8F9CAE),
                                    fontSize = 8.5.sp
                                )
                            }
                        }

                        Text(
                            text = "✕ CLOSE",
                            color = Color(0xFFFF5252),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { isDiagOpen = false }
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Section 1: MIC & INPUT
                        Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                            Text("🎙️ MIC: $uiMicStatus", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            Text("PEAK: ${"%.4f".format(Locale.US, uiMicPeak)}", color = Color(0xFF00E676), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("RMS:  ${"%.5f".format(Locale.US, uiMicRms)}", color = Color(0xFF00D9FF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(2.5.dp))
                                    .background(Color(0xFF1E293B))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(uiMicPeak.coerceIn(0.01f, 1.0f))
                                        .background(if (uiMicPeak > 0.005f) Color(0xFF00E676) else Color(0xFF64748B))
                                )
                            }
                        }

                        // Section 2: PITCH & YIN
                        val currentStatusStr = when {
                            uiMicStatus == "OFF" || uiMicStatus == "ERROR" || uiMicStatus == "NO INPUT" -> "NO INPUT"
                            uiSingerPitch != null -> "VALID"
                            uiMicRms < 0.0002f -> "SILENCE"
                            else -> "LOW CLARITY"
                        }
                        val statusColor = when (currentStatusStr) {
                            "VALID" -> Color(0xFF00E676)
                            "SILENCE" -> Color(0xFF8F9CAE)
                            "LOW CLARITY" -> Color(0xFFFFB300)
                            else -> Color(0xFFFF5252)
                        }

                        Column(modifier = Modifier.weight(1.2f).padding(horizontal = 2.dp)) {
                            Text("🎵 STATUS: $currentStatusStr", color = statusColor, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            val freqStr = uiSingerPitch?.let { "%.1f Hz (%s)".format(Locale.US, it.frequencyHz, it.noteName) } ?: "0.0 Hz (--)"
                            val clarityStr = uiSingerPitch?.let { "%.2f".format(Locale.US, it.clarity) } ?: "0.00"
                            Text("LIVE: $freqStr | CONF: $clarityStr", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)

                            val isLastValidRecent = (SystemClock.elapsedRealtime() - lastValidTimeMs) <= 2000L
                            val lastPitchText = lastValidPitch?.let {
                                "${"%.1f".format(Locale.US, it.frequencyHz)} Hz (${it.noteName}) [Conf: ${"%.2f".format(Locale.US, it.clarity)}]"
                            } ?: "None yet"
                            val lastPitchLabel = if (isLastValidRecent) "LAST VALID (2s):" else "LAST VALID:"
                            Text("$lastPitchLabel $lastPitchText", color = if (isLastValidRecent) Color(0xFF00D9FF) else Color(0xAA8F9CAE), fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                        }

                        // Section 3: DUET BATTLE
                        if (isDuetBattle) {
                            Column(modifier = Modifier.weight(1.1f).padding(start = 4.dp)) {
                                Text("⚔️ TURN: $uiTurn", color = Color(0xFFFFD700), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                Text("🩵 S1: $uiS1Score pts (v:$uiS1Voiced m:$uiS1Matched)", color = Color(0xFF00F5FF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                Text("🔴 S2: $uiS2Score pts (v:$uiS2Voiced m:$uiS2Matched)", color = Color(0xFFFF1744), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
