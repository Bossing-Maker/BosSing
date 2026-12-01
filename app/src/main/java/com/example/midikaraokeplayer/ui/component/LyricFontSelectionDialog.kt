package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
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
import com.example.midikaraokeplayer.model.LyricFontOption
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.TextMuted
import com.example.midikaraokeplayer.ui.theme.TextWhite

/**
 * Lyric Font Selection Dialog.
 * Auto-scans /sdcard/BosSing/LyricFont/ and lists built-in fonts (Poppins Bold, Radio Canada, Comic Sans, Nunito).
 * Displays a live outlined karaoke preview matching settings.
 */
@Composable
fun LyricFontSelectionDialog(
    currentFontId: String,
    availableFonts: List<LyricFontOption>,
    onRescanRequested: () -> List<LyricFontOption>,
    onFontSelected: (LyricFontOption) -> Unit,
    onDismissRequest: () -> Unit,
    outlineThickness: Float = 6.0f,
    highlightColor: Color = Color(0xFF0000FF),
    fontSize: Int = 30,
    fontResolver: (LyricFontOption) -> FontFamily = { FontFamily.Default }
) {
    var fontList by remember { mutableStateOf(availableFonts) }
    var selectedOption by remember {
        mutableStateOf(fontList.firstOrNull { it.id == currentFontId } ?: fontList.firstOrNull())
    }

    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF373B4D), // Soft slate background
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.75f)
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp)
            ) {
                // Header with Title and Rescan button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Choose Lyric Font",
                        color = Color(0xFFFFD54F),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedButton(
                        onClick = {
                            fontList = onRescanRequested()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(text = "🔄 Rescan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Auto-scans: /sdcard/BosSing/LyricFont/",
                    color = TextMuted,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Font List
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = fontList,
                        key = { it.id },
                        contentType = { if (it.isCustom) "custom_font" else "builtin_font" }
                    ) { fontOption ->
                        val isSelected = selectedOption?.id == fontOption.id

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) NeonCyan.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.25f))
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.5.dp,
                                    color = if (isSelected) NeonCyan else Color.White.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedOption = fontOption }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fontOption.displayName,
                                    color = if (isSelected) NeonCyan else TextWhite,
                                    fontSize = 15.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontFamily = fontResolver(fontOption)
                                )
                                Text(
                                    text = if (fontOption.isCustom) "Custom Font (.ttf/.otf)" else "Built-in Font",
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }

                            // Radio selection indicator
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 2.dp,
                                        color = if (isSelected) NeonCyan else Color.Gray,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(NeonCyan)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val dropShadow = Shadow(
                    color = Color.Black.copy(alpha = 0.95f),
                    offset = Offset(3f, 4f),
                    blurRadius = 8f
                )
                val previewSize = fontSize.coerceIn(18, 30).sp
                val strokeOuter = outlineThickness
                val strokeInner = strokeOuter * 0.5f
                val activeFontFamily = remember(selectedOption) {
                    selectedOption?.let { fontResolver(it) } ?: FontFamily.Default
                }

                // Live Outlined Lyrics Preview with Selected Font
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.40f))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        // Layer 1: Solid Black Outer Stroke
                        Text(
                            text = "Sample Lyrics • Aa 123",
                            color = Color.Black,
                            fontSize = previewSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = activeFontFamily,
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
                            text = "Sample Lyrics • Aa 123",
                            color = Color.White,
                            fontSize = previewSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = activeFontFamily,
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
                            text = "Sample Lyrics • Aa 123",
                            color = highlightColor,
                            fontSize = previewSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = activeFontFamily,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = highlightColor,
                                drawStyle = Fill,
                                shadow = dropShadow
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
                    TextButton(onClick = onDismissRequest) {
                        Text(
                            text = "Cancel",
                            color = NeonCyan,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    TextButton(
                        onClick = {
                            selectedOption?.let { onFontSelected(it) }
                            onDismissRequest()
                        }
                    ) {
                        Text(
                            text = "Save",
                            color = NeonCyan,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
