package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.RadioCanadaFontFamily
import com.example.midikaraokeplayer.ui.theme.TextWhite
import java.util.Locale
import kotlin.math.round

/**
 * Outline Thickness Dialog matching Image 2 reference design.
 * Adjusts lyric stroke width from 2.0 to 12.0 with a high-fidelity live preview.
 * Fully scroll-safe and compact so it fits cleanly on all devices.
 */
@Composable
fun LyricOutlineThicknessDialog(
    initialThickness: Float,
    highlightColor: Color = Color(0xFF0000FF),
    fontFamily: FontFamily = RadioCanadaFontFamily,
    fontSize: Int = 30,
    onThicknessSaved: (Float) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var thickness by remember { mutableFloatStateOf(initialThickness.coerceIn(2.0f, 12.0f)) }
    val scrollState = rememberScrollState()

    val lyricDropShadow = Shadow(
        color = Color.Black.copy(alpha = 0.95f),
        offset = Offset(3f, 4f),
        blurRadius = 8f
    )

    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF373B4D), // Soft slate background matching reference
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Title (Warm gold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Outline Thickness",
                        color = Color(0xFFFFD54F),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Range: 2.0 - 12.0",
                        color = Color(0xFFFFE082),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Cyan Number Display (e.g. 6.0 px)
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = String.format(Locale.ROOT, "%.1f", thickness),
                        color = NeonCyan,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "px",
                        color = NeonCyan.copy(alpha = 0.7f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                // Custom Styled Slider matching Image 2
                Slider(
                    value = thickness,
                    onValueChange = { thickness = (round(it * 10f) / 10f).coerceIn(2.0f, 12.0f) },
                    valueRange = 2.0f..12.0f,
                    steps = 19, // 0.5 increments (2.0, 2.5, 3.0 ... 12.0)
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = Color(0xFFFFE082),
                        activeTickColor = Color.White.copy(alpha = 0.6f),
                        inactiveTickColor = Color.Black.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // High-Fidelity Live Preview matching KaraokeLyricLineView exactly
                val activeFontSize = fontSize.coerceIn(18, 32).sp
                val upcomingFontSize = (activeFontSize.value * 0.84f).sp

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
                        .padding(vertical = 12.dp, horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // 1. Active Singing Line Preview (Black stroke + White contour + Highlight Fill + Drop Shadow)
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Sample Lyric Preview",
                                color = Color.Black,
                                fontSize = activeFontSize,
                                fontWeight = FontWeight.Bold,
                                fontFamily = fontFamily,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    color = Color.Black,
                                    drawStyle = Stroke(width = thickness, join = StrokeJoin.Round),
                                    shadow = lyricDropShadow
                                )
                            )
                            Text(
                                text = "Sample Lyric Preview",
                                color = Color.White,
                                fontSize = activeFontSize,
                                fontWeight = FontWeight.Bold,
                                fontFamily = fontFamily,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    color = Color.White,
                                    drawStyle = Stroke(width = thickness * 0.5f, join = StrokeJoin.Round)
                                )
                            )
                            Text(
                                text = "Sample Lyric Preview",
                                color = highlightColor,
                                fontSize = activeFontSize,
                                fontWeight = FontWeight.Bold,
                                fontFamily = fontFamily,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    color = highlightColor,
                                    drawStyle = Fill,
                                    shadow = lyricDropShadow
                                )
                            )
                        }

                        // 2. Inactive Line Preview (Black stroke + White Fill + Drop Shadow)
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Next upcoming lyric line",
                                color = Color.Black,
                                fontSize = upcomingFontSize,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = fontFamily,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    color = Color.Black,
                                    drawStyle = Stroke(width = thickness, join = StrokeJoin.Round),
                                    shadow = lyricDropShadow
                                )
                            )
                            Text(
                                text = "Next upcoming lyric line",
                                color = TextWhite,
                                fontSize = upcomingFontSize,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = fontFamily,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    color = TextWhite,
                                    drawStyle = Fill,
                                    shadow = lyricDropShadow
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Actions: Cancel and Save (Cyan text)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismissRequest,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Cancel",
                            color = NeonCyan,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            onThicknessSaved(thickness)
                            onDismissRequest()
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Save",
                            color = NeonCyan,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
