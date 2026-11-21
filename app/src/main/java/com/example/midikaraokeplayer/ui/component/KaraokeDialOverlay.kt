package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import com.example.midikaraokeplayer.ui.theme.CoolGray
import com.example.midikaraokeplayer.ui.theme.KaraokeBorderNeon
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceDark
import com.example.midikaraokeplayer.ui.theme.KaraokeTheme
import com.example.midikaraokeplayer.ui.theme.LyricActivePink
import com.example.midikaraokeplayer.ui.theme.LyricInactive
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.NeonGreen
import com.example.midikaraokeplayer.ui.theme.NeonPink
import com.example.midikaraokeplayer.ui.theme.NeonPurple
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.SoftWhite
import com.example.midikaraokeplayer.ui.theme.TextMuted

/**
 * Android TV Remote & Touch Keypad Fast Dialing HUD Overlay.
 * Appears dynamically when numeric keys (0-9) are pressed on the TV remote control or keyboard.
 * Displays large dialed digits, instant live song preview from the catalog, interactive action buttons,
 * and an automatic 5-second countdown timer for seamless hands-free song queueing or playback.
 */
@Composable
fun KaraokeDialOverlay(
    dialNumber: String,
    songPreview: SongItem?,
    isPlaying: Boolean,
    queuePosition: Int,
    countdownSeconds: Int = 5,
    maxCountdownSeconds: Int = 5,
    onPlayNow: () -> Unit,
    onReserve: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 18.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Card(
            modifier = Modifier
                .widthIn(min = 340.dp, max = 580.dp)
                .shadow(elevation = 24.dp, shape = RoundedCornerShape(22.dp), spotColor = NeonCyan),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = KaraokeSurfaceDark.copy(alpha = 0.96f)
            ),
            border = BorderStroke(
                width = 2.dp,
                brush = Brush.horizontalGradient(
                    listOf(NeonCyan, NeonPurple, NeonPink)
                )
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. Header: Title, Countdown Timer Pill & ESC hint
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "📺 REMOTE NUMBER DIAL",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.8.sp,
                            color = LyricActivePink
                        )

                        // Glowing Countdown Timer Pill
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = NeonCyan.copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "${countdownSeconds}s",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = PoppinsFontFamily,
                                    color = NeonCyan
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, KaraokeBorderNeon)
                    ) {
                        Text(
                            text = "DEL / ESC to Clear",
                            fontSize = 10.sp,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val typo = KaraokeTheme.typography

                // 2. Large Glowing Dialed Digits with leading zero styling
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.75f),
                    border = BorderStroke(1.5.dp, NeonGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val padded = dialNumber.padStart(6, '0')
                    val leadingZeroCount = 6 - dialNumber.length.coerceAtMost(6)
                    val leadingZeros = padded.take(leadingZeroCount)
                    val enteredDigits = padded.drop(leadingZeroCount)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#",
                            fontFamily = PoppinsFontFamily,
                            fontSize = typo.songNumber.fontSize,
                            fontWeight = FontWeight.Bold,
                            color = NeonGreen.copy(alpha = 0.7f),
                            letterSpacing = 2.sp
                        )
                        if (leadingZeros.isNotEmpty()) {
                            Text(
                                text = leadingZeros,
                                fontFamily = PoppinsFontFamily,
                                fontSize = typo.songNumber.fontSize,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.22f),
                                letterSpacing = 4.sp
                            )
                        }
                        Text(
                            text = enteredDigits,
                            fontFamily = PoppinsFontFamily,
                            fontSize = typo.songNumber.fontSize,
                            fontWeight = FontWeight.Bold,
                            color = NeonGreen,
                            letterSpacing = 4.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 3. Matched Song Preview Card or Search Prompt
                if (songPreview != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = NeonPurple.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = NeonGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = songPreview.title,
                                    color = SoftWhite,
                                    fontSize = typo.songTitle.fontSize,
                                    fontWeight = typo.songTitle.fontWeight ?: FontWeight.SemiBold,
                                    fontFamily = PoppinsFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                // Duration Badge (if available)
                                if (songPreview.durationFormatted.isNotBlank() && songPreview.durationFormatted != "0:00") {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color.White.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = "⏱️ ${songPreview.durationFormatted}",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = PoppinsFontFamily,
                                            color = SoftWhite,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                // Media Type Badge
                                val badgeText = when (songPreview.mediaType) {
                                    SongMediaType.CUSTOM_BLOB -> "CUSTOM BLOB"
                                    SongMediaType.MIDI -> "MIDI"
                                    SongMediaType.MP4 -> "VIDEO"
                                    SongMediaType.BOS_SING -> "SONGBOOK"
                                }
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = NeonGreen.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = badgeText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = PoppinsFontFamily,
                                        color = NeonGreen,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (songPreview.artist.isNotBlank() && songPreview.artist != "Unknown Artist") {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = songPreview.artist,
                                    color = CoolGray,
                                    fontSize = typo.artistName.fontSize,
                                    fontWeight = typo.artistName.fontWeight ?: FontWeight.Medium,
                                    fontFamily = PoppinsFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 30.dp)
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (dialNumber.length >= 4) "Song #$dialNumber not found in songbook" else "Searching song catalog for #$dialNumber...",
                            color = if (dialNumber.length >= 4) Color(0xFFFF8A80) else LyricInactive,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            fontFamily = PoppinsFontFamily,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 4. Smooth Animated Countdown Progress Bar
                val progressFraction = (countdownSeconds.toFloat() / maxCountdownSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                val animatedProgress by animateFloatAsState(
                    targetValue = progressFraction,
                    animationSpec = tween(durationMillis = 350),
                    label = "dialCountdownProgress"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedProgress)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(NeonCyan, NeonGreen)
                                )
                            )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 5. Action Buttons for TV Remote Control or Touch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Play Now Button
                    var isPlayFocused by remember { mutableStateOf(false) }
                    FilledTonalButton(
                        onClick = onPlayNow,
                        enabled = (songPreview != null),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isPlayFocused) NeonCyan else NeonCyan.copy(alpha = 0.25f),
                            contentColor = if (isPlayFocused) Color.Black else NeonCyan
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isPlayFocused = it.isFocused || it.hasFocus }
                            .border(
                                width = if (isPlayFocused) 2.dp else 0.dp,
                                color = if (isPlayFocused) NeonGold else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play Now",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "PLAY NOW",
                            fontSize = typo.buttonLabel.fontSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PoppinsFontFamily
                        )
                    }

                    // Reserve to Queue Button
                    var isReserveFocused by remember { mutableStateOf(false) }
                    FilledTonalButton(
                        onClick = onReserve,
                        enabled = (songPreview != null),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isReserveFocused) NeonGreen else NeonPurple.copy(alpha = 0.35f),
                            contentColor = if (isReserveFocused) Color.Black else NeonGreen
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isReserveFocused = it.isFocused || it.hasFocus }
                            .border(
                                width = if (isReserveFocused) 2.dp else 0.dp,
                                color = if (isReserveFocused) NeonGold else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BookmarkAdd,
                            contentDescription = "Reserve",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPlaying) "RESERVE (#$queuePosition)" else "ENTER",
                            fontSize = typo.buttonLabel.fontSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PoppinsFontFamily
                        )
                    }

                    // Cancel / Clear Button
                    var isClearFocused by remember { mutableStateOf(false) }
                    OutlinedButton(
                        onClick = onClear,
                        border = BorderStroke(
                            width = if (isClearFocused) 2.dp else 1.dp,
                            color = if (isClearFocused) NeonGold else TextMuted.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.onFocusChanged { isClearFocused = it.isFocused || it.hasFocus }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear",
                            tint = if (isClearFocused) NeonGold else TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 6. Dynamic Auto-commit / Remote Instruction Text
                val promptText = if (songPreview != null) {
                    if (isPlaying) {
                        "Auto-reserving in ${countdownSeconds}s • Press ENTER to Reserve • Press PLAY to Play Now"
                    } else {
                        "Auto-playing in ${countdownSeconds}s • Press ENTER to Play Now"
                    }
                } else {
                    "Dismissing in ${countdownSeconds}s • Press DEL to edit or ESC to cancel"
                }

                Text(
                    text = promptText,
                    fontSize = 11.sp,
                    color = if (songPreview != null) NeonCyan.copy(alpha = 0.9f) else TextMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
