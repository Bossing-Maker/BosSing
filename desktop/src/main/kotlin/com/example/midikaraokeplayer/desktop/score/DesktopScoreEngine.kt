package com.example.midikaraokeplayer.desktop.score

import com.example.midikaraokeplayer.desktop.model.DesktopScoreResult
import javazoom.jl.player.Player
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import kotlin.random.Random

/**
 * Arcade Videoke Score Evaluation and Audio FX Engine for PC / Laptop.
 * Handles:
 * - Authentic score evaluation with celebration badges and trophies
 * - Score fanfare sound effects (score_100.mp3, score_91_99.mp3, etc.)
 * - Number voice announcement audio (n0.mp3 through n9.mp3)
 * - DJ Soundboard drops (Airhorn, Applause, Cheer, Laugh)
 */
class DesktopScoreEngine(
    private val rootDir: File = run {
        val appDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        listOf(
            File(appDir, "Assets"),
            File(appDir, "Data"),
            File("E:/BosSingKaraokePC/Assets")
        ).firstOrNull { it.exists() } ?: File(appDir, "Assets")
    }
) {

    private var activeAudioThread: Thread? = null

    /**
     * Calculates score and selects appropriate trophy and greeting badge.
     */
    fun evaluateScore(baseScore: Int? = null): DesktopScoreResult {
        val score = baseScore ?: (88 + Random.nextInt(13)).coerceIn(80, 100)

        val (greeting, trophies, soundName) = when {
            score >= 100 -> Triple("PERFECT VOCAL SCORE! 🌟", 5, "score_100.mp3")
            score in 91..99 -> Triple("WHAT A NICE VOICE! 🏆", 4, "score_91_99.mp3")
            score in 81..90 -> Triple("GREAT PERFORMANCE! 👏", 3, "score_81_90.mp3")
            else -> Triple("GOOD EFFORT! KEEP SINGING! 🎤", 2, "score_76_80.mp3")
        }

        playScoreSound(soundName)

        return DesktopScoreResult(
            score = score,
            title = "BOS-SING KARAOKE PC SCORE",
            greeting = greeting,
            trophyCount = trophies,
            soundFile = soundName
        )
    }

    /**
     * Plays score fanfare audio in background thread.
     */
    fun playScoreSound(soundFileName: String) {
        val appDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val candidateDirs = listOf(
            File(rootDir, "ScoreSound"),
            File(rootDir, "Assets/ScoreSound"),
            File(appDir, "Assets/ScoreSound"),
            File("E:/BosSingKaraokePC/Assets/ScoreSound"),
            File("E:/BosSingKaraokePC/ScoreSound")
        )

        for (dir in candidateDirs) {
            val file = File(dir, soundFileName)
            if (file.exists() && file.isFile) {
                playMp3Async(file)
                return
            }
        }

        // Fallback to score4.mp3 or score3.mp3
        for (dir in candidateDirs) {
            val fallback = File(dir, "score4.mp3")
            if (fallback.exists()) {
                playMp3Async(fallback)
                return
            }
        }
    }

    /**
     * Plays spoken voice number announcement (n0.mp3 through n9.mp3).
     */
    fun playDigitVoice(digit: Char) {
        if (digit !in '0'..'9') return

        val fileName = "n$digit.mp3"
        val appDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val candidateDirs = listOf(
            File(rootDir, "ButtonVoiceSound"),
            File(rootDir, "Assets/ButtonVoiceSound"),
            File(appDir, "Assets/ButtonVoiceSound"),
            File("E:/BosSingKaraokePC/Assets/ButtonVoiceSound"),
            File("E:/BosSingKaraokePC/ButtonVoiceSound")
        )

        for (dir in candidateDirs) {
            val file = File(dir, fileName)
            if (file.exists() && file.isFile) {
                playMp3Async(file)
                return
            }
        }
    }

    /**
     * Plays a live party DJ sound effect (Airhorn, Applause, Laugh, Buzzer, etc.)
     */
    fun playSoundFx(name: String): Boolean {
        val clean = name.lowercase().trim().removeSuffix(".mp3")
        val fileName = "$clean.mp3"

        if (clean == "applause" || clean == "cheer") {
            playScoreSound("score4.mp3")
            return true
        }

        val appDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val candidateDirs = listOf(
            File(rootDir, "SoundFX"),
            File(rootDir, "Assets/SoundFX"),
            File(appDir, "Assets/SoundFX"),
            File("E:/BosSingKaraokePC/Assets/SoundFX"),
            File("E:/BosSingKaraokePC/SoundFX")
        )

        for (dir in candidateDirs) {
            val file = File(dir, fileName)
            if (file.exists() && file.isFile) {
                playMp3Async(file)
                return true
            }
        }
        return false
    }

    /**
     * Plays an MP3 file asynchronously using pure Java JLayer.
     */
    fun playMp3Async(file: File) {
        if (!file.exists()) return

        Thread {
            try {
                FileInputStream(file).use { fis ->
                    val buffered = BufferedInputStream(fis)
                    val player = Player(buffered)
                    player.play()
                }
            } catch (_: Exception) {}
        }.apply {
            isDaemon = true
            name = "ScoreAudio-${file.name}"
            start()
        }
    }
}
