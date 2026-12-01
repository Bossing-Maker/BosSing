package com.example.midikaraokeplayer.player

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.midikaraokeplayer.model.ScoringDifficulty
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.Executors

/**
 * Manages playback of Karaoke Score sound effects and instant Cheer/Applause audio.
 *
 * Scans `/sdcard/BosSing/Score Sounds/` and related storage volumes for:
 * - Cheering.Applause.mp3 (Instant cheer / applause button)
 * - score_00_74.mp3 (Score 0 to 74: Practice Pa More / Early stop 00)
 * - score_75_80.mp3 (Score 75 to 80: Nice Try)
 * - score_81_90.mp3 (Score 81 to 90: Good Singer)
 * - score_91_99.mp3 (Score 91 to 99: Super Singer)
 * - score_100.mp3   (Score 100: Perfect Score)
 */
class ScoreSoundManager(private val context: Context) {

    companion object {
        private const val TAG = "ScoreSoundManager"
        private const val PREFS_NAME = "score_settings_prefs"
        private const val KEY_DIFFICULTY = "scoring_difficulty"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var difficulty: ScoringDifficulty
        get() = ScoringDifficulty.fromName(prefs.getString(KEY_DIFFICULTY, ScoringDifficulty.NORMAL.name))
        set(value) {
            prefs.edit().putString(KEY_DIFFICULTY, value.name).apply()
        }

    var isLowScoreSoundEnabled: Boolean
        get() = prefs.getBoolean("low_score_sound_enabled", true)
        set(value) {
            prefs.edit().putBoolean("low_score_sound_enabled", value).apply()
        }

    private val playerLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    @Volatile
    private var playbackGeneration: Long = 0L
    private val soundExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ScoreSoundWorker").apply {
            isDaemon = true
        }
    }

    /**
     * Finds a sound file in BosSing/Score Sounds/ or BosSing/Score Sound/ across storage locations.
     */
    fun findSoundFile(fileName: String): File? {
        val candidates = mutableListOf<File>()

        // 1. Standard internal/emulated storage paths (check ScoreSound, Score Sounds, and Score Sound)
        candidates.add(File("/storage/emulated/0/BosSing/ScoreSound", fileName))
        candidates.add(File("/storage/emulated/0/BosSing/Score Sounds", fileName))
        candidates.add(File("/storage/emulated/0/BosSing/Score Sound", fileName))
        candidates.add(File("/storage/emulated/0/BosSing", fileName))
        candidates.add(File("/sdcard/BosSing/ScoreSound", fileName))
        candidates.add(File("/sdcard/BosSing/Score Sounds", fileName))
        candidates.add(File("/sdcard/BosSing/Score Sound", fileName))
        candidates.add(File("/sdcard/BosSing", fileName))

        // 2. Android external storage directory
        android.os.Environment.getExternalStorageDirectory()?.let { root ->
            candidates.add(File(root, "BosSing/ScoreSound/$fileName"))
            candidates.add(File(root, "BosSing/Score Sounds/$fileName"))
            candidates.add(File(root, "BosSing/Score Sound/$fileName"))
            candidates.add(File(root, "BosSing/$fileName"))
        }

        // 3. Removable SD cards
        context.getExternalFilesDirs(null).filterNotNull().forEach { extDir ->
            val rootPath = extDir.absolutePath.substringBefore("/Android/data")
            if (rootPath.isNotEmpty()) {
                candidates.add(File(rootPath, "BosSing/ScoreSound/$fileName"))
                candidates.add(File(rootPath, "BosSing/Score Sounds/$fileName"))
                candidates.add(File(rootPath, "BosSing/Score Sound/$fileName"))
                candidates.add(File(rootPath, "BosSing/$fileName"))
            }
        }

        // 4. App-specific directories fallback
        context.getExternalFilesDir(null)?.let {
            candidates.add(File(it, "BosSing/ScoreSound/$fileName"))
            candidates.add(File(it, "BosSing/Score Sounds/$fileName"))
            candidates.add(File(it, "BosSing/$fileName"))
        }

        for (candidate in candidates) {
            if (candidate.exists() && candidate.isFile && candidate.length() > 0) {
                return candidate
            }
        }

        // Case-insensitive fallback
        for (dirPath in listOf(
            "/storage/emulated/0/BosSing/ScoreSound",
            "/sdcard/BosSing/ScoreSound",
            "/storage/emulated/0/BosSing/Score Sounds",
            "/sdcard/BosSing/Score Sounds",
            "/storage/emulated/0/BosSing",
            "/sdcard/BosSing"
        )) {
            val dir = File(dirPath)
            if (dir.exists() && dir.isDirectory) {
                val match = dir.listFiles()?.firstOrNull { it.name.equals(fileName, ignoreCase = true) }
                if (match != null && match.length() > 0) return match
            }
        }

        return null
    }

    /**
     * Plays a sound file off the UI thread with generation-checked synchronization.
     */
    private fun playFileAsync(file: File, volume: Float = 1.0f) {
        val myGen: Long
        synchronized(playerLock) {
            stopSoundLocked()
            myGen = ++playbackGeneration
        }
        if (soundExecutor.isShutdown) return
        runCatching {
            soundExecutor.execute {
                var player: MediaPlayer? = null
                try {
                    player = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .build()
                        )
                        FileInputStream(file).use { fis ->
                            setDataSource(fis.fd, 0L, file.length())
                        }
                        setVolume(volume, volume)
                        setOnCompletionListener { mp ->
                            synchronized(playerLock) {
                                runCatching { mp.reset() }
                                runCatching { mp.release() }
                                if (mediaPlayer === mp) {
                                    mediaPlayer = null
                                }
                            }
                        }
                        setOnErrorListener { mp, _, _ ->
                            synchronized(playerLock) {
                                runCatching { mp.reset() }
                                runCatching { mp.release() }
                                if (mediaPlayer === mp) {
                                    mediaPlayer = null
                                }
                            }
                            true
                        }
                        prepare()
                    }
                    synchronized(playerLock) {
                        if (playbackGeneration != myGen) {
                            runCatching { player.release() }
                            return@execute
                        }
                        stopSoundLocked(incrementGen = false)
                        mediaPlayer = player
                        player.start()
                    }
                } catch (e: Exception) {
                    runCatching { player?.release() }
                    synchronized(playerLock) {
                        if (mediaPlayer === player) mediaPlayer = null
                    }
                    Log.e(TAG, "Error playing sound file: ${file.absolutePath}", e)
                }
            }
        }
    }

    private fun assetExists(assetPath: String): Boolean {
        return try {
            context.assets.openFd(assetPath).use { true }
        } catch (_: Exception) {
            false
        }
    }

    private fun playAsset(assetPath: String, volume: Float = 1.0f): Boolean {
        if (!assetExists(assetPath)) return false
        val myGen: Long
        synchronized(playerLock) {
            stopSoundLocked()
            myGen = ++playbackGeneration
        }
        if (soundExecutor.isShutdown) return false
        runCatching {
            soundExecutor.execute {
                var player: MediaPlayer? = null
                try {
                    player = MediaPlayer()
                    context.assets.openFd(assetPath).use { afd ->
                        player.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .build()
                        )
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                    player.apply {
                        setVolume(volume, volume)
                        setOnCompletionListener { mp ->
                            synchronized(playerLock) {
                                runCatching { mp.reset() }
                                runCatching { mp.release() }
                                if (mediaPlayer === mp) {
                                    mediaPlayer = null
                                }
                            }
                        }
                        setOnErrorListener { mp, _, _ ->
                            synchronized(playerLock) {
                                runCatching { mp.reset() }
                                runCatching { mp.release() }
                                if (mediaPlayer === mp) {
                                    mediaPlayer = null
                                }
                            }
                            true
                        }
                        prepare()
                    }
                    synchronized(playerLock) {
                        if (playbackGeneration != myGen) {
                            runCatching { player.release() }
                            return@execute
                        }
                        stopSoundLocked(incrementGen = false)
                        mediaPlayer = player
                        player.start()
                    }
                } catch (_: Exception) {
                    runCatching { player?.release() }
                    synchronized(playerLock) {
                        if (mediaPlayer === player) mediaPlayer = null
                    }
                }
            }
        }
        return true
    }

    /**
     * Plays a score audio file by checking external storage overrides first,
     * then falling back to bundled assets in `assets/ScoreSound/`.
     */
    fun playSoundByName(fileName: String, volume: Float = 1.0f): Boolean {
        // 1. External SD Card Override (/sdcard/BosSing/ScoreSound/)
        val externalFile = findSoundFile(fileName)
        if (externalFile != null) {
            playFileAsync(externalFile, volume)
            return true
        }

        // 2. Bundled Asset Fallback in app/src/main/assets/ScoreSound/
        val assetCandidates = listOf(
            "ScoreSound/$fileName",
            "Score Sounds/$fileName",
            "scoresound/$fileName",
            "ScoreSound/${fileName.lowercase()}"
        )
        for (assetPath in assetCandidates) {
            if (playAsset(assetPath, volume)) {
                return true
            }
        }
        return false
    }

    fun findReactionFile(fileName: String): File? {
        val candidates = listOf(
            File("/storage/emulated/0/BosSing/SoundFX/$fileName"),
            File("/sdcard/BosSing/SoundFX/$fileName"),
            File("/storage/emulated/0/BosSing/Sound FX/$fileName"),
            File("/sdcard/BosSing/Sound FX/$fileName"),
            File("/storage/emulated/0/BosSing/$fileName"),
            File("/sdcard/BosSing/$fileName")
        )
        for (f in candidates) {
            if (f.exists() && f.isFile && f.length() > 0) return f
        }
        return null
    }

    fun playReactionSound(fileName: String, volume: Float = 1.0f): Boolean {
        // 1. External SD Card Override (/sdcard/BosSing/SoundFX/)
        val externalFile = findReactionFile(fileName)
        if (externalFile != null) {
            playFileAsync(externalFile, volume)
            return true
        }

        // 2. Bundled Asset Fallback in app/src/main/assets/SoundFX/ or ScoreSound/
        val assetCandidates = listOf(
            "SoundFX/$fileName",
            "Sound FX/$fileName",
            "soundfx/$fileName",
            "ScoreSound/$fileName",
            "scoresound/$fileName"
        )
        for (assetPath in assetCandidates) {
            if (playAsset(assetPath, volume)) {
                return true
            }
        }
        return false
    }

    /**
     * Instantly plays the high-energy crowd cheer sound (`Applause.mp3`).
     */
    fun playCheer() {
        if (!playReactionSound("Applause.mp3") &&
            !playReactionSound("Cheering.Applause.mp3") &&
            !playReactionSound("score_91_99.mp3")
        ) {
            Log.w(TAG, "Cheer sound not found on storage or assets")
        }
    }

    /**
     * Instantly plays the crowd boo sound (`Booing.mp3`).
     */
    fun playBoo() {
        if (!playReactionSound("Booing.mp3") &&
            !playReactionSound("Boo.mp3") &&
            !playReactionSound("score_00_74.mp3")
        ) {
            Log.w(TAG, "Boo sound not found on storage or assets")
        }
    }

    /**
     * Plays the appropriate score sound effect matching the user's score ranges:
     * - 100: score_100.mp3
     * - 91 to 99: score_91_99.mp3
     * - 81 to 90: score_81_90.mp3
     * - 75 to 80: score_75_80.mp3
     * - <= 74: score_00_74.mp3 (includes early stop / 00)
     */
    fun playScoreSound(score: Int) {
        if (score <= 74 && !isLowScoreSoundEnabled) {
            Log.i(TAG, "Low score booing/crying sound is muted by preference.")
            return
        }

        val targetNames = when {
            score >= 100 -> listOf("score_100.mp3", "score100.mp3")
            score in 91..99 -> listOf("score_91_99.mp3", "score_91-99.mp3", "score91_99.mp3")
            score in 81..90 -> listOf("score_81_90.mp3", "score_81-90.mp3", "score81_90.mp3")
            score in 75..80 -> listOf("score_75_80.mp3", "score_75-80.mp3", "score75_80.mp3", "score_61_75.mp3")
            else -> listOf("score_00_74.mp3", "score_00-74.mp3", "score00_74.mp3", "score_50_60.mp3", "score_50-60.mp3", "score_crying.mp3")
        }

        for (name in targetNames) {
            if (playSoundByName(name)) return
        }

        val fallbackNames = listOf("score_00_74.mp3", "score_75_80.mp3", "score_81_90.mp3", "score_91_99.mp3", "score_100.mp3", "Cheering.Applause.mp3")
        for (fallback in fallbackNames) {
            if (playSoundByName(fallback)) return
        }

        Log.w(TAG, "Score sound file not found for score $score (searched $targetNames)")
    }

    private fun stopSoundLocked(incrementGen: Boolean = true) {
        if (incrementGen) {
            playbackGeneration++
        }
        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.reset()
                player.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping sound player", e)
        } finally {
            mediaPlayer = null
        }
    }

    /**
     * Stops any currently playing score or cheer sound.
     */
    fun stopSound() = synchronized(playerLock) {
        stopSoundLocked()
    }

    /**
     * Releases media resources.
     */
    fun release() {
        stopSound()
        runCatching { soundExecutor.shutdownNow() }
    }
}
