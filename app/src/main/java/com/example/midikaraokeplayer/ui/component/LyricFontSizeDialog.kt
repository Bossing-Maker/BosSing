package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.RadioCanadaFontFamily
import com.example.midikaraokeplayer.ui.theme.TextWhite

/**
 * Compact, responsive Lyric Font Size Dialog.
 * Fits comfortably on all screen sizes with vertical scroll support so buttons are never cut off.
 * Adjusts Portrait (20-120) and Landscape (20-150) font sizes with a clean tabbed slider and live outlined preview.
 */
@Composable
fun LyricFontSizeDialog(
    initialPortraitSize: Int,
    initialLandscapeSize: Int,
    fontFamily: FontFamily = RadioCanadaFontFamily,
    outlineThickness: Float = 6.0f,
    highlightColor: Color = Color(0xFF0000FF),
    onSizesSaved: (portrait: Int, landscape: Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var portraitSize by remember { mutableIntStateOf(initialPortraitSize.coerceIn(20, 120)) }
    var landscapeSize by remember { mutableIntStateOf(initialLandscapeSize.coerceIn(20, 150)) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Portrait, 1: Landscape
    val scrollState = rememberScrollState()

    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF373B4D), // Soft modern slate card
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
                // Header Row: Title & Range Indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lyric Font Size",
                        color = Color(0xFFFFD54F),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (selectedTab == 0) "Range: 20-120" else "Range: 20-150",
                        color = Color(0xFFFFE082),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Compact Tab Selector for Portrait vs Landscape
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selectedTab == 0) NeonCyan.copy(alpha = 0.25f) else Color.Transparent)
                            .clickable { selectedTab = 0 }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Portrait ($portraitSize)",
                            color = if (selectedTab == 0) NeonCyan else TextWhite.copy(alpha = 0.7f),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selectedTab == 1) NeonCyan.copy(alpha = 0.25f) else Color.Transparent)
                            .clickable { selectedTab = 1 }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Landscape ($landscapeSize)",
                            color = if (selectedTab == 1) NeonCyan else TextWhite.copy(alpha = 0.7f),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val currentActiveSize = if (selectedTab == 0) portraitSize else landscapeSize

                // Compact Cyan Number Display
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = currentActiveSize.toString(),
                        color = NeonCyan,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "sp",
                        color = NeonCyan.copy(alpha = 0.7f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                // Slider matching Image 2 style
                if (selectedTab == 0) {
                    Slider(
                        value = portraitSize.toFloat(),
                        onValueChange = { portraitSize = it.toInt().coerceIn(20, 120) },
                        valueRange = 20f..120f,
                        steps = 99,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonCyan,
                            activeTrackColor = NeonCyan,
                            inactiveTrackColor = Color(0xFFFFE082)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    )
                } else {
                    Slider(
                        value = landscapeSize.toFloat(),
                        onValueChange = { landscapeSize = it.toInt().coerceIn(20, 150) },
                        valueRange = 20f..150f,
                        steps = 129,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonCyan,
                            activeTrackColor = NeonCyan,
                            inactiveTrackColor = Color(0xFFFFE082)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val lyricDropShadow = Shadow(
                    color = Color.Black.copy(alpha = 0.95f),
                    offset = Offset(3f, 4f),
                    blurRadius = 8f
                )

                // High-Fidelity Live Preview of Scaled Text with Outline & Drop Shadow
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .background(Color.Black.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val previewFontSize = if (selectedTab == 0) {
                        currentActiveSize.coerceIn(16, 42).sp
                    } else {
                        (currentActiveSize * 0.70f).coerceIn(20f, 48f).sp
                    }
                    val strokeOuter = outlineThickness
                    val strokeInner = strokeOuter * 0.5f

                    Box(contentAlignment = Alignment.Center) {
                        // Layer 1: Solid Black Outer Stroke
                        Text(
                            text = "Sample Lyric Aa 123",
                            color = Color.Black,
                            fontSize = previewFontSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = Color.Black,
                                drawStyle = Stroke(width = strokeOuter, join = StrokeJoin.Round),
                                shadow = lyricDropShadow
                            )
                        )
                        // Layer 2: White Inner Contour
                        Text(
                            text = "Sample Lyric Aa 123",
                            color = Color.White,
                            fontSize = previewFontSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = Color.White,
                                drawStyle = Stroke(width = strokeInner, join = StrokeJoin.Round)
                            )
                        )
                        // Layer 3: Sung Highlight Fill
                        Text(
                            text = "Sample Lyric Aa 123",
                            color = highlightColor,
                            fontSize = previewFontSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = highlightColor,
                                drawStyle = Fill,
                                shadow = lyricDropShadow
                            )
                        )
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
                            onSizesSaved(portraitSize, landscapeSize)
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
