package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver
import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.CompletableFuture

/**
 * Metadata record describing an available SoundFont (.sf2 / .sf3) bank.
 */
data class SoundFontBankInfo(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val sizeMb: Double,
    val isActive: Boolean,
    val isDefault: Boolean,
    val isCustomImported: Boolean = false
)

/**
 * SoundFont Bank Manager for BosSingKaraokePC (:desktop).
 * Discovers, imports, persists, switches (off the JavaFX UI thread), and manages .sf2/.sf3 banks.
 */
object DesktopSoundFontManager {

    private val supportedExtensions = setOf("sf2", "sf3")

    private fun normalizePathKey(path: String): String {
        return runCatching { File(path).canonicalPath.lowercase() }
            .getOrElse { File(path).absolutePath.lowercase() }
    }

    /**
     * Resolves candidate SoundFont directories in priority order.
     */
    fun getSoundFontDirectories(
        repository: DesktopBlobSongLibraryRepository? = null,
        extraDirs: List<File> = emptyList()
    ): List<File> {
        val appBaseDir = DesktopAppDirectoryResolver.resolveAppRootDir()
        val repoRoot = repository?.activeBosSingDirectory ?: appBaseDir
        val userHome = System.getProperty("user.home") ?: ""

        val candidates = mutableListOf<File>().apply {
            addAll(extraDirs)
            add(File(repoRoot, "Assets/SoundFonts"))
            add(File(repoRoot, "SoundFonts"))
            add(File(repoRoot, "soundfonts"))
            add(File(repoRoot, "Assets/sf2"))
            add(File(appBaseDir, "Assets/SoundFonts"))
            add(File(appBaseDir, "SoundFonts"))
            add(File(appBaseDir, "Assets/sf2"))
            add(File(appBaseDir, "build/install/desktop/Assets/SoundFonts"))
            add(File(appBaseDir, "release_staging/BosSingKaraokePC/Assets/SoundFonts"))
            add(File(userHome, "Documents/BosSing/Assets/SoundFonts"))
            add(File(userHome, "Documents/BosSing/SoundFonts"))
        }

        val seen = mutableSetOf<String>()
        return candidates.filter { dir ->
            val key = normalizePathKey(dir.absolutePath)
            seen.add(key)
        }
    }

    /**
     * Resolves the writable managed SoundFonts directory used when copying imported .sf2 files.
     */
    fun getManagedSoundFontDir(repository: DesktopBlobSongLibraryRepository? = null): File {
        val appBaseDir = DesktopAppDirectoryResolver.resolveAppRootDir()
        val repoRoot = repository?.activeBosSingDirectory
        val preferred = when {
            repoRoot != null && File(repoRoot, "Assets/SoundFonts").exists() -> File(repoRoot, "Assets/SoundFonts")
            repoRoot != null && File(repoRoot, "SoundFonts").exists() -> File(repoRoot, "SoundFonts")
            File(appBaseDir, "Assets/SoundFonts").exists() -> File(appBaseDir, "Assets/SoundFonts")
            else -> {
                val localAppData = System.getenv("LOCALAPPDATA")
                if (!localAppData.isNullOrBlank()) {
                    File(localAppData, "BosSingKaraokePC/SoundFonts")
                } else {
                    File(appBaseDir, "Assets/SoundFonts")
                }
            }
        }
        runCatching { preferred.mkdirs() }
        return preferred
    }

    /**
     * Scans all SoundFont directories + imported paths and returns discovered banks with sizes and flags.
     * Missing or unreadable files are skipped safely without throwing.
     */
    fun scanBanks(
        repository: DesktopBlobSongLibraryRepository? = null,
        extraDirs: List<File> = emptyList(),
        settings: DesktopStageSettings? = null,
        activeSoundFontPath: String = DesktopAudioEngine.getActiveSoundFontPath()
    ): List<SoundFontBankInfo> {
        val effectiveSettings = settings ?: DesktopStageSettingsManager.loadSettings()
        val defaultPath = effectiveSettings.effectiveSoundFontPath
        val defaultKey = if (defaultPath.isNotBlank()) normalizePathKey(defaultPath) else ""
        val activeKey = if (activeSoundFontPath.isNotBlank() && activeSoundFontPath != "<memory_bytes>") {
            normalizePathKey(activeSoundFontPath)
        } else ""

        val importedKeys = effectiveSettings.importedSoundFontPaths
            .filter { it.isNotBlank() }
            .map { normalizePathKey(it) }
            .toSet()

        val discovered = linkedMapOf<String, Pair<File, Boolean>>()

        // 1. Scan directory candidates
        for (dir in getSoundFontDirectories(repository, extraDirs)) {
            if (!dir.exists() || !dir.isDirectory) continue
            val files = runCatching {
                dir.listFiles { f ->
                    f.isFile && f.extension.lowercase() in supportedExtensions && f.length() >= 100L
                }
            }.getOrNull() ?: continue

            for (file in files) {
                val key = normalizePathKey(file.absolutePath)
                if (!discovered.containsKey(key)) {
                    discovered[key] = file to (key in importedKeys)
                }
            }
        }

        // 2. Include valid persisted imported paths + active/default paths even if outside standard dirs
        val extraFilePaths = buildList {
            addAll(effectiveSettings.importedSoundFontPaths)
            if (defaultPath.isNotBlank()) add(defaultPath)
            if (activeSoundFontPath.isNotBlank() && activeSoundFontPath != "<memory_bytes>") add(activeSoundFontPath)
        }

        for (rawPath in extraFilePaths) {
            if (rawPath.isBlank()) continue
            val file = File(rawPath)
            if (!file.exists() || !file.isFile || file.length() < 100L) continue
            if (file.extension.lowercase() !in supportedExtensions) continue
            val key = normalizePathKey(file.absolutePath)
            val isImported = key in importedKeys || discovered[key]?.second == true
            discovered[key] = file to isImported
        }

        return discovered.entries.map { (key, entry) ->
            val (file, isImported) = entry
            val bytes = file.length().coerceAtLeast(0L)
            val mb = bytes / (1024.0 * 1024.0)
            SoundFontBankInfo(
                name = file.name,
                path = file.absolutePath,
                sizeBytes = bytes,
                sizeMb = mb,
                isActive = activeKey.isNotEmpty() && key == activeKey,
                isDefault = defaultKey.isNotEmpty() && key == defaultKey,
                isCustomImported = isImported
            )
        }.sortedWith(
            compareByDescending<SoundFontBankInfo> { it.isActive }
                .thenByDescending { it.isDefault }
                .thenBy { it.name.lowercase() }
        )
    }

    /**
     * Imports an external .sf2/.sf3 file, optionally copying it into [targetDir], and persists its path in settings.
     */
    @JvmOverloads
    fun importSoundFont(
        sourceFile: File,
        settings: DesktopStageSettings = DesktopStageSettingsManager.loadSettings(),
        settingsFile: File? = null,
        copyToManagedDir: Boolean = false,
        targetDir: File? = null,
        repository: DesktopBlobSongLibraryRepository? = null
    ): Pair<File?, DesktopStageSettings> {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() < 100L) {
            return null to settings
        }
        if (sourceFile.extension.lowercase() !in supportedExtensions) {
            return null to settings
        }

        val finalFile = if (copyToManagedDir) {
            val destDir = targetDir ?: getManagedSoundFontDir(repository)
            runCatching { destDir.mkdirs() }
            val destFile = File(destDir, sourceFile.name)
            runCatching {
                if (normalizePathKey(sourceFile.absolutePath) != normalizePathKey(destFile.absolutePath)) {
                    Files.copy(sourceFile.toPath(), destFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
                destFile
            }.getOrElse { sourceFile }
        } else {
            sourceFile
        }

        val finalKey = normalizePathKey(finalFile.absolutePath)
        val updatedImports = settings.importedSoundFontPaths.toMutableList()
        if (updatedImports.none { normalizePathKey(it) == finalKey }) {
            updatedImports.add(finalFile.absolutePath)
        }

        val updatedSettings = settings.copy(importedSoundFontPaths = updatedImports)
        DesktopStageSettingsManager.saveSettings(updatedSettings, settingsFile)
        return finalFile to updatedSettings
    }

    /**
     * Marks the given bank path as the default SoundFont persisted in DesktopStageSettings.
     */
    @JvmOverloads
    fun setDefaultBank(
        bankPath: String,
        settings: DesktopStageSettings = DesktopStageSettingsManager.loadSettings(),
        settingsFile: File? = null
    ): DesktopStageSettings {
        val updated = settings.copy(
            selectedSoundFontPath = bankPath,
            customSoundFontPath = bankPath
        )
        DesktopStageSettingsManager.saveSettings(updated, settingsFile)
        return updated
    }

    /**
     * Removes a bank from importedSoundFontPaths (and clears default if it matches).
     * Never crashes if the file is already missing on disk.
     */
    @JvmOverloads
    fun removeBank(
        bankPath: String,
        settings: DesktopStageSettings = DesktopStageSettingsManager.loadSettings(),
        settingsFile: File? = null,
        deleteFileIfInManagedDir: Boolean = false,
        managedDir: File? = null
    ): DesktopStageSettings {
        val targetKey = normalizePathKey(bankPath)
        val remainingImports = settings.importedSoundFontPaths.filterNot {
            normalizePathKey(it) == targetKey
        }
        val matchesDefault = settings.effectiveSoundFontPath.isNotBlank() &&
            normalizePathKey(settings.effectiveSoundFontPath) == targetKey

        if (deleteFileIfInManagedDir && managedDir != null) {
            runCatching {
                val targetFile = File(bankPath)
                val managedKey = normalizePathKey(managedDir.absolutePath)
                val parentKey = targetFile.parentFile?.let { normalizePathKey(it.absolutePath) }
                if (parentKey == managedKey && targetFile.exists() && targetFile.isFile) {
                    targetFile.delete()
                }
            }
        }

        val updated = settings.copy(
            importedSoundFontPaths = remainingImports,
            selectedSoundFontPath = if (matchesDefault) "" else settings.selectedSoundFontPath,
            customSoundFontPath = if (matchesDefault) "" else settings.customSoundFontPath
        )
        DesktopStageSettingsManager.saveSettings(updated, settingsFile)
        return updated
    }

    /**
     * Switches the active SoundFont asynchronously off the JavaFX Application Thread.
     */
    @JvmOverloads
    fun activateBankAsync(
        bankPath: String,
        midiPlayer: DesktopMidiPlayer? = null,
        showHud: Boolean = true,
        onStatusChanged: ((isLoading: Boolean, statusText: String) -> Unit)? = null,
        onComplete: ((Boolean) -> Unit)? = null
    ): CompletableFuture<Boolean> {
        val bankFile = File(bankPath)
        if (!bankFile.exists() || !bankFile.isFile || bankFile.length() < 100L) {
            onStatusChanged?.invoke(false, "SoundFont file missing: ${bankFile.name}")
            onComplete?.invoke(false)
            return CompletableFuture.completedFuture(false)
        }

        onStatusChanged?.invoke(true, "Loading SoundFont: ${bankFile.name}...")

        val future = if (midiPlayer != null) {
            midiPlayer.loadSoundFontAsync(bankFile, showHud = showHud)
        } else {
            DesktopAudioEngine.loadSoundFontAsync(bankFile.absolutePath)
        }

        return future.whenComplete { ok, _ ->
            val success = ok == true
            val msg = if (success) {
                "Active Bank: ${bankFile.name} (${DesktopAudioEngine.getInstrumentCount()} inst)"
            } else {
                "Failed to load ${bankFile.name}"
            }
            onStatusChanged?.invoke(false, msg)
            onComplete?.invoke(success)
        }
    }
}
