package com.example.midikaraokeplayer.player

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.midikaraokeplayer.model.SoundFontInfo
import com.example.midikaraokeplayer.model.SoundFontSource
import java.io.InputStream
import java.util.Locale

/**
 * Manages General MIDI SoundFont bank (.sf2 / .sf3) selection, RIFF/sfbk header validation,
 * atomic asset extraction, and active SoundFont persistence.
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

    @Volatile
    private var activeSoundFont: SoundFontInfo = defaultAssetSoundFont

    init {
        loadPersistedSoundFontFast()
        Thread({
            ensureSoundFontReadmeExists()
        }, "SoundFontManagerInit").start()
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
                    • Select any custom bank as your active General MIDI SoundFont!
                    """.trimIndent()
                )
            }
        }
    }

    fun getActiveSoundFont(): SoundFontInfo = activeSoundFont
    fun getSecondarySoundFont(): SoundFontInfo? = null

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

    private fun findBundledAssetPath(fileName: String): String? {
        return runCatching {
            val defaultDir = context.assets.list("defaultsounfont") ?: emptyArray()
            val soundfontsDir = context.assets.list("soundfonts") ?: emptyArray()
            val matchedDefault = defaultDir.firstOrNull { it.equals(fileName, ignoreCase = true) }
            if (matchedDefault != null) return@runCatching "defaultsounfont/$matchedDefault"
            val matchedSf = soundfontsDir.firstOrNull { it.equals(fileName, ignoreCase = true) }
            if (matchedSf != null) return@runCatching "soundfonts/$matchedSf"
            null
        }.getOrNull()
    }

    private fun extractBundledAsset(assetPath: String, targetFile: java.io.File): java.io.File? {
        runCatching {
            val minExpectedLength = if (assetPath.contains("Default", ignoreCase = true)) 10_000_000L else 1_000L
            if (!targetFile.exists() || targetFile.length() < minExpectedLength) {
                val tmpFile = java.io.File(targetFile.parentFile, "${targetFile.name}.tmp")
                context.assets.open(assetPath).use { input ->
                    tmpFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (tmpFile.exists() && tmpFile.length() >= minExpectedLength) {
                    if (targetFile.exists()) targetFile.delete()
                    tmpFile.renameTo(targetFile)
                } else {
                    runCatching { tmpFile.delete() }
                }
            }
        }
        return if (targetFile.exists() && targetFile.length() > 1000L) targetFile else null
    }

    @Volatile
    private var cachedDefaultFile: java.io.File? = null
    private val defaultFileLock = Any()

    fun getSoundFontFile(soundFont: SoundFontInfo): java.io.File? {
        if (soundFont.id == "asset_default") {
            synchronized(defaultFileLock) {
                val cached = cachedDefaultFile
                if (cached != null && cached.exists() && cached.length() > 1000L) {
                    return cached
                }

                // 1. Check if user placed a real Default.sf2 override in /sdcard/BosSing/SoundFonts/
                val extDefault = findExternalDefaultFile()
                val targetFile = java.io.File(context.filesDir, "Default.sf2")
                if (extDefault != null) {
                    // Purge any old cached Default.sf2 from internal filesDir
                    runCatching { if (targetFile.exists()) targetFile.delete() }
                    cachedDefaultFile = extDefault
                    return extDefault
                }

                // 2. Check if a bundled Default.sf2 asset still exists in APK assets
                val assetPath = findBundledDefaultAssetPath()
                if (assetPath != null) {
                    extractBundledAsset(assetPath, targetFile)?.let { extracted ->
                        cachedDefaultFile = extracted
                        return extracted
                    }
                } else {
                    // Bundled Default.sf2 was removed: delete stale cached Default.sf2 from context.filesDir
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
        }

        if (soundFont.source == SoundFontSource.BUNDLED_ASSET && soundFont.id.startsWith("asset_")) {
            val requestedFileName = soundFont.id.removePrefix("asset_")
            val assetPath = findBundledAssetPath(requestedFileName)
            if (assetPath != null) {
                val safeName = requestedFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val targetFile = java.io.File(context.filesDir, "bundled_$safeName")
                extractBundledAsset(assetPath, targetFile)?.let { return it }
            }
            return null
        }

        val uri = soundFont.uri ?: return null
        if (uri.scheme == android.content.ContentResolver.SCHEME_CONTENT) {
            val ext = if (soundFont.name.endsWith(".sf3", ignoreCase = true)) "sf3" else "sf2"
            val targetName = "custom_sf_${uri.hashCode()}.$ext"
            val cachedCustom = java.io.File(context.filesDir, targetName)
            if (cachedCustom.exists() && cachedCustom.length() > 100L) {
                return cachedCustom
            }
            runCatching {
                context.filesDir.listFiles()?.forEach { f ->
                    if (f.isFile && f.name.startsWith("custom_sf_") && f.name != targetName) {
                        f.delete()
                    }
                }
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
        // No-op compatibility stub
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

    private fun loadPersistedSoundFontFast() {
        runCatching {
            val savedId = prefs.getString("active_id", null)
            val savedName = prefs.getString("active_name", "") ?: ""
            val savedUriStr = prefs.getString("active_uri", "") ?: ""
            val savedSize = prefs.getString("active_size", "") ?: ""
            val savedSourceStr = prefs.getString("active_source", "") ?: ""
            val savedDesc = prefs.getString("active_desc", "") ?: ""

            if (savedId != null) {
                if (savedId == "asset_default" || savedId == "system_default" || savedName.equals("Default", ignoreCase = true) || savedName.equals("Android EAS General MIDI", ignoreCase = true)) {
                    activeSoundFont = defaultAssetSoundFont
                    return
                }
                val parsedUri = savedUriStr.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                val source = runCatching { SoundFontSource.valueOf(savedSourceStr) }.getOrDefault(SoundFontSource.CUSTOM_EXTERNAL)
                val fileExists = parsedUri == null || parsedUri.scheme != "file" || parsedUri.path?.let { java.io.File(it).exists() } == true
                if (savedName.isNotBlank() && fileExists && (parsedUri != null || source == SoundFontSource.BUNDLED_ASSET)) {
                    activeSoundFont = SoundFontInfo(
                        id = savedId,
                        name = savedName,
                        source = source,
                        uri = parsedUri,
                        description = savedDesc.ifBlank { "General MIDI SoundFont" },
                        sizeFormatted = savedSize.ifBlank { "Custom" }
                    )
                    return
                }
                val available = getAvailableSoundFonts()
                val match = available.firstOrNull { it.id == savedId || it.name.equals(savedName, ignoreCase = true) }
                if (match != null) {
                    activeSoundFont = match
                    return
                }
            }

            activeSoundFont = defaultAssetSoundFont
        }
    }

    fun scanBosSingSoundFonts(): List<SoundFontInfo> {
        val candidates = mutableListOf<java.io.File>()

        candidates.add(java.io.File("/storage/emulated/0/BosSing/SoundFonts"))
        candidates.add(java.io.File("/storage/emulated/0/BosSing/soundfonts"))
        candidates.add(java.io.File("/storage/emulated/0/BosSing"))
        candidates.add(java.io.File("/sdcard/BosSing/SoundFonts"))
        candidates.add(java.io.File("/sdcard/BosSing"))

        android.os.Environment.getExternalStorageDirectory()?.let { root ->
            candidates.add(java.io.File(root, "BosSing/SoundFonts"))
            candidates.add(java.io.File(root, "BosSing/soundfonts"))
            candidates.add(java.io.File(root, "BosSing"))
        }

        context.getExternalFilesDirs(null).filterNotNull().forEach { extDir ->
            val rootPath = extDir.absolutePath.substringBefore("/Android/data")
            if (rootPath.isNotEmpty()) {
                candidates.add(java.io.File(rootPath, "BosSing/SoundFonts"))
                candidates.add(java.io.File(rootPath, "BosSing"))
            }
        }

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
                    if (file.isFile && lower.endsWith(".sf2")) {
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

    fun getAvailableSoundFonts(): List<SoundFontInfo> {
        val result = mutableListOf<SoundFontInfo>()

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

        val scanned = scanBosSingSoundFonts()
            .filterNot { it.name.equals("Default", ignoreCase = true) }
            .toMutableList()

        val assetFolders = listOf("defaultsounfont", "soundfonts")
        for (folder in assetFolders) {
            runCatching {
                val assetFiles = context.assets.list(folder) ?: emptyArray()
                for (file in assetFiles) {
                    if (file.endsWith(".sf2", ignoreCase = true)) {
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

        val arachnoFonts = scanned.filter { it.name.contains("arachno", ignoreCase = true) }
        val otherFonts = scanned.filterNot { it.name.contains("arachno", ignoreCase = true) }

        result.addAll(arachnoFonts)
        result.addAll(otherFonts)

        if (activeSoundFont.source == SoundFontSource.CUSTOM_EXTERNAL &&
            result.none { it.id == activeSoundFont.id || it.name.equals(activeSoundFont.name, ignoreCase = true) }
        ) {
            result.add(activeSoundFont)
        }

        return result
    }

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

            if (fileName.endsWith(".sf3", ignoreCase = true)) {
                throw IllegalArgumentException("Compressed .sf3 SoundFonts are not supported on Android; please convert to uncompressed .sf2.")
            }

            val inputStream: InputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open stream for selected SoundFont.")

            inputStream.use { stream ->
                val header = ByteArray(12)
                val bytesRead = stream.read(header)
                if (bytesRead < 12) {
                    throw IllegalArgumentException("File is too small to be a valid SoundFont bank.")
                }

                val isRiff = header[0] == 'R'.code.toByte() &&
                        header[1] == 'I'.code.toByte() &&
                        header[2] == 'F'.code.toByte() &&
                        header[3] == 'F'.code.toByte()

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
