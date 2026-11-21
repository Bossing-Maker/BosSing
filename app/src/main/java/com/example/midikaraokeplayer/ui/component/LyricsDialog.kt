package com.example.midikaraokeplayer.ui.component

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.midikaraokeplayer.model.LyricsData
import com.example.midikaraokeplayer.model.LyricsSource
import com.example.midikaraokeplayer.ui.theme.KaraokeBorderNeon
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceDark
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceVariant
import com.example.midikaraokeplayer.ui.theme.LyricActiveCyan
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonPink
import com.example.midikaraokeplayer.ui.theme.NeonPurple
import com.example.midikaraokeplayer.ui.theme.TextMuted
import com.example.midikaraokeplayer.ui.theme.TextWhite

/**
 * Responsive dialog for managing synchronized karaoke lyrics (.lrc loading, timing sync offset, clearing).
 */
@Composable
fun LyricsDialog(
    lyricsData: LyricsData,
    onLoadLrcClick: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onClearLyrics: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scrollState = rememberScrollState()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = !isLandscape),
        modifier = (if (isLandscape) modifier.fillMaxWidth(0.72f) else modifier.fillMaxWidth())
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown &&
                    (keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK ||
                     keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE)) {
                    onDismiss()
                    true
                } else false
            },
        icon = if (!isLandscape) {
            {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(LyricActiveCyan.copy(alpha = 0.15f))
                        .border(1.dp, LyricActiveCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = "Karaoke Lyrics",
                        tint = LyricActiveCyan,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        } else null,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isLandscape) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = null,
                        tint = LyricActiveCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = "Karaoke Lyrics System",
                    color = TextWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isLandscape) 17.sp else 19.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(vertical = 2.dp)
            ) {
                // 1. Current Lyrics Source Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(BorderStroke(1.dp, KaraokeBorderNeon), RoundedCornerShape(12.dp)),
                    colors = CardDefaults.cardColors(containerColor = KaraokeSurfaceDark),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Lyrics,
                                contentDescription = null,
                                tint = if (lyricsData.hasLyrics) LyricActiveCyan else TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Lyrics Source",
                                color = TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = when (lyricsData.source) {
                                LyricsSource.EMBEDDED_MIDI -> "Embedded MIDI Track Lyrics"
                                LyricsSource.EXTERNAL_LRC -> "External .LRC File"
                                LyricsSource.NONE -> "No Lyrics Available"
                            },
                            color = if (lyricsData.hasLyrics) LyricActiveCyan else TextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (lyricsData.hasLyrics) {
                                "${lyricsData.lineCount} synchronized lines • Offset: ${lyricsData.offsetMs} ms"
                            } else {
                                "Select a MIDI with embedded lyrics or load an external .lrc file"
                            },
                            color = if (lyricsData.hasLyrics) NeonPurple else TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 2. Load External .LRC Button
                val lrcBtnInteraction = remember { MutableInteractionSource() }
                val isLrcBtnFocused by lrcBtnInteraction.collectIsFocusedAsState()

                Button(
                    onClick = onLoadLrcClick,
                    interactionSource = lrcBtnInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            BorderStroke(if (isLrcBtnFocused) 2.dp else 1.dp, if (isLrcBtnFocused) NeonCyan else NeonCyan.copy(alpha = 0.5f)),
                            RoundedCornerShape(10.dp)
                        ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLrcBtnFocused) NeonCyan.copy(alpha = 0.4f) else NeonCyan.copy(alpha = 0.22f),
                        contentColor = TextWhite
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (lyricsData.hasLyrics) "Load Different .LRC File" else "Load External .LRC Lyrics",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                // 3. Timing Sync Offset Controls (Visible when lyrics exist)
                if (lyricsData.hasLyrics) {
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Sync Timing Fine-Tuning:",
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onAdjustOffset(-500L) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("-500ms", fontSize = 11.sp, color = NeonCyan)
                        }

                        OutlinedButton(
                            onClick = { onAdjustOffset(-100L) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("-100ms", fontSize = 11.sp, color = NeonCyan)
                        }

                        OutlinedButton(
                            onClick = { onAdjustOffset(+100L) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("+100ms", fontSize = 11.sp, color = NeonCyan)
                        }

                        OutlinedButton(
                            onClick = { onAdjustOffset(+500L) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("+500ms", fontSize = 11.sp, color = NeonCyan)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 4. Remove / Clear Lyrics
                    val clearBtnInteraction = remember { MutableInteractionSource() }
                    val isClearBtnFocused by clearBtnInteraction.collectIsFocusedAsState()

                    OutlinedButton(
                        onClick = onClearLyrics,
                        interactionSource = clearBtnInteraction,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isClearBtnFocused) TextWhite else NeonPink,
                            containerColor = if (isClearBtnFocused) NeonPink.copy(alpha = 0.3f) else Color.Transparent
                        ),
                        border = BorderStroke(if (isClearBtnFocused) 2.dp else 1.dp, if (isClearBtnFocused) NeonPink else NeonPink.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = NeonPink,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Unload Lyrics",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Done",
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        containerColor = KaraokeSurfaceVariant,
        shape = RoundedCornerShape(16.dp)
    )
}

@androidx.compose.ui.tooling.preview.Preview(name = "Lyrics Dialog Preview", showBackground = true)
@Composable
fun LyricsDialogPreview() {
    com.example.midikaraokeplayer.ui.theme.MidiKaraokePlayerTheme {
        LyricsDialog(
            lyricsData = LyricsData(
                lines = listOf(
                    com.example.midikaraokeplayer.model.LyricLine(12000L, "First line of the song"),
                    com.example.midikaraokeplayer.model.LyricLine(15000L, "Second line of the song")
                ),
                source = LyricsSource.EXTERNAL_LRC,
                title = "Sample Karaoke Song",
                offsetMs = 0L
            ),
            onLoadLrcClick = {},
            onAdjustOffset = {},
            onClearLyrics = {},
            onDismiss = {}
        )
    }
}
