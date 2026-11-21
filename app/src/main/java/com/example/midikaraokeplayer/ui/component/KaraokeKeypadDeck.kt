package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.model.MelodyGuideMode
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.ui.theme.ButtonBgv
import com.example.midikaraokeplayer.ui.theme.ButtonCan
import com.example.midikaraokeplayer.ui.theme.ButtonCheer
import com.example.midikaraokeplayer.ui.theme.ButtonFirstRsv
import com.example.midikaraokeplayer.ui.theme.ButtonRes
import com.example.midikaraokeplayer.ui.theme.ButtonRsvList
import com.example.midikaraokeplayer.ui.theme.KaraokeTheme
import com.example.midikaraokeplayer.ui.theme.MidnightNavyButton
import com.example.midikaraokeplayer.ui.theme.MidnightNavyPanel
import com.example.midikaraokeplayer.ui.theme.MutedBorder
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.TextMuted
import com.example.midikaraokeplayer.ui.theme.TextWhite

/**
 * Midnight Navy & Neon Cyan Karaoke Keypad Deck
 * Features:
 * 1. Bottom Status Banner (Queue count & Next song title, or active dial buffer & preview).
 * 2. Tuning Row: KEY (- / +), TEM (- / +), and MEL (OFF / ON).
 * 3. Quick Transport Row: Search 🔍, Prev |◀, Pause ⏸ / Play ▶, Next ▶|, Stop ⏹.
 * 4. 4x4 Keypad Grid:
 *    - 0-9 numeric keys
 *    - CHEER (#FF1744)
 *    - RSV List (#9C27B0)
 *    - BGV (#00BFCB)
 *    - RES ||| (#39D353)
 *    - CAN (#FF9800)
 *    - < 1st RSV (#087EFF)
 */
@Composable
fun KaraokeKeypadDeck(
    dialBuffer: String = "",
    dialSongPreview: SongItem? = null,
    queueCount: Int = 0,
    nextQueuedSong: SongItem? = null,
    currentKey: Int,
    currentTempo: Int,
    isMelodyGuideOn: Boolean = false,
    melodyGuideMode: MelodyGuideMode = if (isMelodyGuideOn) MelodyGuideMode.FULL else MelodyGuideMode.OFF,
    isPlaying: Boolean,
    onDigitPress: (Char) -> Unit,
    onPlayEnterPress: () -> Unit = {},
    onRecordPress: () -> Unit = {},
    onCheerPress: () -> Unit = onRecordPress,
    isRecording: Boolean = false,
    onReservePress: () -> Unit,
    onCancelPress: () -> Unit,
    onPlayFirstReserved: () -> Unit,
    onOpenRsvList: () -> Unit,
    onBgvPress: () -> Unit,
    bgvButtonText: String = "BGV",
    onSearchPress: () -> Unit,
    onKeyChange: (Int) -> Unit,
    onTempoChange: (Int) -> Unit,
    onMelodyToggle: () -> Unit,
    onPreviousSong: () -> Unit,
    onPlayPauseToggle: () -> Unit,
    onNextSong: () -> Unit,
    onStop: () -> Unit,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val typo = KaraokeTheme.typography
    val btnShape = RoundedCornerShape(if (isCompact) 7.dp else 11.dp)
    val actionFontSize = if (isCompact) 10.sp else typo.buttonLabel.fontSize

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MidnightNavyPanel, RoundedCornerShape(if (isCompact) 12.dp else 16.dp))
            .border(BorderStroke(if (isCompact) 1.dp else 1.5.dp, MutedBorder), RoundedCornerShape(if (isCompact) 12.dp else 16.dp))
            .padding(horizontal = if (isCompact) 5.dp else 8.dp, vertical = if (isCompact) 4.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 5.dp)
    ) {
        // 1. TUNING CONTROLS ROW: [ - KEY: 0 + ]  [ - TEM: 0 + ]  [ MEL: OFF / SOFT / FULL / AUTO ]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompact) 26.dp else 34.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // KEY CAPSULE
            TuningCapsule(
                label = "KEY: ${if (currentKey > 0) "+$currentKey" else "$currentKey"}",
                borderColor = MutedBorder,
                onMinus = { onKeyChange(-1) },
                onPlus = { onKeyChange(1) },
                isCompact = isCompact,
                modifier = Modifier.weight(1.15f)
            )

            // TEMPO CAPSULE
            TuningCapsule(
                label = "TEM: ${if (currentTempo > 0) "+$currentTempo" else "$currentTempo"}",
                borderColor = MutedBorder,
                onMinus = { onTempoChange(-1) },
                onPlus = { onTempoChange(1) },
                isCompact = isCompact,
                modifier = Modifier.weight(1.15f)
            )

            // Phase 21 Option A: Multi-Level Vocal Melody Guide Toggle Pill
            val (melBorderColor, melTextColor, melLabel) = when (melodyGuideMode) {
                MelodyGuideMode.OFF -> Triple(MutedBorder, TextWhite.copy(alpha = 0.65f), "MEL: OFF")
                MelodyGuideMode.SOFT -> Triple(Color(0xFF29B6F6), Color(0xFF29B6F6), "MEL: SOFT")
                MelodyGuideMode.FULL -> Triple(Color(0xFF00E676), Color(0xFF00E676), "MEL: FULL")
                MelodyGuideMode.AUTO -> Triple(Color(0xFFFFB300), Color(0xFFFFB300), "MEL: AUTO")
            }

            // MELODY GUIDE TOGGLE PILL
            Karaoke3DButton(
                onClick = onMelodyToggle,
                borderColor = melBorderColor,
                gradientTop = MidnightNavyButton,
                gradientBottom = MidnightNavyButton,
                shape = btnShape,
                modifier = Modifier
                    .weight(1.1f)
                    .height(if (isCompact) 26.dp else 33.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (melodyGuideMode == MelodyGuideMode.AUTO) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFFB300))
                        )
                    }
                    Text(
                        text = melLabel,
                        color = melTextColor,
                        fontSize = actionFontSize,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily
                    )
                }
            }
        }

        // 2. TRANSPORT BAR (Calm Off-White / Playing Green): 🔍 |◀ ⏸ ▶| ⏹
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompact) 26.dp else 33.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val transportModifier = Modifier
                .weight(1f)
                .height(if (isCompact) 26.dp else 33.dp)

            // Search / Songbook
            TransportButton(
                icon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = Color(0xFFDDE3EE), modifier = Modifier.size(if (isCompact) 15.dp else 19.dp)) },
                onClick = onSearchPress,
                isCompact = isCompact,
                modifier = transportModifier
            )

            // Previous
            TransportButton(
                icon = { Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color(0xFFDDE3EE), modifier = Modifier.size(if (isCompact) 16.dp else 20.dp)) },
                onClick = onPreviousSong,
                isCompact = isCompact,
                modifier = transportModifier
            )

            // Pause / Play
            TransportButton(
                icon = {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = if (isPlaying) Color(0xFF00E676) else Color(0xFFDDE3EE),
                        modifier = Modifier.size(if (isCompact) 17.dp else 22.dp)
                    )
                },
                onClick = onPlayPauseToggle,
                isCompact = isCompact,
                modifier = transportModifier
            )

            // Next
            TransportButton(
                icon = { Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color(0xFFDDE3EE), modifier = Modifier.size(if (isCompact) 16.dp else 20.dp)) },
                onClick = onNextSong,
                isCompact = isCompact,
                modifier = transportModifier
            )

            // Stop
            TransportButton(
                icon = { Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color(0xFFDDE3EE), modifier = Modifier.size(if (isCompact) 16.dp else 20.dp)) },
                onClick = onStop,
                isCompact = isCompact,
                modifier = transportModifier
            )
        }

        // 3. 4x4 KEYPAD GRID (Matte Dark Tiles with Tinted Icon/Text/Border Accents - No Harsh Glare)
        val gridRowModifier = if (isCompact) {
            Modifier
                .fillMaxWidth()
                .height(44.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .weight(1f)
        }

        // ROW 1: [ 1 ] [ 2 ] [ 3 ] [ ● CHEER ]
        Row(
            modifier = gridRowModifier,
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 4.dp)
        ) {
            NumericKeyButton(digit = '1', onClick = { onDigitPress('1') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())
            NumericKeyButton(digit = '2', onClick = { onDigitPress('2') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())
            NumericKeyButton(digit = '3', onClick = { onDigitPress('3') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())
            Karaoke3DButton(
                onClick = onRecordPress,
                borderColor = if (isRecording) Color(0xFFFF1744) else ButtonCheer.copy(alpha = 0.65f),
                gradientTop = if (isRecording) Color(0xFF4A0E17) else MidnightNavyButton,
                gradientBottom = if (isRecording) Color(0xFF2E090F) else MidnightNavyButton,
                shape = btnShape,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FiberManualRecord,
                        contentDescription = null,
                        tint = if (isRecording) Color(0xFFFF1744) else ButtonCheer,
                        modifier = Modifier.size(if (isCompact) 11.dp else 13.dp)
                    )
                    Spacer(modifier = Modifier.width(if (isCompact) 2.dp else 4.dp))
                    Text(
                        text = if (isRecording) "STOP" else "REC",
                        color = if (isRecording) Color.White else ButtonCheer,
                        fontSize = if (isCompact) 9.sp else actionFontSize,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }

        // ROW 2: [ 4 ] [ 5 ] [ 6 ] [ RSV List ]
        Row(
            modifier = gridRowModifier,
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 4.dp)
        ) {
            NumericKeyButton(digit = '4', onClick = { onDigitPress('4') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())
            NumericKeyButton(digit = '5', onClick = { onDigitPress('5') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())
            NumericKeyButton(digit = '6', onClick = { onDigitPress('6') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())
            Karaoke3DButton(
                onClick = onOpenRsvList,
                borderColor = ButtonRsvList.copy(alpha = 0.65f),
                gradientTop = MidnightNavyButton,
                gradientBottom = MidnightNavyButton,
                shape = btnShape,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = ButtonRsvList,
                        modifier = Modifier.size(if (isCompact) 11.dp else 13.dp)
                    )
                    Spacer(modifier = Modifier.width(if (isCompact) 2.dp else 4.dp))
                    Text(
                        text = "RSV List",
                        color = ButtonRsvList,
                        fontSize = if (isCompact) 8.5.sp else actionFontSize,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PoppinsFontFamily,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }

        // ROW 3: [ 7 ] [ 8 ] [ 9 ] [ BGV ]
        Row(
            modifier = gridRowModifier,
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 4.dp)
        ) {
            NumericKeyButton(digit = '7', onClick = { onDigitPress('7') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())
            NumericKeyButton(digit = '8', onClick = { onDigitPress('8') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())
            NumericKeyButton(digit = '9', onClick = { onDigitPress('9') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())
            Karaoke3DButton(
                onClick = onBgvPress,
                borderColor = if (bgvButtonText == "Auto") NeonCyan.copy(alpha = 0.85f) else ButtonBgv.copy(alpha = 0.65f),
                gradientTop = MidnightNavyButton,
                gradientBottom = MidnightNavyButton,
                shape = btnShape,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = null,
                        tint = if (bgvButtonText == "Auto") NeonCyan else ButtonBgv,
                        modifier = Modifier.size(if (isCompact) 11.dp else 14.dp)
                    )
                    Spacer(modifier = Modifier.width(if (isCompact) 3.dp else 4.dp))
                    Text(
                        text = bgvButtonText,
                        color = if (bgvButtonText == "Auto") NeonCyan else ButtonBgv,
                        fontSize = if (bgvButtonText.length > 5) (actionFontSize.value - 1.5f).sp else actionFontSize,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PoppinsFontFamily,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }

        // ROW 4: [ RESERVE ] [ 0 ] [ CANCEL ] [ Priority RSV ]
        Row(
            modifier = gridRowModifier,
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 4.dp)
        ) {
            // RESERVE (Add to Queue) Button
            Karaoke3DButton(
                onClick = onReservePress,
                borderColor = ButtonRes.copy(alpha = 0.65f),
                gradientTop = MidnightNavyButton,
                gradientBottom = MidnightNavyButton,
                shape = btnShape,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = null,
                        tint = ButtonRes,
                        modifier = Modifier.size(if (isCompact) 11.dp else 13.dp)
                    )
                    Spacer(modifier = Modifier.width(if (isCompact) 2.dp else 3.dp))
                    Text(
                        text = "RESERVE",
                        color = ButtonRes,
                        fontSize = if (isCompact) 8.sp else 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PoppinsFontFamily,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }

            // 0
            NumericKeyButton(digit = '0', onClick = { onDigitPress('0') }, isCompact = isCompact, modifier = Modifier.weight(1f).fillMaxHeight())

            // CANCEL (Cancel / Backspace) Button
            Karaoke3DButton(
                onClick = onCancelPress,
                borderColor = ButtonCan.copy(alpha = 0.65f),
                gradientTop = MidnightNavyButton,
                gradientBottom = MidnightNavyButton,
                shape = btnShape,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = null,
                        tint = ButtonCan,
                        modifier = Modifier.size(if (isCompact) 10.dp else 12.dp)
                    )
                    Spacer(modifier = Modifier.width(if (isCompact) 2.dp else 3.dp))
                    Text(
                        text = "CANCEL",
                        color = ButtonCan,
                        fontSize = if (isCompact) 8.sp else 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PoppinsFontFamily,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }

            // Priority RSV (Play 1st Reserved) Button
            Karaoke3DButton(
                onClick = onPlayFirstReserved,
                borderColor = ButtonFirstRsv.copy(alpha = 0.65f),
                gradientTop = MidnightNavyButton,
                gradientBottom = MidnightNavyButton,
                shape = btnShape,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FastForward,
                        contentDescription = null,
                        tint = ButtonFirstRsv,
                        modifier = Modifier.size(if (isCompact) 10.dp else 12.dp)
                    )
                    Spacer(modifier = Modifier.width(if (isCompact) 1.5.dp else 2.5.dp))
                    Text(
                        text = "Priority RSV",
                        color = ButtonFirstRsv,
                        fontSize = if (isCompact) 7.5.sp else 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PoppinsFontFamily,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Clean tactile button with subtle press animation and muted bevel.
 */
@Composable
fun Karaoke3DButton(
    onClick: () -> Unit,
    borderColor: Color,
    gradientTop: Color,
    gradientBottom: Color,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(11.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val haptic = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else if (isFocused) 1.05f else 1.0f,
        animationSpec = tween(durationMillis = 90),
        label = "btnScale"
    )

    val elevation by animateDpAsState(
        targetValue = if (isPressed) 1.dp else if (isFocused) 6.dp else 3.dp,
        animationSpec = tween(durationMillis = 90),
        label = "btnElevation"
    )

    val currentBorderColor by animateColorAsState(
        targetValue = if (isFocused) NeonCyan else borderColor,
        animationSpec = tween(durationMillis = 100),
        label = "btnBorderColor"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = borderColor.copy(alpha = 0.2f),
                spotColor = borderColor.copy(alpha = 0.35f)
            )
            .border(
                BorderStroke(
                    width = if (isFocused) 2.dp else 1.dp,
                    color = currentBorderColor
                ),
                shape = shape
            )
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        gradientTop,
                        gradientBottom
                    )
                ),
                shape = shape
            )
            .drawBehind {
                // Subtle top bevel highlight line
                if (!isPressed) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.15f),
                        start = Offset(14f, 3f),
                        end = Offset(size.width - 14f, 3f),
                        strokeWidth = 1.5f
                    )
                }
            }
            .clickable(interactionSource = interactionSource, indication = null) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .focusable(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Midnight Navy Number Key (0–9) with white text and muted border
 */
@Composable
private fun NumericKeyButton(
    digit: Char,
    onClick: () -> Unit,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val typo = KaraokeTheme.typography
    Karaoke3DButton(
        onClick = onClick,
        borderColor = MutedBorder,
        gradientTop = MidnightNavyButton,
        gradientBottom = MidnightNavyButton,
        shape = RoundedCornerShape(if (isCompact) 7.dp else 11.dp),
        modifier = modifier
    ) {
        Text(
            text = digit.toString(),
            color = TextWhite,
            fontSize = if (isCompact) 13.sp else typo.keypadNumber.fontSize,
            fontWeight = typo.keypadNumber.fontWeight ?: FontWeight.Medium,
            fontFamily = PoppinsFontFamily,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Tuning Capsule with - and + buttons (KEY: 0 or TEM: 0)
 */
@Composable
private fun TuningCapsule(
    label: String,
    borderColor: Color = MutedBorder,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val typo = KaraokeTheme.typography

    Row(
        modifier = modifier
            .background(MidnightNavyButton, RoundedCornerShape(if (isCompact) 7.dp else 10.dp))
            .border(BorderStroke(1.dp, borderColor), RoundedCornerShape(if (isCompact) 7.dp else 10.dp))
            .padding(horizontal = if (isCompact) 2.dp else 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // - Button
        Box(
            modifier = Modifier
                .size(if (isCompact) 20.dp else 28.dp)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onMinus()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "-",
                color = TextWhite,
                fontSize = if (isCompact) 14.sp else 18.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = PoppinsFontFamily
            )
        }

        // Label
        Text(
            text = label,
            color = TextWhite,
            fontSize = if (isCompact) 9.5.sp else typo.buttonLabel.fontSize,
            fontWeight = typo.buttonLabel.fontWeight ?: FontWeight.Medium,
            fontFamily = PoppinsFontFamily,
            textAlign = TextAlign.Center
        )

        // + Button
        Box(
            modifier = Modifier
                .size(if (isCompact) 20.dp else 28.dp)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPlus()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+",
                color = TextWhite,
                fontSize = if (isCompact) 14.sp else 18.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = PoppinsFontFamily
            )
        }
    }
}

/**
 * Transport Button with Cyan border and icon
 */
@Composable
private fun TransportButton(
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Karaoke3DButton(
        onClick = onClick,
        borderColor = MutedBorder,
        gradientTop = MidnightNavyButton,
        gradientBottom = MidnightNavyButton,
        shape = RoundedCornerShape(if (isCompact) 6.dp else 9.dp),
        modifier = modifier
    ) {
        icon()
    }
}
