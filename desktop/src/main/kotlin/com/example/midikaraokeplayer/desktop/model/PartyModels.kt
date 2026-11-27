package com.example.midikaraokeplayer.desktop.model

import java.util.Locale
import java.util.UUID
import kotlin.random.Random

/**
 * Reaction categories rendered with vector icons on JavaFX/Swing stage overlays.
 */
enum class DesktopLiveReactionType {
    FIRE,
    CLAP,
    HEART,
    STAR,
    LAUGH,
    HORN,
    PARTY,
    CROWN,
    BOO,
    CUSTOM;

    companion object {
        fun fromEmojiOrLabel(emoji: String, label: String): DesktopLiveReactionType {
            val l = label.trim().lowercase(Locale.ROOT)
            val e = emoji.trim()
            return when {
                e == "🔥" || l.contains("fire") || l.contains("hype") -> FIRE
                e == "👏" || l.contains("clap") || l.contains("applause") -> CLAP
                e == "❤️" || e == "❤" || e == "💖" || l.contains("love") || l.contains("heart") -> HEART
                e == "⭐" || e == "🌟" || l.contains("star") -> STAR
                e == "😂" || l.contains("laugh") || l.contains("haha") -> LAUGH
                e == "🎺" || e == "📢" || l.contains("horn") -> HORN
                e == "🎉" || l.contains("party") -> PARTY
                e == "👑" || l.contains("boss") || l.contains("crown") || l.contains("king") -> CROWN
                e == "👎" || l.contains("boo") -> BOO
                else -> CUSTOM
            }
        }
    }
}

/**
 * Real-time Live Crowd Reaction sent by guests via the Smartphone Web Remote.
 */
data class DesktopLiveReaction(
    val id: String = UUID.randomUUID().toString(),
    val emoji: String,
    val label: String,
    val type: DesktopLiveReactionType = DesktopLiveReactionType.fromEmojiOrLabel(emoji, label),
    val senderName: String? = null,
    val clientId: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val startXFraction: Float = (62 + Random.nextInt(30)) / 100f
)

enum class DesktopLiveGreetingType {
    GREETING,
    CHECK_IN
}

/**
 * Live On-Screen TV Greeting / Marquee Banner item.
 */
data class DesktopLiveGreeting(
    val id: String = UUID.randomUUID().toString(),
    val message: String,
    val senderName: String? = null,
    val type: DesktopLiveGreetingType = DesktopLiveGreetingType.GREETING,
    val timestampMs: Long = System.currentTimeMillis(),
    val durationMs: Long = 6500L
)

/**
 * Stage intro banner payload for active track.
 */
data class DesktopStageIntroInfo(
    val songNumber: Int,
    val songTitle: String,
    val artist: String,
    val singerName: String?
)

/**
 * Helper for calculating introductory title/artist/singer splash timing.
 * Mirrors :app SongIntroTimingHelper.
 */
object DesktopSongIntroTimingHelper {
    fun calculateCutoffMs(
        firstLyricStartMs: Long,
        leadTimeMs: Long = 3000L,
        minDisplayMs: Long = 1000L,
        maxDisplayMs: Long = 45000L
    ): Long {
        if (firstLyricStartMs <= 0L || firstLyricStartMs == Long.MAX_VALUE) {
            return 6000L
        }
        if (firstLyricStartMs <= 3500L) {
            return (firstLyricStartMs - 600L).coerceAtLeast(0L)
        }
        val idealCutoff = firstLyricStartMs - leadTimeMs
        return idealCutoff.coerceAtLeast(minDisplayMs).coerceAtMost(maxDisplayMs)
    }

    fun shouldShowIntro(
        isSongActive: Boolean,
        currentPositionMs: Long,
        cutoffMs: Long
    ): Boolean {
        return isSongActive && currentPositionMs in 0L..cutoffMs
    }
}

/**
 * Helper for determining when the "UP NEXT" stage alert banner should be displayed.
 */
object DesktopUpNextHelper {
    const val UP_NEXT_WINDOW_MS = 25_000L

    fun shouldShowUpNext(
        isPlaying: Boolean,
        isScoreVisible: Boolean,
        currentPositionMs: Long,
        durationMs: Long,
        hasNextSong: Boolean,
        isIntroVisible: Boolean = false
    ): Boolean {
        if (!isPlaying || isScoreVisible || !hasNextSong || isIntroVisible) return false
        if (durationMs <= 10_000L) return false
        val remainingMs = durationMs - currentPositionMs
        if (remainingMs <= 0L) return false
        val progress = currentPositionMs.toFloat() / durationMs.toFloat()
        return remainingMs <= UP_NEXT_WINDOW_MS || progress >= 0.85f
    }
}

// ============================================================================
// PHASE 3: SONG ROULETTE / MYSTERY WHEEL, 1v1 DARE, & DUET BATTLE MODELS
// ============================================================================

enum class DesktopPartyGameMode(
    val apiKey: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val accentHex: String,
    val description: String
) {
    SONG(
        apiKey = "song",
        title = "Random Song",
        subtitle = "Mystery Genre & Track",
        badge = "MYSTERY SONG",
        accentHex = "#00E676",
        description = "Spin the wheel to pick a mystery karaoke genre & surprise track!"
    ),
    SINGER(
        apiKey = "singer",
        title = "Mystery Singer",
        subtitle = "Who Takes the Mic?",
        badge = "SINGER PICKER",
        accentHex = "#FFD700",
        description = "Spin to randomly select the next contestant on the mic!"
    ),
    DARE(
        apiKey = "dare",
        title = "1v1 Dare",
        subtitle = "Score Stakes & Penalty",
        badge = "SHOT & DARE",
        accentHex = "#FF5252",
        description = "Beat the target score or face the party dare penalty!"
    ),
    BATTLE(
        apiKey = "battle",
        title = "Duet Battle",
        subtitle = "2 Singers Face-Off",
        badge = "P1 VS P2",
        accentHex = "#FF9100",
        description = "Pick two singers and a battle track for a live P1 vs P2 vocal duel!"
    ),
    ALL(
        apiKey = "all",
        title = "All-In Chaos",
        subtitle = "Singer + Song + Dare",
        badge = "FULL COMBO",
        accentHex = "#E040FB",
        description = "Grand mystery spin: Singer + Genre + Song + Party Dare all in one!"
    );

    companion object {
        fun fromParam(raw: String?): DesktopPartyGameMode {
            return when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "song", "mystery", "mystery_song", "random", "random_song" -> SONG
                "singer", "singer_picker", "mystery_singer" -> SINGER
                "dare", "party_dare", "1v1_dare", "tagay" -> DARE
                "battle", "duet", "battle_1v1", "1v1" -> BATTLE
                else -> ALL
            }
        }
    }
}

data class DesktopRouletteChallenge(
    val id: String,
    val title: String,
    val subtitle: String,
    val accentHex: String,
    val keywords: List<String> = emptyList()
)

val DEFAULT_DESKTOP_ROULETTE_CHALLENGES = listOf(
    DesktopRouletteChallenge(
        id = "rock90s",
        title = "90s Rock / Aegis",
        subtitle = "Belting Rock & High Energy!",
        accentHex = "#FF4081",
        keywords = listOf("aegis", "rock", "eraserheads", "rivermaya", "queen", "parokya", "siakol", "scorpions", "journey", "bon jovi", "metallica", "guns")
    ),
    DesktopRouletteChallenge(
        id = "opm_love",
        title = "OPM Classic Love",
        subtitle = "Emotional Pinoy Heartstrings",
        accentHex = "#E91E63",
        keywords = listOf("love", "regine", "sharon", "martin", "gary", "ikaw", "mahal", "puso", "kahit", "sana", "forever", "heart", "alone", "miss")
    ),
    DesktopRouletteChallenge(
        id = "party_dance",
        title = "Party Dance Hits",
        subtitle = "Get Everyone on the Dancefloor!",
        accentHex = "#00E676",
        keywords = listOf("dance", "disco", "party", "uptown", "abba", "vst", "hagibis", "tala", "dynamite", "groove", "shake", "boogie")
    ),
    DesktopRouletteChallenge(
        id = "videoke_anthem",
        title = "Videoke Anthems",
        subtitle = "All-Time Crowd Favorites",
        accentHex = "#FFD700",
        keywords = listOf("my way", "total eclipse", "delilah", "careless", "hotel", "wonderful", "piano", "stand by me", "yesterday", "sweet child")
    ),
    DesktopRouletteChallenge(
        id = "bossing_choice",
        title = "Bossing Challenge",
        subtitle = "VIP Special Performance!",
        accentHex = "#00E5FF",
        keywords = emptyList()
    ),
    DesktopRouletteChallenge(
        id = "wildcard",
        title = "Wildcard Mystery",
        subtitle = "Fate Decides Any Song!",
        accentHex = "#448AFF",
        keywords = emptyList()
    )
)

data class DesktopRouletteDare(
    val title: String,
    val description: String,
    val penaltyDesc: String,
    val targetScore: Int = 80
)

val DEFAULT_DESKTOP_DARES = listOf(
    DesktopRouletteDare(
        title = "Shot on the Line!",
        description = "Sing with all your heart! Score 80+ to stay safe.",
        penaltyDesc = "Take 1 Penalty Shot (Tagay na Bossing!)",
        targetScore = 80
    ),
    DesktopRouletteDare(
        title = "Eyes Closed Verse!",
        description = "Sing Verse 1 with eyes closed without looking at lyrics!",
        penaltyDesc = "Take 1 Penalty Shot & sing next chorus acapella!",
        targetScore = 80
    ),
    DesktopRouletteDare(
        title = "Teleserye Drama Mode!",
        description = "Exaggerated soap opera drama and hand gestures!",
        penaltyDesc = "Take 1 Penalty Shot!",
        targetScore = 80
    ),
    DesktopRouletteDare(
        title = "Dance Machine!",
        description = "Cannot stand still! Must dance continuously while singing!",
        penaltyDesc = "Take 1 Penalty Shot & spin again!",
        targetScore = 80
    ),
    DesktopRouletteDare(
        title = "High Falsetto Chorus!",
        description = "Hit the chorus in high falsetto / head voice!",
        penaltyDesc = "Take 1 Penalty Shot!",
        targetScore = 75
    ),
    DesktopRouletteDare(
        title = "Bossing Extreme Challenge!",
        description = "Target 85+ points for ultimate bragging rights!",
        penaltyDesc = "Take 2 Penalty Shots!",
        targetScore = 85
    )
)

data class DesktopDareEvaluation(
    val score: Int,
    val targetScore: Int,
    val dareTitle: String,
    val penaltyDesc: String,
    val passed: Boolean,
    val immunity: Boolean,
    val verdictTitle: String,
    val verdictDetail: String
) {
    companion object {
        fun evaluate(score: Int, dare: DesktopRouletteDare): DesktopDareEvaluation {
            val target = dare.targetScore.coerceIn(50, 100)
            val isImmunity = score >= 90
            val isPassed = score >= target
            val title = when {
                isImmunity -> "BOSSING IMMUNITY ACHIEVED! ($score PTS)"
                isPassed -> "TARGET BEATEN! ($score / $target PTS) - SAFE!"
                else -> "TARGET MISSED! ($score / $target PTS)"
            }
            val detail = when {
                isImmunity -> "Master Vocalist! Safe from penalty & pick who goes next!"
                isPassed -> "Beat the $target pts target! Safe from: ${dare.penaltyDesc}"
                else -> "PENALTY: ${dare.penaltyDesc}"
            }
            return DesktopDareEvaluation(
                score = score,
                targetScore = target,
                dareTitle = dare.title,
                penaltyDesc = dare.penaltyDesc,
                passed = isPassed,
                immunity = isImmunity,
                verdictTitle = title,
                verdictDetail = detail
            )
        }
    }
}

data class DesktopBattleMatch(
    val singer1: String,
    val singer2: String,
    val score1: Int,
    val score2: Int,
    val baseScore1: Int,
    val baseScore2: Int,
    val votes1: Int,
    val votes2: Int,
    val bonus1: Int,
    val bonus2: Int,
    val winnerIndex: Int // 1 = Singer 1, 2 = Singer 2, 0 = Draw / Tie
) {
    val winnerName: String
        get() = when (winnerIndex) {
            1 -> singer1
            2 -> singer2
            else -> "DRAW"
        }

    val winnerScore: Int
        get() = when (winnerIndex) {
            1 -> score1
            2 -> score2
            else -> score1
        }

    val loserName: String
        get() = when (winnerIndex) {
            1 -> singer2
            2 -> singer1
            else -> "TIE"
        }
}

object DesktopBattleHelper {
    private val DELIMITERS = listOf(
        " vs ", " VS ", " Vs ", " vs. ", " VS. ", " & ", " AND ", " and ", " + ",
        " / ", "/", " v ", " V "
    )

    fun cleanSingerName(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim()
            .replace(Regex("^[^\\p{L}\\p{N}]+"), "")
            .trim()
    }

    fun parseBattleSingers(raw: String?): Pair<String, String>? {
        if (raw.isNullOrBlank()) return null
        for (d in DELIMITERS) {
            if (raw.contains(d)) {
                val parts = raw.split(d, limit = 2)
                val s1 = cleanSingerName(parts[0])
                val s2 = cleanSingerName(parts[1])
                if (s1.isNotBlank() && s2.isNotBlank()) {
                    return Pair(s1, s2)
                }
            }
        }
        return null
    }

    fun calculateBattleMatch(
        singer1: String,
        singer2: String,
        baseScore: Int,
        votes1: Int,
        votes2: Int,
        score1Base: Int = baseScore,
        score2Base: Int = baseScore
    ): DesktopBattleMatch {
        val voteDiff = votes1 - votes2
        val bonus1 = when {
            voteDiff >= 5 -> 3
            voteDiff >= 2 -> 2
            voteDiff > 0 -> 1
            else -> 0
        }
        val bonus2 = when {
            voteDiff <= -5 -> 3
            voteDiff <= -2 -> 2
            voteDiff < 0 -> 1
            else -> 0
        }

        val clampedBase1 = score1Base.coerceIn(0, 100)
        val clampedBase2 = score2Base.coerceIn(0, 100)
        val s1 = (clampedBase1 + bonus1).coerceIn(0, 100)
        val s2 = (clampedBase2 + bonus2).coerceIn(0, 100)

        val winner = when {
            s1 > s2 -> 1
            s2 > s1 -> 2
            else -> 0
        }
        return DesktopBattleMatch(
            singer1 = singer1.trim().ifBlank { "Player 1" },
            singer2 = singer2.trim().ifBlank { "Player 2" },
            score1 = s1,
            score2 = s2,
            baseScore1 = clampedBase1,
            baseScore2 = clampedBase2,
            votes1 = votes1.coerceAtLeast(0),
            votes2 = votes2.coerceAtLeast(0),
            bonus1 = bonus1,
            bonus2 = bonus2,
            winnerIndex = winner
        )
    }
}

data class DesktopRouletteSpinResult(
    val mode: DesktopPartyGameMode,
    val singer: String,
    val battleP1: String? = null,
    val battleP2: String? = null,
    val challenge: DesktopRouletteChallenge,
    val song: DesktopSongItem,
    val dare: DesktopRouletteDare? = null,
    val segmentIndex: Int = 0,
    val timestampMs: Long = System.currentTimeMillis()
)

object DesktopRouletteEngine {
    fun spin(
        mode: DesktopPartyGameMode,
        contestants: List<String>,
        songs: List<DesktopSongItem>,
        customDareTitle: String? = null,
        customDarePenalty: String? = null,
        customTargetScore: Int? = null,
        random: Random = Random.Default
    ): DesktopRouletteSpinResult {
        val singerPool = contestants.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            .ifEmpty { listOf("Singer 1", "Singer 2", "Bossing", "Guest Star") }

        val segmentIndex = random.nextInt(DEFAULT_DESKTOP_ROULETTE_CHALLENGES.size)
        val challenge = DEFAULT_DESKTOP_ROULETTE_CHALLENGES[segmentIndex]

        val matchingSongs = if (challenge.keywords.isNotEmpty() && songs.isNotEmpty()) {
            songs.filter { s ->
                val text = "${s.title} ${s.artist}".lowercase(Locale.ROOT)
                challenge.keywords.any { kw -> text.contains(kw) }
            }
        } else {
            emptyList()
        }

        val chosenSong = when {
            matchingSongs.isNotEmpty() -> matchingSongs[random.nextInt(matchingSongs.size)]
            songs.isNotEmpty() -> songs[random.nextInt(songs.size)]
            else -> DesktopSongItem(
                id = "roulette_fallback",
                title = "Mystery Videoke Hit",
                artist = "Popular Artist",
                songNumber = 1001
            )
        }

        val (chosenSinger, battleP1, battleP2) = if (mode == DesktopPartyGameMode.BATTLE) {
            val s1 = singerPool[random.nextInt(singerPool.size)]
            val others = singerPool.filter { !it.equals(s1, ignoreCase = true) }
            val s2 = if (others.isNotEmpty()) others[random.nextInt(others.size)] else "Challenger"
            Triple("$s1 vs $s2", s1, s2)
        } else {
            val s1 = singerPool[random.nextInt(singerPool.size)]
            Triple(s1, null, null)
        }

        val chosenDare = if (mode == DesktopPartyGameMode.DARE || mode == DesktopPartyGameMode.ALL) {
            val baseDare = DEFAULT_DESKTOP_DARES[random.nextInt(DEFAULT_DESKTOP_DARES.size)]
            val cleanTitle = customDareTitle?.trim()?.takeIf { it.isNotBlank() }
            val cleanPenalty = customDarePenalty?.trim()?.takeIf { it.isNotBlank() }
            val target = customTargetScore?.coerceIn(50, 100)
            if (cleanTitle != null || cleanPenalty != null || target != null) {
                DesktopRouletteDare(
                    title = cleanTitle ?: baseDare.title,
                    description = cleanTitle?.let { "Custom Party Dare! Score ${target ?: baseDare.targetScore}+ to stay safe!" }
                        ?: baseDare.description,
                    penaltyDesc = cleanPenalty ?: baseDare.penaltyDesc,
                    targetScore = target ?: baseDare.targetScore
                )
            } else {
                baseDare
            }
        } else {
            null
        }

        return DesktopRouletteSpinResult(
            mode = mode,
            singer = chosenSinger,
            battleP1 = battleP1,
            battleP2 = battleP2,
            challenge = challenge,
            song = chosenSong,
            dare = chosenDare,
            segmentIndex = segmentIndex
        )
    }
}

