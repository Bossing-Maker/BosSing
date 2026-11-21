package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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

/**
 * Minimalist Lyric Highlight Color Dialog.
 * Features 8 curated high-contrast stage presets, an interactive Rainbow Hue Slider (0°-360°),
 * non-wrapping single-line hex preview badge, and real-time outlined lyrics preview.
 */
@Composable
fun LyricHighlightColorDialog(
    initialColorHex: String,
    outlineThickness: Float = 6.0f,
    fontFamily: FontFamily = RadioCanadaFontFamily,
    fontSize: Int = 30,
    onColorSelected: (String) -> Unit,
    onDismissRequest: () -> Unit
) {
    var selectedHex by remember { mutableStateOf(initialColorHex.uppercase()) }
    var currentHue by remember { mutableFloatStateOf(hexToHue(initialColorHex)) }

    // 8 Curated Stage Presets with Classic Blue restored
    val presetColors = remember {
        listOf(
            "#0052FF", // Electric Royal Blue
            "#00E5FF", // Neon Cyan
            "#00E676", // Mint Green
            "#FFD700", // Stage Gold
            "#FF9100", // Neon Orange
            "#FF1744", // Crimson Red
            "#D500F9", // Neon Fuchsia / Magenta
            "#FFFFFF"  // Clean White
        )
    }

    val rainbowBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xFFFF0000), // Red
                Color(0xFFFF7F00), // Orange
                Color(0xFFFFFF00), // Yellow
                Color(0xFF00FF00), // Green
                Color(0xFF00FFFF), // Cyan
                Color(0xFF0052FF), // Blue
                Color(0xFF8B00FF), // Violet
                Color(0xFFFF00FF), // Magenta
                Color(0xFFFF0000)  // Red (loop)
            )
        )
    }

    val currentColor = remember(selectedHex) {
        try {
            Color(android.graphics.Color.parseColor(selectedHex))
        } catch (_: Exception) {
            Color(0xFF0052FF)
        }
    }

    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF282C3D), // Modern slate background
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header: Title and Active Color Swatch Pill (Guaranteed single line, never wraps vertically)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lyric Highlight Color",
                        color = Color(0xFFFFD54F),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 8.dp)
                    )

                    // Hex Preview Pill: Fixed single line, perfectly legible format
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.40f))
                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(currentColor)
                                .border(1.dp, if (selectedHex.equals("#FFFFFF", ignoreCase = true)) NeonCyan else Color.White, CircleShape)
                        )
                        Text(
                            text = selectedHex,
                            color = Color(0xFFFFE082),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Section 1: Stage Presets (Equally weighted row so White is never clipped on the right edge)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "STAGE PRESETS",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (hex in presetColors) {
                            val isSelected = hex.equals(selectedHex, ignoreCase = true)
                            val isWhite = hex.equals("#FFFFFF", ignoreCase = true)
                            val swatchColor = try {
                                Color(android.graphics.Color.parseColor(hex))
                            } catch (_: Exception) {
                                Color(0xFF0052FF)
                            }

                            // Distinct border colors: White gets a crisp silver outline when unselected
                            // and a vibrant Neon Cyan ring when selected to guarantee it looks 100% round.
                            val borderColor = when {
                                isSelected && isWhite -> NeonCyan
                                isSelected -> Color.White
                                isWhite -> Color(0xFFB0BEC5)
                                else -> Color.Black.copy(alpha = 0.40f)
                            }
                            val borderWidth = if (isSelected) 3.dp else 1.5.dp

                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = borderWidth,
                                            color = borderColor,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            selectedHex = hex
                                            if (!isWhite) {
                                                currentHue = hexToHue(hex)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (isWhite) Color.Black else Color.White)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 2: Interactive Rainbow Hue Slider
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "CUSTOM RAINBOW HUE",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Rainbow Track
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(rainbowBrush)
                                .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(5.dp))
                        )

                        // Slider Overlay
                        Slider(
                            value = currentHue,
                            onValueChange = { newHue ->
                                currentHue = newHue
                                selectedHex = hsvToHex(newHue)
                            },
                            valueRange = 0f..360f,
                            colors = SliderDefaults.colors(
                                thumbColor = currentColor,
                                activeTrackColor = Color.Transparent,
                                inactiveTrackColor = Color.Transparent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Section 3: Live Outlined Stage Lyric Preview
                val dropShadow = Shadow(
                    color = Color.Black.copy(alpha = 0.95f),
                    offset = Offset(3f, 4f),
                    blurRadius = 8f
                )
                val previewSize = fontSize.coerceIn(18, 30).sp
                val strokeOuter = outlineThickness
                val strokeInner = strokeOuter * 0.5f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.40f))
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        // Layer 1: Solid Black Outer Stroke
                        Text(
                            text = "Sample Singing Lyrics Aa 123",
                            fontSize = previewSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = Color.Black,
                                drawStyle = Stroke(width = strokeOuter, join = StrokeJoin.Round),
                                shadow = dropShadow
                            )
                        )
                        // Layer 2: White Inner Contour
                        Text(
                            text = "Sample Singing Lyrics Aa 123",
                            fontSize = previewSize,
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
                            text = "Sample Singing Lyrics Aa 123",
                            fontSize = previewSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = currentColor,
                                drawStyle = Fill,
                                shadow = dropShadow
                            )
                        )
                    }
                }

                // Action Buttons: Cancel and Save
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismissRequest) {
                        Text(
                            text = "Cancel",
                            color = NeonCyan,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    TextButton(
                        onClick = {
                            onColorSelected(selectedHex)
                            onDismissRequest()
                        }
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

private fun hexToHue(hex: String): Float {
    val hsv = FloatArray(3)
    return try {
        val colorInt = android.graphics.Color.parseColor(hex)
        android.graphics.Color.colorToHSV(colorInt, hsv)
        hsv[0]
    } catch (_: Exception) {
        240f // Default blue hue
    }
}

private fun hsvToHex(hue: Float, saturation: Float = 1f, value: Float = 1f): String {
    val colorInt = android.graphics.Color.HSVToColor(
        floatArrayOf(hue.coerceIn(0f, 360f), saturation, value)
    )
    return String.format("#%06X", 0xFFFFFF and colorInt)
}
