package com.example.midikaraokeplayer.desktop.score

import com.example.midikaraokeplayer.desktop.model.DesktopLyricLine
import com.example.midikaraokeplayer.desktop.model.DesktopScoreResult
import javazoom.jl.player.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import kotlin.math.ceil
import kotlin.random.Random

/**
 * Distinct singer turn identifiers for Duet Battle Mode.
 */
enum class DuetSingerTurn {
    PLAYER_1,
    PLAYER_2,
    BOTH
}

/**
 * Live state for Duet Battle Mode (P1 vs P2 score bar and turn tracking).
 */
data class DuetBattleState(
    val isEnabled: Boolean = false,
    val isTrackBattleOverride: Boolean = false,
    val player1Name: String = "Player 1",
    val player2Name: String = "Player 2",
    val player1Score: Int = 0,
    val player2Score: Int = 0,
    val activeTurn: DuetSingerTurn = DuetSingerTurn.PLAYER_1,
    val player1VoicedFrames: Int = 0,
    val player1MatchedFrames: Int = 0,
    val player2VoicedFrames: Int = 0,
    val player2MatchedFrames: Int = 0
)

/**
 * Resolves P1 / P2 / BOTH turns for Duet Battle Mode.
 * Supports explicit P1:/P2:/Both: prefixes or 4-line / >=2.8s break stanza alternation.
 */
object DuetTurnResolver {
    fun resolveTurn(
        lines: List<DesktopLyricLine>,
        currentLineIndex: Int,
        currentPositionMs: Long = 0L
    ): DuetSingerTurn {
        if (lines.isEmpty() || currentLineIndex !in lines.indices) {
            val timeStanza = (currentPositionMs / 15000L).toInt()
            return if (timeStanza % 2 == 0) DuetSingerTurn.PLAYER_1 else DuetSingerTurn.PLAYER_2
        }

        val currentLineText = lines[currentLineIndex].text.trim().lowercase(Locale.ROOT)
        when {
            currentLineText.startsWith("both:") ||
                currentLineText.startsWith("duet:") ||
                currentLineText.startsWith("together:") ||
                currentLineText.startsWith("all:") -> return DuetSingerTurn.BOTH

            currentLineText.startsWith("p1:") ||
                currentLineText.startsWith("s1:") ||
                currentLineText.startsWith("1:") ||
                currentLineText.startsWith("male:") -> return DuetSingerTurn.PLAYER_1

            currentLineText.startsWith("p2:") ||
                currentLineText.startsWith("s2:") ||
                currentLineText.startsWith("2:") ||
                currentLineText.startsWith("female:") -> return DuetSingerTurn.PLAYER_2
        }

        var stanzaCount = 0
        var linesInStanza = 0
        for (i in 1..currentLineIndex) {
            val prevLine = lines[i - 1]
            val currLine = lines[i]
            val gapMs = currLine.timestampMs - prevLine.endTimestampMs
            linesInStanza++
            if (linesInStanza >= 4 || gapMs >= 2800L) {
                stanzaCount++
                linesInStanza = 0
            }
        }
        return if (stanzaCount % 2 == 0) DuetSingerTurn.PLAYER_1 else DuetSingerTurn.PLAYER_2
    }
}

/**
 * Arcade Videoke Score Evaluation and Audio FX Engine for PC / Laptop.
 * Handles:
 * - Authentic score evaluation with celebration badges and trophies
 * - Live Duet Battle (P1 vs P2) turn tracking and real-time score bar computation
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

    @Volatile
    var isDigitVoiceEnabled: Boolean = true

    private var activeAudioThread: Thread? = null
    private val duetLock = Any()
    private val _duetBattleState = MutableStateFlow(DuetBattleState())
    val duetBattleState: StateFlow<DuetBattleState> = _duetBattleState.asStateFlow()

    fun configureDuetBattle(
        enabled: Boolean,
        player1Name: String = _duetBattleState.value.player1Name,
        player2Name: String = _duetBattleState.value.player2Name
    ) {
        synchronized(duetLock) {
            _duetBattleState.value = _duetBattleState.value.copy(
                isEnabled = enabled,
                isTrackBattleOverride = false,
                player1Name = player1Name.trim().ifBlank { "Player 1" },
                player2Name = player2Name.trim().ifBlank { "Player 2" }
            )
        }
    }

    fun configureTrackBattle(
        enabled: Boolean,
        player1Name: String = _duetBattleState.value.player1Name,
        player2Name: String = _duetBattleState.value.player2Name,
        isTrackOverride: Boolean = true
    ) {
        synchronized(duetLock) {
            _duetBattleState.value = _duetBattleState.value.copy(
                isEnabled = enabled,
                isTrackBattleOverride = isTrackOverride,
                player1Name = player1Name.trim().ifBlank { "Player 1" },
                player2Name = player2Name.trim().ifBlank { "Player 2" }
            )
        }
    }

    fun setDuetBattleEnabled(enabled: Boolean) {
        synchronized(duetLock) {
            _duetBattleState.value = _duetBattleState.value.copy(isEnabled = enabled)
        }
    }

    fun setDuetPlayerNames(player1Name: String, player2Name: String) {
        synchronized(duetLock) {
            _duetBattleState.value = _duetBattleState.value.copy(
                player1Name = player1Name.trim().ifBlank { "Player 1" },
                player2Name = player2Name.trim().ifBlank { "Player 2" }
            )
        }
    }

    fun setActiveDuetTurn(turn: DuetSingerTurn) {
        synchronized(duetLock) {
            if (_duetBattleState.value.activeTurn != turn) {
                _duetBattleState.value = _duetBattleState.value.copy(activeTurn = turn)
            }
        }
    }

    fun recordDuetPitchSample(
        turn: DuetSingerTurn,
        rating: String?,
        difficulty: String = "NORMAL"
    ) {
        if (rating == null) return
        val matched = (rating == "PERFECT" || rating == "GOOD")
        val (baseScore, maxBonus) = when (difficulty.uppercase(Locale.ROOT)) {
            "EASY" -> 75 to 25
            "HARD" -> 50 to 50
            else -> 62 to 38
        }

        fun computeLiveScore(voicedFrames: Int, matchedFrames: Int): Int {
            if (voicedFrames <= 0) return 0
            val accuracy = (matchedFrames.toFloat() / voicedFrames).coerceIn(0f, 1f)
            val targetScore = (baseScore + (accuracy * maxBonus).toInt()).coerceIn(50, 100)
            val rampProgress = (voicedFrames / 25f).coerceIn(0.20f, 1.0f)
            return ceil(targetScore * rampProgress).toInt().coerceIn(15, 100)
        }

        synchronized(duetLock) {
            val cur = _duetBattleState.value
            if (!cur.isEnabled) return

            var p1Voiced = cur.player1VoicedFrames
            var p1Matched = cur.player1MatchedFrames
            var p1Score = cur.player1Score

            var p2Voiced = cur.player2VoicedFrames
            var p2Matched = cur.player2MatchedFrames
            var p2Score = cur.player2Score

            if (turn == DuetSingerTurn.PLAYER_1 || turn == DuetSingerTurn.BOTH) {
                p1Voiced++
                if (matched) p1Matched++
                p1Score = computeLiveScore(p1Voiced, p1Matched)
            }
            if (turn == DuetSingerTurn.PLAYER_2 || turn == DuetSingerTurn.BOTH) {
                p2Voiced++
                if (matched) p2Matched++
                p2Score = computeLiveScore(p2Voiced, p2Matched)
            }

            _duetBattleState.value = cur.copy(
                activeTurn = turn,
                player1Score = p1Score,
                player2Score = p2Score,
                player1VoicedFrames = p1Voiced,
                player1MatchedFrames = p1Matched,
                player2VoicedFrames = p2Voiced,
                player2MatchedFrames = p2Matched
            )
        }
    }

    fun resetDuetBattleScores() {
        synchronized(duetLock) {
            _duetBattleState.value = _duetBattleState.value.copy(
                player1Score = 0,
                player2Score = 0,
                activeTurn = DuetSingerTurn.PLAYER_1,
                player1VoicedFrames = 0,
                player1MatchedFrames = 0,
                player2VoicedFrames = 0,
                player2MatchedFrames = 0
            )
        }
    }

    /**
     * Calculates score and selects appropriate trophy and greeting badge.
     */
    fun evaluateScore(baseScore: Int? = null): DesktopScoreResult {
        val score = baseScore ?: (88 + Random.nextInt(13)).coerceIn(80, 100)

        val (greeting, trophies, soundName) = when {
            score >= 100 -> Triple("PERFECT VOCAL SCORE!", 5, "score_100.mp3")
            score in 91..99 -> Triple("WHAT A NICE VOICE!", 4, "score_91_99.mp3")
            score in 81..90 -> Triple("GREAT PERFORMANCE!", 3, "score_81_90.mp3")
            else -> Triple("GOOD EFFORT! KEEP SINGING!", 2, "score_76_80.mp3")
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
        if (!isDigitVoiceEnabled || digit !in '0'..'9') return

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
     * Plays a live party DJ sound effect (Airhorn, Laugh, Buzzer, Kupal, Iyot, etc.)
     */
    fun playSoundFx(name: String): Boolean {
        val clean = name.lowercase().trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .removeSuffix(".mp3")
            .trim()
        if (clean.isBlank()) return false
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
            File(appDir, "SoundFX"),
            File(appDir, "build/install/desktop/Assets/SoundFX"),
            File(appDir, "desktop/build/install/desktop/Assets/SoundFX"),
            File(appDir, "release_staging/BosSingKaraokePC/Assets/SoundFX"),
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
