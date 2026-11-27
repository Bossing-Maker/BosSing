package com.example.midikaraokeplayer.desktop.model

import com.example.midikaraokeplayer.desktop.audio.DesktopVocalPreset
import org.json.JSONArray
import org.json.JSONObject
import java.awt.Color
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Broadcast-grade lyric style presets ported from :app KaraokeLyricLineView / Color.kt.
 */
enum class LyricStylePreset(
    val displayName: String,
    val activeHex: String,
    val singingHex: String,
    val unsungHex: String,
    val outlineHex: String,
    val glowHex: String
) {
    BOSSING_CLASSIC("BosSing Classic", "#0000FF", "#2979FF", "#FFFFFF", "#000000", "#2979FF"),
    NEON_CYAN("Neon Cyan", "#00F5FF", "#80FFFF", "#FFFFFF", "#001824", "#00F5FF"),
    GOLD_STAGE("Gold Stage", "#FFD700", "#FFF59D", "#FFFFFF", "#2A1600", "#FFD700"),
    HIGH_CONTRAST("High Contrast", "#00FF88", "#FFFFFF", "#FFFFFF", "#000000", "#00FF88");

    companion object {
        fun fromName(raw: String?): LyricStylePreset {
            val clean = raw?.trim() ?: ""
            return entries.firstOrNull {
                it.displayName.equals(clean, ignoreCase = true) || it.name.equals(clean, ignoreCase = true)
            } ?: BOSSING_CLASSIC
        }
    }
}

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
    val guideMelodyVolume: Float = 1.0f, // 0.0..1.0
    val masterVolume: Float = 0.80f, // 0.0..1.5
    val midiReverbLevel: Float = 0.35f, // 0.0..1.0
    val bassBoostDb: Float = 0.0f, // 0.0..12.0 dB
    val isVocalDuckingEnabled: Boolean = true,
    val synthEngine: String = "BASSMIDI HD",
    val customSoundFontPath: String = "",
    val selectedSoundFontPath: String = "",
    val maxPolyphony: Int = 64,
    val importedSoundFontPaths: List<String> = emptyList(),
    val lyricStylePreset: String = LyricStylePreset.BOSSING_CLASSIC.displayName,
    val lyricOutlineGlowIntensity: Float = 1.0f, // 0.0..2.0
    val isCountdownEnabled: Boolean = true,
    val isDuetBattleEnabled: Boolean = false,
    val duetPlayer1Name: String = "Player 1",
    val duetPlayer2Name: String = "Player 2",
    val isBgvEnabled: Boolean = true,
    val isLyricScrimEnabled: Boolean = false,
    val isRemoteServerEnabled: Boolean = true,
    val remoteAdminPassword: String = "BosSingAdmin",
    val isMicEnabled: Boolean = true,
    val isMicMonitorEnabled: Boolean = false,
    val micVolume: Float = 1.0f, // 0.0..1.5
    val echoLevel: Float = 0.40f, // 0.0..1.0
    val isNoiseGateEnabled: Boolean = true,
    val noiseGateThreshold: Float = 0.015f, // 0.001..0.20
    val vocalPreset: String = DesktopVocalPreset.KARAOKE.name, // DRY, KARAOKE, CONCERT, STUDIO
    val isKeypadVoiceEnabled: Boolean = true,
    val lyricFontId: String = "SEGOE_UI",
    val lyricFontDisplayName: String = "Segoe UI (Broadcast)",
    val customLyricFontPath: String = "",
    val selectedBgvName: String = ""
) {
    val effectiveSoundFontPath: String
        get() = selectedSoundFontPath.ifBlank { customSoundFontPath }

    val resolvedStylePreset: LyricStylePreset
        get() = LyricStylePreset.fromName(lyricStylePreset)

    val resolvedVocalPreset: DesktopVocalPreset
        get() = DesktopVocalPreset.fromString(vocalPreset)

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

            val rawGuideVol = json.optDouble("guideMelodyVolume", 1.0).toFloat()
            val sanitizedGuideVol = if (rawGuideVol.isNaN()) 1.0f else rawGuideVol.coerceIn(0.0f, 1.0f)

            val rawMasterVol = json.optDouble("masterVolume", 0.80).toFloat()
            val sanitizedMasterVol = if (rawMasterVol.isNaN()) 0.80f else rawMasterVol.coerceIn(0.0f, 1.5f)

            val rawReverb = json.optDouble("midiReverbLevel", 0.35).toFloat()
            val sanitizedReverb = if (rawReverb.isNaN()) 0.35f else rawReverb.coerceIn(0.0f, 1.0f)

            val rawBassBoost = json.optDouble("bassBoostDb", 0.0).toFloat()
            val sanitizedBassBoost = if (rawBassBoost.isNaN()) 0.0f else rawBassBoost.coerceIn(0.0f, 12.0f)

            val rawDimmer = json.optDouble("bgvDimmerLevel", 0.40).toFloat()
            val sanitizedDimmer = if (rawDimmer.isNaN()) 0.40f else rawDimmer.coerceIn(0.0f, 1.0f)

            val rawScale = json.optDouble("lyricFontScale", 1.0).toFloat()
            val sanitizedScale = if (rawScale.isNaN()) 1.0f else rawScale.coerceIn(0.5f, 3.0f)

            val rawGlow = json.optDouble("lyricOutlineGlowIntensity", 1.0).toFloat()
            val sanitizedGlow = if (rawGlow.isNaN()) 1.0f else rawGlow.coerceIn(0.0f, 2.0f)

            val rawMicVol = json.optDouble("micVolume", 1.0).toFloat()
            val sanitizedMicVol = if (rawMicVol.isNaN()) 1.0f else rawMicVol.coerceIn(0.0f, 1.5f)

            val rawEchoLevel = json.optDouble("echoLevel", 0.40).toFloat()
            val sanitizedEchoLevel = if (rawEchoLevel.isNaN()) 0.40f else rawEchoLevel.coerceIn(0.0f, 1.0f)

            val rawGateThresh = json.optDouble("noiseGateThreshold", 0.015).toFloat()
            val sanitizedGateThresh = if (rawGateThresh.isNaN()) 0.015f else rawGateThresh.coerceIn(0.001f, 0.20f)

            val rawVocalPreset = json.optString("vocalPreset", DesktopVocalPreset.KARAOKE.name)
            val sanitizedVocalPreset = DesktopVocalPreset.fromString(rawVocalPreset).name

            val rawPreset = json.optString("lyricStylePreset", LyricStylePreset.BOSSING_CLASSIC.displayName)
            val sanitizedPreset = LyricStylePreset.fromName(rawPreset).displayName

            val p1Name = json.optString("duetPlayer1Name", "Player 1").trim().ifBlank { "Player 1" }
            val p2Name = json.optString("duetPlayer2Name", "Player 2").trim().ifBlank { "Player 2" }
            val adminPass = json.optString("remoteAdminPassword", "BosSingAdmin").trim().ifBlank { "BosSingAdmin" }

            val rawCustomSf = json.optString("customSoundFontPath", "")
            val rawSelectedSf = json.optString("selectedSoundFontPath", rawCustomSf)
            val resolvedSelectedSf = rawSelectedSf.ifBlank { rawCustomSf }
            val resolvedCustomSf = rawCustomSf.ifBlank { resolvedSelectedSf }

            val rawPoly = json.optInt("maxPolyphony", 64).coerceIn(16, 512)
            val importedArr = json.optJSONArray("importedSoundFontPaths")
            val importedList = mutableListOf<String>()
            if (importedArr != null) {
                for (i in 0 until importedArr.length()) {
                    val p = importedArr.optString(i, "").trim()
                    if (p.isNotEmpty() && p !in importedList) {
                        importedList.add(p)
                    }
                }
            }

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
                guideMelodyVolume = sanitizedGuideVol,
                masterVolume = sanitizedMasterVol,
                midiReverbLevel = sanitizedReverb,
                bassBoostDb = sanitizedBassBoost,
                isVocalDuckingEnabled = json.optBoolean("isVocalDuckingEnabled", true),
                synthEngine = json.optString("synthEngine", "BASSMIDI HD"),
                customSoundFontPath = resolvedCustomSf,
                selectedSoundFontPath = resolvedSelectedSf,
                maxPolyphony = rawPoly,
                importedSoundFontPaths = importedList,
                lyricStylePreset = sanitizedPreset,
                lyricOutlineGlowIntensity = sanitizedGlow,
                isCountdownEnabled = json.optBoolean("isCountdownEnabled", true),
                isDuetBattleEnabled = json.optBoolean("isDuetBattleEnabled", false),
                duetPlayer1Name = p1Name,
                duetPlayer2Name = p2Name,
                isBgvEnabled = json.optBoolean("isBgvEnabled", true),
                isLyricScrimEnabled = json.optBoolean("isLyricScrimEnabled", false),
                isRemoteServerEnabled = json.optBoolean("isRemoteServerEnabled", true),
                remoteAdminPassword = adminPass,
                isMicEnabled = json.optBoolean("isMicEnabled", true),
                isMicMonitorEnabled = json.optBoolean("isMicMonitorEnabled", false),
                micVolume = sanitizedMicVol,
                echoLevel = sanitizedEchoLevel,
                isNoiseGateEnabled = json.optBoolean("isNoiseGateEnabled", true),
                noiseGateThreshold = sanitizedGateThresh,
                vocalPreset = sanitizedVocalPreset,
                isKeypadVoiceEnabled = json.optBoolean("isKeypadVoiceEnabled", true),
                lyricFontId = json.optString("lyricFontId", "SEGOE_UI").trim().ifBlank { "SEGOE_UI" },
                lyricFontDisplayName = json.optString("lyricFontDisplayName", "Segoe UI (Broadcast)").trim().ifBlank { "Segoe UI (Broadcast)" },
                customLyricFontPath = json.optString("customLyricFontPath", "").trim(),
                selectedBgvName = json.optString("selectedBgvName", "").trim()
            )
        } catch (_: Exception) {
            DesktopStageSettings()
        }
    }

    fun saveSettings(settings: DesktopStageSettings, targetFile: File? = null) {
        try {
            val file = targetFile ?: resolveSettingsFile()
            file.parentFile?.mkdirs()
            val syncedSelected = settings.selectedSoundFontPath.ifBlank { settings.customSoundFontPath }
            val syncedCustom = settings.customSoundFontPath.ifBlank { syncedSelected }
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
                put("guideMelodyVolume", settings.guideMelodyVolume)
                put("masterVolume", settings.masterVolume)
                put("midiReverbLevel", settings.midiReverbLevel)
                put("bassBoostDb", settings.bassBoostDb)
                put("isVocalDuckingEnabled", settings.isVocalDuckingEnabled)
                put("synthEngine", settings.synthEngine)
                put("customSoundFontPath", syncedCustom)
                put("selectedSoundFontPath", syncedSelected)
                put("maxPolyphony", settings.maxPolyphony.coerceIn(16, 512))
                put("importedSoundFontPaths", JSONArray(settings.importedSoundFontPaths.distinct()))
                put("lyricStylePreset", LyricStylePreset.fromName(settings.lyricStylePreset).displayName)
                put("lyricOutlineGlowIntensity", settings.lyricOutlineGlowIntensity.coerceIn(0.0f, 2.0f))
                put("isCountdownEnabled", settings.isCountdownEnabled)
                put("isDuetBattleEnabled", settings.isDuetBattleEnabled)
                put("duetPlayer1Name", settings.duetPlayer1Name.trim().ifBlank { "Player 1" })
                put("duetPlayer2Name", settings.duetPlayer2Name.trim().ifBlank { "Player 2" })
                put("isBgvEnabled", settings.isBgvEnabled)
                put("isLyricScrimEnabled", settings.isLyricScrimEnabled)
                put("isRemoteServerEnabled", settings.isRemoteServerEnabled)
                put("remoteAdminPassword", settings.remoteAdminPassword.trim().ifBlank { "BosSingAdmin" })
                put("isMicEnabled", settings.isMicEnabled)
                put("isMicMonitorEnabled", settings.isMicMonitorEnabled)
                put("micVolume", settings.micVolume.coerceIn(0.0f, 1.5f))
                put("echoLevel", settings.echoLevel.coerceIn(0.0f, 1.0f))
                put("isNoiseGateEnabled", settings.isNoiseGateEnabled)
                put("noiseGateThreshold", settings.noiseGateThreshold.coerceIn(0.001f, 0.20f))
                put("vocalPreset", DesktopVocalPreset.fromString(settings.vocalPreset).name)
                put("isKeypadVoiceEnabled", settings.isKeypadVoiceEnabled)
                put("lyricFontId", settings.lyricFontId.trim().ifBlank { "SEGOE_UI" })
                put("lyricFontDisplayName", settings.lyricFontDisplayName.trim().ifBlank { "Segoe UI (Broadcast)" })
                put("customLyricFontPath", settings.customLyricFontPath.trim())
                put("selectedBgvName", settings.selectedBgvName.trim())
            }
            file.writeText(json.toString(2), StandardCharsets.UTF_8)
        } catch (_: Exception) {}
    }
}
