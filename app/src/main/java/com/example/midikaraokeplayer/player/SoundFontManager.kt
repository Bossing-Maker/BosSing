package com.example.midikaraokeplayer.player

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.midikaraokeplayer.model.SoundFontInfo
import com.example.midikaraokeplayer.model.SoundFontSource
import java.io.InputStream
import java.util.Locale

/**
 * Manages General MIDI SoundFont banks (.sf2 / .sf3), validation of SoundFont headers (RIFF/sfbk),
 * anti-clipping attenuation, and active soundfont persistence.
 */
class SoundFontManager(private val context: Context) {

    // Default Bundled General MIDI SoundFont bank (defaultsounfont/Default.sf2)
    private val defaultAssetSoundFont = SoundFontInfo(
        id = "asset_default",
        name = "Default",
        source = SoundFontSource.BUNDLED_ASSET,
        description = "BosSing Primary General MIDI SoundFont bank",
        sizeFormatted = "Built-in"
    )

    private val prefs = context.getSharedPreferences("soundfont_prefs", Context.MODE_PRIVATE)

    private var activeSoundFont: SoundFontInfo = defaultAssetSoundFont
    private var secondarySoundFont: SoundFontInfo? = null

    init {
        ensureSoundFontReadmeExists()
        loadPersistedSoundFont()
        loadPersistedSecondarySoundFont()
    }

    private fun ensureSoundFontReadmeExists() {
        runCatching {
            val sfDir = java.io.File("/sdcard/BosSing/SoundFonts")
            if (!sfDir.exists()) sfDir.mkdirs()
            val readme = java.io.File(sfDir, "readme.txt")
            if (!readme.exists()) {
                readme.writeText(
                    """
                    ===================================================================
                                   BOSSING CUSTOM SOUNDFONT BANK DIRECTORY
                    ===================================================================

                    Place your custom General MIDI SoundFont files (.sf2 or .sf3) here.

                    • They will appear automatically in BosSing Settings -> SoundFont Banks Manager.
                    • Select any bank as Primary GM or Secondary HD Sound Layer!
                    """.trimIndent()
                )
            }
        }
    }

    fun getActiveSoundFont(): SoundFontInfo = activeSoundFont
    fun getSecondarySoundFont(): SoundFontInfo? = secondarySoundFont

    private fun findExternalDefaultFile(): java.io.File? {
        val candidates = mutableListOf(
            java.io.File("/storage/emulated/0/BosSing/SoundFonts/Default.sf2"),
            java.io.File("/sdcard/BosSing/SoundFonts/Default.sf2"),
            java.io.File("/storage/emulated/0/BosSing/Default.sf2"),
            java.io.File("/sdcard/BosSing/Default.sf2")
        )
        runCatching {
            android.os.Environment.getExternalStorageDirectory()?.let { root ->
                candidates.add(java.io.File(root, "BosSing/SoundFonts/Default.sf2"))
                candidates.add(java.io.File(root, "BosSing/Default.sf2"))
            }
        }
        return candidates.firstOrNull { it.exists() && it.isFile && it.length() > 1000L }
    }

    private fun findBundledDefaultAssetPath(): String? {
        return runCatching {
            val defaultDir = context.assets.list("defaultsounfont") ?: emptyArray()
            val soundfontsDir = context.assets.list("soundfonts") ?: emptyArray()
            when {
                defaultDir.any { it.equals("Default.sf2", ignoreCase = true) } -> "defaultsounfont/Default.sf2"
                soundfontsDir.any { it.equals("Default.sf2", ignoreCase = true) } -> "soundfonts/Default.sf2"
                else -> null
            }
        }.getOrNull()
    }

    private var cachedDefaultFile: java.io.File? = null

    fun getSoundFontFile(soundFont: SoundFontInfo): java.io.File? {
        if (soundFont.id == "asset_default" || soundFont.source == SoundFontSource.BUNDLED_ASSET) {
            val cached = cachedDefaultFile
            if (cached != null && cached.exists() && cached.length() > 1000L) {
                return cached
            }

            // 1. Check if user placed a real Default.sf2 override in /sdcard/BosSing/SoundFonts/
            val extDefault = findExternalDefaultFile()
            val targetFile = java.io.File(context.filesDir, "Default.sf2")
            if (extDefault != null) {
                // Purge any old cached 642 KB Default.sf2 from internal filesDir
                runCatching { if (targetFile.exists()) targetFile.delete() }
                cachedDefaultFile = extDefault
                return extDefault
            }

            // 2. Check if a bundled Default.sf2 asset still exists in APK assets
            val assetPath = findBundledDefaultAssetPath()
            if (assetPath != null) {
                runCatching {
                    val expectedSize = runCatching {
                        context.assets.openFd(assetPath).use { it.length }
                    }.getOrDefault(-1L)

                    if (!targetFile.exists() || targetFile.length() < 1000L || (expectedSize > 0L && targetFile.length() != expectedSize)) {
                        context.assets.open(assetPath).use { input ->
                            targetFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                    }
                }
                if (targetFile.exists() && targetFile.length() > 0) {
                    cachedDefaultFile = targetFile
                    return targetFile
                }
            } else {
                // Bundled Default.sf2 was removed: delete stale cached 642 KB Default.sf2 from context.filesDir
                runCatching { if (targetFile.exists()) targetFile.delete() }
            }

            // 3. Auto-fallback to the first available external SoundFont in BosSing/SoundFonts
            val firstExternal = scanBosSingSoundFonts().firstOrNull()?.uri?.path?.let { java.io.File(it) }
            if (firstExternal != null && firstExternal.exists()) {
                cachedDefaultFile = firstExternal
                return firstExternal
            }
            return null
        }

        val uri = soundFont.uri ?: return null
        if (uri.scheme == android.content.ContentResolver.SCHEME_CONTENT) {
            val ext = if (soundFont.name.endsWith(".sf3", ignoreCase = true)) "sf3" else "sf2"
            val cachedCustom = java.io.File(context.filesDir, "custom_sf_${uri.hashCode()}.$ext")
            if (cachedCustom.exists() && cachedCustom.length() > 100L) {
                return cachedCustom
            }
            return runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    cachedCustom.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (cachedCustom.exists() && cachedCustom.length() > 100L) cachedCustom else null
            }.getOrNull()
        }
        val path = uri.path ?: return null
        val file = java.io.File(path)
        return if (file.exists()) file else null
    }

    var onSoundFontChangedListener: (() -> Unit)? = null

    fun setActiveSoundFont(soundFont: SoundFontInfo) {
        cachedDefaultFile = null
        activeSoundFont = soundFont
        savePersistedSoundFont(soundFont)
        onSoundFontChangedListener?.invoke()
    }

    fun setSecondarySoundFont(soundFont: SoundFontInfo?) {
        secondarySoundFont = soundFont
        savePersistedSecondarySoundFont(soundFont)
        onSoundFontChangedListener?.invoke()
    }

    private fun savePersistedSecondarySoundFont(soundFont: SoundFontInfo?) {
        runCatching {
            if (soundFont == null) {
                prefs.edit()
                    .remove("sec_active_id")
                    .remove("sec_active_name")
                    .remove("sec_active_uri")
                    .apply()
            } else {
                prefs.edit()
                    .putString("sec_active_id", soundFont.id)
                    .putString("sec_active_name", soundFont.name)
                    .putString("sec_active_uri", soundFont.uri?.toString() ?: "")
                    .apply()
            }
        }
    }

    private fun loadPersistedSecondarySoundFont() {
        runCatching {
            val savedId = prefs.getString("sec_active_id", null) ?: return
            val savedName = prefs.getString("sec_active_name", "") ?: ""
            val available = getAvailableSoundFonts()
            secondarySoundFont = available.firstOrNull { it.id == savedId || it.name.equals(savedName, ignoreCase = true) }
        }
    }

    private fun savePersistedSoundFont(soundFont: SoundFontInfo) {
        runCatching {
            prefs.edit()
                .putString("active_id", soundFont.id)
                .putString("active_name", soundFont.name)
                .putString("active_uri", soundFont.uri?.toString() ?: "")
                .putString("active_size", soundFont.sizeFormatted)
                .putString("active_source", soundFont.source.name)
                .putString("active_desc", soundFont.description)
                .apply()
        }
    }

    private fun loadPersistedSoundFont() {
        runCatching {
            val savedId = prefs.getString("active_id", null)
            val savedName = prefs.getString("active_name", "") ?: ""

            val available = getAvailableSoundFonts()

            if (savedId != null) {
                if (savedId == "asset_default" || savedId == "system_default" || savedName.equals("Default", ignoreCase = true) || savedName.equals("Android EAS General MIDI", ignoreCase = true)) {
                    activeSoundFont = defaultAssetSoundFont
                    return
                }

                val match = available.firstOrNull { it.id == savedId || it.name.equals(savedName, ignoreCase = true) }
                if (match != null) {
                    activeSoundFont = match
                    return
                }
            }

            activeSoundFont = defaultAssetSoundFont
        }
    }

    /**
     * Automatically scans BosSing/SoundFonts and BosSing/ directories across internal and external storage
     * for available .sf2 / .sf3 SoundFont banks.
     */
    fun scanBosSingSoundFonts(): List<SoundFontInfo> {
        val candidates = mutableListOf<java.io.File>()

        // 1. Common internal / emulated storage locations
        candidates.add(java.io.File("/storage/emulated/0/BosSing/SoundFonts"))
        candidates.add(java.io.File("/storage/emulated/0/BosSing/soundfonts"))
        candidates.add(java.io.File("/storage/emulated/0/BosSing"))
        candidates.add(java.io.File("/sdcard/BosSing/SoundFonts"))
        candidates.add(java.io.File("/sdcard/BosSing"))

        // 2. Android standard external storage directory
        android.os.Environment.getExternalStorageDirectory()?.let { root ->
            candidates.add(java.io.File(root, "BosSing/SoundFonts"))
            candidates.add(java.io.File(root, "BosSing/soundfonts"))
            candidates.add(java.io.File(root, "BosSing"))
        }

        // 3. Removable MicroSD cards and secondary external storage volumes
        context.getExternalFilesDirs(null).filterNotNull().forEach { extDir ->
            val rootPath = extDir.absolutePath.substringBefore("/Android/data")
            if (rootPath.isNotEmpty()) {
                candidates.add(java.io.File(rootPath, "BosSing/SoundFonts"))
                candidates.add(java.io.File(rootPath, "BosSing"))
            }
        }

        // 4. App-specific fallback paths
        context.getExternalFilesDir(null)?.let {
            candidates.add(java.io.File(it, "BosSing/SoundFonts"))
            candidates.add(java.io.File(it, "BosSing"))
        }
        candidates.add(java.io.File(context.filesDir, "BosSing/SoundFonts"))
        candidates.add(java.io.File(context.filesDir, "BosSing"))

        val foundList = mutableListOf<SoundFontInfo>()
        val seenPaths = mutableSetOf<String>()

        for (dir in candidates) {
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { file ->
                    val lower = file.name.lowercase(Locale.ROOT)
                    if (file.isFile && (lower.endsWith(".sf2") || lower.endsWith(".sf3"))) {
                        if (seenPaths.add(lower)) {
                            val sizeStr = formatSize(file.length())
                            val parentName = file.parentFile?.name ?: "BosSing"
                            foundList.add(
                                SoundFontInfo(
                                    id = "bossing_${file.name}",
                                    name = file.nameWithoutExtension,
                                    source = SoundFontSource.CUSTOM_EXTERNAL,
                                    uri = Uri.fromFile(file),
                                    description = "BosSing/$parentName • $sizeStr",
                                    sizeFormatted = sizeStr
                                )
                            )
                        }
                    }
                }
            }
        }

        return foundList.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    /**
     * Lists all available sound bank options (Default at the top, secondly Arachno SoundFont, then others).
     */
    fun getAvailableSoundFonts(): List<SoundFontInfo> {
        val result = mutableListOf<SoundFontInfo>()

        // 1. Put "Default" at the very top (index 0). If an external Default.sf2 override exists in BosSing/SoundFonts, display its real size!
        val extDefault = findExternalDefaultFile()
        val topDefault = if (extDefault != null) {
            val sizeStr = formatSize(extDefault.length())
            defaultAssetSoundFont.copy(
                description = "BosSing Primary GM SoundFont • $sizeStr",
                sizeFormatted = sizeStr
            )
        } else {
            defaultAssetSoundFont
        }
        result.add(topDefault)

        // 2. Discover SoundFonts automatically in BosSing/SoundFonts and BosSing/ (excluding Default.sf2 since it's merged into index 0)
        val scanned = scanBosSingSoundFonts()
            .filterNot { it.name.equals("Default", ignoreCase = true) }
            .toMutableList()

        // 3. Check for bundled assets in `assets/defaultsounfont/` or `assets/soundfonts/`
        val assetFolders = listOf("defaultsounfont", "soundfonts")
        for (folder in assetFolders) {
            runCatching {
                val assetFiles = context.assets.list(folder) ?: emptyArray()
                for (file in assetFiles) {
                    if (file.endsWith(".sf2", ignoreCase = true) || file.endsWith(".sf3", ignoreCase = true)) {
                        val name = file.substringBeforeLast('.')
                        if (!name.equals("Default", ignoreCase = true) && scanned.none { it.name.equals(name, ignoreCase = true) }) {
                            scanned.add(
                                SoundFontInfo(
                                    id = "asset_$file",
                                    name = name,
                                    source = SoundFontSource.BUNDLED_ASSET,
                                    description = "Bundled General MIDI SoundFont bank",
                                    sizeFormatted = "Bundled Asset"
                                )
                            )
                        }
                    }
                }
            }
        }

        // 4. Place Arachno SoundFont secondly right after Default
        val arachnoFonts = scanned.filter { it.name.contains("arachno", ignoreCase = true) }
        val otherFonts = scanned.filterNot { it.name.contains("arachno", ignoreCase = true) }

        result.addAll(arachnoFonts)
        result.addAll(otherFonts)

        // 5. Include user custom SoundFont if active and not already in list
        if (activeSoundFont.source == SoundFontSource.CUSTOM_EXTERNAL &&
            result.none { it.id == activeSoundFont.id || it.name.equals(activeSoundFont.name, ignoreCase = true) }
        ) {
            result.add(activeSoundFont)
        }

        return result
    }

    /**
     * Validates that the selected file is a valid SoundFont 2 (RIFF 'sfbk') bank.
     * Header structure:
     * - Bytes 0..3: "RIFF" (52 49 46 46)
     * - Bytes 4..7: File size - 8
     * - Bytes 8..11: "sfbk" (73 66 62 6B)
     */
    fun validateAndLoadSoundFont(uri: Uri): Result<SoundFontInfo> {
        return runCatching {
            var fileName = "CustomSoundFont.sf2"
            var fileSize = 0L

            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIndex != -1) fileName = cursor.getString(nameIndex) ?: fileName
                    if (sizeIndex != -1) fileSize = cursor.getLong(sizeIndex)
                }
            }

            val inputStream: InputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open stream for selected SoundFont.")

            inputStream.use { stream ->
                val header = ByteArray(12)
                val bytesRead = stream.read(header)
                if (bytesRead < 12) {
                    throw IllegalArgumentException("File is too small to be a valid SoundFont bank.")
                }

                // Check "RIFF"
                val isRiff = header[0] == 'R'.code.toByte() &&
                        header[1] == 'I'.code.toByte() &&
                        header[2] == 'F'.code.toByte() &&
                        header[3] == 'F'.code.toByte()

                // Check "sfbk"
                val isSfbk = header[8] == 's'.code.toByte() &&
                        header[9] == 'f'.code.toByte() &&
                        header[10] == 'b'.code.toByte() &&
                        header[11] == 'k'.code.toByte()

                if (!isRiff || !isSfbk) {
                    throw IllegalArgumentException("Invalid SoundFont format: Missing RIFF/sfbk signature.")
                }
            }

            val formattedSize = formatSize(fileSize)
            val info = SoundFontInfo(
                id = "custom_${uri.hashCode()}",
                name = fileName.substringBeforeLast('.'),
                source = SoundFontSource.CUSTOM_EXTERNAL,
                description = "Custom General MIDI SoundFont ($formattedSize)",
                uri = uri,
                sizeFormatted = formattedSize
            )

            activeSoundFont = info
            savePersistedSoundFont(info)
            onSoundFontChangedListener?.invoke()
            info
        }
    }

    private fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "Unknown"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.ROOT, "%.1f MB", mb)
        } else {
            val kb = bytes / 1024.0
            String.format(Locale.ROOT, "%.1f KB", kb)
        }
    }
}
