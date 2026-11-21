package com.example.midikaraokeplayer.model

import androidx.compose.ui.graphics.Color

/**
 * Data model for persistent karaoke lyric display settings.
 */
data class LyricSettings(
    val highlightColorHex: String = "#00F5FF",
    val outlineThickness: Float = 6.0f,
    val fontSizePortrait: Int = 30,
    val fontSizeLandscape: Int = 48,
    val fontId: String = "RADIO_CANADA",
    val fontDisplayName: String = "Radio Canada",
    val customFontPath: String? = null
) {
    val highlightColor: Color
        get() = try {
            Color(android.graphics.Color.parseColor(highlightColorHex))
        } catch (_: Exception) {
            Color(0xFF00F5FF)
        }
}

/**
 * Model representing an available font choice (built-in or scanned from /sdcard/BosSing/LyricFont/).
 */
data class LyricFontOption(
    val id: String,
    val displayName: String,
    val filePath: String? = null,
    val isCustom: Boolean = false
)
