package com.example.midikaraokeplayer.player

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.speech.tts.TextToSpeech
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.PI
import kotlin.math.sin

/**
 * Option B: 🎛️ DJ Soundboard Deck Audio Manager.
 *
 * Provides ultra-low latency (<20ms) playback of crowd cheering, DJ airhorns,
 * comedy sound effects, and classic Pinoy videoke voice quips triggered from
 * the smartphone web remote.
 *
 * Storage scanning order for custom audio clips:
 * 1. `/storage/emulated/0/BosSing/SoundFX/`
 * 2. `/sdcard/BosSing/SoundFX/`
 * 3. App-specific `BosSing/SoundFX/`
 *
 * Zero-Asset Fallback Guarantee:
 * - If `.mp3` files are present on storage, they take highest priority.
 * - If storage is empty, procedural multi-tone synthesizers generate crisp
 *   reggae airhorns and comedic rimshots directly in memory.
 * - Filipino voice soundbites use Android's built-in [TextToSpeech] engine.
 */
class DjSoundboardManager(
    private val context: Context,
    private val scoreSoundManager: ScoreSoundManager? = null
) {

    companion object {
        private const val TAG = "DjSoundboardManager"

        const val SOUND_AIRHORN = "airhorn"
        const val SOUND_APPLAUSE = "applause"
        const val SOUND_LAUGH = "laugh"
        const val SOUND_DRUMROLL = "drumroll"
        const val SOUND_BOO = "boo"

        // Pinoy Videoke Voice Soundbites
        const val SOUND_SAMPUNG_TAON = "sampung_taon"
        const val SOUND_BIRIT_MORE = "birit_more"
        const val SOUND_ISA_PA = "isa_pa"
        const val SOUND_GALING_IDOL = "galing_idol"

        fun getVoiceText(soundId: String): String? {
            return when (soundId.lowercase().trim()) {
                SOUND_SAMPUNG_TAON -> "Sampung taon ka nang kumakanta!"
                SOUND_BIRIT_MORE -> "Birit pa more!"
                SOUND_ISA_PA -> "Isa pa! Isa pa!"
                SOUND_GALING_IDOL -> "Wow idol, ang galing mo!"
                else -> null
            }
        }

        // =========================================================================
        // PROCEDURAL AUDIO SYNTHESIZERS (Self-Contained In-Memory Audio Generation)
        // =========================================================================

        /**
         * Synthesizes the iconic Jamaican/Reggae Triple Airhorn blast:
         * DAH - DAH - DAAAAAAH!
         * Bb4 (466.16 Hz), Eb5 (622.25 Hz), G5 (783.99 Hz), Bb5 (932.33 Hz)
         */
        fun generateAirhornWav(cacheDir: File): File? {
            return try {
                cacheDir.mkdirs()
                val outFile = File(cacheDir, "dj_airhorn.wav")
                if (outFile.exists() && outFile.length() > 1000L) return outFile

                val sampleRate = 44100
                val totalSeconds = 0.75
                val totalSamples = (sampleRate * totalSeconds).toInt()
                val audioData = ShortArray(totalSamples)

                val freqs = doubleArrayOf(466.16, 622.25, 783.99, 932.33)

                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    // Triple staccato envelope: blast 1 (0..0.13), blast 2 (0.18..0.31), blast 3 (0.36..0.72)
                    val amp = when {
                        t in 0.0..0.13 -> (1.0 - (t / 0.13) * 0.15)
                        t in 0.18..0.31 -> (1.0 - ((t - 0.18) / 0.13) * 0.15)
                        t in 0.36..0.72 -> (1.0 - ((t - 0.36) / 0.36))
                        else -> 0.0
                    }

                    if (amp > 0.0) {
                        var sampleSum = 0.0
                        for (f in freqs) {
                            // Blend fundamental sine + rich 3rd harmonic for bright brass bite
                            val wave = sin(2.0 * PI * f * t) + 0.35 * sin(6.0 * PI * f * t)
                            sampleSum += wave
                        }
                        val normalized = (sampleSum / freqs.size) * amp * 0.95
                        audioData[i] = (normalized * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    } else {
                        audioData[i] = 0
                    }
                }

                writeWavFile(outFile, audioData, sampleRate)
                outFile
            } catch (e: Exception) {
                Log.w(TAG, "Airhorn wav synthesis failed: ${e.message}")
                null
            }
        }

        /**
         * Synthesizes the classic comedic Drum Roll and Rimshot ("Ba-dum-tss!").
         */
        fun generateRimshotWav(cacheDir: File): File? {
            return try {
                cacheDir.mkdirs()
                val outFile = File(cacheDir, "dj_rimshot.wav")
                if (outFile.exists() && outFile.length() > 1000L) return outFile

                val sampleRate = 44100
                val totalSeconds = 0.85
                val totalSamples = (sampleRate * totalSeconds).toInt()
                val audioData = ShortArray(totalSamples)

                var seed = 12345L
                fun pseudoNoise(): Double {
                    seed = (seed * 1103515245L + 12345L) and 0x7fffffffL
                    return (seed.toDouble() / 0x7fffffffL) * 2.0 - 1.0
                }

                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    val sample = when {
                        // Snare roll: 0.0 to 0.45s crescendo
                        t < 0.45 -> {
                            val env = (t / 0.45) * 0.6
                            val rollMod = sin(2.0 * PI * 24.0 * t) // Rapid strokes
                            (pseudoNoise() * 0.7 + sin(2.0 * PI * 180.0 * t) * 0.3) * env * (0.6 + 0.4 * rollMod)
                        }
                        // Ba-dum hit 1 (0.48s): Tom hit
                        t in 0.48..0.55 -> {
                            val dt = t - 0.48
                            val env = (1.0 - dt / 0.07).coerceAtLeast(0.0)
                            sin(2.0 * PI * 130.0 * dt) * env * 0.8
                        }
                        // Ba-dum hit 2 (0.58s): Snare hit
                        t in 0.58..0.66 -> {
                            val dt = t - 0.58
                            val env = (1.0 - dt / 0.08).coerceAtLeast(0.0)
                            (sin(2.0 * PI * 220.0 * dt) * 0.4 + pseudoNoise() * 0.6) * env * 0.9
                        }
                        // Tss! Cymbal crash (0.68s to 0.85s)
                        t >= 0.68 -> {
                            val dt = t - 0.68
                            val env = (1.0 - dt / 0.17).coerceAtLeast(0.0)
                            pseudoNoise() * env * 0.85
                        }
                        else -> 0.0
                    }
                    audioData[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }

                writeWavFile(outFile, audioData, sampleRate)
                outFile
            } catch (e: Exception) {
                Log.w(TAG, "Rimshot wav synthesis failed: ${e.message}")
                null
            }
        }

        /**
         * Synthesizes a comedic laugh track rhythm (staccato chuckles).
         */
        fun generateLaughWav(cacheDir: File): File? {
            return try {
                cacheDir.mkdirs()
                val outFile = File(cacheDir, "dj_laugh.wav")
                if (outFile.exists() && outFile.length() > 1000L) return outFile

                val sampleRate = 44100
                val totalSeconds = 0.95
                val totalSamples = (sampleRate * totalSeconds).toInt()
                val audioData = ShortArray(totalSamples)

                // Chuckle frequencies: Ha-Ha-Ha-Ha-Haaa
                val chuckles = listOf(
                    Pair(0.05, 0.18) to 420.0,
                    Pair(0.22, 0.35) to 440.0,
                    Pair(0.39, 0.52) to 400.0,
                    Pair(0.56, 0.69) to 360.0,
                    Pair(0.73, 0.92) to 320.0
                )

                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate
                    var sample = 0.0
                    for ((range, f) in chuckles) {
                        if (t in range.first..range.second) {
                            val dt = t - range.first
                            val dur = range.second - range.first
                            val env = sin(PI * (dt / dur))
                            sample = (sin(2.0 * PI * f * dt) + 0.3 * sin(4.0 * PI * f * dt)) * env * 0.8
                            break
                        }
                    }
                    audioData[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }

                writeWavFile(outFile, audioData, sampleRate)
                outFile
            } catch (e: Exception) {
                Log.w(TAG, "Laugh wav synthesis failed: ${e.message}")
                null
            }
        }

        private fun writeWavFile(outFile: File, samples: ShortArray, sampleRate: Int) {
            val byteDataLength = samples.size * 2
            val totalDataLen = byteDataLength + 36
            val buffer = ByteBuffer.allocate(44 + byteDataLength).order(ByteOrder.LITTLE_ENDIAN)

            // RIFF Header
            buffer.put("RIFF".toByteArray())
            buffer.putInt(totalDataLen)
            buffer.put("WAVE".toByteArray())

            // Format chunk
            buffer.put("fmt ".toByteArray())
            buffer.putInt(16) // SubChunk1Size (16 for PCM)
            buffer.putShort(1) // AudioFormat (1 = PCM)
            buffer.putShort(1) // NumChannels (1 = Mono)
            buffer.putInt(sampleRate) // SampleRate
            buffer.putInt(sampleRate * 2) // ByteRate (SampleRate * NumChannels * BitsPerSample/8)
            buffer.putShort(2) // BlockAlign (NumChannels * BitsPerSample/8)
            buffer.putShort(16) // BitsPerSample

            // Data chunk
            buffer.put("data".toByteArray())
            buffer.putInt(byteDataLength)

            for (s in samples) {
                buffer.putShort(s)
            }

            FileOutputStream(outFile).use { it.write(buffer.array()) }
        }
    }

    private val loadLock = Any()
    @Volatile
    private var isSoundsLoaded = false
    @Volatile
    private var soundPool: SoundPool? = null
    private val soundIdMap = ConcurrentHashMap<String, Int>()
    private val soundFileMap = ConcurrentHashMap<String, File>()
    private val loadedSoundIds = ConcurrentHashMap<Int, Boolean>()
    private val availableSounds = CopyOnWriteArrayList<String>()
    private val activeFallbackPlayers = CopyOnWriteArrayList<MediaPlayer>()
    private val initExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "DjSoundboardWorker").apply { isDaemon = true }
    }
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    init {
        initExecutor.execute {
            initSoundPool()
            loadSounds()
        }
        initTextToSpeech()
    }

    private fun initSoundPool() {
        try {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_GAME)
                .build()

            soundPool = SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(audioAttributes)
                .build().apply {
                    setOnLoadCompleteListener { _, sampleId, status ->
                        if (status == 0) {
                            loadedSoundIds[sampleId] = true
                        }
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "Failed initializing SoundPool: ${e.message}", e)
        }
    }

    private fun initTextToSpeech() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isTtsReady = true
                    try {
                        val filLocale = Locale("fil", "PH")
                        val avail = tts?.isLanguageAvailable(filLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                        if (avail >= TextToSpeech.LANG_AVAILABLE) {
                            tts?.language = filLocale
                        } else {
                            tts?.language = Locale.US
                        }
                        tts?.setPitch(1.05f)
                        tts?.setSpeechRate(1.10f)
                    } catch (_: Exception) {}
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "TTS initialization skipped: ${e.message}")
        }
    }

    /**
     * Scans `/sdcard/BosSing/SoundFX/` for user `.mp3` files, ignoring subfolders (e.g. New Folder).
     * If public storage contains MP3 files, uses them exclusively so old sandbox files are not mixed in.
     */
    fun scanSoundFiles(): List<File> {
        val publicDirs = listOf(
            File("/storage/emulated/0/BosSing/SoundFX"),
            File("/sdcard/BosSing/SoundFX")
        )
        val fileMap = mutableMapOf<String, File>()
        for (dir in publicDirs) {
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles { f -> f.isFile && f.extension.equals("mp3", ignoreCase = true) }?.forEach { f ->
                    val key = f.nameWithoutExtension.lowercase().trim()
                    if (!fileMap.containsKey(key)) {
                        fileMap[key] = f
                    }
                }
            }
        }

        // If public directory has files, use them exclusively!
        if (fileMap.isNotEmpty()) {
            return fileMap.values.sortedBy { it.nameWithoutExtension.lowercase() }
        }

        // Fallback to app private sandbox only if public folder has no MP3s
        val fallbackDirs = listOf(
            File(context.getExternalFilesDir(null), "BosSing/SoundFX"),
            File(context.filesDir, "SoundFX")
        )
        for (dir in fallbackDirs) {
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles { f -> f.isFile && f.extension.equals("mp3", ignoreCase = true) }?.forEach { f ->
                    val key = f.nameWithoutExtension.lowercase().trim()
                    if (!fileMap.containsKey(key)) {
                        fileMap[key] = f
                    }
                }
            }
        }
        return fileMap.values.sortedBy { it.nameWithoutExtension.lowercase() }
    }

    /**
     * Dynamically loads all detected `.mp3` files into SoundPool.
     */
    fun loadSounds(forceReload: Boolean = false) {
        synchronized(loadLock) {
            if (!forceReload && isSoundsLoaded && soundIdMap.isNotEmpty()) {
                return
            }
            val sp = soundPool
            if (sp != null && soundIdMap.isNotEmpty()) {
                for (oldId in soundIdMap.values) {
                    runCatching { sp.unload(oldId) }
                }
            }
            soundIdMap.clear()
            loadedSoundIds.clear()
            soundFileMap.clear()
            availableSounds.clear()

            val mp3Files = scanSoundFiles()
            if (mp3Files.isNotEmpty()) {
                for (file in mp3Files) {
                    val title = file.nameWithoutExtension.trim()
                    val key = title.lowercase()
                    soundFileMap[key] = file
                    availableSounds.add(title)
                    loadToSoundPool(key, file)
                }
            } else {
                // Fallback to clean procedural soundboard effects if storage is empty
                val defaultNames = listOf("airhorn", "buzzer", "laugh")
                availableSounds.addAll(defaultNames)
                generateAirhornWav(context.cacheDir)?.let {
                    soundFileMap["airhorn"] = it
                    soundFileMap["horn"] = it
                    loadToSoundPool("airhorn", it)
                    loadToSoundPool("horn", it)
                }
                generateRimshotWav(context.cacheDir)?.let {
                    soundFileMap["buzzer"] = it
                    loadToSoundPool("buzzer", it)
                }
                generateLaughWav(context.cacheDir)?.let {
                    soundFileMap["laugh"] = it
                    loadToSoundPool("laugh", it)
                }
            }
            isSoundsLoaded = true
        }
    }

    fun getAvailableSounds(): List<String> {
        if (availableSounds.isEmpty()) {
            loadSounds()
        }
        return availableSounds.toList()
    }

    private fun loadToSoundPool(soundKey: String, file: File) {
        val sp = soundPool ?: return
        try {
            val id = sp.load(file.absolutePath, 1)
            soundIdMap[soundKey] = id
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading sound $soundKey from ${file.name}: ${e.message}")
        }
    }

    /**
     * Plays a sound effect instantly by file title (e.g. "airhorn", "buzzer", "laugh").
     * First attempts ultra-low latency (<20ms) SoundPool playback.
     * If SoundPool has not finished buffering or fails, falls back to direct MediaPlayer playback.
     */
    fun playSound(soundId: String): Boolean {
        val cleanKey = soundId.lowercase().trim().removeSuffix(".mp3")

        // 1. Try SoundPool playback first
        val spId = soundIdMap[cleanKey]
        if (spId != null && loadedSoundIds[spId] == true) {
            try {
                val streamId = soundPool?.play(spId, 1.0f, 1.0f, 1, 0, 1.0f) ?: 0
                if (streamId > 0) return true
            } catch (e: Exception) {
                Log.w(TAG, "SoundPool play error for $cleanKey: ${e.message}")
            }
        }

        // 2. Direct MediaPlayer playback on file
        val file = soundFileMap[cleanKey] ?: findSoundFile("$cleanKey.mp3") ?: findSoundFile(soundId)
        if (file != null && file.exists()) {
            var player: MediaPlayer? = null
            try {
                player = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .build()
                    )
                    setOnCompletionListener { mp ->
                        activeFallbackPlayers.remove(mp)
                        runCatching { mp.reset() }
                        runCatching { mp.release() }
                    }
                    setOnErrorListener { mp, _, _ ->
                        activeFallbackPlayers.remove(mp)
                        runCatching { mp.reset() }
                        runCatching { mp.release() }
                        true
                    }
                    prepare()
                    activeFallbackPlayers.add(this)
                    start()
                }
                return true
            } catch (e: Exception) {
                player?.let { activeFallbackPlayers.remove(it) }
                runCatching { player?.release() }
                Log.w(TAG, "MediaPlayer fallback error for ${file.name}: ${e.message}")
            }
        }

        // 3. Delegation to ScoreSoundManager for Cheer & Boo
        if (cleanKey == "cheer" || cleanKey == "applause" || cleanKey == SOUND_APPLAUSE) {
            scoreSoundManager?.playCheer()
            return true
        }
        if (cleanKey == "boo" || cleanKey == "booing" || cleanKey == SOUND_BOO) {
            scoreSoundManager?.playBoo()
            return true
        }

        // 4. Fallback for voice clips via Android TTS
        val voiceText = getVoiceText(cleanKey)
        if (voiceText != null) {
            speakVoiceClip(voiceText)
            return true
        }

        return false
    }

    private fun speakVoiceClip(text: String) {
        if (isTtsReady && tts != null) {
            try {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "DJ_SFX_${System.currentTimeMillis()}")
            } catch (e: Exception) {
                Log.w(TAG, "TTS speak failed: ${e.message}")
            }
        }
    }

    fun findSoundFile(fileName: String): File? {
        val candidates = listOf(
            File("/storage/emulated/0/BosSing/SoundFX", fileName),
            File("/sdcard/BosSing/SoundFX", fileName),
            File("/storage/emulated/0/BosSing", fileName),
            File("/sdcard/BosSing", fileName),
            context.getExternalFilesDir(null)?.let { File(it, "BosSing/SoundFX/$fileName") },
            context.getExternalFilesDir(null)?.let { File(it, "BosSing/$fileName") },
            File(context.filesDir, "SoundFX/$fileName")
        )
        return candidates.filterNotNull().firstOrNull { it.exists() && it.length() > 0 }
    }

    fun stopSound() {
        try {
            soundPool?.autoPause()
            tts?.stop()
        } catch (_: Exception) {}
        activeFallbackPlayers.forEach { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        activeFallbackPlayers.clear()
    }

    fun release() {
        stopSound()
        runCatching { initExecutor.shutdownNow() }
        try {
            soundPool?.release()
            soundPool = null
            tts?.stop()
            tts?.shutdown()
            tts = null
        } catch (_: Exception) {}
    }
}
