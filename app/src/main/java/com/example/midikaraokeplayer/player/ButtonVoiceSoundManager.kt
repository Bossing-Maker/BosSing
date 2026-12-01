package com.example.midikaraokeplayer.player

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * High-performance, low-latency audio manager for numeric keypad button voices (0-9).
 *
 * Scans `/sdcard/BosSing/Button Voice Sounds/` and related storage paths for:
 * - n0.mp3 (voice for number 0)
 * - n1.mp3 (voice for number 1)
 * - n2.mp3 (voice for number 2)
 * - n3.mp3 (voice for number 3)
 * - n4.mp3 (voice for number 4)
 * - n5.mp3 (voice for number 5)
 * - n6.mp3 (voice for number 6)
 * - n7.mp3 (voice for number 7)
 * - n8.mp3 (voice for number 8)
 * - n9.mp3 (voice for number 9)
 *
 * Uses Android [SoundPool] for instant, zero-latency playback with automatic voice-interrupt
 * so rapid dialing ("1-2-3-4-5-6") produces clean, crisp individual speech feedback.
 */
class ButtonVoiceSoundManager(private val context: Context) {

    companion object {
        private const val TAG = "ButtonVoiceSoundManager"
        private const val PREFS_NAME = "button_voice_prefs"
        private const val KEY_VOICE_ENABLED = "button_voice_enabled"

        /**
         * Resolves the canonical file name for a given digit.
         */
        fun getSoundFileName(digit: Char): String = "n$digit.mp3"
    }

    private val prefs by lazy {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } catch (_: Exception) {
            null
        }
    }

    var isEnabled: Boolean
        get() = prefs?.getBoolean(KEY_VOICE_ENABLED, true) ?: true
        set(value) {
            prefs?.edit()?.putBoolean(KEY_VOICE_ENABLED, value)?.apply()
        }

    private val soundPoolLock = Any()
    private val fallbackLock = Any()
    private val fallbackGen = AtomicLong(0L)
    private val fallbackExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ButtonVoiceFallback").apply { isDaemon = true }
    }
    @Volatile
    private var isReleased = false
    private var soundPool: SoundPool? = null
    private val soundIdMap = ConcurrentHashMap<Char, Int>()
    private val loadedSoundIds = ConcurrentHashMap<Int, Boolean>()
    private var currentStreamId: Int = 0
    private var fallbackPlayer: MediaPlayer? = null

    init {
        initSoundPool()
    }

    private fun initSoundPool() {
        try {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .build()

            soundPool = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(audioAttributes)
                .build().apply {
                    setOnLoadCompleteListener { _, sampleId, status ->
                        if (status == 0) {
                            loadedSoundIds[sampleId] = true
                        } else {
                            Log.w(TAG, "Failed to load sample ID: $sampleId, status=$status")
                        }
                    }
                }

            preloadSounds()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize SoundPool", e)
        }
    }

    /**
     * Extracts bundled APK asset voice files to internal app storage cache
     * so that SoundPool and MediaPlayer can reliably load them without openFd compression issues.
     */
    fun getInternalAssetCacheFile(digit: Char): File {
        val dir = File(context.filesDir, "ButtonVoiceSounds")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "n$digit.mp3")
        if (!file.exists() || file.length() == 0L) {
            val assetCandidates = listOf(
                "ButtonVoiceSounds/n$digit.mp3",
                "ButtonVoiceSound/n$digit.mp3",
                "ButtonVoiceSounds/$digit.mp3",
                "ButtonVoiceSound/$digit.mp3"
            )
            for (candidate in assetCandidates) {
                try {
                    context.assets.open(candidate).use { input ->
                        file.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (file.exists() && file.length() > 0L) break
                } catch (_: Exception) {}
            }
        }
        return file
    }

    /**
     * Preloads sound files for digits '0' through '9' into SoundPool memory.
     * Checks external storage override first (/sdcard/BosSing/ButtonVoiceSound/),
     * then extracts and loads bundled APK assets into SoundPool.
     */
    fun preloadSounds() {
        synchronized(soundPoolLock) {
            if (isReleased || soundPool == null) return
        }
        Thread({
            for (digit in '0'..'9') {
                if (isReleased) break
                if (soundIdMap.containsKey(digit)) continue

                // 1. External SD card override
                val file = findVoiceFile(digit)
                if (file != null && file.exists() && file.length() > 0) {
                    try {
                        val soundId = synchronized(soundPoolLock) {
                            if (isReleased) 0 else soundPool?.load(file.absolutePath, 1) ?: 0
                        }
                        if (soundId > 0) {
                            soundIdMap[digit] = soundId
                            continue
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error loading voice for digit $digit from ${file.absolutePath}", e)
                    }
                }

                // 2. Internal Cache File from Bundled Assets (guaranteed uncompressed file on disk)
                try {
                    val cacheFile = getInternalAssetCacheFile(digit)
                    if (cacheFile.exists() && cacheFile.length() > 0L) {
                        val soundId = synchronized(soundPoolLock) {
                            if (isReleased) 0 else soundPool?.load(cacheFile.absolutePath, 1) ?: 0
                        }
                        if (soundId > 0) {
                            soundIdMap[digit] = soundId
                            continue
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading cached asset voice for digit $digit", e)
                }
            }
        }, "ButtonVoicePreloader").start()
    }

    /**
     * Resolves the voice audio file for the specified digit ('0'..'9') across storage paths,
     * falling back to internal asset cache if no external override exists.
     */
    fun findVoiceFile(digit: Char): File? {
        val fileName = getSoundFileName(digit)
        val candidates = mutableListOf<File>()

        // 1. Standard internal / emulated storage paths
        candidates.add(File("/storage/emulated/0/BosSing/Button Voice Sounds", fileName))
        candidates.add(File("/sdcard/BosSing/Button Voice Sounds", fileName))
        candidates.add(File("/storage/emulated/0/BosSing/Button Voice Sound", fileName))
        candidates.add(File("/sdcard/BosSing/Button Voice Sound", fileName))
        candidates.add(File("/storage/emulated/0/BosSing", fileName))
        candidates.add(File("/sdcard/BosSing", fileName))

        // 2. Android external storage directory
        try {
            android.os.Environment.getExternalStorageDirectory()?.let { root ->
                candidates.add(File(root, "BosSing/Button Voice Sounds/$fileName"))
                candidates.add(File(root, "BosSing/Button Voice Sound/$fileName"))
                candidates.add(File(root, "BosSing/$fileName"))
            }
        } catch (_: Exception) {}

        // 3. Removable SD cards
        try {
            context.getExternalFilesDirs(null).filterNotNull().forEach { extDir ->
                val rootPath = extDir.absolutePath.substringBefore("/Android/data")
                if (rootPath.isNotEmpty()) {
                    candidates.add(File(rootPath, "BosSing/Button Voice Sounds/$fileName"))
                    candidates.add(File(rootPath, "BosSing/Button Voice Sound/$fileName"))
                    candidates.add(File(rootPath, "BosSing/$fileName"))
                }
            }
        } catch (_: Exception) {}

        // 4. App-specific fallback
        try {
            context.getExternalFilesDir(null)?.let {
                candidates.add(File(it, "BosSing/Button Voice Sounds/$fileName"))
                candidates.add(File(it, "BosSing/$fileName"))
            }
        } catch (_: Exception) {}

        for (candidate in candidates) {
            if (candidate.exists() && candidate.isFile && candidate.length() > 0) {
                return candidate
            }
        }

        // Case-insensitive directory scan fallback
        val dirCandidates = listOf(
            "/storage/emulated/0/BosSing/Button Voice Sounds",
            "/sdcard/BosSing/Button Voice Sounds",
            "/storage/emulated/0/BosSing/Button Voice Sound",
            "/sdcard/BosSing/Button Voice Sound",
            "/storage/emulated/0/BosSing",
            "/sdcard/BosSing"
        )

        for (dirPath in dirCandidates) {
            val dir = File(dirPath)
            if (dir.exists() && dir.isDirectory) {
                val match = dir.listFiles()?.firstOrNull { it.name.equals(fileName, ignoreCase = true) }
                if (match != null && match.length() > 0) return match
            }
        }

        // 5. Internal asset cache fallback
        val internalFile = getInternalAssetCacheFile(digit)
        if (internalFile.exists() && internalFile.length() > 0L) {
            return internalFile
        }

        return null
    }

    /**
     * Retrieves the audio bytes for the given digit ('0'..'9') to serve over the Web Remote API.
     */
    fun getVoiceBytes(digit: Char): ByteArray? {
        val file = findVoiceFile(digit)
        if (file != null && file.exists() && file.length() > 0L) {
            try {
                return file.readBytes()
            } catch (_: Exception) {}
        }
        val cacheFile = getInternalAssetCacheFile(digit)
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            try {
                return cacheFile.readBytes()
            } catch (_: Exception) {}
        }
        val assetCandidates = listOf(
            "ButtonVoiceSounds/n$digit.mp3",
            "ButtonVoiceSound/n$digit.mp3"
        )
        for (candidate in assetCandidates) {
            try {
                return context.assets.open(candidate).use { it.readBytes() }
            } catch (_: Exception) {}
        }
        return null
    }

    /**
     * Plays the corresponding voice sound for the pressed digit ('0'..'9').
     * Stops the previous digit voice immediately to prevent overlapping garble.
     */
    fun playDigit(digit: Char) {
        if (!isEnabled || digit !in '0'..'9') return

        stopCurrentVoice()

        val soundId = soundIdMap[digit]
        val isLoaded = soundId != null && loadedSoundIds[soundId] == true

        if (soundPool != null && soundId != null && isLoaded) {
            try {
                currentStreamId = soundPool?.play(soundId, 1.0f, 1.0f, 1, 0, 1.0f) ?: 0
                return
            } catch (e: Exception) {
                Log.e(TAG, "SoundPool play failed for digit $digit", e)
            }
        }

        // If not yet loaded into SoundPool or SoundPool failed, fallback to MediaPlayer or dynamic load
        playFallback(digit)
    }

    private fun playFallback(digit: Char) {
        if (isReleased || fallbackExecutor.isShutdown) return
        val myGen = fallbackGen.incrementAndGet()
        runCatching {
            fallbackExecutor.execute {
                if (isReleased || fallbackGen.get() != myGen) return@execute
                val file = findVoiceFile(digit) ?: getInternalAssetCacheFile(digit)
                if (!file.exists() || file.length() == 0L) return@execute
                var player: MediaPlayer? = null
                try {
                    player = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .build()
                        )
                        FileInputStream(file).use { fis ->
                            setDataSource(fis.fd, 0L, file.length())
                        }
                        setVolume(1.0f, 1.0f)
                        setOnCompletionListener { mp ->
                            synchronized(fallbackLock) {
                                runCatching { mp.reset() }
                                runCatching { mp.release() }
                                if (fallbackPlayer === mp) {
                                    fallbackPlayer = null
                                }
                            }
                        }
                        setOnErrorListener { mp, _, _ ->
                            synchronized(fallbackLock) {
                                runCatching { mp.reset() }
                                runCatching { mp.release() }
                                if (fallbackPlayer === mp) {
                                    fallbackPlayer = null
                                }
                            }
                            true
                        }
                        prepare()
                    }
                    synchronized(fallbackLock) {
                        if (isReleased || fallbackGen.get() != myGen) {
                            runCatching { player.release() }
                            return@execute
                        }
                        runCatching {
                            fallbackPlayer?.let { prev ->
                                if (prev.isPlaying) prev.stop()
                                prev.reset()
                                prev.release()
                            }
                        }
                        fallbackPlayer = player
                        player.start()
                    }
                } catch (e: Exception) {
                    runCatching { player?.release() }
                    synchronized(fallbackLock) {
                        if (fallbackPlayer === player) fallbackPlayer = null
                    }
                    Log.e(TAG, "Fallback MediaPlayer failed for digit $digit: ${file.absolutePath}", e)
                }
            }
        }
    }

    /**
     * Stops any currently playing button voice sound.
     */
    fun stopCurrentVoice() {
        fallbackGen.incrementAndGet()
        try {
            if (currentStreamId != 0) {
                soundPool?.stop(currentStreamId)
                currentStreamId = 0
            }
            synchronized(fallbackLock) {
                fallbackPlayer?.let { player ->
                    if (player.isPlaying) {
                        player.stop()
                    }
                    player.reset()
                    player.release()
                    fallbackPlayer = null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping current voice", e)
        }
    }

    /**
     * Releases all SoundPool and MediaPlayer resources.
     */
    fun release() {
        isReleased = true
        stopCurrentVoice()
        runCatching { fallbackExecutor.shutdownNow() }
        synchronized(soundPoolLock) {
            try {
                soundPool?.release()
                soundPool = null
                soundIdMap.clear()
                loadedSoundIds.clear()
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing ButtonVoiceSoundManager", e)
            }
        }
    }
}
