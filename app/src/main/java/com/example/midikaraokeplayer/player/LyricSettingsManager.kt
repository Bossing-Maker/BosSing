package com.example.midikaraokeplayer.player

import android.content.Context
import android.graphics.Typeface
import android.os.Environment
import androidx.compose.ui.text.font.FontFamily
import com.example.midikaraokeplayer.model.LyricFontOption
import com.example.midikaraokeplayer.model.LyricSettings
import com.example.midikaraokeplayer.ui.theme.ComicLyricFontFamily
import com.example.midikaraokeplayer.ui.theme.NunitoFontFamily
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.RadioCanadaFontFamily
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Centralized manager and persistent store for karaoke lyric display configurations.
 * Handles SharedPreferences storage, auto-scanning /sdcard/BosSing/LyricFont/ for .ttf/.otf,
 * and dynamically resolving Compose FontFamilies.
 */
class LyricSettingsManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<LyricSettings> = _settings.asStateFlow()

    init {
        ensureFontDirectoryExists()
    }

    /**
     * Retrieves the primary BosSing LyricFont directory: /sdcard/BosSing/LyricFont/
     */
    fun getFontDirectory(): File {
        val externalStorage = Environment.getExternalStorageDirectory()
        return File(externalStorage, "BosSing/LyricFont")
    }

    /**
     * Auto-creates the folder if needed and writes a small informational readme.txt
     */
    fun ensureFontDirectoryExists(): File {
        val dir = getFontDirectory()
        try {
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val readme = File(dir, "readme.txt")
            if (!readme.exists()) {
                readme.writeText("Place your custom .ttf or .otf karaoke lyric fonts in this folder.\nThey will appear automatically in BosSing Settings -> Lyric Font Selection.")
            }
        } catch (_: Exception) {
        }
        return dir
    }

    /**
     * Scans for both built-in fonts and all .ttf/.otf files inside /sdcard/BosSing/LyricFont/
     */
    fun scanAvailableFonts(): List<LyricFontOption> {
        val options = mutableListOf<LyricFontOption>()

        // 1. Built-in defaults (Radio Canada & Comic Sans)
        options.add(LyricFontOption(id = FONT_ID_RADIO_CANADA, displayName = "Radio Canada (Broadcast)", isCustom = false))
        options.add(LyricFontOption(id = FONT_ID_COMIC_SANS, displayName = "Comic Sans (Classic Karaoke)", isCustom = false))

        // 2. Scan custom fonts from /sdcard/BosSing/LyricFont/
        try {
            val dir = getFontDirectory()
            if (dir.exists() && dir.isDirectory) {
                val fontFiles = dir.listFiles { file ->
                    file.isFile && (file.extension.equals("ttf", ignoreCase = true) || file.extension.equals("otf", ignoreCase = true))
                } ?: emptyArray()

                fontFiles.sortedBy { it.name.lowercase() }.forEach { file ->
                    val cleanName = file.nameWithoutExtension.replace('_', ' ').replace('-', ' ')
                    options.add(
                        LyricFontOption(
                            id = file.absolutePath,
                            displayName = cleanName,
                            filePath = file.absolutePath,
                            isCustom = true
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }

        return options
    }

    /**
     * Resolves the active Compose FontFamily based on LyricSettings
     */
    fun resolveFontFamily(settings: LyricSettings): FontFamily {
        return try {
            when {
                settings.fontId == FONT_ID_POPPINS -> PoppinsFontFamily
                settings.fontId == FONT_ID_NUNITO -> NunitoFontFamily
                settings.fontId == FONT_ID_RADIO_CANADA -> RadioCanadaFontFamily
                settings.fontId == FONT_ID_COMIC_SANS -> ComicLyricFontFamily
                settings.fontId == FONT_ID_SYSTEM -> FontFamily.Default
                !settings.customFontPath.isNullOrEmpty() -> {
                    val file = File(settings.customFontPath)
                    if (file.exists() && file.canRead()) {
                        val typeface = Typeface.createFromFile(file)
                        FontFamily(typeface)
                    } else {
                        RadioCanadaFontFamily
                    }
                }
                else -> PoppinsFontFamily
            }
        } catch (_: Exception) {
            PoppinsFontFamily
        }
    }

    /**
     * Resolves Compose FontFamily for an individual LyricFontOption
     */
    fun resolveFontFamilyForOption(option: LyricFontOption): FontFamily {
        return try {
            when {
                option.id == FONT_ID_RADIO_CANADA -> RadioCanadaFontFamily
                option.id == FONT_ID_COMIC_SANS -> ComicLyricFontFamily
                !option.filePath.isNullOrEmpty() -> {
                    val file = File(option.filePath)
                    if (file.exists() && file.canRead()) {
                        FontFamily(Typeface.createFromFile(file))
                    } else {
                        RadioCanadaFontFamily
                    }
                }
                else -> RadioCanadaFontFamily
            }
        } catch (_: Exception) {
            RadioCanadaFontFamily
        }
    }

    fun updateHighlightColor(hex: String) {
        val updated = _settings.value.copy(highlightColorHex = hex)
        saveSettings(updated)
    }

    fun updateOutlineThickness(thickness: Float) {
        val clamped = thickness.coerceIn(2.0f, 12.0f)
        val updated = _settings.value.copy(outlineThickness = clamped)
        saveSettings(updated)
    }

    fun updateFontSizes(portrait: Int, landscape: Int) {
        val clampedP = portrait.coerceIn(20, 120)
        val clampedL = landscape.coerceIn(20, 150)
        val updated = _settings.value.copy(fontSizePortrait = clampedP, fontSizeLandscape = clampedL)
        saveSettings(updated)
    }

    fun updateFont(fontOption: LyricFontOption) {
        val updated = _settings.value.copy(
            fontId = fontOption.id,
            fontDisplayName = fontOption.displayName,
            customFontPath = fontOption.filePath
        )
        saveSettings(updated)
    }

    private fun loadSettings(): LyricSettings {
        val colorHex = prefs.getString(KEY_HIGHLIGHT_COLOR, "#00F5FF") ?: "#00F5FF"
        val thickness = prefs.getFloat(KEY_OUTLINE_THICKNESS, 6.0f).coerceIn(2.0f, 12.0f)
        val savedP = prefs.getInt(KEY_FONT_SIZE_PORTRAIT, -1)
        val sizeP = if (savedP == -1 || savedP == 42) 30 else savedP.coerceIn(20, 120)
        val savedL = prefs.getInt(KEY_FONT_SIZE_LANDSCAPE, -1)
        val sizeL = if (savedL == -1 || savedL == 63) 48 else savedL.coerceIn(20, 150)
        val fontId = prefs.getString(KEY_FONT_ID, FONT_ID_RADIO_CANADA) ?: FONT_ID_RADIO_CANADA
        var fontName = prefs.getString(KEY_FONT_NAME, "Radio Canada (Broadcast)") ?: "Radio Canada (Broadcast)"
        val fontPath = prefs.getString(KEY_FONT_PATH, null)

        // Automatically clean up any legacy saved "Songhubs" reference
        if (fontId == FONT_ID_POPPINS || fontName.contains("Songhubs", ignoreCase = true)) {
            fontName = "Poppins Bold (Modern)"
            if (prefs.getString(KEY_FONT_NAME, "")?.contains("Songhubs", ignoreCase = true) == true) {
                prefs.edit().putString(KEY_FONT_NAME, "Poppins Bold (Modern)").apply()
            }
        }

        return LyricSettings(
            highlightColorHex = colorHex,
            outlineThickness = thickness,
            fontSizePortrait = sizeP,
            fontSizeLandscape = sizeL,
            fontId = fontId,
            fontDisplayName = fontName,
            customFontPath = fontPath
        )
    }

    private fun saveSettings(newSettings: LyricSettings) {
        prefs.edit()
            .putString(KEY_HIGHLIGHT_COLOR, newSettings.highlightColorHex)
            .putFloat(KEY_OUTLINE_THICKNESS, newSettings.outlineThickness)
            .putInt(KEY_FONT_SIZE_PORTRAIT, newSettings.fontSizePortrait)
            .putInt(KEY_FONT_SIZE_LANDSCAPE, newSettings.fontSizeLandscape)
            .putString(KEY_FONT_ID, newSettings.fontId)
            .putString(KEY_FONT_NAME, newSettings.fontDisplayName)
            .putString(KEY_FONT_PATH, newSettings.customFontPath)
            .apply()
        _settings.value = newSettings
    }

    companion object {
        private const val PREFS_NAME = "bossing_lyric_settings_prefs"
        private const val KEY_HIGHLIGHT_COLOR = "lyric_highlight_color"
        private const val KEY_OUTLINE_THICKNESS = "lyric_outline_thickness"
        private const val KEY_FONT_SIZE_PORTRAIT = "lyric_font_size_portrait"
        private const val KEY_FONT_SIZE_LANDSCAPE = "lyric_font_size_landscape"
        private const val KEY_FONT_ID = "lyric_font_id"
        private const val KEY_FONT_NAME = "lyric_font_name"
        private const val KEY_FONT_PATH = "lyric_font_path"

        const val FONT_ID_POPPINS = "POPPINS"
        const val FONT_ID_NUNITO = "NUNITO"
        const val FONT_ID_RADIO_CANADA = "RADIO_CANADA"
        const val FONT_ID_COMIC_SANS = "COMIC_SANS"
        const val FONT_ID_SYSTEM = "SYSTEM"
    }
}
