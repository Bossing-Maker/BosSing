package com.example.midikaraokeplayer.desktop.model

import org.json.JSONObject
import java.awt.Color
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Persistent display, lyric, and stage settings for BosSingKaraokePC.
 * Matches the landscape settings and 10-foot TV experience of the Android APK.
 */
data class DesktopStageSettings(
    val lyricHighlightColorHex: String = "#FFD700",
    val lyricOutlineThickness: Float = 6.0f,
    val lyricFontScale: Float = 1.0f,
    val bgvDimmerLevel: Float = 0.40f,
    val is10FootStageModeEnabled: Boolean = true,
    val isPitchGuideEnabled: Boolean = true,
    val scoringDifficulty: String = "NORMAL",
    val isCoinMode: Boolean = false,
    val settingsCategoryTab: Int = 0, // 0: DISPLAY & VIDEO, 1: AUDIO & VOCALS, 2: PARTY & SYSTEM
    val melodyGuideMode: String = "AUTO", // OFF, SOFT, FULL, AUTO
    val softGuideVolume: Float = 0.35f, // 0.15, 0.25, 0.35, 0.50, 0.65
    val masterVolume: Float = 0.80f, // 0.40, 0.50, 0.60, 0.70, 0.80, 0.90, 1.00
    val midiReverbLevel: Float = 0.35f, // 0.0, 0.15, 0.35, 0.55, 0.75
    val isVocalDuckingEnabled: Boolean = true,
    val synthEngine: String = "BASSMIDI HD",
    val customSoundFontPath: String = ""
) {
    val highlightColor: Color
        get() = try {
            val c = lyricHighlightColorHex.removePrefix("#")
            val rgb = c.toLong(16).toInt()
            Color(rgb)
        } catch (_: Exception) {
            Color(0xFF, 0xD7, 0x00)
        }

    val outlineColor: Color
        get() = when (lyricHighlightColorHex.uppercase()) {
            "#00F5FF", "#00BFFF" -> Color(0x00, 0x22, 0x44)
            "#FF007F" -> Color(0x33, 0x00, 0x1A)
            "#00F5A0" -> Color(0x00, 0x33, 0x1A)
            else -> Color(0x44, 0x22, 0x00) // Dark bronze outline for gold
        }
}

/**
 * Predefined neon lyric highlight colors matching BosSingKaraoke APK.
 */
data class LyricHighlightPalette(
    val name: String,
    val hex: String,
    val color: Color
)

object DesktopStageSettingsManager {
    val PALETTE = listOf(
        LyricHighlightPalette("Gold", "#FFD700", Color(0xFF, 0xD7, 0x00)),
        LyricHighlightPalette("Cyan", "#00F5FF", Color(0x00, 0xF5, 0xFF)),
        LyricHighlightPalette("Neon Pink", "#FF007F", Color(0xFF, 0x00, 0x7F)),
        LyricHighlightPalette("Neon Green", "#00F5A0", Color(0x00, 0xF5, 0xA0)),
        LyricHighlightPalette("Electric Blue", "#00BFFF", Color(0x00, 0xBF, 0xFF))
    )

    fun getPrimarySettingsFile(): File {
        val localAppData = System.getenv("LOCALAPPDATA")
        val baseDir = if (!localAppData.isNullOrBlank()) {
            File(localAppData, "BosSingKaraokePC")
        } else {
            val userHome = System.getProperty("user.home") ?: ""
            File(userHome, "Documents/BosSing")
        }
        if (!baseDir.exists()) {
            try { baseDir.mkdirs() } catch (_: Exception) {}
        }
        return File(baseDir, "bossing_pc_settings.json")
    }

    fun getLegacySettingsFiles(): List<File> {
        val appDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        return listOf(
            File(appDir, "Assets/bossing_pc_settings.json"),
            File(appDir, "bossing_pc_settings.json"),
            File("E:/BosSingKaraokePC/Assets/bossing_pc_settings.json"),
            File("E:/BosSingKaraokePC/bossing_pc_settings.json"),
            File("bossing_pc_settings.json")
        )
    }

    private fun resolveSettingsFile(): File {
        val primary = getPrimarySettingsFile()
        if (primary.exists()) {
            return primary
        }

        // Primary file missing — check for legacy settings files for one-time migration
        for (legacy in getLegacySettingsFiles()) {
            if (legacy.exists() && legacy.isFile && legacy.length() > 0) {
                try {
                    val legacySettings = loadSettings(legacy)
                    saveSettings(legacySettings, primary)
                    if (primary.exists() && primary.length() > 0) {
                        println("✅ Migrated BosSingKaraokePC settings from ${legacy.absolutePath} -> ${primary.absolutePath}")
                        return primary
                    }
                } catch (e: Exception) {
                    println("⚠️ Could not migrate legacy settings: ${e.message}")
                    return legacy
                }
            }
        }

        return primary
    }

    fun loadSettings(targetFile: File? = null): DesktopStageSettings {
        val file = targetFile ?: resolveSettingsFile()
        if (!file.exists()) return DesktopStageSettings()
        return try {
            val text = file.readText(StandardCharsets.UTF_8)
            val json = JSONObject(text)

            val rawDifficulty = json.optString("scoringDifficulty", "NORMAL")
            val sanitizedDifficulty = if (rawDifficulty in listOf("EASY", "NORMAL", "HARD")) rawDifficulty else "NORMAL"

            val rawGuideMode = json.optString("melodyGuideMode", "AUTO")
            val sanitizedGuideMode = if (rawGuideMode in listOf("OFF", "SOFT", "FULL", "AUTO")) rawGuideMode else "AUTO"

            val rawSoftVol = json.optDouble("softGuideVolume", 0.35).toFloat()
            val sanitizedSoftVol = if (rawSoftVol.isNaN()) 0.35f else rawSoftVol.coerceIn(0.0f, 1.0f)

            val rawMasterVol = json.optDouble("masterVolume", 0.80).toFloat()
            val sanitizedMasterVol = if (rawMasterVol.isNaN()) 0.80f else rawMasterVol.coerceIn(0.0f, 1.5f)

            val rawReverb = json.optDouble("midiReverbLevel", 0.35).toFloat()
            val sanitizedReverb = if (rawReverb.isNaN()) 0.35f else rawReverb.coerceIn(0.0f, 1.0f)

            val rawDimmer = json.optDouble("bgvDimmerLevel", 0.40).toFloat()
            val sanitizedDimmer = if (rawDimmer.isNaN()) 0.40f else rawDimmer.coerceIn(0.0f, 1.0f)

            val rawScale = json.optDouble("lyricFontScale", 1.0).toFloat()
            val sanitizedScale = if (rawScale.isNaN()) 1.0f else rawScale.coerceIn(0.5f, 3.0f)

            DesktopStageSettings(
                lyricHighlightColorHex = json.optString("lyricHighlightColorHex", "#FFD700"),
                lyricOutlineThickness = json.optDouble("lyricOutlineThickness", 6.0).toFloat().let { if (it.isNaN()) 6.0f else it.coerceIn(1.0f, 20.0f) },
                lyricFontScale = sanitizedScale,
                bgvDimmerLevel = sanitizedDimmer,
                is10FootStageModeEnabled = json.optBoolean("is10FootStageModeEnabled", true),
                isPitchGuideEnabled = json.optBoolean("isPitchGuideEnabled", true),
                scoringDifficulty = sanitizedDifficulty,
                isCoinMode = json.optBoolean("isCoinMode", false),
                settingsCategoryTab = json.optInt("settingsCategoryTab", 0).coerceIn(0, 2),
                melodyGuideMode = sanitizedGuideMode,
                softGuideVolume = sanitizedSoftVol,
                masterVolume = sanitizedMasterVol,
                midiReverbLevel = sanitizedReverb,
                isVocalDuckingEnabled = json.optBoolean("isVocalDuckingEnabled", true),
                synthEngine = json.optString("synthEngine", "BASSMIDI HD"),
                customSoundFontPath = json.optString("customSoundFontPath", "")
            )
        } catch (_: Exception) {
            DesktopStageSettings()
        }
    }

    fun saveSettings(settings: DesktopStageSettings, targetFile: File? = null) {
        try {
            val file = targetFile ?: resolveSettingsFile()
            val json = JSONObject().apply {
                put("lyricHighlightColorHex", settings.lyricHighlightColorHex)
                put("lyricOutlineThickness", settings.lyricOutlineThickness)
                put("lyricFontScale", settings.lyricFontScale)
                put("bgvDimmerLevel", settings.bgvDimmerLevel)
                put("is10FootStageModeEnabled", settings.is10FootStageModeEnabled)
                put("isPitchGuideEnabled", settings.isPitchGuideEnabled)
                put("scoringDifficulty", settings.scoringDifficulty)
                put("isCoinMode", settings.isCoinMode)
                put("settingsCategoryTab", settings.settingsCategoryTab)
                put("melodyGuideMode", settings.melodyGuideMode)
                put("softGuideVolume", settings.softGuideVolume)
                put("masterVolume", settings.masterVolume)
                put("midiReverbLevel", settings.midiReverbLevel)
                put("isVocalDuckingEnabled", settings.isVocalDuckingEnabled)
                put("synthEngine", settings.synthEngine)
                put("customSoundFontPath", settings.customSoundFontPath)
            }
            file.writeText(json.toString(2), StandardCharsets.UTF_8)
        } catch (_: Exception) {}
    }
}
