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
