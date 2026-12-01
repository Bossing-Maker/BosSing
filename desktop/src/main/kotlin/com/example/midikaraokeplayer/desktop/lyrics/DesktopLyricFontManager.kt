package com.example.midikaraokeplayer.desktop.lyrics

import com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import javafx.scene.text.Font as FxFont
import javafx.scene.text.FontWeight as FxFontWeight
import java.awt.Font as AwtFont
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Represents a selectable karaoke lyric font (built-in or custom .ttf/.otf from LyricFont/).
 */
data class DesktopLyricFontOption(
    val id: String,
    val displayName: String,
    val filePath: String? = null,
    val isCustom: Boolean = false
)

/**
 * Manages built-in and custom .ttf/.otf lyric fonts for :desktop.
 * Scans `LyricFont/` folders, loads fonts into JavaFX (`javafx.scene.text.Font.loadFont`)
 * and Swing/AWT (`java.awt.Font.createFont`), and resolves active fonts for stage rendering.
 */
object DesktopLyricFontManager {

    const val FONT_ID_SEGOE_UI = "SEGOE_UI"
    const val FONT_ID_COMIC_SANS = "COMIC_SANS"
    const val FONT_ID_TREBUCHET = "TREBUCHET"
    const val FONT_ID_IMPACT = "IMPACT"

    val BUILTIN_OPTIONS: List<DesktopLyricFontOption> = listOf(
        DesktopLyricFontOption(id = FONT_ID_SEGOE_UI, displayName = "Segoe UI (Broadcast)", isCustom = false),
        DesktopLyricFontOption(id = FONT_ID_COMIC_SANS, displayName = "Comic Sans (Classic Karaoke)", isCustom = false),
        DesktopLyricFontOption(id = FONT_ID_TREBUCHET, displayName = "Trebuchet MS (Clean Stage)", isCustom = false),
        DesktopLyricFontOption(id = FONT_ID_IMPACT, displayName = "Impact (Bold Arcade)", isCustom = false)
    )

    private val fxFamilyCache = ConcurrentHashMap<String, String>()
    private val awtBaseFontCache = ConcurrentHashMap<String, AwtFont>()
    private val verifiedCustomFontPathCache = ConcurrentHashMap<String, String>()

    fun resolveLyricFontDirectories(primaryRoot: File? = null): List<File> {
        val appDir = DesktopAppDirectoryResolver.resolveAppRootDir()
        val userHome = System.getProperty("user.home") ?: ""
        val dirs = mutableListOf<File>()
        if (primaryRoot != null) {
            dirs.add(File(primaryRoot, "LyricFont"))
            dirs.add(File(primaryRoot, "Assets/LyricFont"))
        }
        dirs.add(File(appDir, "Assets/LyricFont"))
        dirs.add(File(appDir, "LyricFont"))
        if (userHome.isNotBlank()) {
            dirs.add(File(userHome, "Documents/BosSing/Assets/LyricFont"))
            dirs.add(File(userHome, "Documents/BosSing/LyricFont"))
        }
        return dirs.distinctBy { it.absolutePath.lowercase().replace('\\', '/') }
    }

    fun ensureFontDirectoryExists(dir: File): File {
        try {
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val readme = File(dir, "README.txt")
            if (!readme.exists()) {
                readme.writeText(
                    """
                    === BOS-SING KARAOKE — LYRIC FONT FOLDER ===
                    Drop custom TrueType (.ttf) or OpenType (.otf) karaoke lyric fonts here!
                    They will appear automatically in Settings -> Display -> Lyric Font.
                    """.trimIndent()
                )
            }
        } catch (_: Exception) {}
        return dir
    }

    fun scanAvailableFonts(fontDirs: List<File>): List<DesktopLyricFontOption> {
        val options = mutableListOf<DesktopLyricFontOption>()
        options.addAll(BUILTIN_OPTIONS)

        val customFiles = mutableListOf<File>()
        for (dir in fontDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val matches = dir.listFiles { f ->
                f.isFile && (f.extension.equals("ttf", ignoreCase = true) || f.extension.equals("otf", ignoreCase = true))
            } ?: emptyArray()
            customFiles.addAll(matches)
        }

        customFiles
            .distinctBy { it.name.lowercase() }
            .sortedBy { it.name.lowercase() }
            .forEach { file ->
                val cleanName = file.nameWithoutExtension
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .trim()
                    .ifBlank { file.name }
                options.add(
                    DesktopLyricFontOption(
                        id = file.absolutePath,
                        displayName = cleanName,
                        filePath = file.absolutePath,
                        isCustom = true
                    )
                )
            }

        return options
    }

    fun scanAvailableFonts(primaryRoot: File? = null): List<DesktopLyricFontOption> {
        return scanAvailableFonts(resolveLyricFontDirectories(primaryRoot))
    }

    fun builtInFamilyName(fontId: String): String {
        return when (fontId.trim().uppercase()) {
            FONT_ID_COMIC_SANS -> "Comic Sans MS"
            FONT_ID_TREBUCHET -> "Trebuchet MS"
            FONT_ID_IMPACT -> "Impact"
            else -> "Segoe UI"
        }
    }

    /**
     * Loads and caches a custom .ttf/.otf font in JavaFX via `Font.loadFont(...)`.
     * Returns the loaded JavaFX font family name, or null if loading fails.
     */
    fun loadCustomFxFontFamily(fontPath: String, probeSize: Double = 36.0): String? {
        if (fontPath.isBlank()) return null
        val file = File(fontPath)
        if (!file.exists() || !file.isFile) return null
        val key = file.absolutePath
        fxFamilyCache[key]?.let { return it }

        return try {
            val loaded = FxFont.loadFont(file.toURI().toString(), probeSize)
                ?: file.inputStream().use { FxFont.loadFont(it, probeSize) }
            val family = loaded?.family?.takeIf { it.isNotBlank() }
            if (family != null) {
                fxFamilyCache[key] = family
            }
            family
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Resolves a JavaFX Font for stage lyric rendering from `DesktopStageSettings`.
     */
    fun resolveFxFont(
        settings: DesktopStageSettings,
        size: Double,
        weight: FxFontWeight = FxFontWeight.BOLD
    ): FxFont {
        val customPath = resolveCustomFontPath(settings)
        if (customPath != null) {
            val family = loadCustomFxFontFamily(customPath, size)
            if (family != null) {
                return try {
                    FxFont.font(family, weight, size)
                } catch (_: Throwable) {
                    FxFont.font(family, size)
                }
            }
        }
        val builtInFamily = builtInFamilyName(settings.lyricFontId)
        return try {
            FxFont.font(builtInFamily, weight, size)
        } catch (_: Throwable) {
            FxFont.font("Segoe UI", weight, size)
        }
    }

    /**
     * Resolves an AWT/Swing Font for Swing fallback lyric rendering & preview.
     */
    fun resolveAwtFont(
        settings: DesktopStageSettings,
        style: Int = AwtFont.BOLD,
        sizePx: Float = 36f
    ): AwtFont {
        val customPath = resolveCustomFontPath(settings)
        if (customPath != null) {
            val file = File(customPath)
            val base = awtBaseFontCache[file.absolutePath] ?: try {
                AwtFont.createFont(AwtFont.TRUETYPE_FONT, file).also {
                    awtBaseFontCache[file.absolutePath] = it
                }
            } catch (_: Throwable) {
                null
            }
            if (base != null) {
                return base.deriveFont(style, sizePx)
            }
        }
        return AwtFont(builtInFamilyName(settings.lyricFontId), style, sizePx.toInt().coerceAtLeast(10))
    }

    private fun resolveCustomFontPath(settings: DesktopStageSettings): String? {
        val candidate = settings.customLyricFontPath.ifBlank {
            val id = settings.lyricFontId
            if (id !in setOf(FONT_ID_SEGOE_UI, FONT_ID_COMIC_SANS, FONT_ID_TREBUCHET, FONT_ID_IMPACT) && id.isNotBlank()) {
                id
            } else {
                ""
            }
        }
        if (candidate.isBlank()) return null
        return verifiedCustomFontPathCache.computeIfAbsent(candidate) { path ->
            val file = File(path)
            if (file.exists() && file.isFile) file.absolutePath else ""
        }.ifEmpty { null }
    }
}
